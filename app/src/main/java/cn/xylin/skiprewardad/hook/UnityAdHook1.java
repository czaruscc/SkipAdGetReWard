package cn.xylin.skiprewardad.hook;

import java.lang.reflect.Method;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * Legacy Unity Ads listener API (Unity Ads 3.x / early 4.x).
 */
public class UnityAdHook1 extends BaseHook {
    protected Object listener;
    protected Object fakeEnum;

    public UnityAdHook1(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.unity3d.ads.properties.AdsProperties");
        clazb = findClass("com.unity3d.ads.IUnityAdsListener");
        Method target = getOpenMethod();
        if (claza == null || clazb == null || target == null
                || !getFakeEnum("com.unity3d.ads.UnityAds$FinishState")) {
            return;
        }

        XC_MethodHook listenerHook = new XC_MethodHook() {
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
        XposedBridge.hookAllMethods(claza, "setListener", listenerHook);
        XposedBridge.hookAllMethods(claza, "addListener", listenerHook);

        XposedBridge.hookMethod(target, new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                final Object adListener = listener;
                if (adListener == null) {
                    return;
                }
                for (int i = 0; i < param.args.length - 1; i++) {
                    if (!(param.args[i] instanceof Boolean)
                            || !(param.args[i + 1] instanceof Boolean)) {
                        continue;
                    }
                    if (((Boolean) param.args[i]) && !((Boolean) param.args[i + 1])) {
                        watchReward(adListener, "onUnityAdsFinish");
                        watchAdEnd(adListener, "onUnityAdsFinish");
                        AdPlayback.begin("UnityAds-legacy", () -> {
                            callMethod(adListener, "onUnityAdsReady", "rewardedVideo");
                            callMethod(adListener, "onUnityAdsStart", "rewardedVideo");
                            callMethod(adListener, "onUnityAdsFinish", "rewardedVideo", fakeEnum);
                        });
                        log("UnityAds-legacy", "ad started");
                    }
                }
            }
        });
    }

    protected boolean getFakeEnum(String className) {
        Class<?> clazz = findClass(className);
        if (clazz == null || !clazz.isEnum()) {
            return false;
        }
        for (Object value : clazz.getEnumConstants()) {
            if ("COMPLETED".equals(value.toString())) {
                fakeEnum = value;
                return true;
            }
        }
        return false;
    }

    protected Method getOpenMethod() {
        Class<?> clazz = findClass("com.unity3d.services.ads.api.AdUnit");
        if (clazz == null) {
            return null;
        }
        Method target = null;
        for (Method method : clazz.getDeclaredMethods()) {
            if (!"open".equals(method.getName())) {
                continue;
            }
            if (target == null
                    || target.getParameterTypes().length < method.getParameterTypes().length) {
                target = method;
            }
        }
        if (target != null) {
            target.setAccessible(true);
        }
        return target;
    }
}
