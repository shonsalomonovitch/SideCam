#!/usr/bin/env bash
source "$(dirname "$0")/target-tv.sh"
adb_tv logcat -d -s 'TomiCam:I' '*:S'
