# Using Snowfall

**TL;DR** Open the snowflake menu on Windows or macOS. On Linux, run `./snowfall menu` from the extracted folder. Pause to hide all effects without losing the drifts.

<!-- wtfm:revision -->
> Documents **v0.1.0** (`a52d916`) · Doc revision **1** · Updated 2026-12-15
> Latest change: Added step-by-step controls and display checks.
<!-- /wtfm:revision -->

## Start and stop

Use a regular desktop session. You can run the app without an account or administrator privileges. The overlay takes no keyboard focus. If moving lights distract you, turn off **Evergreens and lights**.

1. Follow the [platform setup](../README.md). Snowfall opens directly on the desktop.
2. Look for falling flakes over ordinary windows. Keep typing or dragging as usual.
3. Open the controls. On Windows, check the hidden icons arrow if the snowflake is missing. On macOS, use the menu bar.
4. Choose **Quit Snowfall** or run `./snowfall quit` to stop. Closing the Linux terminal does not stop the background process.

On Linux, the menu uses Walker when available. The terminal fallback lists the commands. Type the first word of a line and press Enter. Run `./snowfall help` to list commands or `./snowfall status` to check the background process.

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

Clear resets the banks while flakes keep falling. Pause stops the animation and retains the banks.

## Change the snowfall

Choose **Flurries**, **Steady snow** or **Heavy snow**. The Linux commands are `./snowfall flurries`, `./snowfall steady` and `./snowfall heavy`. Higher density also makes drifts grow faster.

Use **Snow on window tops** or `./snowfall ledges` to toggle narrow ridges on exposed windows. Move a window slowly to see its ridge follow. A minimized or fully covered window can lose its ridge.

The bottom bank stays below 2% of the usable display height. A visible taskbar or Dock usually sets its lower edge. An auto-hidden bar can appear over the snow.

## Change the lights and sleigh

1. Use **Evergreens and lights** or `./snowfall garland` to toggle the top and both side strands.
2. With the garland on, enable **Christmas light show**. Watch a 24-second cycle of chasing colors, red and green pairs, icy waves and gold sparks.
3. Turn off **Christmas light show** for a gentler twinkle. On Linux, `./snowfall lights` switches modes and turns the garland on.
4. Use **Occasional sleigh** or `./snowfall sleigh` to toggle automatic visits. **Send Santa now** or `./snowfall santa` starts a pass and enables future visits.

## Check the displays

On Linux, use Hyprland for window ridges and automatic fullscreen hiding. Other compatible Wayland desktops show the overlay and bottom drifts. Use pause for fullscreen there. Use this checklist to test your setup.

- Try different scale factors and a monitor above or left of the primary display.
- Click, type, scroll and drag across two overlapping windows. Check the exposed top edges after a minute.
- Put an app into fullscreen on one display. Check that snow continues on the other. Leave fullscreen and maximize a regular window.
- Disconnect and reconnect a monitor. Check the overlays again after sleep. Display changes can reset the snow.
- Quit and reopen Snowfall. Check that the last density and effect choices return.

## If something looks wrong

| Symptom | What to check |
| --- | --- |
| A ridge trails a moving window | Window positions update periodically. Stop dragging and allow the next update. |
| Snow stays over fullscreen video | Borderless or custom windows can confuse detection. Pause the effect manually. |
| Linux shows only bottom drifts | Check that you launched inside Hyprland. Other layer-shell desktops lack the window data Snowfall uses. |
| The Linux launcher reports a missing executable | Extract the whole release archive and keep both binaries beside the launcher. |
| Snowfall reports that it is running but nothing appears | Leave fullscreen and resume snowfall. On Linux, run `./snowfall resume` and check `$XDG_RUNTIME_DIR/snowfall.log` for display errors. |

For help, [open an issue](https://github.com/joshua-builds-stuff/snowfall/issues). Include the OS, desktop, display layout and steps to reproduce. Remove private details from logs and images first.
