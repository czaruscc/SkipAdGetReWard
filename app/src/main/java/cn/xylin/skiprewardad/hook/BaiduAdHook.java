package cn.xylin.skiprewardad.hook;

import java.lang.reflect.Field;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * Baidu rewarded ads.
 */
public class BaiduAdHook extends BaseHook {
    public BaiduAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.baidu.mobads.sdk.api.RewardVideoAd");
        if (claza == null) {
            return;
        }

        XposedBridge.hookAllMethods(claza, "show", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                final Object adListener = findListener(param.thisObject);
                if (adListener == null) {
                    return;
                }
                watchReward(adListener, "onRewardVerify");
                watchAdEnd(adListener, "onAdClose");
                AdPlayback.begin("Baidu", () -> {
                    callMethod(adListener, "onRewardVerify", true);
                    callMethod(adListener, "playCompletion");
                    callMethod(adListener, "onAdClose", 1F);
                    callMethod(adListener, "onAdClose");
                });
                log("Baidu", "ad started");
            }
        });
    }

    private Object findListener(Object ad) {
        Object listener = getFieldByTypeSuffix(ad, "RewardVideoAdListener");
        if (listener == null) {
            listener = getFieldByTypeSuffix(ad, "ScreenVideoAdListener");
        }
        if (listener != null) {
            return listener;
        }
        try {
            for (Field field : ad.getClass().getDeclaredFields()) {
                if (!field.getType().getName().startsWith("com.baidu.mobads.sdk.internal.")) {
                    continue;
                }
                field.setAccessible(true);
                Object internal = field.get(ad);
                if (internal == null) {
                    continue;
                }
                listener = getFieldByTypeSuffix(internal, "RewardVideoAdListener");
                if (listener == null) {
                    listener = getFieldByTypeSuffix(internal, "ScreenVideoAdListener");
                }
                if (listener != null) {
                    return listener;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
