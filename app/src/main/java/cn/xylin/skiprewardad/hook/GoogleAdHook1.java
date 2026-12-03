package cn.xylin.skiprewardad.hook;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.compat.XposedHelpers;

/**
 * Google Mobile Ads (AdMob) rewarded ads.
 *
 * The ad is started normally so the SDK keeps a valid show state, then the
 * shared playback engine fast-forwards the video. If the ad turns out to have
 * no video, the old callback path is used as a fallback.
 */
public class GoogleAdHook1 extends BaseHook {
    private Object defaultReward;
    private Class<?> rewardListenerClass;
    private final Map<Object, Object> fullScreenCallbacks =
            Collections.synchronizedMap(new WeakHashMap<>());

    public GoogleAdHook1(HookEnv env) {
        super(env);
    }

    protected String adClassName() {
        return "com.google.android.gms.ads.rewarded.RewardedAd";
    }

    protected String rewardTag() {
        return "GoogleAd";
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass(adClassName());
        rewardListenerClass = findClass("com.google.android.gms.ads.OnUserEarnedRewardListener");
        if (claza == null || rewardListenerClass == null) {
            return;
        }
        defaultReward = createDefaultReward();

        XposedBridge.hookAllMethods(claza, "setFullScreenContentCallback", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args.length == 1 && param.args[0] != null) {
                    fullScreenCallbacks.put(param.thisObject, param.args[0]);
                }
            }
        });

        XposedBridge.hookAllMethods(claza, "show", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                Object listener = null;
                for (Object arg : param.args) {
                    if (rewardListenerClass.isInstance(arg)) {
                        listener = arg;
                        break;
                    }
                }
                if (listener == null) {
                    return;
                }
                final Object rewardListener = listener;
                final Object ad = param.thisObject;
                final Object callback = fullScreenCallbacks.get(ad);
                watchReward(rewardListener, "onUserEarnedReward");
                AdPlayback.begin(rewardTag(), () -> {
                    callMethod(callback, "onAdShowedFullScreenContent");
                    if (defaultReward != null) {
                        callMethod(rewardListener, "onUserEarnedReward", defaultReward);
                    }
                    callMethod(callback, "onAdDismissedFullScreenContent");
                });
                log(rewardTag(), "ad started");
            }
        });
    }

    private Object createDefaultReward() {
        Class<?> rewardItem = findClass("com.google.android.gms.ads.rewarded.RewardItem");
        if (rewardItem == null) {
            return null;
        }
        try {
            Field field = rewardItem.getDeclaredField("DEFAULT_REWARD");
            field.setAccessible(true);
            Object value = field.get(null);
            if (value != null) {
                return value;
            }
        } catch (Throwable ignored) {
        }
        for (String methodName : new String[] {"createDefault", "getDefault"}) {
            try {
                Method method = rewardItem.getDeclaredMethod(methodName);
                method.setAccessible(true);
                Object value = method.invoke(null);
                if (value != null) {
                    return value;
                }
            } catch (Throwable ignored) {
            }
        }
        if (rewardItem.isInterface()) {
            ClassLoader loader = rewardItem.getClassLoader();
            if (loader == null) {
                loader = GoogleAdHook1.class.getClassLoader();
            }
            return Proxy.newProxyInstance(loader, new Class<?>[] {rewardItem},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "getAmount":
                                return 1;
                            case "getType":
                                return "";
                            case "toString":
                                return "SkipRewardAd";
                            case "hashCode":
                                return System.identityHashCode(proxy);
                            case "equals":
                                return args != null && args.length == 1 && proxy == args[0];
                            default:
                                Class<?> returnType = method.getReturnType();
                                if (returnType == boolean.class) return false;
                                if (returnType == int.class) return 0;
                                if (returnType == long.class) return 0L;
                                if (returnType == float.class) return 0F;
                                if (returnType == double.class) return 0D;
                                if (returnType == short.class) return (short) 0;
                                if (returnType == byte.class) return (byte) 0;
                                if (returnType == char.class) return (char) 0;
                                return null;
                        }
                    });
        }
        try {
            return XposedHelpers.newInstance(rewardItem);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
