# Automatic native updates

**TL;DR** If you use v1.2.0 or earlier, [install the latest download once](../README.md#download-and-start). Snowfall v1.3.0 is the first release with the public key needed to verify future updates.

<!-- wtfm:revision -->
> Documents **v1.5.0** (`291b721`) · Doc revision **3** · Updated 2026-12-16
> Latest change: Clarified the four auto-updated packages alongside the eight release downloads.
<!-- /wtfm:revision -->

## Start using automatic updates

```mermaid
flowchart TD
    A[Launch or daily check] --> B{Valid signature and newer version?}
    B -->|No| C[Keep this installation]
    B -->|Yes| D[Download this edition]
    D --> E{Package matches the manifest and app?}
    E -->|No| C
    E -->|Yes| F[Wait for normal exit]
    F -->|Timeout| C
    F -->|Quit| G[Recheck files and replace]
    G --> H[Open Snowfall from its original location]
```

Quit Snowfall before a manual upgrade. Check the release and its publisher. Choose the same edition and architecture to keep using your existing setup.

| Platform | Where to put it | How to turn updates off or on |
| --- | --- | --- |
| Windows 11 x64 Standard | Keep the name `Snowfall.exe` in a private folder on a local NTFS volume under your user profile. | Toggle **Automatic updates** in the notification area menu. |
| macOS 14+ Standard on Apple silicon | Move the entire `Snowfall.app` to a private writable location such as `~/Applications`. | Toggle **Automatic updates** in the menu bar. |
| Omarchy Standard or Rune GPU, ARM64 or x86-64 | Extract the entire matching archive to a fresh private directory under your home folder. Keep the hidden version file and both architectures. | Run `./snowfall updates off`, `./snowfall updates on` or `./snowfall updates status`. The two editions share this preference. |

**Manual updates.** Download a new `Snowfall-Rune-Windows-x64.exe` or `Snowfall-Rune-macOS-arm64.zip` to update the Windows or macOS [Rune GPU](../snowfall-rune/README.md) builds. Extract the browser ZIP into a new folder. For [Google TV and Android TV](../google-tv/README.md#update-or-troubleshoot), get the latest source kit and use the same Android debug key to reinstall. If you compiled Linux for one architecture, rebuild it to update. It lacks the full release layout.

**Switching between Linux editions.** Both use the same settings. Rune v1.4.0 saves Blizzard and Grand tour as fallbacks for Whiteout and the extra lights. Keep `rune-presets` beside `settings` if you back up the configuration. The updater keeps the installed edition and architecture.

Updates default to on in configured builds. The overlay starts a background check at launch and daily while running. The standalone Rune screensaver also checks on startup. The helper limits requests per install to one attempt per 23 hours, including failed downloads. It contacts GitHub for the latest stable manifest and downloads only the matching package if a newer version is available. GitHub receives normal HTTPS request information. Snowfall sends no settings or screen contents.

A verified update waits up to 23 hours for the launching client to exit. Quit normally and give the helper a moment to finish. Open Snowfall as usual. If you quit from a Linux terminal, change back into the **original install path** before running `./snowfall` again. A shell can still be inside the previous folder after replacement. The helper never forces a restart. If you stay open past the deadline, the next daily check can try again.

## If an update fails

- Keep using the current version while offline. If a download is missing, damaged, too old or for another edition, the helper leaves the installation alone.
- Turn off updates to cancel a pending install before quitting. To opt out before first launch, create an empty `updates-disabled` file in the appropriate folder below. The menu or launcher shows the preference, not the success of the latest check.
- Keep personal files outside the Linux package and Mac app. Extra files, links or changed permissions can prevent an update. Use a fresh private folder if necessary. Avoid network shares, shared writable folders, administrator privileges and read-only installations. Leave OS security controls enabled.
- Successful replacements leave the previous client in a sibling `.snowfall-update-<old version>-<random>` folder. A failed or interrupted attempt may leave staging data with a similar name. If the new build fails to launch, disable updates and quit. Prefer reinstalling a known-good release from GitHub. To restore a verified backup, keep the failing copy separately and move the whole previous app, package or executable back to its original path. Never run an unidentified staging copy. Once an upgrade is working and no update is pending, you can remove its old backup.

| Platform | Update preference and per-install lock files |
| --- | --- |
| Windows | `%APPDATA%\Snowfall` in the roaming profile. The helper cache is in `%LOCALAPPDATA%\Snowfall`. |
| Mac | `~/Library/Application Support/Snowfall` |
| Linux | `$XDG_CONFIG_HOME/snowfall` or `~/.config/snowfall` |

## How a release is trusted

The helper accepts only the `auto` launch action. Its key, repository, stable channel and supported packages are built in. It derives the destination from the installed bundle or helper path on Unix and the verified parent process on Windows. It never uses a destination, command, executable path or download URL supplied by a manifest.

The release tooling signs a canonical JSON payload with Ed25519 under a Snowfall-specific domain. The envelope is `Snowfall-update.json`. Each of the four native assets has a fixed name, exact byte count and SHA-256 digest. The helper checks the signature before selecting a strictly newer numeric version, then fetches that tag's asset over HTTPS. Downloads and expanded contents have size limits. Only known regular files are written, using fixed paths and modes. The helper validates architecture, edition, version, package completeness and embedded helper identity before replacement.

The updater holds a per-install lock, stages on the same filesystem and compares the installed and staged files again after the exit wait. It exchanges directories atomically on Linux and macOS. On Windows it saves and flushes the previous executable before a same-volume replacement. If verification immediately after replacement fails, it checks the target identity and backup before attempting rollback. It does not monitor later launches for crashes.

Manifest signing is separate from code signing. It neither notarizes a Mac app nor adds a Windows publisher certificate.

### Publisher policy

Releases up to and including v1.5.0 are unsigned on Windows and ad hoc signed on macOS. [Signed builds are planned](../README.md#code-signing-policy). The helper in v1.3.0 to v1.5.0 accepts only an ad hoc Mac bundle and a Windows image without a certificate table.

Later helpers keep accepting those builds and also accept a build signed by the release publisher. On every check, for both the installed copy and the downloaded one:

| Platform | Accepted | Stops the update |
| --- | --- | --- |
| Windows | No certificate table, or an embedded Authenticode signature that Windows verifies and whose signer is `SignPath Foundation`. | Any other signer, a signature Windows rejects, a malformed certificate table or data after it. |
| macOS | An ad hoc signature, or a Developer ID signature from team `W9U4FBUB9Q` for `local.snowfall.desktop`, with or without a stapled notarization ticket. The whole bundle must pass a strict check. | Any other identity, a broken seal or an unexpected file. |

The helper never replaces a signed installation with an unsigned or ad hoc build. The pinned identities are in `updater/publisher.go`. Windows verifies the signature without prompts or revocation downloads. It can still fetch a missing certificate from Microsoft or the certificate authority to complete the chain.

### Moving an existing install to signed builds

An install of v1.3.0 to v1.5.0 cannot install a signed package. Its helper rejects the Windows certificate table and the Mac notarization ticket, then keeps the current version without a message. Such an install needs two steps:

1. A **bridge release** that ships the new helper inside packages the old helper accepts: an unsigned `Snowfall.exe` and an ad hoc `Snowfall-macOS-arm64.zip`. This is the default. `SIGN_AUTO_UPDATED_PACKAGES` in `.github/workflows/release.yml` is `'false'`.
2. A later release with that switch set to `'true'`. Installs that reached the bridge update to the signed build automatically.

An install that never runs while the bridge is the latest release stays on its old version. [Install the latest download once](../README.md#download-and-start) by hand. The Linux packages and the Rune GPU downloads for Windows and macOS are unaffected. The Rune GPU downloads are signed as soon as signing is configured.

## Release setup for maintainers

1. Use Go 1.26.x and keep the existing `updater/public-key.txt` for every Snowfall release. Generating a new key would break automatic updates for existing clients. Only for a new, independent distribution, run `go run ./cmd/sign keygen /private/path/outside-the-repository` inside `updater/` on a trusted offline system. Back up the Base64 seed securely and commit only the public key with a final LF.
2. Configure a protected GitHub environment named `snowfall-release`. Restrict deployment to trusted version tags, protect tag creation and require review of the tagged code and workflow before exposing the signing secret. Store the seed as environment secret `SNOWFALL_SIGNING_SEED`. Keep it out of repository files, logs and build jobs. A key change requires a new manual bootstrap for users pinned to the previous key.
3. Use a new stable `vX.Y.Z` tag. Match the three-part version in `updater/VERSION`, both Mac `Info.plist` short versions (`src/Info.plist` and `snowfall-rune/macos/Info.plist`), both Windows version fields and the file and product version strings in `src/windows.rc`, Rune Cargo manifest and lockfile. The Rune Windows executable takes its version resource from the Cargo manifest. Increment both Mac bundle build numbers. Review all changes before tagging. Never move a published tag or overwrite an existing release.
4. Normal CI tests the clients, validates the four auto-updated native packages with a disposable signing key and exercises Linux transitions. Packaging also builds the macOS and Windows Rune GPU downloads, extracts the TV source kit and tests its installer. On a version tag, the [signing job](implementation.md#release-signing) first replaces the configured Windows and macOS builds with publisher-signed ones, so `SHA256SUMS` and the manifest describe the signed files. The protected publish job checks the exact tag and seed, signs the four auto-updated native entries and creates a release. `SHA256SUMS` covers all eight downloads. The macOS and Windows Rune builds, browser ZIP and TV source kit stay outside the signed native manifest. A missing or mismatched key stops publication. Keep the newest supported stable release marked latest. The first configured release establishes client trust for subsequent releases.

## Local verification

Run `go test ./...` and `go vet ./...` from `updater/` under an ordinary account. Use a private temporary directory. On Windows, set both `TEMP` and `TMP` to a private directory under the local profile. Run the [native build and control tests](implementation.md#build-test-and-run) as well.

- Run `go run ./cmd/sign check /path/to/release` from `updater/` with the four complete native downloads built from the same source and key. This checks package structure and performs an in-memory signing round trip. It writes no manifest.
- From the repository root on Linux, run `./tests/update-transitions.sh /path/to/stage` with the two assembled dual-architecture folders used by the release workflow. It creates temporary packages and exercises both editions without launching clients or contacting the update service.
- To check a publisher-signed build against the build it replaces, set `SNOWFALL_TEST_UNSIGNED` and `SNOWFALL_TEST_SIGNED` to the two `Snowfall.exe` files or `Snowfall.app` bundles and run `go test -count=1 -v -run TestSignedRelease ./cmd/update`. The release workflow does this before it packages a signed build.
- For native fixture tests, set `SNOWFALL_TEST_FIXTURES` to a temporary directory containing `fixture-1.2.0/release/` and `fixture-1.2.1/release/`. Set `SNOWFALL_TEST_VERSIONS` to two other versions, such as `1.5.0,1.5.1`, to use differently numbered fixtures. Build both test versions with the same verification key and matching native version fields. Keep each Windows helper at `fixture-<version>/build/snowfall-update.exe`. Run `go test -count=1 -v ./cmd/update`. Set `SNOWFALL_TEST_RUNE=1` for Rune. The tests inject a local download source and a disposable signing key. With an isolated test key embedded and a real test manifest in the second release folder, set `SNOWFALL_TEST_SIGNED=1` to verify that manifest instead. These overrides exist only in test code.

Local tests used disposable builds and a simulated download source. They covered Windows 11 x64 with MSVC and a cross-built Go helper, Apple silicon, Linux ARM64 in a VM and Linux x86-64 under emulation. They exercised opt-out, interruption, concurrency, modified packages, rollback and successful transitions. See the [release checks](implementation.md#what-was-checked) for the hosted workflow and public downloads. These checks did not upgrade a live installation.
