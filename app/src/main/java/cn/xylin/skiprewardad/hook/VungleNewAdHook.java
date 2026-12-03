package cn.xylin.skiprewardad.hook;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * Vungle SDK 7+ (com.vungle.ads).
 */
public class VungleNewAdHook extends BaseHook {
    private Object listener;

    public VungleNewAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.vungle.ads.RewardedAd");
        clazb = findClass("com.vungle.ads.RewardedAdListener");
        if (clazb == null) {
            clazb = findClass("com.vungle.ads.AdListener");
        }
        if (claza == null || clazb == null) {
            return;
        }

        XC_MethodHook capture = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (clazb.isInstance(arg)) {
                        listener = arg;
                        return;
                    }
                }
            }
        };
        XposedBridge.hookAllMethods(claza, "setAdListener", capture);
        XposedBridge.hookAllMethods(claza, "setListener", capture);

        XposedBridge.hookAllMethods(claza, "play", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                final Object adListener = listener;
                if (adListener == null) {
                    return;
                }
                final Object ad = param.thisObject;
                watchReward(adListener, "onAdRewarded");
                watchAdEnd(adListener, "onAdEnd");
                AdPlayback.begin("Vungle", () -> {
                    callMethod(adListener, "onAdStart", ad);
                    callMethod(adListener, "onAdImpression", ad);
                    callMethod(adListener, "onAdRewarded", ad);
                    callMethod(adListener, "onAdClicked", ad);
                    callMethod(adListener, "onAdEnd", ad);
                });
                log("Vungle", "ad started");
            }
        });
    }
}
