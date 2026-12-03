package cn.xylin.skiprewardad.hook;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * Leyou Fusion rewarded ads. This SDK is less common and its API has changed
 * over time, so the hook is intentionally best-effort.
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

        XposedBridge.hookAllMethods(claza, "loadRewardVideoAd", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (!clazb.isInstance(arg)) {
                        continue;
                    }
                    callMethod(arg, "onReward", "");
                    callMethod(arg, "onVideoComplete");
                    callMethod(arg, "onAdClose");
                    param.setResult(null);
                    log("Fusion", "reward delivered");
                    return;
                }
            }
        });
    }
}
