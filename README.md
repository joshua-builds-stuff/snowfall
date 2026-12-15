# Snowfall

Snowfall puts a transparent, click-through layer of falling snow over ordinary windows on each monitor. Start it by opening **Snowfall.exe** on Windows 11 x64 or **Snowfall.app** on Apple silicon. No installation, sign-in, or network connection is needed.

## Controls

Click the snowflake in the Windows notification area (check the hidden icons arrow) or the Mac menu bar. The app opens directly into the effect.

- **Pause and hide** removes the overlay until you resume. **Clear snow** resets all the drifts while flakes keep falling.
- **Flurries**, **Steady snow**, and **Heavy snow** change the density on every display.
- **Snow on window tops** adds a shallow ridge to exposed window edges. Moving a window carries its snow with it. A completely covered or minimized window can lose its snow.
- **Evergreens and lights** frames the full top and both sides of each display with evergreen garland and colored bulbs.
- **Christmas light show** cycles through a multicolor chase, alternating red and green pairs, icy waves and gold sparkles over 24 seconds. Uncheck it for a gentle twinkle. Snowfall remembers the choice. Enable **Evergreens and lights** to use this control.
- **Occasional sleigh** sends Santa across shortly after launch and every few minutes. **Send Santa now** turns this on and starts a pass.
- **Quit Snowfall** exits the app. It does not register itself to run at login.

The default is steady snow with all effects enabled. The snowbank grows gradually, stays below 2% of usable screen height, and stops above a visible taskbar or Dock. The overlay uses each display's reported work area. An auto-hidden taskbar or Dock can appear over the snow. Each display has its own breeze and drifts. Display reconfiguration can reset the accumulation.

The app reads window geometry to identify occlusion and full-screen coverage. It does not capture screen images or save window lists. It saves only density and effect choices in the current user's Windows registry under `Software\Snowfall` or Mac user defaults under `local.snowfall.desktop`.

## Builds

The source uses a shared C++17 simulation and software renderer, plus Win32 or AppKit for presentation. All art is procedural. There are no third-party runtime libraries to install.

- On Windows 11 x64, install Visual Studio 2022 Build Tools with Desktop development with C++ and a Windows SDK. Run `build-windows.cmd` from the project folder. The output is `dist\Snowfall.exe`. Run `test-windows.cmd` to exercise two hidden surfaces, controls and settings in an isolated registry key.
- On a Mac with Xcode command-line tools, run `./build-mac.sh` to produce `dist/Snowfall.app` for the host architecture. Run `./test-mac.sh` from a logged-in graphical session to briefly exercise real panels and menu actions in a separate test process.

Both build scripts run the shared engine tests and a native rendering smoke test. The Windows build statically links the C++ runtime. The Windows executable is unsigned. The Mac bundle is ad hoc signed for local use and has no notarization.

## Live checks

1. Check that each display has flakes, including a secondary screen to the left or above the main display. Try different scale factors.
2. Click, type, drag and scroll through the snow. Move two overlapping windows and check that drifts follow visible upper edges. Allow about a minute for buildup.
3. Put a video or app into full screen. Snow should hide there and continue on the other display. Restore the app, then maximize a normal window.
4. Change density, watch a full light show cycle, switch to gentle twinkle, toggle the decorations, send Santa and clear the snow. Pause, resume and quit. Relaunch to confirm saved settings.
5. Disconnect and reconnect a monitor and check the overlays after waking from sleep.

Full-screen detection relies on window geometry and OS-reported state. Some borderless, always-on-top or custom windows can be misclassified. Window positions are sampled roughly every 150 ms, so a ridge can trail a fast drag. Large or numerous displays increase rendering and memory bandwidth costs. These local builds have not been profiled across multiple physical displays.
