package cn.xylin.skiprewardad.hook;

import java.util.HashMap;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * Tencent GDT rewarded video ad (legacy RewardVideoAD).
 *
 * The old hook intercepted loadAD() and called onError() as part of the fake
 * success path. That made most apps believe the ad had failed. We now let the
 * real load happen and only replace show().
 */
public class GdtAdHook2 extends BaseHook {
    private Object listener;

    public GdtAdHook2(HookEnv env) {
        super(env);
    }

    @Override
    protected void runHook() throws Throwable {
        claza = findClass("com.qq.e.ads.rewardvideo.RewardVideoAD");
        clazb = findClass("com.qq.e.ads.rewardvideo.RewardVideoADListener");
        if (claza == null || clazb == null) {
            return;
        }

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
        XposedBridge.hookAllMethods(claza, "setRewardVideoAdListener", capture);
        XposedBridge.hookAllMethods(claza, "setListener", capture);

        XposedBridge.hookAllMethods(claza, "loadAD", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (listener == null) {
                    listener = getFieldByExactType(param.thisObject, clazb);
                }
            }
        });

        XposedBridge.hookAllMethods(claza, "show", new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (listener == null) {
                    listener = getFieldByExactType(param.thisObject, clazb);
                }
                if (listener == null) {
                    return;
                }
                callMethod(listener, "onADShow");
                callMethod(listener, "onReward");
                callMethod(listener, "onReward", new HashMap<String, Object>());
                callMethod(listener, "onVideoComplete");
                callMethod(listener, "onADClose");
                param.setResult(null);
                log("GDT", "reward delivered");
            }
        });
    }
}
