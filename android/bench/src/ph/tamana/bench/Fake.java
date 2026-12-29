package ph.tamana.bench;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.*;
import android.widget.*;

/**
 * A stand-in for the real apps, with the same part names and nothing else. Only used on a test phone at GitHub.
 * It writes down every page turned and every tap, so a script can tell what got through.
 */
public class Fake extends Activity {
    int W, H; float dp; FrameLayout root; String at = ""; long jank; boolean controls = true;
    static void log(String s) { Log.i("BENCH", SystemClock.uptimeMillis() + " " + s); }

    @Override protected void onCreate(Bundle b) { super.onCreate(b); setContentView(new FrameLayout(this)); findViewById(android.R.id.content).post(new Runnable() { @Override public void run() { size(); show(getIntent()); } }); }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) { super.onConfigurationChanged(c); getWindow().getDecorView().postDelayed(new Runnable() { @Override public void run() { size(); go(at); } }, 400); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); size(); show(i); }
    void size() { android.graphics.Point p = new android.graphics.Point(); getWindowManager().getDefaultDisplay().getSize(p); W = p.x; H = p.y; View c = findViewById(android.R.id.content); if (c != null && c.getHeight() > 0) { W = c.getWidth(); H = c.getHeight(); } dp = getResources().getDisplayMetrics().density; }
    void show(Intent i) { jank = i.getIntExtra("jank", 700); controls = i.getIntExtra("bare", 0) == 0; String s = i.getStringExtra("screen"); go(s == null ? "home" : s); }

    long moves; @Override public boolean dispatchTouchEvent(MotionEvent e) {
        int a = e.getActionMasked(); if (a == 0) moves = 0; if (a == 2) moves++; boolean r = super.dispatchTouchEvent(e);
        if (a != 2 && getIntent().getIntExtra("touches", 0) == 1) Log.i("HAND", (a == 0 ? "down" : a == 1 ? "up" : a == 3 ? "CANCEL" : "" + a) + " moves " + moves + " y " + (int) e.getRawY() + " after " + (e.getEventTime() - e.getDownTime()));
        return r;
    }

    int id(String n) { return getResources().getIdentifier(n, "id", getPackageName()); }
    <T extends View> T put(ViewGroup in, T v, String id, int l, int t, int w, int h) {
        if (id != null) v.setId(id(id));
        if (in instanceof FrameLayout) { FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h); p.leftMargin = l; p.topMargin = t; in.addView(v, p); }
        else in.addView(v, new LinearLayout.LayoutParams(w, h));
        return v;
    }
    TextView text(String s, int color) { TextView v = new TextView(this); v.setText(s); v.setBackgroundColor(color); v.setTextColor(Color.BLACK); v.setGravity(Gravity.CENTER); return v; }
    View tap(final View v, final String what, final Runnable go) {
        v.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { log("TAP " + what); if (go != null) go.run(); } }); return v; }
    Runnable to(final String s) { return new Runnable() { @Override public void run() { go(s); } }; }

    void go(String s) {
        at = s; log("SCREEN " + s);
        root = new FrameLayout(this); root.setBackgroundColor(Color.WHITE);
        if (getPackageName().contains("browser")) web(s); else if (getPackageName().contains("twitter")) x(s); else insta(s);
        setContentView(root);
        final FrameLayout r = root;
        r.post(new Runnable() { @Override public void run() { int[] p = new int[2]; r.getLocationOnScreen(p); log("ORIGIN " + p[0] + " " + p[1] + " " + r.getWidth() + " " + r.getHeight()); } });
    }

    @Override public void onBackPressed() {
        log("BACK from " + at);
        if (getPackageName().contains("browser") && !at.equals("example.org")) go("example.org"); else if (at.equals("reel")) go("chat"); else if (at.equals("clip")) go("marks"); else if (at.equals("chat") || at.equals("results")) go("inbox"); else super.onBackPressed();
    }

    void insta(String s) {
        int bar = (int) (56 * dp), tabs = (int) (64 * dp), navTop = H - tabs - (int) (12 * dp);
        boolean bottom = !s.equals("chat") && !s.equals("words") && !s.equals("reel");
        if (s.equals("home")) {
            put(root, scroller("FEED", 40), null, 0, bar + (int) (110 * dp), W, H);
            put(root, text("Logo", 0xFFEEEEEE), "main_feed_action_bar", 0, 0, W, bar);
            HorizontalScrollView hs = new HorizontalScrollView(this); LinearLayout row = new LinearLayout(this); hs.addView(row);
            for (int i = 0; i < 9; i++) { View c = put(row, text("" + i, 0xFFCCCCFF), null, 0, 0, W / 4, (int) (100 * dp)); c.setContentDescription("person " + i + "'s story"); tap(c, "story " + i, null); }
            put(root, hs, "reels_tray_container", 0, bar, W, (int) (110 * dp));
        } else if (s.equals("chat") || s.equals("words")) {
            put(root, text("A friend", 0xFFEEEEEE), "direct_thread_header", 0, 0, W, bar);
            ScrollView sv = scroller("CHAT", 0); LinearLayout l = (LinearLayout) sv.getChildAt(0);
            for (int i = 0; i < 30; i++) { final boolean reel = i % 3 == 1 && s.equals("chat"); TextView v = put(l, text(reel ? "a reel" : "hello " + i, reel ? 0xFFFFCCCC : 0xFFEEFFEE), null, 0, 0, W, (int) ((reel ? 260 : 90) * dp));
                tap(v, reel ? "reel" : "message", reel ? new Runnable() { @Override public void run() { SystemClock.sleep(jank / 2); go("reel"); root.post(new Runnable() { @Override public void run() { SystemClock.sleep(jank / 2); } }); } } : null); }
            put(root, sv, "direct_thread_list", 0, bar, W, H - bar * 2);
            final EditText e = put(root, new EditText(this), "row_thread_composer_edittext", 0, H - bar, W, bar); e.setHint("Message"); e.setTextColor(Color.BLACK); e.setInputType(1 | 0x80000);
            e.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence a, int b, int c, int d) { } public void onTextChanged(CharSequence a, int b, int c, int d) { log("TYPED " + a.length() + " " + a); } public void afterTextChanged(android.text.Editable a) { } });
        } else if (s.equals("reel")) {
            Pager p = new Pager(this, true); put(root, p, "clips_viewer_view_pager", 0, 0, W, H);
            put(root, text("Reply", 0xFFDDDDDD), "reply_bar_container", 0, H - bar * 2, W, bar);
        } else if (s.equals("clips")) put(root, new Pager(this, false), "clips_viewer_view_pager", 0, 0, W, H);
        else if (s.equals("explore") || s.equals("results")) {
            ScrollView sv = scroller("EXPLORE", 0); LinearLayout l = (LinearLayout) sv.getChildAt(0);
            if (s.equals("results")) for (int i = 0; i < 2; i++) { TextView v = put(l, text("someone", 0xFFEEFFEE), "row_search_user_username", 0, 0, W, (int) (60 * dp)); tap(v, "account", to("profile")); }
            for (int r = 0; r < 14; r++) { LinearLayout row = new LinearLayout(this); put(l, row, null, 0, 0, W, W * 4 / 9); for (int c = 0; c < 3; c++) put(row, text(r + "," + c, 0xFF000000 | (r * 40 + c * 70) % 255 << 8 | 0x880088), null, 0, 0, W / 3, W * 4 / 9); }
            put(root, sv, null, 0, bar, W, H - bar);
            tap(put(root, text("Search", 0xFFEEEEEE), "action_bar_search_edit_text", 0, 0, W, bar), "search", null);
        } else if (s.equals("profile")) { put(root, scroller("PROFILE", 40), null, 0, bar * 3, W, H - bar * 3); put(root, text("Profile", 0xFFEEEEEE), "profile_header_container", 0, 0, W, bar * 3); }
        else { put(root, text("Inbox", 0xFFEEEEEE), "direct_inbox_action_bar", 0, 0, W, bar); tap(put(root, text("A friend", 0xFFEEFFEE), null, 0, bar, W, bar), "thread", to("chat")); }
        if (!bottom) return;
        // A floating bar with gaps around it, like the current app.
        FrameLayout t = new FrameLayout(this); t.setBackgroundColor(0xFF222222); int side = (int) (16 * dp); put(root, t, "tab_bar", side, navTop, W - 2 * side, tabs);
        String[][] all = {{"feed_tab", "home"}, {"clips_tab", "clips"}, {"direct_tab", "inbox"}, {"search_tab", "explore"}, {"profile_tab", "profile"}};
        int one = (W - 2 * side) / 5;
        for (int i = 0; i < 5; i++) { View v = put(t, text(all[i][1], 0xFFAAAAAA), all[i][0], i * one, 0, one, tabs); v.setSelected(all[i][1].equals(s) || s.equals("results") && i == 3); tap(v, "tab " + all[i][1], to(all[i][1])); }
    }

    /** A browser: an address bar and a long page. The screen is the address. With "slide" the bar leaves after that many milliseconds. */
    void web(String url) {
        int bar = (int) (56 * dp); boolean brave = getPackageName().contains("brave"); final String name = brave ? "BRAVE" : "OPERA";
        put(root, scroller(name, 40), null, 0, bar, W, H - bar);
        final View b = tap(put(root, text(url, 0xFFEEEEEE), brave ? "url_bar" : "url_field", 0, 0, W, bar), "address " + name, null);
        long ms = getIntent().getIntExtra("slide", 0);
        if (ms > 0) b.postDelayed(new Runnable() { @Override public void run() { root.removeView(b); log("SLID " + name); } }, ms);
    }

    /** X has no names on its parts, apart from the video itself. */
    void x(String s) {
        int bar = (int) (56 * dp);
        if (s.equals("clip") && !controls) { Pager p = new Pager(this, true); put(root, p, "ImmersiveVideo", 0, 0, W, H - (int) (110 * dp)); return; }
        if (s.equals("clip")) {
            int seek = H - (int) (110 * dp);
            Pager p = new Pager(this, true); p.names = true; put(root, p, "ImmersiveVideo", 0, 0, W, seek);
            p.name = put(root, text("@someone", 0xFFDDDDDD), null, bar, seek - bar * 2, W / 3, bar / 2);
            SeekBar k = new SeekBar(this); k.setMax(1000); put(root, k, null, 0, seek, W, (int) (28 * dp));
            k.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { @Override public void onProgressChanged(SeekBar q, int v, boolean u) { if (u) log("SEEK " + v); } @Override public void onStartTrackingTouch(SeekBar q) { } @Override public void onStopTrackingTouch(SeekBar q) { } });
            return;
        }
        if (s.equals("marks")) { put(root, text("Bookmarks", 0xFFEEEEEE), null, 0, 0, W, bar); ScrollView v = scroller("MARKS", 0); LinearLayout l = (LinearLayout) v.getChildAt(0);
            for (int i = 0; i < 12; i++) tap(put(l, text("video", 0xFFFFCCCC), null, 0, 0, W, (int) (220 * dp)), "video", to("clip")); put(root, v, null, 0, bar, W, H - bar); return; }
        put(root, scroller(s.equals("home") ? "TIMELINE" : "OTHER", 40), null, 0, bar, W, H - bar * 2);
        String[] n = {"Home", "Search", "Grok", "Notifications", "Chat"};
        for (int i = 0; i < 5; i++) { final String to = i == 0 ? "home" : i == 4 ? "inbox" : "other" + i; View v = put(root, text("", 0xFFAAAAAA), null, i * W / 5, H - bar, W / 5, bar); v.setContentDescription(n[i]); v.setSelected(to.equals(s)); tap(v, "tab " + n[i], to(to)); }
    }

    ScrollView scroller(final String name, int rows) {
        ScrollView v = new ScrollView(this) { int last; @Override public CharSequence getAccessibilityClassName() { return name.equals("BRAVE") || name.equals("OPERA") ? "android.webkit.WebView" : super.getAccessibilityClassName(); } @Override protected void onScrollChanged(int l, int t, int ol, int ot) { super.onScrollChanged(l, t, ol, ot); if (Math.abs(t - last) > 60 * dp) { last = t; log(name + " " + t); } } };
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); v.addView(l);
        for (int i = 0; i < rows; i++) put(l, text("post " + i, i % 2 == 0 ? 0xFFDDEEFF : 0xFFFFEEDD), null, 0, 0, W, (int) (300 * dp));
        return v;
    }

    /** One full page at a time, up and down, like a reel player. */
    class Pager extends FrameLayout {
        int page; boolean friend, names; float y0, x0; long t0, up; boolean moved; TextView title, more, name;
        Pager(Context c, boolean friend) { super(c); this.friend = friend; setBackgroundColor(0xFF335577); setClickable(true);
            title = text(friend ? "A friend" : "Reels", 0xFFDDDDDD); more = text("", 0xFFDDDDDD);
            LayoutParams p = new LayoutParams((int) (140 * dp), (int) (30 * dp)); p.topMargin = (int) (40 * dp); p.leftMargin = (int) (60 * dp); addView(title, p); }
        void turn(int d) { page = Math.max(0, page + d); log("PAGE " + page); setBackgroundColor(0xFF000000 | page * 0x3355 + 0x335577);
            if (names) name.setText(page == 0 ? "@someone" : "@other" + page); else if (friend) { title.setText(page == 0 ? "A friend" : "Suggested"); }
            AccessibilityEvents.scrolled(this, page); }
        @Override public CharSequence getAccessibilityClassName() { return "androidx.viewpager.widget.ViewPager"; }
        @Override public boolean onInterceptTouchEvent(MotionEvent e) { return true; }
        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: x0 = e.getX(); y0 = e.getY(); t0 = e.getEventTime(); moved = false; break;
                case MotionEvent.ACTION_CANCEL: log("CANCEL"); break;
                case MotionEvent.ACTION_UP:
                    float dy = e.getY() - y0, dx = e.getX() - x0; long ms = e.getEventTime() - t0;
                    if (Math.abs(dy) > 60 * dp && Math.abs(dy) > Math.abs(dx)) turn(dy < 0 ? 1 : -1);
                    else if (Math.abs(dx) > 60 * dp) log("SIDEWAYS");
                    else if (ms > 450) log("HOLD " + ms);
                    else if (t0 - up < 300) log("DOUBLE"); else log("SINGLE");
                    up = e.getEventTime();
            }
            return true;
        }
    }

    static class AccessibilityEvents {
        static void scrolled(View v, int page) {
            android.view.accessibility.AccessibilityEvent e = android.view.accessibility.AccessibilityEvent.obtain(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SCROLLED);
            v.onInitializeAccessibilityEvent(e); e.setFromIndex(page); e.setToIndex(page); e.setItemCount(100);
            if (v.getParent() != null) v.getParent().requestSendAccessibilityEvent(v, e);
        }
    }
}
