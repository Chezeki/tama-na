"""Rough handling: updates, kills, full disks, time zones, rotation, shades and split screens."""
import drive as d
from drive import *
PREFS = f"/data/data/{ME}/shared_prefs/tamana.xml"
SVC = f"{ME}/{ME}.GuardService"
API = int(sh("getprop ro.build.version.sdk"))
def why(): return [y.split("WHY", 1)[1].split(": ", 1)[-1][:80] for y in sh("logcat -d -s WHY:I").splitlines() if " ms after " in y][:14]
def ours(): 
    """Our windows, without the one-pixel touch listener."""
    o = []
    for b in re.split(r"\n  Window #", sh("dumpsys window windows"))[1:]:
        if re.match(r"\d+ Window\{\w+ \w+ Tama Na\}", b) and "(1x1)" not in b: o.append((re.findall(r"\(\d+,\d+\)\(\w+x\w+\)", b) or ["?"])[0])
    return o
def step(f):
    try: f()
    except Exception as e: row(f.__name__ + " could not run", repr(e)[:200], False)
def guard(on=True): sh(f"settings put secure enabled_accessibility_services {SVC if on else 'x/y'}; settings put secure accessibility_enabled 1")
def restart(): guard(False); time.sleep(1.5); guard(); time.sleep(4)
def prefs(xml):
    sh(f"am force-stop {ME}"); open("/tmp/p.xml", "w").write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>" + xml + "</map>")
    subprocess.run(["adb", "push", "/tmp/p.xml", "/data/local/tmp/p.xml"], capture_output=True)
    sh(f"P=/data/data/{ME}/shared_prefs; mkdir -p $P; cat /data/local/tmp/p.xml > $P/tamana.xml; chown -R $(stat -c %u:%g /data/data/{ME}) $P; chmod 660 $P/tamana.xml; restorecon -R $P"); restart()
BASE = "<boolean name='split' value='true' /><boolean name='saved_free' value='true' />"
def feed(n=4):
    clear(); t = Touch()
    for _ in range(n): t.up().wait(300)
    t.wait(600).go(); return has(logs(), "FEED")
def errs():
    e = re.findall(r'name="error">(.*?)</string>', sh(f"cat {PREFS}"), re.S); return e[0][:700] if e else ""
def crashes():
    l = sh("logcat -d -b crash").splitlines(); i = [k for k, x in enumerate(l) if "FATAL" in x or "Fatal signal" in x]; print("   crash log:", [x[-160:] for k in i[:3] for x in l[k:k + 5]]); return [x[-220:] for x in l if ME in x or "tamana" in x][:4]

def works(when):
    home(); open_(IG, "home"); n = feed(); row(f"{when}: home feed stays blocked", n, n == 0)
    home(); open_(IG, "chat", 300); clear(); Touch().tap(*d.REEL).wait(1500).up().wait(200).up().wait(1200).go(); l = logs()
    row(f"{when}: a friend's reel is locked", l[:4], has(l, "SCREEN reel") == 1 and pages(l) == 0)

def update():
    """From 2.2.5 with everything filled in, to this one."""
    if not os.path.exists("out/old.apk"): return
    sh(f"am force-stop {ME}"); subprocess.run(["adb", "uninstall", ME], capture_output=True)
    print("   old:", subprocess.run(["adb", "install", "-g", "out/old.apk"], capture_output=True, text=True).stdout.strip())
    now = int(sh("date +%s")) * 1000
    prefs(BASE + f"""<boolean name="on_youtube" value="true" /><boolean name="on_facebook_feed" value="true" /><long name="off_tiktok" value="{now - 5}" /><long name="off_x_home" value="{now + 86400000}" />
    <string name="note">Tama na 🥺 “tulog na” &amp; &lt;b&gt;</string><string name="st_mode">bank</string><int name="st_at" value="1290" /><long name="st_ready" value="1" /><long name="st_day" value="{now - 3600000}" /><long name="st_used" value="600000" /><string name="st_key">AAAA-BBBB-CCCC-DDDD</string><string name="st_code">2020-01-01</string>
    <int name="feeds_2020-01-01" value="4" /><string name="home_look">1080,2400,500,2000,100,2000,2400,0,0,0,0,0</string>""")
    open_(IG, "home"); a = sh(f"cat {PREFS}")
    print("   new:", subprocess.run(["adb", "install", "-r", "-g", "out/tamana.apk"], capture_output=True, text=True).stdout.strip()); time.sleep(6)
    b = sh(f"cat {PREFS}")
    keep = lambda x: {k: v for k, v in re.findall(r'name="((?:on_|off_|note|st_)[^"]*)"(.*?)(?=<(?:int|long|string|boolean|/map))', x, re.S)}
    A, B = keep(a), keep(b); lost = {k: (A[k], B.get(k)) for k in A if A[k] != B.get(k)}; row("update from 2.2.5: settings that changed", lost, not lost and len(A) > 8)
    works("right after the update, without opening the app")

def kills():
    prefs(BASE + "<string name='note'>keep me</string>"); open_(IG, "home")
    for i in range(8):
        sh(f"kill -9 $(pidof {ME})"); time.sleep(.3 + i % 3)
    time.sleep(25); row("killed 8 times: it is running again", sh(f"pidof {ME}").strip(), bool(sh(f"pidof {ME}").strip()))
    row("killed 8 times: the note survived", "keep me" in sh(f"cat {PREFS}"), "keep me" in sh(f"cat {PREFS}")); works("after being killed")

def disk():
    prefs(BASE + "<string name='note'>keep me</string>")
    sh("dd if=/dev/zero of=/data/fill bs=1m 2>/dev/null; dd if=/dev/zero of=/data/fill2 bs=1k 2>/dev/null", 400); print("   free:", sh("df /data | tail -1").strip())
    n = None; big = "z" * 90
    try: open_(IG, "home"); n = feed(); open_(IG, "chat"); Touch().up().wait(300).up().go()
    finally: sh("rm -f /data/fill /data/fill2")
    row("full disk: feed", n, n == 0); time.sleep(1); sh(f"am force-stop {ME}"); x = sh(f"cat {PREFS} {PREFS}.bak"); print("   files:", sh(f"ls /data/data/{ME}/shared_prefs").split()); row("full disk: settings survived", x[:300] if "keep me" not in x else "yes", "keep me" in x); restart()

def toggling():
    prefs(BASE)
    for i in range(6): guard(False); time.sleep(.25); guard(); time.sleep(.35)
    time.sleep(4); works("switched off and on 6 times fast"); home(); time.sleep(2); row("switched off and on: windows on the home screen", windows(), windows() == 0)

def rotate():
    sh("settings put system accelerometer_rotation 0")
    for name, screen in (("home feed", "home"), ("reel", "chat")):
        home(); open_(IG, screen, 300)
        if screen == "chat": Touch().tap(*d.REEL).wait(1500).go()
        clear(); sh("settings put system user_rotation 1"); time.sleep(3); shot("side-" + screen); l = logs(); o = [x.split(" ")[-2:] for x in l if "ORIGIN" in x]
        w, h = map(int, o[-1]) if o else (H, W); clear(); t = Touch()
        for _ in range(3): t.swipe(w * .5, h * .8, w * .5, h * .3).wait(300)
        t.wait(600).go(); l = logs(); row(f"turned sideways ({w}x{h}): {name}", l[:4], pages(l) == 0 and has(l, "FEED") == 0)
        sh("settings put system user_rotation 0"); time.sleep(2.5); clear(); t = Touch()
        for _ in range(3): t.up().wait(300)
        t.wait(600).go(); l = logs(); row(f"and turned back: {name}", l[:4], pages(l) == 0 and has(l, "FEED") == 0)
    home(); time.sleep(2); row("rotation: windows left behind", ours(), not ours())

def sleep():
    home(); open_(IG, "home"); sh("input keyevent 223"); time.sleep(3); sh("input keyevent 224; wm dismiss-keyguard; input keyevent 82"); time.sleep(1); n = feed(); row("screen off and on: home feed", n, n == 0)
    home(); open_(IG, "chat", 300); Touch().tap(*d.REEL).wait(1500).go(); sh("input keyevent 223"); time.sleep(3); sh("input keyevent 224; wm dismiss-keyguard; input keyevent 82"); time.sleep(.6); clear(); Touch().up().wait(300).up().wait(900).go(); row("screen off and on: friend's reel", logs()[:4], pages(logs()) == 0)

def shade():
    home(); open_(IG, "chat", 300); Touch().tap(*d.REEL).wait(1500).go(); print("   windows on the reel:", windows())
    sh("cmd statusbar expand-notifications"); time.sleep(1.5); shot("shade"); row("notification shade over a reel: our windows in the way", ours(), not ours())
    sh("cmd statusbar collapse"); time.sleep(.5); clear(); Touch().up().wait(250).up().wait(900).go(); row("shade closed again: reels that slipped through", logs()[:4], pages(logs()) == 0)
    home(); open_(IG, "home"); sh("input keyevent 187"); time.sleep(1.5); shot("recents"); row("recent apps: our windows in the way", ours(), not ours()); home()

def keyboard(): return "mInputShown=true" in sh("dumpsys input_method")
def chat_ready():
    """A fresh chat, full height, with no keyboard left over from the last try. A leftover one squeezes the stand-in app, and then the tap misses the message box."""
    home(); sh(f"am force-stop {IG}")
    for _ in range(20):
        if not keyboard(): break
        time.sleep(.5)
    for _ in range(4):
        clear(); open_(IG, "chat"); time.sleep(.6); o = [list(map(int, x.split(" ")[-3:])) for x in logs() if "ORIGIN" in x]
        if o and o[-1][0] + o[-1][2] == H and not keyboard(): return True
    print("   the chat never opened at full height", o, "keyboard", keyboard()); return False
def typing():
    sh("settings put secure show_ime_with_hard_keyboard 1"); out = {}; unready = 0
    guard(False); chat_ready(); Touch().tap(W * .5, H - BAR / 2).wait(4000).go()   # The very first time, the keyboard itself is slow to start.
    for on in (False, True):
        guard(on); time.sleep(3); got = []
        for wait in (600, 600, 900, 900, 1500, 1500, 2500, 2500):
            unready += not chat_ready(); clear(); y = H - BAR / 2; kb = H - 150 * DP
            t = Touch().tap(W * .5, y).wait(wait)
            for i in range(10): t.tap(W * (.15 + .07 * i), kb, 45).wait(75)
            t.wait(900).go(); l = [x for x in logs() if "TYPED" in x]; n = int(l[-1].split("TYPED ")[1].split(" ")[0]) if l else 0; got.append(n)
            if on and n < 9: print("   lost letters", wait, n, why())
        out[on] = got
    row("typing: the phone itself takes the letters, so the next check means something", (out[False], unready), sum(out[False]) >= 60 and not unready)
    row("typing 10 letters fast after tapping the message box: letters without us, and with us", (out[False], out[True]), sum(out[True]) >= sum(out[False]) - 4)

def hand(): return [y.split("HAND", 1)[1].split(": ", 1)[-1] for y in sh("logcat -d -s HAND:I").splitlines() if "HAND" in y][:9]
def taps():
    guard(); time.sleep(3); home(); open_(IG, "chat", 300); Touch().tap(*d.REEL).wait(2500).go(); clear(); t = Touch()
    for i in range(30): t.tap(W * (.3 + .013 * i), H * (.3 + .01 * i), 50).wait(700)
    t.wait(900).go(); n = has(logs(), "SINGLE"); row("30 single taps on a locked reel: arrived", (n, has(logs(), "DOUBLE"), has(logs(), "CANCEL")), 29 <= n <= 30)
    got = 0
    for i in range(12): home(); open_(IG, "home"); time.sleep(1); o = [x.split(" ")[-3] for x in logs() if "ORIGIN" in x]; clear(); Touch().tap(W * .12, int((o or [d.TOP])[-1]) + BAR + 50 * DP).wait(1200).go(); got += has(logs(), "TAP story")
    row("a story opens on the first tap, 12 tries", got, got == 12)

def again():
    """The same app left open the whole time, page after page."""
    for on in (False, True):
        guard(on); time.sleep(3); home(); sh(f"am force-stop {IG}"); got = []
        for k, (screen, word) in enumerate([("chat", "CHAT"), ("profile", "PROFILE")] * 4):
            home(); open_(IG, screen, 300, "--ei touches 1"); time.sleep(1); clear(); t = Touch()
            for _ in range(4): t.up().wait(400)
            t.wait(600).go(); n = has(logs(), word); got.append(n)
            if n < 9: print("    round", k, screen, n, "hand", hand(), "why", why(), "ours", ours(), "raw", len(sh("logcat -d").splitlines()), [x[-90:] for x in sh("logcat -d").splitlines() if "chatty" in x or "Dropp" in x or "Dropping" in x][:4])
        row(f"guard {'on' if on else 'off'}: page after page in one sitting", got, min(got) > 8)

def basics():
    for on in (False, True):
        guard(on); time.sleep(3)
        for screen, word in (("chat", "CHAT"), ("profile", "PROFILE")):
            home(); sh(f"am force-stop {IG}"); open_(IG, screen, 300, "--ei touches 1"); time.sleep(1); clear(); t = Touch()
            for _ in range(4): t.up().wait(400)
            t.wait(600).go(); n = has(logs(), word); row(f"guard {'on' if on else 'off'}: a {screen} scrolls", n, n > 0); print("    hand", hand()); print("    why", why()); print("    ours", ours())
        ok = []
        for _ in range(4):
            home(); open_(IG, "home"); time.sleep(1); o = [x.split(" ")[-3] for x in logs() if "ORIGIN" in x]; clear(); Touch().tap(W * .12, int((o or [d.TOP])[-1]) + BAR + 50 * DP).wait(900).go(); ok.append(has(logs(), "TAP story"))
        row(f"guard {'on' if on else 'off'}: tapping a story, 4 times", ok, sum(ok) == 4); print("    why", why(), ours())

def ending():
    now = int(sh("date +%s")) * 1000; day = (now - 14400000) // 86400000 * 86400000 + 14400000
    prefs(BASE + f"<string name='st_mode'>bank</string><long name='st_ready' value='1' /><long name='st_day' value='{day}' /><long name='st_since' value='{now - 3600000 + 32000}' />")
    open_(IG, "home"); a = feed(3); time.sleep(max(0, 34 - (int(sh("date +%s")) - now / 1000))); time.sleep(3); b = feed(); row("scroll time ends in the middle of the feed: before, after", (a, b), a > 0 and b == 0)
    now = int(sh("date +%s")) * 1000; prefs(BASE + f"<string name='st_mode'>bank</string><long name='st_ready' value='1' /><long name='st_day' value='{day}' /><long name='st_since' value='{now - 3600000 + 30000}' />")
    open_(IG, "home"); sh("input keyevent 223"); time.sleep(36); sh("input keyevent 224; wm dismiss-keyguard; input keyevent 82"); time.sleep(1.2); b = feed(); row("scroll time ends while the screen is off", b, b == 0)

def other_half():
    """Split screen: go back and forth between the feed and the other half."""
    if API < 31:
        prefs(BASE); g = tile(f"{IG}{'/ph.tamana.bench.Fake'} --es screen home", "com.android.settings/.Settings")
        if not g: row("split screen, switching sides: the phone split", None, False); return
        (x0, y0, r, b), low = g; got = []
        for _ in range(5): clear(); Touch().tap(W * .97, (low[1] + low[3]) / 2).wait(900).swipe(W / 2, y0 + (b - y0) * .85, W / 2, y0 + (b - y0) * .4).wait(900).go(); got.append(has(logs(), "FEED"))
        shot("half2"); row("split screen, switching sides 5 times: feed swipes that got through", got, sum(got) == 0); sh("am force-stop com.android.settings"); sh("am force-stop " + IG); home(); return
    prefs(BASE); sh("am start -n com.android.settings/.Settings"); time.sleep(2); sh(f"am start -n {IG}/ph.tamana.bench.Fake --es screen home"); time.sleep(2)
    t = re.findall(r"taskId=(\d+): com\.android\.settings", sh("am stack list")); print("   tasks", t)
    if not t: row("split screen, switching sides: the other app opened", "no", False); return
    sh(f"dumpsys activity service SystemUIService WMShell splitscreen moveToSideStage {t[0]} 0"); time.sleep(2); clear(); sh(f"am start -n {IG}/ph.tamana.bench.Fake --es screen home"); time.sleep(2.5); shot("half")
    o = [list(map(int, x.split(" ")[-4:])) for x in logs() if "ORIGIN" in x]
    if not o or o[-1][3] > H * .8: row("split screen, switching sides: the phone split", o, False); return
    x0, y0, w, h = o[-1]; other = H * .25 if y0 > H * .3 else H * .75; clear(); t = Touch()
    got = []
    for _ in range(5): clear(); Touch().tap(W * .97, other).wait(900).swipe(W / 2, y0 + h * .75, W / 2, y0 + h * .3).wait(900).go(); got.append(has(logs(), "FEED"))
    print("    each time", got, "window", o[-1], ours(), why())
    clear(); t = Touch()
    for _ in range(3): t.tap(W * .97, other).wait(900).swipe(W / 2, y0 + h * .75, W / 2, y0 + h * .3).wait(900)
    t.go(); shot("half2"); row("split screen, switching sides 5 times: feed swipes that got through", has(logs(), "FEED"), has(logs(), "FEED") == 0)
    sh("am force-stop com.android.settings"); sh("am force-stop " + IG)

def myself():
    """Tama Na's own screen."""
    prefs(BASE)
    for scale in ("1.0", "2.0"):
        sh(f"settings put system font_scale {scale}"); time.sleep(1); sh(f"am force-stop {ME}"); restart(); sh(f"am start -n {ME}/.MainActivity"); time.sleep(4); shot(f"own-{scale}"); Touch().up().wait(700).go(); time.sleep(.5); shot(f"own-{scale}-down")
    sh("settings put system font_scale 1.0"); sh("logcat -b crash -c"); o = sh(f"monkey -p {ME} --throttle 30 --pct-syskeys 0 --pct-majornav 10 -s 11 2500 2>&1", 300); print("   monkey:", o.strip().splitlines()[-1][:100]); home(); restart()
    w = [l[-260:] for l in sh("logcat -d").splitlines() if "chromium" in l and ("Uncaught" in l or "SyntaxError" in l)]; row("errors on its own screen", w[:3], not w)

def long_run():
    home(); a = sh(f"dumpsys meminfo {ME} | grep -E 'TOTAL|Views'"); 
    for i in range(12):
        open_(IG, "home", 0); open_(IG, "chat", 0); Touch().tap(*d.REEL).wait(900).up().wait(500).go(); open_(X, "clip", 0); Touch().up().wait(700).go(); home()
    time.sleep(2); b = sh(f"dumpsys meminfo {ME} | grep -E 'TOTAL|Views'"); f = lambda x: int((re.findall(r"TOTAL\D+(\d+)", x) or [0])[0]) // 1024
    row("memory after 12 rounds of everything (MB)", (f(a), f(b)), f(b) < f(a) + 25); row("windows left behind", ours(), not ours())

def go():
    guard(); time.sleep(3); open_(IG, "chat"); was = None
    for _ in range(6):   # Just after a start the bar at the bottom can still be changing, so measure until two in a row agree.
        clear(); open_(IG, "chat"); origin()
        if d.H == was: break
        was = d.H
    d.REEL = (W * .5, d.TOP + BAR + 220 * DP); d.FULL = H
    globals()["H"] = d.H; sh("logcat -b crash -c"); print("api", API, "size", W, d.H, "top", d.TOP)
    for f in ((taps,) if os.environ.get("PART") == "basics" else (typing,) if os.environ.get("PART") == "typing" else (basics, other_half, shade, rotate) if os.environ.get("PART") == "some" else (taps, basics, update, kills, disk, toggling, rotate, sleep, shade, typing, ending, other_half, long_run, myself)): print("--", f.__name__, flush=True); step(f)
    row("crashes", crashes(), not crashes()); row("swallowed errors", errs() or "none", not errs())
    print(f"\n{len(d.rows) - len(d.fails)} of {len(d.rows)} fine"); [print("  NOT TESTED:", *s) for s in d.skips]
go()
finish()
