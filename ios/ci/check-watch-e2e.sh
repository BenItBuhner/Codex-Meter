#!/usr/bin/env bash
# End-to-end checks on the Apple Watch simulator: the watch app shows the demo usage for each
# provider, says when a provider is signed out, and opens the complication gallery. Reads the
# text on each screen with Vision (ocr.swift) and fails if an expected line is missing. Writes
# screenshots, OCR text and checks.txt to the output directory.
set -euo pipefail

OUT="${1:?output directory required}"
DERIVED_DATA="${2:-DerivedDataWatch}"
HERE="$(cd "$(dirname "$0")" && pwd)"
BUNDLE_ID="com.bukovinafilip.CodexMeter.watchkitapp"
mkdir -p "$OUT"

pick_watch() {
  xcrun simctl list devices available -j | python3 -c '
import json, sys
data = json.load(sys.stdin)
best = None
for runtime, devices in data.get("devices", {}).items():
    if "watchOS" not in runtime:
        continue
    for device in devices:
        if not device.get("isAvailable"):
            continue
        name = device.get("name", "")
        score = ("Ultra" in name, "46mm" in name or "49mm" in name, runtime)
        if best is None or score > best[0]:
            best = (score, device["udid"], name)
if best:
    print(best[1] + "|" + best[2])
'
}

WATCH="$(pick_watch || true)"
if [[ -z "$WATCH" ]]; then
  echo "No watch simulator found; downloading the watchOS platform"
  xcodebuild -downloadPlatform watchOS
  RUNTIME="$(xcrun simctl list runtimes -j | python3 -c '
import json, sys
runtimes = [r for r in json.load(sys.stdin)["runtimes"] if r.get("platform") == "watchOS" and r.get("isAvailable")]
print(runtimes[-1]["identifier"] if runtimes else "")
')"
  DEVICE_TYPE="$(xcrun simctl list devicetypes -j | python3 -c '
import json, sys
types = [t for t in json.load(sys.stdin)["devicetypes"] if "Apple Watch" in t["name"]]
print(types[-1]["identifier"] if types else "")
')"
  xcrun simctl create "CI Watch" "$DEVICE_TYPE" "$RUNTIME" >/dev/null
  WATCH="$(pick_watch)"
fi
UDID="${WATCH%%|*}"
NAME="${WATCH#*|}"
echo "Using watch simulator: $NAME ($UDID)"

APP="$(find "$DERIVED_DATA/Build/Products" -maxdepth 2 -name CodexMeterWatch.app -path '*watchsimulator*' 2>/dev/null | head -n 1 || true)"
if [[ ! -d "$APP" ]]; then
  xcodebuild -project CodexMeter.xcodeproj -scheme CodexMeterWatch \
    -destination "platform=watchOS Simulator,id=$UDID" \
    -derivedDataPath "$DERIVED_DATA" \
    CODE_SIGN_IDENTITY=- CODE_SIGN_STYLE=Manual DEVELOPMENT_TEAM= \
    build
  APP="$(find "$DERIVED_DATA/Build/Products" -maxdepth 2 -name CodexMeterWatch.app -path '*watchsimulator*' | head -n 1)"
fi
test -d "$APP"

xcrun simctl boot "$UDID" >/dev/null 2>&1 || true
xcrun simctl bootstatus "$UDID" -b
xcrun simctl status_bar "$UDID" override --time "9:41" >/dev/null 2>&1 || true
xcrun simctl install "$UDID" "$APP"

FAIL=0
check() {
  local name="$1" ok="$2"
  if [[ "$ok" == 1 ]]; then echo "PASS $name" | tee -a "$OUT/checks.txt"
  else echo "FAIL $name" | tee -a "$OUT/checks.txt"; FAIL=1; fi
}

# Launches the watch app with the given arguments, screenshots it and OCRs the screenshot.
screen() {
  local name="$1"; shift
  xcrun simctl terminate "$UDID" "$BUNDLE_ID" >/dev/null 2>&1 || true
  xcrun simctl launch "$UDID" "$BUNDLE_ID" "$@" >/dev/null
  sleep 6
  xcrun simctl io "$UDID" screenshot "$OUT/$name.png" >/dev/null
  swift "$HERE/ocr.swift" "$OUT/$name.png" > "$OUT/$name.txt"
}

# True when the OCR text of screen $1 contains $2.
shows() {
  local name="$1" expected="$2"
  grep -qiF -- "$expected" "$OUT/$name.txt"
}

screen 01-codex -watch-demo -watch-provider codex
check "codex shows ChatGPT" "$(shows 01-codex ChatGPT && echo 1 || echo 0)"
check "codex shows 62%" "$(shows 01-codex '62%' && echo 1 || echo 0)"
check "codex shows weekly 41%" "$(shows 01-codex '41%' && echo 1 || echo 0)"

screen 02-claude -watch-demo -watch-provider claude_code
check "claude shows Claude" "$(shows 02-claude Claude && echo 1 || echo 0)"
check "claude shows 29%" "$(shows 02-claude '29%' && echo 1 || echo 0)"
check "claude shows weekly 66%" "$(shows 02-claude '66%' && echo 1 || echo 0)"
check "claude shows Opus 54%" "$(shows 02-claude '54%' && echo 1 || echo 0)"

screen 03-grok -watch-demo -watch-provider cursor
check "grok shows Grok" "$(shows 03-grok Grok && echo 1 || echo 0)"
check "grok shows monthly 73%" "$(shows 03-grok '73%' && echo 1 || echo 0)"
check "grok shows Monthly" "$(shows 03-grok Monthly && echo 1 || echo 0)"

screen 04-copilot -watch-demo -watch-provider copilot
check "copilot shows Copilot" "$(shows 04-copilot Copilot && echo 1 || echo 0)"
check "copilot shows 36%" "$(shows 04-copilot '36%' && echo 1 || echo 0)"

screen 05-signed-out -watch-demo -watch-provider kimi
check "signed-out shows Kimi Code" "$(shows 05-signed-out 'Kimi Code' && echo 1 || echo 0)"
check "signed-out says Not connected" "$(shows 05-signed-out 'Not connected' && echo 1 || echo 0)"

screen 06-complications -watch-demo -watch-provider codex -watch-complications
check "complications gallery opens" "$(shows 06-complications Complications && echo 1 || echo 0)"
check "complications show 62%" "$(shows 06-complications '62%' && echo 1 || echo 0)"

xcrun simctl terminate "$UDID" "$BUNDLE_ID" >/dev/null 2>&1 || true
exit "$FAIL"
