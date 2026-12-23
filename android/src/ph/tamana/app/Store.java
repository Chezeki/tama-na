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
    Store(Context c) { p = c.getSharedPreferences("tamana", Context.MODE_PRIVATE); int b = 0; try { b = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Exception ignored) { } build = b; split(); }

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

    /** Milliseconds until it switches off, or 0 when nothing is pending. */
    long left(String app) { return Math.max(0, p.getLong("off_" + app, 0) - System.currentTimeMillis()); }

    String note() { return p.getString("note", ""); }
    void setNote(String v) { p.edit().putString("note", v == null ? "" : v.length() > 140 ? v.substring(0, 140) : v).apply(); }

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
