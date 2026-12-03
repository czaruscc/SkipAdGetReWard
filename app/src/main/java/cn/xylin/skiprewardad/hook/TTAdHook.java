package cn.xylin.skiprewardad.hook;

import android.os.Bundle;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.compat.XposedHelpers;

/**
 * Pangle / ByteDance (穿山甲) rewarded ads.
 *
 * Instead of relying on private methods inside a specific activity version,
 * this implementation hooks the public load/show API and the concrete
 * TTRewardVideoAd implementation as soon as the SDK loads it.
 */
public class TTAdHook extends BaseHook {
    private Class<?> ttRewardVideoAdClass;
    private Class<?> interactionListenerClass;
    private Class<?> loadListenerClass;
    private Object listener;
    private boolean classLoaderHooked;

    public TTAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        ttRewardVideoAdClass = findClass("com.bytedance.sdk.openadsdk.TTRewardVideoAd");
        interactionListenerClass = findClass(
                "com.bytedance.sdk.openadsdk.TTRewardVideoAd$RewardAdInteractionListener");
        loadListenerClass = findClass(
                "com.bytedance.sdk.openadsdk.TTAdNative$RewardVideoAdListener");
        if (ttRewardVideoAdClass == null) {
            return;
        }

        // Preferred path: the public API implementation is usually present and
        // unobfuscated. Hooking it lets us capture the app's load listener and
        // then the concrete ad object.
        hookNative(findClass("com.bytedance.sdk.openadsdk.TTAdNativeImpl"));
        hookAdClass(findClass("com.bytedance.sdk.openadsdk.TTRewardVideoAdImpl"));

        // Fallback for obfuscated/renamed SDK builds: discover concrete classes
        // while they are being loaded.
        if (!classLoaderHooked) {
            classLoaderHooked = true;
            try {
                XposedHelpers.findAndHookMethod(ClassLoader.class, "loadClass",
                        String.class, boolean.class, new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                String name = (String) param.args[0];
                                if (name == null || !name.startsWith("com.bytedance.sdk.openadsdk.")) {
                                    return;
                                }
                                if (!name.contains("TTRewardVideoAd") && !name.contains("TTAdNative")) {
                                    return;
                                }
                                Object result = param.getResult();
                                if (!(result instanceof Class)) {
                                    return;
                                }
                                Class<?> clazz = (Class<?>) result;
                                if (clazz.isInterface() || clazz == ttRewardVideoAdClass) {
                                    return;
                                }
                                if (name.contains("Native")) {
                                    hookNative(clazz);
                                } else {
                                    hookAdClass(clazz);
                                }
                            }
                        });
            } catch (Throwable throwable) {
                log("Pangle classloader discovery unavailable: " + throwable);
            }
        }
    }

    private void hookNative(Class<?> clazz) {
        if (clazz == null || clazz.isInterface() || isHooked("tt-native:" + clazz.getName())) {
            return;
        }
        XposedBridge.hookAllMethods(clazz, "loadRewardVideoAd", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (isLoadListener(arg)) {
                        hookLoadListener(arg);
                    }
                }
            }
        });
    }

    private void hookAdClass(Class<?> clazz) {
        if (clazz == null || clazz.isInterface() || isHooked("tt-ad:" + clazz.getName())) {
            return;
        }
        XposedBridge.hookAllMethods(clazz, "setRewardAdInteractionListener", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (isInteractionListener(arg)) {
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
                final Object ad = param.thisObject;
                watchReward(adListener, "onRewardArrived", "onRewardVerify");
                watchAdEnd(adListener, "onAdClose");
                AdPlayback.begin("Pangle", () -> deliverReward(adListener, ad));
                log("Pangle", "ad started");
            }
        });
    }

    private boolean isInteractionListener(Object value) {
        if (value == null) {
            return false;
        }
        if (interactionListenerClass != null) {
            return interactionListenerClass.isInstance(value);
        }
        return value.getClass().getName().contains("RewardAdInteractionListener");
    }

    private boolean isLoadListener(Object value) {
        if (value == null) {
            return false;
        }
        if (loadListenerClass != null) {
            return loadListenerClass.isInstance(value);
        }
        return value.getClass().getName().contains("RewardVideoAdListener");
    }

    private void hookLoadListener(Object loadListener) {
        Class<?> clazz = loadListener.getClass();
        if (isHooked("tt-load:" + clazz.getName())) {
            return;
        }
        XposedBridge.hookAllMethods(clazz, "onRewardVideoAdLoad", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                for (Object arg : param.args) {
                    if (arg != null && ttRewardVideoAdClass.isInstance(arg)) {
                        hookAdClass(arg.getClass());
                    }
                }
            }
        });
    }

    private void deliverReward(Object adListener, Object ad) {
        callMethod(adListener, "onAdShow");
        callMethod(adListener, "onAdVideoBarClick");
        callMethod(adListener, "onRewardVerify", true, 1, "reward", 0, "");
        callMethod(adListener, "onRewardVerify", true, 1, "reward", 0);
        callMethod(adListener, "onRewardVerify", true, 1, "reward");

        Bundle bundle = new Bundle();
        bundle.putBoolean("callback_extra_key_reward_valid", true);
        bundle.putBoolean("callback_extra_key_video_complete_reward", true);
        bundle.putInt("callback_extra_key_reward_type", 0);
        callMethod(adListener, "onRewardArrived", true, 0, bundle);

        callMethod(adListener, "onVideoComplete");
        callMethod(adListener, "onVideoComplete", ad);
        callMethod(adListener, "onAdClose");
        callMethod(adListener, "onAdClose", ad);
    }
}
