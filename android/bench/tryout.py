"""The test version next to the released app, the way it goes on a real phone: both installed, one of them switched on."""
import drive as d
from drive import *
NEW = "ph.tamana.app.test"
def on(*pkgs): sh("settings put secure enabled_accessibility_services x/y"); time.sleep(2); sh("settings put secure enabled_accessibility_services " + ":".join(p + "/ph.tamana.app.GuardService" for p in pkgs) + "; settings put secure accessibility_enabled 1"); time.sleep(5)
def put(f): return subprocess.run(["adb", "install", "-g", f], capture_output=True, text=True).stdout.strip()[-60:]
def feed(): home(); open_(IG, "home"); clear(); t = Touch(); [t.up().wait(300) for _ in range(4)]; t.wait(600).go(); return has(logs(), "FEED")
def chat(): home(); open_(IG, "chat"); time.sleep(1); clear(); t = Touch(); [t.up(140).wait(400) for _ in range(3)]; t.go(); return has(logs(), "CHAT")
def reel(): home(); open_(IG, "chat", 300); time.sleep(1); clear(); Touch().tap(*d.REEL).wait(1500).up().wait(200).up().wait(1200).go(); l = logs(); return has(l, "SCREEN reel"), pages(l)
def main():
    subprocess.run(["adb", "uninstall", ME], capture_output=True)
    a, b = put("out/released.apk"), put("../out/TamaNa-Test.apk"); p = sh("pm list packages ph.tamana").split()
    row("the released app and the test version, both installed", (a, b, p), len(p) == 2 and "Success" in a and "Success" in b)
    n = feed(); row("neither switched on: the feed moves", n, n >= 3)
    on(NEW); row("only the test version on: feed, chat, a friend's reel", x := (feed(), chat(), reel()), x[0] == 0 and x[1] >= 2 and x[2] == (1, 0))
    sh(f"am start -n {NEW}/ph.tamana.app.MainActivity"); time.sleep(4); shot("test-own"); home(); time.sleep(2); row("windows left on the home screen", windows(), windows() == 0)
    on(ME, NEW); row("both on by mistake: feed, chat, a friend's reel", x := (feed(), chat(), reel()), x[0] == 0 and x[1] >= 2 and x[2] == (1, 0)); home(); time.sleep(3); row("both on: windows left on the home screen", windows(), windows() == 0)
    subprocess.run(["adb", "uninstall", NEW], capture_output=True); on(ME); row("test version removed, released app on again: feed", n := feed(), n == 0)
    crash = [l for l in sh("logcat -d -b crash").splitlines() if "tamana" in l]; row("crashes", crash[:3], not crash)
if __name__ == "__main__": clear(); open_(IG, "chat"); clear(); open_(IG, "chat"); origin(); d.REEL = (W * .5, d.TOP + BAR + 220 * DP); main(); finish()
