#!/bin/sh
# A cold boot can apply resource overlays after sys.boot_completed. That
# recreates the test Activity and discards the content installed by Compose.
set -eu
serial=${1:?Expected an emulator serial}
adb -s "$serial" shell '
  previous=""
  stable=0
  for attempt in $(seq 1 60); do
    if [ "$(getprop sys.boot_completed)" = 1 ]; then
      current=$(dumpsys activity processes | grep "mGlobalConfiguration:")
      if [ -n "$current" ] && [ "$current" = "$previous" ]; then
        stable=$((stable + 1))
        if [ "$stable" -ge 5 ]; then exit 0; fi
      else
        previous=$current
        stable=0
      fi
    fi
    sleep 1
  done
  echo "Android configuration did not settle before UI tests." >&2
  exit 1
'
