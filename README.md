# Snowfall

**TL;DR** [Download Snowfall](https://github.com/joshua-builds-stuff/snowfall/releases/tag/v1.1.0) for Windows 11, macOS or Omarchy Linux. Let snow drift over your windows while you work, or open the separate fullscreen screensaver for a night under the northern lights.

<!-- wtfm:revision -->
> Documents **v1.1.0** (`cb1cac5`) · Doc revision **2** · Updated 2026-12-15
> Latest change: Added four downloads and screenshots of the desktop overlay and screensaver.
<!-- /wtfm:revision -->

## See it in action

![Snowfall's WebGL screensaver with northern lights, a lit cabin and Santa tossing presents](docs/images/aurora.webp)

**The screensaver** takes over one browser window until you move the mouse, tap or press a key. It runs offline.

| Diamond dust and Aurora | Blizzard and Candy cane |
| --- | --- |
| ![Santa leaves a fire trail above a dancing snowman and two penguins](docs/images/party.png) | ![Santa loops upside down in a blizzard beneath red and white lights](docs/images/blizzard.png) |

**The desktop overlay** leaves your windows clickable. These two screenshots show the Linux app on virtual Wayland displays. The snow gathers along the bottom of each display and on exposed window tops.

## Download and start

Choose one file from [Snowfall 1.1.0](https://github.com/joshua-builds-stuff/snowfall/releases/tag/v1.1.0). Quit an older copy before you start the new one.

| Download | First run | Controls |
| --- | --- | --- |
| [Windows 11 x64](https://github.com/joshua-builds-stuff/snowfall/releases/download/v1.1.0/Snowfall.exe) | Open `Snowfall.exe`. | Snowflake in the notification area |
| [macOS 14+ on Apple silicon](https://github.com/joshua-builds-stuff/snowfall/releases/download/v1.1.0/Snowfall-macOS-arm64.zip) | Extract the ZIP and open `Snowfall.app`. | Snowflake in the menu bar |
| [Omarchy on ARM64 or x86-64](https://github.com/joshua-builds-stuff/snowfall/releases/download/v1.1.0/Snowfall-Omarchy.tar.gz) | Extract the archive and run `./snowfall` in the folder. | `./snowfall menu` |
| [Fullscreen screensaver on all three platforms](https://github.com/joshua-builds-stuff/snowfall/releases/download/v1.1.0/Snowfall-Screensaver.zip) | Extract all four files together and open `index.html` in a browser. | **Start with GPU** or **Light mode** |

The Windows executable is unsigned. The Mac bundle has an ad hoc signature and no notarization. Your OS may block it. See the [build instructions](docs/implementation.md) to build locally. [SHA256SUMS](https://github.com/joshua-builds-stuff/snowfall/releases/download/v1.1.0/SHA256SUMS) lists the digest of each download.

### Start on Omarchy

For an update, run `./snowfall quit` in the old folder first. Keep that folder as a backup. The new version reads your existing settings.

In a Hyprland terminal, change to a fresh folder with the archive and checksum file. Run this command to select the Linux checksum.

`grep "  Snowfall-Omarchy[.]tar[.]gz$" SHA256SUMS > linux.sha256`

Check the archive before extraction.

```sh
sha256sum -c linux.sha256
```

Continue only if you see `Snowfall-Omarchy.tar.gz: OK`.

```sh
tar -xzf Snowfall-Omarchy.tar.gz
cd Snowfall-Omarchy
./snowfall
```

Keep the extracted folder together. The launcher chooses the right binary for your CPU. Use `./snowfall menu` for Walker or the terminal menu. Run `./snowfall quit` to stop.

For a GPU-accelerated Rust/wgpu Linux overlay and native Wayland fullscreen screensaver (sharing the same preferences and control commands), see [`snowfall-rune`](snowfall-rune/README.md).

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
