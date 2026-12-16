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
echo 'PASS Rune terminal menu and launcher arguments'
