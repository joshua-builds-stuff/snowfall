# Snowfall (Rune GPU port)

**TL;DR** [Install the Rune GPU download](../README.md#start-on-omarchy) on a Wayland desktop with Vulkan. In the extracted `Snowfall-Rune` folder, run `./snowfall` for the overlay or `./snowfall screensaver` for fullscreen.

<!-- wtfm:revision -->
> Documents **v1.3.0** (`d523627`) · Doc revision **1** · Updated 2026-12-16
> Latest change: Separated packaged launcher commands from source builds.
<!-- /wtfm:revision -->

Snowfall Rune renders on the GPU with Rust,
[Rune](https://github.com/anomalyco/rune) and its wgpu-backed overlay
host. It keeps the same preferences file and Linux control socket as
the C++ Omarchy build.

## What it does

- Transparent, click-through Wayland layer-shell snow overlay on every
  display, with Hyprland window geometry for fullscreen hiding and snow
  ledges on exposed window tops.
- GPU instanced rendering: cached evergreen boughs, volumetric Christmas
  bulbs with bloom and glints, eleven light modes, seven weather styles,
  sculpted snowbanks, and Santa with his reindeer. Sleigh tricks include
  barrel rolls, fire trails, present drops and loops. Winter visitors include
  dancing penguins, a snowman and a raccoon carrying a gift.
- Potato mode reduces flake counts and targets 12 frames per second.
- Native fullscreen screensaver mode: arctic night sky with aurora,
  twinkling stars, a distant pine skyline, crisp Rune clock and
  date, hidden cursor, and dismissal on any key, click, tap, or pointer
  movement. Use `--backdrop frost` for a frosted twilight over the live
  desktop, or `--backdrop clear` for snow over a transparent layer.
- Background daemon with a Unix datagram control socket, compatible
  commands, and persisted settings shared with the C++ build.

## Build and run

Install Rust (edition 2024), Cargo and Go 1.26.x for the [update helper](../docs/updates.md). The first build needs network access to
fetch Rune at the pinned revision (or a pre-populated Cargo cache). The
Linux build loads `libwayland-client.so.0` and `libxkbcommon.so.0` at
runtime. Vulkan drivers provide the wgpu backend. Run these commands from the repository root.

```sh
./snowfall-rune/build.sh
./dist/Snowfall-Rune/snowfall
./dist/Snowfall-Rune/snowfall screensaver
```

From the `snowfall-rune/` source directory, `cargo test --offline` exercises the simulation, light choreography,
preference packing, Hyprland layout fixtures and failed screensaver startup.
On an isolated Wayland compositor with layer-shell and Vulkan, run
`cargo test --offline --test lifecycle -- --include-ignored` to also check
that a one-second fullscreen saver restores the daemon after normal exit.

## Controls

Run these examples in the extracted folder. Use `./snowfall menu` to browse all commands. The [scene guide](../docs/usability.md) lists the lights, snow styles and characters. The [launcher reference](linux/README.txt) covers the other controls.

```sh
./snowfall start
./snowfall blizzard
./snowfall santa
./snowfall pause
./snowfall resume
./snowfall quit
```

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
