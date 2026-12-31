#!/usr/bin/env bash
# Installs the debug phone app on a running emulator, seeds demo usage for three providers
# (UsagePaceDemoActivity) and saves screenshots plus a screen recording of one design in light
# and dark: dashboard, scrolled, pull to refresh (checked in the log), another provider tab, Settings, Appearance and
# widget settings.
#
#   android/ci/record-design-gallery.sh <debug APK> <output dir> [design] [scenes]
#
# design: liquid_glass (default), material_3_expressive, one_ui_9, one_ui_9_5 or classic. scenes: all (default),
# new_models for only the New models card (with a relevant model, then with only irrelevant ones),
# the Notifications toggle and the Refresh note, pinned for Pinned and Burn all on Priority, priority for only the Priority tab (top to bottom,
# then a provider tab and back), perf for the Liquid Glass navigation pass, wide for foldable and
# tablet screen sizes (the emulator's display resized), phones for a large and a compact phone plus
# those sizes, or duo for Liquid Glass's Duo layout on a
# Galaxy Z Fold 8's inner screen, next to the standard layout, and on the phone with Duo set to Always,
# motion (Material 3 Expressive animation clips at normal and 5x slow speed),
# or expressive for Material 3 Expressive's Edit mode, drag handles and page motion (use with that design),
# or opencode_free for only OpenCode's dashboard with only the free limit in light and dark, or accounts for the account
# switcher and a provider's Accounts page (two Claude Code accounts), or pooling for the "All"
# account view, the pooled ChatGPT and Grok pages and the widgets' Account row.
set -euo pipefail

APK="${1:?debug APK required}"
OUT="${2:?gallery directory required}"
DESIGN="${3:-liquid_glass}"
SCENES="${4:-all}"
PKG=dev.bennett.codexmeter
DEMO="$PKG/.UsagePaceDemoActivity"
mkdir -p "$OUT"

adb wait-for-device
until [[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do sleep 2; done
adb shell settings put system screen_off_timeout 1800000 || true
# A slow emulator's launcher sometimes hits an ANR, and its dialog covers every later shot.
adb shell settings put global hide_error_dialogs 1 || true
adb shell svc power stayon true || true
adb shell settings put global window_animation_scale 1 || true
adb shell settings put global transition_animation_scale 1 || true
adb shell settings put global animator_duration_scale 1 || true
adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural || true
adb install -r "$APK"
# Keep the device log next to the pictures, so a crash (app or emulator) can be traced.
adb logcat -c || true
adb logcat -v time > "$OUT/logcat.txt" 2>/dev/null &
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true

shot() {
  sleep "${2:-3}"
  [[ "${2:-3}" =~ ^0 ]] || dismiss_anr  # quick shots are timed
  adb exec-out screencap -p > "$OUT/$1.png"
  echo "Saved $1.png"
}

# Taps at fractions ($1, $2) of the screen.
at() {
  adb shell input tap "$(python3 -c "print(round($1 * $W))")" "$(python3 -c "print(round($2 * $H))")"
}

demo() {
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$DEMO" --es design "$DESIGN" --es theme "$THEME" \
    --ez demo_providers true "$@" >/dev/null
}

# Center of the first view whose class, content description or text matches $1.
center_of() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 || true
  adb exec-out cat /sdcard/ui.xml | python3 -c '
import re, sys
want = sys.argv[1]
xml = sys.stdin.read()
for node in re.findall(r"<node [^>]*>", xml):
    cls = re.search(r"class=\"([^\"]*)\"", node).group(1)
    desc = re.search(r"content-desc=\"([^\"]*)\"", node).group(1)
    text = re.search(r" text=\"([^\"]*)\"", node)
    if want in (cls, desc, text.group(1) if text else None):
        x1, y1, x2, y2 = map(int, re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", node).groups())
        print((x1 + x2) // 2, (y1 + y2) // 2, x1, x2)
        break
' "$1"
}

# Some emulator images ignore hide_error_dialogs: when "<app> isn't responding" covers the
# screen (usually the launcher), answer Wait so it stops hiding the app.
dismiss_anr() {
  local x y
  for _ in 1 2 3; do
    read -r x y _ _ <<<"$(center_of "Wait")"
    [[ -n "${x:-}" ]] || return 0
    echo "dismissed an isn't-responding dialog"
    adb shell input tap "$x" "$y"
    sleep 1
  done
}

tap_desc() {
  dismiss_anr
  read -r x y _ _ <<<"$(center_of "$1")"
  [[ -n "${x:-}" ]] || { echo "no view for $1" >&2; return 1; }
  adb shell input tap "$x" "$y"
}

# Taps tab $1 (0-based) of $2 tabs on the glass tab bar ("Providers": one view, so by position).
tap_tab() {
  read -r _ y x1 x2 <<<"$(center_of "Providers")"
  [[ -n "${y:-}" ]] || { echo "no tab bar" >&2; return 1; }
  local w=$(( (x2 - x1) / $2 ))
  adb shell input tap $(( x1 + w * $1 + w / 2 )) "$y"
}

# Pulls the dashboard down with a held finger (shots mid-pull and after letting go) and checks the
# app logged a refresh. Prints PULL-TO-REFRESH OK or FAILED with the shot name.
pull_refresh() {
  local x=$((W / 2)) y0=$((H / 3)) n0 n1
  n0="$(adb logcat -d -s CodexGlass:I | grep -c 'pull to refresh' || true)"
  adb shell input motionevent DOWN "$x" "$y0"
  for k in 1 2 3 4 5 6 7 8 9 10; do adb shell input motionevent MOVE "$x" $((y0 + H * k / 40)); done
  shot "$1-pulling" 0
  adb shell input motionevent UP "$x" $((y0 + H / 4))
  shot "$1-released" 0.6
  sleep 2
  n1="$(adb logcat -d -s CodexGlass:I | grep -c 'pull to refresh' || true)"
  if (( n1 > n0 )); then echo "PULL-TO-REFRESH OK: $1"; else echo "PULL-TO-REFRESH FAILED: $1"; fi
}

# Dashboard tabs: taps Edit (top right), shoots the handles, then touches and holds the first tab and drags
# it down two rows. Prints REORDER OK or FAILED from the app's log.
reorder_tabs() {
  local d n0 n1 x y
  d="$(adb shell wm density | grep -oE '[0-9]+' | tail -1)"
  n0="$(adb logcat -d -s CodexGlass:I | grep -c 'reorder tabs' || true)"
  adb shell input tap $(( W - 50 * d / 160 )) $(( 56 * d / 160 ))
  shot "$1-editing" 1.5
  adb shell input tap $(( W - 50 * d / 160 )) $(( 56 * d / 160 ))
  sleep 1
  x=$(( 150 * d / 160 )); y=$(( 245 * d / 160 ))
  adb shell input motionevent DOWN "$x" "$y"
  sleep 0.8
  for k in 1 2 3 4 5 6 7 8 9 10 11 12; do adb shell input motionevent MOVE "$x" $(( y + 160 * d / 160 * k / 12 )); done
  shot "$1-dragging" 0
  adb shell input motionevent UP "$x" $(( y + 160 * d / 160 ))
  shot "$1-dropped" 1.5
  n1="$(adb logcat -d -s CodexGlass:I | grep -c 'reorder tabs' || true)"
  if (( n1 > n0 )); then echo "REORDER OK: $1"; else echo "REORDER FAILED: $1"; fi
}

size="$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1)"
W="${size%x*}"; H="${size#*x}"

# The Priority view's New models card and its two settings. Seeded catalog records only; the
# app's own catalog check waits 30 minutes after the seeded success, so nothing is fetched.
new_models_scenes() {
  for THEME in light dark; do
    demo --es demo_new_models relevant
    shot "$THEME-30-new-models" 6
    for k in 1 2 3; do
      adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 600
      shot "$THEME-30-new-models-scroll-$k" 2
    done
    demo --es demo_new_models irrelevant
    shot "$THEME-31-irrelevant-hidden" 6
    for k in 1 2 3; do
      adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 600
      shot "$THEME-31-irrelevant-hidden-scroll-$k" 2
    done
    demo --ez demo_notifications_on true
    sleep 3
    demo --ez demo_notifications_on true --es open_settings_page notifications
    shot "$THEME-32-notifications" 5
    adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 600
    shot "$THEME-32-notifications-scrolled" 2
    demo --es open_settings_page refresh_usage
    shot "$THEME-33-refresh" 5
    for k in 1 2; do
      adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 600
      shot "$THEME-33-refresh-scrolled-$k" 2
    done
  done
}

# The Priority tab, first in the bar: its page top to bottom, a provider tab, and back.
priority_scenes() {
  for THEME in light dark; do
    # Claude Code's 5-hour and Grok Build's monthly limits are used up: not under Limits to watch,
    # but listed under Used up with when each resets.
    demo --ez open_priority true --es demo_new_models relevant --ez demo_cursor_used_up true \
      --ez demo_claude_used_up true
    shot "$THEME-40-priority" 6
    # The always-on "usage is back" notification, in the shade.
    demo --ez open_priority true --ez demo_refill_notification true
    sleep 4
    adb shell dumpsys notification --noredact 2>/dev/null | grep -A3 'usage_back' \
      > "$OUT/$THEME-44-usage-back-notification.txt" || true
    # Pull the shade down from the top edge (the statusbar command alone does nothing on some images).
    adb shell input swipe $((W / 2)) 2 $((W / 2)) $((H * 3 / 4)) 500
    sleep 1
    adb shell input swipe $((W / 2)) 2 $((W / 2)) $((H * 3 / 4)) 500
    shot "$THEME-44-usage-back-notification" 3
    adb shell cmd statusbar collapse || true
    adb shell input keyevent KEYCODE_BACK || true
    demo --ez open_priority true --es demo_new_models relevant --ez demo_cursor_used_up true \
      --ez demo_claude_used_up true
    sleep 4
    for k in 1 2 3 4; do
      adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 600
      shot "$THEME-40-priority-scroll-$k" 2
    done
    # Liquid Glass's bar is one view, tapped by position; the other designs reopen on Codex.
    if tap_tab 1 4; then
      shot "$THEME-41-provider-without-priority-card" 4
      { tap_tab 0 4 && shot "$THEME-42-priority-again" 4; } || true
    else
      demo
      shot "$THEME-41-provider-without-priority-card" 6
    fi
    demo --es open_provider claude_code
    shot "$THEME-43-claude-code" 6
    adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 600
    shot "$THEME-43-claude-code-scrolled" 2
  done
}

# Taps the view with text or description $1, scrolling down up to three times to find it.
tap_scroll() {
  local k
  for k in 0 1 2 3; do
    if tap_desc "$1" 2>/dev/null; then return 0; fi
    adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 400
    sleep 1
  done
  echo "no view for $1" >&2
  return 1
}

# Main-thread stalls logged by the debug build's MainThreadWatch since the last call, as
# "<count> stalls, <total> ms, worst <ms> ms".
stall_report() {
  adb logcat -d -v raw -s GlassBuild:I GlassNavigation:I > "$OUT/builds-$1.txt"
  adb logcat -d -s MainThreadWatch:W > "$OUT/stalls-$1.txt" || true
  python3 - "$OUT/stalls-$1.txt" "$1" <<'PY' | tee -a "$OUT/perf-summary.txt"
import re, sys
text = open(sys.argv[1], errors="replace").read()
stalls = [int(m) for m in re.findall(r"stall (\d+)ms", text)]
print(f"{sys.argv[2]}: {len(stalls)} stalls, {sum(stalls)} ms, worst {max(stalls) if stalls else 0} ms")
PY
  adb logcat -c || true
}

# Glass uses a single surface. Verify navigation in the app instead of timing the launcher
# when a menu or row moves. Each stall_report clears the preceding navigation events.
glass_event() {
  local end=$((SECONDS + 12)) events
  while (( SECONDS < end )); do
    events="$(adb logcat -d -v raw -s GlassNavigation:I | tr -d '\r')"
    if grep -Fxq "$1" <<< "$events"; then return 0; fi
    sleep 0.2
  done
  echo "Expected $1, saw $events" >&2
  shot perf-unexpected-screen 0
  return 1
}

# Liquid Glass navigation pass for main-thread stalls: the tabs, Settings and each of its pages and back, the
# dashboard tabs, back home, and the update screen from the dashboard banner. Recorded on video, with each step's
# main-thread stalls (MainThreadWatch, debug builds) in perf-summary.txt. (gfxinfo sees no frames:
# Glassé draws through Skia.)
perf_scenes() {
  THEME=light
  demo
  sleep 8
  # A boot-time launcher ANR can cover the dashboard even with hide_error_dialogs.
  # Only dismiss that specific system prompt, never a Codex Meter ANR.
  local x y focus end=$((SECONDS + 15))
  focus="$(adb shell dumpsys window | grep -F 'mCurrentFocus=' || true)"
  if [[ "$focus" == *nexuslauncher* || "$focus" == *"Pixel Launcher"* ]]; then
    read -r x y _ _ <<<"$(center_of "Wait")"
    [[ -n "$x" ]] || return 1
    adb shell input tap "$x" "$y"
  fi
  until adb shell dumpsys window | grep -F 'mCurrentFocus=' | grep -F "$PKG/" | grep -F MainActivity; do
    if (( SECONDS >= end )); then
      echo "Dashboard did not gain focus: $focus" >&2
      shot perf-unexpected-screen 0
      return 1
    fi
    sleep 0.25
  done
  adb logcat -c || true
  adb shell screenrecord --time-limit 180 /sdcard/perf.mp4 &
  local rec=$!
  sleep 2
  # Glassé draws the whole screen on one surface, so nothing is in the accessibility tree:
  # every tap is by position, as fractions of the screen (measured on a 1080x2400 phone), and
  # every step leaves a shot so the pass shows where it went.
  local k row
  for k in 0.39 0.61 0.84 0.16 0.39; do
    at "$k" 0.922; sleep 2.5
  done
  glass_event "tab claude_code"
  glass_event "tab cursor"
  glass_event "tab priority"
  glass_event "tab codex"
  shot perf-01-tabs 0
  stall_report tabs
  at 0.906 0.091; sleep 1
  at 0.52 0.205
  glass_event "menu settings"
  sleep 2
  shot perf-02-settings 0
  stall_report open-settings
  # Navigate within the running singleTask activity. Row positions depend on the account
  # and visible providers. The same push and Back transitions run for every destination.
  for row in "Account:x:cloud" "Providers:x:tabs" "Notifications:notifications" \
      "Lock-screen-widgets:x:lock_widgets" "Refresh-and-dashboard:refresh_usage" \
      "Appearance:appearance" "Updates:updates" "Privacy:privacy" "About:x:about"; do
    adb shell am start -W -n "$PKG/.MainActivity" --es glass_settings_page "${row#*:}" >/dev/null
    glass_event "page ${row#*:}"
    sleep 2
    shot "perf-03-${row%%:*}" 0
    adb shell input keyevent KEYCODE_BACK
    glass_event "page root"
    sleep 2
    stall_report "page-${row%%:*}"
  done
  for k in 1 2; do adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 400; sleep 1; done
  shot perf-04-settings-bottom 0
  adb shell input keyevent KEYCODE_BACK; sleep 3
  shot perf-06-back-home 0
  stall_report back-home
  for k in 0.61 0.84 0.16 0.39; do
    at "$k" 0.922; sleep 2.5
  done
  glass_event "tab claude_code"
  glass_event "tab cursor"
  glass_event "tab priority"
  glass_event "tab codex"
  stall_report warm-tabs
  adb shell am start -W -n "$PKG/.MainActivity" --es glass_settings_page x:update >/dev/null
  glass_event "page x:update"
  sleep 3
  shot perf-07-update 0
  adb shell input keyevent KEYCODE_BACK; sleep 3
  shot perf-08-home-again 0
  stall_report update
  kill -INT "$rec" 2>/dev/null || true
  sleep 2
  adb pull /sdcard/perf.mp4 "$OUT/perf-light.mp4" >/dev/null && echo "Saved perf-light.mp4"
}

# Foldable and tablet sizes on the same emulator (wm size / density): the dashboard, scrolled, pulled to
# refresh, Settings and a Settings page, and the widget settings with its glass preview, in light and dark,
# with each size's main-thread stalls in perf-summary.txt and one recording per size.
wide_scenes() {
  local spec name px dpi
  for spec in ${SIZE_SPECS:-"foldable:1856x2160:420" "tablet-portrait:1600x2560:320" "tablet-landscape:2560x1600:320"}; do
    IFS=: read -r name px dpi <<<"$spec"
    adb shell wm size "$px"
    adb shell wm density "$dpi"
    sleep 3
    W="${px%x*}"; H="${px#*x}"
    for THEME in light dark; do
      demo
      sleep 6
      adb logcat -c || true
      if [[ "$THEME" == light ]]; then
        adb shell screenrecord --time-limit 60 "/sdcard/wide-$name.mp4" &
        WREC=$!
        sleep 2
      fi
      shot "wide-$name-$THEME-01-dashboard" 1
      adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 600
      shot "wide-$name-$THEME-02-scrolled" 2
      for _ in 1 2; do adb shell input swipe $((W / 2)) $((H / 3)) $((W / 2)) $((H * 4 / 5)) 300; sleep 1; done
      pull_refresh "wide-$name-$THEME-03-pull"
      stall_report "wide-$name-$THEME-dashboard"
      demo --ez resume_live_settings true
      shot "wide-$name-$THEME-04-settings" 5
      adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 500
      shot "wide-$name-$THEME-05-settings-scrolled" 2
      demo --es open_settings_page appearance
      shot "wide-$name-$THEME-06-appearance" 5
      demo --es open_widget_metric five_hour
      shot "wide-$name-$THEME-07-widget-settings" 6
      stall_report "wide-$name-$THEME-settings"
      if [[ "$THEME" == light ]]; then
        kill -INT "$WREC" 2>/dev/null || true
        sleep 2
        adb pull "/sdcard/wide-$name.mp4" "$OUT/wide-$name.mp4" >/dev/null && echo "Saved wide-$name.mp4"
      fi
    done
  done
  adb shell wm size reset
  adb shell wm density reset
  sleep 3
  size="$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1)"
  W="${size%x*}"; H="${size#*x}"
}

# Taps and drags on the Duo rail's tabs (the right-edge column), in dp from the bottom-right corner:
# the last tab's center sits 62 dp above the bottom edge (24 dp gesture bar, 8 dp gap, 4 dp padding,
# half a 52 dp tab). Records the lens sliding to a tapped tab, a slow drag across every tab and back,
# and a pull past the end that rubber-bands.
rail_motion() {
  local d="$1" name="$2" x y0 tab
  x=$((W - 42 * d / 160)); y0=$((H - 62 * d / 160)); tab=$((52 * d / 160))
  adb shell screenrecord --time-limit 40 "/sdcard/$name.mp4" &
  local rec=$!
  sleep 2
  adb shell input tap "$x" $((y0 - 2 * tab))
  sleep 2
  adb shell input tap "$x" "$y0"
  sleep 2
  adb shell input swipe "$x" "$y0" "$x" $((y0 - 3 * tab)) 1500
  sleep 2
  adb shell input swipe "$x" $((y0 - 3 * tab)) "$x" "$y0" 1500
  sleep 2
  adb shell input swipe "$x" "$y0" "$x" $((y0 + 2 * tab)) 600
  sleep 3
  # stop screenrecord on the device so it finishes the file (killing the local adb cuts it short)
  adb shell pkill -INT screenrecord || true
  wait "$rec" 2>/dev/null || true
  sleep 2
  adb pull "/sdcard/$name.mp4" "$OUT/$name.mp4" >/dev/null && echo "Saved $name.mp4"
}

# Settings opened from the dashboard, then closed with the system back gesture from the left edge,
# recorded: the page slides while the Duo column stays put, Back turns back into the gear, Edit
# splits out of it and the tabs slide back up. Once slowly with a pause, once quickly.
swipe_back() {
  local name="$1"
  demo --es duo_layout "$2"
  sleep 6
  adb shell screenrecord --time-limit 40 "/sdcard/$name.mp4" &
  local rec=$!
  sleep 2
  local x d
  for x in 1 2; do
    # the rail's Settings gear: the second of the dashboard's 44 dp circles (10 dp apart), about 27% down
    d="$(adb shell wm density | grep -oE '[0-9]+' | tail -1)"
    adb shell input tap $((W - 42 * d / 160)) $((H * 27 / 100 + (22 + 54) * d / 160))
    sleep 3
    if [[ "$x" == 1 ]]; then
      adb shell input swipe 2 $((H / 2)) $((W * 45 / 100)) $((H / 2)) 1400
    else
      adb shell input swipe 2 $((H / 2)) $((W * 30 / 100)) $((H / 2)) 250
    fi
    sleep 3
  done
  adb shell pkill -INT screenrecord || true
  wait "$rec" 2>/dev/null || true
  sleep 2
  adb pull "/sdcard/$name.mp4" "$OUT/$name.mp4" >/dev/null && echo "Saved $name.mp4"
}

# Liquid Glass's Duo layout on a Galaxy Z Fold 8's unfolded inner screen (2448 x 1848 at 420 dpi,
# about 933 x 704 dp; not the Fold 8 Ultra's 2504 x 2256): the dashboard, scrolled, the rail's
# Settings and Back, another provider, Settings and Appearance (where the Duo choice is), in light and
# dark, with Duo on (Wide screens) and then off for comparison, plus a recording of the rail's tabs
# moving. Then the phone (the emulator's own screen) with Duo set to Always, like the folded cover
# screen: the same shots and a rail recording.
duo_scenes() {
  local layout mode d
  adb shell wm size 2448x1848
  adb shell wm density 420
  sleep 3
  W=2448; H=1848; d=420
  for layout in duo standard; do
    [[ "$layout" == duo ]] && mode=wide || mode=off
    for THEME in light dark; do
      demo --es duo_layout "$mode"
      # the first start after the resize draws late
      sleep 6
      [[ "$layout" == duo && "$THEME" == light ]] && sleep 6
      shot "fold8-$layout-$THEME-01-dashboard" 1
      adb shell input swipe $((W / 3)) $((H * 3 / 4)) $((W / 3)) $((H / 4)) 600
      shot "fold8-$layout-$THEME-02-scrolled" 2
      adb shell input swipe $((W / 3)) $((H / 4)) $((W / 3)) $((H * 3 / 4)) 600
      sleep 1
      if [[ "$layout" == duo && "$THEME" == light ]]; then
        rail_motion "$d" fold8-duo-rail-light
        swipe_back fold8-duo-swipe-back-light wide
        demo --es duo_layout "$mode"
        sleep 5
        # the rail's buttons start about 27% down the screen, 44 dp circles 10 dp apart: Edit, Settings;
        # in Settings, Back is the first
        adb shell input tap $((W - 42 * d / 160)) $((H * 27 / 100 + (22 + 54) * d / 160))
        shot "fold8-$layout-$THEME-02b-settings-from-rail" 4
        adb shell input tap $((W - 42 * d / 160)) $((H * 27 / 100 + 22 * d / 160))
        shot "fold8-$layout-$THEME-02c-back-from-rail" 3
      fi
      demo --es duo_layout "$mode" --es open_provider claude_code
      shot "fold8-$layout-$THEME-03-claude" 6
      demo --es duo_layout "$mode" --ez resume_live_settings true
      shot "fold8-$layout-$THEME-04-settings" 5
      demo --es duo_layout "$mode" --es open_settings_page appearance
      shot "fold8-$layout-$THEME-05-appearance" 5
      adb shell input swipe $((W / 3)) $((H * 3 / 4)) $((W / 3)) $((H / 4)) 500
      shot "fold8-$layout-$THEME-06-appearance-scrolled" 2
    done
  done
  adb shell wm size reset
  adb shell wm density reset
  sleep 3
  size="$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1)"
  W="${size%x*}"; H="${size#*x}"
  d="$(adb shell wm density | grep -oE '[0-9]+' | tail -1)"
  for THEME in light dark; do
    demo --es duo_layout always
    sleep 6
    shot "phone-duo-$THEME-01-dashboard" 1
    adb shell input swipe $((W / 3)) $((H * 3 / 4)) $((W / 3)) $((H / 4)) 600
    shot "phone-duo-$THEME-02-scrolled" 2
    adb shell input swipe $((W / 3)) $((H / 4)) $((W / 3)) $((H * 3 / 4)) 600
    sleep 1
    if [[ "$THEME" == light ]]; then
      rail_motion "$d" phone-duo-rail-light
    else
      swipe_back phone-duo-swipe-back-dark always
    fi
    demo --es duo_layout always --es open_provider claude_code
    shot "phone-duo-$THEME-03-claude" 6
    demo --es duo_layout always --es open_settings_page appearance
    shot "phone-duo-$THEME-04-appearance" 5
  done
  demo --es duo_layout wide
}

# Drags the first row with a drag handle ("Reorder") down two rows in Material 3 Expressive (shots
# while held and after letting go). Prints REORDER OK or FAILED from the app's log.
drag_first_handle() {
  local d n0 n1 x y
  d="$(adb shell wm density | grep -oE '[0-9]+' | tail -1)"
  dismiss_anr
  read -r x y _ _ <<<"$(center_of "Reorder")"
  [[ -n "${y:-}" ]] || { echo "REORDER FAILED: $1 (no handle)"; return 0; }
  n0="$(adb logcat -d -s CodexGlass:I | grep -c 'reorder rows' || true)"
  adb shell input motionevent DOWN "$x" "$y"
  sleep 0.4
  for k in 1 2 3 4 5 6 7 8 9 10 11 12; do adb shell input motionevent MOVE "$x" $(( y + 150 * d / 160 * k / 12 )); done
  shot "$1-dragging" 0
  adb shell input motionevent UP "$x" $(( y + 150 * d / 160 ))
  shot "$1-dropped" 1.5
  n1="$(adb logcat -d -s CodexGlass:I | grep -c 'reorder rows' || true)"
  if (( n1 > n0 )); then echo "REORDER OK: $1"; else echo "REORDER FAILED: $1"; fi
}

# Material 3 Expressive's own pass: Edit mode on a provider tab and on Priority (a card dragged by
# its handle, back and Done to leave), Providers with its switches and handles (a provider
# dragged), the Material widget's preview, and a recording of pages opening and closing along the shared axis.
expressive_scenes() {
  for THEME in light dark; do
    demo
    shot "$THEME-50-dashboard" 6
    if tap_desc "Edit"; then
      shot "$THEME-51-edit" 2
      drag_first_handle "$THEME-52-edit"
      adb shell input keyevent KEYCODE_BACK
      shot "$THEME-53-back-from-edit" 2
    else
      echo "no Edit button: $THEME"
    fi
    demo --ez open_priority true
    shot "$THEME-54-priority" 6
    if tap_desc "Edit"; then
      shot "$THEME-55-priority-edit" 2
      adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 500
      shot "$THEME-55-priority-edit-scrolled" 2
      tap_desc "Done" || true
      shot "$THEME-56-priority-done" 2
    fi
    demo --es open_activity ProvidersActivity
    shot "$THEME-57-providers" 5
    drag_first_handle "$THEME-58-providers"
    demo --es open_widget_metric five_hour
    shot "$THEME-59-widget-settings" 8
  done
  THEME=light
  demo
  sleep 5
  adb shell screenrecord --time-limit 45 /sdcard/motion.mp4 &
  local rec=$!
  sleep 2
  tap_desc "Settings" || true; sleep 2.5
  tap_desc "Appearance" || true; sleep 2.5
  adb shell input keyevent KEYCODE_BACK; sleep 2
  adb shell input keyevent KEYCODE_BACK; sleep 2
  tap_desc "Edit" || true; sleep 2
  tap_desc "Done" || true; sleep 2
  { tap_desc "Claude" || tap_desc "Grok"; } || true; sleep 2.5
  { tap_desc "ChatGPT" || true; } ; sleep 2.5
  adb shell pkill -INT screenrecord || true
  wait "$rec" 2>/dev/null || true
  sleep 2
  adb pull /sdcard/motion.mp4 "$OUT/motion-light.mp4" >/dev/null && echo "Saved motion-light.mp4"
}

# Material 3 Expressive's motion, one clip per animation so each can be watched on its own: the
# cards springing in on launch (with the meters filling), a tab switch, a tab held down (the press
# squish) then let go, and Edit mode with a drag. Each clip is recorded twice: at normal speed and
# with Android's animator duration scale at 5, so the springs are easy to follow even when the
# emulator drops frames.
motion_clip() {
  local name="$1"; shift
  adb shell screenrecord --bit-rate 12000000 --time-limit 30 "/sdcard/$name.mp4" &
  local rec=$!
  sleep 1
  "$@" || true
  sleep 1
  adb shell pkill -INT screenrecord || true
  wait "$rec" 2>/dev/null || true
  sleep 1
  adb pull "/sdcard/$name.mp4" "$OUT/$name.mp4" >/dev/null && echo "Saved $name.mp4"
}

motion_launch() { demo; sleep "$((2 * SLOW))"; }
motion_tabs() {
  { tap_desc "Claude" || tap_desc "Grok"; } || true; sleep "$((2 * SLOW))"
  tap_desc "ChatGPT" || true; sleep "$((2 * SLOW))"
}
motion_press() {
  local x y
  read -r x y _ _ <<<"$(center_of "Claude")"
  [[ -n "${x:-}" ]] || return 0
  adb shell input motionevent DOWN "$x" "$y"; sleep "$((1 * SLOW))"
  adb shell input motionevent UP "$x" "$y"; sleep "$((2 * SLOW))"
  tap_desc "ChatGPT" || true; sleep "$((1 * SLOW))"
}
motion_edit() {
  tap_desc "Edit" || return 0; sleep "$((1 * SLOW))"
  drag_first_handle "motion-drag"; sleep "$((1 * SLOW))"
  tap_desc "Done" || true; sleep "$((2 * SLOW))"
}

motion_scenes() {
  THEME=light
  for speed in 1 5; do
    SLOW=$(( speed == 1 ? 1 : 3 ))
    local tag; tag=$([[ $speed == 1 ]] && echo normal || echo slow)
    adb shell settings put global animator_duration_scale "$speed"
    adb shell settings put global transition_animation_scale "$speed"
    demo; sleep 6
    motion_clip "motion-$tag-1-launch" motion_launch
    motion_clip "motion-$tag-2-tabs" motion_tabs
    motion_clip "motion-$tag-3-press" motion_press
    motion_clip "motion-$tag-4-edit-drag" motion_edit
  done
  adb shell settings put global animator_duration_scale 1
  adb shell settings put global transition_animation_scale 1
}

# Several accounts per provider: Claude Code with a work (Max) and a personal (Pro) account. The
# dashboard with its account button, the switcher open, a switch to the personal account, the
# personal account's dashboard, and the provider's Accounts page in Settings; then a recording.
# One UI, Classic and Material 3 Expressive find the button and menu rows by name; Liquid Glass
# draws on one surface, so there they go by position (the bar's last button).
open_account_menu() {
  local d
  if [[ "$DESIGN" == liquid_glass ]]; then
    # the bar's last button (···) folds the accounts and Settings into one pull-down menu
    d="$(adb shell wm density | grep -oE '[0-9]+' | tail -1)"
    adb shell input tap $(( W - 38 * d / 160 )) $(( 84 * d / 160 ))
    return 0
  fi
  # the button reads "Accounts, All" while the pooled view is showing
  tap_desc "Accounts" 2>/dev/null || tap_desc "Accounts, All" 2>/dev/null || return 1
  wait_for "$1"
}

# Waits until a view named $1 is on screen (up to about 10 seconds). Liquid Glass has no views to find.
wait_for() {
  [[ -n "${1:-}" ]] || return 0
  local x
  for _ in 1 2 3 4 5 6 7 8 9 10; do
    read -r x _ _ _ <<<"$(center_of "$1")"
    [[ -n "${x:-}" ]] && return 0
    sleep 1
  done
  echo "no view for $1" >&2
  return 1
}

# Waits until no view named $1 is on screen.
wait_gone() {
  local x
  for _ in 1 2 3 4 5 6 7 8 9 10; do
    read -r x _ _ _ <<<"$(center_of "$1")"
    [[ -z "${x:-}" ]] && return 0
    sleep 1
  done
  echo "$1 is still on screen" >&2
  return 1
}

pick_personal_account() {
  if tap_desc "alex@personal.dev · Pro" 2>/dev/null; then return 0; fi
  local d
  d="$(adb shell wm density | grep -oE '[0-9]+' | tail -1)"
  # Liquid Glass's pull-down menu: the second row (the first is the checked work account)
  adb shell input tap $(( W - 150 * d / 160 )) $(( 155 * d / 160 ))
}

accounts_scenes() {
  for THEME in light dark; do
    demo --ez demo_accounts true --es open_provider claude_code
    shot "$THEME-60-accounts-dashboard" 6
    open_account_menu || true
    shot "$THEME-61-accounts-menu" 2
    pick_personal_account || true
    shot "$THEME-62-accounts-switched" 4
    demo --ez demo_accounts true --ez demo_accounts_personal true --es open_provider claude_code
    shot "$THEME-63-personal-dashboard" 6
    demo --ez demo_accounts true --es open_provider_accounts claude_code
    shot "$THEME-64-provider-accounts" 6
    # the switch from the provider's page: tap the personal account's row
    { tap_desc "alex@personal.dev" && shot "$THEME-65-provider-accounts-switched" 3; } || true
  done
  THEME=light
  demo --ez demo_accounts true --es open_provider claude_code
  sleep 5
  adb shell screenrecord --time-limit 40 /sdcard/accounts.mp4 &
  local rec=$!
  sleep 2
  open_account_menu || true; sleep 2.5
  pick_personal_account || true; sleep 3.5
  open_account_menu || true; sleep 2.5
  adb shell input keyevent KEYCODE_BACK; sleep 2
  adb shell pkill -INT screenrecord || true
  wait "$rec" 2>/dev/null || true
  sleep 2
  adb pull /sdcard/accounts.mp4 "$OUT/accounts-light.mp4" >/dev/null && echo "Saved accounts-light.mp4"
}

# Pooled accounts: ChatGPT with a personal Plus and a work Team account, and Grok with a Grok Build
# and a Grok account. The account menu with "All" first, the pooled page with each account's
# breakdown, the same for Grok, OpenCode with its free-limit card, and the Account row in the home
# and lock-screen widget settings.
close_account_menu() {
  adb shell input keyevent KEYCODE_BACK
  if [[ "$DESIGN" == liquid_glass ]]; then sleep 1; else wait_gone "All" || true; fi
}

pooling_scenes() {
  for THEME in light dark; do
    demo --ez demo_pooling true --es open_provider codex
    shot "$THEME-70-pooling-chatgpt" 6
    open_account_menu "All" || true
    shot "$THEME-71-pooling-chatgpt-menu" 2
    close_account_menu
    demo --ez demo_pooling true --es demo_view_all codex --es open_provider codex
    shot "$THEME-72-pooling-chatgpt-all" 6
    demo --ez demo_pooling true --es open_provider cursor
    sleep 5
    open_account_menu "All" || true
    shot "$THEME-73-pooling-grok-menu" 2
    close_account_menu
    demo --ez demo_pooling true --es demo_view_all cursor --es open_provider cursor
    shot "$THEME-74-pooling-grok-all" 6
    demo --ez demo_pooling true --ez demo_opencode_free true --es open_provider opencode_free
    shot "$THEME-75-pooling-opencode" 6
    demo --ez demo_pooling true --ez open_widget_accounts true
    shot "$THEME-76-pooling-widget-settings" 8
    demo --ez demo_pooling true --ez open_lock_widget_accounts true
    shot "$THEME-77-pooling-lock-widget-settings" 8
  done
}

if [[ "$SCENES" == pooling ]]; then
  pooling_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

# Codex Meter account (sync and agents, feature branch): Settings with the account row, the
# signed-out and signed-in account pages, Connected agents and one agent's permissions, then a
# recording that opens Settings and walks into the account and agent pages by tapping.
cloud_scenes() {
  for THEME in light dark; do
    demo --es demo_cloud signed_out --es open_cloud settings
    shot "$THEME-70-settings-signed-out" 6
    demo --es demo_cloud signed_out --es open_cloud account
    shot "$THEME-71-account-signed-out" 6
    demo --es demo_cloud signed_in --es open_cloud settings
    shot "$THEME-72-settings-signed-in" 6
    demo --es demo_cloud signed_in --es open_cloud account
    shot "$THEME-73-account" 6
    demo --es demo_cloud synced --es open_cloud account
    shot "$THEME-74-synced" 6
    demo --es demo_cloud signed_in --es open_cloud agents
    shot "$THEME-75-agents" 6
    demo --es demo_cloud signed_in --es open_cloud agent:claude_desktop
    shot "$THEME-76-agent" 6
  done
  THEME=light
  demo --es demo_cloud synced --es open_cloud settings
  sleep 6
  adb shell screenrecord --time-limit 40 /sdcard/cloud.mp4 &
  local rec=$!
  sleep 2
  if [[ "$DESIGN" == material_3_expressive ]]; then
    tap_desc "This phone"
    wait_for "Connected agents"
    tap_desc "Connected agents"
    wait_for "Claude Desktop"
    tap_desc "Claude Desktop"
    wait_for "Disconnect"
    sleep 2
  elif [[ "$DESIGN" == one_ui_* || "$DESIGN" == classic ]]; then
    tap_desc "This phone"
    wait_for "2 agents"
    # One UI has a section heading and an actionable row with the same title.
    # The row's summary identifies it without relying on screen coordinates.
    tap_desc "2 agents"
    wait_for "Claude Desktop"
    tap_desc "Claude Desktop"
    wait_for "Disconnect"
  else
    # Liquid Glass draws the rows without native views on the gallery AVD.
    at 0.5 0.25; sleep 3
    at 0.5 0.36; sleep 3
    at 0.5 0.25; sleep 3
  fi
  adb shell input keyevent KEYCODE_BACK; sleep 2
  adb shell input keyevent KEYCODE_BACK; sleep 2
  adb shell pkill -INT screenrecord || true
  wait "$rec" 2>/dev/null || true
  sleep 2
  adb pull /sdcard/cloud.mp4 "$OUT/cloud-light.mp4" >/dev/null && echo "Saved cloud-light.mp4"
}

if [[ "$SCENES" == cloud ]]; then
  cloud_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

if [[ "$SCENES" == accounts ]]; then
  accounts_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

if [[ "$SCENES" == motion ]]; then
  motion_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

if [[ "$SCENES" == expressive ]]; then
  expressive_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

if [[ "$SCENES" == duo ]]; then
  duo_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

if [[ "$SCENES" == phones ]]; then
  # A large and a compact phone (a Galaxy S Ultra's 1440x3088 at 560 dpi, a 1080x2340 phone at
  # 450 dpi), then the foldable and tablet sizes, through the same scenes as wide.
  SIZE_SPECS="phone-large:1440x3088:560 phone-compact:1080x2340:450 foldable:1856x2160:420 tablet-portrait:1600x2560:320"
  wide_scenes
  exit 0
fi

if [[ "$SCENES" == wide ]]; then
  wide_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

if [[ "$SCENES" == perf ]]; then
  perf_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

# Pinned and Burn all on Priority: four pinned meters as a carousel (swiped to the next card), the same
# as a list, the Burn all section (Claude's week ends in 20 hours and Grok Build's month in 5 days, both
# with plenty left) and Claude's own page with its weekly meter marked as surplus. Light also on video.
pinned_scenes() {
  local y
  for THEME in light dark; do
    demo --ez open_priority true --ez demo_pinned true --ez demo_burn true
    shot "$THEME-80-pinned-carousel" 6
    # the carousel sits right under the title: high on Liquid Glass, under One UI's tall header elsewhere
    case "$DESIGN" in
      liquid_glass) y=$((H * 30 / 100)) ;;
      material_3_expressive) y=$((H * 36 / 100)) ;;
      *) y=$((H * 46 / 100)) ;;
    esac
    if [[ "$THEME" == light ]]; then
      adb shell screenrecord --time-limit 30 /sdcard/pinned.mp4 &
      local rec=$!
      sleep 2
    fi
    for k in 1 2 3; do
      adb shell input swipe $((W * 85 / 100)) "$y" $((W * 15 / 100)) "$y" 350
      shot "$THEME-81-pinned-carousel-swiped-$k" 2
    done
    adb shell input swipe $((W * 15 / 100)) "$y" $((W * 85 / 100)) "$y" 350
    sleep 1.5
    adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 600
    shot "$THEME-82-burn-all" 3
    if [[ "$THEME" == light ]]; then
      sleep 1.5
      adb shell pkill -INT screenrecord || true
      wait "$rec" 2>/dev/null || true
      sleep 2
      adb pull /sdcard/pinned.mp4 "$OUT/pinned-and-burn-light.mp4" >/dev/null && echo "Saved pinned-and-burn-light.mp4"
    fi
    demo --ez open_priority true --ez demo_pinned true --ez demo_pinned_list true --ez demo_burn true
    shot "$THEME-83-pinned-list" 6
    adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 600
    shot "$THEME-84-pinned-list-scrolled" 3
    demo --ez demo_burn true --es open_provider claude_code
    shot "$THEME-85-claude-surplus" 6
  done
}

if [[ "$SCENES" == pinned ]]; then
  pinned_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

if [[ "$SCENES" == priority ]]; then
  priority_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

# OpenCode's dashboard while OpenCode Go is signed out: the sign-in prompt and the "Daily free limit" reset card, which must fit its text.
opencode_free_scene() {
  demo --ez demo_opencode_free true --es open_provider opencode_free
  shot "$THEME-05c-opencode-free" 6
}

if [[ "$SCENES" == opencode_free ]]; then
  for THEME in light dark; do opencode_free_scene; done
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

if [[ "$SCENES" == new_models ]]; then
  new_models_scenes
  adb logcat -d -b crash > "$OUT/crash-log.txt" || true
  exit 0
fi

for THEME in light dark; do
  demo
  shot "$THEME-00-launch" 2
  shot "$THEME-01-dashboard" 5
  adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 500
  shot "$THEME-02-scrolled" 2
  for _ in 1 2; do adb shell input swipe $((W / 2)) $((H / 3)) $((W / 2)) $((H * 4 / 5)) 300; sleep 1; done
  sleep 2
  pull_refresh "$THEME-02b-pull"
  sleep 2
  { tap_tab 2 4 && shot "$THEME-04-claude" 3; } || true
  { tap_tab 3 4 && shot "$THEME-05-cursor" 3; } || true
  pull_refresh "$THEME-05b-pull-short-page"
  opencode_free_scene
  demo --ez resume_live_settings true
  shot "$THEME-06-settings" 5
  adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 500
  shot "$THEME-07-settings-scrolled" 2
  demo --es open_settings_page appearance
  shot "$THEME-08-appearance" 5
  demo --es open_widget_metric five_hour
  shot "$THEME-09-widget-settings" 6
  adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 4)) 500
  shot "$THEME-10-widget-settings-scrolled" 2
  { tap_desc "Theme" && shot "$THEME-11-widget-picker" 4; } || true
  adb shell input keyevent KEYCODE_BACK
  demo --es open_settings_page refresh_usage
  shot "$THEME-12-refresh-settings" 5
  { tap_desc "Refresh usage" && shot "$THEME-13-list-picker" 4; } || true
  demo --es open_settings_page notifications
  shot "$THEME-14-notifications" 5
  demo --es open_activity ProvidersActivity
  shot "$THEME-15-providers" 5
  reorder_tabs "$THEME-15b-providers"
  demo --ez open_usage_history true
  shot "$THEME-16-usage-history" 5
  for _ in 1 2 3; do adb shell input swipe $((W / 2)) $((H * 4 / 5)) $((W / 2)) $((H / 5)) 300; sleep 1; done
  { tap_desc "Clear local history" && shot "$THEME-17-alert" 4; } || true
done

priority_scenes

# One take in light: dashboard, menu open and closed, the Priority tab, provider tabs, scrolling.
THEME=light
demo
sleep 5
adb shell screenrecord --time-limit 40 /sdcard/walk.mp4 &
REC=$!
sleep 2
adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 700; sleep 2
adb shell input swipe $((W / 2)) $((H / 3)) $((W / 2)) $((H * 3 / 4)) 700; sleep 2
tap_desc "More" || true; sleep 3
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_tab 0 4 || true; sleep 3
adb shell input swipe $((W / 2)) $((H * 3 / 4)) $((W / 2)) $((H / 3)) 700; sleep 2
tap_tab 2 4 || true; sleep 3
tap_tab 3 4 || true; sleep 3
tap_tab 1 4 || true; sleep 3
tap_desc "More" || true; sleep 3
adb shell input keyevent KEYCODE_BACK; sleep 2
wait "$REC" || true
sleep 2
adb pull /sdcard/walk.mp4 "$OUT/walk-light.mp4" >/dev/null && echo "Saved walk-light.mp4"
adb logcat -d -b crash > "$OUT/crash-log.txt" || true
