#!/usr/bin/env bash
set -euo pipefail
serial="${1:?Provide the authorized SEI500Y ADB serial explicitly.}"
case "$serial" in emulator-*) printf 'Refusing emulator target %s\n' "$serial" >&2; exit 1 ;; esac
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
if command -v adb >/dev/null 2>&1; then adb_tool=adb; else adb_tool="$sdk/platform-tools/adb"; fi
adb_tv() { "$adb_tool" -s "$serial" "$@"; }
board="$(adb_tv shell getprop ro.product.board | tr -d '\r')"
api="$(adb_tv shell getprop ro.build.version.sdk | tr -d '\r')"
abis="$(adb_tv shell getprop ro.product.cpu.abilist | tr -d '\r')"
if [[ "$board" != SEI500Y || "$api" != 31 || ",$abis," != *,armeabi-v7a,* ]]; then
    printf 'Unexpected target: board=%s api=%s abi=%s\n' "$board" "$api" "$abis" >&2
    exit 1
fi
