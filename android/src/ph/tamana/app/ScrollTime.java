package ph.tamana.app;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * An hour a day when nothing is blocked. Either it opens by itself at night, or it sits in a bank and you start it.
 * No Android classes in here, so the clock can be tested on a computer. A day runs from 4 AM to 4 AM.
 */
public final class ScrollTime {
    public static final long MIN = 60000, HOUR = 60 * MIN, WAIT = 10 * MIN;
    public static final int NEW_DAY = 240;   // 4 AM, in minutes

    public String mode = "off";      // off, night, bank
    public int at = 21 * 60;         // when the night hour starts, in minutes after midnight
    public long ready;               // a new choice counts from here on
    public long day;                 // start of the day the numbers below belong to
    public long used;                // of today's own hour
    public long extra;               // earned today and not used yet
    public long since;               // running from the bank since then, or 0
    public String lastCode = "";     // date of the last code that was used
    private final TimeZone zone;

    public ScrollTime(TimeZone z) { zone = z; }

    private Calendar cal(long now) { Calendar c = Calendar.getInstance(zone); c.setTimeInMillis(now); return c; }

    private long dayStart(long now) {
        Calendar c = cal(now);
        if (c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) < NEW_DAY) c.add(Calendar.DAY_OF_YEAR, -1);
        c.set(Calendar.HOUR_OF_DAY, NEW_DAY / 60); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
    private long dayEnd() { Calendar c = cal(day); c.add(Calendar.DAY_OF_YEAR, 1); return c.getTimeInMillis(); }

    /** Bring the numbers up to date: a new day starts fresh, and a session that ran out is closed. */
    public void settle(long now) {
        long d = dayStart(now);
        // In another time zone 4 AM moves by some hours. That is still the same day, not a new one.
        if (d - day >= 12 * HOUR) { used = 0; extra = 0; since = 0; }
        day = d;
        if (since > now) since = now;   // The clock was moved back.
        if (since > 0 && now >= since + bank(now)) spend(now);
    }

    private boolean set(long now) { return !mode.equals("off") && now >= ready; }

    /** What can still be started by hand, not counting time that is running. */
    private long bank(long now) { return (mode.equals("bank") && set(now) ? Math.max(0, HOUR - used) : 0) + extra; }

    /** Stop a running session and take it off the bank: today's own hour first, then what was earned. */
    private void spend(long now) {
        long t = Math.min(Math.max(0, now - since), bank(now));
        if (mode.equals("bank") && set(now)) { long own = Math.min(t, Math.max(0, HOUR - used)); used += own; t -= own; }
        extra = Math.max(0, extra - t);
        since = 0;
    }

    private long nightStart() {
        return Math.max(ready, day + ((at - NEW_DAY + 1440) % 1440) * MIN);
    }
    private long nightEnd() {
        long plan = day + ((at - NEW_DAY + 1440) % 1440) * MIN + HOUR;
        return Math.min(Math.min(plan, nightStart() + HOUR - used), dayEnd());
    }
    private boolean night(long now) { return mode.equals("night") && set(now) && now >= nightStart() && now < nightEnd(); }

    /** When the current open time ends, or 0 when feeds are blocked as usual. */
    public long openUntil(long now) {
        settle(now);
        long end = night(now) ? nightEnd() : 0;
        if (since > 0) end = Math.max(end, Math.min(since + bank(now), dayEnd()));
        return end;
    }

    /** What is left to start by hand. */
    public long left(long now) { settle(now); return Math.max(0, bank(now) - (since > 0 ? now - since : 0)); }

    public boolean start(long now) {
        settle(now);
        if (since > 0 || night(now) || bank(now) <= 0) return false;
        since = now;
        return true;
    }
    public void pause(long now) { settle(now); if (since > 0) spend(now); }

    /** Making it looser waits ten minutes, like switching a block off. Off is instant. */
    public void choose(String m, int minutes, long now) {
        settle(now);
        minutes = ((minutes % 1440) + 1440) % 1440;
        if (m.equals(mode) && (minutes == at || !m.equals("night"))) { at = minutes; return; }
        if (since > 0) spend(now);
        if (night(now)) used = Math.min(HOUR, used + now - nightStart());
        else if (mode.equals("night") && set(now) && nightStart() < nightEnd() && now >= nightEnd()) used = HOUR;   // Tonight's hour is gone. Moving it later doesn't bring it back.
        mode = m.equals("night") || m.equals("bank") ? m : "off";
        at = minutes;
        ready = mode.equals("off") ? 0 : now + WAIT;
    }

    /** Milliseconds until a new choice counts. */
    public long pending(long now) { return mode.equals("off") ? 0 : Math.max(0, ready - now); }

    // ---- Codes from another app of yours, like a to-do list that says "all done". Nothing goes over the internet.

    /** Six digits that only the two apps sharing this key can work out, different every day. */
    public static String code(String key, String date) {
        try {
            javax.crypto.Mac m = javax.crypto.Mac.getInstance("HmacSHA256");
            m.init(new javax.crypto.spec.SecretKeySpec(plain(key).getBytes("UTF-8"), "HmacSHA256"));
            byte[] h = m.doFinal(("tamana|" + date).getBytes("UTF-8"));
            long v = (h[0] & 0x7fL) << 24 | (h[1] & 0xffL) << 16 | (h[2] & 0xffL) << 8 | h[3] & 0xffL;
            String s = String.valueOf(v % 1000000);
            while (s.length() < 6) s = "0" + s;
            return s;
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    private static String plain(String key) { return key.replaceAll("[^A-Za-z0-9]", "").toUpperCase(java.util.Locale.ROOT); }

    private static String date(Calendar c) {
        return String.format(java.util.Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    /** "ok", "used" or "wrong". Today's code works once. Yesterday's still works until 4 AM. */
    public String redeem(String key, String typed, long now) {
        settle(now);
        typed = typed.replaceAll("\\D", "");
        Calendar c = cal(now);
        String today = date(c), hit = null;
        if (code(key, today).equals(typed)) hit = today;
        else if (dayStart(now) < now && c.get(Calendar.HOUR_OF_DAY) * 60 < NEW_DAY) {
            c.add(Calendar.DAY_OF_YEAR, -1);
            if (code(key, date(c)).equals(typed)) hit = date(c);
        }
        if (hit == null) return "wrong";
        if (hit.compareTo(lastCode) <= 0) return "used";
        lastCode = hit;
        extra += HOUR;
        return "ok";
    }
}
