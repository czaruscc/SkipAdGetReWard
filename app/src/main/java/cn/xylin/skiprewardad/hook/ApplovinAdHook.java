package cn.xylin.skiprewardad.hook;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * AppLovin MAX rewarded ads.
 *
 * Newer MAX SDKs expose MaxReward in com.applovin.mediation, while older ones
 * only had com.applovin.impl.mediation.MaxRewardImpl. Both are supported.
 */
public class ApplovinAdHook extends BaseHook {
    private Object listener;
    private Object defaultReward;

    public ApplovinAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.applovin.mediation.ads.MaxRewardedAd");
        if (claza == null) {
            return;
        }
        defaultReward = createDefaultReward();

        XposedBridge.hookAllMethods(claza, "setListener", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length == 1 && param.args[0] != null) {
                    listener = param.args[0];
                }
            }
        });

        XposedBridge.hookAllMethods(claza, "showAd", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (listener == null) {
                    return;
                }
                Object ad = param.thisObject;
                callMethod(listener, "onRewardedVideoStarted", ad);
                callMethod(listener, "onUserRewarded", ad, defaultReward);
                callMethod(listener, "onRewardedVideoCompleted", ad);
                callMethod(listener, "onAdHidden", ad);
                param.setResult(null);
                log("AppLovin", "reward delivered");
            }
        });
    }

    private Object createDefaultReward() {
        Class<?> maxReward = findClass("com.applovin.mediation.MaxReward");
        Object reward = callStaticCreateDefault(maxReward);
        if (reward != null) {
            return reward;
        }
        reward = callStaticCreateDefault(findClass("com.applovin.impl.mediation.MaxRewardImpl"));
        if (reward != null) {
            return reward;
        }
        if (maxReward != null && maxReward.isInterface()) {
            ClassLoader loader = maxReward.getClassLoader();
            if (loader == null) {
                loader = ApplovinAdHook.class.getClassLoader();
            }
            return Proxy.newProxyInstance(loader, new Class<?>[] {maxReward},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "getAmount":
                                return 1;
                            case "getLabel":
                                return "";
                            case "toString":
                                return "SkipRewardAd";
                            case "hashCode":
                                return System.identityHashCode(proxy);
                            case "equals":
                                return args != null && args.length == 1 && proxy == args[0];
                            default:
                                return null;
                        }
                    });
        }
        return null;
    }

    private Object callStaticCreateDefault(Class<?> clazz) {
        if (clazz == null) {
            return null;
        }
        try {
            Method method = clazz.getDeclaredMethod("createDefault");
            method.setAccessible(true);
            return method.invoke(null);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
