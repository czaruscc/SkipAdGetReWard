package cn.xylin.skiprewardad.hook;

import android.app.Activity;
import android.os.Bundle;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.compat.XposedHelpers;

/**
 * Mintegral rewarded ads.
 */
public class MintegralAdHook extends BaseHook {
    private Object fakeReward;
    private Object tempListener;
    private Object tempParam;
    private XC_MethodHook setListenerHook;
    private XC_MethodHook callbackHook;

    public MintegralAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.mbridge.msdk.reward.player.MBRewardVideoActivity");
        clazb = findClass("com.mbridge.msdk.out.RewardInfo");
        if (claza == null) {
            return;
        }
        if (clazb != null) {
            fakeReward = createRewardInfo(clazb);
        }

        XposedHelpers.findAndHookMethod(claza, "onCreate", Bundle.class, new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (tempListener == null || tempParam == null) {
                    return;
                }
                callMethod(tempListener, "onVideoComplete", tempParam);
                if (fakeReward != null) {
                    callMethod(tempListener, "onAdClose", tempParam, fakeReward);
                } else {
                    callMethod(tempListener, "onAdClose", tempParam);
                }
                try {
                    ((Activity) param.thisObject).finish();
                } catch (Throwable ignored) {
                }
                log("Mintegral", "reward delivered");
            }
        });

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

    private void hook(Class<?> clazz) {
        if (clazz == null) {
            return;
        }
        if (callbackHook == null) {
            callbackHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args.length > 0 && param.args[0] != null) {
                        tempListener = param.thisObject;
                        tempParam = param.args[0];
                    }
                }
            };
        }
        if (setListenerHook == null) {
            setListenerHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    for (Object arg : param.args) {
                        if (arg != null && !isHooked("mb-listener:" + arg.getClass().getName())) {
                            XposedBridge.hookAllMethods(
                                    arg.getClass(), "onLoadSuccess", callbackHook);
                        }
                    }
                }
            };
        }
        XposedBridge.hookAllMethods(clazz, "setRewardVideoListener", setListenerHook);
    }
}
