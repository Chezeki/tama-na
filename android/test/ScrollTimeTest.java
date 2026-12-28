import ph.tamana.app.ScrollTime;
import java.util.*;

public class ScrollTimeTest {
    static int n, bad;
    static final TimeZone Z = TimeZone.getTimeZone("GMT+8");
    static long t(int day, int h, int m) { Calendar c = Calendar.getInstance(Z); c.clear(); c.set(2026, 11, day, h, m, 0); return c.getTimeInMillis(); }
    static void is(String name, Object got, Object want) { n++; boolean ok = String.valueOf(got).equals(String.valueOf(want)); if (!ok) bad++; System.out.println((ok ? "ok    " : "WRONG ") + name + (ok ? "" : ": " + got + ", not " + want)); }
    static long min(long ms) { return ms / 60000; }
    static ScrollTime make(String mode, int at) { ScrollTime s = new ScrollTime(Z); s.choose(mode, at, t(20, 12, 0)); return s; }

    /** The same numbers read back on a phone that is now in another time zone. */
    static ScrollTime fly(ScrollTime a, String zone) {
        ScrollTime s = new ScrollTime(TimeZone.getTimeZone(zone)); s.mode = a.mode; s.at = a.at; s.ready = a.ready; s.day = a.day; s.used = a.used; s.extra = a.extra; s.since = a.since; s.lastCode = a.lastCode; return s;
    }

    public static void main(String[] a) {
        for (String zone : new String[]{"GMT+9", "GMT+7", "GMT+3", "GMT", "GMT-8", "GMT+13"}) {
            ScrollTime s = make("bank", 0); s.start(t(23, 12, 0)); s.openUntil(t(23, 13, 0)); s = fly(s, zone);
            is("landing in " + zone + " gives no second hour", min(s.left(t(23, 18, 0))), 0);
            is("and flying home doesn't either", min(fly(s, "GMT+8").left(t(23, 22, 0))), 0);
            is("but there is a new one by the day after", min(fly(s, "GMT+8").left(t(25, 12, 0))), 60);
            s = make("bank", 0); s.start(t(23, 12, 0)); s = fly(s, zone); is("time that is running keeps running in " + zone, s.openUntil(t(23, 12, 30)), t(23, 13, 0));
            s = new ScrollTime(Z); s.redeem("K", ScrollTime.code("K", "2026-12-23"), t(23, 15, 0)); is("an earned hour survives the trip to " + zone, min(fly(s, zone).left(t(23, 18, 0))), 60);
        }
        ScrollTime s = new ScrollTime(Z);
        is("off: never open", s.openUntil(t(23, 21, 30)), 0); is("off: can't start", s.start(t(23, 21, 30)), false);

        s = make("night", 21 * 60);
        is("night: closed at 8:59", s.openUntil(t(23, 20, 59)), 0); is("night: open at 9", s.openUntil(t(23, 21, 0)), t(23, 22, 0));
        is("night: closed at 10", s.openUntil(t(23, 22, 0)), 0); is("night: nothing to start", s.start(t(23, 22, 5)), false);
        s.choose("night", 22 * 60 + 30, t(23, 22, 5)); is("night: moving it later after using it gives nothing tonight", s.openUntil(t(23, 22, 45)), 0);
        is("night: new hour works tomorrow", s.openUntil(t(24, 22, 45)), t(24, 23, 30));
        s = make("night", 21 * 60); s.choose("bank", 0, t(23, 21, 40)); is("night to bank halfway leaves 20 min", min(s.left(t(23, 21, 55))), 20);
        s = make("night", 23 * 60 + 30); is("night: runs past midnight", s.openUntil(t(24, 0, 10)), t(24, 0, 30)); is("and ends", s.openUntil(t(24, 0, 30)), 0);
        s = new ScrollTime(Z); s.choose("night", 21 * 60, t(23, 21, 25)); is("turned on at 9:25: waits", s.openUntil(t(23, 21, 30)), 0);
        is("then opens until 10", s.openUntil(t(23, 21, 35)), t(23, 22, 0)); is("next day is a full hour", s.openUntil(t(24, 21, 0)), t(24, 22, 0));

        s = new ScrollTime(Z); s.choose("night", 21 * 60, t(23, 21, 55)); s.choose("bank", 0, t(23, 22, 10)); is("a night hour that never opened costs nothing", min(s.left(t(23, 22, 30))), 60);
        s = new ScrollTime(Z); s.choose("bank", 0, t(23, 12, 0)); is("bank: waits 10 min", s.start(t(23, 12, 5)), false); is("pending", min(s.pending(t(23, 12, 4))), 6);
        is("bank: starts", s.start(t(23, 13, 0)), true); is("open for an hour", s.openUntil(t(23, 13, 1)), t(23, 14, 0)); is("can't start twice", s.start(t(23, 13, 5)), false);
        s.pause(t(23, 13, 20)); is("pause blocks again", s.openUntil(t(23, 13, 20)), 0); is("40 left", min(s.left(t(23, 18, 0))), 40);
        s.start(t(23, 18, 0)); is("runs out by itself", s.openUntil(t(23, 18, 40)), 0); is("nothing left", s.left(t(23, 18, 40)), 0); is("no more today", s.start(t(23, 23, 0)), false);
        is("no more just after midnight", s.start(t(24, 1, 0)), false); is("fresh hour after 4 AM", min(s.left(t(24, 4, 0))), 60);
        s.start(t(25, 3, 30)); is("stops at 4 AM", s.openUntil(t(25, 3, 40)), t(25, 4, 0)); is("closed at 4", s.openUntil(t(25, 4, 0)), 0);
        s = make("bank", 0); s.start(t(23, 13, 0)); s.choose("off", 0, t(23, 13, 10)); is("off is instant", s.openUntil(t(23, 13, 10)), 0);
        s.choose("bank", 0, t(23, 13, 11)); is("off and on doesn't refill", min(s.left(t(23, 13, 30))), 50);
        s = make("bank", 0); s.start(t(23, 13, 0)); is("clock moved back", s.openUntil(t(23, 12, 0)) <= t(23, 13, 0), true);

        String k = "ABCD-EFGH-JKLM-NPQR", c = ScrollTime.code(k, "2026-12-23");
        is("code is six digits", c.matches("\\d{6}"), true); is("dashes and case don't matter", ScrollTime.code("abcdefghjklmnpqr", "2026-12-23"), c);
        s = new ScrollTime(Z); is("wrong code", s.redeem(k, c.equals("000000") ? "1" : "000000", t(23, 15, 0)), "wrong"); is("right code", s.redeem(k, c, t(23, 15, 0)), "ok"); is("only once", s.redeem(k, c, t(23, 15, 1)), "used");
        is("earned an hour with the mode off", min(s.left(t(23, 15, 1))), 60); is("starts", s.start(t(23, 15, 2)), true); is("one hour", s.openUntil(t(23, 15, 3)), t(23, 16, 2));
        s = new ScrollTime(Z); is("last night's code at 1 AM", s.redeem(k, c, t(24, 1, 0)), "ok"); is("but not at noon", new ScrollTime(Z).redeem(k, c, t(24, 12, 0)), "wrong");
        s = make("bank", 0); s.redeem(k, c, t(23, 15, 0)); is("adds to the bank", min(s.left(t(23, 15, 0))), 120); s.start(t(23, 15, 0)); s.pause(t(23, 16, 30)); is("own hour goes first", min(s.extra), 30);
        s = make("night", 21 * 60); s.redeem(k, c, t(23, 15, 0)); s.start(t(23, 20, 30)); is("earned time runs into the night hour", s.openUntil(t(23, 21, 10)), t(23, 22, 0));
        System.out.println("code for ABCD-EFGH-JKLM-NPQR on 2026-12-23: " + c);
        System.out.println(n - bad + "/" + n + " scroll time checks passed"); if (bad > 0) System.exit(1);
    }
}
