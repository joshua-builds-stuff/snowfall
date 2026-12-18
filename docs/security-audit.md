# Security checks

**TL;DR** The static scan found three low-severity issues. The repository has no vulnerability reporting policy, and two workflow actions use moving references. The TV installer requires approval on the selected device.

<!-- wtfm:revision -->
> Documents **v1.5.0** (`d036d62`) · Doc revision **7** · Updated 2026-12-16
> Latest change: Ordered SHA-256 verification examples with the recommended Rune GPU downloads first.
<!-- /wtfm:revision -->

## Check a download

```mermaid
flowchart LR
    A[Download and SHA256SUMS] --> B{Checksum matches?}
    B -->|Yes| C[Open as your user]
    B -->|No| D[Stop and check the download]
```

1. Open the [Snowfall release](https://github.com/joshua-builds-stuff/snowfall/releases/latest). Save your chosen file and `SHA256SUMS` from the same release. Keep the original filenames.
2. Open a terminal in the download folder. Use the command for your system. Replace the filename when checking a Standard fallback download (`Snowfall.exe`, `Snowfall-macOS-arm64.zip`, `Snowfall-Omarchy.tar.gz`), `Snowfall-Screensaver.zip` or `Snowfall-GoogleTV-source.zip`.

| System | Calculate the SHA-256 digest |
| --- | --- |
| Windows PowerShell (Rune GPU) | `(Get-FileHash -Algorithm SHA256 .\Snowfall-Rune-Windows-x64.exe).Hash` |
| macOS Terminal (Rune GPU) | `shasum -a 256 Snowfall-Rune-macOS-arm64.zip` |
| Omarchy Rune GPU | `sha256sum Snowfall-Rune.tar.gz` |
| Omarchy Standard | `sha256sum Snowfall-Omarchy.tar.gz` |

3. Open `SHA256SUMS` as text. Compare all 64 characters with the row for your file. Uppercase and lowercase letters are equivalent.
4. If the row is missing or the values differ, stop. Otherwise, follow the [installation steps](../README.md#download-and-start). The [Omarchy commands](../README.md#start-on-omarchy) do this comparison for you.

A match confirms that your file agrees with the published checksum. Both files come from the same source. It does not prove who published the file. In releases up to and including v1.5.0, the Windows builds are unsigned and the Mac builds have an ad hoc signature and no notarization. [Signed builds are planned](../README.md#code-signing-policy). Future [native updates](updates.md#how-a-release-is-trusted) use a separate signed manifest.

See Microsoft's [Get-FileHash reference](https://learn.microsoft.com/en-us/powershell/module/microsoft.powershell.utility/get-filehash?view=powershell-5.1) for the PowerShell command.

## Local access

The desktop app reads window geometry to place drifts. It keeps the window list in memory. On macOS, Rune places its Unix control socket inside a `0700` per-user temporary directory. On Windows, Rune binds its control socket to `127.0.0.1` and authenticates commands with a per-launch random token stored under `%LOCALAPPDATA%\Snowfall`. The browser screensaver reads local scripts and requests fullscreen only after a button press. It leaves system idle and lock settings unchanged. The overlay and browser scene work offline. With automatic updates enabled, the four auto-updated native clients contact GitHub over HTTPS for the manifest and applicable downloads.

### TV installation and playback

The TV source kit includes a Gradle wrapper. The first build downloads dependencies. The release workflow tests the extracted installer. The [Android workflow](https://github.com/joshua-builds-stuff/snowfall/blob/main/.github/workflows/google-tv.yml) checks the wrapper JAR digest. The wrapper settings include the Gradle distribution digest.

Use a trusted computer and network. Approve only your own computer on the TV. Pairing and installation can use different ports. Confirm the model and address before installation. If the connection changes, the installer requires a new check. Turn off wireless debugging when you finish if you no longer need it.

The installed TV app requests no Internet permission. The screensaver service requires Android's `BIND_DREAM_SERVICE` permission. Keep your local Android signing key private. The [signed desktop updater](updates.md#how-a-release-is-trusted) covers `Snowfall.exe`, `Snowfall-macOS-arm64.zip`, `Snowfall-Omarchy.tar.gz` and `Snowfall-Rune.tar.gz`. It does not sign or install the macOS or Windows Rune GPU downloads, the TV kit or the browser ZIP.

## Scope and findings

The static check scanned 118 text files and two workflows. It found no high- or medium-severity issues and seven low-severity findings across three distinct rules (missing `SECURITY.md` plus moving action tags in the three Rune build jobs). The check did not include a dependency advisory scan, code audit or penetration test. The Rune build uses its own Cargo lockfile.

| Severity | Finding | Precaution |
| --- | --- | --- |
| Low | Missing `SECURITY.md` | Check the repository’s private reporting options before sharing details. |
| Low | `dtolnay/rust-toolchain@stable` | Review changes to the action or pin it to a reviewed commit. |
| Low | `Swatinem/rust-cache@v2` | Review changes to the action or pin it to a reviewed commit. |

Keep vulnerability details and personal data out of public issues.
