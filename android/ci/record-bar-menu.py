#!/usr/bin/env python3
"""··· menu → Settings on a real phone emulator, in every design (the alpha.51 freeze guard).

For each design: open the dashboard on a provider tab with two accounts (so the bar folds Accounts and
Settings into one ··· menu), tap ···, check the menu appeared, tap outside and check it went away (a
frozen menu stays), then open it again and pick Settings and check Settings is on screen. Screenshots
and a screen recording per design go to OUT. Exits non-zero on the first design that fails.
"""
import io, re, subprocess, sys, time, xml.etree.ElementTree as ET

APK, OUT = sys.argv[1], sys.argv[2]
import os; os.makedirs(OUT, exist_ok=True)
PKG = "dev.bennett.codexmeter"
DESIGNS = sys.argv[3].split(",") if len(sys.argv) > 3 else [
    "liquid_glass", "liquid_glass_ios_26", "one_ui_9", "material_3_expressive", "classic"]

def sh(*a, check=False):
    return subprocess.run(["adb", "shell", *a], capture_output=True, text=True, check=check).stdout

def png():
    return subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, check=True).stdout

def save(name, data):
    open(f"{OUT}/{name}.png", "wb").write(data)
    print("saved", name, flush=True)

def pixels(data):
    from PIL import Image
    return Image.open(io.BytesIO(data)).convert("RGB").resize((180, 400))

def diff(a, b):
    pa, pb = pixels(a).load(), pixels(b).load()
    n = 0
    for y in range(400):
        for x in range(180):
            if sum(abs(i - j) for i, j in zip(pa[x, y], pb[x, y])) > 40:
                n += 1
    return n / (180 * 400)

def nodes():
    sh("uiautomator", "dump", "/sdcard/ui.xml")
    xml = sh("cat", "/sdcard/ui.xml")
    try:
        root = ET.fromstring(xml[xml.index("<?xml"):] if "<?xml" in xml else xml)
    except Exception:
        return []
    out = []
    for n in root.iter("node"):
        b = [int(v) for v in re.findall(r"\d+", n.get("bounds", ""))]
        if len(b) == 4:
            out.append((n.get("text", ""), n.get("content-desc", ""), b, n.get("clickable") == "true"))
    return out

def find(*labels):
    for text, desc, b, _ in nodes():
        for l in labels:
            if text == l or desc == l:
                return ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
    return None

def top_right_button():
    """The rightmost small tappable thing in the top third: the bar's last button (One UI puts it under the title)."""
    best = None
    for _, _, b, click in nodes():
        if click and b[3] < H // 3 and b[2] - b[0] < dp(90) and b[3] - b[1] < dp(90):
            if best is None or b[2] > best[2]:
                best = b
    return ((best[0] + best[2]) // 2, (best[1] + best[3]) // 2) if best else None

def status_bar():
    """The status bar's height in pixels (the top inset every design's bar sits under)."""
    m = re.search(r"type=statusBars[^\n]*?frame=\[0,0\]\[\d+,(\d+)\]", sh("dumpsys", "window", "windows"))
    if not m:
        m = re.search(r"statusBars[^\n]*?\[0,0\]\[\d+,(\d+)\]", sh("dumpsys", "window"))
    return int(m.group(1)) if m else dp(24)

def settle(limit=12):
    """Waits until the screen stops changing (two screenshots 0.5 s apart match): animations run at a few frames a
    second on the emulator's software GPU, so a fixed pause can catch a menu mid-open or mid-close."""
    time.sleep(0.5)
    prev = png()
    for _ in range(limit * 2):
        time.sleep(0.5)
        now = png()
        if diff(prev, now) < 0.002:
            return now
        prev = now
    return prev

def changed_from(base, limit=30):
    """Waits for the screen to differ from base. The emulator's software GPU can present only one frame every
    6-10 s while a menu's first morph warms its shaders (EGL app_time_stats avg=6162 ms in the trace, while the
    menu model was already open 7 ms after the tap), so settle() alone saw two identical old frames."""
    for _ in range(limit * 2):
        if diff(base, png()) > 0.01:
            break
        time.sleep(0.5)
    return settle()

def tap(p):
    sh("input", "tap", str(p[0]), str(p[1]))

W, H = [int(v) for v in re.findall(r"(\d+)x(\d+)", sh("wm", "size"))[-1]]
DENS = int(re.findall(r"(\d+)", sh("wm", "density"))[-1])
dp = lambda v: round(v * DENS / 160)
subprocess.run(["adb", "install", "-r", APK], check=True)
sh("pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
sh("settings", "put", "system", "show_touches", "1")
fails = []
for design in DESIGNS:
    sh("am", "force-stop", PKG)
    sh("am", "start", "-W", "-n", f"{PKG}/.UsagePaceDemoActivity", "--es", "design", design, "--es", "theme", "dark",
       "--ez", "demo_providers", "true", "--ez", "demo_accounts", "true", "--ez", "open_priority", "false")
    time.sleep(7)
    # Liquid Glass's first frames take a while on the emulator's software GPU: wait for a drawn page.
    from PIL import ImageStat
    for _ in range(40):
        if ImageStat.Stat(pixels(png())).mean[0] + ImageStat.Stat(pixels(png())).mean[1] > 12:
            break
        time.sleep(3)
    time.sleep(3)
    rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", "40", f"/sdcard/{design}.mp4"])
    time.sleep(1)
    # The page can still be taking its status bar inset: the starting shot is one that has stopped changing.
    base = png()
    for _ in range(20):
        time.sleep(1)
        again = png()
        settled = diff(base, again) < 0.002
        base = again
        if settled:
            break
    save(f"{design}-0-dashboard", base)
    # Liquid Glass draws its bar in GL (no accessibility nodes): the ··· button's centre is 38 dp from the right
    # edge and 32 dp below the status bar (a nav bar is 60 dp tall under the inset).
    more = find("More", "More options", "···", "Settings", "Open settings") or top_right_button() or (W - dp(38), status_bar() + dp(32))
    print(design, "··· at", more, "status bar", status_bar(), flush=True)
    try:
        tap(more)
        opened = changed_from(base); save(f"{design}-1-menu-open", opened)
        assert diff(base, opened) > 0.01, "the ··· menu did not open"
        if find("Appearance") and find("Settings"):
            # One UI, Expressive and Classic show Settings as its own bar button: it opened Settings directly.
            sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(2)
            back = png(); save(f"{design}-2-back", back)
            assert diff(base, back) < 0.05, "back from Settings did not return to the dashboard"
            print(design, "OK (Settings is a bar button here)", flush=True)
            continue
        tap((W // 2, H * 3 // 4))
        # The close animation runs at a few frames a second on the emulator's software GPU: wait for it to
        # settle (up to 30 s) instead of a fixed pause. A frozen menu never comes back to the dashboard.
        for _ in range(30):
            time.sleep(1)
            shut = png()
            if diff(base, shut) < diff(base, opened) / 3:
                break
        shut = png(); save(f"{design}-2-menu-closed", shut)
        assert diff(base, shut) < diff(base, opened) / 3, "the ··· menu stayed on screen (frozen)"
        tap(more); changed_from(base)
        hit = find("Settings")
        if hit is None:
            # Liquid Glass draws on one surface: Settings is the menu's last row, so probe up from below it.
            y = dp(420)
            while hit is None and y > dp(70):
                tap((W - dp(140), y)); settle()
                now = png()
                if diff(base, now) > 0.2 and diff(opened, now) > 0.05:
                    hit = (W - dp(140), y)
                    break
                if diff(base, now) < 0.01:
                    tap(more); changed_from(base)
                y -= dp(22)
        else:
            tap(hit)
        time.sleep(2.5)
        settings = png(); save(f"{design}-3-settings", settings)
        assert hit is not None and diff(base, settings) > 0.2, "Settings did not open from the ··· menu"
        sh("input", "keyevent", "KEYCODE_BACK"); time.sleep(2)
        back = png(); save(f"{design}-4-back", back)
        assert "dev.bennett.codexmeter" in sh("dumpsys", "activity", "activities").split("topResumedActivity", 1)[-1][:300], \
            "back from Settings left the app"
        print(design, "OK", flush=True)
    except AssertionError as e:
        print(f"::error::{design}: {e}", flush=True)
        fails.append(design)
    finally:
        sh("pkill", "-INT", "screenrecord"); rec.wait(); time.sleep(2)
        subprocess.run(["adb", "pull", f"/sdcard/{design}.mp4", f"{OUT}/{design}.mp4"], capture_output=True)
log = subprocess.run(["adb", "logcat", "-d"], capture_output=True, text=True).stdout
open(f"{OUT}/logcat.txt", "w").write(log)
if "FATAL EXCEPTION" in log:
    fails.append("crash")
sys.exit(1 if fails else 0)
