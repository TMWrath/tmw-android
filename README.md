# T.M. Wrath

Android wallpaper gallery and live wallpaper service (`com.tmwrath.tmw`). Browse static artwork, animated designs and tile patterns. The Animated gallery runs Eden Aura in its saved accent and fades between E.373’s Home On and Lock Off frames. Browsing does not apply a wallpaper.

## Build

Use JDK 21, Android SDK 35 and the included Gradle wrapper. Set `ANDROID_HOME` or configure `local.properties` locally.

```sh
./gradlew :wallpaper:testDebugUnitTest :wallpaper:assembleDebug
```

The APK is `wallpaper/build/outputs/apk/debug/wallpaper-debug.apk`. Android 7.0 or newer is required. Gradle uses the standard local Android debug key by default. For an in-place development update set `TMW_DEBUG_KEYSTORE` to the original Android debug keystore outside the checkout. Verify the certificate before installing. Never commit signing material.

## Elysium Home

No launcher checkout is required. The app reads Elysium’s optional theme provider and falls back to silver when unavailable. In the other direction, Elysium’s **Match wallpaper colors** setting follows system wallpaper colors through Android. E.373’s gallery loop is a demonstration; the live service responds to device lock state.

## Source and credits

Standalone snapshot of `aphelion-launcher`’s `:wallpaper` module at `5d6ab8196e1a3bf8baf87e0141f7741ac8221a8f` plus the T.M. Wrath redesign and live gallery previews. Earlier history remains in the launcher repository. Eden Aura uses the edenAudio renderer design. [Tinos Regular](wallpaper/src/main/assets/fonts/Tinos-OFL.txt) is bundled under the SIL Open Font License.
