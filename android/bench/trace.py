"""Adds times to the test copy of Tama Na: when a lock was asked for, laid out, drawn, and first felt a finger."""
import sys
def sub(name, *pairs):
    p = sys.argv[1] + "/" + name; s = open(p).read()
    for a, b in pairs:
        if a not in s: print("trace: not found:", a[:50])
        s = s.replace(a, b, 1)
    open(p, "w").write(s)
T = 'android.util.Log.i("TIME", SystemClock.uptimeMillis() + " '
sub("Shield.java",
    ("Kind k, int top, int bottom, String title, String line, String button, boolean sideways) {", "Kind k, int top, int bottom, String title, String line, String button, boolean sideways) {\n" + T + 'show " + k);'),
    ("            if (view == null || view.getHeight() == 0) return;", "            if (view == null || view.getHeight() == 0) return;\n" + T + 'laid out");'),
    ("        @Override public boolean onTouchEvent(MotionEvent e) {\n            if (e.getActionMasked() == MotionEvent.ACTION_DOWN)", "        @Override public boolean onTouchEvent(MotionEvent e) {\n            if (e.getActionMasked() != 2) " + T + 'lock felt " + e.getActionMasked() + " from " + e.getEventTime() + " x " + (int) e.getRawX());\n            if (e.getActionMasked() == MotionEvent.ACTION_DOWN)'),
    ("        @Override protected void onDraw(Canvas c) {\n            if (hole", "        @Override protected void onDraw(Canvas c) {\n            " + T + 'lock drawn");\n            if (hole'))
sub("GuardService.java",
    ("            dispatch.invoke(this, build.invoke(b), null, null);", T + 'own touch sent");\n            dispatch.invoke(this, build.invoke(b), null, null);\n' + T + 'own touch call back");'))
