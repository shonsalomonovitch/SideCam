# Compatibility

## Android TV

| Android TV release | API | SideCam 0.1.8 |
| --- | --- | --- |
| Android TV 11 and earlier | 30 or lower | Below the minimum installation version. |
| Android TV 12 | 31–32 | API 31 was tested end to end on yes+ SEI500Y (ARM32). There is no separate API 32 hardware result. |
| Android TV 13–14 | 33–34 | Meets the APK requirements. The UI and alert flow were tested on an ARM64 Android 14 emulator with synthetic feeds. TV hardware and streaming apps may behave differently. |
| Android TV 15 or newer | 35+ | Meets the minimum installation requirement on ARM devices. TV hardware is unverified. Android 15+ can deny audio focus while an app with this target SDK runs in the background. |

The APK contains `armeabi-v7a` and `arm64-v8a` libraries. It requires an Android TV/Google TV device whose OS permits installation and lets your TV apps display the floating window. The APK has no x86 or x86_64 native bridge. LG webOS, Samsung Tizen, Apple TV and other non-Android platforms are outside this build.

On the SEI500Y the live stream, top-right overlay, directions, and yes+ audio attenuation were exercised. The optional Back-and-Down remote shortcut did not activate on that remote. The Netflix viewing image is a demonstration, so there is no Netflix hardware-compatibility result. See [test evidence](TEST_REPORT.md) and [Android’s audio-focus rules](https://developer.android.com/media/optimize/audio-focus#android-15).

## Xiaomi camera models

SideCam uses the camera’s Xiaomi CS2 live stream. Model codes identify individual hardware variants. Match your model code rather than relying on the name printed on the box. **Tested on SideCam** means the app itself was exercised on real hardware. **Bridge evidence** means the vendored transport has a model entry or upstream hardware evidence, with no matching SideCam end-to-end test.

| Camera family | Model code | Evidence and capabilities |
| --- | --- | --- |
| Mi 360° Home Security Camera 2K, MJSXJ09CM variant | `chuangmi.camera.029a02` | **Tested on SideCam.** Live HEVC up to 2304×1296, sound alerts from 16 kHz G.711 audio, and all four direction commands accepted. |
| Xiaomi Smart Camera C200, listed variant | `chuangmi.camera.046c04` | Bridge entry. Live streaming and alerts have no SideCam hardware result. Remote movement is not enabled for this code. |
| Xiaomi Smart Camera C300, listed variant | `chuangmi.camera.72ac1` | Bridge entry. Live streaming and alerts have no SideCam hardware result. Remote movement is not enabled for this code. |
| Xiaomi Smart Camera CW300 | `mxiang.camera.moc001`, `mxiang.camera.moc006` | Bridge entries for China and global variants. Movement is enabled in the app. SideCam hardware and per-firmware results are unverified. |
| Xiaomi Outdoor Camera CW400 | `isa.camera.hlc8`, `isa.camera.hlc8a` | Upstream bridge reports CS2, quality and motor tests. SideCam enables movement for these codes. End-to-end SideCam results are unverified. |
| Xiaomi Outdoor Camera CW500 | `isa.camera.500dh` | Upstream bridge reports CS2 and dual-lens transport evidence. SideCam has no end-to-end test or separate two-lens controls. |
| Xiaomi Outdoor Camera CW700S | `isa.camera.700sa` | Provisional bridge entry. Movement is enabled in the app. SideCam hardware and per-firmware results are unverified. |
| Other Xiaomi models | Other model codes | Evaluate individually. A device appearing in the library does not establish live playback or remote movement. |

A supported live stream needs a decoder for the camera’s video format. Room-noise and possible-cry alerts need camera audio in G.711 or PCM. Camera firmware, region, and hardware revisions can change which features work. A camera-firmware compatibility range was not measured.

For upstream links and model-specific notes, see the [vendored bridge notices](../bridge/NOTICE.md) and [research](RESEARCH.md).
