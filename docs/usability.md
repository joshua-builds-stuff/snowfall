# Using Snowfall

**TL;DR** Open the snowflake menu on Windows or macOS. On Linux, run `./snowfall menu` from the extracted folder. On Google TV, [press OK for Fireside Settings](#watch-on-tv).

<!-- wtfm:revision -->
> Documents **v1.5.0** (`d036d62`) · Doc revision **8** · Updated 2026-12-16
> Latest change: Recommended starting with Rune GPU and dropping to Standard if performance suffers.
<!-- /wtfm:revision -->

## Start and stop

1. Start with the **Rune GPU** download in the installation steps for [Windows](../README.md#windows-11), [macOS](../README.md#macos) or [Omarchy](../README.md#start-on-omarchy) for the optimal experience. If performance suffers on your system, quit Rune and switch to the **Standard** download. No Snowfall account or administrator access is needed.
2. Look for falling flakes over your windows. Keep typing or dragging as usual.
3. Open the snowflake menu. On Windows, check the hidden icons arrow. On macOS, use the menu bar. On Linux, Walker shows the choices. If the terminal lists them instead, type the first word of a line and press Enter.
4. Choose **Quit Snowfall** or run `./snowfall quit`. Closing the Linux terminal leaves the app running.

```mermaid
flowchart LR
    A[Start Snowfall] --> B[Snow falls]
    B -->|Pause| C[Overlay hidden]
    C -->|Resume| B
    B -->|Clear snow| D[Drifts reset]
    D --> B
    B -->|Quit| E[Process exits]
    C -->|Quit| E
```

**Pause and hide** (**Pause snowfall** in Rune) freezes the drifts. **Resume snowfall** brings them back. **Clear snow** (**Clear drifts** in Rune) removes the banks while flakes keep falling. Rune on Windows and macOS also includes **Run screensaver** in the snowflake menu. The corresponding Linux commands are `./snowfall pause`, `./snowfall resume` and `./snowfall clear`.

## Choose a snow style

Open **Snow style**. On Linux, run `./snowfall` followed by a command from the table.

| Style | Command | Effect |
| --- | --- | --- |
| Flurries | `flurries` | A few drifting flakes |
| Steady snow | `steady` | The default gentle snowfall |
| Heavy snow | `heavy` | Denser flakes and faster accumulation |
| Blizzard | `blizzard` | Bands of wind and diagonal streaks |
| Powder puff | `powder` | Big soft flakes that float down slowly |
| Diamond dust | `diamond` | Tiny glints and ice crystals |
| Snow globe | `globe` | Swirls that lift flakes back into the air |

**Whiteout** is the eighth style on [Rune GPU](../snowfall-rune/README.md) and TV. Select **Snow style → Insane** in Rune on Windows or macOS, or run `./snowfall insane` on Linux Rune, for crosswinds, streaks and drifting mist. Choose **Steady snow** or `./snowfall steady` to calm the storm. On TV, choose **INSANE (Whiteout)** or **Snow Off** under **Snow Style**.

Use **Snow on window tops** or `./snowfall ledges` for narrow ridges on exposed windows. A minimized or fully covered window can lose its ridge. The bottom bank stays below 2% of the usable height. A visible taskbar or Dock usually sets the lower edge. An auto-hidden bar can appear over the snow.

## Choose the lights

Use **Evergreens and lights** or `./snowfall garland` to toggle the top and both sides. A selection in **Light mode** turns the garland back on. On Linux, use the command after `./snowfall`.

| Mode | Command | What to watch for |
| --- | --- | --- |
| Classic show | `classic` | Four patterns in 24 seconds |
| Gentle twinkle | `twinkle` | Soft halos on pastel bulbs |
| Warm white | `warm` | Steady light without flashing |
| Candy cane | `candy` | Red and white stripes |
| Aurora | `aurora` | Waves of cool color |
| Snow cascade | `cascade` | Light spills down the sides |
| Rainbow chase | `rainbow` | Moving bands of color |
| Fireplace | `fireplace` | Glowing embers |
| Star sparkle | `stars` | White glints across a gold strand |
| Christmas bells | `bells` | Red and gold pulses |
| Grand tour | `tour` | Nine patterns in 72 seconds on Standard desktop builds |

**Rune GPU and TV** add five light shows on Windows, macOS, Linux and TV. Their Grand tour cycles through 14 patterns in 84 seconds. Select **Light mode** in the Rune menu, run `./snowfall` with one command below on Linux, or open **Christmas Lights** on TV.

| Light show | Rune command | What to watch for |
| --- | --- | --- |
| Cyberfrost | `cyber` | Cyan and magenta waves with icy glints |
| Peppermint swirl | `peppermint` | Red, white and mint stripes |
| Fire & ice | `fireice` | Warm and cool bands meeting at the center |
| Holiday rave | `rave` | Fast, changing colors |
| Meteor shower | `meteor` | Bright comet heads with fading tails |

The older `./snowfall lights` command still switches between gentle twinkle and the classic show.

## Invite the cast

Use these controls on the desktop. TV controls and timing differ.

1. Choose **Send Santa now** or run `./snowfall santa`. This also enables **Occasional sleigh**. Each pass lasts 18 seconds. The next starts after a random wait of 40 to 105 seconds.
2. Leave **Santa tricks** on for barrel rolls, fiery trails, presents and loops. Rune GPU and TV add a double corkscrew with a rainbow trail and fireworks with a shower of gifts. Switch it off for straight flights. Use `./snowfall tricks` to toggle tricks or `./snowfall sleigh` to toggle visits.
3. Choose **Dance party now** or run `./snowfall party` to call the snowman and penguins or a gift-stealing raccoon. This turns on **Winter characters**. A visit lasts 12 seconds. The next follows a pause of 24 to 66 seconds.
4. Toggle **Winter characters** or run `./snowfall characters` to hide the cast. Santa has his own switch.

## Watch on TV

[Install Snowfall on your TV](../google-tv/README.md#install-from-the-desktop) and open it from **Apps**. Use **Left** or **Right** to choose a scene. Use **Up** or **Down** to change the snow.

![The TV settings drawer with Quick Vibe selected and the music, snow and light controls below it](images/tv-settings.webp)

1. Press **OK**. **Quick Vibe** is highlighted on the first visit. Changing this preset replaces several settings at once.
2. To adjust just one effect, press **Down** to select its row. Press **Left** or **Right** to change it. Try **Fire Crackle**, **Christmas Music** or **Christmas Lights**.
3. Choose **Santa Flyby** or **Winter Visitors** for an immediate visit. When automatic visits are on, Santa waits 34 to 86 seconds between flights. Other visitors wait 22 to 58 seconds between appearances.
4. Press **Back** to return to the scene. On supported TVs, the [system screensaver](../google-tv/README.md#use-the-system-screensaver) uses the same saved settings.

## Run the screensaver

![Screensaver start page with Start with GPU and Light mode buttons](../docs/images/welcome.webp)

1. Extract the [browser screensaver ZIP](../README.md#offline-browser-screensaver). Keep the three scripts beside `index.html`.
2. Open `index.html` on the display you want to use. Choose **Start with GPU** for WebGL2 or **Light mode** for a 12 fps scene without WebGL.
3. Move the mouse, press a key, click or tap to return to the start page. Close the tab to finish.

![Light mode with a moonlit cabin, a Christmas tree and snowy hills](../docs/images/cabin.webp)

If WebGL2 fails or the graphics context disappears, the screensaver switches to Light mode. If the browser declines fullscreen, the scene fills the tab. The page runs offline and starts manually. It does not manage your computer's lock screen.

### Native Rune screensaver

In [Rune GPU](../snowfall-rune/README.md) on Windows or macOS, open the snowflake menu and select **Run screensaver**. On Linux with Wayland and Vulkan, open a terminal in the extracted `Snowfall-Rune` folder and run `./snowfall screensaver` for the night sky or `./snowfall screensaver --backdrop frost --no-clock` for a frosted desktop. You can pass the same `screensaver` arguments to the `snowfall-rune` binary on any of the three platforms. Press a key, click or move the pointer to exit.

## Check the displays

- Test a monitor above or left of the primary display and try different scale factors.
- Click, type, scroll and drag across overlapping windows. Check the exposed top edges after a minute.
- Put an app into fullscreen on one display. Check that snow continues on the other. Leave fullscreen and maximize a regular window.
- Disconnect and reconnect a monitor. Check again after sleep. Display changes can reset the snow.
- Quit and reopen the app. Check that the last snow style, lights and effect choices return.

## If something looks wrong

| Symptom | What to check |
| --- | --- |
| The overlay slows down the desktop | Turn on **Potato mode** or run `./snowfall potato` to cut flake count, reduce bulb glow and target 12 fps. If performance still suffers in Rune GPU, quit and drop to the [Standard download](../README.md#download-and-start) for software rendering. |
| A ridge trails a moving window | Stop dragging and allow the next window scan. |
| Snow stays over fullscreen video | Borderless or custom windows can confuse detection. Pause manually. |
| Linux shows only bottom drifts | Run inside Hyprland. Other layer-shell desktops lack the window data used for ridges and fullscreen detection. |
| A Linux executable is missing | Extract the whole archive. Keep both client binaries, both update helpers and the hidden version file beside the launcher. |
| The TV is missing from the list | Use the current debugging connection port or USB. Follow the [TV checks](../google-tv/README.md#update-or-troubleshoot). |
| The TV music is paused | Adjust **Music Volume** and choose a style other than **Music Off**. |
| Nothing appears | Leave fullscreen and resume. On Linux, try `./snowfall status` and check `$XDG_RUNTIME_DIR/snowfall.log`. |

For help, [open an issue](https://github.com/joshua-builds-stuff/snowfall/issues). Include your OS, desktop, display layout and steps to reproduce. Remove private details first.
