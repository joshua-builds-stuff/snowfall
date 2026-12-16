# Snowfall for Google TV and Android TV

**TL;DR** [Install from your computer](#install-from-the-desktop) using a TV address or local discovery. Watch a Yule log burn, look out a snowy cabin window, or fill the TV with the northern lights. The app renders four scenes locally with OpenGL ES 3.0. Music, fireplace crackle and winter wind work offline.

**Build from source.** There is no TV APK in the v1.3.0 download. You need an Android TV or Google TV device running Android 8.0 or later with OpenGL ES 3.0, and a computer to build and install the app.

## Prepare the computer and TV

1. Install a JDK (17 or 21). In Android Studio’s SDK Manager, install Android SDK Platform 35, Build Tools 35.0.0 and current Android SDK Platform Tools. Set `JAVA_HOME` to your JDK folder and `ANDROID_HOME` to your SDK folder. Add the SDK’s `platform-tools` directory to your PATH to run `adb` directly.
2. On your own TV, enable Developer options and wireless debugging if available. Connect the computer and TV to the same trusted network.
3. If the TV offers **Pair device with pairing code**, follow [Android’s wireless debugging instructions](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi). Run `adb pair HOST:PAIRING_PORT` and enter the code at the prompt. Return to the main Wireless debugging screen for the **connection** port. It can differ from the pairing port. For USB, approve the computer on the TV and use **Find TVs**.

## Install from the desktop

From the repository root, run the following on macOS or Linux.

```sh
./google-tv/install-tv.sh
```

On Windows, use PowerShell from the repository root.

```powershell
Set-Location google-tv
java installer/SnowfallInstaller.java
```

![Snowfall installer with a sample TV selected and verified](installer/chooser.png)

1. Choose **Find TVs** and pick a device, or type the TV’s address and connection port. Use a hostname, IPv4 address or bracketed IPv6 address. The default port is `5555` if omitted. You can prefill the field with `TV_HOST`.
2. Select **Check TV**. Approve debugging on the TV if prompted, then check again. Verify the model and address on the computer. Changing the address requires another check.
3. Leave **Open Snowfall after installation** selected to launch it immediately. Click **Install Snowfall**. Gradle builds the debug APK and ADB installs it on the checked device. The first build downloads dependencies. The installer leaves system screensaver settings alone.

**How discovery works.** The installer combines connected ADB devices with [ADB’s multicast DNS services](https://android.googlesource.com/platform/packages/modules/adb/+/HEAD/docs/dev/adb_wifi.md). It ignores pairing advertisements. Phones can appear in the list, so the installer checks for TV support before it enables installation. If multicast is unavailable, use the address field or USB. If the TV reconnects, check it again.

## Use the remote

| Button | While watching | In Fireside Settings |
| --- | --- | --- |
| OK / Select | Open settings | Apply the highlighted choice |
| Left / Right | Switch scenes | Change the value |
| Up / Down | Cycle through eight snow styles and Snow Off | Move between rows |
| Menu | Open settings | Close settings |
| Back | Leave the app | Close settings |
| Play / Pause | Control the music | Control the music |

**Quick Vibe** applies a group of settings. Try **Christmas Lights** for 16 patterns or **Snow Style** for a whiteout. Santa has six stunts, including a double corkscrew with a rainbow trail and a fireworks flight with gifts. You can also control the clock, the winter visitors, eight carols, four music styles, the fire and the wind. If the remote lacks a Play button, adjusting the music in the drawer resumes playback. The drawer closes after 14 seconds of inactivity.

**System screensaver.** On TVs that allow third-party screensavers, select **Snowfall · Yule Log & Winter** in the TV’s screensaver settings. It uses the preferences saved in the app. Press OK to dismiss it. Volume buttons still control the TV. If your device only offers its built-in ambient mode, open Snowfall as a normal app.

## Command line and development

From the repository root on macOS or Linux, use `./google-tv/install-tv.sh --list` to list candidates. Pass the address or an already connected ADB serial for a direct install. The following examples use a fictional hostname. Replace it with the address and port from your TV.

```sh
./google-tv/install-tv.sh tv.local:5555
LAUNCH_NOW=0 ./google-tv/install-tv.sh tv.local:5555
```

To build and test without a TV, run these commands.

```sh
./google-tv/test-installer.sh
./google-tv/build.sh
(cd google-tv && ./gradlew lintDebug)
```

The installer tests use simulated ADB responses and a headless Swing panel. The build runs JVM tests, assembles debug and unsigned release variants, and copies the locally debug-signed APK to `dist/Snowfall-GoogleTV/snowfall-googletv.apk`. The application ID is `app.shuv.snowfall.tv`. Rebuild with the same debug key and reinstall to keep existing preferences. If Android reports a signature mismatch, check which key signed the installed copy before continuing. The desktop updater does not update the TV app.

The optional Blender scripts in `blender/` generate source artwork. Android builds use the included textures and require no Blender installation. If you use the artwork scripts, start with a saved scratch file in a dedicated folder with a `renders` subdirectory. Each script resets the Blender session and writes its output beside the scratch file.
