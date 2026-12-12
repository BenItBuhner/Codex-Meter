#!/usr/bin/env bash
# Widget settings check on a phone emulator (Liquid Glass, demo data): hosts a 4-provider stacked bar
# widget with and without two-tone bars, then opens its settings and records toggling providers at
# the 4-provider cap, trying a fifth (disabled up front), dragging a provider, and the two-tone switch.
set -o pipefail
APK="${1:?phone APK required}"
OUT="${2:?output directory required}"
PKG=dev.bennett.codexmeter
mkdir -p "$OUT"
adb wait-for-device
until [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do sleep 2; done
adb shell settings put system screen_off_timeout 1800000 || true
adb shell svc power stayon true || true
adb shell wm dismiss-keyguard || true
adb install -r "$APK"
adb shell appwidget grantbind --package "$PKG" --user 0
adb shell am start -W -n "$PKG/.UsagePaceDemoActivity" --es design liquid_glass --ez enter_demo true >/dev/null
sleep 4

host() { # $1 name, $2 two_tone
  adb logcat -c || true
  adb shell am start -W -S -n "$PKG/.WidgetHostDemoActivity" --ei opacity 88 --ei providers 4 \
    --ei height_dp 170 --es layout bars --ez two_tone "$2" --ez extra_accounts true >/dev/null
  sleep 9
  adb exec-out screencap -p > "$OUT/widgets-$1.png"
  adb logcat -d -s WidgetHostDemo:I > "$OUT/log-$1.txt" || true
}
host stacked false
host two-tone true
ID=$(grep -o 'id light [0-9]*' "$OUT/log-two-tone.txt" | grep -o '[0-9]*$' | head -1)
echo "widget id $ID"

bounds_of() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || return 1
  adb shell cat /sdcard/ui.xml | tr '>' '\n' | grep -m1 -E "(text|content-desc)=\"$1\"" \
    | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | grep -o '[0-9]*' | tr '\n' ' '
}
W=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1 | cut -dx -f1)
tap_switch() { # taps the switch at the end of the row titled $1
  local b; b=$(bounds_of "$1") || true
  [ -n "$b" ] || { echo "No row $1"; return 1; }
  set -- $b
  adb shell input tap $((W - W / 10)) $(( ($2 + $4) / 2 ))
}
center_y() { local b; b=$(bounds_of "$1") || true; [ -n "$b" ] || return 1; set -- $b; echo $(( ($2 + $4) / 2 )); }

adb shell screenrecord --size 720x1600 --bit-rate 6000000 --time-limit 60 /sdcard/settings.mp4 &
REC=$!
sleep 1
adb shell am start -W -n "$PKG/.WidgetConfigActivity" --ei appWidgetId "$ID" >/dev/null
sleep 8
adb exec-out screencap -p > "$OUT/settings-01-open.png"
adb logcat -d -t 300 > "$OUT/logcat-open.txt" || true
# Providers on the widget: the first four signed-in ones; the fifth row is disabled at the cap.
mapfile -t NAMES < <(grep -o 'provider .*' "$OUT/log-two-tone.txt" | sed 's/^provider //' | tr -d '\r')
adb shell input swipe $((W / 2)) 1800 $((W / 2)) 1300 300; sleep 1
adb exec-out screencap -p > "$OUT/settings-02-providers-full.png"
echo "turn off ${NAMES[3]:-?}, then back on; try the next one while full"
tap_switch "${NAMES[3]}"; sleep 0.4
adb exec-out screencap -p > "$OUT/settings-03-three-on.png"
tap_switch "${NAMES[3]}"; sleep 0.4
adb exec-out screencap -p > "$OUT/settings-04-four-on.png"
# drag the last provider to the top of the list
y1=$(center_y "${NAMES[3]}"); y0=$(center_y "${NAMES[0]}")
if [ -n "$y1" ] && [ -n "$y0" ]; then
  adb shell input draganddrop $((W / 3)) "$y1" $((W / 3)) "$y0" 1500 || \
    adb shell input swipe $((W / 3)) "$y1" $((W / 3)) "$y0" 2000
  sleep 2
fi
adb exec-out screencap -p > "$OUT/settings-05-dragged.png"
for i in 1 2 3 4; do adb shell input swipe $((W / 2)) 1900 $((W / 2)) 900 300; sleep 0.6; done
tap_switch "One bar for both limits"; sleep 2
adb exec-out screencap -p > "$OUT/settings-06-two-tone-toggled.png"
for i in 1 2 3 4 5 6; do adb shell input swipe $((W / 2)) 700 $((W / 2)) 1900 200; done
sleep 2
adb exec-out screencap -p > "$OUT/settings-07-preview.png"
sleep 3
kill -INT "$REC" 2>/dev/null; wait "$REC" 2>/dev/null; sleep 2
adb pull /sdcard/settings.mp4 "$OUT/settings.mp4" >/dev/null || echo "no video"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui-last.xml" >/dev/null || true
adb logcat -d -t 400 > "$OUT/logcat.txt" || true
