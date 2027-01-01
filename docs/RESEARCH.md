# Camera integration research

Checked 2026-12-31. An authorized device listing is the source of truth for the installed camera's internal ID. Xiaomi's [product support page](https://www.mi.com/global/support/faq/details/KA-06539/) identifies MJSXJ09CM, 2304×1296 and HEVC. A model in a community table describes compatibility on somebody else's firmware and network.

| Project and reviewed commit | Source and licenses | Fit |
|---|---|---|
| [Mxiang Camera Viewer](https://github.com/agustincantero/mxiang-camera-viewer/tree/626456240d6429bfb8f18e29fb2760bc3fd91034) | MIT Android and bridge licenses, including upstream notices. Android app uses AGP 9.3.3, Kotlin Compose 2.2.10 and TV Material 1.1.0. Go protocol module uses x/crypto 0.43.0. Mobile generation uses Go 1.26, x/mobile at `8b95e45f8d3e` and NDK r27c. | The smallest reviewed integration that returns access units directly to Android. Source uses CS2 over the LAN with directed broadcast, signed cloud session establishment, and documented CW300 hardware coverage. Android code uses Keystore, MediaCodec and TV focus. Build recipe includes armeabi-v7a. SideCam uses the bridge and credits its small audio adaptation. Its UI is original. |
| [MiCam](https://github.com/eugeneRover/micam/tree/2cc9d9e7607014d1d05c17bc5676544fbb0d5d24) | Repository had no license at the reviewed commit. Java/Maven 0.1.0 with Picocli 4.7.6, Jackson 2.18.2 and JUnit 5.11.4. | Its readme reports `chuangmi.camera.029a02` HEVC at 2304×1296 and 20 FPS, using CS2 and an HTTP MPEG-TS output. CLI credentials/cache and local HTTP architecture require separate review. It provides model evidence. No code is redistributed. |
| [go2rtc](https://github.com/AlexxIT/go2rtc/tree/8d505ade6bcfcea618ed058e17149c21024bb82f) | MIT; Go 1.26.0, Pion RTP 1.10.6, WebRTC v4.2.29, x/crypto 0.60.0. | Lists the two candidate camera IDs as HEVC with PCMA. Broader platform and multiple listeners would increase dependencies and deployment surface. The Mxiang bridge already derives from MIT go2rtc v1.9.14 at `b5948cfb25404cc5cb37b166ecaa2dca20b11d4b` and includes its attribution. |
| [Android go2rtc builds](https://github.com/artt652/go2rtc-android/tree/2a4982a9993981f6bf51fcae0d0485b11e62d67c) | MIT build scripts plus upstream license. CI pins the chosen upstream tag per build and uses NDK cgo with a 32-bit ARM matrix at API 24. It applies Android patches to go2rtc and Go. | Establishes an Android ARM32 build route. It is a Termux executable workflow. Bundling a gateway process and managing its lifecycle and listener restrictions would add work and resource use. No binary is fetched from this project. |

GitHub reported zero open issues on Mxiang, MiCam and Android go2rtc at review time. [go2rtc #2854](https://github.com/AlexxIT/go2rtc/issues/2854) reports the 029a02 variant timing out on unicast LAN discovery. The selected bridge already supports directed broadcast through subnet prefixes supplied by Android ConnectivityManager. [go2rtc #2006](https://github.com/AlexxIT/go2rtc/issues/2006) and [#2050](https://github.com/AlexxIT/go2rtc/issues/2050) describe audio pitch and timing complaints on this platform. [#2255](https://github.com/AlexxIT/go2rtc/issues/2255) reports a panic in the MP4 consumer, which SideCam does not use.

Xiaomi's separate official [Home Assistant integration](https://github.com/XiaoMi/ha_xiaomi_home/wiki/Features-that-will-not-be-implemented#camera-video-stream) cannot negotiate camera media keys using its OAuth grant. In the selected integration, Xiaomi's account service validates the login and the cloud must sign a fresh media session for the camera before the viewer can accept frames. The API is private and can change. SideCam honors CAPTCHA, 2FA, and camera session rejection. It never extracts tokens from Xiaomi Home, imports captured secrets, or installs firmware.

[Media3 RTSP](https://developer.android.com/media/media3/exoplayer/rtsp) lists H.264 instead of HEVC and has no native Xiaomi/CS2 support. Direct MediaCodec input avoids a remuxer or transcoder. Android's [TV PiP guide](https://developer.android.com/training/tv/get-started/multitasking) targets Android TV 14 and up. The SEI500Y advertises the feature on API 31, which requires testing the actual system policy.

Repository documentation supplies no comparable CPU or RAM measurements on this board. The engineering preference is one in-process stream and a hardware-decoded SurfaceView, with measurements recorded in the test report.

## On-device result

The authorized TV session returned zero devices and zero homes in the Europe shard. The same Xiaomi login returned one device in Singapore and identified it as `chuangmi.camera.029a02`. The device subsequently provided HEVC up to 2304×1296 and G.711 A-law at 16 kHz. This identifies the installed unit and its account partition; it does not generalize the selection to every Xiaomi user. [openHAB's region mapping](https://www.openhab.org/addons/bindings/miio/#country-servers) also identifies Singapore as the service shard for Israel.

## Directional camera movement

[Xiaomi Camera Native at ddb10da123a23bc00dca54fb33f2de17fecbb84a](https://github.com/Kosztyk/xiaomi_camera_native/tree/ddb10da123a23bc00dca54fb33f2de17fecbb84a) independently documents physical [left, right, up and down movement on 029a02](https://github.com/Kosztyk/xiaomi_camera_native/blob/ddb10da123a23bc00dca54fb33f2de17fecbb84a/docs/PTZ_HARDWARE_VERIFICATION_2026-10-24.md). Its MISS control source matches the command and directional mapping already present in the MIT Mxiang bridge. SideCam enables that mapping for this exact camera ID. The feature uses the current authorized live connection, with one bounded movement step per key press and no retry on a new connection. No Xiaomi Camera Native source is bundled.

## Local sound alerts

SideCam uses Google's [YAMNet audio classification model](https://ai.google.dev/edge/mediapipe/solutions/audio/audio_classifier)
for possible infant crying. The model accepts 15,600 normalized mono samples
at 16 kHz and the bundled category index 20 is the infant-cry class. The
pinned 1.4.2 LiteRT interpreter AAR contains both Android ARM32 and ARM64
libraries. It runs in-process on CPU, with a bounded queue and no dependency
on Play Services for inference. Model sources and hashes are in
[the notice](../licenses/YAMNET-NOTICE.txt).
