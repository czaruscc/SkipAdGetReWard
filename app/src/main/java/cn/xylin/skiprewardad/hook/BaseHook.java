package cn.xylin.skiprewardad.hook;

import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.compat.XposedHelpers;

public abstract class BaseHook {
    protected final HookEnv env;
    protected Class<?> claza;
    protected Class<?> clazb;

    private final Set<String> hooked = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private Handler handler;

    protected BaseHook(HookEnv env) {
        this.env = env;
    }

    public final void install() {
        try {
            if (isTarget()) {
                runHook();
            }
        } catch (Throwable throwable) {
            log("install failed: " + throwable);
            XposedBridge.log(throwable);
        }
    }

    protected abstract void runHook() throws Throwable;

    protected String targetPackageName() {
        return null;
    }

    protected boolean isTarget() {
        String target = targetPackageName();
        return target == null || target.equals(env.packageName);
    }

    protected boolean isDebug() {
        return true;
    }

    /**
     * Returns true when the key was already registered. The first call registers
     * it and returns false, matching the legacy helper's behaviour.
     */
    protected final boolean isHooked(String key) {
        return !hooked.add(key);
    }

    protected final boolean callMethod(Object target, String methodName, Object... params) {
        if (target == null) {
            return false;
        }
        try {
            XposedHelpers.callMethod(target, methodName, params);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Watches the app's own listener so the module knows when the SDK really
     * delivered the reward and when the ad screen was closed. This lets the
     * fast-forward session end at the right moment instead of running into the
     * next unrelated video.
     */
    protected final void watchReward(Object listener, String... methodNames) {
        watchListener(listener, true, methodNames);
    }

    protected final void watchAdEnd(Object listener, String... methodNames) {
        watchListener(listener, false, methodNames);
    }

    private void watchListener(Object listener, boolean reward, String... methodNames) {
        if (listener == null) {
            return;
        }
        Class<?> clazz = listener.getClass();
        for (String methodName : methodNames) {
            if (isHooked((reward ? "reward:" : "end:") + clazz.getName() + "#" + methodName)) {
                continue;
            }
            XposedBridge.hookAllMethods(clazz, methodName, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (reward) {
                        AdPlayback.noteReward();
                    } else {
                        AdPlayback.end("ad closed");
                    }
                }
            });
        }
    }

    protected final Object getFieldByTypeSuffix(Object target, String suffix) {
        return XposedHelpers.getObjectFieldIfExists(target, suffix);
    }

    protected final Object getFieldByExactType(Object target, Class<?> type) {
        return XposedHelpers.getObjectFieldIfExists(target, type);
    }

    protected final Field findFieldByTypeSuffix(Object target, String suffix) {
        return XposedHelpers.findFieldByTypeSuffix(target, suffix);
    }

    protected final void log(Object... params) {
        if (!isDebug()) {
            return;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < params.length; i++) {
            if (i > 0) {
                builder.append(' ');
            }
            builder.append(params[i]);
        }
        XposedBridge.log(builder.toString());
    }

    protected final Handler getHandler() {
        if (handler == null) {
            handler = new Handler(Looper.getMainLooper());
        }
        return handler;
    }

    protected final Class<?> findClass(String name) {
        return XposedHelpers.findClassIfExists(name, env.classLoader);
    }
}
