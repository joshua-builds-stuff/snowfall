# Changelog

**TL;DR** [Snowfall 1.1.0](https://github.com/joshua-builds-stuff/snowfall/releases/tag/v1.1.0) adds downloadable Windows and Mac builds, new desktop scenes and a separate offline screensaver.

<!-- wtfm:revision -->
> Documents **v1.1.0** (`cb1cac5`) · Doc revision **2** · Updated 2026-12-15
> Latest change: Recorded the 1.1.0 desktop and screensaver release.
<!-- /wtfm:revision -->

## [Unreleased]

_No notable changes._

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
