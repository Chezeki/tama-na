import ph.tamana.app.Rules;
import ph.tamana.app.Rules.*;
import ph.tamana.app.ScreenMap;
import ph.tamana.app.ScrollTime;
import java.util.*;
import java.util.concurrent.atomic.LongAdder;
import java.util.stream.IntStream;

/** Throws nonsense at the rules and the clock. Nothing may crash, land off the screen, or give away extra time. */
public class FuzzTest {
    static final String[] APPS = {"instagram", "tiktok", "youtube", "facebook", "x", "browser"};
    static final String[] IDS = {"", "", "", "feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab", "tab_bar", "clips_viewer_view_pager", "main_feed_action_bar", "action_bar_search_edit_text",
        "action_bar_button_back", "reels_tray_container", "row_feed_button_like", "direct_thread_header", "reply_bar_container", "comment_thread", "bottom_sheet", "watch_player", "reel_recycler", "pivot_bar", "player_view", "ImmersiveVideo", "row_search_user_username"};
    static final String[] WORDS = {"", "", "Home", "Reels", "Reels, tab 2 of 6", "Home, tab 1 of 6", "Inbox", "Profile", "Shorts", "Suggested", "Bookmarks", "Messages", "Search", "@someone", "@other", "Send to chat", "ana's story", "Following", "Followers", "((", "\\", "é漢字", "Inicio", "Accueil, onglet 1 sur 6", "ريلز ٢ من ٦", "99999999999 de 6", "312 Siguiendo", "1,2 mil Seguidores", "الرسائل", "Marketplace"};
    static final String[] CLS = {"", "android.view.View", "android.widget.SeekBar", "android.view.SurfaceView", "android.view.TextureView", "androidx.recyclerview.widget.RecyclerView", "android.webkit.WebView"};
    static final String[] URLS = {"", "instagram.com", "instagram.com/reels", "tiktok.com/foryou", "youtube.com/shorts/x", "youtube.com/watch?v=1", "x.com/home", "facebook.com/reel/1", "https://", "////", "a b", "instagram.com/%%%"};

    public static void main(String[] a) {
        // The same amount of nonsense every time, handed out in parts so that every processor core helps.
        int parts = 12, n = 60000; LongAdder shown = new LongAdder(), skipped = new LongAdder();
        IntStream.range(0, parts).parallel().forEach(p -> screens(new Random(11 + p), p * (n / parts), n / parts, shown, skipped));
        System.out.println(n + " nonsense screens, " + shown + " shielded, " + skipped + " web pages judged by address alone, nothing broke");
        IntStream.range(0, parts).parallel().forEach(p -> weeks(new Random(1100 + p), p * (3000 / parts), 3000 / parts));
        System.out.println("3000 fuzzed weeks of scroll time, never more than it should be");
    }

    static void screens(Random r, int from, int many, LongAdder shown, LongAdder skipped) {
        for (int i = from; i < from + many; i++) {
            Screen s = new Screen(); s.app = APPS[r.nextInt(6)];
            int[][] sizes = {{1080, 2340}, {1440, 3120}, {2340, 1080}, {1080, 1100}, {720, 900}}; int[] z = sizes[r.nextInt(5)]; s.w = z[0]; s.h = z[1];
            s.keyboardTop = r.nextInt(4) == 0 ? r.nextInt(s.h) : 0; s.shielded = r.nextBoolean(); s.shieldTop = r.nextInt(s.h) - 50; s.shieldBottom = r.nextInt(s.h + 1);
            if (r.nextInt(5) == 0) s.guard = new int[]{0, s.h - 200, 200, s.h};
            s.from = new String[]{"", "messages", "saved", "Explore", "profile"}[r.nextInt(5)]; s.xOwner = r.nextBoolean() ? "@someone" : ""; s.inPlayer = r.nextBoolean(); s.fromChat = r.nextBoolean(); s.canGoBack = r.nextBoolean(); s.noStories = r.nextBoolean();
            s.url = URLS[r.nextInt(URLS.length)]; s.barBottom = r.nextInt(400); if (r.nextInt(3) == 0) for (String p : Rules.parts(s.app)) if (r.nextBoolean()) s.off.add(p);
            for (int k = r.nextInt(40); k > 0; k--) {
                Node x = new Node(); x.id = IDS[r.nextInt(IDS.length)]; x.desc = WORDS[r.nextInt(WORDS.length)]; x.text = WORDS[r.nextInt(WORDS.length)]; x.cls = CLS[r.nextInt(CLS.length)];
                x.l = r.nextInt(s.w + 200) - 100; x.t = r.nextInt(s.h + 200) - 100; x.r = x.l + r.nextInt(s.w); x.b = x.t + r.nextInt(s.h); if (r.nextInt(3) == 0) { x.l = 0; x.t = 0; x.r = s.w; x.b = s.h; }
                x.selected = r.nextInt(4) == 0; x.focused = r.nextInt(6) == 0; x.scrollable = r.nextInt(4) == 0; x.clickable = r.nextBoolean(); x.visible = r.nextInt(5) > 0;
                if (!s.nodes.isEmpty() && r.nextBoolean()) x.parent = s.nodes.get(r.nextInt(s.nodes.size())); if (x.parent != null && x.cls.endsWith("WebView")) x.cls = "";   // Pages never sit inside pages.
                s.nodes.add(x);
            }
            Decision d; try { d = Rules.decide(s); Rules.knows(s, d); ScreenMap.write(s); if (s.app.equals("browser")) Rules.pageNeeded(s); } catch (RuntimeException e) { throw new IllegalStateException("screen " + i + " of " + s.app, e); }
            if (s.app.equals("browser") && Rules.pageNeeded(s) < 2) {   // The app skips reading these pages. That must never change the answer.
                int need = Rules.pageNeeded(s); List<Node> all = s.nodes, kept = new ArrayList<>();
                for (Node x : all) { boolean in = false; for (Node q = x.parent; q != null; q = q.parent) in |= q.cls.endsWith("WebView"); if (need == 1 && !in) kept.add(x); }
                s.nodes = kept; Decision e = Rules.decide(s); s.nodes = all; skipped.increment();
                if (e.kind != d.kind || e.top != d.top || e.bottom != d.bottom) fail("page " + s.url + " needs more than " + need + ": " + d.kind + " " + d.top + ".." + d.bottom + " became " + e.kind + " " + e.top + ".." + e.bottom);
            }
            if (d.kind == Kind.ALLOW) continue; shown.increment();
            if (d.bottom <= d.top || d.bottom > s.h || d.top < -100) fail("screen " + i + " " + s.app + " " + d.why + " covers " + d.top + ".." + d.bottom + " of " + s.h);
            if (d.stripTop > 0 && d.stripTop >= d.top) fail("screen " + i + " strip below its cover: " + d.why);
            int t = d.top, b = d.bottom; Rules.place(d, 30, 400); if (d.top != t + 400 || d.bottom != b + 400) fail("placing a small window");
        }
    }

    static void weeks(Random r, int from, int many) {
        // Whatever someone does with the buttons, a day never gives more than its hour, plus one for each code.
        TimeZone z = TimeZone.getTimeZone("GMT+8"); long day0 = 1798056000000L;   // 4 AM
        for (int run = from; run < from + many; run++) {
            ScrollTime s = new ScrollTime(z); long t = day0, open = 0, day = 0; int codes = 0; long worst = 0;
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd"); f.setTimeZone(z);
            for (int step = 0; step < 400; step++) {
                if ((t - day0) / 86400000L != day) { day = (t - day0) / 86400000L; open = 0; codes = 0; }
                switch (r.nextInt(9)) {
                    case 0: s.choose("bank", 0, t); break;
                    case 1: s.choose("night", r.nextInt(48) * 30, t); break;
                    case 2: if (r.nextInt(3) == 0) s.choose("off", 0, t); break;
                    case 3: case 4: s.start(t); break;
                    case 5: s.pause(t); break;
                    case 6: if (r.nextInt(4) == 0 && s.redeem("KEY", ScrollTime.code("KEY", f.format(new Date(t))), t).equals("ok")) codes++; break;
                    default:
                }
                long next = t + r.nextInt(25) * 60000L;
                for (; t < next; t += 60000L) {
                    if ((t - day0) / 86400000L != day) { day = (t - day0) / 86400000L; open = 0; codes = 0; }
                    if (s.openUntil(t) > t) open += 60000L;
                    if (open > (1 + codes) * 3600000L) fail("run " + run + ": " + open / 60000 + " minutes open with " + codes + " codes, mode " + s.mode);
                }
            }
        }
    }
    static synchronized void fail(String s) { System.out.println("WRONG " + s); System.exit(1); }
}
