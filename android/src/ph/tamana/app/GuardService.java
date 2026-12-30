package ph.tamana.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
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

/** Watches the five apps, asks Rules what to do, and does it. */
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
    private volatile long openUntil;   // Scroll time: until then, do nothing at all.
    private long warnedFor;
    private String lastWhy = "";
    private volatile String from = "";
    private volatile int shieldTop, shieldBottom;
    private volatile long rest = GAP;
    private boolean hushed;
    private volatile int[] guard;
    private volatile long hitAt, lastProbe;
    private volatile boolean muted, rowStuck;
    private boolean ytSeen;
    private String ytPkg = "";
    private long scanStart, whySince, lastGuardTap;
    private int unanswered;
    private long lastCount, lastJump, lastRewind;
    private int jumps, rewinds, firstPage = -1;
    private View grab;
    private volatile boolean aside;    // The app is in the half they are not using. Back would press Back in the other one.
    private volatile Rect win;         // The app's own window when it doesn't fill the phone, or null.
    private volatile int winId = -1;          // Which window that is, and its top part, to send Back to the right half.
    private volatile AccessibilityNodeInfo winRoot;
    private Beside beside;
    private volatile boolean media = true;
    private volatile long lastAcross = -100000, lastMoved = -100000;

    // Pace. The screen rarely changes unless someone touches it, so be quick after a touch and lazy otherwise.
    private static final long AWAKE = 1500, BURST = 1100;
    private volatile long lastTouch = -100000, burstUntil;
    private volatile boolean touchSeen, full = true, bursting;
    private volatile String place = "", front, frontPkg = "";
    private Point size = new Point();
    private android.os.PowerManager power;
    private int checks; private long busy;
    private volatile long lastScroll, storiesGone = -100000;
    private volatile boolean typing;
    private volatile long quietUntil;
    private volatile int[] homeLook;   // w, h, top, bottom, strip, floor top, floor bottom, has hole, hole l t r b
    private boolean xPlayer;
    private String xOwner = "";

    // One visit to one app, for noticing when we no longer understand it.
    private String visit = "";
    private long visitStart, visitSeen, lastScrollSecond;
    private int visitScans, strayScrolls;
    private boolean visitKnown, visitClosed;
    private final BroadcastReceiver wake = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { poke(200); }
    };

    @Override protected void onServiceConnected() {
        store = new Store(this);
        homeLook = store.home();
        shield = new Shield(this, this);
        beside = new Beside();
        thread = new HandlerThread("scan", android.os.Process.THREAD_PRIORITY_DISPLAY); thread.start();
        scanner = new Handler(thread.getLooper());
        fastThread = new HandlerThread("probe", android.os.Process.THREAD_PRIORITY_DISPLAY); fastThread.start();
        fast = new Handler(fastThread.getLooper());
        shield.watch(true);
        power = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(wake, f);
        live = this;
        poke(0);
    }

    @Override public void onInterrupt() { }

    @Override public boolean onUnbind(android.content.Intent i) { stopAll(); return super.onUnbind(i); }
    @Override public void onDestroy() { stopAll(); super.onDestroy(); }

    private void stopAll() {
        if (live != null) try { unregisterReceiver(wake); } catch (RuntimeException ignored) { }
        live = null;
        if (scanner != null) scanner.removeCallbacksAndMessages(null);
        if (thread != null) thread.quitSafely();
        if (fast != null) fast.removeCallbacksAndMessages(null);
        if (fastThread != null) fastThread.quitSafely();
        guard = null;
        if (shield != null) shield.clearAll();
        if (beside != null) beside.shield.clearAll();
        dropGrab();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (scanner == null) return;
        if (e.getEventType() == AccessibilityEvent.TYPE_WINDOWS_CHANGED) { settled = SystemClock.uptimeMillis() + SETTLE; poke(250); return; }
        if (e.getPackageName() == null) return;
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
        if (app == null && !full) return;   // Any other app: look no further.
        if (open()) return;
        boolean opened = type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        if (opened) settled = SystemClock.uptimeMillis() + SETTLE;
        // A new page right after a tap in a chat is most likely the reel. Don't wait to be sure.
        if (opened && app != null && app.equals(front) && !shielded && preTouch == 0 && !typing && tapCouldOpenVideo(app) && SystemClock.uptimeMillis() - lastTouch < 2500) {
            final long since = SystemClock.uptimeMillis();
            ui.post(new Runnable() { @Override public void run() { preLock(since, "page"); } });
        }
        // A reel can take a few seconds to load after the tap, so keep an eye out while the page is still changing.
        boolean late = app != null && !bursting && tapCouldOpenVideo(app) && SystemClock.uptimeMillis() - lastTouch < 6000;
        if (app != null && !shielded && (opened || !touchSeen || late) && Rules.players(app).length > 0) probeSoon(app, pkg);
        if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            if (app != null) lastMoved = SystemClock.uptimeMillis();
            // A reel opening sends one of these too, from its pager. Only a list that moves means someone is scrolling.
            boolean pager = e.getClassName() != null && e.getClassName().toString().contains("Pager");
            if (app != null && !pager) lastScroll = SystemClock.uptimeMillis();
            // It was the start of a scroll after all, so let go.
            if (app != null && !pager && preTouch != 0 && SystemClock.uptimeMillis() - lastTouch < 330) endPre("a list moved");
            pageTurned(e);
        }
        // A new screen gets a fast look. Constant small changes, like a playing video, get a slower one.
        poke(opened ? QUICK : pace());
    }

    private long pace() {
        if (!touchSeen) return rest;
        long since = SystemClock.uptimeMillis() - lastTouch;
        if (since < 700) return Math.min(rest, 160);
        if (since < AWAKE) return Math.min(rest, 400);
        if (place.equals("normal video") || place.equals("X video")) return 2500;
        return place.equals("story") ? 1500 : 1000;
    }

    @Override public void touched() {
        lastTouch = SystemClock.uptimeMillis();
        touchSeen = true;
        if (open()) return;
        poke(GAP);
        if (lastTouch - lastMoved > 700) shield.stretch();   // Not while something is moving: that is a swipe, not a skip.
        String app = front;
        if (shielded || app == null) return;
        if (Rules.players(app).length > 0) hurry(BURST);
        if (!typing && preTouch == 0 && media && tapCouldOpenVideo(app)) {
            final long touch = lastTouch;
            if (touch - lastScroll < 250) { note("stopped a list"); return; }   // A finger stopping a moving list is not a tap.
            ui.postDelayed(new Runnable() { @Override public void run() { maybePreLock(touch); } }, TAP);
        }
    }

    private static final long TAP = 120, SURE = 600, PRE = 2600;
    private volatile long preTouch;   // The touch we locked for without asking, or 0.

    private boolean tapCouldOpenVideo(String app) {
        if (Rules.IG.equals(app)) return place.equals("chat") || place.equals("profile") || place.equals("nothing to block") || place.equals("page under profile") && !from.equals("saved");
        return Rules.X.equals(app) && (place.equals("bookmarks") || place.equals("profile") || place.equals("messages") || place.equals("single post on X"));
    }

    /**
     * A touch that moved nothing was probably a tap, and in a chat that may be opening a reel. Lock first and ask later.
     * If it was something else, the lock is gone in under a second and nobody noticed.
     */
    private void maybePreLock(long touch) {
        if (typing) return;
        if (lastScroll >= touch) { note("scrolling"); return; }
        preLock(touch, "tap");
    }

    /**
     * Instagram is slowest to answer exactly while a reel is opening: a second or more, enough for three swipes.
     * So the lock stays until a look that began well after the tap says this is still a normal page.
     */
    private void preLock(final long touch, String why) {
        if (live == null || shielded || open() || preTouch != 0 || front == null || !store.active(front) || !tapCouldOpenVideo(front) || size.y <= size.x) return;
        preTouch = touch;
        note("locked early, " + why);
        Rect w = win;
        frame(w);
        shield.preLock(w != null ? w.top : bar("status_bar_height"), w != null ? w.bottom : size.y - bar("navigation_bar_height"));
        poke(Math.max(20, touch + SURE + 20 - SystemClock.uptimeMillis()));
        ui.postDelayed(new Runnable() { @Override public void run() { if (preTouch == touch) endPre("gave up waiting"); } }, PRE);
    }

    private void endPre(final String why) {
        if (preTouch == 0) return;
        preTouch = 0;
        note("early lock off, " + why);
        ui.post(new Runnable() { @Override public void run() { if (shield != null && !shielded) shield.endPre(); } });
    }

    /** The last few moves, with times and nothing from the screen. Goes in a report, to see what was too slow. */
    private final ArrayList<String> trail = new ArrayList<String>();
    private void note(String what) {
        synchronized (trail) {
            trail.add(SystemClock.uptimeMillis() - lastTouch + " ms after touch, on " + place + ": " + what);
            if (trail.size() > 25) trail.remove(0);
        }
    }
    String trail() { synchronized (trail) { StringBuilder b = new StringBuilder(); for (String x : trail) b.append(x).append('\n'); return b.toString(); } }

    private void hurry(long ms) {
        burstUntil = Math.max(burstUntil, SystemClock.uptimeMillis() + ms);
        if (bursting) return;
        bursting = true;
        fast.post(burst);
    }

    /** For about a second after a touch, look for a reel player many times a second. Then stop completely. */
    private final Runnable burst = new Runnable() {
        @Override public void run() {
            String app = Rules.appFor(frontPkg);
            if (live == null || shielded || app == null || SystemClock.uptimeMillis() > burstUntil) { bursting = false; return; }
            try { probe(app, frontPkg); } catch (RuntimeException e) { fail(e); }
            fast.postDelayed(this, preTouch != 0 || !media ? 100 : 35);   // Already locked, or nothing here to open: leave the app some air.
        }
    };

    /** In any other app, ask Android to stop sending us screen changes at all. */
    private void setFull(final boolean on) {
        if (on == full) return;
        full = on;
        android.accessibilityservice.AccessibilityServiceInfo i = getServiceInfo();
        if (i != null) {
            i.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED | AccessibilityEvent.TYPE_WINDOWS_CHANGED
                    | (on ? AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED | AccessibilityEvent.TYPE_VIEW_SCROLLED : 0);
            setServiceInfo(i);
        }
        ui.post(new Runnable() { @Override public void run() { if (live == null) return; shield.watch(full); if (!full) { shield.sweepSoon(); beside.shield.sweepSoon(); } } });
    }

    private boolean open() { return System.currentTimeMillis() < openUntil; }

    /** Scroll time was started, paused or changed. */
    void recheck() { openUntil = 0; poke(0); }

    /** During scroll time nothing is read or blocked. Come back five minutes before the end, and at the end. */
    private boolean resting() {
        long was = openUntil, t = System.currentTimeMillis();
        openUntil = store.openUntil();
        if (openUntil <= t) {
            openUntil = 0;
            if (was > 0 && warnedFor == was) say("Scroll time is up. Tama na.");
            return false;
        }
        long left = openUntil - t;
        if (left <= 5 * 60000 && left > 60000 && warnedFor != openUntil) { warnedFor = openUntil; say(Math.max(1, Math.round(left / 60000f)) + " minutes of scroll time left."); }
        setGuard(null); clear();
        // Nothing to look for, so don't let Android wake us for every little change either.
        setFull(false); front = null;
        poke(left > 5 * 60000 ? left - 5 * 60000 : left + 20);
        return true;
    }

    private void say(final String line) {
        ui.post(new Runnable() { @Override public void run() { if (live != null) Toast.makeText(GuardService.this, line, Toast.LENGTH_LONG).show(); } });
    }

    private boolean active(String app) {
        return app != null && store.active(app);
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
        if (shielded || open() || !store.active(app)) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null || !pkg.contentEquals(root.getPackageName())) return;
        Point size = this.size;
        if (size.y == 0) return;
        if (win != null && !pkg.equals(frontPkg)) { poke(0); return; }   // They just moved to the other half. Where that is, a full look has to say.
        boolean ig = Rules.IG.equals(app);
        boolean ownSaved = ig && from.equals("saved") && !store.on("instagram_saved");
        boolean reels = !ownSaved && (!ig || store.on("instagram_reels") || store.on("instagram_saved") || store.on("instagram_explore"));
        if (reels) for (String id : Rules.players(app)) {
            List<AccessibilityNodeInfo> hits = root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + id);
            if (hits == null) continue;
            for (AccessibilityNodeInfo n : hits) {
                final Rect r = new Rect(); n.getBoundsInScreen(r);
                // Instagram grows the player from the chat bubble, so catch it while it is still small.
                if (!n.isVisibleToUser() || r.height() < size.y * (ig ? 0.2f : 0.5f) || !ig && ( r.width() < size.x * 0.6f || r.left > size.x * 0.4f || r.right < size.x * 0.6f)) continue;
                if (shielded) return;
                // The comments were open. After a touch they may not be, so ask for a full look right away.
                if (muted) { if (ig) poke(90); return; }
                hitAt = SystemClock.uptimeMillis();
                note("player found"); preTouch = 0;
                int low = size.y - (size.y > size.x ? bar("navigation_bar_height") : 0), high = size.y > size.x ? bar("status_bar_height") : 0;
                final Rect w = win;
                if (w != null) { high = w.top; low = w.bottom; }
                shieldTop = ig ? high : Math.max(high, r.top); shieldBottom = ig ? low : Math.min(low, r.bottom);
                shielded = true;
                final int top = shieldTop, bottom = shieldBottom;
                ui.post(new Runnable() { @Override public void run() {
                    if (live == null || !shielded) return;
                    frame(w);
                    shield.show(Rules.Kind.LOCK, top, bottom, "Tama na.", "Just this one", null, true);
                    shield.cancelTouch();
                } });
                poke(0);
                return;
            }
        }
        if (ig && store.on("instagram_feed") && feedOpen(root, pkg)) {
            if (muted || shielded) return;
            if (SystemClock.uptimeMillis() < quietUntil) return;
            hitAt = SystemClock.uptimeMillis();
            final Rect w = win;
            final int[] h = store.on("instagram_stories") || w != null ? null : homeLook;
            if (h != null && h[0] == size.x && h[1] == size.y) {   // Seen this page before: cover it right away.
                shieldTop = h[4]; shieldBottom = Math.max(h[3], h[6]);
                shielded = true;
                ui.post(new Runnable() { @Override public void run() {
                    if (live == null || !shielded) return;
                    showHome(h);
                    shield.cancelTouch();
                } });
                poke(0);
                return;
            }
            shieldTop = w != null ? w.top : bar("status_bar_height"); shieldBottom = w != null ? w.top + w.height() * 88 / 100 : size.y * 88 / 100;
            shielded = true;
            ui.post(new Runnable() { @Override public void run() {
                if (live == null || !shielded) return;
                frame(w);
                shield.show(Rules.Kind.LOCK, shieldTop, shieldBottom, "", "", null, false);
                shield.cancelTouch();
            } });
            poke(0);
            return;
        }
        muted = false;   // No player on screen, so the next one counts again.
    }

    private static final String HOME_LINE = "That's the end of the feed. Stories are up top.";

    private void frame(Rect w) { if (w == null) shield.frame(0, 0); else shield.frame(w.left, w.width()); }

    private void showHome(int[] h) {
        frame(null);
        String note = store.note().trim();
        shield.strip(h[4], h[2], !rowStuck);
        shield.floor(new int[]{h[5], h[6]}, h[7] == 1 ? new int[]{h[8], h[9], h[10], h[11]} : null);
        shield.show(Rules.Kind.COVER, h[2], h[3], "Tama na.", note.isEmpty() ? HOME_LINE : note, "Go to messages", true);
    }

    /** They tapped a story or another button. Get out of the way now, and check a moment later. */
    private void stepAside() {
        quietUntil = SystemClock.uptimeMillis() + 650;
        shield.fadeCover();
        poke(150);
    }

    @Override public void stripTap() { if (place.equals("home feed")) stepAside(); }

    @Override public boolean floorTap(float x, float y) {
        int[] g = guard;
        if (g != null && x >= g[0] && x <= g[2] && y >= g[1] && y <= g[3]) { guardTapped(); return true; }
        int[] here = now.here;
        if (here != null && (x < here[0] || x > here[1])) stepAside();
        return false;
    }

    private static AccessibilityNodeInfo one(AccessibilityNodeInfo root, String pkg, String id) {
        List<AccessibilityNodeInfo> hits = root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + id);
        return hits == null || hits.isEmpty() ? null : hits.get(0);
    }

    /** Quick answer to "is this Instagram's Home?". The full scan has the last word. */
    private static boolean feedOpen(AccessibilityNodeInfo root, String pkg) {
        AccessibilityNodeInfo tab = one(root, pkg, "feed_tab");
        if (tab == null) return false;
        boolean on = tab.isSelected();
        for (int i = 0; !on && i < tab.getChildCount(); i++) { AccessibilityNodeInfo c = tab.getChild(i); on = c != null && c.isSelected(); }
        return on && one(root, pkg, "action_bar_button_back") == null && one(root, pkg, "profile_header_container") == null
                && one(root, pkg, "reel_viewer_root") == null;
    }

    private final java.util.concurrent.ConcurrentHashMap<String, Integer> bars = new java.util.concurrent.ConcurrentHashMap<String, Integer>();
    private int bar(String name) {
        Integer v = bars.get(name);
        if (v != null) return v;
        int id = getResources().getIdentifier(name, "dimen", "android");
        v = id > 0 ? getResources().getDimensionPixelSize(id) : 0;
        bars.put(name, v);
        return v;
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) { super.onConfigurationChanged(c); bars.clear(); poke(200); }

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
        Toast.makeText(this, Rules.YT.equals(front) ? "No Shorts. Tama na." : Rules.X.equals(front) ? "Messages, profile and bookmarks only." : "No Reels. Tama na.", Toast.LENGTH_SHORT).show();
    }

    /** Backstop: if a locked reel somehow moves on to the next one, go back. */
    private void pageTurned(AccessibilityEvent e) {
        if (!frontPkg.contentEquals(e.getPackageName())) return;   // The app in the other half turned a page.
        if (now.kind != Rules.Kind.LOCK || now.why.equals("Explore")) { firstPage = -1; return; }
        // Photos in one post turn sideways. That is not the next post.
        if (SystemClock.uptimeMillis() - lastAcross < 1500) { firstPage = -1; return; }
        CharSequence c = e.getClassName();
        boolean x = Rules.X.equals(front) && c != null && c.toString().contains("RecyclerView");
        if (c == null || !x && !c.toString().contains("Pager") || e.getFromIndex() < 0) return;
        if (firstPage < 0) firstPage = e.getFromIndex();
        else if (e.getFromIndex() > firstPage) { firstPage = -1; if (backIsOurs()) performGlobalAction(GLOBAL_ACTION_BACK); }
    }

    /**
     * Windows come and go in steps, and a look halfway can still see the app that is leaving. If nothing moves after that,
     * no other look would follow. So there is always one more when things have settled.
     */
    private static final int SETTLE = 900;
    private volatile long settled;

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
            beside.wanted = false;
            if (!power.isInteractive()) { clear(); beside.rest(); return; }   // Screen off: rest until it comes back on.
            try { look(); } catch (RuntimeException e) { fail(e); setGuard(null); clear(); }
            beside.rest();   // Only now, so there is no gap when a cover changes hands.
            if (settled > start) poke(settled - start + 20);
            // Spend at most about a fifth of the time looking, so the battery survives.
            long took = SystemClock.uptimeMillis() - start;
            rest = Math.max(GAP, Math.min(700, took * 4));
            checks++; busy += took;
            if (checks >= 25) { store.worked(checks, busy); checks = 0; busy = 0; }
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

    private String passApp = "";
    private boolean fromChat(String app) { return chatPass && (win == null || passApp.equals(app)) || SystemClock.uptimeMillis() - lastChat < 6000; }

    private void player(String app, Rules.Decision d) {
        xPlayer = Rules.X.equals(app) && (d.why.equals("single X video") || d.why.equals("X video") || d.why.equals("next X video"));
        if (d.owner != null) xOwner = d.owner; else if (!xPlayer && !d.why.equals("typing")) xOwner = "";
    }

    private void remember(String app, Rules.Decision d) {
        if (Rules.IG.equals(app) && (d.why.equals("messages") || d.why.equals("profile") || d.why.equals("Explore")
                || d.why.equals("home feed") || d.why.equals("looking for stories") || d.why.equals("saved") || d.why.equals("Reels tab") || d.why.equals("chat"))) from = d.why.equals("chat") ? "messages" : d.why;
    }

    private void keepOffBars(Rules.Decision d) {
        if (d.kind != Rules.Kind.ALLOW && size.y > size.x) { int low = size.y - bar("navigation_bar_height"); d.top = Math.max(d.top, bar("status_bar_height")); d.bottom = Math.min(d.bottom, low); if (d.floor != null) d.floor[1] = Math.min(d.floor[1], low); }
    }

    private void look() {
        if (resting()) return;
        Rules.Screen s = read();
        // Between two screens there is briefly no window to read. Don't drop a lock that only just went up.
        if (s == null && front == null && shielded && SystemClock.uptimeMillis() - hitAt < 800) { poke(60); return; }
        if (s == null || !active(s.app)) { setGuard(null); clear(); return; }
        if (Rules.WEB.equals(s.app) && !active(Rules.siteFor(s.url))) { setGuard(null); clear(); return; }

        boolean linked = Rules.YT.equals(s.app) || Rules.FB.equals(s.app);
        if (linked) {
            // Being sent a Short or a reel is fine. The pass ends as soon as it is closed.
            s.fromChat = fromChat(s.app);
        }
        if (!lastPkg.equals(ytPkg)) { ytPkg = lastPkg; ytSeen = false; }
        s.canGoBack = ytSeen;
        s.noStories = SystemClock.uptimeMillis() - storiesGone < 4000;
        s.inPlayer = xPlayer; s.xOwner = xOwner;
        final Rules.Decision d = Rules.decide(s);
        Rules.place(d, s.x, s.y);
        media = d.media;
        if (d.kind != Rules.Kind.ALLOW) { if (!lastWhy.equals(s.app + d.why)) note("look says " + d.why + ", took " + (SystemClock.uptimeMillis() - scanStart)); preTouch = 0; }
        else if (preTouch != 0) { if (scanStart >= preTouch + SURE) endPre("look says " + d.why); else poke(Math.max(40, preTouch + SURE + 10 - SystemClock.uptimeMillis())); }
        if (win == null || Rules.X.equals(s.app)) player(s.app, d);
        if (Rules.YT.equals(s.app) && d.kind == Rules.Kind.ALLOW && s.nodes.size() > 20) ytSeen = true;
        if (d.kind == Rules.Kind.ALLOW && hitAt > 0) {
            // This scan began before the player appeared, so its answer is already old.
            if (hitAt >= scanStart) { poke(0); return; }
            // A fresh scan says this player is fine (comments are open, for example). Don't lock it again.
            // But a reel that is still growing out of its chat bubble looks like a chat for a moment. Hold on to the lock until it settles.
            if (Rules.IG.equals(s.app) && Rules.opening(d) && SystemClock.uptimeMillis() - hitAt < 900) { poke(70); return; }
            muted = true;
        }
        hitAt = 0;
        checkUp(s, d);
        if (linked) {
            if (d.kind == Rules.Kind.LOCK) { chatPass = true; passApp = s.app; }
            else if (chatPass && (win == null || passApp.equals(s.app))) { chatPass = false; lastChat = -100000; }
        }
        remember(s.app, d);
        // Leave the phone's own bars alone: the clock on top, back and home at the bottom.
        keepOffBars(d);
        now = d; place = d.why;
        shieldTop = d.stripTop > 0 ? d.stripTop : d.top; shieldBottom = d.floor != null ? d.floor[1] : d.bottom;
        setGuard(d.guard);
        if (d.kind == Rules.Kind.ALLOW) { clear(); if (d.guard != null) poke(touchSeen ? 5000 : Math.max(IDLE, rest * 2)); return; }

        long t = SystemClock.uptimeMillis();
        if (t < quietUntil && (d.why.equals("home feed") || d.why.equals("Explore") || d.toTop != null)) { shielded = true; poke(110); return; }
        final Rect w = win;
        if (w == null && d.why.equals("home feed") && d.floor != null && d.stripTop > 0) {
            int[] o = d.hole, h = {s.w, s.h, d.top, d.bottom, d.stripTop, d.floor[0], d.floor[1], o == null ? 0 : 1, o == null ? 0 : o[0], o == null ? 0 : o[1], o == null ? 0 : o[2], o == null ? 0 : o[3]};
            if (!java.util.Arrays.equals(h, homeLook)) { homeLook = h; store.setHome(h); }
        }
        final int[] look = homeLook;
        String why = s.app + d.why;
        if (!why.equals(lastWhy)) { jumps = 0; rewinds = 0; firstPage = -1; whySince = t;
        }
        // On the way out: a plain curtain fades in, the page changes behind it, and it fades out again.
        // The full cover only comes up if we are still stuck here after a moment.
        final boolean leaving = (d.jump != null || d.back || d.toTop != null) && t - whySince < GRACE;
        if (d.kind == Rules.Kind.COVER && (!why.equals(lastWhy) || !shielded) && t - lastCount > 3000 && !beside.covers(winId)) {
            lastCount = t; store.count("feeds");
        }
        lastWhy = why;
        // A reel that this look found before the quick look did. A finger that is already swiping still has to be taken off it.
        final boolean caught = !shielded && !muted && d.kind == Rules.Kind.LOCK && !aside && Rules.players(s.app).length > 0;
        shielded = true;
        final String line = line(s.app, d), button = d.messages != null ? "Go to messages" : d.backButton ? "Go back" : null;
        ui.post(new Runnable() {
            @Override public void run() {
                if (live == null || now != d) return;
                // Still loading: put the cover where it will end up, so it goes up once and stays.
                if (w == null && leaving && d.toTop != null && look != null && look[0] == size.x && look[1] == size.y) { showHome(look); return; }
                shield.loose = Rules.X.equals(s.app);
                frame(w);
                shield.floor(d.floor, d.hole);
                shield.strip(d.stripTop, d.top, d.row != null && !rowStuck);
                shield.show(d.kind, d.top, d.bottom, leaving ? "" : "Tama na.", leaving ? "" : line, leaving ? null : button,  d.kind == Rules.Kind.COVER || !d.why.equals("Explore"));
                if (caught && !shield.felt) shield.cancelTouch();
            }
        });

        // Walk out of the feed. After a few failed tries, stop pressing and just stay covered.
        if ((d.jump != null || d.back) && jumps < 4 && t - lastJump > 700 && t - whySince >= FADE) {
            lastJump = t; jumps++;
            if (d.backFirst && jumps == 1 && backIsOurs()) performGlobalAction(GLOBAL_ACTION_BACK);
            else if (d.jump == null || !click(d.jump)) { if ((d.back || jumps > 2) && backIsOurs()) performGlobalAction(GLOBAL_ACTION_BACK); }
        }
        if (d.toTop != null) {
            // Give the page a moment to load, press Home once, and give up after a second and a half.
            if (t - whySince > 350 && jumps == 0) { jumps = 1; click(d.toTop); }
            if (t - whySince > 1500) { storiesGone = t; poke(0); }
        }
        hush(d.jump != null && jumps >= 4);
        if (d.rewind != null && rewinds < 8 && t - lastRewind > 250) {
            lastRewind = t; rewinds++;
            ((AccessibilityNodeInfo) d.rewind.ref).performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
        }
        poke(leaving ? FADE + 10 : touchSeen && t - lastTouch > AWAKE && t - whySince > AWAKE ? 3000 : HEARTBEAT);
    }

    /**
     * Apps get updated and their screens get renamed. Two signs of that: a visit where we recognise nothing at all,
     * and a long scroll on a screen we can't name. Either way, save the layout and say so.
     */
    private void checkUp(final Rules.Screen s, final Rules.Decision d) {
        if (Rules.WEB.equals(s.app) || s.w > s.h || win != null) return;
        long t = SystemClock.uptimeMillis();
        if (!visit.equals(s.app) || t - visitSeen > 300000) {
            visit = s.app; visitStart = t; visitScans = 0; strayScrolls = 0; visitKnown = visitClosed = false;
            String v = versionOf(frontPkg);
            if (!v.isEmpty() && !v.equals(store.version(s.app))) store.updated(s.app, v);
        }
        visitSeen = t;
        if (s.nodes.size() < 25) return;   // Still loading.
        if (typing) visitClosed = true;   // Someone is in a chat, maybe straight from a notification. That proves nothing.
        visitScans++;
        if (Rules.knows(s, d)) { if (!visitKnown) { visitKnown = true; store.understood(s.app); } }
        else if (!visitKnown && !visitClosed && visitScans >= 12 && t - visitStart > 20000) {
            visitClosed = true;
            if (store.lost(s.app)) {
                store.setReport(Report.write(this, s, d));
                ask(name(s.app) + " has changed", "Tama Na doesn't recognise it anymore, so feeds may get through. The details are saved.", "Share the report", new Runnable() { @Override public void run() { openHelp(); } });
            }
        }
        // Facebook groups and YouTube's own pages are fine to scroll, so only these three.
        boolean strict = Rules.IG.equals(s.app) || Rules.TT.equals(s.app) || Rules.X.equals(s.app);
        if (!strict || !Rules.blank(d)) { strayScrolls = 0; return; }
        if (lastScroll / 1000 != lastScrollSecond && t - lastScroll < 3000) { lastScrollSecond = lastScroll / 1000; strayScrolls++; }
        if (strayScrolls >= 40 && store.mayAsk(s.app)) {
            strayScrolls = 0;
            store.asked(s.app);
            final String report = Report.write(this, s, d);
            ask("Still scrolling?", "Tama Na doesn't know this screen. Should it be blocked?", "Yes, save it", new Runnable() { @Override public void run() {
                store.setReport(report); store.needsFix(s.app); openHelp();
            } });
        }
    }

    private String versionOf(String pkg) {
        try { String v = getPackageManager().getPackageInfo(pkg, 0).versionName; return v == null ? "" : v; } catch (Exception e) { return ""; }
    }

    private static String name(String app) {
        return Rules.IG.equals(app) ? "Instagram" : Rules.TT.equals(app) ? "TikTok" : Rules.YT.equals(app) ? "YouTube" : Rules.FB.equals(app) ? "Facebook" : "X";
    }

    private void ask(final String title, final String line, final String yes, final Runnable go) {
        ui.post(new Runnable() { @Override public void run() { if (live != null) shield.card(title, line, yes, go); } });
    }

    private void openHelp() {
        try { startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("page", "check")); } catch (RuntimeException e) { fail(e); }
    }

    private String line(String app, Rules.Decision d) {
        if (d.kind == Rules.Kind.LOCK) return d.why.equals("Explore") ? "No scrolling here" : "Just this one";
        String note = store.note().trim();
        if (!note.isEmpty()) return note;
        if (d.why.equals("home feed")) return HOME_LINE;
        if (d.why.equals("Explore")) return "Nothing to explore. You can still search for people.";
        if (d.why.equals("Facebook feed")) return "That's the end of the feed. Your other tabs still work.";
        if (Rules.WEB.equals(app)) return "Nice try. No feeds in the browser either.";
        if (Rules.X.equals(app)) return "No timeline here. Your messages and bookmarks still work.";
        if (Rules.TT.equals(app)) return "No For You page today. Your inbox still works.";
        return "You didn't open this for the reels.";
    }

    private void clear() {
        now = new Rules.Decision();
        if (open() || Rules.appFor(frontPkg) == null) endPre("left");
        if (!shielded) { lastWhy = ""; return; }
        shielded = false; lastWhy = "";
        hush(false);
        ui.post(new Runnable() { @Override public void run() { if (!shielded && shield != null) { shield.hide(); shield.strip(0, 0, false); shield.floor(null, null); } } });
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
        boolean keys = false;
        AccessibilityWindowInfo mine = null;
        List<AccessibilityWindowInfo> all = getWindows();
        boolean nobody = true;
        for (AccessibilityWindowInfo w : all) {
            if (w.isFocused()) nobody = false;
            if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                Rect r = new Rect(); w.getBoundsInScreen(r);
                if (r.height() > 200) { keyboard = r.top; keys = true; }
            } else if (w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION && w.isFocused()) { root = w.getRoot(); mine = w; }
        }
        typing = keys;   // Set once: a key pressed in the middle of a look must not seem like a tap in the chat.
        if (keys && preTouch != 0 && !shielded) endPre("the keyboard came up");   // That tap was for the message box.
        if (all.isEmpty()) root = getRootInActiveWindow();
        aside = false;
        Point now = new Point();
        ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealSize(now);
        size = now;
        if (root != null && (root.getPackageName() == null || Rules.appFor(root.getPackageName().toString()) == null))
            // Split screen: they are using the other half, but the feed is still there to swipe. A browser only when there is no app to watch.
            for (int turn = 0; turn < 2 && !aside; turn++) for (AccessibilityWindowInfo w : all) {
                if (w == mine || w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION || floating(w)) continue;
                Rect r = new Rect(); w.getBoundsInScreen(r);
                if (r.isEmpty() || fills(r) || r.height() < size.y / 5) continue;
                AccessibilityNodeInfo other = w.getRoot();
                String app = other == null || other.getPackageName() == null ? null : Rules.appFor(other.getPackageName().toString());
                if (app == null || Rules.WEB.equals(app) != (turn == 1) || !store.active(app)) continue;
                root = other; mine = w; aside = true; break;
            }
        // Both halves can hold a feed. When focus is just moving from one to the other there is no half in use at all.
        if (root != null || nobody) beside.look(all, mine, keyboard);
        if (root == null || root.getPackageName() == null) {
            // Between two screens, or a phone too busy to answer. Keep asking, less and less often, until something does.
            // Asking only once left our touch listener up on the home screen when that was slow to appear.
            // A system message over an app that isn't ours to watch has no app in use at all. Then there is nothing to wait for.
            if (full && elsewhere(all)) setFull(false);
            if (unanswered++ < 10) poke(500); else if (full) poke(3000);
            front = null;
            return null;
        }
        unanswered = 0;
        String pkg = root.getPackageName().toString(), app = Rules.appFor(pkg);
        boolean entered = app != null && (front == null || !pkg.equals(frontPkg));
        front = app; frontPkg = pkg;
        // Just opened: nobody has touched it yet, but this is exactly when the feed shows up.
        // Opened from a link in another chat app: where they were on Instagram last time says nothing about this reel.
        if (entered && Rules.IG.equals(app) && SystemClock.uptimeMillis() - lastChat < 6000) from = "";
        if (entered) { lastTouch = SystemClock.uptimeMillis(); if (Rules.players(app).length > 0) hurry(2500); }
        setFull(app != null);
        if (app == null) { win = null; winId = -1; return null; }
        int before = winId, id = mine == null ? -1 : mine.getId();
        win = smallWindow(all, mine, pkg); winId = id; winRoot = root;
        if (entered && win != null) endPre("the other half");
        // What we know to be covered: by this lock or cover, or by the one that watched this half until now.
        if (beside.covers(id)) return screen(app, pkg, root, id, all, win, keyboard, true, beside.top, beside.bottom, beside.guard);
        boolean same = win == null || before == id || !entered;
        return screen(app, pkg, root, id, all, win, keyboard, same && shielded, shieldTop, shieldBottom, same ? guard : null);
    }

    /** Every app on screen can be read, and none of them is one we watch. */
    private static boolean elsewhere(List<AccessibilityWindowInfo> all) {
        boolean any = false;
        for (AccessibilityWindowInfo w : all) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo root = w.getRoot();
            if (root == null || root.getPackageName() == null || Rules.appFor(root.getPackageName().toString()) != null) return false;
            any = true;
        }
        return any;
    }

    /** One window, the way the rules want it. Null when there is nothing in it to judge. */
    private Rules.Screen screen(String app, String pkg, AccessibilityNodeInfo root, int id, List<AccessibilityWindowInfo> all, Rect w, int keyboard,
                                boolean shielded, int shieldTop, int shieldBottom, int[] guard) {
        String address = "";
        int barBottom = 0;
        boolean web = Rules.WEB.equals(app);
        if (web) {
            // Only the address is read here. Unless it is one of the four sites, stop.
            AccessibilityNodeInfo bar = addressBar(root, pkg);
            if (bar != null) {
                if (bar.isFocused()) return null;   // typing
                CharSequence t = bar.getText();
                if (t == null || t.length() == 0) t = bar.getContentDescription();
                address = t == null || Rules.siteFor(t.toString()) == null ? "" : t.toString();
                Rect r = new Rect(); bar.getBoundsInScreen(r);
                if (bar.isVisibleToUser()) barBottom = r.bottom;
            } else address = lastAddress(id, pkg, all);
            pages.put(id, new String[]{pkg, address}); lastPage = new String[]{pkg, address};
            if (address.isEmpty()) return null;
        }

        Rules.Screen s = new Rules.Screen();
        s.url = address; s.barBottom = barBottom;
        s.app = app; s.activity = activity; s.shielded = shielded; s.shieldTop = shieldTop; s.shieldBottom = shieldBottom; s.from = from; s.guard = guard; s.keyboardTop = keyboard;
        s.w = size.x; s.h = size.y;
        s.off.clear();
        for (String a : new String[]{Rules.IG, Rules.FB, Rules.X}) for (String part : Rules.parts(a)) if (!store.on(part)) s.off.add(part);
        if (w != null) {   // The rules think in whole screens, so give them this window as if it were one.
            s.x = w.left; s.y = w.top; s.w = w.width(); s.h = w.height();
            s.shieldTop -= s.y; s.shieldBottom -= s.y; s.barBottom -= s.y;
            if (keyboard > 0) s.keyboardTop = Math.max(1, Math.min(s.h, keyboard - s.y));
            int[] g = guard;
            if (g != null) s.guard = new int[]{g[0] - s.x, g[1] - s.y, g[2] - s.x, g[3] - s.y};
        }
        // Most web addresses already say everything, and a web page can be huge. Read it only when that helps.
        int need = web ? Rules.pageNeeded(s) : 2;
        if (need == 0) return s;

        ArrayList<AccessibilityNodeInfo> queue = new ArrayList<AccessibilityNodeInfo>();
        ArrayList<Rules.Node> made = new ArrayList<Rules.Node>();
        queue.add(root); made.add(node(root, null, s));
        for (int i = 0; i < queue.size() && queue.size() < 1400; i++) {
            AccessibilityNodeInfo n = queue.get(i);
            Rules.Node m = made.get(i);
            // Pages parked off to the side can be big. Nothing in them matters.
            if (m.w() > 0 && m.h() > 0 && (m.r <= 0 || m.l >= s.w || m.b <= 0 || m.t >= s.h)) continue;
            if (need == 1 && m.cls.endsWith("WebView")) continue;
            for (int c = 0, many = n.getChildCount(); c < many; c++) {
                AccessibilityNodeInfo kid = n.getChild(c);
                if (kid == null) continue;
                queue.add(kid); made.add(node(kid, m, s));
            }
        }
        s.nodes = made;
        return s;
    }

    /**
     * In split screen or a pop-up the app only has part of the phone. A dialog is small too, but its app is still behind it.
     */
    private Rect smallWindow(List<AccessibilityWindowInfo> all, AccessibilityWindowInfo mine, String pkg) {
        if (mine == null) return null;
        Rect r = new Rect(); mine.getBoundsInScreen(r);
        if (r.isEmpty() || fills(r)) return null;
        for (AccessibilityWindowInfo w : all) {
            if (w == mine || w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            Rect o = new Rect(); w.getBoundsInScreen(o);
            if (!fills(o)) continue;
            AccessibilityNodeInfo root = w.getRoot();
            if (root != null && root.getPackageName() != null && pkg.contentEquals(root.getPackageName())) return null;
        }
        return r.height() < size.y / 5 ? null : r;
    }
    private boolean fills(Rect r) { return r.width() > size.x * 0.85f && r.height() > size.y * 0.85f; }

    /** A small video that floats over other apps. Nobody scrolls in those. Newer than the SDK this is compiled with. */
    private static boolean floating(AccessibilityWindowInfo w) {
        try { return (Boolean) AccessibilityWindowInfo.class.getMethod("isInPictureInPictureMode").invoke(w); } catch (Exception e) { return false; }
    }

    /** Every browser window's own address, by window: {browser, address}. Two halves can show two different sites. */
    private final java.util.HashMap<Integer, String[]> pages = new java.util.HashMap<Integer, String[]>();
    private String[] lastPage = {"", ""};

    /** The bar slid away while scrolling, so the last address of this window still counts. */
    private String lastAddress(int id, String pkg, List<AccessibilityWindowInfo> all) {
        java.util.HashSet<Integer> here = new java.util.HashSet<Integer>();
        for (AccessibilityWindowInfo w : all) here.add(w.getId());
        here.add(id);
        pages.keySet().retainAll(here);
        String[] was = pages.get(id);
        if (was != null && was[0].equals(pkg)) return was[1];
        // A new window of the same browser carries on with the page, unless its other window is the one we remember.
        for (String[] p : pages.values()) if (p[0].equals(pkg)) return "";
        return lastPage[0].equals(pkg) ? lastPage[1] : "";
    }

    private static AccessibilityNodeInfo addressBar(AccessibilityNodeInfo root, String pkg) {
        for (String name : Rules.addressBar(pkg)) {
            List<AccessibilityNodeInfo> hit = root.findAccessibilityNodeInfosByViewId(pkg + ":id/" + name);
            if (hit == null || hit.isEmpty()) hit = root.findAccessibilityNodeInfosByViewId(name);
            if (hit != null && !hit.isEmpty()) return hit.get(0);
        }
        return null;
    }

    private final Rect box = new Rect();

    private Rules.Node node(AccessibilityNodeInfo n, Rules.Node parent, Rules.Screen s) {
        Rules.Node x = new Rules.Node();
        String id = n.getViewIdResourceName();
        if (id != null) x.id = id.substring(id.indexOf('/') + 1);
        if (n.getClassName() != null) x.cls = n.getClassName().toString();
        if (n.getContentDescription() != null) x.desc = n.getContentDescription().toString();
        if (n.getText() != null) x.text = n.getText().toString();
        n.getBoundsInScreen(box);
        x.l = box.left - s.x; x.t = box.top - s.y; x.r = box.right - s.x; x.b = box.bottom - s.y;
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
        if (now.backButton) { if (win == null) performGlobalAction(GLOBAL_ACTION_BACK); else backIn(winId, winRoot); poke(200); return; }
        scanner.post(new Runnable() { @Override public void run() { if (n != null) click(n); poke(80); } });
    }

    private boolean inUse(int id) {
        for (AccessibilityWindowInfo w : getWindows()) if (w.getId() == id) return w.isFocused();
        return false;
    }

    /** Android sends Back to the half in use. If that isn't the one we are looking at, don't press it. */
    private boolean backIsOurs() { return !aside && (win == null || inUse(winId)); }

    /**
     * They pressed "Go back" on the cover over one half. A touch on our cover doesn't make that the half in use,
     * but Android does so for anything we ask of the app in it, even something that changes nothing. Press Back only once it has.
     */
    private void backIn(final int id, final AccessibilityNodeInfo root) {
        final long end = SystemClock.uptimeMillis() + 1200;
        scanner.post(new Runnable() { boolean asked; @Override public void run() {
            if (live == null || SystemClock.uptimeMillis() > end) return;
            if (inUse(id)) { performGlobalAction(GLOBAL_ACTION_BACK); poke(200); return; }
            if (!asked && root != null) { asked = true; root.performAction(AccessibilityNodeInfo.ACTION_CLEAR_SELECTION); }
            scanner.postDelayed(this, 60);
        } });
    }

    @Override public void leaveApp() { performGlobalAction(GLOBAL_ACTION_HOME); poke(200); }

    @Override public void swipeBlocked() { store.count("swipes"); }

    private java.lang.reflect.Constructor<?> newStroke, newBuilder;
    private java.lang.reflect.Method addStroke, build, dispatch;

    /** dispatchGesture arrived in Android 7, after the SDK this is compiled with, hence the reflection. Looked up once. */
    @Override public synchronized void touch(float x, float y, float toX, float toY, long ms) {
        if (toX != x) lastAcross = SystemClock.uptimeMillis();
        try {
            Path path = new Path(); path.moveTo(x, y);
            if (toX != x || toY != y) path.lineTo(Math.max(0, toX), toY);
            if (dispatch == null) {
                Class<?> stroke = Class.forName("android.accessibilityservice.GestureDescription$StrokeDescription");
                Class<?> builder = Class.forName("android.accessibilityservice.GestureDescription$Builder");
                newStroke = stroke.getConstructor(Path.class, long.class, long.class);
                newBuilder = builder.getConstructor();
                addStroke = builder.getMethod("addStroke", stroke); build = builder.getMethod("build");
                dispatch = AccessibilityService.class.getMethod("dispatchGesture", Class.forName("android.accessibilityservice.GestureDescription"),
                        Class.forName("android.accessibilityservice.AccessibilityService$GestureResultCallback"), Handler.class);
            }
            Object b = newBuilder.newInstance();
            addStroke.invoke(b, newStroke.newInstance(path, 0L, ms));
            dispatch.invoke(this, build.invoke(b), null, null);
        } catch (Exception e) { fail(e); }
    }

    private static final int AGAIN = 40, LONGEST = 400;

    /**
     * A lock can take a few tenths of a second before it feels anything, and a swipe that starts before that belongs to the app.
     * So keep taking it away until the lock works. Each touch of ours is cut short by the next one, and the last one by a touch
     * beside the screen, so the app never sees a whole tap.
     */
    @Override public void letGo(final float x, final float y) {
        final long end = SystemClock.uptimeMillis() + LONGEST;
        fast.post(new Runnable() { @Override public void run() {
            if (live == null) return;
            if (!shielded || shield.felt || SystemClock.uptimeMillis() > end) { touch(OUTSIDE, y, OUTSIDE, y, 10); return; }
            touch(x, y, x, y, 300);
            fast.postDelayed(this, AGAIN);
        } });
    }
    private static final float OUTSIDE = 20000;

    // ---------------------------------------------------------------- the other half

    /**
     * In split screen two apps are open at once. The rest of this class minds the one in use; this minds the one beside it,
     * with the same rules and a cover of its own. A tap that goes through makes it the half in use, and then it is not ours anymore.
     * Works on the scanner thread, apart from what a touch brings in.
     */
    private final class Beside implements Shield.Host {
        final Shield shield = new Shield(GuardService.this, this);
        boolean wanted;
        private volatile boolean shielded;
        private volatile Rules.Decision now = new Rules.Decision();
        private volatile AccessibilityNodeInfo root;
        private volatile int id = -1;
        private volatile boolean stuck;
        private int top, bottom, jumps;
        private volatile int[] guard;
        private String why = "";
        private long since, lastJump, seen;

        boolean covers(int window) { return shielded && window == id && window != -1; }

        void look(List<AccessibilityWindowInfo> all, AccessibilityWindowInfo mine, int keyboard) {
            Rect main = new Rect(); if (mine != null) mine.getBoundsInScreen(main);
            CharSequence mainPkg = null;
            ArrayList<Rect> above = new ArrayList<Rect>();   // Android lists them from front to back.
            for (AccessibilityWindowInfo w : all) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION || floating(w)) continue;
                Rect r = new Rect(); w.getBoundsInScreen(r);
                boolean hidden = false;   // A dialog or another app lies over it: a cover would lie over that too.
                for (Rect a : above) hidden |= Rect.intersects(a, new Rect(r.left + 8, r.top + 8, r.right - 8, r.bottom - 8));
                above.add(r);
                if (hidden || w == mine || r.isEmpty() || fills(r) || r.height() < size.y / 5) continue;
                AccessibilityNodeInfo top = w.getRoot();
                if (top == null || top.getPackageName() == null) {   // Busy for a moment. Don't drop a cover over that.
                    if (covers(w.getId()) && SystemClock.uptimeMillis() - seen < 800) { wanted = true; poke(100); return; }
                    continue;
                }
                String pkg = top.getPackageName().toString(), app = Rules.appFor(pkg);
                if (app == null || !store.active(app)) continue;
                if (Rect.intersects(r, main)) {   // The app's own small window, over the app.
                    if (mainPkg == null && mine.getRoot() != null) mainPkg = mine.getRoot().getPackageName();
                    if (mainPkg == null || pkg.contentEquals(mainPkg)) continue;
                }
                if (judge(app, pkg, top, w.getId(), all, r, keyboard)) return;
            }
        }

        private boolean judge(String app, String pkg, AccessibilityNodeInfo top, int window, List<AccessibilityWindowInfo> all, final Rect r, int keyboard) {
            boolean ours = covers(window), theirs = !ours && GuardService.this.shielded && winId == window;   // Theirs: it was the half in use until just now.
            final Rules.Screen s = screen(app, pkg, top, window, all, r, keyboard, ours || theirs, ours ? this.top : shieldTop, ours ? bottom : shieldBottom,
                    window == id ? guard : winId == window ? GuardService.this.guard : null);
            if (s == null || Rules.WEB.equals(app) && !active(Rules.siteFor(s.url))) return false;
            boolean linked = Rules.YT.equals(app) || Rules.FB.equals(app);
            if (linked) s.fromChat = fromChat(app);
            s.noStories = true;   // Bringing those back takes a press on Home, and that would take over from the half in use.
            s.inPlayer = xPlayer; s.xOwner = xOwner;
            final Rules.Decision d = Rules.decide(s);
            Rules.place(d, s.x, s.y);
            if (Rules.X.equals(app)) player(app, d);
            remember(app, d);
            if (linked) {
                if (d.kind == Rules.Kind.LOCK) { chatPass = true; passApp = app; }
                else if (chatPass && passApp.equals(app)) { chatPass = false; lastChat = -100000; }
            }
            if (d.kind == Rules.Kind.ALLOW && d.guard == null) return false;
            keepOffBars(d);
            if (keyboard > 0 && keyboard > r.top) d.bottom = Math.min(d.bottom, keyboard);
            if (d.kind != Rules.Kind.ALLOW && d.bottom - d.top < 60) return false;
            long t = SystemClock.uptimeMillis();
            if (window != id || !why.equals(app + d.why)) { why = app + d.why; since = t; jumps = 0; }
            root = top; id = window; now = d; seen = t; wanted = true;
            guard = d.guard;
            final boolean on = d.kind != Rules.Kind.ALLOW;
            shielded = on;
            this.top = d.stripTop > 0 ? d.stripTop : d.top; bottom = d.floor != null ? d.floor[1] : d.bottom;
            final String line = on ? line(app, d) : "", button = d.messages != null ? "Go to messages" : d.kind == Rules.Kind.COVER ? "Go back" : null;
            ui.post(new Runnable() { @Override public void run() {
                if (live == null || now != d) return;
                shield.guard(d.guard);
                if (!on) { off(); return; }
                shield.loose = Rules.X.equals(s.app);
                shield.frame(r.left, r.width());
                shield.floor(d.floor, d.hole);
                shield.strip(d.stripTop, d.top, d.row != null && !stuck);
                shield.show(d.kind, d.top, d.bottom, "Tama na.", line, button, d.kind == Rules.Kind.COVER || !d.why.equals("Explore"));
            } });
            if (!on) return true;
            // Pressing a tab makes this the half in use. So only a few times ever, and never while they type or while the other half is busy leaving a feed.
            boolean leave = d.jump != null && jumps < 3 && !typing && GuardService.this.now.kind == Rules.Kind.ALLOW;
            if (leave && t - lastJump > 700 && t - since >= FADE) { lastJump = t; jumps++; click(d.jump); }
            poke(leave ? 200 : t - lastTouch > AWAKE ? 3000 : HEARTBEAT);
            return true;
        }

        /** After each look: nothing here to block, so step away. */
        void rest() {
            if (wanted || !shielded && guard == null) return;
            shielded = false; guard = null; now = new Rules.Decision();
            ui.post(new Runnable() { @Override public void run() { if (!shielded && guard == null) { off(); shield.guard(null); } } });
        }

        private void off() { shield.hide(); shield.strip(0, 0, false); shield.floor(null, null); }

        @Override public void openMessages() {
            final Rules.Node n = now.messages;
            if (n == null) { backIn(id, root); return; }
            scanner.post(new Runnable() { @Override public void run() { click(n); poke(80); } });
        }
        @Override public void moveRow(final boolean forward) {
            final Rules.Node row = now.row;
            scanner.post(new Runnable() { @Override public void run() {
                if (row != null && !((AccessibilityNodeInfo) row.ref).performAction(forward ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) stuck = forward;
            } });
        }
        @Override public boolean floorTap(float x, float y) {
            int[] g = guard;
            if (g == null || x < g[0] || x > g[2] || y < g[1] || y > g[3]) return false;
            guardTapped(); return true;
        }
        @Override public void guardTapped() { GuardService.this.guardTapped(); }
        @Override public void leaveApp() { GuardService.this.leaveApp(); }
        @Override public void swipeBlocked() { GuardService.this.swipeBlocked(); }
        @Override public void touched() { }
        @Override public void stripTap() { }
        @Override public void touch(float x, float y, float toX, float toY, long ms) { GuardService.this.touch(x, y, toX, toY, ms); }
        @Override public void letGo(float x, float y) { }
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
            final View me = v;
            ui.postDelayed(new Runnable() { @Override public void run() { if (grab == me) dropGrab(); } }, 180000);
        } });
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
            if (s == null) msg = "Open Instagram, TikTok, YouTube, Facebook or X first, then try again.";
            else { store.setReport(Report.write(this, s, Rules.decide(s))); msg = "Saved. Open Tama Na to share it."; }
        } catch (RuntimeException e) { msg = "That didn't work. Try again."; }
        final String m = msg;
        ui.post(new Runnable() { @Override public void run() { Toast.makeText(GuardService.this, m, Toast.LENGTH_LONG).show(); } });
    }
}
