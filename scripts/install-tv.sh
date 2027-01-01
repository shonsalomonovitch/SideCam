#!/usr/bin/env bash
source "$(dirname "$0")/target-tv.sh"
apk="${2:?Provide the APK path.}"
test -f "$apk"
free="$(adb_tv shell df -k /data | tr -d '\r' | awk 'NR==2 {print $4}')"
needed=$(( $(wc -c < "$apk") / 1024 * 3 + 30720 ))
if [[ ! "$free" =~ ^[0-9]+$ || "$free" -lt "$needed" ]]; then
    printf 'Only %s KiB available on /data. Estimated minimum: %s KiB.\n' "$free" "$needed" >&2
    exit 1
fi
adb_tv install -r "$apk"
