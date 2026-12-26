#!/bin/bash
# Sign a Snowfall app bundle for distribution outside the Mac App Store:
# hardened runtime, secure timestamp, nested executables first, no --deep.
#
#   SNOWFALL_SIGN_IDENTITY="Developer ID Application: ..." ./sign-mac.sh dist/Snowfall.app
#
# SNOWFALL_SIGN_IDENTITY   certificate name or SHA-1, or - for an ad hoc
#                          rehearsal of the same options without a timestamp
# SNOWFALL_SIGN_KEYCHAIN   optional keychain that holds the identity
set -euo pipefail
app=${1:?usage: sign-mac.sh APP.app}
identity=${SNOWFALL_SIGN_IDENTITY:?Set SNOWFALL_SIGN_IDENTITY to a signing identity, or - for ad hoc}
main=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleExecutable' "$app/Contents/Info.plist")
[ -x "$app/Contents/MacOS/$main" ] || { echo "Missing $app/Contents/MacOS/$main" >&2; exit 1; }

options=(--force --options runtime --sign "$identity")
if [ "$identity" = - ]; then
    options+=(--timestamp=none)
else
    options+=(--timestamp)
fi
if [ -n "${SNOWFALL_SIGN_KEYCHAIN:-}" ]; then
    options+=(--keychain "$SNOWFALL_SIGN_KEYCHAIN")
fi

# Inside out: every other Mach-O file in the bundle, then the bundle itself,
# which seals them. Snowfall needs no entitlements under the hardened runtime.
while IFS= read -r -d '' file; do
    [ "$file" = "$app/Contents/MacOS/$main" ] && continue
    if /usr/bin/file -b "$file" | grep -q '^Mach-O'; then
        codesign "${options[@]}" "$file"
    fi
done < <(find "$app/Contents" -type f -print0)
codesign "${options[@]}" "$app"

codesign --verify --strict --verbose=2 "$app"
while IFS= read -r -d '' file; do
    if /usr/bin/file -b "$file" | grep -q '^Mach-O'; then
        codesign --verify --strict "$file"
        details=$(codesign -dv "$file" 2>&1)
        case "$details" in
            *flags=*runtime*) ;;
            *) echo "No hardened runtime: $file" >&2; exit 1 ;;
        esac
    fi
done < <(find "$app/Contents" -type f -print0)
echo "Signed $app with the hardened runtime"
