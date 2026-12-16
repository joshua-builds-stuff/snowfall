# Snowfall for Google TV and Android TV

**TL;DR** Turn your TV into a fireplace or a snowy mountain cabin. [Start the installer on your computer](#install-from-the-desktop), select your TV and press **OK** on the remote to set the music, snow and lights. The [source kit](#get-the-tv-kit) builds the app on your computer.

<!-- wtfm:revision -->
> Documents **v1.4.0** (`839469f`) · Doc revision **1** · Updated 2026-12-16
> Latest change: Added scene captures, pairing, TV selection and recovery instructions.
<!-- /wtfm:revision -->

## See it in action

| Yule Log Hearth | Cabin Window & Hearth |
| --- | --- |
| ![A log fire below three stockings with snow outside the window](../docs/images/tv-hearth.webp) | ![Santa flies over a snowy cabin as a penguin watches a raccoon carry off a present](../docs/images/tv-cabin.webp) |
| **Aurora Mountain Cabin** | **Midnight Pine Skyline** |
| ![A cabin below the northern lights with the scene name on screen](../docs/images/tv-valley.webp) | ![Whiteout streaks over a dark blue pine skyline and the remote control hint](../docs/images/tv-pines.webp) |

These are Android TV emulator captures. Press **Left** or **Right** to move between the four scenes. Snowfall draws the scene and plays music, crackling wood and wind locally. It works offline after installation.

## Get the TV kit

1. Download `Snowfall-GoogleTV-source.zip` and `SHA256SUMS` from the [same release](https://github.com/joshua-builds-stuff/snowfall/releases/latest). The kit contains the installer, Android source and artwork. It requires a computer to build the APK.
2. [Check the ZIP](https://github.com/joshua-builds-stuff/snowfall/blob/main/docs/security-audit.md#check-a-download) before you extract it. Use `Snowfall-GoogleTV-source.zip` in the checksum command.
3. Extract the whole ZIP. Open a terminal in `Snowfall-GoogleTV`. You should see a `google-tv` folder. If you already have a [source checkout](https://github.com/joshua-builds-stuff/snowfall), start at the repository root instead.

## Prepare the computer and TV

The app requires Android 8.0 or later and OpenGL ES 3.0. [Android's wireless pairing feature for TVs](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi) requires Android 13 or later. On older TVs, use an authorized USB connection or a debugging address that the TV provides. The first build downloads Gradle and Android dependencies.

1. Install JDK 17 or 21. In Android Studio's SDK Manager, install Android SDK Platform 35, Build Tools 35.0.0 and Android SDK Platform Tools. Set `JAVA_HOME` to your JDK folder and `ANDROID_HOME` to your SDK folder. Add the JDK's `bin` and the SDK's `platform-tools` to your `PATH`. Check that `java -version` and `adb version` work.
2. On your own TV, enable Developer options. For Wi-Fi, enable **Wireless debugging** and connect both devices to the same trusted network. For USB, enable **USB debugging**, connect a data cable and approve the computer on the TV. Then skip to [installation](#install-from-the-desktop).
3. If the TV offers **Pair device with pairing code**, follow [Android's wireless debugging guide](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi). Run `adb pair HOST:PAIRING_PORT` with the address from the pairing dialog. Enter the code at the prompt.
4. For a wireless install, return to the main **Wireless debugging** screen. Use its **connection port** in the installer. The pairing port can be different.

## Install from the desktop

On macOS or Linux, run this command in the extracted folder.

```sh
./google-tv/install-tv.sh
```

On Windows, use PowerShell from the same folder.

```powershell
Set-Location google-tv
java installer/SnowfallInstaller.java
```

![Snowfall installer with the TV address field and Find TVs at the top, a verified sample device and the two action buttons below](installer/chooser.png)

The screenshot shows a simulated TV. Use the address from your TV.

1. **Choose the TV.** Select **Find TVs** and pick a device, or fill in **TV address**. Enter a hostname, IPv4 address or bracketed IPv6 address and the connection port. The default port is `5555`. Set `TV_HOST` before starting the installer to prefill the field.
2. **Check the target.** Select **Check TV**. If the TV asks for approval, confirm the computer and check again. Read the model and address in **Ready to install on**. Stop if they differ from your TV.
3. **Install.** Leave **Open Snowfall after installation** selected to start immediately. Select **Install Snowfall**. The installer builds a local debug APK, checks the connection again and installs it. Wait for **Snowfall installed**. If you cleared the checkbox, open Snowfall from **Apps**.
4. When you finish, turn off wireless debugging if you no longer need it. Snowfall leaves the system screensaver setting unchanged.

```mermaid
flowchart LR
    A[Find TVs] --> C[Check TV]
    B[Enter address and connection port] --> C
    C --> D{Model and address match?}
    D -->|Yes| E[Install Snowfall]
    D -->|No| F[Stop and select the right TV]
    F --> C
    E --> G[Open Snowfall on the TV]
```

**How discovery works.** The installer combines attached Android Debug Bridge (ADB) devices with [ADB multicast DNS announcements](https://android.googlesource.com/platform/packages/modules/adb/+/HEAD/docs/dev/adb_wifi.md). It ignores pairing announcements. Phones can appear in the list. The installer checks for TV support before it enables installation. A new address or connection requires another check.

## Use the remote

![Fireside Settings with Quick Vibe highlighted in gold, followed by the scene, flame, audio, snow and light controls](../docs/images/tv-settings.webp)

**The gold row is the current selection.** Press **Down** to reach more controls. In **Quick Vibe**, Left or Right applies a group of settings immediately. OK reapplies the displayed preset. To keep your other choices, move down to **Scene**, **Snow Style** or **Christmas Lights** before changing a value.

| Button | While watching | In Fireside Settings |
| --- | --- | --- |
| OK / Select | Open settings | Apply the preset, advance a value or run the selected action |
| Left / Right | Change the scene | Change the value |
| Up / Down | Cycle through eight snow styles and Snow Off | Move between rows |
| Menu | Open settings | Close settings |
| Back | Leave the app | Close settings |
| Play / Pause | Control the music | Control the music |

- **For a quiet fire**, choose **Yule Log Hearth**, set **Christmas Music** to **Music Off**, then set **Fire Crackle** to **Gentle**. Wind has its own control.
- **For a party**, choose **Santa's Holiday Party** in **Quick Vibe**. Try **Meteor shower** under **Christmas Lights**. Scroll down to **Santa Flyby** or **Winter Visitors** to start a visit.
- **For a snowstorm**, select **INSANE (Whiteout)** under **Snow Style**. Use **Eco / Potato Mode** to reduce the load.

Choose from 16 light modes, eight carols and four music styles. Santa performs one of six stunts when tricks are on. If a remote has no Play button, change a music setting to resume paused playback. Settings close after 14 seconds without input.

## Use the system screensaver

On TVs that allow third-party screensavers, choose **Snowfall · Yule Log & Winter** in the TV's screensaver settings. It uses the preferences saved in the app. Press **OK** to dismiss it. Volume buttons still adjust the sound. If the TV offers only its built-in ambient mode, open Snowfall as an app.

## Update or troubleshoot

To update, extract the new kit and repeat the installation on the same computer with the same Android debug key. This keeps the app's saved settings. The desktop updater does not manage TV installations.

| Symptom | Next step |
| --- | --- |
| No devices appear | Check the network and debugging status. If multicast is unavailable, enter the address manually or use USB. |
| Could not connect | Pair first if required. Use the current connection port from **Wireless debugging**. |
| TV unavailable | Approve the computer on the TV, then select **Check TV** again. |
| The connection changed | Check the model and address again. A reconnect invalidates the previous selection. |
| Could not build the app | Check the terminal output, JDK, SDK Platform 35 and network access for the first build. |
| Android reports a signature mismatch | Stop and locate the original signing key. Uninstalling the app can erase your preferences. |

## Command line and development

On macOS or Linux, run `./google-tv/install-tv.sh --list` to list candidates. For a direct install, replace `HOST:PORT` with your TV's connection address or an attached ADB serial. Choose one command. The second leaves the app closed.

```sh
./google-tv/install-tv.sh HOST:PORT
LAUNCH_NOW=0 ./google-tv/install-tv.sh HOST:PORT
```

To run the installer tests, build both variants and run Android lint without a TV, use the kit root or the repository root.

```sh
./google-tv/test-installer.sh
./google-tv/build.sh
(cd google-tv && ./gradlew lintDebug)
```

The installer tests use simulated ADB responses and a headless Swing panel. The build runs JVM tests and assembles debug and unsigned release variants. It copies the debug APK to `dist/Snowfall-GoogleTV/snowfall-googletv.apk`. The application ID is `app.shuv.snowfall.tv`.

The optional Blender scripts in `blender/` generate source artwork. Android builds use the included textures and require no Blender installation. To regenerate artwork, start with a saved scratch file in a dedicated folder with a `renders` subdirectory. Each script resets the Blender session and writes its output beside the scratch file.
