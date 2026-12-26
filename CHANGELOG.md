# Changelog

**TL;DR** Snowfall 1.5.0 brings [Rune GPU](snowfall-rune/README.md) to Apple silicon macOS and Windows 11 x64 alongside Omarchy Linux, expanding the release to eight verified downloads. Auto-updated desktop installs on v1.3.0 or later can [update automatically](docs/updates.md).

<!-- wtfm:revision -->
> Documents **v1.5.0** (`291b721`) · Doc revision **9** · Updated 2026-12-16
> Latest change: Recorded the eight v1.5.0 downloads and cross-platform Rune GPU builds.
<!-- /wtfm:revision -->

## [Unreleased]

### Added

- [MIT License](LICENSE), a [code signing policy](README.md#code-signing-policy), a [privacy statement](README.md#privacy) and [uninstall instructions](README.md#uninstall).
- Release signing for tagged builds: Developer ID signing and notarization for the macOS apps, and Authenticode signing through SignPath Foundation for the Windows executables once that is set up. Releases up to and including v1.5.0 stay unsigned and ad hoc signed.
- `Snowfall-Rune-Windows-x64.exe` now carries the product name and version. `Snowfall.exe` adds company, copyright and product version details.

### Changed

- The automatic updater accepts publisher-signed builds and never replaces a signed installation with an unsigned one. Existing installs [need a bridge release first](docs/updates.md#moving-an-existing-install-to-signed-builds).

## [1.5.0] - 2026-12-16

### Added

- Native macOS 14+ ARM64 (`Snowfall-Rune-macOS-arm64.zip`, Metal) and Windows 11 x64 (`Snowfall-Rune-Windows-x64.exe`, DirectX 12 and Vulkan) downloads for [Rune GPU](snowfall-rune/README.md), with snowflake menu controls, window-top drifts, fullscreen hiding and **Run screensaver** ([#13](https://github.com/joshua-builds-stuff/snowfall/pull/13)).

### Changed

- Release packaging and `SHA256SUMS` now cover eight downloads. Signed automatic updates continue to manage `Snowfall.exe`, `Snowfall-macOS-arm64.zip`, `Snowfall-Omarchy.tar.gz` and `Snowfall-Rune.tar.gz`.

## [1.4.0] - 2026-12-16

### Added

- [Google TV and Android TV](google-tv/README.md) app with four scenes, offline sound, remote controls and an optional system screensaver. The new `Snowfall-GoogleTV-source.zip` includes a desktop installer that supports manual addresses and ADB multicast DNS discovery. It builds the APK locally.
- [Rune GPU](snowfall-rune/README.md) Whiteout, five light shows, a longer Grand tour and two sleigh stunts. Try `./snowfall insane` and `./snowfall meteor` in the Rune folder.

### Changed

- Rune saves its extra presets separately so Standard and older Rune builds can still read shared settings. Whiteout mist moves independently of snow landing on windows. Potato mode skips the mist.
- The TV guide includes four emulator scenes, a remote control walkthrough and help with pairing and reconnection.
- Added [installation and download checks](README.md#download-and-start) for Windows, macOS, both Omarchy editions and the offline browser screensaver.

## [1.3.0] - 2026-12-16

### Added

- Windows, Apple silicon Macs and both Linux editions check for signed updates at startup and daily. Updates install when you quit and preserve your settings. The offline browser screensaver stays separate.
- Turn automatic updates off in the Windows or Mac snowflake menu, or use `./snowfall updates off` on Linux.
- **One manual upgrade is required** for v1.2.0 and earlier. Download the matching package and follow the [update guide](docs/updates.md).

## [1.2.0] - 2026-12-16

### Added

- [Rune GPU](https://github.com/joshua-builds-stuff/snowfall/pull/4) for Wayland and Vulkan on ARM64 and x86-64. Run `./snowfall screensaver` for a fullscreen aurora with an optional clock and date.
- A release workflow that builds five downloads and checks their SHA-256 digests.

### Changed

- The standard desktop apps reuse more rendering data. Compatible display changes preserve accumulated snow.
- The Linux overlay handles high-DPI displays and windows that span monitors.
- The browser screensaver reuses glow sprites and ignores brief pointer movement during fullscreen entry.

### Fixed

- **Send Santa now** and **Dance party now** resume a paused desktop overlay.
- The Rune terminal menu runs the selected command when Walker is unavailable.

## [1.1.0] - 2026-12-15

### Added

- Eleven light modes and seven snow styles, including Grand tour and Blizzard.
- Random sleigh stunts, gift showers, a dancing snowman, penguins and a raccoon.
- A fullscreen WebGL2 screensaver with a 2D fallback and input to exit.
- Native downloads for Windows 11 x64 and Apple silicon macOS, alongside the dual-architecture Omarchy archive.

### Changed

- Cached the evergreen borders and reduced per-frame work. Potato mode limits flake count and update rate.
- Kept existing preferences readable and added separate controls for stunts and characters.
- Added desktop mockups ([#2](https://github.com/joshua-builds-stuff/snowfall/pull/2)) and screenshots of the new effects.

## [0.1.0] - 2026-12-15

### Added

- Omarchy launcher and Wayland overlay for ARM64 and x86-64 ([#1](https://github.com/joshua-builds-stuff/snowfall/pull/1)).
- Four light patterns and a saved gentle twinkle option (`1631b48`).
- Evergreen garland and lights across the top and down both sides of each display (`8604579`).
- Click-through snowfall for Windows 11 and macOS (`f069046`).

```mermaid
flowchart LR
    V[v0.1.0] --> L[Omarchy archive]
    L --> A[ARM64]
    L --> X[x86-64]
    V --> S[Source]
    S --> W[Windows build]
    S --> M[Mac build]
    S --> N[Linux build]
```
