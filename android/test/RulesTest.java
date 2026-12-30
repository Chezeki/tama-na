import ph.tamana.app.Rules;
import ph.tamana.app.Rules.*;

/** Fake screens shaped like the real apps (1440 x 3120). */
public class RulesTest {
    static Screen s; static int bad, n;
    static void screen(String app) { s = new Screen(); s.app = app; s.w = 1440; s.h = 3120; s.keyboardTop = 3120; }
    static Node add(String id, int l, int t, int r, int b) {
        Node x = new Node(); x.id = id; x.l = l; x.t = t; x.r = r; x.b = b; s.nodes.add(x); return x; }
    static Node in(Node p, String id, int l, int t, int r, int b) { Node x = add(id, l, t, r, b); x.parent = p; return x; }
    static Node desc(String d, int l, int t, int r, int b) { Node x = add("", l, t, r, b); x.desc = d; x.clickable = true; return x; }
    static void igTabs(String sel) {
        add("tab_bar", 0, 2800, 1440, 2990); int i = 0;
        for (String t : new String[]{"feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab"}) {
            Node x = add(t, i * 288, 2800, i * 288 + 288, 2990); x.selected = t.equals(sel); i++; } }
    static Node tray(int t, int b) {
        Node row = add("", 0, t, 1440, b); row.scrollable = true; row.cls = "androidx.recyclerview.widget.RecyclerView";
        for (int i = 0; i < 4; i++) { Node x = in(row, "avatar_image_view", 40 + i * 340, t + 20, 340 + i * 340, b - 80); x.desc = "ana's story, " + i + " of 20, unseen"; }
        return row; }
    static void tt(String sel) { int i = 0;
        for (String t : new String[]{"Home", "Friends", "Create", "Inbox", "Profile"}) { Node x = desc(t, i * 288, 2830, i * 288 + 288, 2990); x.selected = t.equals(sel); i++; } }
    static void xTabs(String sel) { screen("x"); int i = 0;
        for (String t : new String[]{"Home", "Explore", "Grok", "Notifications", "Messages"}) { Node x = desc(t, i * 288, 2800, i * 288 + 288, 2990); x.selected = t.equals(sel); i++; } }
    static void fb(int sel) { String[] t = {"Home", "Reels", "Friends", "Marketplace", "Notifications", "Menu"};
        for (int i = 0; i < 6; i++) { Node x = desc(t[i] + ", tab " + (i + 1) + " of 6", i * 240, 300, i * 240 + 240, 450); x.selected = i == sel; } }
    static void xClip(String name) {
        add("ImmersiveVideo", 0, 0, 1440, 2713); add("", 0, 2713, 1440, 2797).cls = "android.widget.SeekBar";
        add("", 239, 2222, 539, 2290).text = name; }
    static Decision is(String name, Kind k, String why) {
        Decision d = Rules.decide(s); n++;
        boolean ok = d.kind == k && (why == null || d.why.equals(why));
        if (!ok) bad++;
        System.out.println((ok ? "ok    " : "WRONG ") + name + " -> " + d.kind + " (" + d.why + ") " + (d.kind == Kind.ALLOW ? "" : d.top + ".." + d.bottom));
        return d; }
    static void check(String name, boolean ok) { n++; if (!ok) bad++; System.out.println((ok ? "ok    " : "WRONG ") + "  " + name); }

    public static void main(String[] a) {
        Decision d;
        screen("instagram"); igTabs("feed_tab"); add("main_feed_action_bar", 0, 100, 1440, 300); tray(300, 720); Node f = add("list", 0, 100, 1440, 2800); f.scrollable = true;
        d = is("IG home", Kind.COVER, "home feed"); check("stories stay, page is held, nothing jumps", d.jump == null && d.top == 720 && d.stripTop == 100 && d.row != null && d.bottom == 2800);
        for (Node x : s.nodes) if (x.t >= 720) x.visible = false; s.shielded = true;
        is("IG home while already covered", Kind.COVER, "home feed");
        screen("instagram"); igTabs("feed_tab"); f = add("list", 0, 100, 1440, 2800); f.scrollable = true; Node h = in(f, "row_feed_photo_profile_imageview", 20, 900, 180, 1060); h.desc = "ana has an unseen story";
        d = is("IG home, scrolled past stories", Kind.COVER, "looking for stories"); check("goes to the top first", d.toTop != null && d.toTop.id.equals("feed_tab") && d.jump == null); s.noStories = true; d = is("IG home, stories never came", Kind.COVER, "home without stories"); check("then to messages", d.jump.id.equals("direct_tab"));
        screen("instagram"); igTabs("clips_tab"); add("clips_viewer_view_pager", 0, 0, 1440, 2800);
        d = is("IG Reels tab", Kind.COVER, "Reels tab"); check("jumps to DMs", d.jump.id.equals("direct_tab"));
        screen("instagram"); igTabs("clips_tab"); is("IG Reels tab, still loading", Kind.COVER, "Reels tab");
        screen("instagram"); igTabs("feed_tab"); tray(300, 720); add("clips_viewer_view_pager", 0, 100, 1440, 2800); is("IG new Reels-first home", Kind.COVER, "home feed");
        screen("instagram"); add("clips_viewer_view_pager", 0, 0, 1440, 2800); add("reply_bar_container", 0, 2800, 1440, 2990); is("IG reel from a DM", Kind.LOCK, "reel from a friend");
        s.keyboardTop = 1900; d = is("IG replying to a DM reel", Kind.LOCK, null); check("keyboard stays usable", d.bottom == 1900);
        screen("instagram"); add("clips_viewer_view_pager", 0, 0, 1440, 900); add("clips_video_container", 0, 0, 1440, 2990); add("layout_comment_thread_edittext", 0, 2800, 1440, 2990); add("sticky_header_list", 0, 1100, 1440, 2800); is("IG reel comments open", Kind.ALLOW, "reel comments");
        screen("instagram"); igTabs("search_tab"); add("clips_viewer_view_pager", 0, 0, 1440, 2800); is("IG reel opened from Explore", Kind.LOCK, "single reel");
        screen("instagram"); igTabs("direct_tab"); add("direct_inbox_action_bar", 0, 100, 1440, 300); tray(500, 900); is("IG inbox", Kind.ALLOW, "messages");
        screen("instagram"); add("direct_thread_header", 0, 100, 1440, 300); add("clips_video_container", 300, 900, 1000, 2000); is("IG chat with a reel bubble", Kind.ALLOW, "chat");
        screen("instagram"); add("direct_thread_header", 0, 100, 1440, 300); add("clips_viewer_view_pager", 200, 900, 1100, 2100); d = is("IG reel still growing out of the chat", Kind.ALLOW, "chat"); check("keeps the lock for now", Rules.opening(d));
        screen("instagram"); s.from = "messages"; add("clips_viewer_view_pager", 0, 0, 1440, 2800); desc("", 160, 160, 620, 260).text = "Suggested"; d = is("IG swiped on to a suggested reel", Kind.COVER, "suggested reel"); check("goes back to the chat", d.back && d.jump == null);
        screen("instagram"); add("clips_viewer_view_pager", 0, 0, 1440, 2800); desc("", 560, 2800, 960, 2880).text = "Send to chat"; is("IG suggested reel, by its button", Kind.COVER, "suggested reel");
        screen("instagram"); s.from = "messages"; add("clips_viewer_view_pager", 0, 0, 1440, 2800); desc("", 300, 150, 700, 220).text = "Friend"; add("reply_bar_container", 0, 2800, 1440, 2990); is("IG the friend's own reel stays", Kind.LOCK, "reel from a friend");
        screen("instagram"); s.from = "messages"; add("clips_viewer_view_pager", 0, 0, 1440, 2800); d = is("IG friend's reel before its reply bar loads", Kind.LOCK, "single reel"); s.off.add("instagram_saved"); s.from = ""; is("IG reel from a link in another app", Kind.LOCK, "single reel");
        screen("instagram"); igTabs("feed_tab"); add("reel_viewer_root", 0, 0, 1440, 3120); is("IG story", Kind.ALLOW, "story");
        screen("instagram"); igTabs("search_tab"); add("action_bar_search_edit_text", 0, 120, 1440, 280); d = is("IG Explore", Kind.COVER, "Explore"); check("search bar stays free", d.top == 280 && d.bottom == 2800);
        s.nodes.get(s.nodes.size() - 1).focused = true; is("IG typing a search", Kind.ALLOW, "searching");
        screen("instagram"); igTabs("search_tab"); add("action_bar_search_edit_text", 0, 2600, 1440, 2780); d = is("IG Explore, search bar at the bottom", Kind.COVER, "Explore"); check("bottom search bar stays free", d.bottom == 2600);
        screen("instagram"); igTabs("search_tab"); add("action_bar_search_edit_text", 0, 120, 1440, 280).focused = true; add("row_search_user_username", 200, 420, 700, 480); for (int i = 0; i < 6; i++) add("", i % 3 * 480, 800 + i / 3 * 850, i % 3 * 480 + 476, 1640 + i / 3 * 850); d = is("IG search results with reels", Kind.COVER, "Explore"); check("accounts above the wall stay", d.top == 800 && d.stripTop == 280);
        s.keyboardTop = 1900; is("IG typing over old results", Kind.ALLOW, "searching");
        screen("instagram"); add("action_bar_search_edit_text", 0, 120, 1440, 280); for (int i = 0; i < 4; i++) add("", i % 2 * 720, 500 + i / 2 * 1100, i % 2 * 720 + 716, 1580 + i / 2 * 1100); is("IG results without the bottom buttons", Kind.COVER, "Explore"); s.off.add("instagram_explore"); is("IG results, switch off", Kind.ALLOW, null);
        screen("instagram"); igTabs("search_tab"); add("action_bar_search_edit_text", 0, 120, 1440, 280); for (int i = 0; i < 8; i++) { add("row_search_user_username", 260, 400 + i * 220, 800, 460 + i * 220); add("", 40, 380 + i * 220, 200, 540 + i * 220); } is("IG list of accounts still scrolls", Kind.ALLOW, "searching");
        screen("instagram"); int e = 0; for (String t : new String[]{"feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab"}) { Node x = add(t, 60 + e * 264, 2790, 60 + e * 264 + 264, 2950); x.selected = e == 3; e++; } add("action_bar_search_edit_text", 40, 110, 1270, 245); for (int i = 0; i < 12; i++) add("", i % 3 * 483, 465 + i / 3 * 643, i % 3 * 483 + 475, 1100 + i / 3 * 643); d = is("IG Explore with a floating bar", Kind.COVER, "Explore"); check("covers everything under the search bar, buttons free", d.top == 245 && d.floor != null && d.hole != null);
        screen("instagram"); igTabs("search_tab"); add("profile_header_container", 0, 300, 1440, 1200); is("IG friend's profile from search", Kind.ALLOW, "profile");
        screen("instagram"); igTabs("feed_tab"); add("action_bar_button_back", 0, 100, 150, 280); add("profile_header_container", 0, 300, 1440, 1200); is("IG profile opened from Home", Kind.ALLOW, "profile");
        screen("instagram"); igTabs("profile_tab"); is("IG my profile", Kind.ALLOW, "profile");
        for (String from : new String[]{"messages", "saved", "Explore"}) { screen("instagram"); s.from = from; add("action_bar_container", 0, 100, 1440, 280); add("action_bar_button_back", 0, 100, 150, 280); add("row_feed_button_like", 40, 2300, 180, 2440); d = is("IG post opened from " + from, Kind.LOCK, "single post"); check("back button stays free", d.top == 280); }
        add("layout_comment_thread_edittext", 0, 2800, 1440, 2990); add("bottom_sheet_container", 0, 900, 1440, 2990); is("IG comments on that post", Kind.ALLOW, "post comments");
        screen("instagram"); igTabs("search_tab"); s.from = "profile"; add("action_bar_button_back", 0, 100, 150, 280); add("row_feed_button_like", 40, 2300, 180, 2440); is("IG friend's posts from their profile", Kind.ALLOW, "posts on a profile");
        screen("instagram"); igTabs("search_tab"); add("follow_list_container", 0, 300, 1440, 2800); is("IG follower list", Kind.ALLOW, "follower list");
        screen("instagram"); s.shielded = true; s.shieldTop = 720; s.shieldBottom = 2800; add("direct_thread_header", 0, 100, 1440, 300); add("reel_viewer_root", 0, 0, 1440, 400).visible = false; is("IG hidden view outside the cover is ignored", Kind.ALLOW, "chat");
        screen("instagram"); igTabs("direct_tab"); add("direct_inbox_action_bar", 0, 100, 1440, 300); d = is("IG inbox with tabs", Kind.ALLOW, "messages"); check("only Reels blocked from the inbox", d.guard != null && d.guard[0] == 288 && d.guard[2] == 576);
        s.guard = d.guard; for (Node x : s.nodes) if (x.id.equals("clips_tab")) x.visible = false; check("stays blocked while our stop hides it", Rules.decide(s).guard != null);
        s.keyboardTop = 1900; check("not while typing", Rules.decide(s).guard == null); s.keyboardTop = 3120;
        add("bottom_sheet_container", 0, 1500, 1440, 3000); check("not under a slide-up menu", Rules.decide(s).guard == null);
        screen("facebook"); fb(0); Node fr = tray(700, 1300); d = is("FB home, held from the top", Kind.COVER, "Facebook feed"); check("page held from tabs to cover, stories can move", d.stripTop == 450 && d.top == 1300 && d.row == fr);
        for (Node x : s.nodes) if (x.t >= 450) x.visible = false; s.shielded = true; s.shieldTop = d.stripTop; s.shieldBottom = d.bottom; d = Rules.decide(s); check("still finds stories under the hold", d.top == 1300 && d.stripTop == 450);
        screen("instagram"); igTabs("feed_tab"); add("main_feed_action_bar", 0, 100, 1440, 300); tray(300, 720); d = Rules.decide(s); check("only the Reels button is blocked", d.guard != null && d.guard[0] == 288 && d.guard[2] == 576);
        screen("youtube"); s.canGoBack = true; desc("Home", 0, 2800, 288, 2990); add("reel_recycler", 0, 0, 1440, 2800); check("Short from a thumbnail goes back", Rules.decide(s).backFirst);
        screen("facebook"); s.off.add("facebook_feed"); fb(0); tray(700, 1300); d = is("FB wall allowed", Kind.ALLOW, "Facebook wall"); check("Reels button still blocked", d.guard != null);
        screen("facebook"); s.off.add("facebook_feed"); fb(1); is("FB Reels tab, wall allowed", Kind.COVER, "Facebook Reels");
        screen("facebook"); s.off.add("facebook"); fb(1); d = is("FB Reels allowed, wall blocked", Kind.ALLOW, null); screen("facebook"); s.off.add("facebook"); fb(0); d = is("FB wall blocked, Reels allowed", Kind.COVER, "Facebook feed"); check("Reels button free", d.guard == null);
        screen("browser"); s.off.add("facebook_feed"); s.url = "facebook.com/home.php"; is("web: wall allowed", Kind.ALLOW, null); s.url = "facebook.com/reel/"; is("web: reels still blocked", Kind.COVER, null);
        screen("instagram"); int k = 0; for (String t : new String[]{"feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab"}) { Node x = add(t, 60 + k * 264, 2790, 60 + k * 264 + 264, 2950); x.selected = k == 0; k++; } add("main_feed_action_bar", 0, 100, 1440, 300); tray(300, 720); d = is("IG floating buttons", Kind.COVER, "home feed"); check("band under the cover, bar kept visible", d.floor[0] == 2790 && d.floor[1] == 3120 && d.hole[0] == 60 && d.hole[2] == 1380 && d.here[1] == 324);
        screen("instagram"); igTabs("profile_tab"); add("action_bar_button_back", 0, 100, 150, 280); desc("", 200, 130, 500, 230).text = "Saved"; is("IG Saved page scrolls", Kind.ALLOW, "saved");
        screen("instagram"); igTabs("profile_tab"); s.from = "saved"; add("action_bar_button_back", 0, 100, 150, 280); desc("", 200, 130, 500, 230).text = "gym stuff"; is("IG saved folder with its own name", Kind.ALLOW, "page under profile");
        screen("instagram"); igTabs("profile_tab"); s.from = "saved"; add("action_bar_button_back", 0, 100, 150, 280); add("row_feed_button_like", 40, 2300, 180, 2440); is("IG saved post, profile button lit", Kind.LOCK, "single post");
        screen("instagram"); igTabs("profile_tab"); s.from = "saved"; add("clips_viewer_view_pager", 0, 0, 1440, 2800); is("IG saved reel", Kind.LOCK, "single reel"); s.off.add("instagram_saved"); is("IG saved reel, switch off", Kind.ALLOW, null);
        screen("instagram"); s.from = "saved"; add("clips_viewer_view_pager", 0, 0, 1440, 2850); add("comment_composer_bar", 0, 2850, 1440, 2990); is("IG saved reel with an Add a comment bar", Kind.LOCK, "single reel");
        s.keyboardTop = 1900; is("IG typing that comment", Kind.ALLOW, "reel comments"); s.keyboardTop = 3120; add("sticky_header_list", 0, 1000, 1440, 2800); is("IG reading its comments", Kind.ALLOW, "reel comments");
        for (boolean list : new boolean[]{true, false}) { screen("instagram"); s.off.add("instagram_saved"); s.from = "saved"; desc("", 200, 130, 600, 230).text = "All Posts"; add("action_bar_button_back", 0, 100, 150, 280);
            if (list) { add("row_feed_button_like", 40, 2300, 180, 2440); add("media_group", 0, 300, 1440, 2300); } else add("clips_viewer_view_pager", 0, 0, 1440, 2850); is(list ? "IG All Posts list scrolls freely" : "IG saved reels swipe freely", Kind.ALLOW, null); }
        screen("instagram"); igTabs("profile_tab"); s.from = "saved"; desc("", 200, 130, 500, 230).text = "Saved"; for (int g = 0; g < 9; g++) add("media_group", g % 3 * 480, 400 + g / 3 * 640, g % 3 * 480 + 476, 1030 + g / 3 * 640); is("IG saved wall scrolls", Kind.ALLOW, "saved");
        screen("instagram"); igTabs("profile_tab"); s.from = "saved"; desc("", 200, 130, 500, 230).text = "Saved"; add("media_group", 0, 500, 1440, 2300); is("IG saved post under a Saved title", Kind.LOCK, "single post");
        screen("instagram"); igTabs("profile_tab"); s.from = "profile"; add("action_bar_button_back", 0, 100, 150, 280); add("row_feed_button_like", 40, 2300, 180, 2440); is("IG my own posts still scroll", Kind.ALLOW, "posts on a profile");
        screen("instagram"); s.off.clear(); add("reel_viewer_root", 0, 0, 1440, 3120); d = is("IG story, stories blocked", Kind.COVER, "Instagram story"); check("goes back", d.back);
        screen("instagram"); s.off.clear(); igTabs("feed_tab"); tray(300, 720); d = is("IG home, stories blocked too", Kind.COVER, "home without stories"); check("goes to messages", d.jump.id.equals("direct_tab"));
        screen("instagram"); s.off.add("instagram_feed"); igTabs("feed_tab"); tray(300, 720); is("IG feed switch off", Kind.ALLOW, null);
        screen("instagram"); s.off.add("instagram_reels"); igTabs("clips_tab"); add("clips_viewer_view_pager", 0, 0, 1440, 2800); d = is("IG Reels switch off", Kind.ALLOW, null); check("no stop on the button", d.guard == null);
        screen("instagram"); s.off.add("instagram_explore"); igTabs("search_tab"); is("IG Explore switch off", Kind.ALLOW, null);
        screen("facebook"); s.off.clear(); s.activity = "com.facebook.stories.viewer.activity.StoryViewerActivity"; d = is("FB story, stories blocked", Kind.COVER, "Facebook story"); check("goes back", d.back);
        screen("facebook"); s.off.clear(); fb(0); tray(700, 1300); d = is("FB wall and stories blocked", Kind.COVER, "Facebook feed"); check("covers stories too", d.top == 450);
        xTabs("Notifications"); s.off.add("x_notifications"); is("X notifications switch off", Kind.ALLOW, null); check("no single stop across an allowed button when it is last", Rules.decide(s).guard[2] == 864);
        xTabs("Explore"); s.off.add("x_explore"); d = is("X Explore switch off", Kind.ALLOW, null); check("skips the stop when an allowed button is in between", d.guard == null);
        screen("x"); xClip("@someone"); d = is("X video with its name showing", Kind.ALLOW, "X video"); check("remembers the name", "@someone".equals(d.owner));
        s.xOwner = "@someone"; is("X same video, later", Kind.ALLOW, "X video");
        screen("x"); s.xOwner = "@someone"; xClip("@another"); d = is("X swiped to the next video", Kind.COVER, "next X video"); check("goes back out", d.back && d.jump == null);
        screen("x"); s.xOwner = "@someone"; xClip("@someone"); xClip("@another"); is("X halfway through a swipe", Kind.ALLOW, "X video");
        screen("x"); s.xOwner = "@someone"; xClip("@one"); xClip("@two"); is("X several other names", Kind.LOCK, "single X video");
        screen("x"); s.xOwner = "@someone"; add("ImmersiveVideo", 0, 0, 1440, 2713); is("X video with the controls hidden", Kind.LOCK, "single X video");
        screen("x"); s.xOwner = "@someone"; xClip("@another"); s.off.add("x_videos"); is("X video switch off, next video", Kind.ALLOW, null);
        screen("x"); s.off.add("x_videos"); add("", 0, 0, 1440, 3000).cls = "android.view.TextureView"; is("X video switch off", Kind.ALLOW, null);
        xTabs("Home"); d = is("X timeline", Kind.COVER, "X feed"); check("goes to X messages, buttons blocked", d.jump.desc.equals("Messages") && Rules.decide(s).guard[2] == 1152);
        xTabs("Notifications"); is("X notifications", Kind.COVER, "X feed");
        xTabs("Messages"); is("X messages", Kind.ALLOW, "messages");
        xTabs("Home"); desc("", 200, 130, 600, 230).text = "Bookmarks"; is("X bookmarks with Home still lit", Kind.ALLOW, "bookmarks");
        xTabs("Home"); desc("", 900, 700, 1300, 800).text = "Edit profile"; is("X my profile", Kind.ALLOW, "profile");
        xTabs("Home"); desc("", 40, 900, 400, 960).text = "312 Following"; desc("", 420, 900, 800, 960).text = "1.2K Followers"; is("X a friend's profile", Kind.ALLOW, "profile");
        xTabs("Home"); desc("", 100, 900, 700, 1000).text = "Profile"; desc("", 100, 1200, 700, 1300).text = "Bookmarks"; is("X side menu", Kind.ALLOW, "side menu");
        screen("x"); Node vid = add("", 0, 0, 1440, 3000); vid.cls = "android.view.TextureView"; d = is("X video from bookmarks", Kind.LOCK, "single X video"); check("covers the whole video while the controls are hidden", d.bottom == s.h);
        screen("x"); vid = add("", 100, 2700, 1340, 2760); vid.cls = "android.widget.SeekBar"; d = is("X wide video with a seek bar", Kind.LOCK, "single X video"); check("leaves the seek bar free", d.bottom < 2700 && d.bottom > 2600);
        screen("x"); add("", 0, 900, 1440, 1700).cls = "android.view.TextureView"; s.inPlayer = true; is("X wide video, controls faded", Kind.LOCK, "single X video");
        s.inPlayer = false; is("X list with a small video", Kind.ALLOW, null);
        screen("x"); desc("", 200, 130, 500, 230).text = "Post"; vid = add("", 0, 300, 1440, 2600); vid.cls = "android.view.TextureView"; s.inPlayer = true; is("X single post", Kind.ALLOW, "single post on X");
        screen("x"); desc("Homepage design tips", 0, 2700, 500, 2800); is("X words that look like a button", Kind.ALLOW, null);
        for (String[] w : new String[][]{{"x.com/home", "COVER"}, {"x.com/i/bookmarks", "ALLOW"}, {"x.com/messages", "ALLOW"}, {"twitter.com/explore", "COVER"}, {"x.com/ana/status/1", "ALLOW"}, {"netflix.com/home", "ALLOW"}}) { screen("browser"); s.url = w[0]; s.barBottom = 260; is("web: " + w[0], Kind.valueOf(w[1]), null); }
        screen("instagram"); igTabs("profile_tab"); check("knows Instagram", Rules.knows(s, Rules.decide(s)));
        screen("instagram"); add("renamed_everything", 0, 0, 1440, 3120); check("notices an unknown Instagram", !Rules.knows(s, Rules.decide(s)));
        screen("youtube"); add("pivot_bar", 0, 2800, 1440, 2990); check("knows YouTube", Rules.knows(s, Rules.decide(s)));
        screen("tiktok"); tt("Inbox"); check("knows TikTok", Rules.knows(s, Rules.decide(s)));
        screen("facebook"); fb(4); check("knows Facebook", Rules.knows(s, Rules.decide(s)));
        xTabs("Messages"); check("knows X", Rules.knows(s, Rules.decide(s)));
        screen("x"); add("", 0, 0, 1440, 3000); check("notices an unknown X", !Rules.knows(s, Rules.decide(s)));
        screen("instagram"); igTabs("clips_tab"); check("no stop once Reels is open", Rules.decide(s).guard == null);
        screen("instagram"); add("direct_thread_header", 0, 100, 1440, 300); check("no stop inside a chat", Rules.decide(s).guard == null);
        screen("youtube"); desc("Home", 0, 2800, 288, 2990); desc("Shorts", 288, 2800, 576, 2990); check("Shorts button blocked", Rules.decide(s).guard != null && Rules.decide(s).kind == Kind.ALLOW);
        screen("youtube"); add("watch_player", 0, 100, 1440, 910); check("no stop on a long video", Rules.decide(s).guard == null);
        screen("facebook"); fb(4); check("FB Reels button blocked", Rules.decide(s).guard != null);
        screen("instagram"); add("some_settings_page", 0, 0, 1440, 3120); is("IG settings", Kind.ALLOW, null);

        screen("youtube"); add("pivot_bar", 0, 2800, 1440, 2990); desc("Home", 0, 2800, 288, 2990); desc("Shorts", 288, 2800, 576, 2990); add("reel_player_page_container", 0, 0, 1440, 2800);
        d = is("YT Shorts", Kind.COVER, "Shorts"); check("goes to YT Home", d.jump.desc.equals("Home"));
        s.fromChat = true; is("YT Short from a chat link", Kind.LOCK, "Short from a friend");
        screen("youtube"); add("reel_player_page_container", 0, 0, 1440, 3000); d = is("YT Shorts without tabs", Kind.COVER, "Shorts"); check("uses Back", d.back);
        screen("youtube"); add("watch_player", 0, 100, 1440, 900); is("YT normal video", Kind.ALLOW, null);
        screen("youtube"); add("reel_recycler", 0, 1200, 1440, 1900); is("YT home with a Shorts shelf", Kind.ALLOW, null);

        screen("tiktok"); tt("Home"); add("player_view", 0, 0, 1440, 2830); d = is("TikTok For You", Kind.COVER, "TikTok feed"); check("goes to Inbox", d.jump.desc.equals("Inbox"));
        screen("tiktok"); tt("Friends"); add("player_view", 0, 0, 1440, 2830); is("TikTok Friends feed", Kind.COVER, "TikTok feed");
        screen("tiktok"); tt("Inbox"); is("TikTok inbox", Kind.ALLOW, null);
        screen("tiktok"); tt("Profile"); is("TikTok profile", Kind.ALLOW, null);
        screen("tiktok"); add("player_view", 0, 0, 1440, 2900); is("TikTok from a DM", Kind.LOCK, "single TikTok");
        screen("tiktok"); add("chat_list", 0, 0, 1440, 2900); is("TikTok chat", Kind.ALLOW, null);

        screen("facebook"); fb(0); tray(700, 1300); d = is("FB home", Kind.COVER, "Facebook feed"); check("stories stay", d.top == 1300 && d.bottom == 3120);
        screen("facebook"); fb(1); d = is("FB Reels tab", Kind.COVER, "Facebook Reels"); check("goes to FB Home", d.jump.desc.startsWith("Home"));
        screen("facebook"); fb(4); is("FB notifications", Kind.ALLOW, null);
        screen("facebook"); fb(0); s.activity = "com.facebook.stories.viewer.activity.StoryViewerActivity"; is("FB story", Kind.ALLOW, "story");
        screen("facebook"); Node l = add("", 0, 0, 1440, 3000); l.scrollable = true; l.cls = "androidx.recyclerview.widget.RecyclerView"; Node v = in(l, "", 0, 0, 1440, 3000); v.cls = "android.view.SurfaceView"; d = is("FB reel from the wall", Kind.COVER, "Facebook reel"); check("goes back to the wall", d.back && d.jump == null); s.fromChat = true; is("FB reel from a friend", Kind.LOCK, "Facebook reel from a friend");
        screen("facebook"); add("", 0, 0, 1440, 3000); is("FB post or group page", Kind.ALLOW, null);
        screen("youtube"); add("watch_player", 0, 100, 1440, 910); add("reel_recycler", 0, 0, 1440, 3000); is("YT long video with a Short still open behind it", Kind.ALLOW, "normal video");
        screen("youtube"); s.w = 3120; s.h = 1440; s.keyboardTop = 1440; add("watch_player", 0, 0, 3120, 1440); is("YT long video in fullscreen", Kind.ALLOW, "normal video");
        String[][] web = {
            {"youtube.com/watch?v=abc", "ALLOW"}, {"m.youtube.com/watch", "ALLOW"}, {"youtube.com", "ALLOW"}, {"m.youtube.com/shorts/abc", "COVER"},
            {"instagram.com/reels/", "COVER"}, {"https://www.instagram.com/reel/abc/", "LOCK"}, {"instagram.com/direct/inbox/", "ALLOW"}, {"instagram.com", "ALLOW"},
            {"instagram.com/accounts/login", "ALLOW"}, {"tiktok.com/foryou", "COVER"}, {"tiktok.com/fil-PH/foryou", "COVER"}, {"tiktok.com/zh-Hant-TW/foryou", "COVER"}, {"tiktok.com/en/foryou", "COVER"}, {"tiktok.com/tag/dance", "ALLOW"}, {"tiktok.com/discover", "ALLOW"}, {"touch.facebook.com/reel/3", "LOCK"}, {"tiktok.com/@ana/video/12", "LOCK"}, {"tiktok.com/messages", "ALLOW"}, {"tiktok.com/@ana", "ALLOW"},
            {"m.facebook.com/reel/55", "LOCK"}, {"facebook.com/reel/", "COVER"}, {"facebook.com/watch/?v=9", "ALLOW"}, {"facebook.com/ana/videos/9", "ALLOW"}, {"facebook.com/v19.0/dialog/oauth", "ALLOW"},
            {"example.edu", "ALLOW"}, {"notinstagram.com/reels", "ALLOW"}, {"instagram.com.evil.site/reels", "ALLOW"}, {"instagram.com reels", "ALLOW"}};
        for (String[] w : web) { screen("browser"); s.url = w[0]; s.barBottom = 260; is("web: " + w[0], Kind.valueOf(w[1]), null); }
        screen("browser"); s.url = "instagram.com"; s.barBottom = 260; Node web1 = add("", 0, 260, 1440, 2850); web1.cls = "android.webkit.WebView"; add("", 0, 2700, 288, 2850).desc = "Reels"; d = is("web: instagram.com, signed in", Kind.COVER, "feed in a browser"); check("browser buttons stay free", d.top == 260 && d.bottom == 2850);
        for (String p : new String[]{"com.android.chrome", "com.chrome.beta", "com.vivaldi.browser", "com.kiwibrowser.browser", "com.sec.android.app.sbrowser.beta", "org.mozilla.firefox_beta"}) check("watches the browser " + p, "browser".equals(Rules.appFor(p)));
        for (String p : new String[]{"com.google.android.gm", "com.whatsapp", "com.android.settings", ""}) check("leaves " + p + " alone", Rules.appFor(p) == null);
        languages();
        System.out.println(n - bad + "/" + n + " passed"); if (bad > 0) System.exit(1);
    }

    // ---------------------------------------------------------------- phones that aren't in English
    // Made-up screens. Labels are guesses, so one "language" here is pure nonsense on purpose: there, only the shape can help.

    static Node[] bar(String[] t, int lit, int top) { Node[] r = new Node[t.length]; int w = 1440 / t.length;
        for (int i = 0; i < t.length; i++) { r[i] = desc(t[i], i * w, top, i * w + w, top + 160); r[i].selected = i == lit; } return r; }
    static Node text(String v, int l, int t, int r, int b) { Node x = add("", l, t, r, b); x.text = v; return x; }
    static void bar5(String app, String[] t, int lit) { screen(app); bar(t, lit, 2830); }
    static String[] flip(String[] t) { String[] r = new String[t.length]; for (int i = 0; i < r.length; i++) r[i] = t[r.length - 1 - i]; return r; }
    static void back(String title) { desc("<", 0, 120, 160, 280); text(title, 200, 150, 700, 230); }

    static void languages() {
        Decision d; Node x;
        // name, X (5 buttons), TikTok (5), Facebook (6, with the numbers), right to left?
        String[][][] all = {
            {{"Spanish"}, {"Inicio", "Explorar", "Grok", "Notificaciones", "Mensajes"}, {"Inicio", "Amigos", "Crear", "Bandeja de entrada", "Perfil"}, {"Inicio, pesta\u00f1a 1 de 6", "Reels, pesta\u00f1a 2 de 6", "Amigos, pesta\u00f1a 3 de 6", "Marketplace, pesta\u00f1a 4 de 6", "Notificaciones, pesta\u00f1a 5 de 6, 3 nuevas", "Men\u00fa, pesta\u00f1a 6 de 6"}},
            {{"Filipino"}, {"Home", "I-explore", "Grok", "Mga Notification", "Mga Mensahe"}, {"Home", "Mga Kaibigan", "Gumawa", "Inbox", "Profile"}, {"Home, tab 1 ng 6", "Reels, tab 2 ng 6", "Mga Kaibigan, tab 3 ng 6", "Marketplace, tab 4 ng 6", "Mga Notification, tab 5 ng 6", "Menu, tab 6 ng 6"}},
            {{"French"}, {"Accueil", "Explorer", "Grok", "Notifications", "Messages"}, {"Accueil", "Amis", "Cr\u00e9er", "Bo\u00eete de r\u00e9ception", "Profil"}, {"Accueil, onglet 1 sur 6", "Vid\u00e9o, onglet 2 sur 6", "Amis, onglet 3 sur 6", "Marketplace, onglet 4 sur 6", "Notifications, onglet 5 sur 6", "Menu, onglet 6 sur 6"}},
            {{"Japanese"}, {"\u30db\u30fc\u30e0\u3002\u65b0\u3057\u3044", "\u8a71\u984c\u3092\u691c\u7d22", "Grok", "\u901a\u77e5", "\u30e1\u30c3\u30bb\u30fc\u30b8"}, {"\u30db\u30fc\u30e0", "\u53cb\u9054", "+", "\u30e1\u30c3\u30bb\u30fc\u30b8", "\u30d7\u30ed\u30d5\u30a3\u30fc\u30eb"}, {"\u30db\u30fc\u30e0\u30016\u4ef6\u4e2d1", "\u30ea\u30fc\u30eb\u52d5\u753b\u30016\u4ef6\u4e2d2", "\u53cb\u9054\u30016\u4ef6\u4e2d3", "Marketplace\u30016\u4ef6\u4e2d4", "\u304a\u77e5\u3089\u305b\u30016\u4ef6\u4e2d5", "\u30e1\u30cb\u30e5\u30fc\u30016\u4ef6\u4e2d6"}},
            {{"Arabic", "rtl"}, {"\u0627\u0644\u0631\u0626\u064a\u0633\u064a\u0629", "\u0627\u0633\u062a\u0643\u0634\u0641", "Grok", "\u0627\u0644\u0625\u0634\u0639\u0627\u0631\u0627\u062a", "\u0627\u0644\u0631\u0633\u0627\u0626\u0644"}, {"\u0627\u0644\u0631\u0626\u064a\u0633\u064a\u0629", "\u0623\u0635\u062f\u0642\u0627\u0621", "+", "\u0635\u0646\u062f\u0648\u0642", "\u0627\u0644\u0645\u0644\u0641"},
                {"\u0627\u0644\u0631\u0626\u064a\u0633\u064a\u0629 \u0661 \u0645\u0646 \u0666", "\u0631\u064a\u0644\u0632\u060c \u0662 \u0645\u0646 \u0666", "\u0623\u0635\u062f\u0642\u0627\u0621 \u0663 \u0645\u0646 \u0666", "Marketplace \u0664 \u0645\u0646 \u0666", "\u0625\u0634\u0639\u0627\u0631\u0627\u062a \u0665 \u0645\u0646 \u0666", "\u0642\u0627\u0626\u0645\u0629 \u0666 \u0645\u0646 \u0666"}},
            {{"nonsense"}, {"Zumba", "Krelo", "Grok", "Vontik", "Praxu"}, {"Zumba", "Friko", "Maku", "Postik", "Mevo"}, {"Zumba, pim 1 lo 6", "Reels, pim 2 lo 6", "Friko, pim 3 lo 6", "Marketplace, pim 4 lo 6", "Vontik, pim 5 lo 6", "Menu, pim 6 lo 6"}},
        };
        for (String[][] g : all) {
            String l = g[0][0] + ": "; boolean rtl = g[0].length > 1;
            String[] X = rtl ? flip(g[1]) : g[1], T = rtl ? flip(g[2]) : g[2], F = rtl ? flip(g[3]) : g[3];
            int[] at = rtl ? new int[]{4, 3, 2, 1, 0} : new int[]{0, 1, 2, 3, 4};
            for (int i = 0; i < 4; i++) { bar5("x", X, at[i]); d = is(l + "X button " + (i + 1), Kind.COVER, "X feed"); check("goes to messages", d.jump != null && d.jump.desc.equals(g[1][4]) && d.guard != null); }
            bar5("x", X, at[4]); is(l + "X messages", Kind.ALLOW, "messages"); check("knows X", Rules.knows(s, Rules.decide(s)));
            bar5("x", X, at[3]); s.off.add("x_notifications"); is(l + "X notifications switch off", Kind.ALLOW, "X page allowed");
            bar5("x", X, at[1]); s.off.add("x_explore"); is(l + "X Explore switch off", Kind.ALLOW, "X page allowed");
            if (!rtl) {
                bar5("x", X, 0); back("Kobrentu"); text("@josh", 200, 230, 400, 280); is(l + "X page opened from the side menu", Kind.ALLOW, "other page");
                bar5("x", X, 0); text("312 Folgantu", 40, 900, 400, 960); text("1,2 mil Folgantoru", 420, 900, 900, 960); is(l + "X profile", Kind.ALLOW, null);
                bar5("x", X, 0); desc("menu", 0, 120, 160, 280); Node li = add("", 0, 300, 1440, 2830); li.scrollable = true; x = text("ana maria", 200, 380, 500, 440); x.parent = li; x = text("12 mil", 300, 1200, 420, 1250); x.parent = li; x = text("3 mln", 600, 1200, 720, 1250); x.parent = li;
                is(l + "X timeline scrolled a little", Kind.COVER, "X feed");
                bar5("x", X, 0); desc("menu", 0, 120, 160, 280); desc("Mejorar", 1100, 150, 1400, 240).text = "Mejorar"; Node pa = text("Parati", 200, 330, 500, 400); pa.selected = true; text("Siganto", 800, 330, 1100, 400); is(l + "X timeline with its two tabs", Kind.COVER, "X feed");
            }
            for (int side = 0; side < (l.startsWith("nonsense") ? 1 : 2); side++) {   // The bar above the page, and the same one mirrored, as in Arabic.
                boolean m = side == 1; String[] Xm = m ? flip(X) : X; int home = m ? 4 - at[0] : at[0]; String title = m ? "\u0643\u0628\u0631\u064a\u0646\u062a\u0648" : "Kobrentu", on = m ? "mirrored " : "";
                bar5("x", Xm, home); desc("<", m ? 1280 : 0, 120, m ? 1440 : 160, 280); text(title, m ? 740 : 200, 150, m ? 1240 : 700, 230); text("@josh", m ? 1040 : 200, 230, m ? 1240 : 400, 280);
                Node find = desc("", m ? 100 : 760, 150, m ? 700 : 1340, 240); find.text = "Serko"; is(l + on + "X bookmarks with a search box beside the title", Kind.ALLOW, "other page");
                bar5("x", Xm, home); desc("menu", m ? 1280 : 0, 120, m ? 1440 : 160, 280); Node one = text("Parati", 200, 150, 500, 230); one.selected = true; text("Siganto", 800, 150, 1100, 230); is(l + on + "X timeline with its tabs beside the menu button", Kind.COVER, "X feed");
                bar5("x", Xm, home); one = text("Parati", 200, 330, 500, 400); one.selected = true; text("Siganto", 800, 330, 1100, 400); text("312 amigos", 40, 900, 400, 960); text("20 fotos", 420, 900, 900, 960); is(l + on + "X timeline with two counts in a post", Kind.COVER, "X feed");
            }
            bar5("tiktok", T, at[0]); add("player_view", 0, 0, 1440, 2830); d = is(l + "TikTok For You", Kind.COVER, "TikTok feed"); check("goes to the inbox", d.jump != null && d.jump.desc.equals(g[2][3]) && d.bottom == 2830);
            bar5("tiktok", T, at[0]); is(l + "TikTok For You, unknown player", Kind.COVER, "TikTok feed");
            bar5("tiktok", T, at[1]); add("player_view", 0, 0, 1440, 2830); is(l + "TikTok friends feed", Kind.COVER, "TikTok feed");
            bar5("tiktok", T, at[3]); is(l + "TikTok inbox", Kind.ALLOW, null); check("knows TikTok", Rules.knows(s, Rules.decide(s)));
            bar5("tiktok", T, at[4]); is(l + "TikTok profile", Kind.ALLOW, null);
            for (int i = 0; i < 6; i++) { screen("facebook"); bar(F, rtl ? 5 - i : i, 300); d = is(l + "FB button " + (i + 1), i < 2 ? Kind.COVER : Kind.ALLOW, i == 0 ? "Facebook feed" : i == 1 ? "Facebook Reels" : "other tab"); if (i > 1) check("knows Facebook", Rules.knows(s, d)); }
            screen("facebook"); bar(F, rtl ? 5 : 0, 300); tray(700, 1300); d = is(l + "FB wall", Kind.COVER, "Facebook feed"); check("stories stay", d.top == 1300); s.off.add("facebook_feed"); is(l + "FB wall allowed", Kind.ALLOW, "Facebook wall");
            String[] bare = new String[6]; for (int i = 0; i < 6; i++) bare[i] = F[i].split("[,\\u3001\\u060c]")[0].replaceAll("\\p{Nd}.*", "").trim();
            for (int i = 0; i < 3; i++) { screen("facebook"); bar(bare, rtl ? 5 - i : i, 300); is(l + "FB without numbers, button " + (i + 1), i < 2 ? Kind.COVER : Kind.ALLOW, null); }
        }
        // Instagram's Saved. The switch for it starts off, so everything in there scrolls.
        for (String w : new String[]{"Guardado", "Salvos", "Na-save", "Kaydedilenler", "\u4fdd\u5b58\u6e08\u307f", "Disimpan"}) {
            screen("instagram"); igTabs("profile_tab"); add("action_bar_button_back", 0, 100, 150, 280); text(w, 200, 130, 700, 230); is("IG Saved page by name: " + w, Kind.ALLOW, "saved"); }
        screen("instagram"); s.from = "messages"; text("Sugerencias", 200, 130, 700, 230); add("clips_viewer_view_pager", 0, 0, 1440, 2850); d = is("Spanish: IG reel after a friend's reel", Kind.COVER, "suggested reel"); check("goes back to the chat", d.back);
        screen("instagram"); igTabs("profile_tab"); add("action_bar_button_back", 0, 100, 150, 280); text("guardado_2024", 200, 130, 700, 230); is("IG account that starts like the word Saved", Kind.ALLOW, "page under profile");
        // What X's own help pages call Bookmarks, settings and "edit profile" (help.x.com, read 2026-12-30). The rest of the lists are general knowledge.
        for (String w : new String[]{"Elementos guardados", "Itens salvos", "\u30d6\u30c3\u30af\u30de\u30fc\u30af", "Markah", "Signets", "Lesezeichen", "Segnalibri", "\u0417\u0430\u043a\u043b\u0430\u0434\u043a\u0438", "Yer \u0130\u015faretleri", "Bookmarks"}) {
            bar5("x", all[5][1], 0); text(w, 200, 150, 700, 230); is("X bookmarks by name: " + w, Kind.ALLOW, "bookmarks"); }
        for (String w : new String[]{"Configuraci\u00f3n y privacidad", "Configura\u00e7\u00f5es e privacidade", "Pengaturan dan privasi", "\u8a2d\u5b9a\u3068\u30d7\u30e9\u30a4\u30d0\u30b7\u30fc", "Einstellungen und Datenschutz", "Ayarlar ve gizlilik", "\u041d\u0430\u0441\u0442\u0440\u043e\u0439\u043a\u0438 \u0438 \u043a\u043e\u043d\u0444\u0438\u0434\u0435\u043d\u0446\u0438\u0430\u043b\u044c\u043d\u043e\u0441\u0442\u044c", "Impostazioni e privacy"}) {
            bar5("x", all[5][1], 0); text(w, 200, 150, 900, 230); is("X settings by name: " + w, Kind.ALLOW, "other page"); }
        for (String w : new String[]{"Editar perfil", "Edit profil", "\u30d7\u30ed\u30d5\u30a3\u30fc\u30eb\u3092\u7de8\u96c6", "Profil bearbeiten", "Profili d\u00fczenle", "\u0420\u0435\u0434\u0430\u043a\u0442\u0438\u0440\u043e\u0432\u0430\u0442\u044c \u043f\u0440\u043e\u0444\u0438\u043b\u044c", "Modifica profilo"}) {
            bar5("x", all[5][1], 0); text(w, 900, 700, 1300, 800); is("X my profile by name: " + w, Kind.ALLOW, "profile"); }
        // Things that look a bit like the main buttons but are not.
        screen("x"); desc("<", 0, 120, 160, 280); text("Conversa", 200, 150, 700, 230); Node[] acts = bar(new String[]{"3 Respuestas", "2 Reposts", "Me gusta", "Ver", "Compartir"}, 2, 2600); desc("Responder", 0, 2830, 1440, 2990); is("other language: a post with a liked heart", Kind.ALLOW, null);
        screen("x"); add("", 0, 0, 1440, 2800).cls = "android.view.TextureView"; bar(new String[]{"Kom", "Rep", "Lubi", "Vis", "Dis"}, 2, 2830); is("other language: X video with a liked heart", Kind.LOCK, "single X video");
        screen("x"); desc("<", 0, 120, 160, 280); text("ana", 200, 150, 700, 230); add("", 0, 2830, 1440, 2990).cls = "android.widget.EditText"; is("other language: X chat", Kind.ALLOW, null);
        screen("tiktok"); bar(new String[]{"15s", "60s", "10m", "Foto", "Texto"}, 0, 2830); is("other language: TikTok camera", Kind.ALLOW, null);
        screen("tiktok"); desc("<", 0, 120, 160, 280); bar(new String[]{"a", "b", "c", "d", "e"}, -1, 2830); is("other language: TikTok chat with quick emoji", Kind.ALLOW, null);
        screen("tiktok"); add("player_view", 0, 0, 1440, 2900); is("other language: TikTok from a DM", Kind.LOCK, "single TikTok");
        screen("facebook"); bar(new String[]{"Todo 20", "\u2764 10", "\ud83d\udc4d 6", "\ud83d\ude02 4"}, 0, 300); is("other language: FB reactions list", Kind.ALLOW, null);
        screen("facebook"); bar(new String[]{"Inicio", "Informaci\u00f3n", "Fotos", "Videos"}, 0, 1300); is("other language: a FB page's own tabs", Kind.ALLOW, null);
        screen("facebook"); bar(all[0][3], 3, 300); check("Spanish: FB Reels button blocked", Rules.decide(s).guard != null && Rules.decide(s).guard[0] == 240);
        // Browsers that show only the site's name.
        for (String site : new String[]{"x.com", "instagram.com", "facebook.com", "tiktok.com"}) for (int k = 0; k < 4; k++) {
            screen("browser"); s.url = site; s.barBottom = 260; Node page = add("", 0, 260, 1440, 2850); page.cls = "android.webkit.WebView"; page.scrollable = true;
            for (Node b : bar(new String[]{"a", "b", "c", "d", "e"}, -1, 2860)) b.clickable = true;   // The browser's own buttons.
            if (k == 0) { for (Node b : bar(new String[]{"Zumba", "Krelo", "Grok", "Vontik", "Praxu"}, -1, 2690)) b.parent = page; is("web: " + site + " in a language nobody knows", Kind.COVER, "feed in a browser"); }
            if (k == 1) { x = text("Para ti", 100, 400, 500, 480); x.parent = page; is("web: " + site + " in Spanish", Kind.COVER, "feed in a browser"); }
            if (k == 2) { in(page, "", 100, 900, 1340, 1050).cls = "android.widget.EditText"; for (Node b : bar(new String[]{"Info", "Ayuda", "Legal", "API"}, -1, 2690)) b.parent = page; is("web: " + site + " sign-in page", Kind.ALLOW, null); }
            if (k == 3) { x = text("Hola", 100, 400, 500, 480); x.parent = page; is("web: " + site + " something else", Kind.ALLOW, null); }
        }
        screen("browser"); s.url = "youtube.com"; Node yp = add("", 0, 260, 1440, 2850); yp.cls = "android.webkit.WebView"; for (Node b : bar(new String[]{"Zumba", "Shorts", "Abos", "Mevo"}, -1, 2690)) b.parent = yp; is("web: youtube.com is never guessed", Kind.ALLOW, null);
    }
}
