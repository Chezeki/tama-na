package ph.tamana.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Path;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** Watches the four apps, asks Rules what to do, and does it. */
public final class GuardService extends AccessibilityService implements Shield.Host {
    static volatile GuardService live;

    private static final int QUICK = 40, GAP = 120, HEARTBEAT = 450, IDLE = 900, GRACE = 1300, FADE = 130;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private HandlerThread thread, fastThread;
    private Handler scanner, fast;
    private Shield shield;
    private Store store;

    // Written by the scanner thread, read by both.
    private volatile boolean shielded;
    private volatile Rules.Decision now = new Rules.Decision();
    private volatile String activity = "";
    private volatile long lastChat = -100000;
    private volatile String lastPkg = "";
    private boolean chatPass;
    private String lastWhy = "", from = "";
    private volatile int shieldTop, shieldBottom;
    private volatile long rest = GAP;
    private boolean hushed;
    private volatile int[] guard;
    private volatile long hitAt, lastProbe;
    private volatile boolean muted, rowStuck;
    private boolean ytSeen;
    private String ytPkg = "";
    private long scanStart, whySince, lastGuardTap;
    private long lastCount, lastJump, lastRewind;
    private int jumps, rewinds, firstPage = -1;
    private View grab;

    @Override protected void onServiceConnected() {
        store = new Store(this);
        shield = new Shield(this, this);
        thread = new HandlerThread("scan"); thread.start();
        scanner = new Handler(thread.getLooper());
        fastThread = new HandlerThread("probe"); fastThread.start();
        fast = new Handler(fastThread.getLooper());
        live = this;
        poke(0);
    }

    @Override public void onInterrupt() { }

    @Override public boolean onUnbind(android.content.Intent i) { stopAll(); return super.onUnbind(i); }
    @Override public void onDestroy() { stopAll(); super.onDestroy(); }

    private void stopAll() {
        live = null;
        if (scanner != null) scanner.removeCallbacksAndMessages(null);
        if (thread != null) thread.quitSafely();
        if (fast != null) fast.removeCallbacksAndMessages(null);
        if (fastThread != null) fastThread.quitSafely();
        guard = null;
        if (shield != null) shield.clearAll();
        dropGrab();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (scanner == null || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString();
        String app = Rules.appFor(pkg);
        int type = e.getEventType();
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !pkg.equals(getPackageName())) {
            String cls = e.getClassName() == null ? "" : e.getClassName().toString();
            if (app != null && cls.contains("Activity")) activity = cls;
            if (!pkg.equals(lastPkg) && !pkg.equals("com.android.systemui") && !pkg.equals("android") && !pkg.contains("intentresolver") && !pkg.contains("inputmethod") && !pkg.contains("honeyboard")) {
                lastChat = Rules.CHATS.contains(lastPkg) ? SystemClock.uptimeMillis() : -100000;
                lastPkg = pkg;
            }
        }
        if (app == null && !shielded && guard == null) return;   // Any other app: look no further.
        if (app != null && !shielded && Rules.players(app).length > 0) probeSoon(app, pkg);
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) pageTurned(e);
        // A new screen gets a fast look. Constant small changes, like a playing video, get a slower one.
        poke(type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ? QUICK : rest);
    }

    private synchronized void probeSoon(final String app, final String pkg) {
        if (fast.hasMessages(2)) return;
        android.os.Message m = android.os.Message.obtain(fast, new Runnable() { @Override public void run() {
            lastProbe = SystemClock.uptimeMillis();
            try { probe(app, pkg); } catch (RuntimeException e) { fail(e); }
        } });
        m.what = 2;
        fast.sendMessageAtTime(m, Math.max(SystemClock.uptimeMillis(), lastProbe + 80));
    }

    /**
     * Reading a whole screen takes long enough to sneak in one swipe. So look for just the reel player,
     * lock at once, and let the full scan decide what it really is.
     */
    private void probe(String app, String pkg) {
        if (shielded || !store.on(app)) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return;
        Point size = new Point();
        ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealSize(size);
        for (String id : Rules.players(app)) {
            List<AccessibilityNodeInfo> hits = root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + id);
            if (hits == null) continue;
            for (AccessibilityNodeInfo n : hits) {
                final Rect r = new Rect(); n.getBoundsInScreen(r);
                if (!n.isVisibleToUser() || r.height() < size.y / 2 || r.width() < size.x * 0.6f || r.left > size.x * 0.4f || r.right < size.x * 0.6f) continue;
                if (muted || shielded) return;
                hitAt = SystemClock.uptimeMillis();
                shieldTop = Math.max(0, r.top); shieldBottom = Math.min(size.y, r.bottom);
                shielded = true;
                final int top = shieldTop, bottom = shieldBottom;
                ui.post(new Runnable() { @Override public void run() {
                    if (live != null && shielded) shield.show(Rules.Kind.LOCK, top, bottom, "Tama na.", "Just this one", null, true);
                } });
                poke(0);
                return;
            }
        }
        muted = false;   // No player on screen, so the next one counts again.
    }

    private void setGuard(final int[] r) {
        if (java.util.Arrays.equals(r, guard)) return;
        guard = r;
        ui.post(new Runnable() { @Override public void run() { if (live != null) shield.guard(guard); } });
    }

    @Override public void guardTapped() {
        long t = SystemClock.uptimeMillis();
        if (t - lastGuardTap < 2500) return;
        lastGuardTap = t;
        store.count("feeds");
        Toast.makeText(this, "youtube".equals(Rules.appFor(lastPkg)) ? "No Shorts. Tama na." : "No Reels. Tama na.", Toast.LENGTH_SHORT).show();
    }

    /** Backstop: if a locked reel somehow moves on to the next one, go back. */
    private void pageTurned(AccessibilityEvent e) {
        if (now.kind != Rules.Kind.LOCK || now.why.equals("Explore")) { firstPage = -1; return; }
        CharSequence c = e.getClassName();
        if (c == null || !c.toString().contains("ViewPager") || e.getFromIndex() < 0) return;
        if (firstPage < 0) firstPage = e.getFromIndex();
        else if (e.getFromIndex() > firstPage) { firstPage = -1; performGlobalAction(GLOBAL_ACTION_BACK); }
    }

    private long due;

    /** One scan is queued at a time. A sooner request moves it up. */
    private synchronized void poke(long wait) {
        if (scanner == null) return;
        long at = SystemClock.uptimeMillis() + wait;
        if (scanner.hasMessages(1)) {
            if (due <= at) return;
            scanner.removeMessages(1);
        }
        due = at;
        android.os.Message m = android.os.Message.obtain(scanner, scan);
        m.what = 1;
        scanner.sendMessageAtTime(m, at);
    }

    private final Runnable scan = new Runnable() {
        @Override public void run() {
            long start = scanStart = SystemClock.uptimeMillis();
            try { look(); } catch (RuntimeException e) { fail(e); setGuard(null); clear(); }
            // Spend at most about a fifth of the time looking, so the battery survives.
            rest = Math.max(GAP, Math.min(700, (SystemClock.uptimeMillis() - start) * 4));
        }
    };

    private void fail(Throwable e) {
        StringBuilder b = new StringBuilder(e.toString());
        StackTraceElement[] st = e.getStackTrace();
        for (int i = 0; i < Math.min(8, st.length); i++) b.append("\n  at ").append(st[i]);
        store.setError(b.toString());
    }

    /** If a feed is stuck behind the cover, stop its sound by asking Android for the speaker. */
    private void hush(boolean on) {
        if (on == hushed) return;
        hushed = on;
        android.media.AudioManager a = (android.media.AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (on) a.requestAudioFocus(null, android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT);
        else a.abandonAudioFocus(null);
    }

    private void look() {
        Rules.Screen s = read();
        if (s == null || !store.on(s.app)) { setGuard(null); clear(); return; }
        if (Rules.WEB.equals(s.app) && !store.on(Rules.siteFor(s.url))) { clear(); return; }

        if (Rules.YT.equals(s.app)) {
            // Being sent a Short is fine. The pass ends as soon as that Short is closed.
            s.fromChat = chatPass || SystemClock.uptimeMillis() - lastChat < 6000;
        }
        if (!lastPkg.equals(ytPkg)) { ytPkg = lastPkg; ytSeen = false; }
        s.canGoBack = ytSeen;
        final Rules.Decision d = Rules.decide(s);
        if (Rules.YT.equals(s.app) && d.kind == Rules.Kind.ALLOW && s.nodes.size() > 20) ytSeen = true;
        if (d.kind == Rules.Kind.ALLOW && hitAt > 0) {
            // This scan began before the player appeared, so its answer is already old.
            if (hitAt >= scanStart) { poke(0); return; }
            // A fresh scan says this player is fine (comments are open, for example). Don't lock it again.
            muted = true;
        }
        hitAt = 0;
        if (Rules.YT.equals(s.app)) {
            if (d.kind == Rules.Kind.LOCK) chatPass = true;
            else if (chatPass) { chatPass = false; lastChat = -100000; }
        }
        if (Rules.IG.equals(s.app) && (d.why.equals("messages") || d.why.equals("profile") || d.why.equals("Explore")
                || d.why.equals("home feed") || d.why.equals("single post") || d.why.equals("Reels tab"))) from = d.why;
        now = d;
        shieldTop = d.stripTop > 0 ? d.stripTop : d.top; shieldBottom = d.bottom;
        setGuard(d.guard);
        if (d.kind == Rules.Kind.ALLOW) { clear(); if (d.guard != null) poke(Math.max(IDLE, rest * 2)); return; }

        long t = SystemClock.uptimeMillis();
        String why = s.app + d.why;
        if (!why.equals(lastWhy)) { jumps = 0; rewinds = 0; firstPage = -1; whySince = t; }
        // On the way out: a plain curtain fades in, the page changes behind it, and it fades out again.
        // The full cover only comes up if we are still stuck here after a moment.
        final boolean leaving = (d.jump != null || d.back) && t - whySince < GRACE;
        if (d.kind == Rules.Kind.COVER && (!why.equals(lastWhy) || !shielded) && t - lastCount > 3000) {
            lastCount = t; store.count("feeds");
        }
        lastWhy = why;
        shielded = true;
        final String line = line(s.app, d), button = d.messages != null ? "Go to messages" : d.backButton ? "Go back" : null;
        ui.post(new Runnable() {
            @Override public void run() {
                if (live == null || now != d) return;
                shield.strip(d.stripTop, d.top, d.row != null && !rowStuck);
                shield.show(d.kind, d.top, d.bottom, leaving ? "" : "Tama na.", leaving ? "" : line, leaving ? null : button,  !d.why.equals("Explore"));
            }
        });

        // Walk out of the feed. After a few failed tries, stop pressing and just stay covered.
        if ((d.jump != null || d.back) && jumps < 4 && t - lastJump > 700 && t - whySince >= FADE) {
            lastJump = t; jumps++;
            if (d.backFirst && jumps == 1) performGlobalAction(GLOBAL_ACTION_BACK);
            else if (d.jump == null || !click(d.jump)) { if (d.back || jumps > 2) performGlobalAction(GLOBAL_ACTION_BACK); }
        }
        hush(d.jump != null && jumps >= 4);
        if (d.rewind != null && rewinds < 8 && t - lastRewind > 250) {
            lastRewind = t; rewinds++;
            ((AccessibilityNodeInfo) d.rewind.ref).performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        }
        poke(leaving ? FADE + 10 : HEARTBEAT);
    }

    private String line(String app, Rules.Decision d) {
        if (d.kind == Rules.Kind.LOCK) return d.why.equals("Explore") ? "No scrolling here" : "Just this one";
        String note = store.note().trim();
        if (!note.isEmpty()) return note;
        if (d.why.equals("home feed")) return "That's the end of the feed. Stories are up top.";
        if (d.why.equals("Facebook feed")) return "That's the end of the feed. Your other tabs still work.";
        if (Rules.WEB.equals(app)) return "Nice try. No feeds in the browser either.";
        if (Rules.TT.equals(app)) return "No For You page today. Your inbox still works.";
        return "You didn't open this for the reels.";
    }

    private void clear() {
        now = new Rules.Decision();
        if (!shielded) { lastWhy = ""; return; }
        shielded = false; lastWhy = "";
        hush(false);
        ui.post(new Runnable() { @Override public void run() { if (!shielded && shield != null) { shield.hide(); shield.strip(0, 0, false); } } });
    }

    @Override public void moveRow(final boolean forward) {
        final Rules.Node row = now.row;
        scanner.post(new Runnable() { @Override public void run() {
            // If the app ignores the request, fall back to replaying the swipe.
            if (row != null && !((AccessibilityNodeInfo) row.ref).performAction(forward ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) rowStuck = forward;
        } });
    }

    // ---------------------------------------------------------------- reading the screen

    private Rules.Screen read() {
        AccessibilityNodeInfo root = null;
        int keyboard = 0;
        List<AccessibilityWindowInfo> all = getWindows();
        for (AccessibilityWindowInfo w : all) {
            if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                Rect r = new Rect(); w.getBoundsInScreen(r);
                if (r.height() > 200) keyboard = r.top;
            } else if (w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION && w.isFocused()) root = w.getRoot();
        }
        if (all.isEmpty()) root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null) return null;
        String pkg = root.getPackageName().toString(), app = Rules.appFor(pkg);
        if (app == null) return null;
        int barBottom = 0;
        if (Rules.WEB.equals(app)) {
            // Only the address is read here. Unless it is one of the four sites, stop.
            AccessibilityNodeInfo bar = addressBar(root, pkg);
            if (bar != null) {
                if (bar.isFocused()) return null;   // typing
                CharSequence t = bar.getText();
                if (t == null || t.length() == 0) t = bar.getContentDescription();
                address = t == null || Rules.siteFor(t.toString()) == null ? "" : t.toString();
                Rect r = new Rect(); bar.getBoundsInScreen(r);
                if (bar.isVisibleToUser()) barBottom = r.bottom;
            } else if (!pkg.equals(addressPkg)) address = "";
            // No bar and same browser: it slid away while scrolling, so the last address still counts.
            addressPkg = pkg;
            if (address.isEmpty()) return null;
        }

        Rules.Screen s = new Rules.Screen();
        s.url = address; s.barBottom = barBottom;
        s.app = app; s.activity = activity; s.shielded = shielded; s.shieldTop = shieldTop; s.shieldBottom = shieldBottom; s.from = from; s.guard = guard; s.keyboardTop = keyboard;
        Point size = new Point();
        ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealSize(size);
        s.w = size.x; s.h = size.y;

        ArrayList<AccessibilityNodeInfo> queue = new ArrayList<AccessibilityNodeInfo>();
        ArrayList<Rules.Node> made = new ArrayList<Rules.Node>();
        queue.add(root); made.add(node(root, null));
        for (int i = 0; i < queue.size() && queue.size() < 1400; i++) {
            AccessibilityNodeInfo n = queue.get(i);
            for (int c = 0; c < n.getChildCount(); c++) {
                AccessibilityNodeInfo kid = n.getChild(c);
                if (kid == null) continue;
                queue.add(kid); made.add(node(kid, made.get(i)));
            }
        }
        s.nodes = made;
        return s;
    }

    private String address = "", addressPkg = "";

    private static AccessibilityNodeInfo addressBar(AccessibilityNodeInfo root, String pkg) {
        for (String name : Rules.addressBar(pkg)) {
            List<AccessibilityNodeInfo> hit = root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + name);
            if (hit == null || hit.isEmpty()) hit = root.findAccessibilityNodeInfosByViewId(name);
            if (hit != null && !hit.isEmpty()) return hit.get(0);
        }
        return null;
    }

    private final Rect box = new Rect();

    private Rules.Node node(AccessibilityNodeInfo n, Rules.Node parent) {
        Rules.Node x = new Rules.Node();
        String id = n.getViewIdResourceName();
        if (id != null) x.id = id.substring(id.indexOf('/') + 1);
        if (n.getClassName() != null) x.cls = n.getClassName().toString();
        if (n.getContentDescription() != null) x.desc = n.getContentDescription().toString();
        if (n.getText() != null) x.text = n.getText().toString();
        n.getBoundsInScreen(box);
        x.l = box.left; x.t = box.top; x.r = box.right; x.b = box.bottom;
        x.selected = n.isSelected(); x.focused = n.isFocused(); x.scrollable = n.isScrollable();
        x.clickable = n.isClickable(); x.longClickable = n.isLongClickable(); x.visible = n.isVisibleToUser();
        x.parent = parent; x.ref = n;
        return x;
    }

    private static boolean click(Rules.Node n) {
        for (Rules.Node x = n; x != null; x = x.parent)
            if (x.clickable) return ((AccessibilityNodeInfo) x.ref).performAction(AccessibilityNodeInfo.ACTION_CLICK);
        return false;
    }

    // ---------------------------------------------------------------- buttons and touches

    @Override public void openMessages() {
        final Rules.Node n = now.messages;
        if (now.backButton) { performGlobalAction(GLOBAL_ACTION_BACK); poke(200); return; }
        scanner.post(new Runnable() { @Override public void run() { if (n != null) click(n); poke(80); } });
    }

    @Override public void leaveApp() { performGlobalAction(GLOBAL_ACTION_HOME); poke(200); }

    @Override public void swipeBlocked() { store.count("swipes"); }

    /** dispatchGesture arrived in Android 7, after the SDK this is compiled with, hence the reflection. */
    @Override public void touch(float x, float y, float toX, float toY, long ms) {
        try {
            Path path = new Path(); path.moveTo(x, y);
            if (toX != x || toY != y) path.lineTo(Math.max(0, toX), toY);
            Class<?> stroke = Class.forName("android.accessibilityservice.GestureDescription$StrokeDescription");
            Class<?> builder = Class.forName("android.accessibilityservice.GestureDescription$Builder");
            Class<?> gesture = Class.forName("android.accessibilityservice.GestureDescription");
            Class<?> callback = Class.forName("android.accessibilityservice.AccessibilityService$GestureResultCallback");
            Object st = stroke.getConstructor(Path.class, long.class, long.class).newInstance(path, 0L, ms);
            Object b = builder.newInstance();
            builder.getMethod("addStroke", stroke).invoke(b, st);
            Object g = builder.getMethod("build").invoke(b);
            AccessibilityService.class.getMethod("dispatchGesture", gesture, callback, Handler.class).invoke(this, g, null, null);
        } catch (Exception e) { fail(e); }
    }

    // ---------------------------------------------------------------- "something slipped through"

    /** Puts a small button on screen. Pressing it saves the layout of that screen, without any words from it. */
    void armGrab() {
        ui.post(new Runnable() { @Override public void run() {
            dropGrab();
            TextView v = new TextView(GuardService.this);
            float dp = getResources().getDisplayMetrics().density;
            v.setText("Capture this screen"); v.setTextColor(Shield.INK); v.setTextSize(15); v.setBackgroundColor(Shield.MANGO);
            v.setPadding((int) (18 * dp), (int) (14 * dp), (int) (18 * dp), (int) (14 * dp));
            v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View w) {
                dropGrab();
                scanner.postDelayed(new Runnable() { @Override public void run() { grabNow(); } }, 150);
            } });
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-2, -2, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, android.graphics.PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.RIGHT | Gravity.CENTER_VERTICAL;
            try { ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(v, lp); grab = v; } catch (RuntimeException ignored) { }
        } });
        ui.postDelayed(new Runnable() { @Override public void run() { dropGrab(); } }, 180000);
    }

    private void dropGrab() {
        if (grab == null) return;
        try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(grab); } catch (RuntimeException ignored) { }
        grab = null;
    }

    private void grabNow() {
        String msg;
        try {
            Rules.Screen s = read();
            if (s == null) msg = "Open Instagram, TikTok, YouTube or Facebook first, then try again.";
            else { store.setReport(Report.write(this, s, Rules.decide(s))); msg = "Saved. Open Tama Na to share it."; }
        } catch (RuntimeException e) { msg = "That didn't work. Try again."; }
        final String m = msg;
        ui.post(new Runnable() { @Override public void run() { Toast.makeText(GuardService.this, m, Toast.LENGTH_LONG).show(); } });
    }
}
