package ph.tamana.app;

import android.content.Context;
import android.os.Build;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A map of one screen for fixing rules. Names, captions and messages are never written down. */
final class Report {
    private static final Pattern TAB = Pattern.compile("tab \\d+ of \\d+", Pattern.CASE_INSENSITIVE);
    private static final String[] SAFE = {"home", "reels", "video", "watch", "shorts", "story", "stories", "inbox", "messages",
            "profile", "explore", "search", "friends", "following", "for you", "like", "comment", "share", "shop", "menu", "selected",
            "bookmarks", "history", "notifications", "grok", "communities", "post", "pause", "play", "mute", "unmute", "edit profile", "followers", "settings", "chat", "back", "suggested", "send"};

    static String safe(String v) {
        if (v.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        String low = v.toLowerCase(Locale.ROOT);
        for (String w : SAFE) if (Pattern.compile("\\b" + w + "\\b").matcher(low).find()) b.append(w).append(' ');
        Matcher m = TAB.matcher(v);
        if (m.find()) b.append(m.group());
        return "(" + v.length() + " chars" + (b.length() > 0 ? ": " + b.toString().trim() : "") + ")";
    }

    static String write(Context c, Rules.Screen s, Rules.Decision d) {
        StringBuilder o = new StringBuilder("TAMA NA SCREEN REPORT\n");
        String version = "?";
        for (String p : new String[]{"com.instagram.android", "com.google.android.youtube", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically", "com.facebook.katana", "com.twitter.android"})
            if (s.app.equals(Rules.appFor(p))) try { version = c.getPackageManager().getPackageInfo(p, 0).versionName; } catch (Exception ignored) { }
        o.append("Tama Na build ").append(new Store(c).build()).append("\napp ").append(s.app).append(' ').append(version).append("\nphone ").append(Build.MODEL).append(" android ").append(Build.VERSION.SDK_INT)
                .append("\nscreen ").append(s.w).append('x').append(s.h).append("\nactivity ").append(s.activity)
                .append("\ndecision ").append(d.kind).append(" (").append(d.why).append(")\ncame from ").append(s.from).append("\nchecks today ").append(new Store(c).checks()).append(", ").append(new Store(c).busyMs()).append(" ms")
                .append("\nlast error ").append(new Store(c).error()).append("\n\nLAST MOVES\n").append(GuardService.live == null ? "" : GuardService.live.trail()).append('\n');
        for (Rules.Node n : s.nodes) {
            int depth = 0;
            for (Rules.Node p = n.parent; p != null; p = p.parent) depth++;
            for (int i = 0; i < Math.min(depth, 30); i++) o.append(' ');
            o.append(n.cls.substring(n.cls.lastIndexOf('.') + 1));
            if (!n.id.isEmpty()) o.append(" #").append(n.id);
            o.append(" [").append(n.l).append(',').append(n.t).append(',').append(n.r).append(',').append(n.b).append(']');
            if (n.selected) o.append(" selected");
            if (n.focused) o.append(" focused");
            if (n.scrollable) o.append(" scrolls");
            if (n.clickable) o.append(" click");
            if (n.longClickable) o.append(" long");
            if (!n.visible) o.append(" hidden");
            if (!n.desc.isEmpty()) o.append(" desc").append(safe(n.desc));
            if (!n.text.isEmpty()) o.append(" text").append(safe(n.text));
            o.append('\n');
            if (o.length() > 120000) { o.append("(cut)\n"); break; }
        }
        return o.toString();
    }
}
