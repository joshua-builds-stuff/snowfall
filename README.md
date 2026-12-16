# Snowfall

**TL;DR** [Download Snowfall](https://github.com/joshua-builds-stuff/snowfall/releases/latest) for Windows 11, macOS or Omarchy Linux. Let snow drift over your windows while you work, or open the separate fullscreen screensaver for a night under the northern lights.

<!-- wtfm:revision -->
> Documents **v1.3.0** (`4e5572b`) · Doc revision **5** · Updated 2026-12-16
> Includes the one-time upgrade and automatic update controls.
<!-- /wtfm:revision -->

## See it in action

![Snowfall's WebGL screensaver with northern lights, a lit cabin and Santa tossing presents](docs/images/aurora.webp)

**The screensaver** takes over one browser window until you move the mouse, tap or press a key. It runs offline.

| Diamond dust and Aurora | Blizzard and Candy cane |
| --- | --- |
| ![Santa leaves a fire trail above a dancing snowman and two penguins](docs/images/party.png) | ![Santa loops upside down in a blizzard beneath red and white lights](docs/images/blizzard.png) |

**The desktop overlay** leaves your windows clickable. These two screenshots show the Linux app on virtual Wayland displays. The snow gathers along the bottom of each display and on exposed window tops.

## Download and start

Choose one file from [the latest Snowfall release](https://github.com/joshua-builds-stuff/snowfall/releases/latest). Quit an older copy before you start the new one.

| Download | First run | Controls |
| --- | --- | --- |
| [Windows 11 x64](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall.exe) | Open `Snowfall.exe`. | Snowflake in the notification area |
| [macOS 14+ on Apple silicon](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-macOS-arm64.zip) | Extract the ZIP and open `Snowfall.app`. | Snowflake in the menu bar |
| [Omarchy standard · ARM64 and x86-64](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Omarchy.tar.gz) | Extract the archive and run `./snowfall` in the folder. | `./snowfall menu` |
| [Omarchy Rune GPU · ARM64 and x86-64](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Rune.tar.gz) | With Wayland and Vulkan, extract and run `./snowfall`. | `./snowfall menu` or `./snowfall screensaver` |
| [Offline browser screensaver on all three platforms](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Screensaver.zip) | Extract all four files together and open `index.html` in a browser. | **Start with GPU** or **Light mode** |

The Windows executable is unsigned. The Mac bundle has an ad hoc signature and no notarization. Your OS may block it. See the [build instructions](docs/implementation.md) to build locally. [SHA256SUMS](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/SHA256SUMS) lists the digest of each download.

### Start on Omarchy

Choose **Omarchy** for software rendering or **Rune** for a Vulkan overlay and native fullscreen screensaver. Both packages include ARM64 and x86-64 binaries. If you are unsure about Vulkan support, start with Omarchy.

To update, run `./snowfall quit` in the old folder. Keep that folder as a backup. Both builds share your settings and control socket. Run one overlay at a time.

Download the archive and `SHA256SUMS` to a fresh folder. Open a terminal there in Hyprland. Set `edition` to `Omarchy` or `Rune` to match your download.

```sh
edition=Omarchy
archive="Snowfall-$edition.tar.gz"
grep -F "  $archive" SHA256SUMS | sha256sum -c - &&
  tar -xzf "$archive" &&
  cd "Snowfall-$edition" &&
  ./snowfall
```

Keep the extracted folder together. Use `./snowfall menu` for Walker or the terminal menu. Run `./snowfall quit` to stop.

With Rune, try `./snowfall screensaver --seconds 10` for a short preview. See the [Rune guide](snowfall-rune/README.md) for clock and backdrop options.

## Automatic updates

**Using v1.2.0 or earlier?** Quit Snowfall and install v1.3.0 or later once. The native apps check for signed updates at startup and daily, then install the matching version when you quit. Windows and Mac users can toggle **Automatic updates** in the snowflake menu. On Linux, use `./snowfall updates status`, `./snowfall updates on` or `./snowfall updates off` with either edition. The offline browser screensaver stays separate.

See [automatic updates](docs/updates.md) for install locations, opt-out, backup recovery and release setup.

## Pick a scene

| Try this | Windows or macOS | Linux command |
| --- | --- | --- |
| Cycle through nine light patterns | **Light mode → Grand tour** | `./snowfall tour` |
| Whip up a blizzard | **Snow style → Blizzard** | `./snowfall blizzard` |
| Send Santa on a surprise flight | **Send Santa now** | `./snowfall santa` |
| Bring out the dancers or gift thief | **Dance party now** | `./snowfall party` |
| Reduce CPU use | **Potato mode** | `./snowfall potato` |
| Hide everything | **Pause and hide** | `./snowfall pause` |

For a quiet desk, try **Flurries** and **Warm white**. Turn off **Occasional sleigh** and **Winter characters**. Snowfall remembers your choices. It leaves login, idle and lock settings alone.

## Desktop mockups

These illustrations show placement on example desktops. The three screenshots above show the running software.

| Omarchy | macOS | Windows 11 |
| --- | --- | --- |
| [![Omarchy desktop mockup](docs/images/omarchy.jpg)](docs/images/omarchy.jpg) | [![macOS desktop mockup](docs/images/macos.jpg)](docs/images/macos.jpg) | [![Windows 11 desktop mockup](docs/images/windows.jpg)](docs/images/windows.jpg) |

## Guides

- [All 11 light modes, seven snow styles, characters and troubleshooting](docs/usability.md)
- [Linux launcher reference](linux/README.txt)
- [Snowfall Rune GPU port (Rust/wgpu Linux overlay and native screensaver)](snowfall-rune/README.md)
- [Builds, architecture, performance measurements and verification limits](docs/implementation.md)
- [Security checks](docs/security-audit.md) and [release history](CHANGELOG.md)

## License

The repository has no project-wide license file. The bundled Wayland protocol and release dependencies carry their own notices.
