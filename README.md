# SkipAdGetReWard

This is my fork of [LinYuLuo/SkipRewardAd](https://github.com/LinYuLuo/SkipRewardAd).
The original module skips rewarded video ads and gives you the reward. This fork
keeps that idea but updates it for current Android and the new Xposed API.

I mostly fixed the things that stopped working and added support for a few newer
SDKs. It's still GPL-2.0, same as the original.

## What I changed

- Moved to libxposed API 102. The old API 82 version doesn't build on current
  Android Studio anymore.
- Updated the build: AGP 9.5.3, Gradle 9.6, JDK 21, SDK 37.
- Rewarded ads now actually open. The module fast-forwards the ad video
  (MediaPlayer, VideoView, ExoPlayer, IjkPlayer), so the SDK finishes the view
  and gives the reward itself. The old fake callbacks are only a fallback for
  ads without a video.
- Fixed Google AdMob: the `== null` bug and the `RewardedAd.load()` skip that
  stopped `onAdLoaded` from firing.
- Fixed GDT: it no longer calls `onError()` on success.
- Made Pangle less fragile by using the public load/show API instead of private
  Activity methods.
- Added Google Rewarded Interstitial, Vungle 7+, Unity Ads 4.x and the newer
  AppLovin `MaxReward`.
- Small fixes for Mintegral, Sigmob and callback signatures.

## Building

You need JDK 21 and Android SDK 37.

```bash
gradlew.bat :app:assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/app-debug.apk`. For release use
`gradlew.bat :app:assembleRelease`; the release APK is unsigned, so sign it
yourself.

## Install

Install the APK, enable the module in LSPosed, add the apps you want, and restart
them. If something doesn't work, check the LSPosed log under `SkipRewardAd`.

## Supported networks

Google AdMob (rewarded and rewarded interstitial), AppLovin MAX, GDT, Pangle,
Kuaishou, Mintegral, Sigmob, Unity Ads, Vungle, Baidu and Leyou Fusion. Baidu and
Fusion are best-effort.

## Notes

This only works with a current LSPosed that supports libxposed API 101/102. Old
EdXposed/TaiChi won't work. It also won't help if the app verifies the view on
its own server. And it's for testing/educational use — ads pay for the apps.

Original project: [LinYuLuo/SkipRewardAd](https://github.com/LinYuLuo/SkipRewardAd).
