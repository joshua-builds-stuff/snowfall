# Security checks

**TL;DR** The static scan found one remaining low-severity gap: the repository has no vulnerability reporting policy (`SECURITY.md`). Local `.env` and `.env.*` files are now ignored in `.gitignore`. Snowfall requires no credentials or `.env` file.

<!-- wtfm:revision -->
> Documents **v1.1.0** (`cb1cac5`) · Doc revision **2** · Updated 2026-12-15
> Latest change: Checked the four release packages and local screensaver behavior.
<!-- /wtfm:revision -->

## Check a download

```mermaid
flowchart LR
    A[Download and SHA256SUMS] --> B{Checksum matches?}
    B -->|Yes| C[Open as your user]
    B -->|No| D[Stop and check the download]
```

Follow the [download instructions](../README.md#start-on-omarchy). The checksums cover all four downloads. A matching checksum confirms that the file matches the published digest. Both downloads come from the same release. The Windows build is unsigned. The macOS build uses an ad hoc signature and has no notarization.

## Local access

The desktop app reads window geometry to place drifts. It keeps the window list in memory. The screensaver reads local scripts and requests fullscreen only after a button press. It leaves system idle and lock settings unchanged. Neither component needs credentials or a remote service.

## Scope and findings

The v1.1.0 scan checked 42 text files in the source tree for secret-like strings, repository policy, lockfiles and workflow configuration. It found no high- or medium-severity issues. The release workflow and Rune lockfile were added after that scan. The scan did not include dependency advisory checks, a code audit or penetration testing.

| Severity | Finding | Status / Precaution |
| --- | --- | --- |
| Low | Missing `SECURITY.md` | Open — check the repository's private reporting options before sharing details. |
| Low | `.env` / `.env.*` ignore rules in `.gitignore` | Resolved — `.gitignore` now ignores `.env` and `.env.*`. Keep local credentials outside the checkout. |

Keep vulnerability details and personal data out of public issues.
