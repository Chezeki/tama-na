"""Split screen: a feed in either half, a feed in both, and harmless apps that must be left alone."""
import os, struct
import drive as d
from drive import *
BRAVE, OPERA, F = "com.brave.browser", "com.opera.browser", "/ph.tamana.bench.Fake"
FEED, PLAIN = "instagram.com/reels/", "example.org"
def app(p, screen, extra=""): return f"{p}{F} --es screen {screen} --ei jank 300 {extra}"
def use(what): sh("am start -n " + what); time.sleep(2.5)   # Opens a page in its half and makes that the half in use.
def why(): return [y.split("WHY", 1)[1].split(": ", 1)[-1][:80] for y in sh("logcat -d -s WHY:I").splitlines() if " ms after " in y][-8:]
def swipes(r, n=3, t=None):
    t = t or Touch(); x, y, h = (r[0] + r[2]) / 2, r[1], r[3] - r[1]
    for _ in range(n): t.swipe(x, y + h * .8, x, y + h * .35, 120).wait(350)
    return t
def moved(r, word, n=3): clear(); swipes(r, n).wait(500).go(); return has(logs(), word)
def focus(): return (re.findall(r"mCurrentFocus=.*? ([\w.]+)/", sh("dumpsys window")) or ["?"])[-1]
def button(r):
    """The middle of the yellow button on a cover: the lowest wide band of that colour in this half."""
    b = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout; w, h = struct.unpack("<II", b[:8]); o = len(b) - w * h * 4; best = []
    for y in range(max(0, r[1]), min(h, r[3])):
        line = b[o + y * w * 4:o + (y + 1) * w * 4]
        if sum(line[i:i + 3] == b"\xff\xc2\x2e" for i in range(0, len(line), 16)) > w / 4 * .15: best.append(y)
    return sum(best) / len(best) if best else None
def split(name, a, b):
    got = tile(a, b)
    if not got: row(f"{name}: the phone split its screen", None, False)
    return got
def back(name, r):
    y = button(r); clear()
    if y is None: row(name, "no button found", False); shot("nobutton"); return
    Touch().tap((r[0] + r[2]) / 2, y).wait(2200).go(); l = logs(); shot("back")
    row(name, l, has(l, "BACK from " + FEED) == 1 and has(l, "BACK") == 1 and has(l, "SCREEN example.org") == 1)

def turn(): sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(4)
def sideways(g):
    """The same two halves with the phone on its side: next to each other, or above each other on phones that keep it that way. The usual tool that swipes lets the phone turn back up when it is done, so this uses another one."""
    def swipe(r): x, y, h = int((r[0] + r[2]) / 2), r[1], r[3] - r[1]; clear(); sh("; sleep .4; ".join([f"input swipe {x} {int(y + h * .8)} {x} {int(y + h * .35)} 120"] * 3)); time.sleep(.7); return logs()
    use(app(IG, "home")); use(app(BRAVE, PLAIN)); turn(); a, b = where(IG), where(BRAVE); print("   sideways halves", a, b); shot("side-split")
    row("sideways: both halves are there", (a, b), bool(a and b and a != b and max(a[2], b[2]) > max(a[3], b[3])))
    if a and b:
        turn(); use(app(IG, "home")); use(app(BRAVE, PLAIN)); n = has(swipe(a), "FEED"); row("sideways: Instagram's feed beside a harmless page in use", n, n == 0)
        svc = sh("settings get secure enabled_accessibility_services").strip(); sh("settings put secure enabled_accessibility_services x/y"); turn(); use(app(BRAVE, PLAIN)); l = swipe(b); free = has(l, "BRAVE"); print("   without Tama Na:", l[:8], "in use:", focus()); sh("settings put secure enabled_accessibility_services " + svc); time.sleep(5)
        if not free: skip("sideways", "swipes do not reach the apps, with or without Tama Na"); sh("settings put system user_rotation 0"); return
        turn(); use(app(BRAVE, PLAIN)); l = swipe(b); n = has(l, "BRAVE"); print("   ", l[:8], why(), ours(), "in use:", focus()); row("sideways: the harmless page scrolls", n, n >= 2)
        turn(); use(app(BRAVE, FEED)); x = has(swipe(a), "FEED"); y = has(swipe(b), "BRAVE"); shot("side-split2"); row("sideways: a feed in both halves", (x, y), x + y == 0)
        turn(); use(app(IG, "chat")); use(app(BRAVE, PLAIN)); x = has(swipe(a), "CHAT"); y = has(swipe(b), "BRAVE"); row("sideways: a chat and a harmless page both scroll", (x, y), x >= 2 and y >= 2)
        use(app(IG, "home")); sh("settings put system accelerometer_rotation 0; settings put system user_rotation 0"); time.sleep(4); a = where(IG); n = moved(a, "FEED") if a else None; row("turned back up: Instagram's feed", (a, n), n == 0)
    sh("settings put system user_rotation 0"); [sh("am force-stop " + p) for p in (IG, BRAVE)]; home(); gone(); row("sideways: windows left behind", windows(), windows() == 0)

def main():
    print("api", sh("getprop ro.build.version.sdk").strip(), "size", W, H)
    # A feed in the half they are not using, next to a harmless page.
    g = split("Instagram beside a browser", app(IG, "home"), app(BRAVE, PLAIN))
    if g and os.environ.get("PART") == "sideways": return sideways(g)
    if g:
        up, low = g; shot("split-1"); print("   in use:", focus(), why())
        n = moved(up, "FEED"); row("Instagram's feed beside a harmless page in use", n, n == 0)
        use(app(BRAVE, PLAIN)); n = moved(low, "BRAVE"); row("the harmless page still scrolls", n, n >= 2)
        clear(); t = Touch()
        for _ in range(4): swipes(low, 1, t).wait(150); swipes(up, 1, t).wait(150)
        t.wait(600).go(); l = logs(); row("going back and forth: feed, page, sent back", (has(l, "FEED"), has(l, "BRAVE"), has(l, "BACK")), has(l, "FEED") == 0 and has(l, "BRAVE") >= 3 and has(l, "BACK") == 0)
        use(app(BRAVE, FEED)); a, b = moved(up, "FEED"), moved(low, "BRAVE"); shot("split-2"); row("a feed in both halves: what moved", (a, b), a + b == 0)
        use(app(IG, "chat")); n = moved(low, "BRAVE"); shot("split-3"); row("a browser feed beside a chat in use", n, n == 0)
        n = moved(up, "CHAT"); row("the chat still scrolls", n, n >= 2)
        use(app(IG, "chat")); print("   in use:", focus()); back("Go back on the half not in use", low); print("   in use after:", focus(), why())
        n = moved(low, "BRAVE"); row("and that half works again", n, n >= 2)
        use(app(BRAVE, FEED)); back("Go back on the half in use", low)
        use(app(IG, "chat")); use(app(BRAVE, PLAIN)); time.sleep(1); a, b = moved(up, "CHAT"), moved(low, "BRAVE"); row("a chat and a harmless page: both scroll", (a, b), a >= 2 and b >= 2)
        # The lock on a friend's reel, tapped while the other half is in use.
        use(app(BRAVE, PLAIN)); x = (up[0] + up[2]) / 2; use(app(IG, "chat")); clear(); swipes(up, 3, Touch().tap(x, up[1] + d.TOP + BAR + 200 * DP).wait(1200)).wait(700).go(); l = logs()
        row("a friend's reel beside a harmless page", l[:5], has(l, "SCREEN reel") == 1 and pages(l) == 0)
    g = split("two browsers", app(BRAVE, FEED, "--ei slide 7000"), app(OPERA, PLAIN))
    if g:
        up, low = g; clear(); use(app(BRAVE, FEED, "--ei slide 5000")); use(app(OPERA, PLAIN)); time.sleep(4); print("   bar gone:", has(logs(), "SLID"), "in use:", focus())
        a, b = moved(up, "BRAVE"), moved(low, "OPERA"); shot("split-4"); row("two browsers, each its own address, one without its bar", (a, b), a == 0 and b >= 2)
    g = split("X beside a browser", app(X, "home"), app(BRAVE, PLAIN))
    if g:
        up, low = g; print("   in use:", focus(), why()); n = moved(up, "TIMELINE"); shot("split-5"); row("X's timeline beside a harmless page", n, n <= 1)
        use(app(BRAVE, PLAIN)); n = moved(low, "BRAVE"); row("the page beside X still scrolls", n, n >= 2)
    g = split("a browser beside the phone's settings", app(BRAVE, FEED), "com.android.settings/.Settings")
    if g:
        up, low = g; print("   in use:", focus()); n = moved(up, "BRAVE"); row("a browser feed beside an app Tama Na doesn't know", n, n == 0)
        sh("am start -n com.android.settings/.Settings"); time.sleep(2); back("Go back there too", up)
    for p in (IG, X, BRAVE, OPERA, "com.android.settings"): sh("am force-stop " + p)
    home(); gone(); n = windows(); row("windows left behind on the home screen", (n, ours() if n else ""), n == 0)
    p = sh(f"cat /data/data/{ME}/shared_prefs/tamana.xml"); e = re.findall(r'name="error">(.*?)</string>', p, re.S); row("swallowed errors", e[0][:900] if e else "none", not e)
    print(f"\n{len(rows) - len(fails)} of {len(rows)} fine"); [print("  needs a look:", f) for f in fails]
if __name__ == "__main__": clear(); open_(IG, "chat"); origin(); main(); finish()
