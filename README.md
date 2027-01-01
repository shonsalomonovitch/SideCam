# SideCam

Watch a compatible Xiaomi Home camera on Android TV while you watch something else. SideCam shows the camera in a small floating window that pins to the upper-right corner. It can highlight room noise or possible infant crying and briefly play camera audio over your TV audio.

[מדריך התקנה בעברית](README.he.md) · [Privacy and security](docs/SECURITY.md) · [Hardware and test results](docs/TEST_REPORT.md)

## Product preview

These AI-generated concept illustrations show how SideCam can keep a nursery camera visible in the upper-right corner while you enjoy a TV show or a football match. They are product mockups, not emulator captures.

![SideCam concept showing a sleeping baby in a small top-right camera window over an original legal-drama scene](docs/screenshots/sidecam-streaming-demo.jpg)

![SideCam concept showing a football broadcast with a sleeping baby in the upper-right camera window](docs/screenshots/sidecam-football-concept.jpg)

## Screenshots

These emulator captures show the real SideCam floating-window UI with an illustrated nursery. The featured shot uses a photo of a real World Cup match.

![Costa Rica vs. England at the 2014 World Cup with the scoreboard at top left and SideCam’s nursery view at top right](docs/screenshots/football.jpg)

| Streaming film example | Room noise | Listening | Possible crying |
| --- | --- | --- | --- |
| ![Original film scene with the nursery camera at top right](docs/screenshots/streaming.jpg) | ![Red frame labeled Noise in the room around the floating camera](docs/screenshots/room-noise.jpg) | ![Listening countdown in the floating camera over the football match](docs/screenshots/listening.jpg) | ![Red frame labeled Possible crying around the floating camera](docs/screenshots/possible-crying.jpg) |

The film image illustrates watching a streaming service such as Netflix. It uses original artwork. See [screenshot credits](docs/screenshots/CREDITS.md) for the match photo and its license.

## What you need

- Android TV 12 or later (API 31+) with an ARM64 or ARM32 CPU. A TV provider can limit sideloading, picture-in-picture, or overlays.
- A compatible Xiaomi Home camera and a Xiaomi account authorized to view it. Confirm live view works in Xiaomi Home first.
- The TV and camera on the same local network with device-to-device traffic allowed. Xiaomi sign-in and camera discovery require internet access.
- The best-tested combination is the Xiaomi Mi 360° Home Security Camera 2K (`chuangmi.camera.029a02`) with the yes+ SEI500Y on Android TV 12. Other Xiaomi models, TV boxes and streaming apps vary. See the [camera and Android TV compatibility table](docs/COMPATIBILITY.md) for model codes, OS versions, and test status.

SideCam is an independent project and a supplementary camera viewer. Noise and possible-cry detection can miss events or flag other sounds.

## Install the APK

1. Get the signed APK from the [v0.1.8 release](https://github.com/shonsalomonovitch/SideCam/releases/tag/v0.1.8). If you received a release package directly, use the signed `SideCam-0.1.8.apk` inside it. For a source checkout, see [Build from source](#build-from-source).
2. Install [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) on your computer. Turn on developer options and ADB debugging on your Android TV. The exact steps depend on the manufacturer.
3. Connect over USB or use your TV’s network debugging option. If your TV displays a wireless pairing code, run `adb pair TV_IP:PAIRING_PORT` first. Connect using the debugging port shown by the TV, then confirm the debugging prompt on the TV.

   ```sh
   adb connect TV_IP:DEBUG_PORT   # Network debugging only
   adb devices -l
   adb -s TV_SERIAL install -r SideCam-0.1.8.apk
   ```

   Replace `TV_SERIAL` with the device ID shown by `adb devices -l`. On some TVs it is the IP address and port. You can also install the APK with your TV’s package installer if your device supports that.

4. Open **SideCam** from the TV’s apps list. Choose **Connect Xiaomi account** and enter your sign-in details and any Xiaomi verification prompt on the TV. Pick the region where your camera is registered in Xiaomi Home.
5. Select your camera and choose **Watch live**. Use **Set favorite** if you want SideCam to open that camera on startup.
6. After setup, you can turn off ADB debugging. The app runs directly on the TV.

Updates must use the same signing key and a compatible version code. If you previously installed a local debug build, Android may reject a signed release as a signature mismatch. If you choose to uninstall the old build first, sign-in and app preferences will need to be set up again.

## Watch while using another TV app

1. In live view press **OK** or a direction key to show the dock.
2. Choose **Picture-in-picture**. For the customizable upper-right window, allow **Display over other apps** for SideCam if prompted.
3. Open your TV app. When enabled, **Use picture-in-picture on Home** opens the floating window as you leave the live view with Home.
4. Under **Settings → Connectivity**, choose a window width of **20%, 25%, or 30%** of the display. **Zoom picture in PiP** magnifies the image by 15% inside the window.

Turn off **Top-right floating window** in Connectivity to use Android’s built-in PiP where available. Android chooses the placement and bounds of built-in PiP. A foreground app or system screen can hide overlays. Playback over yes+ was tested on the hardware above. Test your own TV and apps before relying on the floating view.

### Sound alerts and automatic listening

- **Settings → Camera sound alerts** offers room-noise detection, noise sensitivity, possible-cry detection, the alert chime, and **Listen for 15 seconds on alert**.
- A sound alert shows a red frame and label inside the floating picture. If automatic listening is enabled, camera audio plays for 15 seconds with a countdown. The previous camera audio setting is restored afterward.
- SideCam asks Android to lower the foreground app’s audio during listening. Attenuation depends on the foreground app and Android’s audio-focus behavior. If Android denies audio focus, audio listening may be unavailable.
- To try the sequence, choose **Test alert**, return to live view, and enter the floating window. The test can play live camera audio if automatic listening is enabled.
- Sound is processed on-device while the camera streams. The TV microphone is not used. See [privacy and permissions](docs/SECURITY.md).

### Remote controls

| Action | Remote |
| --- | --- |
| Show live controls | Press a direction or OK while viewing fullscreen. |
| Select a control | Move with the D-pad and press OK. |
| Move a supported camera | Choose **Move camera**, then use the four direction keys. Press Back or choose **Done** to exit movement mode. |
| Return from the floating view | Reopen **SideCam** from the apps list. |
| Stop camera playback | Choose **Close SideCam** in the live-view dock, or **Exit** in the library. |

The optional Accessibility shortcut can open the floating window’s controls on compatible TV remotes. It isn’t needed for automatic listening. See the [setup guide](docs/SETUP.md) for details.

## Build from source

### Tools

| Tool | Version |
| --- | --- |
| JDK | 21 |
| Android SDK platform | 37.0 |
| Android SDK Build-Tools | 36.0.0 |
| Android NDK | 27.2.12479018 (r27c) |
| Go | 1.26 or later in the 1.26 series |
| Gradle | 9.5.0 via the checked-in wrapper |

Run the scripts with Bash on macOS or Linux. Install the [Android command-line tools](https://developer.android.com/tools/sdkmanager), then use SDK Manager in Android Studio or run the following. The initial build needs internet access for dependencies.

```sh
# Use the path to your SDK. This example is the default location on macOS.
export ANDROID_HOME="$HOME/Library/Android/sdk"
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/27.2.12479018"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$(go env GOPATH)/bin:$PATH"

sdkmanager "platform-tools" "platforms;android-37.0" "build-tools;36.0.0" "ndk;27.2.12479018"
sdkmanager --licenses

go install golang.org/x/mobile/cmd/gomobile@v0.0.0-20260908204917-8b95e45f8d3e \
           golang.org/x/mobile/cmd/gobind@v0.0.0-20260908204917-8b95e45f8d3e

./scripts/build.sh
```

If you set `GOBIN`, add that directory to your PATH. On Linux, point `ANDROID_HOME` to your SDK location. From the repository root, `scripts/build.sh` compiles the native bridge for both TV ABIs, runs the Kotlin unit tests, and builds the debug APK.

```sh
(cd bridge && go test ./...)
adb -s TV_SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

For a signed release, see [release signing and GitHub publishing](docs/PUBLISHING.md). The Android app uses Kotlin and Jetpack Compose for TV, uses MediaCodec for video, and builds its Go bridge from the source in [bridge/](bridge/). See [architecture](docs/ARCHITECTURE.md) for component details.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Camera list is empty | Confirm you’re signed into the Xiaomi account with access to the camera. Check the region in Xiaomi Home and use **Change region** in SideCam. |
| Camera appears but doesn’t play | Confirm the camera works in Xiaomi Home. Check that the devices can communicate across your Wi-Fi. Try **Standard** quality and close other clients holding the camera’s live-view slots. |
| Camera disappears over a TV app | Check **Display over other apps** and the Connectivity settings. Try the dock’s PiP action while live video is playing. Some apps or devices restrict overlays. |
| No alert or automatic audio | Keep the live camera floating, verify the camera has an audio stream, and use **Test alert**. Check the relevant detection toggle, **Listen for 15 seconds on alert**, and the TV audio volume. |
| ADB lists the device as unauthorized | Confirm the prompt on the TV. If a device policy blocks debugging or app installation, check your TV provider’s supported setup options. |

When reporting bugs, include the SideCam version, TV model and Android version, Xiaomi **model identifier**, and steps to reproduce. Leave out account details, camera IDs, passwords, home network addresses, and real nursery footage.

## License and credits

The original SideCam code is released under the [MIT License](LICENSE). Vendored code and the audio model retain their respective licenses. See [third-party notices](licenses/NOTICE.txt), [YAMNet details](licenses/YAMNET-NOTICE.txt) and [bridge attribution](bridge/NOTICE.md). Xiaomi, Netflix and yes+ are referenced for context. No Netflix or yes+ programming is bundled.
