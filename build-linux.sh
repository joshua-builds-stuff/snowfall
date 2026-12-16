#!/bin/sh
set -eu
cd "$(dirname "$0")"
out=dist/Snowfall-Omarchy
mkdir -p build/linux "$out"
arch=$(uname -m)
case "$arch" in aarch64|x86_64) ;; *) echo "Unsupported architecture: $arch" >&2; exit 1;; esac
wayland-scanner client-header linux/wlr-layer-shell-unstable-v1.xml build/linux/layer-raw.h
# Older protocol XML uses the C++ keyword namespace for a C parameter.
sed 's/\bnamespace\b/layer_namespace/g' build/linux/layer-raw.h > build/linux/layer.h
wayland-scanner private-code linux/wlr-layer-shell-unstable-v1.xml build/linux/layer.c
wayland-scanner private-code "$(pkg-config --variable=pkgdatadir wayland-protocols)/stable/xdg-shell/xdg-shell.xml" build/linux/xdg.c
for name in layer xdg; do
    cc -O2 $(pkg-config --cflags wayland-client) -c build/linux/$name.c -o build/linux/$name.o
done
for name in engine hypr linux_updates; do
    c++ -std=c++17 -O2 -Wall -Wextra -I/usr/include/nlohmann tests/$name.cpp -o build/linux/$name
    build/linux/$name
done
c++ -std=c++17 -O2 -Wall -Wextra -Ibuild/linux -I/usr/include/nlohmann src/linux.cpp \
    build/linux/layer.o build/linux/xdg.o $(pkg-config --cflags --libs wayland-client) -o "$out/snowfall-$arch"
(cd updater && go build -trimpath -ldflags="-s -w -X main.edition=snowfall-updater:standard" \
    -o "../dist/Snowfall-Omarchy/snowfall-update-$arch" ./cmd/update)
printf 'standard %s\n' "$(cat updater/VERSION)" >"$out/.snowfall-version"
sh tests/linux-updates.sh
cp linux/snowfall linux/README.txt "$out/"
