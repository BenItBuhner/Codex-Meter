#!/usr/bin/env bash
# Back gestures on a real phone (Android 16, gesture navigation, predictive back), in each design:
#   Settings › Providers, then Add account on top, swiped back half way (shot) and all the way;
#   sign-in over Providers, swiped back the same way; What's new in 3.0, swiped back.
# After each back, Providers is scrolled to prove it still draws (the old freeze), and the activity in
# front is checked (What's new must close on a swipe, Add account must not be an activity of its own
# in Liquid Glass). Writes PNGs, a screen recording, checks.txt and logcat to the output directory.
set -euo pipefail
APK="${1:?phone APK required}"
OUT="${2:?output directory required}"
DESIGNS="${3:-liquid_glass one_ui_9 material_3_expressive}"
PKG=dev.bennett.codexmeter
mkdir -p "$OUT"
adb wait-for-device
until [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do sleep 2; done
adb shell settings put system screen_off_timeout 1800000 || true
adb shell settings put global hide_error_dialogs 1 || true
adb shell svc power stayon true || true
adb shell wm dismiss-keyguard || true
# gesture navigation: the back swipe from the screen edge, with Android 16's predictive back
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural || \
  adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural || true
adb shell settings put global enable_back_animation 1 || true
sleep 3
adb install -r "$APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
SIZE=$(adb shell wm size | tail -1 | grep -o '[0-9]*x[0-9]*'); W=${SIZE%x*}; H=${SIZE#*x}
echo "screen ${W}x${H}"
adb logcat -c || true
python3 -m pip install --quiet --user pillow >/dev/null 2>&1 || true
FAIL=0
check() { echo "$*" | tee -a "$OUT/checks.txt"; }
# A screen that is one flat colour has not drawn its first frame yet (a cold Liquid Glass start on the
# emulator's software GPU can take 10 s+). Swiping then shows the system's preview of an empty window
# (black) rather than the app's, so wait for content before a swipe; up to 30 s.
shot() {
  sleep "${2:-1.5}"
  local i
  for i in $(seq 1 30); do
    adb exec-out screencap -p > "$OUT/$1.png"
    python3 -c "import sys; from PIL import Image, ImageStat; sys.exit(0 if max(ImageStat.Stat(Image.open(sys.argv[1]).convert('L').resize((108, 240)).crop((0, 20, 108, 220))).stddev) > 4 else 1)" "$OUT/$1.png" && return
    sleep 1
  done
  echo "note: $1 still looked blank after 30 s"
}
# Each start carries its own data URI: an identical intent would only bring the app's task (whose
# root is this same demo intent) to the front without running it again.
demo() { adb shell am start -W -n "$PKG/.UsagePaceDemoActivity" -d "codexmeter-check://$(date +%s%N)" "$@" >/dev/null; }
front() { adb shell dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity" | grep -o "$PKG/[.A-Za-z0-9]*" || true; }

# A back swipe from the left edge, held half way for a screenshot of the predictive back preview.
back_swipe() {
  local name="$1" y=$((H / 2))
  # One shell for the whole drag: a separate `adb shell input` per event takes ~0.5-1 s on the CI
  # emulator, so the drag crawled and the system often didn't take it as a back gesture at all.
  adb shell "input motionevent DOWN 2 $y; for x in $((W / 20)) $((W / 10)) $((W / 6)) $((W / 4)) $((W / 3)); do input motionevent MOVE \$x $y; done"
  sleep 0.4
  adb exec-out screencap -p > "$OUT/$name-mid.png"
  adb shell "input motionevent MOVE $((W / 2)) $y; input motionevent UP $((W / 2)) $y"
}

moved() {
  python3 - "$1" "$2" <<'PY'
import sys
from PIL import Image, ImageChops
a, b = (Image.open(p).convert('L').resize((108, 240)) for p in sys.argv[1:3])
diff = ImageChops.difference(a, b).point(lambda v: 255 if v > 24 else 0)
share = sum(1 for v in diff.getdata() if v) / (108 * 240)
print(f"moved share {share:.2f}")
sys.exit(0 if share > 0.05 else 1)
PY
}

# The page in front still draws (the old freeze): a back swipe that is started and then taken back to
# the edge must move it. Providers is too short to scroll, so the swipe's own preview is the test.
alive() {
  local name="$1" y=$((H / 2)) try
  # The CI emulator's gesture recogniser sometimes ignores one edge drag (it happened on every branch,
  # One UI included, at a different step each run); a real freeze fails both tries.
  for try in 1 2; do
    adb exec-out screencap -p > "$OUT/$name-a.png"
    adb shell "input motionevent DOWN 2 $y; for x in $((W / 20)) $((W / 10)) $((W / 6)) $((W / 4)); do input motionevent MOVE \$x $y; done"
    # held mid-swipe: the software GPU can take seconds to present the preview's first frame
    for _ in 1 2 3 4 5 6 7 8; do
      sleep 0.5
      adb exec-out screencap -p > "$OUT/$name-b.png"
      moved "$OUT/$name-a.png" "$OUT/$name-b.png" >/dev/null && break
    done
    adb shell "for x in $((W / 10)) $((W / 40)) 2; do input motionevent MOVE \$x $y; done; input motionevent UP 2 $y"; sleep 1.5
    if moved "$OUT/$name-a.png" "$OUT/$name-b.png"
    then check "PASS $name: the page under it still moves (try $try)"; return; fi
    sleep 1
  done
  check "FAIL $name: the page did not move on two tries (frozen?)"; FAIL=1
}

# A mid-swipe frame that is almost all black is the "background turns black" bug. With "info" the
# result is only reported (sign-in is a second activity: the system draws that preview).
not_black() {
  local f="$OUT/$1-mid.png" soft="${2:-}"
  if python3 - "$f" <<'PY'
import sys
from PIL import Image
# the page underneath shows in the strip the shrinking page uncovers at the left, below the status bar
im = Image.open(sys.argv[1]).convert('L')
w, h = im.size
strip = im.crop((0, int(h * 0.08), int(w * 0.04), int(h * 0.92))).resize((8, 200))
px = list(strip.getdata())
dark = sum(1 for v in px if v < 8) / len(px)
print(f"black share behind {dark:.2f}")
sys.exit(1 if dark > 0.5 else 0)
PY
  then check "PASS $1: predictive back preview is not black"
  elif [[ -n "$soft" ]]; then check "NOTE $1: predictive back preview is black"
  else check "FAIL $1: predictive back preview is black"; FAIL=1; fi
}

adb shell screenrecord --time-limit 170 /sdcard/back.mp4 & REC=$!
for design in $DESIGNS; do
  for theme in light; do
    tag="$design"
    check "== $tag"
    adb shell am force-stop "$PKG"
    demo --es design "$design" --es theme "$theme" --ez demo_providers true; sleep 5
    demo --es top_activity ProvidersActivity; shot "$tag-01-providers" 3
    demo --es top_activity AddAccountActivity; shot "$tag-02-add-account" 3
    f=$(front); check "front with Add account: $f"
    if [[ "$design" == liquid_glass && "$f" == *AddAccountActivity* ]]; then
      check "FAIL $tag: Add account opened as its own activity"; FAIL=1
    fi
    back_swipe "$tag-03-add-account-back"; shot "$tag-04-after-add-account-back" 2
    not_black "$tag-03-add-account-back"
    f=$(front); check "front after back: $f"
    [[ "$f" == *AddAccountActivity* ]] && { check "FAIL $tag: still on Add account after back"; FAIL=1; }
    alive "$tag-05-providers-after-add-account"

    demo --es top_activity signin:openrouter; shot "$tag-06-signin" 3
    back_swipe "$tag-07-signin-back"; shot "$tag-08-after-signin-back" 2
    not_black "$tag-07-signin-back"
    f=$(front); check "front after sign-in back: $f"
    [[ "$f" == *SignInActivity* ]] && { check "FAIL $tag: still on sign-in after back"; FAIL=1; }
    alive "$tag-09-providers-after-signin"
    # Providers itself, swiped back to Settings: the preview shows Settings, never a black page
    back_swipe "$tag-09c-providers-back"; shot "$tag-09d-after-providers-back" 2
    not_black "$tag-09c-providers-back"

    demo --es top_activity WhatsNewActivity; shot "$tag-10-whats-new" 3
    back_swipe "$tag-11-whats-new-back"; shot "$tag-12-after-whats-new-back" 2
    not_black "$tag-11-whats-new-back"
    f=$(front); check "front after What's new back: $f"
    [[ "$f" == *WhatsNewActivity* ]] && { check "FAIL $tag: What's new did not close on a back swipe"; FAIL=1; }
  done
done
kill -INT $REC 2>/dev/null || true; sleep 3
adb pull /sdcard/back.mp4 "$OUT/back.mp4" >/dev/null || true
adb logcat -d > "$OUT/logcat.txt" || true
if grep -E "FATAL EXCEPTION|Glassé stopped" "$OUT/logcat.txt"; then check "FAIL crash in logcat"; FAIL=1; fi
cat "$OUT/checks.txt"
exit $FAIL
