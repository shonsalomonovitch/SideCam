#!/usr/bin/env bash
set -eu
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
printf 'Architecture: %s\nAndroid SDK: %s\n' "$(uname -m)" "$sdk"
java -version
for tool in go gomobile gobind gradle; do
    command -v "$tool" || printf '%s is unavailable on PATH\n' "$tool"
done
for component in platforms build-tools ndk; do
    if [ -d "$sdk/$component" ]; then ls "$sdk/$component"; fi
done
"$sdk/platform-tools/adb" devices -l
