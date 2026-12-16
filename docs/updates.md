# Automatic native updates

**v1.2.0 and earlier require one manual upgrade.** The updater is in development. No published download has been changed. Until a release includes the verification key and a signed manifest, continue to install updates manually.

## Start using automatic updates

When the first update-enabled release is available, quit Snowfall and install that release once from [GitHub Releases](https://github.com/joshua-builds-stuff/snowfall/releases). Check the release and its publisher before opening it. Keep your existing settings. Use the same edition and architecture you use today.

| Platform | Where to put it | How to turn updates off or on |
| --- | --- | --- |
| Windows 11 x64 | Keep the name `Snowfall.exe` in a private folder on a local NTFS volume under your user profile. | Toggle **Automatic updates** in the notification area menu. |
| macOS 14+ on Apple silicon | Move the entire `Snowfall.app` to a private writable location such as `~/Applications`. | Toggle **Automatic updates** in the menu bar. |
| Omarchy Standard or Rune GPU, ARM64 or x86-64 | Extract the entire matching archive to a fresh private directory under your home folder. Keep the hidden version file and both architectures. | Run `./snowfall updates off`, `./snowfall updates on` or `./snowfall updates status`. The two editions share this preference. |

The browser screensaver remains offline and updates manually. A single-architecture Linux source build does not have the complete release layout. Rebuild it from source.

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

The current trust policy accepts ad hoc Mac bundles only after strict signature checks and Windows images without a certificate table. It declines developer-signed or Authenticode-signed installations until a publisher policy is added. Manifest signing neither notarizes a Mac app nor adds a Windows publisher certificate.

## Release setup for maintainers

1. Use Go 1.26.x. On a trusted offline system, inside `updater/`, run `go run ./cmd/sign keygen /private/path/outside-the-repository` with a **new** private file path. It writes the Base64 seed to that file and prints only the public key. Protect the seed and its backup. Put the public line with a final LF in `updater/public-key.txt` in place of `UNCONFIGURED`. Commit only the public key before building the bootstrap release. Without a configured key the helper returns before network access.
2. Configure a protected GitHub environment named `snowfall-release`. Restrict deployment to trusted version tags, protect tag creation and require review of the tagged code and workflow before exposing the signing secret. Store the seed as environment secret `SNOWFALL_SIGNING_SEED`. Keep it out of repository files, logs and build jobs. A key change requires a new manual bootstrap for users pinned to the previous key.
3. Use a new stable `vX.Y.Z` tag. Match the three-part version in `updater/VERSION`, Mac short version, both Windows version fields and file version string, Rune Cargo manifest and lockfile. Increment the Mac bundle build number. Review all changes before tagging. Never move a published tag or overwrite an existing release.
4. Normal CI tests the clients, validates all four native packages with a disposable signing key and exercises Linux transitions. The protected publish job checks the exact tag and seed, writes the manifest and creates a release with the existing downloads, checksums and manifest. A missing or mismatched key stops publication. Keep the newest supported stable release marked latest. The first configured release establishes client trust for subsequent releases.

## Local verification

Run `go test ./...` and `go vet ./...` from `updater/` under an ordinary account. Use a private temporary directory. On Windows, set both `TEMP` and `TMP` to a private directory under the local profile. Run the [native build and control tests](implementation.md#build-test-and-run) as well.

- Run `go run ./cmd/sign check /path/to/release` from `updater/` with the four complete native downloads built from the same source and key. This checks package structure and performs an in-memory signing round trip. It writes no manifest.
- From the repository root on Linux, run `./tests/update-transitions.sh /path/to/stage` with the two assembled dual-architecture folders used by the release workflow. It creates temporary packages and exercises both editions without launching clients or contacting the update service.
- For native fixture tests, set `SNOWFALL_TEST_FIXTURES` to a temporary directory containing `fixture-1.2.0/release/` and `fixture-1.2.1/release/`. Build both test versions with the same verification key and matching native version fields. Keep each Windows helper at `fixture-<version>/build/snowfall-update.exe`. Run `go test -count=1 -v ./cmd/update`. Set `SNOWFALL_TEST_RUNE=1` for Rune. The tests inject a local download source and a disposable signing key. With an isolated test key embedded and a real test manifest in the second release folder, set `SNOWFALL_TEST_SIGNED=1` to verify that manifest instead. These overrides exist only in test code.

Local tests used disposable builds and a simulated download source. They covered Windows 11 x64 with MSVC and a cross-built Go helper, Apple silicon, Linux ARM64 in a VM and Linux x86-64 under emulation. They exercised opt-out, interruption, concurrency, modified packages, rollback and successful transitions. The public update service, hosted workflow, non-elevated Windows GUI launch through exit, physical Linux hardware and owner installations were outside these tests.
