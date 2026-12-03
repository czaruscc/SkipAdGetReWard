package cn.xylin.skiprewardad.hook;

import cn.xylin.skiprewardad.HookEnv;

/**
 * Google rewarded interstitial ads use the same listener and callback types
 * as rewarded ads, only the ad class differs.
 */
public class GoogleRewardedInterstitialAdHook extends GoogleAdHook1 {
    public GoogleRewardedInterstitialAdHook(HookEnv env) {
        super(env);
    }

    @Override
    protected String adClassName() {
        return "com.google.android.gms.ads.rewardedinterstitial.RewardedInterstitialAd";
    }

    @Override
    protected String rewardTag() {
        return "GoogleRewardedInterstitialAd";
    }
}
