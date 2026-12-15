# Changelog

**TL;DR** [v0.1.0](https://github.com/joshua-builds-stuff/snowfall/releases/tag/v0.1.0) includes a ready-to-run Omarchy package. Windows and macOS builds use the source tree.

<!-- wtfm:revision -->
> Documents **v0.1.0** (`a52d916`) · Doc revision **1** · Updated 2026-12-15
> Latest change: Collected the changes in the first Linux release.
<!-- /wtfm:revision -->

## [Unreleased]

- Added desktop mockups, setup instructions, controls and platform verification notes.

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
