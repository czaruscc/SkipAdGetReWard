package cn.xylin.skiprewardad.hook;

import android.app.Activity;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.VideoView;

import java.lang.ref.WeakReference;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.compat.XposedHelpers;

/**
 * Starts the real rewarded ad and fast-forwards its video.
 *
 * The old hooks replaced show() and reported the reward immediately, so the ad
 * never appeared and some apps ignored the fake callback. Here the SDK is
 * allowed to show the ad normally and only the video playback is moved to the
 * end. The SDK then completes the view on its own and delivers the reward
 * through its normal callback path instead of a fake one.
 *
 * If no known video player starts within a few seconds (image or playable
 * ads), the caller's fallback is used so the reward is still delivered.
 */
public final class AdPlayback {
    private static final long FALLBACK_DELAY_MS = 10_000L;
    private static final long SESSION_TIMEOUT_MS = 90_000L;
    private static final long RETRY_DELAY_MS = 400L;
    private static final int MAX_RETRIES = 12;

    private static boolean installed;
    private static Handler handler;
    private static String hostPackage = "";
    private static WeakReference<Activity> topActivity;

    private static boolean sessionActive;
    private static long sessionStartedAt;
    private static boolean videoSkipped;
    private static boolean fallbackRunning;
    private static Runnable pendingFallback;
    private static String sessionTag = "";

    private static Runnable fallbackTask;
    private static Runnable timeoutTask;
    private static Runnable retryTask;
    private static Object retryPlayer;
    private static boolean retryUseLong;
    private static int retries;

    private AdPlayback() {
    }

    public static void install(HookEnv env) {
        synchronized (AdPlayback.class) {
            if (installed) {
                return;
            }
            installed = true;
            hostPackage = env.packageName == null ? "" : env.packageName;
            handler = new Handler(Looper.getMainLooper());
            retryTask = AdPlayback::retrySeek;
            fallbackTask = AdPlayback::fallbackNow;
            timeoutTask = AdPlayback::timeoutNow;

            hookMediaPlayer();
            hookVideoView();
            hookExoPlayer(env, "androidx.media3.exoplayer.ExoPlayerImpl");
            hookExoPlayer(env, "com.google.android.exoplayer2.ExoPlayerImpl");
            hookExoPlayer(env, "com.google.android.exoplayer2.SimpleExoPlayer");
            hookIjk(env);
            hookActivities();
        }
    }

    /**
     * Marks the start of an ad. The fallback is only executed when no ad video
     * is detected, so a normal video ad never receives a second reward.
     */
    public static void begin(String tag, Runnable fallback) {
        Handler current;
        synchronized (AdPlayback.class) {
            if (handler == null) {
                return;
            }
            current = handler;
            current.removeCallbacks(fallbackTask);
            current.removeCallbacks(timeoutTask);
            current.removeCallbacks(retryTask);
            sessionActive = true;
            sessionStartedAt = SystemClock.uptimeMillis();
            videoSkipped = false;
            fallbackRunning = false;
            sessionTag = tag == null ? "ad" : tag;
            pendingFallback = fallback;
            retryPlayer = null;
            retries = 0;
            current.postDelayed(fallbackTask, FALLBACK_DELAY_MS);
            current.postDelayed(timeoutTask, SESSION_TIMEOUT_MS);
        }
        log("ad started");
    }

    public static void noteReward() {
        synchronized (AdPlayback.class) {
            if (!sessionActive) {
                return;
            }
        }
        end("reward delivered");
    }

    public static void end(String reason) {
        synchronized (AdPlayback.class) {
            if (!sessionActive) {
                return;
            }
            sessionActive = false;
            pendingFallback = null;
            videoSkipped = false;
            retryPlayer = null;
            if (handler != null) {
                handler.removeCallbacks(fallbackTask);
                handler.removeCallbacks(timeoutTask);
                handler.removeCallbacks(retryTask);
            }
        }
        log("ad session ended: " + reason);
    }

    private static void fallbackNow() {
        Runnable task;
        synchronized (AdPlayback.class) {
            if (!sessionActive || videoSkipped || fallbackRunning) {
                return;
            }
            fallbackRunning = true;
            task = pendingFallback;
            pendingFallback = null;
        }
        log("no ad video detected, delivering reward directly");
        if (task != null) {
            try {
                task.run();
            } catch (Throwable throwable) {
                XposedBridge.log(throwable);
            }
        }
        finishAdActivity();
        end("fallback");
    }

    private static void timeoutNow() {
        end("timeout");
    }

    private static boolean shouldSkip(long duration) {
        synchronized (AdPlayback.class) {
            if (!sessionActive || videoSkipped || handler == null) {
                return false;
            }
            if (SystemClock.uptimeMillis() - sessionStartedAt > SESSION_TIMEOUT_MS) {
                return false;
            }
        }
        // Music tracks and long app videos are usually much longer than a
        // rewarded ad, so the duration keeps them safe from being skipped.
        if (duration < 3000L || duration > 180_000L) {
            return false;
        }
        Activity activity = topActivity == null ? null : topActivity.get();
        if (activity == null) {
            return true;
        }
        if (!hostPackage.isEmpty()
                && !activity.getClass().getName().startsWith(hostPackage)) {
            return true;
        }
        // The ad is drawn inside the app activity: only skip short clips, which
        // are almost certainly the ad itself.
        return duration <= 120_000L;
    }

    private static void markSkipped(Object player, long position, long duration) {
        synchronized (AdPlayback.class) {
            if (!sessionActive || videoSkipped) {
                return;
            }
            videoSkipped = true;
            retryPlayer = null;
            if (handler != null) {
                handler.removeCallbacks(fallbackTask);
                handler.removeCallbacks(retryTask);
                // Give the SDK a moment to report completion, then stop the
                // session even if its close callback never reaches the app.
                handler.removeCallbacks(timeoutTask);
                handler.postDelayed(timeoutTask, 10_000L);
            }
        }
        log("skipped " + player.getClass().getSimpleName() + " at "
                + position + "/" + duration);
    }

    private static void seekInt(Object player, int duration) {
        if (duration <= 0) {
            scheduleRetry(player, false);
            return;
        }
        int target = duration > 1000 ? duration - 200 : Math.max(0, duration / 2);
        try {
            XposedHelpers.callMethod(player, "seekTo", target);
            markSkipped(player, target, duration);
        } catch (Throwable throwable) {
            scheduleRetry(player, false);
        }
    }

    private static void seekLong(Object player, long duration) {
        if (duration <= 0) {
            scheduleRetry(player, true);
            return;
        }
        long target = duration > 1000 ? duration - 200 : duration / 2;
        try {
            XposedHelpers.callMethod(player, "seekTo", target);
            markSkipped(player, target, duration);
        } catch (Throwable throwable) {
            scheduleRetry(player, true);
        }
    }

    private static void scheduleRetry(Object player, boolean useLong) {
        synchronized (AdPlayback.class) {
            if (!sessionActive || videoSkipped || handler == null) {
                return;
            }
            if (retries++ > MAX_RETRIES) {
                return;
            }
            retryPlayer = player;
            retryUseLong = useLong;
            handler.removeCallbacks(retryTask);
            handler.postDelayed(retryTask, RETRY_DELAY_MS);
        }
    }

    private static void retrySeek() {
        Object player;
        boolean useLong;
        synchronized (AdPlayback.class) {
            if (!sessionActive || videoSkipped || handler == null) {
                return;
            }
            if (retries++ > MAX_RETRIES) {
                return;
            }
            player = retryPlayer;
            useLong = retryUseLong;
            handler.postDelayed(retryTask, RETRY_DELAY_MS);
        }
        if (player == null) {
            return;
        }
        try {
            Object value = XposedHelpers.callMethod(player, "getDuration");
            long duration = value instanceof Number ? ((Number) value).longValue() : -1L;
            if (duration > 0 && shouldSkip(duration)) {
                if (useLong) {
                    seekLong(player, duration);
                } else {
                    seekInt(player, (int) duration);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void hookMediaPlayer() {
        XposedBridge.hookAllMethods(MediaPlayer.class, "start", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object player = param.thisObject;
                try {
                    int duration = ((MediaPlayer) player).getDuration();
                    if (duration <= 0) {
                        scheduleRetry(player, false);
                    } else if (shouldSkip(duration)) {
                        seekInt(player, duration);
                    }
                } catch (Throwable ignored) {
                    scheduleRetry(player, false);
                }
            }
        });
    }

    private static void hookVideoView() {
        XposedBridge.hookAllMethods(VideoView.class, "start", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object view = param.thisObject;
                try {
                    int duration = ((VideoView) view).getDuration();
                    if (duration <= 0) {
                        scheduleRetry(view, false);
                    } else if (shouldSkip(duration)) {
                        seekInt(view, duration);
                    }
                } catch (Throwable ignored) {
                    scheduleRetry(view, false);
                }
            }
        });
    }

    private static void hookExoPlayer(HookEnv env, String className) {
        Class<?> clazz = XposedHelpers.findClassIfExists(className, env.classLoader);
        if (clazz == null) {
            return;
        }
        XposedBridge.hookAllMethods(clazz, "setPlayWhenReady", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.args.length != 1 || !Boolean.TRUE.equals(param.args[0])) {
                    return;
                }
                Object player = param.thisObject;
                try {
                    Object value = XposedHelpers.callMethod(player, "getDuration");
                    long duration = value instanceof Number ? ((Number) value).longValue() : -1L;
                    if (duration <= 0) {
                        scheduleRetry(player, true);
                    } else if (shouldSkip(duration)) {
                        seekLong(player, duration);
                    }
                } catch (Throwable ignored) {
                    scheduleRetry(player, true);
                }
            }
        });
    }

    private static void hookIjk(HookEnv env) {
        Class<?> clazz = XposedHelpers.findClassIfExists(
                "tv.danmaku.ijk.media.player.IjkMediaPlayer", env.classLoader);
        if (clazz == null) {
            return;
        }
        XposedBridge.hookAllMethods(clazz, "start", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object player = param.thisObject;
                try {
                    Object value = XposedHelpers.callMethod(player, "getDuration");
                    long duration = value instanceof Number ? ((Number) value).longValue() : -1L;
                    if (duration <= 0) {
                        scheduleRetry(player, true);
                    } else if (shouldSkip(duration)) {
                        seekLong(player, duration);
                    }
                } catch (Throwable ignored) {
                    scheduleRetry(player, true);
                }
            }
        });
    }

    private static void hookActivities() {
        XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (param.thisObject instanceof Activity) {
                    topActivity = new WeakReference<>((Activity) param.thisObject);
                }
            }
        });
    }

    private static void finishAdActivity() {
        Activity activity = topActivity == null ? null : topActivity.get();
        if (activity == null || activity.isFinishing()) {
            return;
        }
        String name = activity.getClass().getName();
        if (!hostPackage.isEmpty() && name.startsWith(hostPackage)) {
            return;
        }
        try {
            activity.finish();
        } catch (Throwable throwable) {
            XposedBridge.log(throwable);
        }
    }

    private static void log(String message) {
        XposedBridge.log("[Playback] " + sessionTag + ": " + message);
    }
}
