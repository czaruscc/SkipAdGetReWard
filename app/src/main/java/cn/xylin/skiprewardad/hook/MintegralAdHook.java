package cn.xylin.skiprewardad.hook;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.compat.XposedHelpers;

/**
 * Mintegral rewarded ads.
 *
 * The handler is allowed to open its reward activity and the shared playback
 * engine skips the video, so the SDK reports the completion itself. The old
 * listener callbacks are only used when no video could be detected.
 */
public class MintegralAdHook extends BaseHook {
    private Object fakeReward;
    private Object listener;
    private Class<?> listenerClass;

    public MintegralAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        listenerClass = findClass("com.mbridge.msdk.out.RewardVideoListener");
        clazb = findClass("com.mbridge.msdk.out.RewardInfo");
        if (clazb != null) {
            fakeReward = createRewardInfo(clazb);
        }

        hook(findClass("com.mbridge.msdk.out.MBBidRewardVideoHandler"));
        hook(findClass("com.mbridge.msdk.out.MBRewardVideoHandler"));
    }

    private Object createRewardInfo(Class<?> clazz) {
        Object[][] candidates = new Object[][] {
                {true, 0},
                {true, 0, ""},
                {true, 0, 0L},
                {true}
        };
        for (Object[] candidate : candidates) {
            try {
                return XposedHelpers.newInstance(clazz, candidate);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private boolean isListener(Object value) {
        if (value == null) {
            return false;
        }
        if (listenerClass != null) {
            return listenerClass.isInstance(value);
        }
        return value.getClass().getName().contains("RewardVideoListener");
    }

    private void hook(Class<?> clazz) {
        if (clazz == null || isHooked("mb-handler:" + clazz.getName())) {
            return;
        }
        XposedBridge.hookAllMethods(clazz, "setRewardVideoListener", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (isListener(arg)) {
                        listener = arg;
                        return;
                    }
                }
            }
        });

        XposedBridge.hookAllMethods(clazz, "show", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                final Object adListener = listener;
                if (adListener == null) {
                    return;
                }
                watchReward(adListener, "onVideoComplete", "onAdClose", "onAdCloseWithIVReward");
                watchAdEnd(adListener, "onAdClose", "onAdCloseWithIVReward");
                AdPlayback.begin("Mintegral", () -> {
                    callMethod(adListener, "onVideoComplete");
                    if (fakeReward != null) {
                        callMethod(adListener, "onAdClose", fakeReward);
                        callMethod(adListener, "onAdCloseWithIVReward", true, fakeReward);
                    } else {
                        callMethod(adListener, "onAdClose");
                    }
                });
                log("Mintegral", "ad started");
            }
        });
    }
}
