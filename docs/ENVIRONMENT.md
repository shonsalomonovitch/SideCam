# Build and test environment

The app builds with JDK 21, the Gradle 9.5.0 wrapper, Android Gradle Plugin 9.3.3, the Android SDK platform 37.0, NDK 27.2.12479018 and Go 1.26. See the [README](../README.md) for installation commands.

The hardware test used a SEI500Y Android TV 12 box (API 31, ARM32) with hardware HEVC decoding. The display was configured for 1920×1080. An API 34 ARM64 Android emulator was also used for synthetic UI and audio tests. See the [test report](TEST_REPORT.md) for the measured results.
