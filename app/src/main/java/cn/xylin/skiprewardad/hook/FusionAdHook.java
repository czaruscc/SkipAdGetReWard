package cn.xylin.skiprewardad.hook;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * Leyou Fusion rewarded ads. This SDK is less common and its API has changed
 * over time, so the hook is intentionally best-effort.
 *
 * The old version replaced loadRewardVideoAd(), which reported the reward
 * before the user even tapped the ad button. The show methods are used now so
 * the ad is really opened and only the video is skipped.
 */
public class FusionAdHook extends BaseHook {
    public FusionAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.leyou.fusionsdk.FusionAdSDK");
        clazb = findClass("com.leyou.fusionsdk.ads.rewardvideo.RewardVideoAdListener");
        if (claza == null || clazb == null) {
            return;
        }

        XC_MethodHook showHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object adListener = null;
                for (Object arg : param.args) {
                    if (clazb.isInstance(arg)) {
                        adListener = arg;
                        break;
                    }
                }
                if (adListener == null) {
                    return;
                }
                final Object listener = adListener;
                watchReward(listener, "onReward");
                watchAdEnd(listener, "onAdClose");
                AdPlayback.begin("Fusion", () -> {
                    callMethod(listener, "onReward", "");
                    callMethod(listener, "onVideoComplete");
                    callMethod(listener, "onAdClose");
                });
                log("Fusion", "ad started");
            }
        };
        XposedBridge.hookAllMethods(claza, "showRewardVideoAd", showHook);
        XposedBridge.hookAllMethods(claza, "showRewardAd", showHook);
    }
}
