# Security checks

**TL;DR** The static scan found three low-severity issues. The repository has no vulnerability reporting policy, and two workflow actions use moving references. Snowfall requires no credentials or `.env` file.

<!-- wtfm:revision -->
> Documents **v1.3.0** (`d523627`) · Doc revision **4** · Updated 2026-12-16
> Latest change: Added platform checksum commands and refreshed the static scan.
<!-- /wtfm:revision -->

## Check a download

```mermaid
flowchart LR
    A[Download and SHA256SUMS] --> B{Checksum matches?}
    B -->|Yes| C[Open as your user]
    B -->|No| D[Stop and check the download]
```

1. Open the [Snowfall release](https://github.com/joshua-builds-stuff/snowfall/releases/latest). Save your chosen file and `SHA256SUMS` from the same release. Keep the original filenames.
2. Open a terminal in the download folder. Use the command for your system. For the browser ZIP, replace the filename with `Snowfall-Screensaver.zip`.

| System | Calculate the SHA-256 digest |
| --- | --- |
| Windows PowerShell | `(Get-FileHash -Algorithm SHA256 .\Snowfall.exe).Hash` |
| macOS Terminal | `shasum -a 256 Snowfall-macOS-arm64.zip` |
| Omarchy Standard | `sha256sum Snowfall-Omarchy.tar.gz` |
| Omarchy Rune GPU | `sha256sum Snowfall-Rune.tar.gz` |

3. Open `SHA256SUMS` as text. Compare all 64 characters with the row for your file. Uppercase and lowercase letters are equivalent.
4. If the row is missing or the values differ, stop. Otherwise, follow the [installation steps](../README.md#download-and-start). The [Omarchy commands](../README.md#start-on-omarchy) do this comparison for you.

A match confirms that your file agrees with the published checksum. Both files come from the same source. It does not prove who published the file. The Windows build is unsigned. The Mac build has an ad hoc signature and no notarization. Future [native updates](updates.md#how-a-release-is-trusted) use a separate signed manifest.

See Microsoft's [Get-FileHash reference](https://learn.microsoft.com/en-us/powershell/module/microsoft.powershell.utility/get-filehash?view=powershell-5.1) for the PowerShell command.

## Local access

The desktop app reads window geometry to place drifts. It keeps the window list in memory. The browser screensaver reads local scripts and requests fullscreen only after a button press. It leaves system idle and lock settings unchanged. The overlay and browser scene work offline. With automatic updates enabled, native clients contact GitHub over HTTPS for the manifest and applicable downloads.

## Scope and findings

The static check scanned 83 text files and one workflow. It found no high- or medium-severity issues. The check did not include a dependency advisory scan, code audit or penetration test. The Rune build uses its own Cargo lockfile.

| Severity | Finding | Precaution |
| --- | --- | --- |
| Low | Missing `SECURITY.md` | Check the repository’s private reporting options before sharing details. |
| Low | `dtolnay/rust-toolchain@stable` | Review changes to the action or pin it to a reviewed commit. |
| Low | `Swatinem/rust-cache@v2` | Review changes to the action or pin it to a reviewed commit. |

Keep vulnerability details and personal data out of public issues.
