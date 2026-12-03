package cn.xylin.skiprewardad.hook;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.compat.XposedHelpers;

/**
 * Sigmob rewarded ads.
 */
public class SigmobAdHook extends BaseHook {
    private String adId;
    private Object rewardInfo;

    public SigmobAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.sigmob.windad.rewardVideo.WindRewardVideoAd");
        clazb = findClass("com.sigmob.windad.rewardVideo.WindRewardInfo");
        if (claza == null) {
            return;
        }
        if (clazb != null) {
            rewardInfo = createRewardInfo(clazb);
        }

        // The load callback is only used to remember the ad id for the reward
        // callbacks. If this SDK version exposes it under a different name we
        // must still install the show() hook, so never let this abort the hook.
        try {
            XposedHelpers.findAndHookMethod(claza, "onVideoAdLoadSuccess", String.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.args.length > 0 && param.args[0] instanceof String) {
                                adId = (String) param.args[0];
                            }
                        }
                    });
        } catch (Throwable throwable) {
            log("Sigmob load callback unavailable: " + throwable);
        }

        XposedBridge.hookAllMethods(claza, "show", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                final Object ad = param.thisObject;
                watchReward(ad, "onVideoAdPlayComplete");
                watchAdEnd(ad, "onVideoAdClosed");
                AdPlayback.begin("Sigmob", () -> {
                    callMethod(ad, "onVideoAdPlayStart", adId);
                    if (rewardInfo != null) {
                        callMethod(ad, "onVideoAdPlayComplete", rewardInfo, adId);
                    } else {
                        callMethod(ad, "onVideoAdPlayComplete", adId);
                    }
                    callMethod(ad, "onVideoAdPlayEnd", adId);
                    callMethod(ad, "onVideoAdClosed", adId);
                });
                log("Sigmob", "ad started");
            }
        });
    }

    private Object createRewardInfo(Class<?> clazz) {
        Object[][] candidates = new Object[][] {
                {true},
                {true, ""},
                {true, 0}
        };
        for (Object[] candidate : candidates) {
            try {
                return XposedHelpers.newInstance(clazz, candidate);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
