#!/bin/bash
# Soak test: plays CrowdRush non-stop on a connected device (debug build), auto-taps NEXT LEVEL / TRY AGAIN,
# and logs memory, fps and crashes.
#
# Usage: tools/qa/soak_test.sh [minutes=15] [start_level=26] [out_dir=./soak-out]
# Needs: a debug build installed (the --ei level extra is debug-only) and adb on PATH or in the default SDK location.
# Results: <out_dir>/mem.log, events.log, perf.log (RushPerf lines), crash.log (empty = good).
set -u
ADB=${ADB:-$(command -v adb || echo ~/Library/Android/sdk/platform-tools/adb)}
MIN=${1:-15}; LEVEL=${2:-26}; OUT=${3:-./soak-out}
PKG=com.ngstudio.legionrush
mkdir -p "$OUT"; : > "$OUT/mem.log"; : > "$OUT/events.log"
$ADB logcat -c
$ADB shell am force-stop $PKG
$ADB shell am start -n $PKG/com.ngstudio.crowdrush.MainActivity --ei level "$LEVEL" >/dev/null
sleep 10
end=$(( $(date +%s) + MIN * 60 )); round=0
while [ "$(date +%s)" -lt $end ]; do
  round=$((round+1))
  $ADB shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
  $ADB shell cmd statusbar collapse >/dev/null 2>&1
  # hold fire and sweep for ~24 s
  $ADB shell input motionevent DOWN 360 1150
  for t in $(seq 1 20); do sleep 1.2; $ADB shell input motionevent MOVE $((250 + (t%3)*110)) 1150; done
  $ADB shell input motionevent UP 360 1150
  $ADB shell dumpsys meminfo $PKG | grep -m1 -E "TOTAL PSS|TOTAL:" | sed "s/^/$(date +%H:%M:%S) r$round /" >> "$OUT/mem.log"
  # results screen? tap NEXT LEVEL or TRY AGAIN (found by text in the UI dump)
  $ADB shell uiautomator dump /sdcard/soak_ui.xml >/dev/null 2>&1
  xml=$($ADB shell cat /sdcard/soak_ui.xml 2>/dev/null)
  for label in "NEXT LEVEL" "TRY AGAIN"; do
    b=$(echo "$xml" | tr '>' '\n' | grep "text=\"$label\"" | head -1 | sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/')
    if [ -n "$b" ]; then
      set -- $b
      if [ -n "${4:-}" ]; then
        $ADB shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 ))
        echo "$(date +%H:%M:%S) r$round tapped $label" >> "$OUT/events.log"; sleep 8; break
      fi
    fi
  done
  case "$($ADB shell dumpsys window | grep mCurrentFocus)" in *crowdrush*) ;; *) echo "$(date +%H:%M:%S) r$round app not in front" >> "$OUT/events.log";; esac
done
$ADB logcat -d | grep RushPerf > "$OUT/perf.log"
$ADB logcat -d | grep -E "FATAL EXCEPTION|ANR in $PKG|frame failed" > "$OUT/crash.log"
echo "rounds=$round  crashes=$(wc -l < "$OUT/crash.log")"
sed -E 's/.*fps=([0-9]+).*/\1/' "$OUT/perf.log" | sort -n | awk '{a[NR]=$1} END {if (NR) print "fps min",a[1],"p10",a[int(NR*0.1)+1],"median",a[int(NR/2)+1]}'
