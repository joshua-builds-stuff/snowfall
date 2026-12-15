#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
app=dist/Snowfall.app
mkdir -p build/Snowfall.iconset "$app/Contents/MacOS" "$app/Contents/Resources"
clang++ -std=c++17 -Wall -Wextra -O2 tests/engine.cpp -o build/tests
build/tests
clang++ -std=c++17 -O2 -Wall -Wextra -fobjc-arc -mmacosx-version-min=14.0 \
    -framework Cocoa -framework CoreGraphics src/mac.mm -o "$app/Contents/MacOS/Snowfall"
cp src/Info.plist "$app/Contents/"
"$app/Contents/MacOS/Snowfall" --icons
iconutil -c icns build/Snowfall.iconset -o "$app/Contents/Resources/Snowfall.icns"
codesign --force --sign - "$app"
codesign --verify --strict "$app"
"$app/Contents/MacOS/Snowfall" --self-test
