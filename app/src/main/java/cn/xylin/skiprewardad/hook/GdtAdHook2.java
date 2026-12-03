package cn.xylin.skiprewardad.hook;

import java.util.HashMap;

import cn.xylin.skiprewardad.HookEnv;
import cn.xylin.skiprewardad.compat.XC_MethodHook;
import cn.xylin.skiprewardad.compat.XposedBridge;

/**
 * Tencent GDT rewarded video ad (legacy RewardVideoAD).
 *
 * The ad is started for real and the shared playback engine skips the video.
 * The previous fake callbacks are kept only as a fallback for non-video ads.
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
                final Object adListener = listener;
                if (adListener == null) {
                    return;
                }
                watchReward(adListener, "onReward");
                watchAdEnd(adListener, "onADClose");
                AdPlayback.begin("GDT", () -> {
                    callMethod(adListener, "onADShow");
                    callMethod(adListener, "onReward");
                    callMethod(adListener, "onReward", new HashMap<String, Object>());
                    callMethod(adListener, "onVideoComplete");
                    callMethod(adListener, "onADClose");
                });
                log("GDT", "ad started");
            }
        });
    }
}
