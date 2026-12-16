#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

if [[ -n "${JAVA_HOME:-}" ]]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi
if [[ -z "${ANDROID_HOME:-}" && ! -f local.properties ]]; then
    for sdk in "${ANDROID_SDK_ROOT:-}" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
        if [[ -n "$sdk" && -d "$sdk/platforms" ]]; then
            export ANDROID_HOME="$sdk"
            break
        fi
    done
fi

# A developer's local debug key is only for sideloading. Keep release builds unsigned.
./gradlew testDebugUnitTest assembleDebug assembleRelease --console=plain

out=../dist/Snowfall-GoogleTV
mkdir -p "$out"
cp app/build/outputs/apk/debug/app-debug.apk "$out/snowfall-googletv.apk"
echo "Built $out/snowfall-googletv.apk for local testing"
