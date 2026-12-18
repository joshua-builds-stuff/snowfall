#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
app=dist/Snowfall.app
mkdir -p build/Snowfall.iconset "$app/Contents/MacOS" "$app/Contents/Resources" "$app/Contents/Helpers"
(cd updater && go build -trimpath -ldflags="-s -w" -o ../build/snowfall-update ./cmd/update)
helper="$app/Contents/Helpers/snowfall-update"
install -m 755 build/snowfall-update "$helper"
codesign --force --sign - "$helper"
clang++ -std=c++17 -Wall -Wextra -O2 tests/engine.cpp -o build/tests
build/tests
clang++ -std=c++17 -O2 -Wall -Wextra -fobjc-arc -mmacosx-version-min=14.0 \
    -framework Cocoa -framework CoreGraphics -framework Security src/mac.mm -o "$app/Contents/MacOS/Snowfall"
cp src/Info.plist "$app/Contents/"
"$app/Contents/MacOS/Snowfall" --icons
iconutil -c icns build/Snowfall.iconset -o "$app/Contents/Resources/Snowfall.icns"
codesign --force --sign - "$app"
# Optional: replace the ad hoc signature with a Developer ID one.
if [ -n "${SNOWFALL_SIGN_IDENTITY:-}" ]; then
    ./sign-mac.sh "$app"
fi
codesign --verify --strict --deep "$app"
"$app/Contents/MacOS/Snowfall" --self-test
