package cn.xylin.skiprewardad.hook;

import java.util.List;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.compat.XposedHelpers;

/**
 * Kuaishou (快手) rewarded ads.
 */
public class KsAdHook extends BaseHook {
    private Object listener;
    private Class<?> interactionListenerClass;

    public KsAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.kwad.sdk.KsAdSDKImpl");
        clazb = findClass("com.kwad.sdk.api.KsLoadManager$RewardVideoAdListener");
        interactionListenerClass = findClass(
                "com.kwad.sdk.api.KsRewardVideoAd$RewardAdInteractionListener");
        if (claza == null || clazb == null || interactionListenerClass == null) {
            return;
        }

        XposedHelpers.findAndHookMethod(claza, "getAdManager", new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                Object adManager = param.getResult();
                if (adManager == null || isHooked("ks-manager:" + adManager.getClass().getName())) {
                    return;
                }
                hookAdManager(adManager.getClass());
            }
        });
    }

    private void hookAdManager(Class<?> clazz) {
        XposedBridge.hookAllMethods(clazz, "loadRewardVideoAd", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (clazb.isInstance(arg)) {
                        hookLoadListener(arg);
                    }
                }
            }
        });
    }

    private void hookLoadListener(Object loadListener) {
        Class<?> clazz = loadListener.getClass();
        if (isHooked("ks-load:" + clazz.getName())) {
            return;
        }
        XposedBridge.hookAllMethods(clazz, "onRewardVideoAdLoad", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length == 0 || !(param.args[0] instanceof List)) {
                    return;
                }
                List<?> ads = (List<?>) param.args[0];
                if (ads.isEmpty()) {
                    return;
                }
                Object ad = ads.get(0);
                if (ad != null) {
                    hookAd(ad.getClass());
                }
            }
        });
    }

    private void hookAd(Class<?> clazz) {
        if (isHooked("ks-ad:" + clazz.getName())) {
            return;
        }
        XposedBridge.hookAllMethods(clazz, "setRewardAdInteractionListener", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (interactionListenerClass.isInstance(arg)) {
                        listener = arg;
                        return;
                    }
                }
            }
        });
        XposedBridge.hookAllMethods(clazz, "showRewardVideoAd", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (listener == null) {
                    return;
                }
                callMethod(listener, "onVideoPlayStart");
                callMethod(listener, "onRewardVerify");
                callMethod(listener, "onRewardStepVerify", 0, 0);
                callMethod(listener, "onExtraRewardVerify", 0);
                callMethod(listener, "onVideoPlayEnd");
                callMethod(listener, "onPageDismiss");
                param.setResult(null);
                log("Kuaishou", "reward delivered");
            }
        });
    }
}
