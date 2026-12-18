# Snowfall (Rune GPU port)

**TL;DR** **Rune GPU is the recommended starting edition** on Apple silicon macOS (`Snowfall-Rune-macOS-arm64.zip`), Windows 11 x64 (`Snowfall-Rune-Windows-x64.exe`) and Omarchy Linux (`Snowfall-Rune.tar.gz`). [Download it](../README.md#download-and-start) and open the snowflake menu (or run `./snowfall` on Linux); drop to the Standard download if performance suffers.

<!-- wtfm:revision -->
> Documents **v1.5.0** (`d036d62`) · Doc revision **5** · Updated 2026-12-16
> Latest change: Highlighted Rune GPU as the recommended desktop edition with Standard fallback.
<!-- /wtfm:revision -->

Snowfall Rune is the recommended desktop edition for the optimal visual
experience. It renders on the GPU with Rust,
[Rune](https://github.com/anomalyco/rune) and its wgpu-backed overlay
host: Metal on macOS 14+ ARM64, DirectX 12 or Vulkan on Windows 11 x64,
and Wayland layer-shell with Vulkan on Linux. If GPU performance suffers
on a machine, turn on **Potato mode** or drop to the Standard software-rendered
download (which shares the same preferences file and control socket on Linux).

## See it in action

```mermaid
flowchart LR
    A[Start Rune] --> B[Snow on your windows]
    B -->|insane| C[Whiteout]
    C -->|meteor| D[Whiteout with comet lights]
    D -->|steady| E[Steady snow with comet lights]
    E -->|classic| F[Steady snow with the classic show]
```

On Windows or macOS, open the snowflake menu and select **Snow style → Insane**, then **Light mode → Meteor shower**, or choose **Run screensaver**. On Linux, run `./snowfall insane` and then `./snowfall meteor`. To return to steady snow and the classic show, choose **Steady snow** and **Classic show** (or `./snowfall steady` and `./snowfall classic`). These choices persist after you quit. On Linux, leave [automatic updates](../docs/updates.md) enabled and quit normally to apply a pending update.

## What it does

- Transparent, click-through GPU snow overlay on every display:
  - **Linux (Wayland/Omarchy):** layer-shell overlay with Hyprland window geometry for fullscreen hiding and snow ledges on exposed window tops.
  - **macOS (14+ ARM64):** Metal-backed overlay staying below the menu bar and above the Dock, with CoreGraphics window occlusion/ledges and a native menu bar icon (`Snowfall-Rune.app`).
  - **Windows (11 x64):** DX12/Vulkan overlay with Win32/DWM window occlusion/ledges and a native system tray icon (`Snowfall-Rune-Windows-x64.exe`).
- GPU instanced rendering: cached evergreen boughs, volumetric Christmas
  bulbs with bloom and glints, sixteen light modes, eight weather styles,
  sculpted snowbanks, and Santa with his reindeer. Sleigh tricks include
  barrel rolls, fire trails, present drops, loops, a double corkscrew with a rainbow ribbon and a fireworks flight with gifts. Winter visitors include
  dancing penguins, a snowman and a raccoon carrying a gift.
- Potato mode reduces flake counts and targets 12 frames per second.
- Native fullscreen screensaver mode: arctic night sky with aurora,
  twinkling stars, a distant pine skyline, crisp Rune clock and
  date, hidden cursor, and dismissal on any key, click, tap, or pointer
  movement. Use `--backdrop frost` for a frosted twilight over the live
  desktop, or `--backdrop clear` for snow over a transparent layer.
- Background daemon with a Unix datagram control socket (Linux/macOS) or
  authenticated localhost control channel (Windows), compatible CLI
  commands, native menu bar / system tray controls on macOS and Windows,
  and persisted settings shared with the C++ build on Linux. Signed
  automatic updates currently apply to the Linux Rune bundle; macOS and
  Windows Rune builds are manual downloads for now.

## Build and run

Install Rust (edition 2024) and Cargo. Linux builds also use Go 1.26.x for the [update helper](../docs/updates.md). The first build needs network access to
fetch Rune at the pinned revision (or a pre-populated Cargo cache). Run these commands from the repository root.

**Linux (Wayland and Vulkan)** — loads `libwayland-client.so.0` and `libxkbcommon.so.0` at runtime:

```sh
./snowfall-rune/build.sh
./dist/Snowfall-Rune/snowfall
./dist/Snowfall-Rune/snowfall screensaver
```

**macOS 14+ ARM64 (Metal)** and **Windows 11 x64 (DirectX 12 or Vulkan)**:

```sh
cargo build --manifest-path snowfall-rune/Cargo.toml --locked --release
./snowfall-rune/target/release/snowfall-rune --edition
```

Launching the binary with no arguments on macOS or Windows runs the desktop overlay and registers the snowflake menu. On macOS, `.github/workflows/release.yml` packages `Snowfall-Rune.app` with `snowfall-rune/macos/Info.plist`, generates `Snowfall.icns` from `src/mac.mm`, and signs the bundle ad hoc. A tagged release can replace that signature with a Developer ID signature and notarization ([release signing](../docs/implementation.md#release-signing)). On Windows, `build.rs` embeds the product name and version.

From the `snowfall-rune/` source directory, `cargo clippy --locked --all-targets -- -D warnings` and `cargo test --locked` exercise the simulation, light choreography,
preference packing, tray menu coverage, platform layout math and failed screensaver startup.
On an isolated Wayland compositor with layer-shell and Vulkan, run
`cargo test --offline --test lifecycle -- --include-ignored` to also check
that a one-second fullscreen saver restores the daemon after normal exit.

## Controls

```mermaid
flowchart LR
    A[Launch Rune] --> B[Desktop overlay]
    B -->|screensaver| C[Fullscreen scene]
    C -->|Key or pointer input| B
    B -->|menu| D[Choose lights, snow or visitors]
    D --> B
```

On macOS and Windows, click the snowflake in the menu bar or taskbar notification area to choose **Pause snowfall**, **Clear drifts**, **Run screensaver**, any of the eight **Snow style** presets, any of the 16 **Light mode** presets, effect toggles, **Send Santa now**, **Dance party now** or **Quit Snowfall**. You can also control a running instance from a terminal with `snowfall-rune <command>`.

On Linux, run these examples in the extracted folder. Use `./snowfall menu` to browse all commands. The [scene guide](../docs/usability.md) lists the lights, snow styles and characters. The [launcher reference](linux/README.txt) covers the other controls.

```sh
./snowfall start
./snowfall blizzard
./snowfall santa
./snowfall pause
./snowfall resume
./snowfall quit
```

Use `cyber`, `peppermint`, `fireice`, `rave` or `meteor` (or **Light mode** in the tray menu) for the five extra light shows. Run `tour` (**Grand tour**) to cycle through 14 patterns in 84 seconds. In Whiteout (**Insane**), Potato mode skips the drifting mist and limits the storm to 650 flakes per display while rendering on the GPU.

The shared settings file stays compatible with Standard and older Rune releases. They use Blizzard for Whiteout and Grand tour for a Rune-only light show, keeping other preferences such as Potato mode and disabled visitors. Rune stores the extra presets in `rune-presets` beside `settings` when it needs a fallback. It ignores those extra presets if another edition changes the shared values.

For a fullscreen scene, choose one of these commands.

```sh
./snowfall screensaver
./snowfall screensaver --backdrop frost
./snowfall screensaver --backdrop clear --no-clock
```

Use `./snowfall screensaver --seconds 10` to test unattended. The duration
must be positive and can include fractional seconds. The `party` and `santa`
commands enable the corresponding visitors and start a new visit immediately.

## Screensaver integration

The following optional examples assume a command named `snowfall-rune`. Skip them for a manual launch. Check your local idle configuration first. These hooks were not tested in the installation check.

Make the binary available on your `PATH` as `snowfall-rune` (for example a
symlink in `~/.local/bin`) and put an Omarchy override hook at
`~/.local/share/omarchy-override/bin/omarchy-launch-screensaver`
(Omarchy puts that directory ahead of `/usr/share/omarchy/bin` in the
shell's `PATH`):

```bash
#!/bin/bash
# argv[0] matches Omarchy's pkill pattern so the idle service can also stop it.
exec -a /usr/lib/omarchy-screensaver/omarchy-screensaver \
    "$HOME/.local/bin/snowfall-rune" screensaver "$@"
```

Omarchy's shell idle service (and the older `hypridle.conf` setups)
invoke `omarchy-launch-screensaver` on idle and from the menu, so the
hook covers manual launches too. The screensaver pauses a running
desktop overlay while shown and restores its previous pause state when
dismissed.

For a plain `hypridle.conf` without Omarchy's helper, point the idle
timeout directly at the binary:

```ini
listener {
    timeout = 300
    on-timeout = pidof hyprlock || /path/to/snowfall-rune screensaver
}
```
