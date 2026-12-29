package ph.tamana.app;

import android.content.Context;
import android.os.Build;
import java.util.Locale;

/** A map of one screen for fixing rules. What it says about the screen itself comes from ScreenMap, which keeps personal text out. */
final class Report {
    static String write(Context c, Rules.Screen s, Rules.Decision d) {
        StringBuilder o = new StringBuilder("TAMA NA SCREEN REPORT\n");
        String version = "?";
        for (String p : new String[]{"com.instagram.android", "com.google.android.youtube", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically", "com.facebook.katana", "com.twitter.android"})
            if (s.app.equals(Rules.appFor(p))) try { version = c.getPackageManager().getPackageInfo(p, 0).versionName; } catch (Exception ignored) { }
        o.append("Tama Na build ").append(new Store(c).build()).append("\napp ").append(s.app).append(' ').append(version).append("\nphone ").append(Build.MODEL).append(" android ").append(Build.VERSION.SDK_INT)
                .append("\nscreen ").append(s.w).append('x').append(s.h).append("\nlanguage ").append(Locale.getDefault().toLanguageTag()).append("\nactivity ").append(s.activity)
                .append("\ndecision ").append(d.kind).append(" (").append(d.why).append(")\ncame from ").append(s.from).append("\nchecks today ").append(new Store(c).checks()).append(", ").append(new Store(c).busyMs()).append(" ms")
                .append("\nlast error ").append(new Store(c).error()).append("\n\nLAST MOVES\n").append(GuardService.live == null ? "" : GuardService.live.trail()).append('\n');
        return o.append(ScreenMap.write(s)).toString();
    }
}
