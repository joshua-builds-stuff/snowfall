Snowfall (Rune GPU port) for Omarchy

Extract the entire folder (or run snowfall-rune/build.sh) and run

    ./snowfall

The launcher picks ARM64 or x86-64. Snowfall runs a GPU-rendered
layer-shell overlay in the background. No installer or root access.

    ./snowfall menu        Open Walker or a terminal menu
    ./snowfall screensaver Fullscreen aurora night screensaver; any input dismisses it
    ./snowfall start       Start the desktop overlay in the background
    ./snowfall run         Run the desktop overlay in the foreground
    ./snowfall pause       Hide everything
    ./snowfall resume      Bring it back
    ./snowfall quit        Stop Snowfall

Weather presets: flurries steady heavy blizzard powder diamond globe insane
Light presets: classic twinkle warm candy aurora cascade rainbow fireplace stars bells tour
               cyber peppermint fireice rave meteor
Other controls: santa lights garland ledges sleigh tricks characters potato clear party

Try ./snowfall insane for Whiteout, or ./snowfall steady to return to normal.
Grand tour cycles through 14 patterns. Santa can perform six stunts, including
a rainbow corkscrew and a fireworks flight with gifts. Potato skips the mist.

Use ./snowfall help for all commands. The background log is
$XDG_RUNTIME_DIR/snowfall.log. Preferences are in
~/.config/snowfall/settings and are shared with the C++ app. Standard reads
Whiteout as Blizzard and Rune-only lights as Grand tour. Saving changes
in Standard replaces those Rune-only presets and keeps the other settings.

The renderer uses wgpu through Rune, with one transparent click-through
layer surface per display. On Hyprland it reads local window and monitor
metadata for fullscreen hiding and window-top snow drifts. No screen capture.

Automatic updates

Keep this entire package in its own writable folder under your home
directory. Include .snowfall-version and the matching snowfall-update
executables. Keep personal files outside the package folder.

    ./snowfall updates status   Show the shared Linux update preference
    ./snowfall updates off      Disable updates for both Linux editions
    ./snowfall updates on       Enable updates again

In a build configured with the public verification key, the desktop overlay
checks GitHub for a signed release on startup and daily. The helper checks
the signature and package before installing the same edition on quit.
If your terminal stayed in the folder during the update, use cd with
the original full install path before restarting. The old folder is
kept as a backup. If offline, keep using your current copy.
The update preference lives in the same config folder as settings.
The standalone screensaver also checks at startup.

To use Omarchy's idle and menu screensaver, symlink
~/.local/bin/snowfall-rune to the matching snowfall-rune-aarch64 or
snowfall-rune-x86_64 in the package so the link follows updates.
Put this hook at
~/.local/share/omarchy-override/bin/omarchy-launch-screensaver
(Omarchy places the override directory ahead of /usr/share/omarchy/bin):

    #!/bin/bash
    exec -a /usr/lib/omarchy-screensaver/omarchy-screensaver \
        "$HOME/.local/bin/snowfall-rune" screensaver "$@"

For a plain hypridle.conf without Omarchy's shell idle service, use:

    on-timeout = pidof hyprlock || /path/to/snowfall-rune screensaver
