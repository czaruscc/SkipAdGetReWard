package cn.xylin.skiprewardad.hook;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * Legacy Vungle SDK (com.vungle.warren).
 */
public class VungleAdHook extends BaseHook {
    public VungleAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.vungle.warren.Vungle");
        clazb = findClass("com.vungle.warren.PlayAdCallback");
        if (claza == null || clazb == null) {
            return;
        }

        XposedBridge.hookAllMethods(claza, "playAd", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                String id = "";
                for (Object arg : param.args) {
                    if (arg instanceof String) {
                        id = (String) arg;
                        break;
                    }
                }
                for (Object arg : param.args) {
                    if (!clazb.isInstance(arg)) {
                        continue;
                    }
                    final Object adListener = arg;
                    final String placement = id;
                    watchReward(adListener, "onAdRewarded");
                    watchAdEnd(adListener, "onAdEnd");
                    AdPlayback.begin("Vungle-legacy", () -> {
                        callMethod(adListener, "creativeId", placement);
                        callMethod(adListener, "onAdStart", placement);
                        callMethod(adListener, "onAdViewed", placement);
                        callMethod(adListener, "onAdRewarded", placement);
                        callMethod(adListener, "onAdEnd", placement);
                        callMethod(adListener, "onAdEnd", placement, true, false);
                    });
                    log("Vungle-legacy", "ad started");
                }
            }
        });
    }
}
