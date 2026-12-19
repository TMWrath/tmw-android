# T.M. Wrath

Choose a single piece of artwork, a live design or a repeating pattern for your Android wallpaper. T.M. Wrath works on its own or alongside **Elysium Home**.

## Static · Frame the artwork

![Dunes, Neon Stream and Aurora Stormy shown side by side](docs/gallery/static.jpg)

*From left: Dunes, Neon Stream and Aurora Stormy. These are crops of the bundled artwork.*

Open **Static** and tap a design. Leave **Tiling** off to fill the screen with one image. Use **Zoom** (100–200%) to move closer, then **Horizontal position** to choose which part stays in view. For example, zoom in on *Neon Stream* and move the rings to one side to leave space for icons.

## Animated · Live designs

The cards move right in the gallery. Open a design for a larger preview.

**E.373 — Home On · Lock Off** lights up when you unlock your device and goes dark when you lock it. The loop below demonstrates both states using the original artwork. On your phone, the light responds to the lock state rather than a timer.

![E.373 fading from its illuminated home state to its dark lock state and back](docs/gallery/e373.gif)

**Eden Aura** renders drifting smoke in real time. Open **Appearance → Accent color** and tap a swatch to see the smoke change color. Save the design to use that shade in its gallery preview. If you use Elysium Home, you can also use that accent as the starting point for your launcher theme.

## Tiles · Build a repeating pattern

![The Beast Pattern in a two-column portrait grid beside The Beast Outline in a four-column landscape grid](docs/gallery/tiles.png)

*Pattern examples made from the bundled tiles: The Beast Pattern (2 × 3) and The Beast Outline (4 × 3).*

Open **Tiles** and choose a pattern. Tiling starts on. Under **Portrait grid** and **Landscape grid**, set **Columns** and **Rows** separately, from 1 to 8 each. More columns and rows make each repeat smaller. Try 2 × 3 upright and 3 × 2 sideways to keep the motifs roughly the same shape as you rotate the phone.

You can also turn **Tiling** on for artwork from **Static** to repeat it instead of cropping it.

## Save or apply

- **Reset this design's draft** returns the preview to its defaults.
- **Save design settings** remembers your changes for that design. If it's already active, saving updates the wallpaper too.
- **Preview and apply with Android** opens the system preview. Confirm there to switch designs. Android controls which screens you can select.

## Elysium Home · Companion theming

![T.M. Wrath gallery screenshot showing the Elysium Home · Color Match status below the tabs](docs/gallery/color-match.png)

*The status below the tabs shows when Elysium Home is connected and Color Match is on.*

**Use your wallpaper to theme Elysium Home**

1. In Elysium Home, open **Theme → Global → Wallpaper colors** and turn on **Match wallpaper colors**.
2. In T.M. Wrath, choose a design. For a specific color, open **Animated → Eden Aura** and pick an accent.
3. Tap **Preview and apply with Android** and apply it to the **home screen**. A lock-screen-only change won't retheme the launcher.

On Android 8.1 and later, Elysium reads the home wallpaper colors from Android and derives an accent and surface tint. Image designs supply colors from the artwork. Eden Aura reports your chosen accent directly. Turn matching off in Elysium to choose launcher colors manually.

**Use Elysium’s theme in T.M. Wrath**

The companion connection also works in the other direction. T.M. Wrath reads Elysium’s current accent and surface colors for its tabs, controls and panels. This works with a manual launcher theme too. Without a compatible Elysium Home installation, the app uses silver on near-black.

## Build

Use JDK 21, Android SDK 35 and the included Gradle wrapper. Set `ANDROID_HOME` or configure `local.properties` locally.

```sh
./gradlew :wallpaper:testDebugUnitTest :wallpaper:assembleDebug
```

The APK is `wallpaper/build/outputs/apk/debug/wallpaper-debug.apk`. Android 7.0 or newer is required. Gradle uses the standard local Android debug key by default. For an in-place development update set `TMW_DEBUG_KEYSTORE` to the original Android debug keystore outside the checkout. Verify the certificate before installing. Never commit signing material.

## Source and credits

Standalone snapshot of `aphelion-launcher`’s `:wallpaper` module at `5d6ab8196e1a3bf8baf87e0141f7741ac8221a8f` plus the T.M. Wrath redesign and live gallery previews. Earlier history remains in the launcher repository. Eden Aura uses the edenAudio renderer design. [Tinos Regular](wallpaper/src/main/assets/fonts/Tinos-OFL.txt) is bundled under the SIL Open Font License.