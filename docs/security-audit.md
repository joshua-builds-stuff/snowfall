# Security checks

**TL;DR** The static scan found two low-severity gaps. The repository has no vulnerability reporting policy, and Git does not ignore local `.env` files. Snowfall requires no credentials or `.env` file.

<!-- wtfm:revision -->
> Documents **v0.1.0** (`a52d916`) · Doc revision **1** · Updated 2026-12-15
> Latest change: Recorded two low-severity repository findings.
<!-- /wtfm:revision -->

## Check a download

```mermaid
flowchart LR
    A[Linux archive and SHA256SUMS] --> B{Checksum matches?}
    B -->|Yes| C[Extract as your user]
    B -->|No| D[Stop and check the download]
```

Follow the [download instructions](../README.md#start-on-omarchy). A matching checksum confirms that the file matches the published digest. Both downloads come from the same release. The Windows build is unsigned. The macOS build uses an ad hoc signature and has no notarization.

## Scope and findings

The scan checked the source tree for secret-like strings, repository policy, lockfiles and workflow configuration. It found no high- or medium-severity issues. There were no GitHub Actions workflows or package lockfiles to inspect. The scan did not include dependency advisory checks, a code audit or penetration testing.

| Severity | Finding | Precaution |
| --- | --- | --- |
| Low | Missing `SECURITY.md` | Check the repository's private reporting options before sharing details. |
| Low | No `.env` rule in `.gitignore` | Keep local credentials outside the checkout. Review staged files before committing. |

Keep vulnerability details and personal data out of public issues.
