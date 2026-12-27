#!/usr/bin/env bash
# End-to-end checks on a Wear OS emulator: the watch app shows the phone's demo usage for each
# provider, follows the provider picked on the watch, starts and stops the ongoing monitor, and
# opens Settings. Fails if any check fails. Writes checks.txt, UI dumps and logcat to the output
# directory.
set -euo pipefail
APK="${1:?wear APK required}"
OUT="${2:?output directory required}"
HERE="$(cd "$(dirname "$0")" && pwd)"
PKG=dev.bennett.codexmeter
mkdir -p "$OUT"
adb wait-for-device
until [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do sleep 2; done
adb shell settings put system screen_off_timeout 1800000 || true
adb shell svc power stayon true || true
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
adb logcat -c || true

FAIL=0
check() {
  local name="$1" ok="$2"
  if [[ "$ok" == 1 ]]; then echo "PASS $name" | tee -a "$OUT/checks.txt"
  else echo "FAIL $name" | tee -a "$OUT/checks.txt"; FAIL=1; fi
}

seed() {
  python3 "$HERE/wear-demo-prefs.py" "${1:-}" > "$OUT/wear-prefs.xml"
  adb shell am force-stop "$PKG"
  adb push "$OUT/wear-prefs.xml" /data/local/tmp/wear-prefs.xml >/dev/null
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/wear-prefs.xml shared_prefs/codex_meter_wear_v1.xml'"
}

open_app() {
  adb shell input keyevent KEYCODE_WAKEUP
  adb shell am start -W -n "$PKG/.WearMainActivity" >/dev/null
  for _ in $(seq 1 30); do
    adb shell dumpsys window | grep -q "mCurrentFocus=.*WearMainActivity" && break
    sleep 1
  done
}

dump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || return 1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1 || return 1
}

# Prints the text of the node whose resource-id is $1 (or ends with /$1).
text_of() {
  python3 - "$OUT/ui.xml" "$1" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(1)
for node in root.iter('node'):
    rid = node.attrib.get('resource-id', '')
    if rid == sys.argv[2] or rid.endswith('/' + sys.argv[2]):
        print(node.attrib.get('text', ''))
        sys.exit(0)
sys.exit(1)
PY
}

# Prints "x y" for the centre of the node whose resource-id is $1.
center_of() {
  python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(1)
for node in root.iter('node'):
    rid = node.attrib.get('resource-id', '')
    if rid == sys.argv[2] or rid.endswith('/' + sys.argv[2]):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.attrib.get('bounds', ''))
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            sys.exit(0)
sys.exit(1)
PY
}

# Waits up to $3 tries for the node $1 to show exactly $2.
wait_text() {
  local id="$1" expected="$2" tries="${3:-20}" got
  for _ in $(seq 1 "$tries"); do
    dump || { sleep 1; continue; }
    got="$(text_of "$id" || true)"
    [[ "$got" == "$expected" ]] && return 0
    sleep 1
  done
  echo "note: $id was '$got', expected '$expected'" >&2
  return 1
}

# Scrolls down until the node $1 is on screen and returns its centre.
scroll_to() {
  local id="$1" xy
  for _ in $(seq 1 6); do
    dump || { sleep 1; continue; }
    if xy="$(center_of "$id")"; then echo "$xy"; return 0; fi
    adb shell input swipe 225 380 225 120 300
    sleep 1
  done
  return 1
}

monitor_posted() {
  adb shell dumpsys notification --noredact | awk -v pkg="$PKG" '
    /NotificationRecord\(/ { keep = index($0, "pkg=" pkg) && index($0, "id=8710") }
    keep { found = 1 }
    END { exit(found ? 0 : 1) }'
}

# Codex: the demo phone data shows on the watch.
seed
open_app; sleep 5; open_app
check "codex title" "$(wait_text title ChatGPT 20 && echo 1 || echo 0)"
check "codex 5-hour value" "$(wait_text five_hour_value 62% 10 && echo 1 || echo 0)"
check "codex weekly value" "$(wait_text weekly_value 'Week 41%' 10 && echo 1 || echo 0)"
check "codex plan" "$(wait_text account_value 'Pro plan' 10 && echo 1 || echo 0)"
check "codex reset credits" "$(wait_text credits_value '2 reset credits' 10 && echo 1 || echo 0)"
adb exec-out screencap -p > "$OUT/01-codex.png"

# The monitor starts from the watch and posts its ongoing notification, then stops.
if xy="$(scroll_to toggle_monitor_button)"; then
  read -r x y <<< "$xy"
  adb shell input tap "$x" "$y"
  sleep 3
  check "monitor button says Stop monitor" "$(wait_text toggle_monitor_button 'Stop monitor' 10 && echo 1 || echo 0)"
  check "monitor notification posted" "$(monitor_posted && echo 1 || echo 0)"
  adb exec-out screencap -p > "$OUT/02-monitor-on.png"
  if xy="$(scroll_to toggle_monitor_button)"; then
    read -r x y <<< "$xy"
    adb shell input tap "$x" "$y"
    sleep 3
    check "monitor button says Start monitor" "$(wait_text toggle_monitor_button 'Start monitor' 10 && echo 1 || echo 0)"
    check "monitor notification removed" "$(monitor_posted && echo 0 || echo 1)"
  else
    check "monitor button reachable to stop" 0
  fi
else
  check "monitor button reachable" 0
fi

# Settings opens from the watch app.
if xy="$(scroll_to settings_button)"; then
  read -r x y <<< "$xy"
  adb shell input tap "$x" "$y"
  sleep 2
  check "Settings opens" "$(adb shell dumpsys window | grep -q 'mCurrentFocus=.*WearSettingsActivity' && echo 1 || echo 0)"
  adb exec-out screencap -p > "$OUT/03-settings.png"
  adb shell input keyevent KEYCODE_BACK
else
  check "Settings button reachable" 0
fi

# Each demo provider shows its own numbers.
seed claude_code; open_app
check "claude title" "$(wait_text title Claude 20 && echo 1 || echo 0)"
check "claude 5-hour value" "$(wait_text five_hour_value 29% 10 && echo 1 || echo 0)"
check "claude weekly value" "$(wait_text weekly_value 'Week 66%' 10 && echo 1 || echo 0)"
adb exec-out screencap -p > "$OUT/04-claude.png"

seed cursor; open_app
check "grok title" "$(wait_text title Grok 20 && echo 1 || echo 0)"
check "grok monthly value" "$(wait_text five_hour_value 73% 10 && echo 1 || echo 0)"
check "grok monthly label" "$(wait_text primary_label Monthly 10 && echo 1 || echo 0)"
adb exec-out screencap -p > "$OUT/05-grok.png"

seed copilot; open_app
check "copilot title" "$(wait_text title Copilot 20 && echo 1 || echo 0)"
check "copilot premium value" "$(wait_text five_hour_value 36% 10 && echo 1 || echo 0)"
adb exec-out screencap -p > "$OUT/06-copilot.png"

seed kimi; open_app
check "signed-out title" "$(wait_text title 'Kimi Code' 20 && echo 1 || echo 0)"
check "signed-out account" "$(wait_text account_value 'Sign in on phone' 10 && echo 1 || echo 0)"
check "signed-out value" "$(wait_text five_hour_value -- 10 && echo 1 || echo 0)"
adb exec-out screencap -p > "$OUT/07-signed-out.png"

adb logcat -d -b crash > "$OUT/logcat-crash.txt" || true
adb logcat -d > "$OUT/logcat.txt" || true
if [[ -s "$OUT/logcat-crash.txt" ]]; then
  echo "Crashes during the check run:"
  cat "$OUT/logcat-crash.txt"
  FAIL=1
fi
exit "$FAIL"
