# Security and privacy
The Xiaomi account service receives login credentials over TLS. The app holds in-progress authentication in memory and supports service-issued verification. Sign out clears the local bearer token, Keystore key, in-memory account, pending authentication and favorite. To revoke authorization upstream, inspect active devices and sessions in Xiaomi Account.

SideCam disables backup and uses a non-exported internal pipeline. Its only exported activity is the TV launcher. SideCam does not include analytics, crash collection, video upload, recording, custom firmware or a network listener. Network access is for Xiaomi account/session endpoints and the camera. The original CS2 integration uses Android-provided LAN prefixes for discovery.

The real activity and video surface are secure. FLAG_SECURE limits screenshots, screen capture and insecure displays. Some TV PiP implementations may blank secure surfaces or refuse the mode. The clearly marked synthetic debug scene is the only screenshot target. Android IME software is in the credential path; use a trusted TV keyboard. App logs record fixed diagnostic categories, verified model identifiers and media metadata (debug only), with no account credentials, device IDs, camera names, addresses or frames.

The pinned upstream bridge contains more protocol code than exposed in SideCam. SideCam calls only login/account, device listing, authorized stream setup, and explicit supported movement. Upstream account endpoints are private and can change. The app treats challenges and server denials as recoverable outcomes or stops the connection.

The bridge restricts its cloud requests and server-driven redirects to HTTPS destinations in Xiaomi's `mi.com` and `xiaomi.com` namespaces. The regional diagnostic reports only device/home counts. Neither list results nor account material are written to diagnostics.

PiP actions use immutable, package-scoped PendingIntents and an unexported, lifecycle-bound receiver. Explicit exit stops the current native session and releases Android playback resources while preserving the encrypted login.

While the active camera is playing, sound alerts decode its existing audio
track in memory. SideCam uses no TV microphone permission, saves no audio
clips, and sends no audio or model scores to a network service. The bundled
model is offline. Its single pending short audio window is discarded if
inference falls behind. Preferences store only enablement, sensitivity and
chime choices. The app keeps no event history.

## Optional floating window controls

The upper-right camera window requires Android's display-over-other-apps
permission. The real camera window is marked secure, and the app returns
remote focus to the foreground app after a control is used or the control
panel times out. The optional accessibility shortcut reacts to Android's
service activation and deactivation callbacks. Its service has no event
subscription, screen-content capability, or key event filtering.
