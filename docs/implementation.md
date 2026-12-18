# Building and changing Snowfall

**TL;DR** Use the [build table](#build-test-and-run) to test your platform. The Standard desktop apps share a C++17 engine. Rune uses Rust and wgpu on Linux, macOS and Windows. The browser screensaver uses local JavaScript. The [TV app](#from-the-installer-to-the-tv) uses Java and OpenGL ES 3.0.

<!-- wtfm:revision -->
> Documents **v1.5.0** (`291b721`) · Doc revision **8** · Updated 2026-12-16
> Latest change: Traced macOS and Windows Rune storage, IPC, CI checks and local verification.
<!-- /wtfm:revision -->

## From display to overlay

In the Standard desktop apps, each display has its own simulation. The platform code reads window positions and creates a transparent surface. The software renderer draws the snow, lights and sleigh directly into a pixel buffer.

```mermaid
flowchart TD
    W[Win32] --> L[Display layout]
    M[AppKit and Core Graphics] --> L
    H[Wayland and Hyprland] --> L
    L --> S[One Storm per display]
    P[Menu or launcher] --> O[Shared options]
    O --> S
    S --> C[Canvas]
    C --> D[Native overlay]
```

| Path | Responsibility |
| --- | --- |
| `src/snow.hpp` | Window clipping, drift depth and visit scheduling |
| `src/paint.hpp` | Pixel compositing, evergreen cache and drift rendering |
| `src/modes.hpp` | Mode names, Linux command keys and saved preferences |
| `src/lights.hpp` and `src/weather.hpp` | Light choreography, particle motion and flake drawing |
| `src/sleigh.hpp` and `src/parade.hpp` | Sleigh stunts, gift physics and the winter cast |
| `saver/` | Offline start page, WebGL2 scene, Canvas fallback and Santa overlay |
| `src/windows.cpp` | Layered windows, taskbar menu and registry preferences |
| `src/mac.mm` | Nonactivating panels, menu bar and user defaults |
| `src/linux.cpp` and `src/hypr.hpp` | Layer surfaces, buffers, launcher commands and Hyprland layout |
| `snowfall-rune/` | GPU-accelerated Rust/wgpu overlay, native tray menu and screensaver for Linux, macOS and Windows ([notes](../snowfall-rune/README.md)) |
| `google-tv/installer/` | Java desktop installer, TV discovery and simulated ADB tests |
| `google-tv/app/` | Android launcher, screensaver service, rendering, sound, preferences and JVM tests |
| `linux/` | Launcher, layer-shell protocol and packaged instructions |
| `updater/` | Go helper, release signer, package validation and replacement tests |
| `tests/` | Engine, layout, icon and native platform checks |
| `build/` and `dist/` | Local build files and runnable outputs |
| `docs/` | User guide, implementation notes, checks and mockups |

## From the installer to the TV

```mermaid
flowchart TD
    A[Manual address or attached device] --> C[Check TV]
    B[ADB discovery] --> C
    C --> D{Authorized TV?}
    D -->|No| E[Stop and check the target]
    D -->|Yes| F[Build local debug APK]
    F --> G{Same ADB connection?}
    G -->|No| E
    G -->|Yes| H[Install on the checked transport]
    H --> I[MainActivity]
    I --> J[Saved TV preferences]
    J --> K[SnowfallDreamService]
```

`SnowfallInstaller.java` combines `adb devices -l` with `adb mdns services`. It ignores pairing services and checks for the Leanback or television feature. It records the device address, label and ADB transport ID. Before `install -r`, it checks the selected device again. Installation and optional launch use that transport ID. The [TV guide](../google-tv/README.md) covers local pairing and recovery.

`MainActivity` and `SnowfallDreamService` use the same preferences. The app handles the remote in `TvHudOverlay`. The screensaver dismisses on input and leaves the volume keys available. `SnowSimulation` supplies the moving objects. `SnowfallRenderer` and `GlShaders` draw the outdoor scene, room and fire. `HolidayAudioEngine` generates stereo music, wind and fire sounds locally.

## One frame

```mermaid
flowchart LR
    A[Window scan] --> B[snow::layout]
    B -->|Visible edges| C[Storm::setRoofs]
    C --> D[Storm::step]
    D --> E[Canvas::draw]
    B -->|Fullscreen| F[Hide this overlay]
```

The window scan runs less often than the animation. The nominal intervals are 140 ms on Windows, 150 ms on macOS and 350 ms on Linux. A ridge can lag behind a fast drag.

The layout code clips each window top against nearer windows. A bank keeps its age while its window ID remains in the visible set. The bottom bank can grow to the smaller of 2% of the usable height and 30 scaled pixels.

Windows uses transparent, nonactivating layered windows. Mac panels ignore mouse events. Wayland surfaces have an empty input region and request no keyboard input.

On Hyprland, `hypr::layout` checks the fullscreen flag for visible clients and estimates stacking from floating state and focus history. Without Hyprland data, the layer still draws on compatible Wayland desktops. Window ridges and automatic fullscreen hiding need that data. There is no X11 backend.

## Preferences and local data

The defaults are steady snow, ridges, evergreens, the classic show, sleigh visits, stunts and winter characters. Potato mode starts off. `Options::pack` keeps the original low bits readable. The original gentle twinkle setting maps to light mode 1. Higher bits store extra styles and opt-outs. Each display picks the time and choreography of its next visit once per event.

| Platform | Storage |
| --- | --- |
| Windows Standard | `Settings` under `HKEY_CURRENT_USER\Software\Snowfall` |
| Windows Rune GPU | `%APPDATA%\Snowfall\settings` and `rune-presets` (control state in `%LOCALAPPDATA%\Snowfall`) |
| macOS Standard | `settings` in the `local.snowfall.desktop` defaults domain |
| macOS Rune GPU | `~/Library/Application Support/Snowfall/settings` and `rune-presets` (or `$XDG_CONFIG_HOME/snowfall`) |
| Linux (Standard and Rune) | `$XDG_CONFIG_HOME/snowfall/settings`, normally `~/.config/snowfall/settings` |
| Google TV and Android TV | `snowfall_tv_prefs` in the app's Android shared preferences |

Rune writes a Standard-compatible value to `settings`. Whiteout becomes Blizzard. Light modes 11 through 15 become Grand tour. Rune saves the full value in `rune-presets` if a fallback is necessary. It restores the extra choices only if the compatible value still matches `settings`. This lets a change from Standard take precedence.

The Linux launcher uses the current Wayland session. Check `WAYLAND_DISPLAY` and `XDG_RUNTIME_DIR` if it cannot connect. The runtime directory holds `snowfall.sock`, its lock and the background log `snowfall.log`. The app uses `HYPRLAND_INSTANCE_SIGNATURE` to locate the compositor socket. On macOS, Rune places `snowfall.sock` in a private per-user `$TMPDIR/snowfall-<uid>` folder and scopes desktop snow to each display's `NSScreen.visibleFrame` work area while keeping screensaver mode full screen. On Windows, Rune uses a single-instance mutex and an authenticated localhost UDP control channel in `%LOCALAPPDATA%\Snowfall`. Snowfall reads window metadata in memory. It saves neither screen images nor window lists.

## Build, test and run

For desktop builds, install Go 1.26.x for the native update helper and put `go` on your PATH. See [automatic updates](updates.md) for verification and release setup. Run the commands from the source root. Each C++ build runs the shared engine tests first.

| System | Prerequisites | Build and check | Start |
| --- | --- | --- | --- |
| Windows 11 x64 | Visual Studio 2022 Build Tools, Desktop development with C++ and a Windows SDK | In Command Prompt, run `build-windows.cmd` then `test-windows.cmd` | Open `dist\Snowfall.exe` |
| macOS 14 or later | Xcode Command Line Tools and a graphical session | Run `./build-mac.sh` then `./test-mac.sh` | Open `dist/Snowfall.app` |
| Omarchy Linux | C and C++17 compilers, pkgconf, Wayland client headers and scanner, wayland-protocols and nlohmann-json | Run `./build-linux.sh` | In `dist/Snowfall-Omarchy`, run `./snowfall` |

The [TV kit](../google-tv/README.md#get-the-tv-kit) needs JDK 17 or 21, Android SDK Platform 35 and Build Tools 35.0.0. Its minimum Android API level is 26. From the root, run `./google-tv/test-installer.sh` for the installer fixtures. Run `./google-tv/build.sh` for the JVM tests and both APK variants. From `google-tv`, run `./gradlew lintDebug` for Android lint. Only the local debug variant is ready to sideload. The release variant is unsigned.

The Windows build links the C++ runtime statically. The Mac build targets the host architecture. A Linux build produces a launcher, one native client, its updater and a version marker. Each [Linux download](https://github.com/joshua-builds-stuff/snowfall/releases/latest) bundles both ARM64 and x86-64.

[`snowfall-rune`](../snowfall-rune/README.md) provides a GPU-accelerated Rust/wgpu edition for Linux (Wayland and Vulkan, built with `./snowfall-rune/build.sh` into `dist/Snowfall-Rune/snowfall`), macOS 14+ ARM64 (Metal, `Snowfall-Rune.app`) and Windows 11 x64 (DirectX 12 or Vulkan, `Snowfall-Rune-Windows-x64.exe`). Build and test it from `snowfall-rune/` with `cargo clippy --locked --all-targets -- -D warnings`, `cargo test --locked` and `cargo build --locked --release`. On Linux it shares `$XDG_CONFIG_HOME/snowfall/settings`, the Unix control socket and the common launcher commands with the C++ build. On macOS and Windows it provides a native menu bar or system tray icon, a **Run screensaver** action and the [extra scene controls](usability.md#choose-the-lights).

## Release signing

Releases up to and including v1.5.0 are unsigned on Windows and ad hoc signed on macOS. The release workflow can sign later ones. Signing runs only for a `v*` tag and only for a platform whose variable below is set. Every other build skips the signing jobs and packages the same unsigned files as before.

```mermaid
flowchart TD
    A[Build and test jobs] --> B{Version tag and signing configured?}
    B -->|No| P[Package unsigned builds]
    B -->|Yes| C[Approve the sign job]
    C --> D[macOS: Developer ID, hardened runtime, notarize, staple]
    C --> E[Windows: one SignPath request, approved in SignPath]
    E --> F[Verify Authenticode on Windows]
    D --> G[Package signed builds, SHA256SUMS]
    F --> G
    G --> H[Approve the publish job]
    H --> I[Sign the update manifest and publish]
```

| Step | What happens |
| --- | --- |
| Build jobs | Unchanged, and they hold no signing credentials. Each macOS job also signs a throwaway copy ad hoc with the hardened runtime and runs it, so `sign-mac.sh` is exercised on every build. |
| `sign` | Runs in the protected `snowfall-release` environment on a macOS runner. `sign-mac.sh` signs nested executables first, then the bundle, with the hardened runtime and a secure timestamp. Snowfall needs no entitlements. `notarize-mac.sh` submits each app to Apple, staples the ticket, checks it with `codesign`, `stapler` and `spctl`, and writes the final ZIP from the stapled app. For Windows, the job uploads the executables as one artifact and submits one SignPath request. |
| `windows-signed` | On a Windows runner, checks each returned executable: a valid Authenticode signature from SignPath Foundation with a timestamp, product name Snowfall, the release version and a smoke run. It also runs the updater's own acceptance test. |
| `package` | Replaces the unsigned files with the signed ones before it computes `SHA256SUMS` and checks the four auto-updated packages. It fails if an expected signed file is missing. |
| `publish` | Unchanged. It signs the update manifest and creates the release. |

A release needs two approvals in GitHub, in this order: the `sign` job, then the `publish` job. Once SignPath is configured, the Windows signing request also needs an approval in SignPath between the two. The `sign` job waits up to four hours for it.

`SIGN_AUTO_UPDATED_PACKAGES` at the top of the workflow decides whether `Snowfall.exe` and `Snowfall-macOS-arm64.zip` are signed. It starts as `'false'` because [existing installs need a bridge release first](updates.md#moving-an-existing-install-to-signed-builds). The Rune GPU downloads are signed whenever their platform is configured.

| Name | Kind | Purpose |
| --- | --- | --- |
| `APPLE_TEAM_ID` | Repository variable | Turns macOS signing on. The team ID, `W9U4FBUB9Q`. |
| `APPLE_DEVELOPER_ID_P12_BASE64`, `APPLE_DEVELOPER_ID_P12_PASSWORD` | Environment secrets | The Developer ID Application certificate and key. The job adds Apple's Developer ID G2 intermediate itself. |
| `APPLE_API_KEY_P8_BASE64`, `APPLE_API_KEY_ID`, `APPLE_API_ISSUER_ID` | Environment secrets | App Store Connect API key for notarization. |
| `SIGNPATH_ORGANIZATION_ID` | Repository variable | Turns Windows signing on. |
| `SIGNPATH_PROJECT_SLUG`, `SIGNPATH_SIGNING_POLICY_SLUG` | Repository variables | The SignPath project and signing policy. |
| `SIGNPATH_ARTIFACT_CONFIGURATION_SLUG` | Repository variable, optional | Omit it to use the project's default artifact configuration. |
| `SIGNPATH_API_TOKEN` | Environment secret | Submits the signing request. |

Keep the secrets in the `snowfall-release` environment. Its reviewers and `v*` tag rule then guard them. The two variables that turn signing on must be repository variables, because GitHub decides whether to run the job before it loads the environment. Paste `.signpath/artifact-configuration.xml` into the SignPath project. It requires the product name Snowfall and the release version on each executable. `Snowfall.exe` still embeds an unsigned update helper.

To sign a local build, set `SNOWFALL_SIGN_IDENTITY` to a Developer ID Application identity and run `./build-mac.sh`. Then run `./notarize-mac.sh dist/Snowfall.app release/Snowfall-macOS-arm64.zip` with `APPLE_API_KEY_PATH`, `APPLE_API_KEY_ID` and `APPLE_API_ISSUER_ID` set.

## Screensaver and rendering cost

Open `saver/index.html` with its three local scripts. **Start with GPU** requests WebGL2. The sky shader animates the aurora and stars. Two cached scenery textures move at different rates. A second pass draws the snow as point sprites. Canvas 2D draws the garland and sleigh on top. The GPU path follows browser animation frames with a 3840 × 2160 pixel budget. The actual frame rate depends on the system.

Light mode caches a 2D landscape, caps the frame at 1,048,576 pixels and targets 12 fps. It also handles a failed WebGL start or lost context. The standard desktop overlay uses software rendering. Rune uses the GPU, including in Potato mode.

In Rune, Whiteout caps the storm at 11,000 flakes and moves 48 patches of mist independently of the flakes. A flake landing on a window cannot remove a patch of mist. In Potato mode, the Whiteout cap drops to 650 and the renderer omits the mist. The other Rune weather styles have a Potato cap of 360.

### Desktop benchmark for v1.1.0

The test drew a 1920 × 1080 scene with steady snow, mature bottom drifts and the classic light show. It excluded character visits, window queries and OS compositing. Each row shows the median CPU time across three runs of 15 simulated seconds on an Apple M5 Pro with optimized Clang builds.

| Renderer | Target fps | Flakes | CPU milliseconds per simulated second |
| --- | ---: | ---: | ---: |
| Previous release | 30 | 545 | 71.27 |
| Cached garland and faster circles | 30 | 545 | 14.06 |
| Potato mode | 12 | 181 | 3.53 |

The cache holds only thin strips at the top and sides. Potato mode draws one third of the usual flakes, with a minimum of 12 and a maximum of 360. It reduces the glow radius and keeps the selected effects running. Full desktop CPU use also includes presenting the pixel buffers.

## What was checked

### Cross-platform Rune

The [cross-platform Rune workflow](https://github.com/joshua-builds-stuff/snowfall/actions/runs/49908291882) passed all 10 build, test and packaging jobs on [PR #13](https://github.com/joshua-builds-stuff/snowfall/pull/13). It built and tested Standard and Rune GPU on Windows 11 x64, macOS 15 ARM64 and Linux ARM64 and x86-64, packaged the browser screensaver and TV source kit, checked `SHA256SUMS` across all eight downloads and verified the four auto-updated native packages with a disposable signing key.

| Check | Result | Limit |
| --- | --- | --- |
| macOS and Windows Rune CI | `cargo clippy --locked --all-targets -- -D warnings`, `cargo test --locked` (27 unit tests and 1 lifecycle test), release packaging, `Snowfall-Rune.app` ad hoc signature check and `--edition` smoke tests passed on hosted runners. | No interactive multi-monitor Metal or DirectX 12 desktop session in CI |
| Linux Rune and Standard CI | Both ARM64 and x86-64 builds, 29 unit tests, 2 non-ignored lifecycle tests, launcher tests and Linux update-transition tests passed. | Live Wayland Vulkan exit test remains ignored outside an isolated compositor |
| Documentation check | A disposable clone on Apple silicon macOS passed 19 local checks: `Info.plist` validation for both Mac bundles, C++17 engine and icon tests, `Snowfall.app` compilation, iconset generation, ad hoc codesign verification, the macOS UI harness, Linux and Rune launcher checks and browser screensaver syntax. | `cargo`, `go` and `java` were not installed on the documentation host and were recorded as skipped optional steps |

### TV and Rune in v1.4.0

The [Android workflow](https://github.com/joshua-builds-stuff/snowfall/actions/runs/49776978804) and the [desktop and browser workflow](https://github.com/joshua-builds-stuff/snowfall/actions/runs/49776978720) passed on the [feature merge](https://github.com/joshua-builds-stuff/snowfall/pull/8). The latter built both Linux editions on ARM64 and x86-64. Publication runs only for a release tag.

| Check | Result | Limit |
| --- | --- | --- |
| TV app | Nine JVM tests, both APK builds and Android lint passed. An isolated Google TV emulator showed all four scenes, the settings drawer and the screensaver. | No physical TV, speaker listening test or hardware GPU benchmark |
| TV installer | Simulated discovery, manual input, authorization, target changes and installation passed. Installation and launch also ran on the emulator over loopback. | No multicast test on a home network |
| Rune | The launcher and shared preference checks passed. The simulation tests covered all six stunts, Whiteout limits and 8,192 packed preference values. | No live multi-monitor Vulkan session in the documentation check |
| Release preparation | A disposable clone built the Mac app and ran the C++ engine, updater and launcher tests. The extracted TV kit passed the installer tests and both help commands. | No change to an existing user installation |

### Earlier releases

The [v1.3.0 release workflow](https://github.com/joshua-builds-stuff/snowfall/actions/runs/49729956900) passed all nine jobs. It built the Windows x64 and macOS ARM64 apps, both Linux editions on both architectures and the browser ZIP. It also ran the Windows control tests and macOS UI harness.

The [installation guide](../README.md#download-and-start) was tested with the published v1.3.0 files. A separate check verified all five SHA-256 digests, the signed native manifest and the extracted Mac bundle signature. Both Linux launchers matched their tagged sources. Their update controls ran under a temporary home directory. Both installation examples extracted matching archives and stopped on damaged or missing files, missing checksum entries and existing folders. The test used `./snowfall updates status` in place of the final desktop launch. The browser ZIP contained the four expected files, and its three scripts passed syntax checks.

The v1.3.0 documentation check ran on macOS. It did not run Windows PowerShell, open the Windows tray, run Linux binaries or install into a live user profile. Rune delegates `./snowfall help` to its Linux binary, so that command requires Linux.

For v1.2.0, the [pre-release build](https://github.com/joshua-builds-stuff/snowfall/actions/runs/49681420532) passed on Windows, macOS and both Linux architectures. Each Rune job passed 17 unit tests and a failed-start recovery test. The live Vulkan exit test requires an isolated compositor and a GPU. CI skipped it.

The table and browser results below describe the earlier v1.1.0 tests.

| Environment | Passed | Still needs a live check |
| --- | --- | --- |
| Windows 11 x64 | MSVC build, offscreen rendering, two hidden surfaces, input styles, commands, isolated preferences and quit | Visible tray menu, click-through and fullscreen transitions |
| Apple silicon Mac | Build, ad hoc signature, offscreen rendering, one display with a real panel, animation and menu actions | Multiple physical displays and fullscreen transitions |
| ARM64 Linux VM | Source build, Hyprland layout fixtures, public checksum and extraction, two virtual Sway outputs, terminal menu, all 18 preset commands, saved preferences across a restart, pause and quit | Omarchy with live Hyprland and Walker |
| x86-64 Linux under emulation | Engine tests, release startup, status and quit | Native x86-64 performance and input |

The browser test ran the full WebGL scene on SwiftShader. It covered 2D fallback after context loss, fullscreen entry, Escape, pointer dismissal and restart. A separate Metal test on the M5 Pro drew 120 frames with the actual sky and snow shaders using blank scenery textures. It confirmed changing pixels and no graphics errors. End-to-end hardware frame rates, 4K performance and low-end PCs remain unmeasured.

The Linux, TV and browser screenshots show test sessions. The three desktop mockups illustrate placement. Use the [display checklist](https://github.com/joshua-builds-stuff/snowfall/blob/main/docs/usability.md#check-the-displays) to check input, fullscreen and monitor changes on hardware. Large displays increase the pixel count and memory traffic. Performance across multiple physical displays has not been measured.

## Change a light pattern

1. For Standard, edit `lights::scene` in `src/lights.hpp`. Check the 24-second classic cycle and the 72-second Grand tour in `christmasLight`.
2. Update the pattern checks in `tests/lights.hpp` and run the platform build.
3. If you add a setting, keep existing values readable in `Options::unpack`. Update both native menus, `linux/snowfall` and the command handler in `src/linux.cpp`.
4. For Rune, check `snowfall-rune/src/snow.rs` and the packaged launcher. For TV, check `SnowSimulation.java` and `SnowfallPrefs.java`. Both use an 84-second Grand tour. Test the last transition back to the first pattern.
5. Check all 11 Standard choices or all 16 Rune and TV choices. Hide the garland, then relaunch to check the saved setting.
