Snowfall for Omarchy

Extract the entire folder. Open a terminal in it and run

    ./snowfall

The launcher picks ARM64 on Apple silicon or x86-64 on Intel. Snowfall
runs in the background. No installer, root access or login changes.

    ./snowfall menu     Open controls in Walker or in the terminal
    ./snowfall santa    Send Santa across every display
    ./snowfall lights   Switch between the light show and gentle twinkling
    ./snowfall pause    Hide everything
    ./snowfall resume   Bring it back
    ./snowfall quit     Stop Snowfall

Use ./snowfall help for all commands, or ./snowfall run for foreground
mode with Ctrl+C to stop. The background log is $XDG_RUNTIME_DIR/snowfall.log.
Intensity and effect choices are saved in ~/.config/snowfall/settings
(or under XDG_CONFIG_HOME). Quit and delete this folder to remove the app.

Run in a Hyprland Wayland session. Snowfall uses the system Wayland client
library and layer shell. It queries the local Hyprland socket for monitor
and window geometry to hide on fullscreen displays and form window drifts.
Window stacking is approximate. On other layer-shell desktops or if the
Hyprland socket is unavailable, use pause for fullscreen and expect only
bottom drifts. No screen capture or outbound network connection.
