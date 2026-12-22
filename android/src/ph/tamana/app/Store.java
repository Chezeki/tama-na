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
    Store(Context c) { p = c.getSharedPreferences("tamana", Context.MODE_PRIVATE); }

    static final long WAIT = 10 * 60 * 1000;

    /** Turning on is instant. Turning off takes ten minutes, so it has to be a decision and not a reflex. */
    static final String WALL = "facebook_feed";   // Off until someone asks for it: walls also carry announcements.

    boolean on(String app) {
        long off = p.getLong("off_" + app, 0);
        return p.getBoolean("on_" + app, !WALL.equals(app)) && (off == 0 || System.currentTimeMillis() < off);
    }
    void setOn(String app, boolean v) {
        if (v) p.edit().remove("off_" + app).putBoolean("on_" + app, true).apply();
        else if (on(app) && p.getLong("off_" + app, 0) == 0) p.edit().putLong("off_" + app, System.currentTimeMillis() + WAIT).apply();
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
