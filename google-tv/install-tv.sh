#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

TV_HOST="${1:-${TV_HOST:-10.0.2.140}}"
APK="../dist/Snowfall-GoogleTV/snowfall-googletv.apk"

if [ ! -f "$APK" ]; then
    ./build.sh
fi

case "$TV_HOST" in
    *:*) TARGET="$TV_HOST" ;;
    *)   TARGET="$TV_HOST:5555" ;;
esac

echo "Connecting to Google TV at $TARGET..."
if adb devices | grep -q "^${TARGET}[[:space:]]*unauthorized"; then
    adb disconnect "$TARGET" >/dev/null 2>&1 || true
    sleep 1
fi
adb connect "$TARGET"

echo "Installing Snowfall Google TV ($APK)..."
adb -s "$TARGET" install -r "$APK"

if [ "${SET_SCREENSAVER:-1}" = "1" ]; then
    echo "Registering Snowfall as Google TV system screensaver (Daydream)..."
    adb -s "$TARGET" shell settings put secure screensaver_components app.shuv.snowfall.tv/.SnowfallDreamService || true
    adb -s "$TARGET" shell settings put secure screensaver_enabled 1 || true
fi

if [ "${LAUNCH_NOW:-1}" = "1" ]; then
    echo "Launching Snowfall · Yule Log & Winter..."
    adb -s "$TARGET" shell am start -n app.shuv.snowfall.tv/.MainActivity
fi

echo "Done! Snowfall is installed and running on $TARGET."
