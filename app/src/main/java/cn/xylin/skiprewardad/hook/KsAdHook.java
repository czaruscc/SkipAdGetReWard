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
        claza = findClass("com.kwad.sdk.api.KsAdSDK");
        clazb = findClass("com.kwad.sdk.api.KsLoadManager$RewardVideoAdListener");
        interactionListenerClass = findClass(
                "com.kwad.sdk.api.KsRewardVideoAd$RewardAdInteractionListener");
        if (clazb == null || interactionListenerClass == null) {
            return;
        }

        // KsAdSDK.getLoadManager() is the documented entry point. Some older
        // builds expose the same method on KsAdSDKImpl or call it getAdManager,
        // so all known names are tried instead of letting one missing method
        // abort the whole Kuaishou hook.
        hookManagerProvider(claza, "getLoadManager", "getAdManager");
        hookManagerProvider(findClass("com.kwad.sdk.api.KsAdSDKManager"), "getLoadManager", "getAdManager");
        hookManagerProvider(findClass("com.kwad.sdk.KsAdSDKImpl"), "getLoadManager", "getAdManager");
    }

    private void hookManagerProvider(Class<?> clazz, String... methodNames) {
        if (clazz == null) {
            return;
        }
        for (String methodName : methodNames) {
            if (isHooked("ks-sdk:" + clazz.getName() + "#" + methodName)) {
                continue;
            }
            try {
                XposedHelpers.findAndHookMethod(clazz, methodName, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        Object adManager = param.getResult();
                        if (adManager != null) {
                            hookAdManager(adManager.getClass());
                        }
                    }
                });
            } catch (Throwable throwable) {
                log("Kuaishou " + methodName + " unavailable: " + throwable);
            }
        }
    }

    private void hookAdManager(Class<?> clazz) {
        if (clazz == null || isHooked("ks-manager:" + clazz.getName())) {
            return;
        }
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
                final Object adListener = listener;
                if (adListener == null) {
                    return;
                }
                watchReward(adListener, "onRewardVerify");
                watchAdEnd(adListener, "onPageDismiss");
                AdPlayback.begin("Kuaishou", () -> {
                    callMethod(adListener, "onVideoPlayStart");
                    callMethod(adListener, "onRewardVerify");
                    callMethod(adListener, "onRewardStepVerify", 0, 0);
                    callMethod(adListener, "onExtraRewardVerify", 0);
                    callMethod(adListener, "onVideoPlayEnd");
                    callMethod(adListener, "onPageDismiss");
                });
                log("Kuaishou", "ad started");
            }
        });
    }
}
