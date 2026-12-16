# Building and changing Snowfall

**TL;DR** One C++17 engine draws the desktop overlay on all three platforms. The optional Rune build adds a GPU overlay and native Linux screensaver. The browser screensaver runs on all three platforms. Start in `src/snow.hpp` for motion and accumulation or `src/paint.hpp` for artwork. Run the build script for your OS to test the engine and build the app.

<!-- wtfm:revision -->
> Documents **v1.3.0** (`d523627`) · Doc revision **6** · Updated 2026-12-16
> Latest change: Recorded the v1.3.0 release and installation checks.
<!-- /wtfm:revision -->

## From display to overlay

Each display has its own simulation. The platform code reads window positions and creates a transparent surface. The software renderer draws the snow, lights and sleigh directly into a pixel buffer.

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
| `snowfall-rune/` | GPU-accelerated Rust/wgpu Linux overlay and native screensaver ([notes](../snowfall-rune/README.md)) |
| `linux/` | Launcher, layer-shell protocol and packaged instructions |
| `updater/` | Go helper, release signer, package validation and replacement tests |
| `tests/` | Engine, layout, icon and native platform checks |
| `build/` and `dist/` | Local build files and runnable outputs |
| `docs/` | User guide, implementation notes, checks and mockups |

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
| Windows | `Settings` under `HKEY_CURRENT_USER\Software\Snowfall` |
| macOS | `settings` in the `local.snowfall.desktop` defaults domain |
| Linux | `$XDG_CONFIG_HOME/snowfall/settings`, normally `~/.config/snowfall/settings` |

The Linux launcher uses the current Wayland session. Check `WAYLAND_DISPLAY` and `XDG_RUNTIME_DIR` if it cannot connect. The runtime directory holds `snowfall.sock`, its lock and the background log `snowfall.log`. The app uses `HYPRLAND_INSTANCE_SIGNATURE` to locate the compositor socket. Snowfall reads window metadata in memory. It saves neither screen images nor window lists.

## Build, test and run

Install Go 1.26.x for the native update helper and put `go` on your PATH. See [automatic updates](updates.md) for verification and release setup. Run the commands from the source root. Each C++ build runs the shared engine tests first.

| System | Prerequisites | Build and check | Start |
| --- | --- | --- | --- |
| Windows 11 x64 | Visual Studio 2022 Build Tools, Desktop development with C++ and a Windows SDK | In Command Prompt, run `build-windows.cmd` then `test-windows.cmd` | Open `dist\Snowfall.exe` |
| macOS 14 or later | Xcode Command Line Tools and a graphical session | Run `./build-mac.sh` then `./test-mac.sh` | Open `dist/Snowfall.app` |
| Omarchy Linux | C and C++17 compilers, pkgconf, Wayland client headers and scanner, wayland-protocols and nlohmann-json | Run `./build-linux.sh` | In `dist/Snowfall-Omarchy`, run `./snowfall` |

The Windows build links the C++ runtime statically. The Mac build targets the host architecture. A Linux build produces a launcher, one native client, its updater and a version marker. Each [Linux download](https://github.com/joshua-builds-stuff/snowfall/releases/latest) bundles both ARM64 and x86-64.

On Linux with Vulkan, [`snowfall-rune`](../snowfall-rune/README.md) provides a GPU-accelerated Rust/wgpu alternative built with `./snowfall-rune/build.sh` (`dist/Snowfall-Rune/snowfall`). It renders the Wayland layer-shell overlay and a native fullscreen screensaver on the GPU while sharing `$XDG_CONFIG_HOME/snowfall/settings`, the Unix control socket and the same launcher commands as the C++ build.

## Screensaver and rendering cost

Open `saver/index.html` with its three local scripts. **Start with GPU** requests WebGL2. The sky shader animates the aurora and stars. Two cached scenery textures move at different rates. A second pass draws the snow as point sprites. Canvas 2D draws the garland and sleigh on top. The GPU path follows browser animation frames with a 3840 × 2160 pixel budget. The actual frame rate depends on the system.

Light mode caches a 2D landscape, caps the frame at 1,048,576 pixels and targets 12 fps. It also handles a failed WebGL start or lost context. The standard desktop overlay uses software rendering. Rune uses the GPU, including in Potato mode.

### Desktop benchmark for v1.1.0

The test drew a 1920 × 1080 scene with steady snow, mature bottom drifts and the classic light show. It excluded character visits, window queries and OS compositing. Each row shows the median CPU time across three runs of 15 simulated seconds on an Apple M5 Pro with optimized Clang builds.

| Renderer | Target fps | Flakes | CPU milliseconds per simulated second |
| --- | ---: | ---: | ---: |
| Previous release | 30 | 545 | 71.27 |
| Cached garland and faster circles | 30 | 545 | 14.06 |
| Potato mode | 12 | 181 | 3.53 |

The cache holds only thin strips at the top and sides. Potato mode draws one third of the usual flakes, with a minimum of 12 and a maximum of 360. It reduces the glow radius and keeps the selected effects running. Full desktop CPU use also includes presenting the pixel buffers.

## What was checked

The [v1.3.0 release workflow](https://github.com/joshua-builds-stuff/snowfall/actions/runs/49729956900) passed all nine jobs. It built the Windows x64 and macOS ARM64 apps, both Linux editions on both architectures and the browser ZIP. It also ran the Windows control tests and macOS UI harness.

The [installation guide](../README.md#download-and-start) uses the published v1.3.0 files. A separate check verified all five SHA-256 digests, the signed native manifest and the extracted Mac bundle signature. Both Linux launchers matched their tagged sources. Their update controls ran under a temporary home directory. Both installation examples extracted matching archives and stopped on damaged or missing files, missing checksum entries and existing folders. The test used `./snowfall updates status` in place of the final desktop launch. The browser ZIP contained the four expected files, and its three scripts passed syntax checks.

The documentation check ran on macOS. It did not run Windows PowerShell, open the Windows tray, run Linux binaries or install into a live user profile. Rune delegates `./snowfall help` to its Linux binary, so that command requires Linux.

For v1.2.0, the [pre-release build](https://github.com/joshua-builds-stuff/snowfall/actions/runs/49681420532) passed on Windows, macOS and both Linux architectures. Each Rune job passed 17 unit tests and a failed-start recovery test. The live Vulkan exit test requires an isolated compositor and a GPU. CI skipped it.

The table and browser results below describe the earlier v1.1.0 tests.

| Environment | Passed | Still needs a live check |
| --- | --- | --- |
| Windows 11 x64 | MSVC build, offscreen rendering, two hidden surfaces, input styles, commands, isolated preferences and quit | Visible tray menu, click-through and fullscreen transitions |
| Apple silicon Mac | Build, ad hoc signature, offscreen rendering, one display with a real panel, animation and menu actions | Multiple physical displays and fullscreen transitions |
| ARM64 Linux VM | Source build, Hyprland layout fixtures, public checksum and extraction, two virtual Sway outputs, terminal menu, all 18 preset commands, saved preferences across a restart, pause and quit | Omarchy with live Hyprland and Walker |
| x86-64 Linux under emulation | Engine tests, release startup, status and quit | Native x86-64 performance and input |

The browser test ran the full WebGL scene on SwiftShader. It covered 2D fallback after context loss, fullscreen entry, Escape, pointer dismissal and restart. A separate Metal test on the M5 Pro drew 120 frames with the actual sky and snow shaders using blank scenery textures. It confirmed changing pixels and no graphics errors. End-to-end hardware frame rates, 4K performance and low-end PCs remain unmeasured.

The Linux and screensaver screenshots show test sessions. The three desktop mockups illustrate placement. Use the [display checklist](https://github.com/joshua-builds-stuff/snowfall/blob/main/docs/usability.md#check-the-displays) to check input, fullscreen and monitor changes on hardware. Large displays increase the pixel count and memory traffic. Performance across multiple physical displays has not been measured.

## Change a light pattern

1. Edit `christmasLight` in `src/lights.hpp`. Check the transition back to the start of the 24-second cycle.
2. Update the pattern checks in `tests/lights.hpp` and run the platform build.
3. If you add a setting, keep existing values readable in `Options::unpack`. Update both native menus, `linux/snowfall` and the command handler in `src/linux.cpp`.
4. Test both light modes, hide the garland and relaunch to check the saved choice.
