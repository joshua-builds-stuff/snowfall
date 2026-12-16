# Using Snowfall

**TL;DR** Open the snowflake menu on Windows or macOS. On Linux, run `./snowfall menu` from the extracted folder. To fill the screen with a winter landscape, open the separate screensaver.

<!-- wtfm:revision -->
> Documents **v1.3.0** and unreleased changes · Doc revision **5** · Updated 2026-12-16
> Latest change: Added source-only Rune and TV controls.
<!-- /wtfm:revision -->

## Start and stop

1. Follow the installation steps for [Windows](../README.md#windows-11), [macOS](../README.md#macos) or [Omarchy](../README.md#start-on-omarchy). No Snowfall account or administrator access is needed.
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

**Pause and hide** freezes the drifts. **Resume snowfall** brings them back. **Clear snow** removes the banks while flakes keep falling. The corresponding Linux commands are `./snowfall pause`, `./snowfall resume` and `./snowfall clear`.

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

The [Rune source build](../snowfall-rune/README.md#build-and-run) adds **Insane whiteout** (`./snowfall insane`) with crosswinds, streaks and drifting mist. The [TV app](../google-tv/README.md) also offers **Snow Off**.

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
| Grand tour | `tour` | Nine presets with soft transitions over 72 seconds |

Rune and TV source builds add **Cyberfrost** (`cyber`), **Peppermint swirl** (`peppermint`), **Fire & ice** (`fireice`), **Holiday rave** (`rave`) and **Meteor shower** (`meteor`). Their Grand tour rotates through 14 patterns in 84 seconds. The command names are for Rune. On TV, press OK and choose **Christmas Lights**.

The older `./snowfall lights` command still switches between gentle twinkle and the classic show.

## Invite the cast

1. Choose **Send Santa now** or run `./snowfall santa`. This also enables **Occasional sleigh**. Each pass lasts 18 seconds. The next starts after a random wait of 40 to 105 seconds.
2. Leave **Santa tricks** on for barrel rolls, fiery trails, presents and loops. Rune and TV source builds add a double corkscrew with a rainbow trail and fireworks with a shower of gifts. Switch it off for straight flights. Use `./snowfall tricks` to toggle tricks or `./snowfall sleigh` to toggle visits.
3. Choose **Dance party now** or run `./snowfall party` to call the snowman and penguins or a gift-stealing raccoon. This turns on **Winter characters**. A visit lasts 12 seconds. The next follows a pause of 24 to 66 seconds.
4. Toggle **Winter characters** or run `./snowfall characters` to hide the cast. Santa has his own switch.

## Run the screensaver

![Screensaver start page with Start with GPU and Light mode buttons](../docs/images/welcome.webp)

1. Extract the [browser screensaver ZIP](../README.md#offline-browser-screensaver). Keep the three scripts beside `index.html`.
2. Open `index.html` on the display you want to use. Choose **Start with GPU** for WebGL2 or **Light mode** for a 12 fps scene without WebGL.
3. Move the mouse, press a key, click or tap to return to the start page. Close the tab to finish.

![Light mode with a moonlit cabin, a Christmas tree and snowy hills](../docs/images/cabin.webp)

If WebGL2 fails or the graphics context disappears, the screensaver switches to Light mode. If the browser declines fullscreen, the scene fills the tab. The page runs offline and starts manually. It does not manage your computer's lock screen.

### Native screensaver on Linux

With Wayland and Vulkan, open a terminal in the extracted `Snowfall-Rune` folder. Run `./snowfall screensaver` for the night sky or `./snowfall screensaver --backdrop frost --no-clock` for a frosted desktop. Press a key or move the pointer to exit. The [Rune guide](../snowfall-rune/README.md) lists the other options.

## Check the displays

- Test a monitor above or left of the primary display and try different scale factors.
- Click, type, scroll and drag across overlapping windows. Check the exposed top edges after a minute.
- Put an app into fullscreen on one display. Check that snow continues on the other. Leave fullscreen and maximize a regular window.
- Disconnect and reconnect a monitor. Check again after sleep. Display changes can reset the snow.
- Quit and reopen the app. Check that the last snow style, lights and effect choices return.

## If something looks wrong

| Symptom | What to check |
| --- | --- |
| The overlay slows down the desktop | Turn on **Potato mode** or run `./snowfall potato`. It cuts the flake count, reduces bulb glow and targets 12 fps. |
| A ridge trails a moving window | Stop dragging and allow the next window scan. |
| Snow stays over fullscreen video | Borderless or custom windows can confuse detection. Pause manually. |
| Linux shows only bottom drifts | Run inside Hyprland. Other layer-shell desktops lack the window data used for ridges and fullscreen detection. |
| A Linux executable is missing | Extract the whole archive. Keep both client binaries, both update helpers and the hidden version file beside the launcher. |
| Nothing appears | Leave fullscreen and resume. On Linux, try `./snowfall status` and check `$XDG_RUNTIME_DIR/snowfall.log`. |

For help, [open an issue](https://github.com/joshua-builds-stuff/snowfall/issues). Include your OS, desktop, display layout and steps to reproduce. Remove private details first.
