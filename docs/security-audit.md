# Security checks

**TL;DR** The static scan found three low-severity issues. The repository has no vulnerability reporting policy, and two workflow actions use moving references. Snowfall requires no credentials or `.env` file.

<!-- wtfm:revision -->
> Documents **v1.2.0** (`28bf4f9`) · Doc revision **3** · Updated 2026-12-16
> Latest change: Checked the release workflow and documented five download checksums.
<!-- /wtfm:revision -->

## Check a download

```mermaid
flowchart LR
    A[Download and SHA256SUMS] --> B{Checksum matches?}
    B -->|Yes| C[Open as your user]
    B -->|No| D[Stop and check the download]
```

Follow the [download instructions](../README.md#start-on-omarchy). The checksums cover all five downloads. A matching checksum confirms that the file matches the published digest. Both downloads come from the same release. The Windows build is unsigned. The macOS build uses an ad hoc signature and has no notarization.

## Local access

The desktop app reads window geometry to place drifts. It keeps the window list in memory. The browser screensaver reads local scripts and requests fullscreen only after a button press. It leaves system idle and lock settings unchanged. Neither component needs credentials or a remote service.

## Scope and findings

The release check scanned 57 text files and one workflow. It found no high- or medium-severity issues. The check did not include a dependency advisory scan, code audit or penetration test. The Rune build uses its own Cargo lockfile.

| Severity | Finding | Precaution |
| --- | --- | --- |
| Low | Missing `SECURITY.md` | Check the repository’s private reporting options before sharing details. |
| Low | `dtolnay/rust-toolchain@stable` | Review changes to the action or pin it to a reviewed commit. |
| Low | `Swatinem/rust-cache@v2` | Review changes to the action or pin it to a reviewed commit. |

Keep vulnerability details and personal data out of public issues.
