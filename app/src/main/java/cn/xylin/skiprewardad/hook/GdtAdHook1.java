package cn.xylin.skiprewardad.hook;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.compat.XposedHelpers;

/**
 * Tencent GDT Tangram rewarded ad (newer com.qq.e.tg package).
 */
public class GdtAdHook1 extends BaseHook {
    private Object listener;
    private Object rewardResult;

    public GdtAdHook1(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.qq.e.tg.rewardAD.TangramRewardAD");
        clazb = findClass("com.qq.e.tg.rewardAD.TangramRewardADListener");
        if (claza == null || clazb == null) {
            return;
        }
        rewardResult = createRewardResult();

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
        XposedBridge.hookAllMethods(claza, "setRewardAdListener", capture);
        XposedBridge.hookAllMethods(claza, "setListener", capture);
        XposedBridge.hookAllMethods(claza, "setTangramRewardAdListener", capture);

        XposedBridge.hookAllMethods(claza, "show", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (listener == null) {
                    listener = getFieldByExactType(param.thisObject, clazb);
                }
                final Object adListener = listener;
                if (adListener == null) {
                    return;
                }
                watchReward(adListener, "onReward");
                watchAdEnd(adListener, "onADClose");
                AdPlayback.begin("GDT-Tangram", () -> {
                    callMethod(adListener, "onADShow");
                    callMethod(adListener, "onReward");
                    if (rewardResult != null) {
                        callMethod(adListener, "onReward", rewardResult);
                    }
                    callMethod(adListener, "onVideoComplete");
                    callMethod(adListener, "onADClose");
                });
                log("GDT-Tangram", "ad started");
            }
        });
    }

    private Object createRewardResult() {
        String[] names = {
                "com.qq.e.tg.rewardAD.RewardResult",
                "com.qq.e.tg.rewardAD.TangramRewardResult"
        };
        for (String name : names) {
            Class<?> clazz = findClass(name);
            if (clazz == null) {
                continue;
            }
            try {
                return XposedHelpers.newInstance(clazz);
            } catch (Throwable ignored) {
            }
        }
        return null;
    }
}
