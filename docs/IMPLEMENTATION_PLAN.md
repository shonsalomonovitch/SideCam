# Implementation plan
1. Verify the account setup, account-scoped device listing, actual model and decoded video on the SEI500Y. Keep evidence limited to metadata.
2. Ship an in-process Kotlin/Go viewer, with a hardware SurfaceView path and no local HTTP or RTSP bridge.
3. Build the TV onboarding, library and live experience with strong focus states and English/Hebrew resources. Keep PTZ gated by model validation.
4. Verify lifecycle, recovery, PiP, size, licensing and secure cleanup. Treat any missing live evidence as pending.
