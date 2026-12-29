package ph.tamana.app;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The part of a report that describes the screen: where things are, which button is lit, and what the rules took them for.
 * Names, captions and messages are never written down. A label only ever leaves a word from a list in here or in Rules,
 * always in English, so a label we don't know shows up as its length and nothing else.
 */
public final class ScreenMap {
    private static final Pattern TAB = Pattern.compile("tab \\d+ of \\d+", Pattern.CASE_INSENSITIVE);
    private static final String[] SAFE = {"home", "reels", "video", "watch", "shorts", "story", "stories", "inbox", "messages",
            "profile", "explore", "search", "friends", "following", "for you", "like", "comment", "share", "shop", "menu", "selected",
            "bookmarks", "history", "notifications", "grok", "communities", "post", "pause", "play", "mute", "unmute", "edit profile", "followers", "settings", "chat", "back", "suggested", "send"};

    public static String safe(String v) {
        if (v.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        String low = v.toLowerCase(Locale.ROOT);
        for (String w : SAFE) if (Pattern.compile("\\b" + w + "\\b").matcher(low).find()) b.append(w).append(' ');
        Matcher m = TAB.matcher(v);
        if (m.find()) b.append(m.group());
        if (b.length() == 0) for (String w : Rules.meanings(v)) b.append(b.length() == 0 ? "means " : " or ").append(w);
        return "(" + v.length() + " chars" + (b.length() > 0 ? ": " + b.toString().trim() : "") + ")";
    }

    public static String write(Rules.Screen s) {
        StringBuilder o = new StringBuilder("WHAT THE RULES SEE\n");
        try { for (String line : Rules.explain(s)) o.append(line).append('\n'); } catch (RuntimeException e) { o.append("could not tell\n"); }
        o.append("\nEVERYTHING ON SCREEN\n");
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
