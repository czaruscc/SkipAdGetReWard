package cn.xylin.skiprewardad;

import cn.xylin.skiprewardad.compat.XposedBridge;
import cn.xylin.skiprewardad.hook.AdPlayback;
import cn.xylin.skiprewardad.hook.ApplovinAdHook;
import cn.xylin.skiprewardad.hook.BaiduAdHook;
import cn.xylin.skiprewardad.hook.BaseHook;
import cn.xylin.skiprewardad.hook.FusionAdHook;
import cn.xylin.skiprewardad.hook.GdtAdHook1;
import cn.xylin.skiprewardad.hook.GdtAdHook2;
import cn.xylin.skiprewardad.hook.GoogleAdHook1;
import cn.xylin.skiprewardad.hook.GoogleRewardedInterstitialAdHook;
import cn.xylin.skiprewardad.hook.KsAdHook;
import cn.xylin.skiprewardad.hook.MintegralAdHook;
import cn.xylin.skiprewardad.hook.SigmobAdHook;
import cn.xylin.skiprewardad.hook.TTAdHook;
import cn.xylin.skiprewardad.hook.UnityAdHook1;
import cn.xylin.skiprewardad.hook.UnityAdHook2;
import cn.xylin.skiprewardad.hook.VungleAdHook;
import cn.xylin.skiprewardad.hook.VungleNewAdHook;

/**
 * Installs every supported ad hook independently. A failure in one SDK must
 * never prevent the remaining networks from being hooked.
 */
public final class HookManager {
    private HookManager() {
    }

    public static void install(HookEnv env) {
        AdPlayback.install(env);
        BaseHook[] hooks = new BaseHook[] {
                new GoogleAdHook1(env),
                new GoogleRewardedInterstitialAdHook(env),
                new ApplovinAdHook(env),
                new GdtAdHook1(env),
                new GdtAdHook2(env),
                new TTAdHook(env),
                new BaiduAdHook(env),
                new SigmobAdHook(env),
                new MintegralAdHook(env),
                new UnityAdHook1(env),
                new UnityAdHook2(env),
                new KsAdHook(env),
                new VungleAdHook(env),
                new VungleNewAdHook(env),
                new FusionAdHook(env)
        };
        for (BaseHook hook : hooks) {
            try {
                hook.install();
            } catch (Throwable throwable) {
                XposedBridge.log(throwable);
            }
        }
    }
}
