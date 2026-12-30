package ph.tamana.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Settings and counters. Everything lives in this one private file on the phone. */
final class Store {
    private final SharedPreferences p;
    private final int build;
    Store(Context c) { p = c.getSharedPreferences("tamana", Context.MODE_PRIVATE); int b = 0; try { b = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Exception ignored) { } build = b; split(); tidy(); }

    static final long WAIT = 10 * 60 * 1000;

    /** Turning on is instant. Turning off takes ten minutes, so it has to be a decision and not a reflex. */
    boolean on(String app) {
        long off = p.getLong("off_" + app, 0);
        return p.getBoolean("on_" + app, !Rules.OPTIONAL.contains(app)) && (off == 0 || System.currentTimeMillis() < off);
    }
    void setOn(String app, boolean v) {
        if (v) p.edit().remove("off_" + app).putBoolean("on_" + app, true).apply();
        else if (on(app) && p.getLong("off_" + app, 0) == 0) p.edit().putLong("off_" + app, System.currentTimeMillis() + WAIT).apply();
    }
    /** Is anything in this app being blocked? */
    boolean active(String app) {
        for (String part : Rules.parts(app)) if (on(part)) return true;
        return false;
    }

    /** Instagram and X used to have one switch each. Hand its setting down to the new ones. */
    private void split() {
        // Saved was blocked for a day by default. It is people's own collection, so start it off again.
        if (!p.getBoolean("saved_free", false)) p.edit().putBoolean("saved_free", true).remove("on_instagram_saved").remove("off_instagram_saved").apply();
        if (p.getBoolean("split", false)) return;
        SharedPreferences.Editor e = p.edit().putBoolean("split", true);
        for (String app : new String[]{Rules.IG, Rules.X})
            for (String part : Rules.parts(app)) {
                if (Rules.OPTIONAL.contains(part)) continue;
                if (p.contains("on_" + app)) e.putBoolean("on_" + part, p.getBoolean("on_" + app, true));
                if (p.contains("off_" + app)) e.putLong("off_" + part, p.getLong("off_" + app, 0));
            }
        e.apply();
    }

    /** Old daily counts are never shown again, so let them go. Checked once a day. */
    private void tidy() {
        String today = day(0), oldest = day(8);
        if (p.getString("tidied", "").equals(today)) return;
        SharedPreferences.Editor e = p.edit().putString("tidied", today);
        for (String k : p.getAll().keySet())
            if (k.matches("(feeds|swipes|checks|ms)_\\d{4}-\\d\\d-\\d\\d") && k.substring(k.indexOf('_') + 1).compareTo(oldest) < 0) e.remove(k);
        e.apply();
    }

    /** Milliseconds until it switches off, or 0 when nothing is pending. */
    long left(String app) { return Math.max(0, p.getLong("off_" + app, 0) - System.currentTimeMillis()); }

    // ---- scroll time. The screen and the guard each have a Store, so they share one lock.
    private static final Object CLOCK = new Object();

    private ScrollTime clock() {
        ScrollTime t = new ScrollTime(java.util.TimeZone.getDefault());
        t.mode = p.getString("st_mode", "off"); t.at = p.getInt("st_at", 21 * 60); t.ready = p.getLong("st_ready", 0);
        t.day = p.getLong("st_day", 0); t.used = p.getLong("st_used", 0); t.extra = p.getLong("st_extra", 0);
        t.since = p.getLong("st_since", 0); t.lastCode = p.getString("st_code", "");
        return t;
    }
    private void keep(ScrollTime t) {
        p.edit().putString("st_mode", t.mode).putInt("st_at", t.at).putLong("st_ready", t.ready).putLong("st_day", t.day).putLong("st_used", t.used)
                .putLong("st_extra", t.extra).putLong("st_since", t.since).putString("st_code", t.lastCode).apply();
    }
    /** When the current scroll time ends, or 0 when feeds are blocked as usual. */
    long openUntil() {
        synchronized (CLOCK) {
            if (p.getString("st_mode", "off").equals("off") && p.getLong("st_extra", 0) == 0) return 0;
            ScrollTime t = clock();
            long since = t.since, end = t.openUntil(System.currentTimeMillis());
            if (since != t.since) keep(t);
            return end;
        }
    }
    void scrollMode(String mode, int at) { synchronized (CLOCK) { ScrollTime t = clock(); t.choose(mode, at, System.currentTimeMillis()); keep(t); } }
    void scrollStart(boolean go) { synchronized (CLOCK) { ScrollTime t = clock(); if (go) t.start(System.currentTimeMillis()); else t.pause(System.currentTimeMillis()); keep(t); } }
    JSONObject scroll() throws Exception {
        synchronized (CLOCK) {
            ScrollTime t = clock();
            long now = System.currentTimeMillis(), end = t.openUntil(now);
            JSONObject o = new JSONObject().put("mode", t.mode).put("at", t.at).put("pending", t.pending(now)).put("open", end == 0 ? 0 : end - now)
                    .put("left", t.left(now)).put("running", t.since > 0);
            return paired() ? o.put("paired", true).put("key", key()) : o;
        }
    }
    /** Codes from another app only work once a key exists, and nothing makes one until you ask for it. */
    private boolean paired() { return p.contains("st_key"); }
    void pair() { synchronized (CLOCK) { key(); } }

    /** Typed into the other app once. Made on this phone and never sent anywhere. */
    private String key() {
        String k = p.getString("st_key", "");
        if (k.isEmpty()) {
            String abc = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
            java.security.SecureRandom r = new java.security.SecureRandom();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 16; i++) b.append(i > 0 && i % 4 == 0 ? "-" : "").append(abc.charAt(r.nextInt(abc.length())));
            p.edit().putString("st_key", k = b.toString()).apply();
        }
        return k;
    }
    /** "ok", "used", "wrong", or "wait" after five wrong tries in a row. */
    String redeem(String typed) {
        if (!paired()) return "wrong";
        synchronized (CLOCK) {
            long now = System.currentTimeMillis();
            if (now < p.getLong("st_block", 0) && p.getLong("st_block", 0) - now <= WAIT) return "wait";
            ScrollTime t = clock();
            String out = t.redeem(key(), typed == null ? "" : typed, now);
            keep(t);
            int miss = out.equals("wrong") ? p.getInt("st_miss", 0) + 1 : 0;
            p.edit().putInt("st_miss", miss % 5).putLong("st_block", miss == 5 ? now + WAIT : 0).apply();
            return out;
        }
    }

    int build() { return build; }
    String note() { return p.getString("note", ""); }
    void setNote(String v) { p.edit().putString("note", v == null ? "" : v.length() > 140 ? v.substring(0, Character.isHighSurrogate(v.charAt(139)) ? 139 : 140) : v).apply(); }

    /** Where the cover went on Instagram's Home last time, so it can go up before the page is even read. */
    int[] home() {
        String v = p.getString("home_look", "");
        if (v.isEmpty()) return null;
        String[] x = v.split(",");
        int[] out = new int[x.length];
        try { for (int i = 0; i < x.length; i++) out[i] = Integer.parseInt(x[i]); } catch (NumberFormatException e) { return null; }
        return out.length == 12 ? out : null;
    }
    void setHome(int[] v) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < v.length; i++) b.append(i == 0 ? "" : ",").append(v[i]);
        p.edit().putString("home_look", b.toString()).apply();
    }

    // ---- does Tama Na still understand each app? "new": updated, not checked yet. "ok": recognised. "bad": needs a fix.
    String version(String app) { return p.getString("ver_" + app, ""); }
    /** Something the person reported stays open until Tama Na or that app is updated. */
    String health(String app) { return p.getInt("fix_" + app, -1) == build ? "bad" : p.getString("health_" + app, ""); }
    void updated(String app, String v) { p.edit().putString("ver_" + app, v).putString("health_" + app, "new").putInt("lost_" + app, 0).remove("fix_" + app).apply(); }
    void understood(String app) { if (p.getInt("fix_" + app, -1) != build && (!health(app).equals("ok") || p.getInt("lost_" + app, 0) > 0)) p.edit().putString("health_" + app, "ok").putInt("lost_" + app, 0).apply(); }
    /** A whole visit without recognising anything. Three in a row and something has changed. */
    boolean lost(String app) {
        int n = p.getInt("lost_" + app, 0) + 1;
        p.edit().putInt("lost_" + app, n).putString("health_" + app, n >= 3 ? "bad" : health(app)).apply();
        return n == 3;
    }
    void needsFix(String app) { p.edit().putInt("fix_" + app, build).apply(); }
    boolean mayAsk(String app) { return !p.getString("asked_" + app, "").equals(day(0)); }
    void asked(String app) { p.edit().putString("asked_" + app, day(0)).apply(); }

    String report() { return p.getString("report", ""); }
    void setReport(String v) { p.edit().putString("report", v).apply(); }

    /** Last crash we swallowed, so it can go in a report instead of vanishing. */
    String error() { return p.getString("error", ""); }
    void setError(String v) { p.edit().putString("error", v).apply(); }

    private static String day(int ago) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -ago);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(c.getTimeInMillis()));
    }

    synchronized void count(String what) {
        String k = what + "_" + day(0);
        p.edit().putInt(k, p.getInt(k, 0) + 1).apply();
    }

    /** How hard we worked today: number of checks, and milliseconds spent on them. */
    synchronized void worked(int checks, long ms) {
        String d = day(0);
        p.edit().putInt("checks_" + d, p.getInt("checks_" + d, 0) + checks).putLong("ms_" + d, p.getLong("ms_" + d, 0) + ms).apply();
    }
    int checks() { return p.getInt("checks_" + day(0), 0); }
    long busyMs() { return p.getLong("ms_" + day(0), 0); }

    /** Last seven days, oldest first. */
    JSONArray week() throws Exception {
        JSONArray out = new JSONArray();
        for (int i = 6; i >= 0; i--) {
            String d = day(i);
            out.put(new JSONObject().put("day", d).put("feeds", p.getInt("feeds_" + d, 0)).put("swipes", p.getInt("swipes_" + d, 0)));
        }
        return out;
    }
}
