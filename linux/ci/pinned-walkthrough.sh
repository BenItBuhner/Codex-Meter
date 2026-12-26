#!/usr/bin/env bash
# Records Priority's Pinned shelf and Burn all on the real GTK app (demo data) under Xvfb:
# the shelf, the shelf scrolled sideways, Burn all, then a provider page whose weekly meter is in surplus.
# Usage: ci/pinned-walkthrough.sh OUT_DIR [light|dark]   (needs xvfb, xdotool, xcompmgr, ffmpeg, imagemagick)
set -euo pipefail
out=$(realpath -m "$1"); theme=${2:-light}
mkdir -p "$out"
cd "$(dirname "$0")/.."
display=:${WALK_DISPLAY:-77}
Xvfb "$display" -screen 0 1100x780x24 >/dev/null 2>&1 &
trap 'kill $(jobs -p) 2>/dev/null || true' EXIT
sleep 2
export DISPLAY=$display GDK_BACKEND=x11 GTK_A11Y=none CODEXMETER_DEMO_PINNED=1 CODEXMETER_DEMO_BURN=1
xcompmgr -n >/dev/null 2>&1 &
dbus-run-session -- dotnet run --no-build --project src/CodexMeter.Linux -- --demo --page priority --theme "$theme" \
  >"$out/app-pinned-$theme.log" 2>&1 &
for _ in $(seq 60); do xdotool search --name "Codex Meter" >/dev/null 2>&1 && break; sleep 1; done
sleep 6
ffmpeg -loglevel error -y -f x11grab -framerate 30 -video_size 1100x780 -i "$display+0,0" \
  -c:v libx264 -pix_fmt yuv420p -preset veryfast "$out/linux-$theme-pinned.mp4" &
rec=$!
n=0
shot() { n=$((n + 1)); sleep "${2:-0.4}"; import -window root "$out/linux-$theme-pinned-$(printf %02d $n)-$1.png"; }
sleep 1.5;                                   shot shelf
xdotool mousemove 700 330; sleep 0.3
for _ in $(seq 8); do xdotool click 7; sleep 0.08; done
                                             shot shelf-scrolled 0.8
for _ in $(seq 8); do xdotool click 6; sleep 0.08; done
sleep 0.6
xdotool mousemove 690 460; sleep 0.2;        shot burn-all 0.4
xdotool mousemove 70 150; sleep 0.3; xdotool click 1
                                             shot claude-surplus 2.0
sleep 1
kill -INT $rec; wait $rec || true
