#!/usr/bin/env bash
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/27.2.12479018}"
if ! command -v gomobile >/dev/null || ! command -v gobind >/dev/null; then
    printf '%s\n' 'Install the pinned Go mobile tools, then add GOBIN to PATH:' >&2
    printf '%s\n' 'go install golang.org/x/mobile/cmd/gomobile@v0.0.0-20260908204917-8b95e45f8d3e golang.org/x/mobile/cmd/gobind@v0.0.0-20260908204917-8b95e45f8d3e' >&2
    exit 1
fi
mkdir -p "$project/app/libs"
cd "$project/bridge/mobile"
gomobile bind -target=android/arm,android/arm64 -androidapi 31 -trimpath \
    '-ldflags=-s -w -extldflags=-Wl,-z,max-page-size=16384' -o "$project/app/libs/xmbridge.aar" .
