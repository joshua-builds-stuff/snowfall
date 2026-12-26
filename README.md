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

The Windows executables in releases up to and including v1.5.0 are unsigned. Signed builds are planned. See the [code signing policy](#code-signing-policy). If Windows blocks a download, keep security protections on. You can [build from source](docs/implementation.md#build-test-and-run).

1. Start with [Snowfall-Rune-Windows-x64.exe](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall-Rune-Windows-x64.exe) for the recommended [Rune GPU](snowfall-rune/README.md) experience, or drop to [Snowfall.exe](https://github.com/joshua-builds-stuff/snowfall/releases/latest/download/Snowfall.exe) (Standard) if GPU performance suffers. [Check the file](docs/security-audit.md#check-a-download) against `SHA256SUMS`. In File Explorer, enter `%USERPROFILE%` in the address bar and create a folder named `Snowfall` on the local NTFS drive.
2. Move your chosen `.exe` into that private folder. If you use Standard, keep the filename `Snowfall.exe` so automatic updates work. Double-click it to start. Run one edition at a time.
3. Click the snowflake in the taskbar notification area. Check the hidden icons arrow if needed. Choose **Pause snowfall** (or **Pause and hide** on Standard) to test it, then **Resume snowfall**. On Rune, you can also select **Run screensaver**.
4. To stop, choose **Quit Snowfall**. Double-click the same file to start again.

### macOS

Use an Apple silicon Mac with macOS 14 or later. Each app in releases up to and including v1.5.0 has an ad hoc signature and no notarization. Developer ID signed and notarized builds are planned. See the [code signing policy](#code-signing-policy). If macOS blocks a download, keep Gatekeeper on. You can [build from source](docs/implementation.md#build-test-and-run).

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

## Code signing policy

Free code signing provided by [SignPath.io](https://about.signpath.io), certificate by [SignPath Foundation](https://signpath.org).

**Status.** Releases up to and including v1.5.0 are unsigned on Windows and ad hoc signed, without notarization, on macOS. Signed builds are planned for both. Until a release says otherwise, treat a download as unsigned and [check its SHA-256 digest](docs/security-audit.md#check-a-download).

| Role | Members |
| --- | --- |
| Committers and reviewers | [Joshua Gardiner](https://github.com/joshua-builds-stuff) |
| Approvers | [Joshua Gardiner](https://github.com/joshua-builds-stuff) |

- **What is signed.** Only the Windows executables (`Snowfall.exe` and `Snowfall-Rune-Windows-x64.exe`) and the macOS apps (`Snowfall.app` and `Snowfall-Rune.app`) of a tagged release. Each one carries the product name Snowfall and the release version.
- **Where they are built.** GitHub Actions builds them from this repository's tagged source on GitHub-hosted runners with the [release workflow](.github/workflows/release.yml). Nothing built on a personal computer is signed or published.
- **Who approves.** An approver confirms every release by hand before signing and again before publication. Each Windows signature also needs an approval in SignPath.
- **Windows.** SignPath Foundation is the publisher named in the signature. It signs a build only after checking that it comes from this repository's workflow.
- **macOS.** The apps are signed with the Apple Developer ID of Joshua Gardiner (team `W9U4FBUB9Q`) and notarized by Apple.

Linux archives, the browser screensaver and the TV source kit are not code signed. `SHA256SUMS` covers every download. A separate signed manifest protects [automatic updates](docs/updates.md#how-a-release-is-trusted). Report a problem with a signed file in a [GitHub issue](https://github.com/joshua-builds-stuff/snowfall/issues).

## Privacy

Snowfall has no accounts, analytics, advertising, telemetry or crash reporting. It sends no settings, window titles or screen contents anywhere. The only network traffic it starts by itself is the update check described below.

| Edition | Network traffic | How to turn it off |
| --- | --- | --- |
| Windows Standard (`Snowfall.exe`) and macOS Standard (`Snowfall.app`) | With automatic updates on, which is the default, a helper asks GitHub for the latest release when Snowfall starts and once a day while it runs. It makes at most one attempt every 23 hours per install. If a newer version exists, it downloads that package from GitHub. | Clear **Automatic updates** in the snowflake menu. |
| Linux Standard and Linux Rune GPU | The same update check and download. | Run `./snowfall updates off`. |
| Windows Rune GPU and macOS Rune GPU | None. These builds have no updater. The Windows build listens for its own menu commands on the local address `127.0.0.1` only. | Nothing to turn off. |
| Browser screensaver | None. It loads only the four local files. | Nothing to turn off. |
| TV app | None. The app requests no Internet permission. | Nothing to turn off. |
| TV installer on your computer | It talks to your TV over your local network with Android's `adb`. The first build downloads Gradle and Android build components from Gradle, Google and Maven Central. | Run it only when you install or update the TV app. |

The update check uses HTTPS and contacts only `github.com` and GitHub's release download hosts. GitHub receives what any download reveals, such as your IP address and the time. [GitHub's privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) covers that data. To opt out before the first start, create an empty `updates-disabled` file in the [settings folder](docs/updates.md#if-an-update-fails) for your system.

Your operating system can make its own requests when it checks a signed app, for example to Apple or Microsoft. Snowfall does not control those.

## Uninstall

Snowfall has no installer and adds no startup entry, service or scheduled task. Quit it from the snowflake menu or with `./snowfall quit`, then delete the items for your edition. The settings folders are shared between editions, so keep them if you still use another one.

| Edition | Delete |
| --- | --- |
| Windows Standard | `Snowfall.exe` and any `.snowfall-update-…` folders beside it. The folders `%APPDATA%\Snowfall` and `%LOCALAPPDATA%\Snowfall`. The registry key `HKEY_CURRENT_USER\Software\Snowfall`. |
| Windows Rune GPU | `Snowfall-Rune-Windows-x64.exe`. The folders `%APPDATA%\Snowfall` and `%LOCALAPPDATA%\Snowfall`. |
| macOS Standard | `Snowfall.app` and any `.snowfall-update-…` folders beside it. The folder `~/Library/Application Support/Snowfall`. The saved settings, with `defaults delete local.snowfall.desktop` in Terminal. |
| macOS Rune GPU | `Snowfall-Rune.app` and the folder `~/Library/Application Support/Snowfall`. The graphics cache that macOS keeps for the app, with `rm -rf "$(getconf DARWIN_USER_CACHE_DIR)local.snowfall.rune"` in Terminal. |
| Linux Standard or Rune GPU | The extracted `Snowfall-Omarchy` or `Snowfall-Rune` folder and any `.snowfall-update-…` folders beside it. The folder `~/.config/snowfall`, or `$XDG_CONFIG_HOME/snowfall` if you set that. |
| Browser screensaver | The folder you extracted. It stores nothing else. |
| TV app | On the TV, uninstall **Snowfall** in **Settings → Apps**, or run `adb uninstall app.shuv.snowfall.tv` from your computer. Then delete the `Snowfall-GoogleTV` folder. |

To delete the Windows registry key, run `reg delete HKCU\Software\Snowfall /f` in Command Prompt. In File Explorer and Finder the `.snowfall-update-…` folders are hidden. They hold the previous version after an automatic update.

Temporary files remove themselves: the Linux control socket and log in `$XDG_RUNTIME_DIR` go when you log out, and macOS clears the Rune control socket in its per-user temporary folder. The TV installer leaves Gradle's shared caches in `~/.gradle` and Android's debug signing key in `~/.android`. Other Android projects use both, so delete them only if you have none.

## License

Snowfall is released under the [MIT License](LICENSE). Copyright (c) 2026 Joshua Gardiner.

The bundled Wayland protocol file and the dependencies built into release binaries carry their own notices. They use permissive open source licenses.
