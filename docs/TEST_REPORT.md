# Test report

## Android TV hardware

Test target: yes+ SEI500Y, Android TV 12, API 31, armeabi-v7a. The TV launcher recognized `com.tomicam.tv/.MainActivity`. ADB installed the APK with the TV explicitly selected and confirmed the app window in the foreground.

| Check | Evidence |
|---|---|
| Authorized Xiaomi login | Completed on the TV. The encrypted session was restored after an in-place debug APK update. |
| Camera discovery | Europe returned zero devices and homes. Singapore returned one device authorized for this account, model `chuangmi.camera.029a02`. |
| First rendered frame | 1,774 ms on the first measured open. Later observed starts during playback testing took 1,316 ms and 3,357 ms. Measurements begin at the stream attempt after a valid surface and end at MediaCodec's first rendered-frame callback. |
| Hardware decoding | `OMX.amlogic.hevc.decoder.awesome2`. Automatic quality initially reported 640×360 and switched to 2304×1296. |
| Frame cadence | 1,200 frame callbacks in approximately 61 seconds after startup, or about 19.7 rendered fps over that measured interval. |
| Audio transport | G.711 A-law at 16 kHz received. |
| D-pad | Key events restored the live dock. Accessibility inspection confirmed focus on Unmute and listed framing, zoom, stream quality, PiP, favorite and settings. |
| Memory | One measured live snapshot was approximately 73 MiB total PSS, 146 MiB total RSS and under 1 MiB swap PSS. |
| Credentials and footage | Account material remained local. No real camera frames were captured or saved for QA. |

## Automated checks

- Gradle `testDebugUnitTest` passed seven Kotlin tests covering stale frames, retry timing, quality fallback, capability gating, safe defaults and DataStore persistence across reopening the store.
- Go `go test ./...` passed. Additional cloud tests cover paged discovery, home listings, filtering, deduplication and credential destination validation.
- ARM32 and ARM64 native bridge artifacts built from local source. Gradle built both a signed debug APK and an unsigned optimized release APK.

## Emulator and visual QA

The API 34 arm64 emulator ran the debug-only synthetic scene. The final QA archive includes Welcome, Login, Library, Live, fullscreen, focused controls, night, Settings, Offline, Reconnecting, Hebrew and system PiP. Screens were inspected at 16:9, with a separate pinned-task capture for PiP. Restore of emulator geometry and its per-app locale followed QA.

## System launcher, ADB independence and yes+ coexistence

The Android TV launcher accessibility tree contained the SideCam label. ADB was disconnected at 16:10:46 local time. The TV decoded frames at 16:11:06, 16:12:07, 16:13:08, and 16:14:09 while the Mac was disconnected or awaiting renewed ADB authorization. The connection was restored at 16:15:10 with the same stream's counter at 6,000 frames. SideCam continued locally without a Mac streaming process.

On this TV, Android promoted SideCam to a visible, pinned task over the launcher. The yes+ main activity was then brought to the foreground while SideCam remained pinned. The scoped diagnostics recorded a subsequent 7,200-frame checkpoint. These results establish real system PiP and simultaneous task operation. No private PiP screenshots were taken.

## Close and zoom in 0.1.1

The TV upgraded to version code 2 in place and opened the saved favorite with real 2304×1296 video. Activating the live dock's Close SideCam control returned to the Android TV launcher and removed SideCam's task. Relaunching restored the favorite and restarted video. The first rendered frame in measured post-upgrade runs took 6,275 ms and 7,161 ms. Android entered PiP again on the real TV with an observed 384×216 bound.

The emulator's system PiP menu displayed the custom zoom and close controls. Activating zoom preserved the system window bounds, and activating the custom Close removed the pinned task. The screenshot archive includes synthetic PiP, PiP actions and the magnified synthetic scene. The real TV's PiP menu presentation was not confirmed by Android's accessibility dump.

Android Lint completed with zero fatal findings. It reported informational and advisory warnings on pinned tooling, older-TV compatibility, and optional PiP animation APIs. The debug APK signature and the included ARM ABIs were independently verified.

The extended observation logged multiple real playback sessions across PiP, manual exit, in-place update and restart. The longest sampled uninterrupted run before the explicit close/reopen checks contained 7,200 rendered frames and lasted 6 minutes 7 seconds after its first frame. The Mac was disconnected for more than four minutes within that window. The observation is distinct from a continuous 15-minute pass.

## Camera movement in 0.1.2

The exact `chuangmi.camera.029a02` model is enabled based on the reviewed hardware report and existing bridge command. The emulator verified D-pad movement mode, directional feedback, entry of the Done focus target, and restoration of focus to Move camera when Back is pressed. English and Hebrew movement-panel captures are included. Eight Kotlin unit tests pass, including physical D-pad direction mapping. Native bridge tests independently verify the Go direction-to-command mapping.

0.1.2 upgraded on the SEI500Y, opened the saved favorite, and rendered the first frame in 2,722 ms. Its hardware decoder reported 2304×1296. The real Android TV D-pad workflow entered movement mode and sent left, right, up and down over the active camera connection. Each direction reported a successful transport write. Back returned to playback controls. The transport log does not confirm physical lens travel; no private video was captured for this check. A fresh Git checkout rebuilt the bridge and APK and passed all eight Kotlin unit tests.

## Completed sustained playback test on 0.1.2

The same SEI500Y process and decoder session rendered 18,000 frames over
900.398 seconds after its first frame. First frame at 16:36:20.647 and the
verified checkpoint at 16:51:21.041 local time. The average was approximately
20 rendered fps, and the stream used the Amlogic HEVC decoder at 2304×1296.
A memory snapshot at completion was about 92 MiB total PSS. This was a
continuous 15-minute run on the real camera, with the directional command
test performed in the same session.

## Sound alerts in 0.1.3

Twelve Kotlin unit tests passed, including G.711/PCM decoding, sustained
noise, DC filtering, and the cry confidence gate. The API 34 emulator
displayed the test alert in PiP, displayed the Android text toast and started
the chime from a synthetic noise burst. Its bundled YAMNet model initialized
and ran on the same synthetic fixture. The preview contains a synthetic room.

An offline check of the exact released model with CC-BY clips from the
[ESC-10 subset](https://github.com/karolpiczak/ESC-50#license) exercised eight
independent source recordings labeled infant crying and six recordings of
other sound. The current thresholds triggered for seven of the eight crying
examples and none of the six other examples. A silence window scored zero.
This small, selected check provides a functional smoke test, rather than an
accuracy estimate or validation of sensitivity in the user's room. No source
test recordings are shipped.

The SEI500Y ARM32 device also processed the synthetic noise. Android reported
the test toast shown and the chime started. The final LiteRT worker used
XNNPACK, low priority and a one-window queue. Two measured model inference
calls on the 32-bit TV took 27 ms and 59 ms on the synthetic sound. The
optimized release and signed debug builds passed from a clean local copy.
The APK does not request microphone access.

On the real TV the system resumed yes+ at 21:54:40.679. While SideCam was
pinned, the synthetic audio activated the chime at 21:54:41.741 and the
system reported the toast visible at 21:54:41.845. The test used only
synthetic sound and the neutral demo scene. After the test the encrypted
Xiaomi session restored and the real camera rendered 2304×1296 video in
2,982 ms. With yes+ foreground and the real camera pinned, the same
updated viewer session recorded its first 1,200-frame checkpoint with no
intervening reconnect. The real camera was left running in PiP.

## PiP-only sound alerts in 0.1.4

The signed debug and optimized release builds completed and all twelve unit
tests passed. On the API 34 emulator, the same synthetic noise generated a
detection in fullscreen and a visible test alert only in PiP. Pixel checks
found the red frame in the PiP screenshot and confirmed it was absent both
in fullscreen and after the eight-second alert expired.

The yes+ SEI500Y ran version 0.1.4. Its synthetic noise triggered the test
alert and optional chime in PiP at 22:06:38.194. yes+ resumed during that
alert, at 22:06:38.524. No system toast was posted. The live camera was then
restored in PiP over yes+, decoded its first 2304×1296 HEVC frame in 1,279 ms
and reached 1,200 rendered frames. The firmware placed the PiP window at
`[112,810][496,1026]` on the 1920×1080 display.

## Top-right floating window and listening in 0.1.5

The signed debug and optimized release builds succeeded and all twelve unit
tests passed. The saved size preference survived reopening the store.
On the emulator, synthetic noise produced a red border inside the custom
window. The D-pad started the listening countdown and it returned to mute
after 15 seconds. Both shortcut-service callbacks opened the controls in
the emulator, and a second selection ended the countdown early.

On the SEI500Y, the custom window measured 480×270 at a 1920×1080 output
and occupied `[1373,67][1853,337]` with yes+ in the foreground. It decoded
the 2304×1296 HEVC camera stream and reached 1,200 rendered frames. A
15-second listening run on the box acquired transient audio focus with
ducking while the yes+ activity remained resumed, then released it. No room
audio or real camera image was recorded for the checks.

## Remote fallback in 0.1.6

The physical Back-and-Down shortcut did not activate on the tested remote
with the target selected and the shortcut enabled. The yes+ launcher
offers one SideCam tile. With the overlay active, navigating to that tile
with the D-pad and selecting it opened the controls in the floating window.
Pressing the D-pad center selected Listen and the timer reapplied the
previous mute setting after 15 seconds. Playback returned to yes+ and the
window stayed in the upper-right corner. The signed debug and optimized
release builds succeeded, and all twelve unit tests passed.

## Edge alignment and automatic listening in 0.1.7

The signed debug and optimized release builds succeeded and all twelve
unit tests passed. The emulator's synthetic noise started and ended the
15-second session without any menu interaction. The same noise in
fullscreen produced no alert or listening session.

The SEI500Y's custom window measured 384×216 at
`[1536,0][1920,216]` on the 1920×1080 display. With yes+ already in the
foreground, the built-in alert test started automatic listening. Android
reported `LOSS_TRANSIENT_CAN_DUCK` and registered the yes+ player among its
ducked players during the session. No real audio or frames were recorded.

## Quiet crying in 0.1.8

The same bundled classifier was exercised before and after the preprocessing
change using the eight crying clips and six other clips listed in the
0.1.3 test. The detector classified seven of eight cries with each version
at the original level. At −20 dB of added attenuation the count rose from
six to seven of eight, and at −28 dB it rose from three to seven of eight.
The six other clips triggered no cry alerts at either attenuation or at
their original levels. These results describe this small functional check.
Unit tests also verified silence, DC-only signals, bounded gain on quiet
inputs, and unity gain on louder inputs.

## SideCam publication package

The Go bridge was rebuilt from a clean source export. Its Go test suite
and all 13 Kotlin unit tests passed. The signed, optimized SideCam 0.1.8
APK contains ARM32 and ARM64 native libraries and the bundled notices.
The APK signature verified. A clean install on an API 34 ARM64 emulator
opened the welcome and Xiaomi sign-in screens. No Xiaomi credentials
were used in that release-package check.
