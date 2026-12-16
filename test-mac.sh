#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
mkdir -p build
clang++ -std=c++17 -Wall -Wextra -fobjc-arc -framework Cocoa -framework CoreGraphics -framework Security tests/mac.mm -o build/MacUITest
build/MacUITest
