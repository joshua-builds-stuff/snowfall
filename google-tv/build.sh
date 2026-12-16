#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}"
export ANDROID_HOME="${ANDROID_HOME:-/home/shuv/Android/Sdk}"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/platform-tools:$PATH"

[ -f local.properties ] || echo "sdk.dir=$ANDROID_HOME" > local.properties

./gradlew testDebugUnitTest assembleRelease --console=plain

OUT_DIR="../dist/Snowfall-GoogleTV"
mkdir -p "$OUT_DIR"
cp app/build/outputs/apk/release/app-release.apk "$OUT_DIR/snowfall-googletv.apk"
echo "Built $OUT_DIR/snowfall-googletv.apk"
