#!/usr/bin/env bash
source "$(dirname "$0")/target-tv.sh"
adb_tv shell am start -n com.tomicam.tv/.MainActivity
