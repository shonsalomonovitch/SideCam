#!/usr/bin/env bash
source "$(dirname "$0")/target-tv.sh"
printf 'Verified board: %s · SDK %s · %s\n' "$board" "$api" "$abis"
adb_tv shell 'df -h /data; head -n 3 /proc/meminfo; wm size; pm list features | grep -E "leanback|picture_in_picture"; grep -ih "hevc" /vendor/etc/media_codecs*.xml 2>/dev/null | head -12'
