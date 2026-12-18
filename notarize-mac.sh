#!/bin/bash
# Notarize a Developer ID signed app, staple the ticket and write the final
# ZIP from the stapled bundle. Run sign-mac.sh first.
#
#   ./notarize-mac.sh dist/Snowfall.app release/Snowfall-macOS-arm64.zip
#
# APPLE_API_KEY_PATH    App Store Connect API key (.p8 file)
# APPLE_API_KEY_ID      its key ID
# APPLE_API_ISSUER_ID   its issuer ID
# APPLE_TEAM_ID         optional: require this team in the signature
# SNOWFALL_NOTARY_TIMEOUT  optional wait for Apple, default 45m
set -euo pipefail
app=${1:?usage: notarize-mac.sh APP.app OUTPUT.zip}
zip=${2:?usage: notarize-mac.sh APP.app OUTPUT.zip}
: "${APPLE_API_KEY_PATH:?Set APPLE_API_KEY_PATH}" "${APPLE_API_KEY_ID:?Set APPLE_API_KEY_ID}" "${APPLE_API_ISSUER_ID:?Set APPLE_API_ISSUER_ID}"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
notary=(--key "$APPLE_API_KEY_PATH" --key-id "$APPLE_API_KEY_ID" --issuer "$APPLE_API_ISSUER_ID")

codesign --verify --strict --verbose=2 "$app"
ditto -c -k --norsrc --keepParent "$app" "$work/submit.zip"
# notarytool can exit 0 for a rejected submission. Read the status.
xcrun notarytool submit "$work/submit.zip" "${notary[@]}" --wait \
    --timeout "${SNOWFALL_NOTARY_TIMEOUT:-45m}" --output-format json >"$work/result.json" || true
id=$(plutil -extract id raw -o - "$work/result.json" 2>/dev/null || true)
status=$(plutil -extract status raw -o - "$work/result.json" 2>/dev/null || true)
echo "Notarization ${id:-without a submission ID}: ${status:-no status}"
if [ "$status" != Accepted ]; then
    [ -n "$id" ] && xcrun notarytool log "$id" "${notary[@]}" >&2 || true
    exit 1
fi

xcrun stapler staple "$app"
xcrun stapler validate "$app"
codesign --verify --strict --verbose=2 "$app"
# -R notarized needs the ticket this bundle now carries or Apple's online copy.
codesign --verify --strict -R=notarized --check-notarization "$app"
if [ -n "${APPLE_TEAM_ID:-}" ]; then
    details=$(codesign -dv "$app" 2>&1)
    case "$details" in
        *"TeamIdentifier=$APPLE_TEAM_ID"*) ;;
        *) echo "Unexpected signing team" >&2; exit 1 ;;
    esac
fi
# Gatekeeper's own verdict. A machine with assessments turned off accepts
# everything, so that answer proves nothing and is reported, not trusted.
assessment=$(spctl -a -t exec -vv "$app" 2>&1) || { echo "$assessment" >&2; exit 1; }
echo "$assessment"
case "$assessment" in
    *'source=Notarized Developer ID'*) ;;
    *'override=security disabled'*) echo "Gatekeeper assessments are disabled here; relying on the codesign and stapler checks" >&2 ;;
    *) echo "Gatekeeper did not report a notarized Developer ID app" >&2; exit 1 ;;
esac

mkdir -p "$(dirname "$zip")"
rm -f "$zip"
ditto -c -k --norsrc --keepParent "$app" "$zip"
echo "Wrote $zip from the stapled $app"
