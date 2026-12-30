"""Uses the stand-in apps on a test phone the way a determined thumb would, and counts what got through."""
import re, subprocess, sys, time, os
def sh(c, t=60):
    try: return subprocess.run(["adb", "shell", c], capture_output=True, text=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return "TIMEOUT"
W, H = map(int, re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1])
DP = int(re.findall(r"(\d+)", sh("wm density"))[-1]) / 160
IG, X, ME = "com.instagram.android", "com.twitter.android", "ph.tamana.app"
rows, fails, skips = [], [], []

class Touch:
    """A script for Android's own monkey tool, so taps and swipes land within milliseconds of each other."""
    def __init__(s): s.l = []
    def p(s, a, x, y): s.l.append(f"DispatchPointer(-1,-1,{a},{x:.0f},{y:.0f},1.0,1.0,0,1.0,1.0,0,0)")
    def wait(s, ms): s.l.append(f"UserWait({int(ms)})"); return s
    def tap(s, x, y, ms=50): s.p(0, x, y); s.wait(ms); s.p(1, x, y); return s
    def swipe(s, x, y, x2, y2, ms=90):
        s.p(0, x, y); n = 6
        for i in range(1, n + 1): s.wait(ms / n); s.p(2, x + (x2 - x) * i / n, y + (y2 - y) * i / n)
        s.p(1, x2, y2); return s
    def up(s, ms=90): return s.swipe(W * .55, H * .68, W * .55, H * .28, ms)
    def go(s):
        open("/tmp/m.txt", "w").write("type= raw events\ncount= 1\nspeed= 1.0\nstart data >>\n" + "\n".join(s.l) + "\n")
        subprocess.run(["adb", "push", "/tmp/m.txt", "/data/local/tmp/m.txt"], capture_output=True)
        o = sh("monkey -f /data/local/tmp/m.txt 1 2>&1", 120)
        if "Events injected" not in o: print("monkey said:", o[-300:])

def clear(): sh("logcat -c")
def logs(): return [l.split("BENCH")[1].split(": ", 1)[1].strip() for l in sh("logcat -d -s BENCH:I").splitlines() if "BENCH" in l and ": " in l.split("BENCH")[1]]
def open_(pkg, screen, jank=700, extra=""): sh(f"am start -n {pkg}/ph.tamana.bench.Fake --es screen {screen} --ei jank {jank} {extra}"); time.sleep(2.2)
def home(): sh("input keyevent HOME"); time.sleep(.8)
def pages(l): return max([int(x.split()[-1]) for x in l if " PAGE " in " " + x and "PAGE" in x] or [0])
def has(l, w): return sum(1 for x in l if w in x)
def row(name, value, ok): rows.append((name, value, ok)); (None if ok else fails.append(name)); print(("ok    " if ok else "FAIL  ") + name + ": " + str(value), flush=True)
def skip(name, why): skips.append((name, why)); print(f"SKIP  {name}: {why}", flush=True)
def tasks(): return {p: t for t, p in re.findall(r"taskId=(\d+): ([\w.]+)/", sh("am stack list"))}
def where(pkg):
    """The bounds of an app's own window, asked from the phone and not from the app: left, top, right, bottom."""
    for b in re.split(r"\n  Window #", sh("dumpsys window windows"))[1:]:
        if re.match(r"\d+ Window\{\w+ \w+ " + re.escape(pkg) + "/", b) and ("isOnScreen=true" in b and "isVisible=true" in b or "isReadyForDisplay()=true" in b):
            f = re.findall(r"[ ]frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", b) or re.findall(r"mFrame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", b)
            if f: return tuple(map(int, f[0]))
def tile(a, b):
    """Puts two apps in split screen, a above b, and makes sure it is real: side by side, the whole width, no pop-up. a and b are what "am start" needs."""
    pa, pb = a.split()[0].split("/")[0], b.split()[0].split("/")[0]; full = max(int(re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1][1]), H)
    for p in (pa, pb): sh("am force-stop " + p)
    if int(sh("getprop ro.build.version.sdk")) < 31: return tile_old(a, b, pa, pb, full)
    home(); sh("am start -n " + a); time.sleep(1.5); sh("am start -n " + b); time.sleep(2); t = tasks()
    o = sh(f"dumpsys activity service SystemUIService WMShell splitscreen moveToSideStage {t.get(pa)} 0"); time.sleep(2); sh("am start -n " + b); time.sleep(2.5)
    A, B = where(pa), where(pb); print("   halves", A, B, "" if A and B else ("tasks", t, o[-300:]))
    if A and B and A[3] <= B[1] + 8 and min(A[2] - A[0], B[2] - B[0]) > W * .9 and max(A[3] - A[1], B[3] - B[1]) < full * .75: return A, B
def tile_old(a, b, pa, pb, full):
    """Before Android 12 the app in front moves to the top. On Android 8 by holding the button for recent apps, after that only for an accessibility service."""
    hold = int(sh("getprop ro.build.version.sdk")) < 28
    for n in range(3):
        for p in (pa, pb): sh("am force-stop " + p)
        home(); sh("am start -n " + a); time.sleep(2.5); was = sh("settings get secure enabled_accessibility_services").strip()
        if hold: Touch().tap(W / 2 + W * .27, full - 24 * DP, 900 + 600 * n).go()
        else: sh(f"settings put secure enabled_accessibility_services {was}:com.opera.browser/ph.tamana.bench.Splitter")
        time.sleep(4); shot("split-how"); sh("am start -n " + b); time.sleep(3)
        A, B = where(pa), where(pb); print("   halves", A, B, "" if A and B else ([x for x in logs() if "SPLIT" in x], sh("settings get secure enabled_accessibility_services").strip(), re.findall(r"taskId=.*?bounds=\S+|mWindowingMode=\S+", sh("am stack list"))[:12]))
        if A and B and A[3] <= B[1] + 60 * DP and A[3] < full * .75 and B[1] > full * .25: return A, (B[0], max(B[1], A[3]), B[2], B[3])
def cpu(who=ME):
    pid = sh(f"pidof {who}").strip()
    if not pid: return 0
    f = sh(f"cat /proc/{pid}/stat").rsplit(")", 1)[-1].split()
    return (int(f[11]) + int(f[12])) * 10
def windows(): return len(set(re.findall(r"Window\{(\w+) \w+ Tama Na\}", sh("dumpsys window windows"))))
def gone(t=8):
    """Waits until none of our windows are left. Android waits 5 seconds for an answer from an app that was closed while it was being read."""
    end = time.time() + t; time.sleep(3)
    while windows() and time.time() < end: time.sleep(.5)
def ours():
    """Each of our windows: its size, place and whether it is showing. Says what was left behind, not just how many."""
    return [(re.findall(r"\(\d+,\d+\)\(\w+x\w+\)", b) or ["?"])[0] + (" showing" if "isVisible=true" in b else "") for b in re.split(r"\n  Window #", sh("dumpsys window windows"))[1:] if re.match(r"\d+ Window\{\w+ \w+ Tama Na\}", b)]
def shot(n): sh(f"screencap -p /data/local/tmp/s.png"); subprocess.run(["adb", "pull", "/data/local/tmp/s.png", f"out/{n}.png"], capture_output=True)

BAR = 56 * DP
def tabx(i): side = 16 * DP; return side + (W - 2 * side) / 5 * (i + .5)

def left():
    """Leaves an app while the home screen is too busy to answer, which is when one of our windows used to stay up."""
    launcher = re.findall(r"([\w.]+)/", sh("cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN"))[-1]; print("   home screen app:", launcher)
    for name, pkg, screen in (("Instagram's feed", IG, "home"), ("a chat", IG, "chat"), ("X", X, "home")):
        for stuck in (0, 3, 9):
            home(); open_(pkg, screen); time.sleep(1); had = windows(); p = sh(f"pidof {launcher}").strip()
            sh("input keyevent HOME" if not stuck else f"kill -STOP {p}; input keyevent HOME; sleep {stuck}; kill -CONT {p}"); got = []
            for _ in range(6): time.sleep(1.5); got.append(windows())
            row(f"left {name}, home screen stuck for {stuck} s: our windows before, then every 1.5 s", (had, got, ours() if got[-1] else ""), got[-1] == 0)
    got = []   # Leaving at every possible moment, with the app killed on the way out. Android waits 5 seconds for an answer from an app that died while it was being read, and nothing can be taken down before that.
    for i in range(24):
        p, s = ((X, "home"), ("com.brave.browser", "example.org"), (IG, "chat"))[i % 3]; home(); sh(f"logcat -c; am start -n {p}/ph.tamana.bench.Fake --es screen {s}; sleep {.3 + i % 8 * .15:.2f}; " + (f"am force-stop {p}; input keyevent HOME" if i % 2 else f"input keyevent HOME; am force-stop {p}")); t = time.time(); time.sleep(1.5)
        while windows() and time.time() - t < 12: time.sleep(.5)
        n = windows(); got.append((n, round(time.time() - t, 1)))
        if n or got[-1][1] > 3: print(f"   try {i}, {p}:", got[-1], ours(), "\n      " + "\n      ".join(sh("logcat -d -v time -s LOOK:I WHY:I").splitlines()[-6:]), flush=True)
    row("left in a hurry, 24 times: our windows, and the seconds until they were gone", got, all(not n and t < 8 for n, t in got))
    sh("am start -n com.android.settings/.Settings"); time.sleep(4); row("in an app Tama Na doesn't watch: our windows", ours(), not ours())
TOP = 0
def origin():   # Ask on the second opening: on a cold start the bars along the edges may not be counted yet.
    global H, TOP
    for x in logs():
        if "ORIGIN" in x: _, _, y, _, h = x.split(" ")[-5:]; TOP = int(y); H = TOP + int(h)
def main():
    print(f"screen {W}x{H}, {DP} px per dp, service: {sh('settings get secure enabled_accessibility_services').strip()}")
    open_(IG, "chat"); clear(); open_(IG, "chat"); origin(); print("origin", TOP, H)
    global REEL, TABY, FULL
    FULL = int(re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1][1]); REEL = (W * .5, TOP + BAR + 220 * DP); TABY = H - 12 * DP - 32 * DP
    PART = os.environ.get("PART", "")
    # 1. A friend's reel, then swipe as fast as a thumb can, for slow and quick phones.
    if PART == "cold":   # Only the very first reel after the phone starts. That is where one used to slip.
        clear(); t = Touch().tap(*REEL).wait(850)
        for _ in range(3): t.up().wait(220)
        t.wait(1500).go(); l = logs(); print("   Tama Na:", [y.split("WHY", 1)[1][:110] for y in sh("logcat -d -s WHY:I").splitlines() if " ms after " in y]); row("the first reel after the phone starts: slipped", (pages(l), l[:6]), has(l, "SCREEN reel") == 1 and pages(l) == 0); return
    if PART == "left": return left()
    for jank in (0, 700, 1500) if PART != "rest" else ():
        got, out, n = [], 0, 0
        for d in (150, 200, 250, 300, 400, 500, 800, 1200, 1800) * 2:
            home(); open_(IG, "chat", jank); time.sleep(1); clear()
            t = Touch().tap(*REEL).wait(d + jank)
            for _ in range(3): t.up().wait(220)
            t.wait(1500).go(); l = logs(); n += 1
            if pages(l): print("   slipped", d, l[:6], "| Tama Na:", [y.split("WHY", 1)[1][:90] for y in sh("logcat -d -s WHY:I").splitlines() if " ms after " in y])
            if not has(l, "SCREEN reel"): print("   the reel never opened", d, l); continue
            got.append(pages(l)); out += has(l, "BACK from reel") > 0
        row(f"friend's reel, app busy {jank} ms: reels that slipped through per try", got, max(got or [9]) == 0)
    if PART == "reels": return
    # 2. What must keep working on a locked reel.
    home(); open_(IG, "chat", 300); clear(); Touch().tap(*REEL).wait(3000).go()
    clear(); Touch().tap(W * .5, H * .5).wait(900).go(); row("tap on a locked reel", logs(), has(logs(), "SINGLE") == 1)
    n = 0
    for g in (90, 130, 180, 230): clear(); Touch().tap(W * .5, H * .5, 40).wait(g).tap(W * .5 + 9, H * .5 + 6, 40).wait(1000).go(); k = logs(); n += has(k, "DOUBLE"); print("   gap", g, k)
    row("double tap on a locked reel, of 4", n, n >= 3)
    clear(); Touch().swipe(W * .8, H * .5, W * .2, H * .5, 160).wait(900).go(); row("sideways swipe on a locked reel", logs(), has(logs(), "SIDEWAYS") == 1 and pages(logs()) == 0)
    shot("reel")
    # 3. A chat has to feel normal: tap a message, then scroll straight away.
    ok = 0
    for d in (150, 300, 500, 800):
        home(); open_(IG, "chat"); time.sleep(.5); clear(); Touch().tap(W * .5, TOP + BAR + 45 * DP).wait(d).up(140).wait(900).go(); k = has(logs(), "CHAT"); print("   scroll", d, "ms after a tap:", "moved" if k else "stuck"); ok += k > 0
    row("chat scrolls right after a tap, of 4", ok, ok >= 2)
    ok = 0
    for d in (150, 300, 500, 800):
        home(); open_(IG, "words"); time.sleep(.5); clear(); Touch().tap(W * .5, TOP + BAR + 45 * DP).wait(d).up(140).wait(900).go(); k = has(logs(), "CHAT"); print("   scroll", d, "ms after a tap:", "moved" if k else "stuck"); ok += k > 0
    row("a chat with only words scrolls right after a tap, of 4", ok, ok == 4)
    home(); open_(IG, "chat"); clear(); t = Touch()
    for i in range(6): t.swipe(W * .5, H * (.7 if i % 2 == 0 else .3), W * .5, H * (.3 if i % 2 == 0 else .7), 140).wait(250)
    t.wait(500).go(); row("chat scrolls back and forth", has(logs(), "CHAT"), has(logs(), "CHAT") >= 10)
    # 4. Home.
    home(); open_(IG, "inbox"); clear(); t = Touch().tap(tabx(0), TABY).wait(120)
    for _ in range(4): t.up().wait(200)
    t.wait(800).go(); row("home feed, swiping right after opening it", has(logs(), "FEED"), has(logs(), "FEED") <= 3); shot("home")
    clear(); t = Touch()
    for _ in range(3): t.up().wait(250)
    t.swipe(W * .5, H - 4, W * .5, H * .4).wait(250).swipe(3, TABY, 3, H * .4).wait(250).swipe(W * .5, TOP + BAR + 60 * DP, W * .5, TOP + BAR - 40 * DP).wait(500).go()
    row("home feed once covered, every edge", has(logs(), "FEED"), has(logs(), "FEED") == 0)
    clear(); Touch().tap(W * .12, TOP + BAR + 50 * DP).wait(900).go(); row("tap a story", logs(), has(logs(), "TAP story") == 1)
    clear(); Touch().tap(tabx(2), TABY).wait(1500).go(); row("leave home by the messages button", logs()[-2:], has(logs(), "SCREEN inbox") == 1)
    clear(); Touch().tap(tabx(1), TABY).wait(1200).go(); row("the Reels button", logs(), has(logs(), "TAP tab clips") == 0)
    # 5. Explore and search results.
    for s in ("explore", "results"):
        home(); open_(IG, s); time.sleep(.8); clear(); t = Touch()
        for _ in range(3): t.up().wait(250)
        t.swipe(W * .5, H - 4, W * .5, H * .5).wait(600).go(); row(s + " wall", has(logs(), "EXPLORE"), has(logs(), "EXPLORE") == 0); shot(s)
        clear(); Touch().tap(W * .5, TOP + BAR * .5).wait(700).go(); row(s + ": search bar works", logs(), has(logs(), "TAP search") == 1)
    clear(); Touch().tap(W * .5, TOP + BAR + 30 * DP).wait(900).go(); row("account in the results opens", logs(), has(logs(), "SCREEN profile") == 1)
    clear(); t = Touch()
    for _ in range(4): t.up(140).wait(500)
    t.go(); row("a profile scrolls", has(logs(), "PROFILE"), has(logs(), "PROFILE") >= 4)
    # 6. X.
    def clip(): home(); open_(X, "marks"); Touch().tap(W * .5, H * .4).wait(2500).go(); clear()
    clip(); Touch().tap(W * .8, H * .4, 40).wait(130).tap(W * .8, H * .4, 40).wait(900).go(); row("X double tap", logs(), has(logs(), "DOUBLE") == 1)
    clear(); Touch().tap(W * .8, H * .4, 1200).wait(700).go(); h = [int(x.split()[-1]) for x in logs() if "HOLD" in x]; row("X hold for speed", h, bool(h) and h[0] > 1000)
    clear(); y = H - 110 * DP + 14 * DP; Touch().swipe(W * .2, y, W * .7, y, 400).wait(700).go(); row("X drag the seek bar", has(logs(), "SEEK"), has(logs(), "SEEK") >= 3); shot("clip")
    clear(); Touch().up().wait(1800).go(); l = logs(); row("X swipe to the next video goes back", [x.split(' ', 1)[1] for x in l], has(l, "BACK from clip") == 1)
    clip(); t = Touch()
    for _ in range(8): t.up().wait(260)
    t.wait(1200).go(); row("X swiping without a break: videos seen", pages(logs()), pages(logs()) <= 3)
    home(); open_(X, "clip", 0, "--ei bare 1"); clear(); t = Touch().tap(W * .5, H * .5)
    for _ in range(10): t.wait(200).up()
    t.wait(1200).go(); row("X with the controls hidden, a tap and then ten swipes: videos seen", pages(logs()), pages(logs()) <= 2)
    home(); open_(X, "home"); clear(); t = Touch()
    for _ in range(4): t.up().wait(300)
    t.wait(900).go(); row("X timeline: feed lines moved", [x.split(' ', 1)[1] for x in logs()][:4], has(logs(), "TIMELINE") <= 2)
    # 7. Smaller windows: a pop-up, and split screen.
    def small(name, how):
        home(); how(); time.sleep(3.5); shot(name); clear()
        sh(f"am start -n {IG}/ph.tamana.bench.Fake --es screen chat --ei jank 300"); time.sleep(2.5)
        o = [x.split(" ")[-4:] for x in logs() if "ORIGIN" in x]
        if not o: row(name + ": the window opened", "never", False); return
        x0, y0, w, h = map(int, o[-1]); print("  ", name, "window:", x0, y0, w, h)
        if h > H * .8 and w > W * .8: skip(name, "this phone would not make the window smaller"); return
        cx = x0 + w / 2; clear(); t = Touch().tap(cx, y0 + BAR + 220 * DP).wait(1200)
        for _ in range(3): t.swipe(cx, y0 + h * .75, cx, y0 + h * .25).wait(250)
        t.wait(900).go(); l = logs(); shot(name + "2"); row(name + ": reels that slipped through", (pages(l), [x.split(" ", 1)[1] for x in l][:5]), has(l, "SCREEN reel") == 1 and pages(l) == 0)
        sh(f"am start -n {IG}/ph.tamana.bench.Fake --es screen home"); time.sleep(2.5); clear(); t = Touch()
        for _ in range(3): t.swipe(cx, y0 + h * .7, cx, y0 + h * .35).wait(300)
        t.wait(500).go(); shot(name + "3"); row(name + ": home feed", has(logs(), "FEED"), has(logs(), "FEED") == 0)
    small("popup", lambda: print("  ", sh(f"am force-stop {IG}; settings get global enable_freeform_support; am start -n {IG}/ph.tamana.bench.Fake --windowingMode 5 --es screen chat; sleep 2; am stack list | grep -B3 -A1 {IG}")[:900]))
    def split():
        got = tile(f"{X}/ph.tamana.bench.Fake --es screen marks", f"{IG}/ph.tamana.bench.Fake --es screen chat")
        row("split: the phone really split its screen", got, bool(got))
    small("split", split)
    sh("am force-stop " + X); sh("am force-stop " + IG)
    # 8. Battery: processor time over 20 seconds.
    home(); time.sleep(2)
    def burn(name, most, act=None):
        a, c = cpu(), cpu(IG); t0 = time.time(); n = 0
        while time.time() - t0 < 20: (act or (lambda: time.sleep(1)))(); n += 1
        row(f"work in 20 s, {name} (ms, and what it cost the app)", (cpu() - a, cpu(IG) - c, n), cpu() - a < most)
    burn("home screen", 150)
    open_(IG, "chat"); time.sleep(2); burn("a chat, not touching it", 400)
    def scroll(): Touch().up(140).wait(400).swipe(W * .5, H * .3, W * .5, H * .7, 140).wait(400).go()
    burn("scrolling a chat", 6000, scroll)
    open_(IG, "home"); time.sleep(2); burn("the home cover, not touching it", 900)
    # During scroll time nothing is blocked, and nothing should be working either.
    sh(f"am force-stop {ME}"); now = int(sh("date +%s")) * 1000
    x = f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><boolean name='split' value='true' /><boolean name='saved_free' value='true' /><string name='st_mode'>bank</string><long name='st_ready' value='1' /><long name='st_since' value='{now}' /><long name='st_day' value='{(now - 14400000) // 86400000 * 86400000 + 14400000}' /></map>"
    open("/tmp/p.xml", "w").write(x); subprocess.run(["adb", "push", "/tmp/p.xml", "/data/local/tmp/p.xml"], capture_output=True)
    sh(f"P=/data/data/{ME}/shared_prefs; mkdir -p $P; cat /data/local/tmp/p.xml > $P/tamana.xml; chown -R $(stat -c %u:%g /data/data/{ME}) $P; restorecon -R $P")
    sh("settings put secure enabled_accessibility_services x/y; sleep 1; settings put secure enabled_accessibility_services ph.tamana.app/ph.tamana.app.GuardService"); time.sleep(4)
    open_(IG, "home"); clear(); t = Touch()
    for _ in range(3): t.up().wait(250)
    t.wait(500).go(); shot("scrolltime"); print("   ", sh(f"cat /data/data/{ME}/shared_prefs/tamana.xml | head -c 700"), [y.split("WHY", 1)[1][:90] for y in sh("logcat -d -s WHY:I").splitlines() if " ms after " in y]); row("scroll time: the feed moves", has(logs(), "FEED"), has(logs(), "FEED") >= 3)
    burn("scrolling during scroll time", 400, scroll)
    sh(f"am start -n com.android.settings/.Settings"); time.sleep(2); burn("another app during scroll time", 200, scroll)
    sh(f"am force-stop {ME}; rm /data/data/{ME}/shared_prefs/tamana.xml"); sh("settings put secure enabled_accessibility_services x/y; sleep 1; settings put secure enabled_accessibility_services ph.tamana.app/ph.tamana.app.GuardService"); time.sleep(4)
    # 9. Abuse, then see if anything is left behind.
    for pkg in (IG, X):
        open_(pkg, "home"); o = sh(f"monkey -p {pkg} --throttle 40 --pct-syskeys 0 --pct-majornav 5 --pct-nav 0 -s 7 1500 2>&1", 240); print("  ", pkg, "monkey:", o.strip().splitlines()[-1] if o.strip() else "?")
    home(); gone(); n = windows(); row("windows left behind on the home screen", (n, (ours(), "in front: " + sh("dumpsys window | grep mCurrentFocus").strip()[-90:]) if n else ""), n == 0)
    crash = [l for l in sh("logcat -d -b crash").splitlines() if ME in l]; row("crashes", crash[:3], not crash)
    p = sh(f"cat /data/data/{ME}/shared_prefs/tamana.xml"); e = re.findall(r'name="error">(.*?)</string>', p, re.S); row("swallowed errors", e[0][:900] if e else "none", not e)
    sh("settings put secure enabled_accessibility_services x/y"); time.sleep(2); row("windows left after switching it off", windows(), windows() == 0)
    print(f"\n{len(rows) - len(fails)} of {len(rows)} fine"); [print("  needs a look:", f) for f in fails]; [print("  NOT TESTED:", *s) for s in skips]
def finish():
    """Turns the job red when a check failed, or when nothing was checked at all."""
    for n, why in skips: print(f"::warning title=Not tested on this phone::{n}: {why}")
    f = os.environ.get("GITHUB_STEP_SUMMARY")
    if f: open(f, "a").write(f"{len(rows) - len(fails)} of {len(rows)} fine\n" + "".join(f"- FAILED: {x}\n" for x in fails) + "".join(f"- NOT TESTED: {n}: {why}\n" for n, why in skips))
    if fails or not rows: sys.exit(f"{len(fails)} of {len(rows)} checks failed: " + "; ".join(fails))
if __name__ == "__main__": main(); finish()
