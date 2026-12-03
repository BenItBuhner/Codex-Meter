#!/usr/bin/env bash
# Records the multi-account walk-through on the real GTK app (demo data) under Xvfb:
# add a second Claude Code account from the dashboard's account menu, switch between the two,
# then manage them on Providers (switch with the radio button, sign one out).
# Usage: ci/accounts-walkthrough.sh OUT_DIR [light|dark]   (needs xvfb, xdotool, xcompmgr, ffmpeg, imagemagick)
set -euo pipefail
out=$(realpath -m "$1"); theme=${2:-light}
mkdir -p "$out"
cd "$(dirname "$0")/.."
display=:${WALK_DISPLAY:-77}
Xvfb "$display" -screen 0 1100x780x24 >/dev/null 2>&1 &
xvfb=$!
trap 'kill $(jobs -p) 2>/dev/null || true' EXIT
sleep 2
export DISPLAY=$display GDK_BACKEND=x11 GTK_A11Y=none
xcompmgr -n >/dev/null 2>&1 &   # popovers need a compositor for their rounded, shadowed corners
dbus-run-session -- dotnet run --no-build --project src/CodexMeter.Linux -- --demo --page claude_code --theme "$theme" \
  >"$out/app-$theme.log" 2>&1 &
for _ in $(seq 60); do xdotool search --name "Codex Meter" >/dev/null 2>&1 && break; sleep 1; done
sleep 6
ffmpeg -loglevel error -y -f x11grab -framerate 30 -video_size 1100x780 -i "$display+0,0" \
  -c:v libx264 -pix_fmt yuv420p -preset veryfast "$out/linux-$theme-accounts.mp4" &
rec=$!
n=0
shot() { n=$((n + 1)); sleep "${2:-0.4}"; import -window root "$out/linux-$theme-$(printf %02d $n)-$1.png"; }
click() { xdotool mousemove "$1" "$2"; sleep 0.35; xdotool click 1; if [ "$1" = 962 ]; then sleep 0.3; xdotool mousemove 700 600; fi; }
sleep 1.5;                      shot dashboard-one-account
click 962 22;                   shot account-menu-one 0.9
xdotool mousemove 960 144; sleep 0.6; xdotool click 1
                                shot sign-in-second 0.8
sleep 3;                        shot work-account-shown 0.5
sleep 1
click 962 22;                   shot account-menu-two 0.9
click 960 99;                   shot personal-again 2.2
click 70 398;                   shot providers 1.2
click 540 192;                  shot providers-claude-expanded 1.2
click 422 300;                  shot providers-switched-to-work 1.8
click 907 300;                  shot sign-out-dialog 1.0
click 646 452;                  shot signed-out-work 2.0
click 70 145;                   shot dashboard-personal 1.5
click 962 22;                   shot account-menu-after 0.9
xdotool key Escape; sleep 1.5
kill -INT $rec; wait $rec || true
