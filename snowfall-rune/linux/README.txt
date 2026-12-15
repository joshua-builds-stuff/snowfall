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

Weather presets: flurries steady heavy blizzard powder diamond globe
Light presets: classic twinkle warm candy aurora cascade rainbow fireplace stars bells tour
Other controls: santa lights garland ledges sleigh tricks characters potato clear party

Use ./snowfall help for all commands. The background log is
$XDG_RUNTIME_DIR/snowfall.log. Preferences are in
~/.config/snowfall/settings and are shared with the C++ app.

The renderer uses wgpu through Rune, with one transparent click-through
layer surface per display. On Hyprland it reads local window and monitor
metadata for fullscreen hiding and window-top snow drifts. No screen
capture or outbound network connection.

To make it Omarchy's idle and menu screensaver, install the binary as
~/.local/bin/snowfall-rune and put this hook at
~/.local/share/omarchy-override/bin/omarchy-launch-screensaver
(Omarchy places the override directory ahead of /usr/share/omarchy/bin):

    #!/bin/bash
    exec -a /usr/lib/omarchy-screensaver/omarchy-screensaver \
        "$HOME/.local/bin/snowfall-rune" screensaver "$@"

For a plain hypridle.conf without Omarchy's shell idle service, use:

    on-timeout = pidof hyprlock || /path/to/snowfall-rune screensaver
