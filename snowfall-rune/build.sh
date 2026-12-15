#!/bin/sh
set -eu
cd "$(dirname "$0")"
arch=$(uname -m)
case "$arch" in
    aarch64|arm64) arch=aarch64 ;;
    x86_64|amd64) arch=x86_64 ;;
    *) echo "Unsupported architecture: $arch" >&2; exit 1 ;;
esac
cargo test
cargo build --release
out=../dist/Snowfall-Rune
mkdir -p "$out"
install -m 0755 "target/release/snowfall-rune" "$out/snowfall-rune-$arch"
install -m 0755 linux/snowfall "$out/snowfall"
install -m 0644 linux/README.txt "$out/README.txt"
echo "Built $out/snowfall-rune-$arch"
