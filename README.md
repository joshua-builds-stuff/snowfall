# Snowfall

**TL;DR** Start with **[Rune GPU](#download-and-start)** for the optimal desktop experience on Windows, macOS or Omarchy Linux—and switch to the **Standard** download if performance suffers. You can also open the [offline screensaver](#offline-browser-screensaver) or [set up a fireplace on Google TV](#google-tv-and-android-tv).

<!-- wtfm:revision -->
> Documents **v1.5.0** (`d036d62`) · Doc revision **10** · Updated 2026-12-16
> Latest change: Recommended Rune GPU first across Windows, macOS and Linux with Standard as fallback.
<!-- /wtfm:revision -->

## See it in action

| [Google TV and Android TV](google-tv/README.md) | [Offline browser screensaver](#offline-browser-screensaver) |
| --- | --- |
| [![Santa flies past the cabin window while a fire burns and a raccoon carries off a gift](docs/images/tv-cabin.webp)](docs/images/tv-cabin.webp) | [![Northern lights over a snow-covered cabin as Santa tosses presents](docs/images/aurora.webp)](docs/images/aurora.webp) |
| Press **OK** for music, fire and snow controls. This capture comes from an Android TV emulator. | Choose **Start with GPU** or **Light mode**. Move the mouse, tap or press a key to exit. |

| Diamond dust and Aurora | Blizzard and Candy cane |
| --- | --- |
| ![Santa leaves a fire trail above a dancing snowman and two penguins](docs/images/party.png) | ![Santa loops upside down in a blizzard beneath red and white lights](docs/images/blizzard.png) |

**The desktop overlay** leaves your windows clickable. These two screenshots show the Linux app on virtual Wayland displays. The snow gathers along the bottom of each display and on exposed window tops.

## Download and start

**Start with Rune GPU** for the recommended experience—GPU-instanced snow, volumetric lights with bloom, Whiteout, 16 light shows, six Santa stunts and the native screensaver. If performance suffers on your hardware or GPU drivers, try **Potato mode** or drop to the **Standard** download for lightweight software rendering.

**Already on v1.3.0 or later?** The four auto-updated packages can [update automatically](#automatic-updates). For a first install or an edition switch, choose one download below. Use your regular account. Quit any running copy first and keep older installs as a backup.

| Install guide | Download | Choose this for |
| --- | --- | --- |
| [Windows 11 Rune GPU](#windows-11) (**Recommended**) | [Snowfall-Rune-Windows-x64.exe](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Rune-Windows-x64.exe) | Optimal experience on x64 PCs (DirectX 12 or Vulkan, Whiteout and native screensaver) |
| [macOS Rune GPU](#macos) (**Recommended**) | [Snowfall-Rune-macOS-arm64.zip](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Rune-macOS-arm64.zip) | Optimal experience on Apple silicon Macs, macOS 14+ (Metal overlay, Whiteout and native screensaver) |
| [Omarchy Rune GPU](#start-on-omarchy) (**Recommended**) | [Snowfall-Rune.tar.gz](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Rune.tar.gz) | Optimal experience on Linux ARM64 or x86-64 (Vulkan overlay, Whiteout, native screensaver and signed updates) |
| [Windows 11 Standard](#windows-11) | [Snowfall.exe](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall.exe) | Fallback for x64 PCs if GPU performance suffers (software rendering and signed updates) |
| [macOS Standard](#macos) | [Snowfall-macOS-arm64.zip](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-macOS-arm64.zip) | Fallback for Apple silicon Macs, macOS 14+, if GPU performance suffers (software rendering and signed updates) |
| [Omarchy Standard](#start-on-omarchy) | [Snowfall-Omarchy.tar.gz](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Omarchy.tar.gz) | Fallback for Linux ARM64 or x86-64 if GPU performance suffers or Vulkan is unavailable |
| [Google TV and Android TV](#google-tv-and-android-tv) | [Snowfall-GoogleTV-source.zip](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-GoogleTV-source.zip) | Source kit and desktop installer. Requires a JDK and Android SDK |
| [Offline browser screensaver](#offline-browser-screensaver) | [Snowfall-Screensaver.zip](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Screensaver.zip) | A fullscreen scene on any of the three systems |

**Before opening a download**, get [SHA256SUMS](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/SHA256SUMS) from the [same release](https://github.com/joshua-builds-stuff/snowfall/releases/latest). [Check your file](docs/security-audit.md#check-a-download). If the digest differs, stop.

### Windows 11

The Windows executables are unsigned. If Windows blocks one, keep security protections on. You can [build from source](docs/implementation.md#build-test-and-run).

1. Start with [Snowfall-Rune-Windows-x64.exe](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Rune-Windows-x64.exe) for the recommended [Rune GPU](snowfall-rune/README.md) experience, or drop to [Snowfall.exe](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall.exe) (Standard) if GPU performance suffers. [Check the file](docs/security-audit.md#check-a-download) against `SHA256SUMS`. In File Explorer, enter `%USERPROFILE%` in the address bar and create a folder named `Snowfall` on the local NTFS drive.
2. Move your chosen `.exe` into that private folder. If you use Standard, keep the filename `Snowfall.exe` so automatic updates work. Double-click it to start. Run one edition at a time.
3. Click the snowflake in the taskbar notification area. Check the hidden icons arrow if needed. Choose **Pause snowfall** (or **Pause and hide** on Standard) to test it, then **Resume snowfall**. On Rune, you can also select **Run screensaver**.
4. To stop, choose **Quit Snowfall**. Double-click the same file to start again.

### macOS

Use an Apple silicon Mac with macOS 14 or later. Each app has an ad hoc signature and no notarization. If macOS blocks it, keep Gatekeeper on. You can [build from source](docs/implementation.md#build-test-and-run).

1. Start with [Snowfall-Rune-macOS-arm64.zip](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Rune-macOS-arm64.zip) (`Snowfall-Rune.app`) for the recommended [Rune GPU](snowfall-rune/README.md) experience, or drop to [Snowfall-macOS-arm64.zip](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-macOS-arm64.zip) (`Snowfall.app`, Standard) if performance suffers. [Check the file](docs/security-audit.md#check-a-download), then double-click the ZIP in Finder to extract the app.
2. In Finder, choose **Go → Home**. Create an `Applications` folder there if needed. Move the entire app into this folder (`~/Applications`). Standard requires a writable path so your account can update it. Run one edition at a time.
3. Double-click the app. Click the snowflake in the menu bar and choose **Send Santa now** to check the overlay, or **Run screensaver** on Rune.
4. Choose **Quit Snowfall** from that menu to stop. Reopen the app from `~/Applications`.

### Start on Omarchy

Use a Wayland session with layer-shell support. Hyprland provides the window data for snow on window tops and fullscreen detection. Neither Linux edition supports X11.

1. Start with [Rune GPU](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Rune.tar.gz) for the recommended GPU overlay, Whiteout, all 16 light shows and the native screensaver. Drop to [Standard](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Omarchy.tar.gz) if performance suffers or Vulkan is unavailable. Each archive includes both CPU architectures. The launcher selects the right one.
2. If you have an older copy, run `./snowfall quit` in its folder. Keep it as a backup. Both editions share settings and a control socket. Run one overlay at a time.
3. Save the archive and [SHA256SUMS](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/SHA256SUMS) in a new private folder under your home directory. Keep personal files outside the extracted folder. Open a terminal there in your desktop session.
4. Run **one** block below. The command prints the matching checksum, extracts the archive and starts Snowfall in the background. If nothing starts, check the filenames and make sure the destination folder does not already exist.

**Rune GPU (Recommended)**

```sh
sha256sum Snowfall-Rune.tar.gz | grep -Fx -f SHA256SUMS &&
  test ! -e Snowfall-Rune &&
  tar -xzf Snowfall-Rune.tar.gz &&
  cd Snowfall-Rune &&
  ./snowfall
```

**Standard (Fallback)**

```sh
sha256sum Snowfall-Omarchy.tar.gz | grep -Fx -f SHA256SUMS &&
  test ! -e Snowfall-Omarchy &&
  tar -xzf Snowfall-Omarchy.tar.gz &&
  cd Snowfall-Omarchy &&
  ./snowfall
```

Keep the entire extracted folder together, including `.snowfall-version` and the update helpers. From that folder, run `./snowfall status` to check the overlay, `./snowfall menu` for Walker or the terminal menu, and `./snowfall quit` to stop.

With Rune, run `./snowfall screensaver --seconds 10` for a preview. See the [Rune guide](snowfall-rune/README.md) for clock and backdrop options.

### Google TV and Android TV

Extract the [TV source kit](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-GoogleTV-source.zip) on your computer. The [TV guide](google-tv/README.md) covers the JDK, Android SDK and pairing. The installer builds the APK locally.

1. Open a terminal in `Snowfall-GoogleTV`. Run `./google-tv/install-tv.sh` on macOS or Linux. On Windows, follow the [PowerShell steps](google-tv/README.md#install-from-the-desktop).
2. Choose **Find TVs** or type the TV's address and connection port. Select **Check TV**, confirm the model and address, then select **Install Snowfall**.
3. Press **Left** or **Right** to change scenes. Press **OK** for [music and fire settings](google-tv/README.md#use-the-remote). You can also [select Snowfall as a screensaver](google-tv/README.md#use-the-system-screensaver) on TVs that allow it.

### Offline browser screensaver

1. Download [Snowfall-Screensaver.zip](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Screensaver.zip) and [check the file](docs/security-audit.md#check-a-download). Extract all four files into one folder. Keep `sky.js`, `festivities.js` and `fallback.js` beside `index.html`.
2. Open `index.html` in your browser. Choose **Start with GPU** for WebGL2 or **Light mode** for slower hardware.
3. Move the mouse, tap or press a key to return to the start page. Close the tab to finish.

The [browser screensaver](docs/usability.md#run-the-screensaver) starts manually and works offline. It leaves your system lock and idle settings alone. To update it, extract a new ZIP into a fresh folder.

## Automatic updates

Starting with v1.3.0, the four auto-updated native packages (`Snowfall.exe`, `Snowfall-macOS-arm64.zip`, `Snowfall-Omarchy.tar.gz` and `Snowfall-Rune.tar.gz`) check for signed updates at startup and daily. Quit normally to apply a pending update. Give it a moment, then reopen Snowfall from its original location. On Linux, open a fresh terminal in that folder first. Standard Windows and Mac users can toggle **Automatic updates** in the snowflake menu. On Linux, use `./snowfall updates status`, `./snowfall updates on` or `./snowfall updates off` with either edition. Update the macOS and Windows Rune GPU downloads and the browser ZIP manually. For a TV, [reinstall with the original Android key](google-tv/README.md#update-or-troubleshoot).

See [automatic updates](docs/updates.md) for install locations, opt-out, backup recovery and release setup.

## Pick a scene

| Try this | Windows or macOS | Linux command |
| --- | --- | --- |
| Cycle through light patterns | **Light mode → Grand tour** | `./snowfall tour` |
| Whip up a blizzard | **Snow style → Blizzard** | `./snowfall blizzard` |
| Send Santa on a surprise flight | **Send Santa now** | `./snowfall santa` |
| Bring out the dancers or gift thief | **Dance party now** | `./snowfall party` |
| Reduce CPU use | **Potato mode** | `./snowfall potato` |
| Hide everything | **Pause and hide** | `./snowfall pause` |

Try **Whiteout** with **Meteor shower** lights on [Rune GPU](snowfall-rune/README.md) or [TV](google-tv/README.md). In Rune on Windows or macOS, choose **Snow style → Insane** and **Light mode → Meteor shower**, or select **Run screensaver**. On Linux Rune, run `./snowfall insane` followed by `./snowfall meteor`. Rune GPU and TV have eight snow styles, 16 light choices and six Santa stunts, including a double corkscrew and fireworks. Standard desktop builds retain seven snow styles, 11 light choices and four stunts.

For a quiet desk, try **Flurries** and **Warm white**. Turn off **Occasional sleigh** and **Winter characters**. Snowfall remembers your choices. It leaves login, idle and lock settings alone.

## Desktop mockups

These illustrations show placement on example desktops. The [screenshots above](#see-it-in-action) show the running software.

| Omarchy | macOS | Windows 11 |
| --- | --- | --- |
| [![Omarchy desktop mockup](docs/images/omarchy.jpg)](docs/images/omarchy.jpg) | [![macOS desktop mockup](docs/images/macos.jpg)](docs/images/macos.jpg) | [![Windows 11 desktop mockup](docs/images/windows.jpg)](docs/images/windows.jpg) |

## Guides

- [Light modes, snow styles, characters and troubleshooting](docs/usability.md)
- [TV installer, discovery and remote controls](google-tv/README.md)
- [Linux launcher reference](linux/README.txt)
- [Snowfall Rune GPU port (Rust/wgpu overlay and native screensaver for Linux, macOS and Windows)](snowfall-rune/README.md)
- [Builds, architecture, performance measurements and verification limits](docs/implementation.md)
- [Security checks](docs/security-audit.md) and [release history](CHANGELOG.md)

## License

The repository has no project-wide license file. The bundled Wayland protocol and release dependencies carry their own notices.

<!-- Throwaway edit to prove that a documentation-only change no longer starts Build & Release. This PR will be closed, not merged. -->
