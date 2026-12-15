Snowfall for Omarchy

Extract the entire folder and open a terminal in it. Run ./snowfall
as your normal user in a Wayland session. The launcher picks ARM64
or x86-64. It runs in the background without changing login settings.

    ./snowfall menu       Open Walker or a terminal menu
    ./snowfall blizzard   Start a gusty blizzard
    ./snowfall tour       Cycle through the holiday lights
    ./snowfall santa      Send the sleigh now
    ./snowfall tricks     Toggle sleigh stunts
    ./snowfall party      Start a character scene now
    ./snowfall characters Toggle winter characters
    ./snowfall potato     Toggle the low CPU setting
    ./snowfall pause      Hide everything
    ./snowfall resume     Bring it back
    ./snowfall quit       Stop Snowfall

Use ./snowfall help for all commands. Run ./snowfall run for foreground
mode with Ctrl+C to stop. The log is $XDG_RUNTIME_DIR/snowfall.log.
Preferences are in ~/.config/snowfall/settings or under XDG_CONFIG_HOME.
Quit and delete this folder to remove the app.

Snowfall uses the system Wayland client library and layer shell. It reads
local Hyprland window and monitor metadata for fullscreen hiding and
window drifts. Stacking is approximate. Other layer-shell desktops and
sessions without the Hyprland socket get bottom drifts only. Use pause
for fullscreen there. No screen capture or outbound network connection.

The optional Snowfall-Screensaver.zip is a separate download for all
platforms. Extract it and open index.html in a browser.
