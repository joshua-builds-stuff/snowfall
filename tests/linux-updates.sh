#!/bin/sh
# No desktop, network, helper or local configuration involved.
set -eu
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export HOME="$tmp/home" XDG_CONFIG_HOME="$tmp/config with spaces"
unset XDG_RUNTIME_DIR
mkdir -p "$XDG_CONFIG_HOME/snowfall"
printf '1234\n' > "$XDG_CONFIG_HOME/snowfall/settings"
backup=$tmp/.snowfall-update-1.2.0-retired/install
mkdir -p "$backup"
for app in linux/snowfall snowfall-rune/linux/snowfall; do
    cp "$app" "$backup/snowfall"
    if (cd "$backup" && ./snowfall start) 2>"$tmp/error"; then exit 1; fi
    grep -q 'original install path' "$tmp/error"
    [ "$("$app" updates status)" = 'Automatic updates are on.' ]
    [ "$("$app" updates off)" = 'Automatic updates are off.' ]
    "$app" updates off >/dev/null
    [ -f "$XDG_CONFIG_HOME/snowfall/updates-disabled" ]
    [ "$(linux/snowfall updates)" = 'Automatic updates are off.' ]
    [ "$(snowfall-rune/linux/snowfall updates status)" = 'Automatic updates are off.' ]
    if "$app" updates bogus 2>/dev/null; then exit 1; fi
    [ "$("$app" updates on)" = 'Automatic updates are on.' ]
    [ ! -e "$XDG_CONFIG_HOME/snowfall/updates-disabled" ]
    [ "$(cat "$XDG_CONFIG_HOME/snowfall/settings")" = 1234 ]
    [ ! -e "$HOME/.config" ]
done
unset XDG_CONFIG_HOME
linux/snowfall updates off >/dev/null
[ -f "$HOME/.config/snowfall/updates-disabled" ]
snowfall-rune/linux/snowfall updates on >/dev/null
[ ! -e "$HOME/.config/snowfall/updates-disabled" ]
echo 'PASS Linux update preference, both editions and config roots'
