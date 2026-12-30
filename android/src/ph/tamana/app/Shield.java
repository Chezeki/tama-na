package ph.tamana.app;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The two things we draw over other apps: a solid cover, and an invisible swipe lock. Main thread only. */
final class Shield {
    interface Host {
        void openMessages();
        void leaveApp();
        void swipeBlocked();
        void guardTapped();
        void moveRow(boolean forward);
        void touched();
        /** A tap on the button band. True when it has been dealt with. */
        boolean floorTap(float x, float y);
        void stripTap();
        void touch(float x, float y, float toX, float toY, long ms);
        /** Take a finger that is already down away from the app, by touching the app itself at this spot. */
        void letGo(float x, float y);
    }

    static final int INK = 0xFF1B1A17, MANGO = 0xFFFFC22E, CREAM = 0xFFFFF6DF, RED = 0xFFE5383B;

    private final AccessibilityService svc;
    private final WindowManager wm;
    private final Host host;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final float dp;

    private View view;
    private WindowManager.LayoutParams lp;
    private Rules.Kind kind = Rules.Kind.ALLOW;
    private int wantTop, wantHeight;
    private String look = "";
    private long shownAt;
    private boolean curtain;

    private int frameLeft, frameWidth;

    /** Keep to the app's own window in split screen or a pop-up. 0, 0 is the whole phone. */
    void frame(int left, int width) {
        if (left == frameLeft && width == frameWidth) return;
        frameLeft = left; frameWidth = width;
        View old = view; view = null; kind = Rules.Kind.ALLOW; look = ""; pre = false;
        if (old != null) drop(old);
        strip(0, 0, false); floor(null, null);
    }
    private int wide() { return frameWidth > 0 ? frameWidth : WindowManager.LayoutParams.MATCH_PARENT; }

    Shield(AccessibilityService s, Host h) {
        svc = s; host = h;
        wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
        dp = s.getResources().getDisplayMetrics().density;
    }

    /** Covers fade away. Locks were never visible, so they just go. */
    void hide() {
        final View old = view; final WindowManager.LayoutParams p = lp; final boolean fade = kind == Rules.Kind.COVER;
        kind = Rules.Kind.ALLOW; look = ""; view = null;
        if (old == null) return;
        sweepSoon();
        if (!fade) { drop(old); return; }
        p.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try { wm.updateViewLayout(old, p); } catch (RuntimeException ignored) { }
        // Stay at least a moment, or a quick exit turns into a flicker.
        // Only curtains need that. A cover you are walking away from should be gone.
        long wait = curtain ? Math.max(0, 320 - (SystemClock.uptimeMillis() - shownAt)) : 0, fade2 = curtain ? 200 : 110;
        old.animate().alpha(0f).setStartDelay(wait).setDuration(fade2).start();
        ui.postDelayed(new Runnable() { @Override public void run() { drop(old); } }, wait + fade2 + 30);
    }

    /** Everything off, right now. */
    void clearAll() {
        View old = view; view = null; kind = Rules.Kind.ALLOW; look = "";
        if (old != null) drop(old);
        guard(null); strip(0, 0, false); floor(null, null); watch(false); closeCard();
        sweep();
    }

    /** Every window of ours that Android still has, so none can be forgotten. */
    private final java.util.Set<View> up = new java.util.HashSet<View>();
    private void add(View v, WindowManager.LayoutParams p) { wm.addView(v, p); up.add(v); }
    private void drop(View v) { up.remove(v); try { wm.removeView(v); } catch (RuntimeException ignored) { } }

    /** Takes down whatever is up but not in use anymore. Covers that fade out get the time for it first. */
    void sweepSoon() { ui.removeCallbacks(sweep); ui.postDelayed(sweep, 1500); }
    private final Runnable sweep = new Runnable() { @Override public void run() { sweep(); } };
    private void sweep() {
        for (View v : new java.util.ArrayList<View>(up)) if (v != view && v != floor && v != strip && v != gate && v != card && v != watcher) drop(v);
    }

    private boolean faded;

    /** The cover steps out of sight at once, but still blocks touches until we know where we ended up. */
    void fadeCover() {
        if (view == null || kind != Rules.Kind.COVER) return;
        faded = true;
        view.animate().alpha(0f).setStartDelay(0).setDuration(110).start();
    }

    private Lock floor;
    private String floorAt = "";

    /** The band behind the bottom buttons. Paints over the gaps around a floating bar, and lets only taps through. */
    void floor(final int[] band, int[] hole) {
        String at = java.util.Arrays.toString(band) + java.util.Arrays.toString(hole);
        if (floor != null && at.equals(floorAt)) return;
        if (floor != null) { drop(floor); floor = null; }
        if (band == null || band[1] <= band[0]) return;
        floorAt = at;
        final Lock v = new Lock(svc, "", false);
        v.isFloor = true;
        if (hole != null) v.hole = new RectF(hole[0] - frameLeft, hole[1] - band[0], hole[2] - frameLeft, hole[3] - band[0]);
        v.own = params(wide(), band[1] - band[0], frameLeft, band[0]);
        try { add(v, v.own); floor = v; } catch (RuntimeException e) { return; }
        v.post(new Runnable() { @Override public void run() {
            if (floor != v) return;
            int[] p = new int[2]; v.getLocationOnScreen(p);
            if (p[1] != band[0] && Math.abs(band[0] - p[1]) < 400) { v.own.y += band[0] - p[1]; try { wm.updateViewLayout(v, v.own); } catch (RuntimeException ignored) { } }
        } });
    }

    private View card;

    /** A short question near the bottom of the screen. Goes away by itself. */
    void card(String title, String line, String yes, final Runnable onYes) {
        closeCard();
        LinearLayout box = new LinearLayout(svc);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(22), px(20), px(22), px(14));
        GradientDrawable g = new GradientDrawable(); g.setColor(INK); g.setCornerRadius(px(20)); g.setStroke(px(2), MANGO);
        box.setBackground(g);
        TextView t = words(title, 19, MANGO, true); t.setGravity(Gravity.LEFT); box.addView(t);
        TextView l = words(line, 15, CREAM, false); l.setGravity(Gravity.LEFT); l.setPadding(0, px(6), 0, px(14)); box.addView(l);
        LinearLayout row = new LinearLayout(svc);
        TextView y = words(yes, 15, INK, true);
        GradientDrawable b = new GradientDrawable(); b.setColor(MANGO); b.setCornerRadius(px(12));
        y.setBackground(b); y.setPadding(px(18), px(12), px(18), px(12));
        y.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { closeCard(); onYes.run(); } });
        TextView n = words("Not now", 15, CREAM, false); n.setPadding(px(20), px(12), px(20), px(12));
        n.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { closeCard(); } });
        row.addView(y); row.addView(n); box.addView(row);
        WindowManager.LayoutParams p = params(svc.getResources().getDisplayMetrics().widthPixels - px(32), WindowManager.LayoutParams.WRAP_CONTENT, 0, px(110));
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        try { add(box, p); card = box; } catch (RuntimeException e) { return; }
        final View me = box;
        ui.postDelayed(new Runnable() { @Override public void run() { if (card == me) closeCard(); } }, 25000);
    }

    void closeCard() { if (card != null) { drop(card); card = null; } }

    private View watcher;

    /** One invisible pixel that hears that a touch happened somewhere, but not where or on what. */
    void watch(boolean on) {
        if (on == (watcher != null)) return;
        if (!on) { drop(watcher); watcher = null; return; }
        View v = new View(svc) {
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_OUTSIDE) host.touched();
                return false;
            }
        };
        WindowManager.LayoutParams p = params(1, 1, 0, 0);
        p.flags |= WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        try { add(v, p); watcher = v; } catch (RuntimeException ignored) { }
    }

    /**
     * A finger that was already moving when the lock went up still belongs to the app below.
     * Android drops it as soon as we send a touch of our own, so tap our own lock, which ignores that tap.
     */
    void cancelTouch() {
        if (view == null) return;
        if (!(view instanceof Lock)) {   // A cover. Up to Android 14 any touch of ours will do, so make one beside the screen, where it can't press anything.
            if (EDGE == 0) host.touch(OUTSIDE, wantTop + wantHeight / 2f, OUTSIDE, wantTop + wantHeight / 2f, 10);
            return;
        }
        final Lock v = (Lock) view;
        if (EDGE > 0) { felt = false; host.letGo(frameLeft, wantTop + wantHeight / 2f); return; }
        final float gx = frameLeft + 24 * dp, gy = wantTop + wantHeight / 2f;
        v.ghostX = gx; v.ghostY = gy; v.ghostUntil = SystemClock.uptimeMillis() + 400;
        v.post(new Runnable() { @Override public void run() {
            v.postDelayed(new Runnable() { @Override public void run() { if (view == v) host.touch(gx, gy, gx, gy, 20); } }, 40);
        } });
    }

    /**
     * Since Android 15 a touch on our own lock no longer takes the finger away from the app: only a touch on the app does.
     * So there the lock leaves this one column of pixels at the left edge free, for our own touch to reach the app.
     */
    private static final int EDGE = android.os.Build.VERSION.SDK_INT >= 35 ? 1 : 0;
    private static final float OUTSIDE = 20000;
    /** A real finger has landed on the lock, so it works and nothing needs taking away anymore. */
    volatile boolean felt;

    private Lock strip;
    private int stripTop, stripBottom;

    /** Holds the page still above the cover. */
    void strip(int top, int bottom, boolean rowMoves) {
        boolean want = top > 0 && bottom > top;
        if (strip != null && want) {
            strip.rowMoves = rowMoves;
            if (top == stripTop && bottom == stripBottom) return;
        }
        if (strip != null) { drop(strip); strip = null; }
        if (!want) return;
        stripTop = top; stripBottom = bottom;
        final Lock v = new Lock(svc, "No scrolling here", true);
        v.rowMoves = rowMoves;
        v.own = params(wide(), bottom - top, frameLeft, top);
        try { add(v, v.own); strip = v; } catch (RuntimeException e) { return; }
        final int want0 = top;
        v.post(new Runnable() { @Override public void run() {
            if (strip != v) return;
            int[] at = new int[2]; v.getLocationOnScreen(at);
            if (at[1] != want0 && Math.abs(want0 - at[1]) < 400) { v.own.y += want0 - at[1]; try { wm.updateViewLayout(v, v.own); } catch (RuntimeException ignored) { } }
        } });
    }

    private View gate;
    private WindowManager.LayoutParams gateLp;
    private int[] gateAt;

    /** An invisible stop over one button. Null removes it. */
    void guard(final int[] r) {
        if (r == null ? gate == null : gate != null && java.util.Arrays.equals(r, gateAt)) return;
        if (gate != null) { drop(gate); gate = null; }
        gateAt = r;
        if (r == null) return;
        final View v = new View(svc);
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { host.guardTapped(); } });
        gateLp = params(r[2] - r[0], r[3] - r[1], r[0], r[1]);
        try { add(v, gateLp); gate = v; } catch (RuntimeException e) { return; }
        v.post(new Runnable() { @Override public void run() {
            if (gate != v) return;
            int[] at = new int[2]; v.getLocationOnScreen(at);
            if (at[0] == r[0] && at[1] == r[1]) return;
            gateLp.x += r[0] - at[0]; gateLp.y += r[1] - at[1];
            try { wm.updateViewLayout(v, gateLp); } catch (RuntimeException ignored) { }
        } });
    }

    private static WindowManager.LayoutParams params(int w, int h, int x, int y) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(w, h,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP | Gravity.LEFT;
        p.x = x; p.y = y;
        p.setTitle("Tama Na");
        try { WindowManager.LayoutParams.class.getField("layoutInDisplayCutoutMode").setInt(p, 1); } catch (Exception ignored) { }
        try { WindowManager.LayoutParams.class.getMethod("setFitInsetsTypes", int.class).invoke(p, 0); } catch (Exception ignored) { }
        return p;
    }

    boolean pre;

    /** A silent lock for a moment after a tap, in case that tap is opening a reel. Taps still work. */
    void preLock(int top, int bottom) {
        if (view != null) return;
        show(Rules.Kind.LOCK, top, bottom, "", "", null, true);
        pre = true;
    }
    void endPre() { if (pre) { pre = false; hide(); } }

    /** sideways: let left and right swipes through, for posts with several photos. */
    void show(Rules.Kind k, int top, int bottom, String title, String line, String button, boolean sideways) {
        pre = false;
        int height = bottom - top;
        String l = k + title + line + button + sideways + (height < 260 * dp);
        if (view != null && k == kind && l.equals(look)) {
            if (faded) { faded = false; view.animate().alpha(1f).setStartDelay(0).setDuration(160).start(); }
            if (top != wantTop || height != wantHeight) {
                lp.y += top - wantTop; lp.height = height;
                wantTop = top; wantHeight = height;
                update();
                view.post(settle);
            }
            return;
        }
        if (k == Rules.Kind.LOCK && view instanceof Lock) {   // Already locked: relabel it, never leave a gap.
            Lock v = (Lock) view;
            v.line = line; v.sideways = sideways; look = l;
            lp.y += top - wantTop; lp.height = height; wantTop = top; wantHeight = height;
            update();
            v.post(settle);
            return;
        }
        final View under = view;
        if (under != null && kind == Rules.Kind.COVER && k == Rules.Kind.COVER) {
            view = null;
            ui.postDelayed(new Runnable() { @Override public void run() { drop(under); } }, 260);
        } else if (under instanceof Lock && k == Rules.Kind.COVER) {   // Keep the lock until the cover can take touches, or a swipe fits in between.
            view = null;
            ui.postDelayed(new Runnable() { @Override public void run() { drop(under); } }, 260);
        } else hide();
        curtain = title.isEmpty(); faded = false;
        kind = k; look = l; shownAt = SystemClock.uptimeMillis(); wantTop = top; wantHeight = height;
        view = k == Rules.Kind.COVER ? cover(title, line, button, height) : new Lock(svc, line, sideways);
        if (k == Rules.Kind.LOCK) felt = false;
        lp = params(wide(), height, frameLeft + (view instanceof Lock ? EDGE : 0), top);
        if (view instanceof Lock) ((Lock) view).own = lp;
        // Ease in. A hard cut to a dark screen feels like a jumpscare.
        if (k == Rules.Kind.COVER) { view.setAlpha(0f); view.animate().alpha(1f).setDuration(title.isEmpty() ? 120 : 220).start(); }
        try { add(view, lp); view.post(settle); } catch (RuntimeException e) { view = null; kind = Rules.Kind.ALLOW; look = ""; }
    }

    /** Phones disagree about where y = 0 is, so check where we landed and correct it. */
    private final Runnable settle = new Runnable() {
        @Override public void run() {
            if (view == null || view.getHeight() == 0) return;
            int[] at = new int[2];
            view.getLocationOnScreen(at);
            int off = wantTop - at[1];
            if (off != 0 && Math.abs(off) < 400) { lp.y += off; update(); }
        }
    };

    private void update() { try { if (view != null) wm.updateViewLayout(view, lp); } catch (RuntimeException ignored) { } }

    /** X skips with a double tap and then single taps. After the first one, let the next ones reach it directly. */
    boolean loose;
    private static final int LOOSE = 480;

    /** Another tap while the lock was aside: stay aside a little longer. */
    void stretch() {
        if (!loose || !(view instanceof Lock)) return;
        Lock v = (Lock) view;
        if ((v.own.flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) == 0) return;
        if (SystemClock.uptimeMillis() - v.asideAt > 4000) return;   // Long enough. Nobody skips for that long.
        v.removeCallbacks(v.back); v.postDelayed(v.back, LOOSE);
    }

    private static final int ASIDE = 60;

    /** Step aside for a moment so a real tap (pause, like, reply) reaches the app underneath. */
    private void pass(final Lock v, final float x, final float y, final float toX, final float toY, final long ms) {
        v.own.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try { wm.updateViewLayout(v, v.own); } catch (RuntimeException e) { v.own.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE; return; }
        v.asideAt = SystemClock.uptimeMillis();
        ui.postDelayed(new Runnable() { @Override public void run() { host.touch(x, y, toX, toY, ms); } }, ASIDE);
        v.removeCallbacks(v.back);
        // Once the finger is down below, Android keeps that touch there, so the lock can return before it lifts.
        v.sentX = x; v.sentY = y; v.sentAt = SystemClock.uptimeMillis();
        v.postDelayed(v.back, loose ? LOOSE : ASIDE + 90);
    }

    private int px(float v) { return Math.round(v * dp); }

    private View cover(String title, String line, String button, int height) {
        boolean small = height < 260 * dp;
        LinearLayout box = new LinearLayout(svc);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(INK);
        box.setPadding(px(32), px(12), px(32), px(12));
        box.setClickable(true);
        if (title.isEmpty()) {   // The curtain: just the mark, while we change pages behind it.
            box.addView(new Mark(svc), new LinearLayout.LayoutParams(px(44), px(62)));
            return box;
        }
        if (!small) {
            LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(px(76), px(108));
            m.bottomMargin = px(24);
            box.addView(new Mark(svc), m);
        }
        box.addView(words(title, small ? 22 : 34, MANGO, true));
        TextView sub = words(line, small ? 14 : 17, CREAM, false);
        sub.setPadding(0, px(8), 0, px(small ? 10 : 28));
        box.addView(sub);
        if (button != null) {
            TextView go = words(button, 16, INK, true);
            GradientDrawable g = new GradientDrawable(); g.setColor(MANGO); g.setCornerRadius(px(14));
            go.setBackground(g);
            go.setPadding(px(28), px(14), px(28), px(14));
            go.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { host.openMessages(); } });
            box.addView(go);
        }
        TextView bye = words("Close the app", 15, CREAM, false);
        bye.setPadding(px(24), px(16), px(24), px(16));
        bye.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { host.leaveApp(); } });
        box.addView(bye);
        return box;
    }

    private TextView words(String t, float sp, int color, boolean bold) {
        TextView v = new TextView(svc);
        v.setText(t); v.setTextSize(sp); v.setTextColor(color); v.setGravity(Gravity.CENTER);
        if (bold) v.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        v.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return v;
    }

    /** The logo: a feed that gets to a full stop. */
    private static final class Mark extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Mark(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            float u = Math.min(getWidth() / 38f, getHeight() / 54f);
            c.translate((getWidth() - 38 * u) / 2, (getHeight() - 54 * u) / 2);
            p.setColor(CREAM);
            float[][] cards = {{0, 0, 38, 12}, {4, 14.5f, 34, 25.5f}, {8, 28, 30, 38}};
            for (float[] r : cards) c.drawRoundRect(new RectF(r[0] * u, r[1] * u, r[2] * u, r[3] * u), 3.2f * u, 3.2f * u, p);
            p.setColor(RED);
            c.drawCircle(19 * u, 47.5f * u, 6.2f * u, p);
        }
    }

    /** Invisible. Swallows swipes, passes taps through. */
    private final class Lock extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private String line;
        private final int slop;
        private boolean sideways;
        boolean rowMoves, ghost, isFloor;
        RectF hole;
        float ghostX, ghostY, sentX, sentY; long ghostUntil, sentAt = -10000, asideAt; boolean retry;
        WindowManager.LayoutParams own;
        final Runnable back = new Runnable() { @Override public void run() {
            own.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            try { wm.updateViewLayout(Lock.this, own); } catch (RuntimeException ignored) { }
        } };
        private float x, y; private long at, until; private boolean moved, many, across;

        Lock(Context c, String line, boolean sideways) {
            super(c); this.line = line; this.sideways = sideways;
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
            p.setTextSize(15 * dp); p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN)
                ghost = SystemClock.uptimeMillis() < ghostUntil && Math.abs(e.getRawX() - ghostX) < 4 && Math.abs(e.getRawY() - ghostY) < 4;
            // Our own tap came back up because the phone was slow to let it through. Send it once more, never round and round.
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && SystemClock.uptimeMillis() - sentAt < 400 && Math.abs(e.getRawX() - sentX) < 1.5f && Math.abs(e.getRawY() - sentY) < 1.5f) {
                ghost = true;
                if (retry) { retry = false; pass(this, sentX, sentY, sentX, sentY, 30); }
            }
            if (ghost) return true;
            felt = true;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x = e.getRawX(); y = e.getRawY(); at = e.getEventTime(); moved = many = across = false; break;
                case MotionEvent.ACTION_POINTER_DOWN: many = true; break;
                case MotionEvent.ACTION_MOVE:
                    if (!moved && Math.hypot(e.getRawX() - x, e.getRawY() - y) > slop) {
                        moved = true;
                        across = sideways && Math.abs(e.getRawX() - x) > 1.5f * Math.abs(e.getRawY() - y);
                        if (across) { if (rowMoves) host.moveRow(e.getRawX() < x); break; }
                        if (line.isEmpty()) break;
                        until = System.currentTimeMillis() + 1300;
                        host.swipeBlocked(); invalidate();
                        postInvalidateDelayed(1350);
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    long ms = Math.max(30, Math.min(900, e.getEventTime() - at));
                    if (!moved && ms < 250) ms = 30;   // A tap. Done sooner, so a second one doesn't run into it.
                    if (many) break;
                    if (!moved) {
                        if (isFloor && host.floorTap(x, y)) break;
                        if (this == strip) host.stripTap();
                        retry = true;
                        pass(this, x, y, x, y, ms);
                    }
                    else if (across && !rowMoves) { retry = false; pass(this, x, y, e.getRawX(), y, Math.max(80, Math.min(400, ms))); }
                    break;
                default: break;
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            if (hole != null) {
                android.graphics.Path q = new android.graphics.Path();
                q.setFillType(android.graphics.Path.FillType.EVEN_ODD);
                q.addRect(0, 0, getWidth(), getHeight(), android.graphics.Path.Direction.CW);
                float round = hole.height() / 2;
                q.addRoundRect(hole, round, round, android.graphics.Path.Direction.CW);
                p.setColor(INK);
                c.drawPath(q, p);
            }
            if (line.isEmpty() || System.currentTimeMillis() > until) return;
            float w = p.measureText(line) / 2 + 22 * dp, cx = getWidth() / 2f, cy = getHeight() * 0.42f;
            p.setColor(INK);
            c.drawRoundRect(new RectF(cx - w, cy - 24 * dp, cx + w, cy + 24 * dp), 14 * dp, 14 * dp, p);
            p.setColor(MANGO);
            c.drawText(line, cx, cy + 5 * dp, p);
        }
    }
}
