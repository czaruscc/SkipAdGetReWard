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
                if (listener == null) {
                    return;
                }
                Object ad = param.thisObject;
                callMethod(listener, "onAdStart", ad);
                callMethod(listener, "onAdImpression", ad);
                callMethod(listener, "onAdRewarded", ad);
                callMethod(listener, "onAdClicked", ad);
                callMethod(listener, "onAdEnd", ad);
                param.setResult(null);
                log("Vungle", "reward delivered");
            }
        });
    }
}
