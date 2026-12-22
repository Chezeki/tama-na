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
        void touch(float x, float y, float toX, float toY, long ms);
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

    Shield(AccessibilityService s, Host h) {
        svc = s; host = h;
        wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE);
        dp = s.getResources().getDisplayMetrics().density;
    }

    void hide() {
        kind = Rules.Kind.ALLOW; look = "";
        ui.removeCallbacks(touchable);
        if (view != null) { try { wm.removeView(view); } catch (RuntimeException ignored) { } view = null; }
    }

    private View gate;
    private WindowManager.LayoutParams gateLp;
    private int[] gateAt;

    /** An invisible stop over one button. Null removes it. */
    void guard(final int[] r) {
        if (r == null ? gate == null : gate != null && java.util.Arrays.equals(r, gateAt)) return;
        if (gate != null) { try { wm.removeView(gate); } catch (RuntimeException ignored) { } gate = null; }
        gateAt = r;
        if (r == null) return;
        final View v = new View(svc);
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { host.guardTapped(); } });
        gateLp = params(r[2] - r[0], r[3] - r[1], r[0], r[1]);
        try { wm.addView(v, gateLp); gate = v; } catch (RuntimeException e) { return; }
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

    /** sideways: let left and right swipes through, for posts with several photos. */
    void show(Rules.Kind k, int top, int bottom, String title, String line, String button, boolean sideways) {
        int height = bottom - top;
        String l = k + title + line + button + sideways + (height < 260 * dp);
        if (view != null && k == kind && l.equals(look)) {
            if (top != wantTop || height != wantHeight) {
                lp.y += top - wantTop; lp.height = height;
                wantTop = top; wantHeight = height;
                update();
                view.post(settle);
            }
            return;
        }
        hide();
        kind = k; look = l; wantTop = top; wantHeight = height;
        view = k == Rules.Kind.COVER ? cover(title, line, button, height) : new Lock(svc, line, sideways);
        lp = params(WindowManager.LayoutParams.MATCH_PARENT, height, 0, top);
        // Ease in. A hard cut to a dark screen feels like a jumpscare.
        if (k == Rules.Kind.COVER) { view.setAlpha(0f); view.animate().alpha(1f).setDuration(220).start(); }
        try { wm.addView(view, lp); view.post(settle); } catch (RuntimeException e) { view = null; kind = Rules.Kind.ALLOW; look = ""; }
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

    private final Runnable touchable = new Runnable() {
        @Override public void run() {
            if (view == null) return;
            lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            update();
        }
    };

    /** Step aside for a moment so a real tap (pause, like, reply) reaches the app underneath. */
    private void pass(final float x, final float y, final float toX, final float toY, final long ms) {
        lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        update();
        ui.postDelayed(new Runnable() { @Override public void run() { host.touch(x, y, toX, toY, ms); } }, 60);
        ui.removeCallbacks(touchable);
        ui.postDelayed(touchable, 60 + ms + 140);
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
        private final String line;
        private final int slop;
        private final boolean sideways;
        private float x, y; private long at, until; private boolean moved, many, across;

        Lock(Context c, String line, boolean sideways) {
            super(c); this.line = line; this.sideways = sideways;
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
            p.setTextSize(15 * dp); p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    x = e.getRawX(); y = e.getRawY(); at = e.getEventTime(); moved = many = across = false; break;
                case MotionEvent.ACTION_POINTER_DOWN: many = true; break;
                case MotionEvent.ACTION_MOVE:
                    if (!moved && Math.hypot(e.getRawX() - x, e.getRawY() - y) > slop) {
                        moved = true;
                        across = sideways && Math.abs(e.getRawX() - x) > 1.5f * Math.abs(e.getRawY() - y);
                        if (across) break;
                        until = System.currentTimeMillis() + 1300;
                        host.swipeBlocked(); invalidate();
                        postInvalidateDelayed(1350);
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    long ms = Math.max(30, Math.min(900, e.getEventTime() - at));
                    if (many) break;
                    if (!moved) pass(x, y, x, y, ms);
                    else if (across) pass(x, y, e.getRawX(), y, Math.max(80, Math.min(400, ms)));
                    break;
                default: break;
            }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            if (System.currentTimeMillis() > until) return;
            float w = p.measureText(line) / 2 + 22 * dp, cx = getWidth() / 2f, cy = getHeight() * 0.42f;
            p.setColor(INK);
            c.drawRoundRect(new RectF(cx - w, cy - 24 * dp, cx + w, cy + 24 * dp), 14 * dp, 14 * dp, p);
            p.setColor(MANGO);
            c.drawText(line, cx, cy + 5 * dp, p);
        }
    }
}
