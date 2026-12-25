#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
clang++ -std=c++17 -Wall -Wextra -fobjc-arc -framework Cocoa -framework CoreGraphics -framework QuartzCore -framework IOSurface -framework Security tests/mac.mm -o build/MacUITest
build/MacUITest
clang++ -std=c++17 -O2 -Wall -Wextra -fobjc-arc -framework Cocoa -framework CoreGraphics -framework QuartzCore -framework IOSurface \
    -framework Security -framework Metal tests/mac_present_bench.mm -o build/present-bench
build/present-bench --verify
