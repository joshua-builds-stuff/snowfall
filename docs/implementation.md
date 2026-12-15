# Building and changing Snowfall

**TL;DR** The same C++17 engine draws each frame on all three platforms. Start in `src/snow.hpp` for motion and accumulation or `src/paint.hpp` for artwork. Run the build script for your OS to test the engine and build the app.

<!-- wtfm:revision -->
> Documents **v0.1.0** (`a52d916`) · Doc revision **1** · Updated 2026-12-15
> Latest change: Documented the renderer, platform builds and test coverage.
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
| `src/snow.hpp` | Window clipping, wind, flake positions, drift depth and sleigh timing |
| `src/paint.hpp` | Procedural artwork and alpha blending |
| `src/windows.cpp` | Layered windows, taskbar menu and registry preferences |
| `src/mac.mm` | Nonactivating panels, menu bar and user defaults |
| `src/linux.cpp` and `src/hypr.hpp` | Layer surfaces, buffers, launcher commands and Hyprland layout |
| `linux/` | Launcher, layer-shell protocol and packaged instructions |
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

Defaults are steady snow, window ridges, evergreens, the light show and occasional sleigh passes. `Options::pack` stores them as one integer. A set flag with value 32 means the user chose gentle twinkling. Older values with this bit clear keep the light show enabled.

| Platform | Storage |
| --- | --- |
| Windows | `Settings` under `HKEY_CURRENT_USER\Software\Snowfall` |
| macOS | `settings` in the `local.snowfall.desktop` defaults domain |
| Linux | `$XDG_CONFIG_HOME/snowfall/settings`, normally `~/.config/snowfall/settings` |

The Linux launcher uses the current Wayland session. Check `WAYLAND_DISPLAY` and `XDG_RUNTIME_DIR` if it cannot connect. The runtime directory holds `snowfall.sock`, its lock and the background log `snowfall.log`. The app uses `HYPRLAND_INSTANCE_SIGNATURE` to locate the compositor socket. Snowfall reads window metadata in memory. It saves neither screen images nor window lists.

## Build, test and run

Run the commands from the source root. Each build runs the shared engine tests first.

| System | Prerequisites | Build and check | Start |
| --- | --- | --- | --- |
| Windows 11 x64 | Visual Studio 2022 Build Tools, Desktop development with C++ and a Windows SDK | In Command Prompt, run `build-windows.cmd` then `test-windows.cmd` | Open `dist\Snowfall.exe` |
| macOS 14 or later | Xcode Command Line Tools and a graphical session | Run `./build-mac.sh` then `./test-mac.sh` | Open `dist/Snowfall.app` |
| Omarchy Linux | C and C++17 compilers, pkgconf, Wayland client headers and scanner, wayland-protocols and nlohmann-json | Run `./build-linux.sh` | In `dist/Snowfall-Omarchy`, run `./snowfall` |

The Windows build links the C++ runtime statically. The Mac build targets the host architecture. A Linux build produces a launcher and one native binary. The [public archive](https://github.com/joshua-builds-stuff/snowfall/releases/tag/v0.1.0) bundles both ARM64 and x86-64.

## What was checked

| Environment | Passed | Still needs a live check |
| --- | --- | --- |
| Windows 11 x64 | MSVC build, offscreen rendering, two hidden surfaces, input styles, commands, isolated preferences and quit | Visible tray menu, click-through and fullscreen transitions |
| Apple silicon Mac | Build, ad hoc signature, offscreen rendering, one display with a real panel, animation and menu actions | Multiple physical displays and fullscreen transitions |
| ARM64 Linux VM | Source build, Hyprland layout fixtures, public checksum and extraction, two virtual Sway outputs, terminal menu, effects, pause and quit | Omarchy with live Hyprland and Walker |
| x86-64 Linux under emulation | Release launcher, status and quit | Native x86-64 performance and input |

The README illustrations are mockups. Use the [display checklist](https://github.com/joshua-builds-stuff/snowfall/blob/main/docs/usability.md#check-the-displays) to check input, fullscreen and monitor changes on hardware. Large displays increase the pixel count and memory traffic. Performance across multiple physical displays has not been measured.

## Change a light pattern

1. Edit `christmasLight` in `src/paint.hpp`. Check the transition back to the start of the 24-second cycle.
2. Update the pattern checks in `tests/engine.cpp` and run the platform build.
3. If you add a setting, keep existing values readable in `Options::unpack`. Update both native menus, `linux/snowfall` and the command handler in `src/linux.cpp`.
4. Test both light modes, hide the garland and relaunch to check the saved choice.
