# Known limitations
- CS2 is the supported Xiaomi transport. Xiaomi's account and camera session endpoints are private and may change. A connected Xiaomi account does not establish that every camera on the account is viewable.
- Camera-specific movement is gated by known model support. Night mode dims the TV controls; camera infrared mode is not exposed. Xiaomi media format and secondary profile availability are device-specific.
- Pictures are kept at the camera's original aspect ratio by default. Digital zoom crops around the image center. No software transcoding is included.
- Network-isolated segments and guest networks can block CS2 discovery. Standard stream selection depends on the camera supplying that profile.
- System PiP on Android TV 12 and coexistence with yes+ depend on the provider build. The existence of the Android feature flag alone is not proof of compatibility.
- Pan and tilt is shown for models with an established MISS motor mapping, including the installed `chuangmi.camera.029a02`. A transport write indicates that the step was sent and does not measure the actual lens position. The app’s dim controls setting is independent of camera infrared mode.
- The signed debug artifact is for family testing. Use the supplied R8 release configuration and your own local signing key for distribution or long-term deployments managed through release builds.
- The SEI500Y allocates a 384×216 PiP window at 1920×1080 output and does not advertise expanded PiP. The app offers optional 15% picture zoom inside the existing window. Android controls PiP bounds and visibility.
- Sound alerts appear during active PiP playback. They use the camera's G.711 or PCM audio and stop when the viewer closes. Infant-cry classification can miss or misclassify sound. The detector is a supplementary cue.
- The platform handles PiP window placement. The app can magnify the picture within the window and supply controls through the system PiP menu where the TV surfaces them.
- The optional top-right window uses Android's display-over-other-apps permission. Apps and system screens can hide overlays. The supported width presets are 20%, 25%, and 30% of the display.
- Remote support for the Back-and-Down accessibility shortcut depends on the TV and remote. Automatic listening works without that shortcut when Android grants audio focus.

On this firmware the bounds remained 384×216 at the tested 1080p output after
the standard drag and double-tap gestures. The launcher revealed no verified
move or resize control in its PiP notification interface on the test device.
The optional in-picture crop provides the app's 15% magnification.
