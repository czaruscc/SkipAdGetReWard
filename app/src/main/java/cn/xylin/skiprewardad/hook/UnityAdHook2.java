package cn.xylin.skiprewardad.hook;

import java.lang.reflect.Method;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * Unity Ads show-listener API (Unity Ads 4.x).
 */
public class UnityAdHook2 extends UnityAdHook1 {
    public UnityAdHook2(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.unity3d.ads.UnityAds");
        clazb = findClass("com.unity3d.ads.IUnityAdsShowListener");
        Method target = getOpenMethod();
        if (claza == null || clazb == null || target == null
                || !getFakeEnum("com.unity3d.ads.UnityAds$UnityAdsShowCompletionState")) {
            return;
        }

        XposedBridge.hookAllMethods(claza, "show", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (clazb.isInstance(arg)) {
                        listener = arg;
                        return;
                    }
                }
            }
        });

        XposedBridge.hookMethod(target, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                final Object adListener = listener;
                if (adListener == null) {
                    return;
                }
                final String placement = findPlacement(param.args);
                for (int i = 0; i < param.args.length - 1; i++) {
                    if (!(param.args[i] instanceof Boolean)
                            || !(param.args[i + 1] instanceof Boolean)) {
                        continue;
                    }
                    if (((Boolean) param.args[i]) && !((Boolean) param.args[i + 1])) {
                        watchReward(adListener, "onUnityAdsShowComplete");
                        watchAdEnd(adListener, "onUnityAdsShowComplete");
                        AdPlayback.begin("UnityAds", () -> {
                            callMethod(adListener, "onUnityAdsShowStart", placement);
                            callMethod(adListener, "onUnityAdsShowComplete", placement, fakeEnum);
                        });
                        log("UnityAds", "ad started");
                    }
                }
            }
        });
    }

    private String findPlacement(Object[] args) {
        for (Object arg : args) {
            if (arg instanceof String && !((String) arg).isEmpty()) {
                return (String) arg;
            }
        }
        return "rewardedVideo";
    }
}
