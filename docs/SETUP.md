# Local setup
1. Install JDK 21, Android SDK platform 37.0, build tools 36.0.0 or later, NDK 27.2.12479018, and Go 1.26. Install pinned gomobile and gobind as shown by `scripts/build-bridge.sh`. Set `ANDROID_HOME` to the SDK and put its `platform-tools` on PATH.
Follow the [build and installation steps in the README](../README.md#build-from-source).

## Release signing

Create a private keystore outside the repository using Android Studio's Generate Signed Bundle/APK workflow or JDK keytool. Keep a backup of the key and its password. In an ignored local `keystore.properties`, provide `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. Run `scripts/build-bridge.sh` then `./gradlew assembleRelease`. Without this file the release build is unsigned. Debug signing is intended for local testing and is distinct from release signing.

## Recovery
- An empty camera list can indicate an incorrect Xiaomi region or an account without access to the camera.
- A reachable account with an offline camera can indicate AP isolation, a different Wi-Fi segment, stale camera addressing or Xiaomi Home already holding a stream slot. Confirm the camera has power and is viewable in Xiaomi Home.
- For a decoder failure, select Standard quality. Retry from Live View. If app installation fails with a signature mismatch, use the original signing key to update. Removing the old app deletes its local session and preferences.
- PiP is subject to the system policy and the foreground app. Try the PiP dock button while picture is arriving. The Home button remains managed by Android.

## Camera discovery by region

Use the Xiaomi Home region where your camera is registered. If discovery is empty, use the Region control on the camera library or under Settings → Account. It keeps the current signed-in session while changing the Xiaomi service region.

## Close SideCam or zoom the floating picture

Open the D-pad dock in Live View and select the × labeled **Close SideCam**. The Library also has an **Exit** button. If viewing in a floating window, open Android's PiP menu and select **Close SideCam**. You can also reopen SideCam from the launcher and use the dock's close control. Exit removes the viewing task and stops video and audio. The saved login and favorite remain available.

In the built-in picture-in-picture mode on the SEI500Y, Android sets the window's size and position. The firmware offers no verified corner picker for that mode. For a closer view, select **Zoom picture in PiP** in the PiP menu or under **Settings → Connectivity**. It magnifies the center of the picture by 15%. Switch it off to restore the full camera framing. To keep Home from opening the floating camera, turn off **Use picture-in-picture on Home**.

## Top-right window and short listening

Under **Settings → Connectivity**, enable **Top-right floating window** and
choose a width of 20%, 25%, or 30% of the display. Open the live camera and
choose **Picture-in-picture**, then allow SideCam to display over other
apps in Android's settings. Once allowed, Home opens this window over the
launcher and other apps that permit overlays. The window is flush with
the display's top and right edges. The default width is 25%.
Turn off **Top-right floating window** to use Android's PiP.

To open the custom window's controls with a TV remote, open **Settings →
Connectivity → Set up remote shortcut**. In Android's **Accessibility
shortcut**, choose **SideCam controls** as the shortcut service and enable
the shortcut. While watching TV, hold **Back** and **Down** together for
three seconds. If Android asks to confirm the shortcut the first time,
confirm and repeat the button combination.

Choose **SideCam** from the Android TV apps list to return to the full
camera view.

When noise or possible crying triggers an alert in the floating window,
SideCam plays the camera audio automatically for 15 seconds. The countdown
appears on the camera picture, then the previous audio setting is restored.
SideCam asks Android to briefly lower the foreground app's audio. The
foreground app and Android determine how that audio responds. Use
**Settings → Camera sound alerts → Listen for 15 seconds on alert** to
disable automatic listening.

Possible-cry detection can use quiet audio. The detector boosts the signal
for classification in memory. The strength of the 15-second playback is
set separately by the TV's audio output.

## Move the camera with the remote

In fullscreen viewing, press OK to open the dock and select **Move camera**, the crossed-arrow icon. Left and Right pan the lens. Up and Down tilt it. Each press sends one step. Press Back or choose **Done** to return to normal navigation. Camera motion requires an active live picture and a supported model. Exiting movement mode leaves the video playing.

## Sound alerts while watching yes+

Settings → Camera sound alerts contains separate controls for sustained noise,
possible infant crying, noise sensitivity and the alert chime. Sound alerts
use the camera stream even while the camera's audio is muted. Select **Test
alert**, then open the live camera in the floating window to try the alert.

Keep SideCam playing in the floating window when you switch to yes+. During
an alert, a red frame and a short label appear inside that window for eight
seconds. The optional chime is controlled separately under **Play alert sound**.
SideCam processes the camera audio locally while streaming.
