#!/bin/sh
# Exercise the packaged launcher without starting an overlay or a compositor.
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cp snowfall-rune/linux/snowfall "$tmp/"
cat >"$tmp/stub" <<'STUB'
#!/bin/sh
if [ "$1" = status ]; then exit "${STOPPED:-0}"; fi
printf '%s\n' "$*"
STUB
chmod +x "$tmp/stub"
for arch in aarch64 x86_64; do ln -s stub "$tmp/snowfall-rune-$arch"; done
# Keep Walker and the user's settings out of terminal-mode tests.
ln -s "$(command -v uname)" "$tmp/uname"
ln -s "$(command -v dirname)" "$tmp/dirname"
launch() {
    PATH="$tmp" XDG_CONFIG_HOME="$tmp" "$tmp/snowfall" "$@"
}
[ "$(printf 'quit\n' | launch menu 2>"$tmp/prompt")" = quit ]
grep -q 'Type a command' "$tmp/prompt"
[ "$(printf 'screensaver\n' | STOPPED=1 launch menu 2>/dev/null)" = screensaver ]
[ "$(launch menu </dev/null 2>/dev/null)" = '' ]
[ "$(launch screensaver --seconds 2 --no-clock)" = 'screensaver --seconds 2 --no-clock' ]
[ "$(launch run)" = run ]
mkdir -p "$tmp/config/snowfall" "$tmp/standard"
cfg=$tmp/config/snowfall/settings
cp linux/snowfall "$tmp/standard/"
for arch in aarch64 x86_64; do ln -s ../stub "$tmp/standard/snowfall-$arch"; done
for key in insane cyber peppermint fireice rave meteor; do
    [ "$(printf '%s\n' "$key" | launch menu 2>/dev/null)" = "$key" ]
    [ "$(launch "$key")" = "$key" ]
done

# A Standard launcher must retain the opt-outs and show Blizzard / Grand tour.
# Older Rune parses the entire settings file as a single integer.
for mode in 11 12 13 14 15; do
    full=$((7199 + 512 + (mode << 5)))
    printf '7519\n' >"$cfg"
    printf '%s\n' "$full" >"$tmp/config/snowfall/rune-presets"
    printf 'quit\n' | XDG_CONFIG_HOME="$tmp/config" PATH="$tmp" "$tmp/snowfall" menu > /dev/null 2>"$tmp/rune"
    grep -q '^insane .*●' "$tmp/rune"
    case "$mode" in 11) key=cyber ;; 12) key=peppermint ;; 13) key=fireice ;; 14) key=rave ;; 15) key=meteor ;; esac
    grep -q "^$key .*●" "$tmp/rune"
    printf 'quit\n' | XDG_CONFIG_HOME="$tmp/config" XDG_RUNTIME_DIR="$tmp" PATH="$tmp" "$tmp/standard/snowfall" menu >"$tmp/standard-prompt"
    for key in potato blizzard tour; do grep -q "^$key .*●" "$tmp/standard-prompt"; done
    if grep -Eq '^(characters|tricks) .*●' "$tmp/standard-prompt"; then exit 1; fi
done
for extension in 8191 08 -1 'bad 29' 12345678901234567890; do
    printf '29\n' >"$cfg"
    printf '%s\n' "$extension" >"$tmp/config/snowfall/rune-presets"
    printf 'quit\n' | XDG_CONFIG_HOME="$tmp/config" PATH="$tmp" "$tmp/snowfall" menu >/dev/null 2>"$tmp/rune"
    grep -q '^steady .*●' "$tmp/rune"
    grep -q '^classic .*●' "$tmp/rune"
done
echo 'PASS Rune launcher arguments, menus and shared Standard preferences'
