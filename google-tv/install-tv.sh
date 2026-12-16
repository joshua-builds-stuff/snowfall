#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ -n "${JAVA_HOME:-}" ]]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi
if ! command -v java >/dev/null; then
    echo 'Install JDK 17 or 21 and set JAVA_HOME.' >&2
    exit 1
fi
exec java installer/SnowfallInstaller.java "$@"
