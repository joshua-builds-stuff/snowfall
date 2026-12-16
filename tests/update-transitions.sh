#!/bin/sh
# Use the assembled dual-architecture Linux clients, replacing only the
# versioned helpers and markers in private copies. Never run a client here.
set -eu
cd "$(dirname "$0")/.."
stage=${1:-stage}
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export COPYFILE_DISABLE=1
for version in 1.2.0 1.2.1; do
    fixture="$tmp/fixture-$version"
    mkdir -p "$fixture/release"
    cp -R updater "$fixture/"
    printf '%s\n' "$version" > "$fixture/updater/VERSION"
    for sku in standard rune; do
        folder=Snowfall-Omarchy
        if [ "$sku" = rune ]; then folder=Snowfall-Rune; fi
        cp -R "$stage/$folder" "$fixture/"
        printf '%s %s\n' "$sku" "$version" > "$fixture/$folder/.snowfall-version"
        for arch in amd64 arm64; do
            cpu=x86_64
            if [ "$arch" = arm64 ]; then cpu=aarch64; fi
            (cd "$fixture/updater" && GOOS=linux GOARCH="$arch" CGO_ENABLED=0 \
                go build -trimpath -ldflags="-s -w -X main.edition=snowfall-updater:$sku" \
                -o "../$folder/snowfall-update-$cpu" ./cmd/update)
        done
        tar -czf "$fixture/release/$folder.tar.gz" -C "$fixture" "$folder"
    done
done
export SNOWFALL_TEST_FIXTURES="$tmp"
cd updater
for rune in 0 1; do
    SNOWFALL_TEST_RUNE=$rune go test -count=1 -v -run '^TestTransition$' ./cmd/update
done
