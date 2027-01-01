# Architecture
- MainActivity owns the Android lifecycle, app locale and system PiP request. AppModel owns the current screen, selected camera and private session state. Compose for TV and StateFlow bind them to the remote-controlled UI.
- XiaomiProvider uses the vendored, pinned Go bridge through gomobile. Xiaomi authenticates, lists the account's cameras and signs a media session. The bridge returns compressed access units directly to the app and opens no local serving endpoint.
- Playback owns a serialized decoder/connection lifecycle, cancellable retries and a wall-clock-independent stall detector. MediaCodec sends decoded video to a secure SurfaceView. An actual frame-render callback is required for LIVE. Audio uses a bounded buffer and AudioTrack.
- DataStore stores optional TV preferences. SessionStore uses AES-GCM via Android Keystore to protect the bearer token; passwords and verification input are held only during authentication. Camera availability comes from observed connection state, and feature controls depend on detected codec/transport support.
- The debug demo uses a local original drawn scene and bypasses the bridge. It is marked in the UI.

## Sound alerts

The playback worker forwards decoded G.711/PCM samples to a per-stream
analyzer independently of the speaker mute setting. A short adaptive RMS gate
identifies sustained sound. A bounded background queue sends short temporary
16 kHz windows to the local YAMNet LiteRT interpreter for possible infant-cry
classification. An analyzer resets with each live session, and alert events
expire from the UI. MainActivity presents Android text toasts and an optional
short system chime, while Compose shows an amber accent in the live or pinned
picture. Inference is never in the video decoder path.
