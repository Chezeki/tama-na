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
    boolean on(String app) {
        long off = p.getLong("off_" + app, 0);
        return p.getBoolean("on_" + app, true) && (off == 0 || System.currentTimeMillis() < off);
    }
    void setOn(String app, boolean v) {
        if (v) p.edit().remove("off_" + app).remove("on_" + app).apply();
        else if (on(app) && p.getLong("off_" + app, 0) == 0) p.edit().putLong("off_" + app, System.currentTimeMillis() + WAIT).apply();
    }
    /** Milliseconds until it switches off, or 0 when nothing is pending. */
    long left(String app) { return Math.max(0, p.getLong("off_" + app, 0) - System.currentTimeMillis()); }

    String note() { return p.getString("note", ""); }
    void setNote(String v) { p.edit().putString("note", v == null ? "" : v.length() > 140 ? v.substring(0, 140) : v).apply(); }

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
