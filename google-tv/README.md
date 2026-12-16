# Snowfall for Google TV & Android TV (`app.shuv.snowfall.tv`)

A native OpenGL ES 3.0 (60 fps) + 44.1 kHz Stereo DSP **Yule Log, Northern Lights & Winter Screensaver** app for Google TV / Android TV, with full System Ambient Screensaver (`DreamService`) integration.

## Highlights

- **4 Cozy 10-Foot Scenes**:
  - **Yule Log Hearth**: Stacked river-stone fireplace, volumetric FBM roaring flames, 3 glowing charred oak Yule logs, rising ember sparks, knit stockings, flickering brass candles, evergreen mantel garland wired to all 16 light shows, and a frosted 6-pane cabin window showing live snowstorms, Santa stunts, and winter characters outside.
  - **Cabin Window & Hearth**: Panoramic picture-window view over moonlit aurora peaks & snowy valley cabin with a warm crackling stone corner hearth in the foreground.
  - **Aurora Mountain Cabin**: Full-screen 4-curtain Northern Lights, crescent moon, shooting meteors, alpine ridges, fir forest, and glowing valley cabin.
  - **Midnight Pine Skyline**: Classic serene Snowfall Rune arctic night sky, soft aurora ribbons, twinkling stars, and pine skyline.
- **Full Snowfall Rune Feature Parity**:
  - **8 Snow & Weather Modes + Off**: `Flurries`, `Steady`, `Heavy`, `Blizzard`, `Powder puff`, `Diamond dust`, `Snow globe`, and **`INSANE (Whiteout)`** (multi-band squalls, eddies, high-velocity streaks & blowing snow fog!).
  - **16 Christmas Light Show Modes**: `Classic show`, `Gentle twinkle`, `Warm white`, `Candy cane`, `Aurora`, `Snow cascade`, `Rainbow chase`, `Fireplace`, `Star sparkle`, `Christmas bells`, `Grand tour`, `Cyberfrost`, `Peppermint swirl`, `Fire & ice`, `Holiday rave`, and `Meteor shower`.
  - **Santa + Reindeer + All 6 Sleigh Stunts**: Barrel roll, comet fire trail, spinning gift drops, loop-the-loop, double corkscrew + rainbow ribbon, and 4-burst fireworks + gifts — plus dancing penguins, top-hat snowman, and gift-carrying raccoon!
- **Calm Christmas Music & Cozy Fireplace Soundscape** (100% self-contained 44.1 kHz stereo synthesizer + warm cabin hall reverb — zero streaming, zero ads, works offline):
  - **4 Instrument Styles**: *Felt Piano & Strings*, *Celesta & Music Box*, *Cozy Harp & Warm Pad*, *Winter Aurora Drone* (or *Music Off*).
  - **8 Traditional Carols Medley**: *Silent Night*, *O Christmas Tree*, *What Child Is This*, *In the Bleak Midwinter*, *Carol of the Bells (Calm)*, *The First Noel*, *Auld Lang Syne*, *We Wish You a Merry Christmas*.
  - **Independent Stereo Fireplace Crackle & Winter Wind** levels.

## Remote Controls

- **OK / Select / Menu**: Open or close the translucent **Fireside Settings Drawer** (auto-hides after 14s).
- **◀ / ▶** *(when drawer is closed)*: Quick-switch Scene (*Yule Log Hearth* ↔ *Cabin Window & Hearth* ↔ *Aurora Cabin* ↔ *Midnight Skyline*).
- **▲ / ▼** *(when drawer is closed)*: Quick-switch Snow Style (*Flurries* .. *Blizzard* .. **`INSANE`**).
- **Play / Pause**: Pause or resume Christmas music.

## Build & Sideload

```bash
./google-tv/build.sh
adb connect <google-tv-ip>:5555
adb install -r dist/Snowfall-GoogleTV/snowfall-googletv.apk
# Launch immediately:
adb shell am start -n app.shuv.snowfall.tv/.MainActivity
# Optional: set as the Google TV system screensaver (Daydream):
adb shell settings put secure screensaver_components app.shuv.snowfall.tv/.SnowfallDreamService
adb shell settings put secure screensaver_enabled 1
```
