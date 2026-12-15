# Snowfall

**TL;DR** Snowfall adds drifting snow, Christmas lights and a passing sleigh to each display. Click through the flakes to keep working. On Omarchy, [download the Linux package](https://github.com/joshua-builds-stuff/snowfall/releases/download/v0.1.0/Snowfall-Omarchy.tar.gz) and run `./snowfall` after extraction. Windows and macOS users build from source.

<!-- wtfm:revision -->
> Documents **v0.1.0** (`a52d916`) · Doc revision **1** · Updated 2026-12-15
> Latest change: Added three desktop mockups and platform setup instructions.
<!-- /wtfm:revision -->

## See it in action

These three **desktop mockups** illustrate the effect. The wallpaper, files and windows belong to the example desktops. Snowfall draws only the decorations and snow.

![Omarchy mockup with snow and a sleigh over a dark Hyprland desktop](docs/images/omarchy.jpg)

**Omarchy Linux** · Use `./snowfall santa` to send the sleigh across every display.

| macOS | Windows 11 |
| --- | --- |
| [![macOS mockup showing snowfall over Finder and the Dock](docs/images/macos.jpg)](docs/images/macos.jpg) | [![Windows 11 mockup showing snowfall over File Explorer and the taskbar](docs/images/windows.jpg)](docs/images/windows.jpg) |
| Open the snowflake in the menu bar. | Open the snowflake in the notification area. |

## Start on Omarchy

Open a terminal in your Hyprland session on Wayland. Download [Snowfall-Omarchy.tar.gz](https://github.com/joshua-builds-stuff/snowfall/releases/download/v0.1.0/Snowfall-Omarchy.tar.gz) and [SHA256SUMS](https://github.com/joshua-builds-stuff/snowfall/releases/download/v0.1.0/SHA256SUMS) to the same empty folder. The launcher selects ARM64 or x86-64.

1. Check the archive from that folder. Stop if the result differs from `Snowfall-Omarchy.tar.gz: OK`.

   ```sh
   sha256sum -c SHA256SUMS
   ```

2. Extract both builds and start Snowfall as your normal user.

   ```sh
   tar -xzf Snowfall-Omarchy.tar.gz
   cd Snowfall-Omarchy
   ./snowfall
   ```

3. Run `./snowfall menu` to change effects. Use `./snowfall quit` to stop.

Keep the extracted folder together. The [v0.1.0 release](https://github.com/joshua-builds-stuff/snowfall/releases/tag/v0.1.0) includes Linux binaries only. GitHub's source archives require a build.

## Build on Windows or macOS

Download and extract the [v0.1.0 source](https://github.com/joshua-builds-stuff/snowfall/archive/refs/tags/v0.1.0.zip). Run the command from the source root in Command Prompt on Windows or Terminal on macOS. Open the resulting file to start the effect.

| Platform | Tools | Build | Open |
| --- | --- | --- | --- |
| Windows 11 x64 | Visual Studio 2022 Build Tools with Desktop development with C++ and a Windows SDK | `build-windows.cmd` | `dist\Snowfall.exe` |
| macOS 14 or later | Xcode Command Line Tools | `./build-mac.sh` | `dist/Snowfall.app` |

The Windows executable is unsigned. The Mac build uses a local ad hoc signature and has no notarization. It targets the build machine's architecture.

## Adjust the scene

Snowfall starts with steady snow and all effects on. Each display has its own wind and drifts. Settings apply to all displays. Snowfall hides on fullscreen displays when it can read window state. On Linux this requires Hyprland.

| Task | Windows and macOS | Linux |
| --- | --- | --- |
| Hide the overlay | **Pause and hide** | `./snowfall pause` |
| Bring it back | **Resume snowfall** | `./snowfall resume` |
| Clear the drifts | **Clear snow** | `./snowfall clear` |
| Switch between the light show and gentle twinkling | **Christmas light show** | `./snowfall lights` |
| Send the sleigh | **Send Santa now** | `./snowfall santa` |

Snowfall remembers density and effect choices. It does not start at login. It reads window positions without recording the screen. No account or internet connection is needed to run it.

## Guides

- [Linux launcher reference](linux/README.txt)
- [Controls, fullscreen behavior and troubleshooting](docs/usability.md)
- [Builds, architecture and verification limits](docs/implementation.md)
- [Security checks](docs/security-audit.md) and [release history](CHANGELOG.md)

## License

The repository has no project-wide license file. The bundled Wayland protocol and release dependencies carry their own notices.
