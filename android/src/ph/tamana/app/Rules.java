package ph.tamana.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides what to do with a screen. No Android classes in here on purpose, so every rule can be
 * tested on a computer. When Instagram and friends change their layout, this is the file to fix.
 */
public final class Rules {
    public static final String IG = "instagram", TT = "tiktok", YT = "youtube", FB = "facebook", WEB = "browser", X = "x";

    /** Every switch, by app. TikTok, YouTube and browsers have just the one. */
    public static String[] parts(String app) {
        if (IG.equals(app)) return new String[]{"instagram_feed", "instagram_reels", "instagram_explore", "instagram_saved", "instagram_stories"};
        if (FB.equals(app)) return new String[]{"facebook", "facebook_feed", "facebook_stories"};
        if (X.equals(app)) return new String[]{"x_home", "x_explore", "x_notifications", "x_videos"};
        return new String[]{app};
    }
    /** Switches that start off. */
    public static final Set<String> OPTIONAL = new HashSet<String>(Arrays.asList("instagram_saved", "instagram_stories", "facebook_feed", "facebook_stories"));

    public static String appFor(String pkg) {
        if (pkg == null) return null;
        switch (pkg) {
            case "com.instagram.android": return IG;
            case "com.zhiliaoapp.musically":
            case "com.ss.android.ugc.trill":
            case "com.zhiliaoapp.musically.go": return TT;
            case "com.google.android.youtube":
            case "app.revanced.android.youtube":
            case "app.morphe.android.youtube": return YT;
            case "com.facebook.katana": return FB;
            case "com.twitter.android": return X;
            default: return addressBar(pkg) == null ? null : WEB;
        }
    }

    /** Name of the address bar in phone browsers we know, or null. */
    public static String[] addressBar(String pkg) {
        switch (pkg) {
            case "com.android.chrome":
            case "com.brave.browser":
            case "com.microsoft.emmx": return new String[]{"url_bar"};
            case "com.sec.android.app.sbrowser": return new String[]{"location_bar_edit_text", "custom_tab_toolbar_url_bar_text"};
            case "org.mozilla.firefox": return new String[]{"mozac_browser_toolbar_url_view", "ADDRESSBAR_URL_BOX"};
            case "com.opera.browser": return new String[]{"url_field"};
            case "com.duckduckgo.mobile.android": return new String[]{"omnibarTextInput"};
            default: return null;
        }
    }

    /** Which of the four sites an address belongs to, or null for everything else on the web. */
    public static String siteFor(String url) {
        String host = split(url)[0];
        if (host.equals("instagram.com")) return IG;
        if (host.equals("tiktok.com")) return TT;
        if (host.equals("youtube.com")) return YT;
        if (host.equals("facebook.com")) return FB;
        if (host.equals("x.com") || host.equals("twitter.com")) return X;
        return null;
    }

    private static String[] split(String url) {
        String u = url == null ? "" : url.trim().replaceFirst("^https?://", "").replaceFirst("[?#].*$", "");
        if (u.indexOf(' ') >= 0) return new String[]{"", ""};
        int cut = u.indexOf('/');
        String host = (cut < 0 ? u : u.substring(0, cut)).toLowerCase(Locale.ROOT).replaceFirst("^(www|m|web|mbasic|mobile|touch)\\.", "");
        String path = cut < 0 ? "" : u.substring(cut).replaceFirst("/+$", "");
        return new String[]{host, path};
    }

    /** Apps where a friend might send you a link. A Short opened from one of these is allowed once. */
    public static final Set<String> CHATS = new HashSet<String>(Arrays.asList(
            "com.instagram.android", "com.facebook.orca", "com.whatsapp", "org.telegram.messenger",
            "com.viber.voip", "com.discord", "com.samsung.android.messaging",
            "com.google.android.apps.messaging", "com.google.android.gm", "com.facebook.katana",
            "com.ss.android.ugc.trill", "com.zhiliaoapp.musically"));

    public static final class Node {
        public String id = "", cls = "", desc = "", text = "";
        public int l, t, r, b;
        public boolean selected, focused, scrollable, clickable, longClickable, visible = true;
        public Node parent;
        public Object ref;
        public int w() { return r - l; }
        public int h() { return b - t; }
    }

    public static final class Screen {
        public String app;
        public String activity = "";
        public int w, h;
        /** Top of the keyboard, or h when it is closed. */
        public int keyboardTop;
        /** True when the current Short or Facebook reel came straight from a chat link. */
        public boolean fromChat;
        /** While our own cover is up, Android may call the things under it "not visible". */
        public boolean shielded;
        public int shieldTop, shieldBottom;
        /** The button we are already blocking: left, top, right, bottom. Null when there is none. */
        public int[] guard;
        /** The last Instagram place we recognised, such as "messages" or "profile". */
        public String from = "";
        /** Whose X video was opened, like "@someone". Empty until we have read it. */
        public String xOwner = "";
        /** Browsers only: the address on screen, and the bottom edge of the address bar. */
        public String url = "";
        /** Where the window starts when the app doesn't fill the phone: split screen or a pop-up. */
        public int x, y;
        /** YouTube only: we already saw a normal YouTube page, so Back leads somewhere sensible. */
        public boolean canGoBack;
        /** Instagram only: we already tried to bring the stories row back and it did not come. */
        public boolean noStories;
        /** X only: a video was open a moment ago. Its buttons fade away, but it is still a video. */
        public boolean inPlayer;
        /** Switches that are off right now. */
        public Set<String> off = new HashSet<String>(Arrays.asList("instagram_stories", "facebook_stories"));
        public int barBottom;
        public List<Node> nodes = new ArrayList<Node>();
    }

    public enum Kind { ALLOW, COVER, LOCK }

    public static final class Decision {
        public Kind kind = Kind.ALLOW;
        public String why = "ok";
        public int top, bottom;
        /** Tab to press to get out of here. */
        public Node jump;
        /** Chats only: something as big as a shared reel is on screen, so a tap might open one. */
        public boolean media = true;
        /** The name to remember for the next look at this X video. */
        public String owner;
        /** Press Back to get out, when there is no tab. */
        public boolean back;
        /** List to nudge back to the top, so the stories row returns. */
        public Node rewind;
        /** Where the "messages" button on the cover should go. */
        public Node messages;
        /** In a browser the button goes back instead. */
        public boolean backButton;
        /** Try Back before the tab, to land where the person came from. */
        public boolean backFirst;
        /** Above the cover, from here to its top, taps and sideways swipes work but the page stays put. 0 when unused. */
        public int stripTop;
        /** Pressing this tab again sends the page back to its top, where the stories are. */
        public Node toTop;
        /** The band behind the bottom buttons: top, bottom. Buttons work there, swipes don't. */
        public int[] floor;
        /** Floating button bar inside that band, which must stay visible. Null when it spans the whole width. */
        public int[] hole;
        /** The button for the page we are on: left, right. */
        public int[] here;
        /** The row of stories, so a sideways swipe can move it. */
        public Node row;
        /** The Reels or Shorts button, blocked so the feed never opens: left, top, right, bottom. */
        public int[] guard;
    }

    private static final Set<String> BLANK = new HashSet<String>(Arrays.asList(
            "nothing to block", "no video", "no Shorts", "other app", "too small to shield"));

    private static final Set<String> OPENING = new HashSet<String>(Arrays.asList(
            "chat", "messages", "profile", "page under profile", "posts on a profile", "nothing to block"));

    /** The page a reel opens from. Seen just after a player showed up, it only means the reel isn't full size yet. */
    public static boolean opening(Decision d) { return OPENING.contains(d.why); }

    /** We could not name this screen. Fine now and then, a bad sign if it is all we ever see. */
    public static boolean blank(Decision d) { return BLANK.contains(d.why); }

    /** Do we recognise anything here at all? If an app is rebuilt, this is what stops being true. */
    public static boolean knows(Screen s, Decision d) {
        if (!blank(d)) return true;
        Rules r = new Rules(s);
        if (IG.equals(s.app)) return r.any("tab_bar", "feed_tab", "direct_tab");
        if (YT.equals(s.app)) return r.any("pivot_bar") || r.bottomTab("Home") != null;
        if (TT.equals(s.app)) return r.bottomTab("Inbox") != null || r.bottomTab("Profile") != null;
        if (X.equals(s.app)) return r.xTab(X_CHATS) != null || r.xTab(X_FEEDS) != null;
        if (FB.equals(s.app)) for (Node n : s.nodes) if (r.onScreen(n) && TAB.matcher(n.desc.trim()).find()) return true;
        return false;
    }

    private final Screen s;
    private Rules(Screen s) { this.s = s; }

    public static Decision decide(Screen s) {
        if (s.keyboardTop <= 0) s.keyboardTop = s.h;
        Rules r = new Rules(s);
        Decision d;
        if (IG.equals(s.app)) d = r.instagram();
        else if (TT.equals(s.app)) d = r.tiktok();
        else if (YT.equals(s.app)) d = r.youtube();
        else if (FB.equals(s.app)) d = r.facebook();
        else if (WEB.equals(s.app)) d = r.browser();
        else if (X.equals(s.app)) d = r.x();
        else d = allow("other app");
        int[] guard = r.guard();
        if (d.kind != Kind.ALLOW) {
            d.bottom = Math.min(d.bottom, s.keyboardTop);
            if (d.bottom - d.top < s.h * 0.08) { d = allow("too small to shield"); }
        }
        d.guard = guard;
        return d;
    }

    /** Ids of full-screen reel players. Finding one is much faster than reading the whole screen. */
    public static String[] players(String app) {
        if (IG.equals(app)) return new String[]{"clips_viewer_view_pager"};
        if (TT.equals(app)) return new String[]{"player_view", "simplayer_api_player_view"};
        if (YT.equals(app)) return new String[]{"reel_player_page_container", "reel_recycler"};
        return new String[0];
    }

    /** Is this switch on? */
    private boolean b(String part) { return !s.off.contains(part); }

    private int[] guard() {
        if (X.equals(s.app)) return xGuard();
        Node n = null;
        if (IG.equals(s.app)) n = b("instagram_reels") ? id("clips_tab") : null;
        else if (YT.equals(s.app)) n = bottomTab("Shorts");
        else if (FB.equals(s.app) && b("facebook"))
            for (Node x : s.nodes)
                if (onScreen(x) && x.desc.startsWith("Reels") && TAB.matcher(x.desc.trim()).find()) { n = x; break; }
        if (n == null || isSelected(n) || n.w() > s.w * 0.4 || n.h() > s.h * 0.12 || s.keyboardTop < n.b) return null;
        // A menu that slid up over the button must stay usable.
        for (Node x : s.nodes)
            if (x.id.contains("bottom_sheet") && onScreen(x) && x.h() > s.h * 0.12 && x.t < n.t && x.b >= n.b) return null;
        return new int[]{n.l, n.t, n.r, n.b};
    }

    // ---------------------------------------------------------------- Instagram

    private Decision instagram() {
        // In Instagram's own code "reel" means a story and "clips" means a Reel. Yes, really.
        if (any("reel_viewer_root", "reel_viewer_media_container", "reel_viewer_header_container",
                "reel_viewer_message_composer", "story_viewer_container")) {
            if (!b("instagram_stories")) return allow("story");
            Decision d = leave("Instagram story", 0, s.h, null, null);
            d.back = true;
            return d;
        }

        Node reels = tall("clips_viewer_view_pager", "root_clips_layout", "clips_swipe_container",
                "clips_video_container", "clips_media_component", "clips_single_media_component");
        int navTop = topOf("tab_bar", "feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab");
        Node inbox = id("direct_tab");
        if (inbox == null) inbox = idStarts("action_bar_inbox");

        if (reels != null) {
            // Swiping on from a friend's reel lands on "Suggested". Nobody sent you that one, so back to the chat.
            if (b("instagram_reels") && (s.from.equals("messages") && title("suggested") || says("send to chat"))) {
                Decision d = leave("suggested reel", 0, navTop, null, null);
                d.back = true;
                return d;
            }
            if (commentsOpen()) return allow("reel comments");
            if (any("reply_bar_container", "reply_bar_edittext", "sender_username_or_fullname"))
                return b("instagram_reels") ? lock("reel from a friend", 0, navTop) : allow("reels allowed");
            if (selected("clips_tab") && b("instagram_reels")) return leave("Reels tab", 0, navTop, first(inbox, id("feed_tab")), inbox);
            int tray = trayBottom();
            if (selected("feed_tab") && tray > 0 && b("instagram_feed")) return home(tray, navTop, inbox);
            // Which switch this reel belongs to depends on where it was opened.
            String part = s.from.equals("saved") ? "instagram_saved" : s.from.equals("Explore") ? "instagram_explore" : "instagram_reels";
            return b(part) ? lock("single reel", 0, navTop) : allow("reels allowed");
        }
        if (selected("clips_tab") && b("instagram_reels")) return leave("Reels tab", 0, navTop, first(inbox, id("feed_tab")), inbox);

        if (any("direct_thread_header", "direct_thread_list", "row_thread_composer_container",
                "row_thread_composer_edittext", "message_composer_bar")) { Decision d = allow("chat"); d.media = media(); return d; }
        if (any("direct_inbox_action_bar", "inbox_refreshable_thread_list_recyclerview") || selected("direct_tab"))
            return allow("messages");
        Node back = id("action_bar_button_back");
        if (any("profile_header_container", "row_profile_header", "profile_tabs_container", "profile_header_fixed_list")) return allow("profile");
        if (any("follow_list_container", "unified_follow_list_tab_layout")) return allow("follower list");

        // One post someone sent you, or one tapped in Explore or Saved, sits on top of an endless list of more posts.
        boolean post = (back != null || s.from.equals("saved")) && any("row_feed_photo_profile_name", "row_feed_button_like",
                "row_feed_view_group_buttons", "row_feed_profile_header", "row_feed_photo_profile_imageview")
                || s.from.equals("saved") && fullWidth("media_group", "carousel_media_group", "zoomable_view_container", "carousel_video_media_group");
        if (post) {
            if (commentsOpen()) return allow("post comments");
            String part = s.from.equals("messages") ? "instagram_feed" : s.from.equals("saved") ? "instagram_saved"
                    : s.from.equals("Explore") || selected("search_tab") && !s.from.equals("profile") ? "instagram_explore" : null;
            if (part != null && b(part)) return lock("single post", bottomOf(s.h * 10 / 100, "action_bar_container"), navTop);
            return allow("posts on a profile");
        }

        // Saved is opened from your profile, so the profile button stays lit. Tell them apart by the page itself.
        if (title("saved", "all posts", "saved posts", "saved reels") || hasIdPart("saved_collection") || hasIdPart("save_collection") || hasIdPart("saved_home"))
            return allow("saved");
        if (selected("profile_tab")) return allow(back == null ? "profile" : "page under profile");

        Node box = first(id("action_bar_search_edit_text"), id("row_search_edit_text"));
        // Results for a search are a wall of reels too, even with a few accounts on top. Finding people still works.
        int tiles = wall();
        boolean results = box != null && s.keyboardTop >= s.h && tiles > 0;
        if (selected("search_tab") || results) {
            if (!b("instagram_explore")) return allow("Explore allowed");
            if (!results && (box != null && box.focused || any("row_search_user_username", "row_search_user_fullname")))
                return allow("searching");
            int top = box != null ? box.b : bottomOf(s.h * 12 / 100, "action_bar_container", "explore_action_bar");
            // Some versions put the search bar at the bottom of the screen.
            if (top > s.h / 2) return cover("Explore", s.h * 6 / 100, Math.min(navTop, box.t), inbox);
            // Accounts found by a search sit above the wall. Leave them, and keep the page from being dragged.
            if (results && any("row_search_user_username", "row_search_user_fullname") && tiles > top)
                return floor(hold(cover("Explore", tiles, navTop, inbox), top), navTop);
            return floor(cover("Explore", top, navTop, inbox), navTop);
        }

        boolean feedChrome = any("main_feed_action_bar", "title_logo");
        if (feedChrome || selected("feed_tab") && id("action_bar_button_back") == null) {
            // Stories on top, nothing below them, and the page can't be dragged.
            if (!b("instagram_feed")) return allow("home allowed");
            // No feed and no stories leaves nothing on this page.
            if (b("instagram_stories") && inbox != null) return leave("home without stories", 0, navTop, inbox, inbox);
            int tray = trayBottom();
            if (tray > 0) return home(tray, navTop, inbox);
            // Scrolled past them, or still loading: go to the top. If they never show up, messages it is.
            if (s.noStories && inbox != null) return leave("home without stories", 0, navTop, inbox, inbox);
            Decision d = cover("looking for stories", 0, navTop, inbox);
            d.toTop = id("feed_tab");
            d.rewind = bigList();
            return d;
        }
        return allow("nothing to block");
    }

    // ---------------------------------------------------------------- YouTube

    private Decision youtube() {
        // Long videos are the whole point, so a normal player always wins.
        Node video = id("watch_player");
        if (video != null && video.w() > s.w * 0.9) return allow("normal video");
        Node shorts = tall("reel_player_page_container", "reel_recycler", "reel_watch_fragment_root",
                "reel_watch_player", "shorts_player", "shorts_vertical_feed_container");
        if (shorts == null) return allow("no Shorts");
        Node home = bottomTab("Home");
        int navTop = topOf("pivot_bar", "bottom_bar_container");
        if (home != null) navTop = Math.min(navTop, home.t);
        if (s.fromChat) return lock("Short from a friend", 0, navTop);
        Decision d = leave("Shorts", 0, navTop, home, null);
        d.back = home == null;
        d.backFirst = s.canGoBack;
        return d;
    }

    // ---------------------------------------------------------------- TikTok

    private Decision tiktok() {
        Node player = tall("player_view", "simplayer_api_player_view");
        Node inbox = bottomTab("Inbox"), me = bottomTab("Profile"), home = bottomTab("Home");
        int navTop = s.h;
        for (Node n : new Node[]{inbox, me, home}) if (n != null) navTop = Math.min(navTop, n.t);
        boolean feedTab = home != null && isSelected(home);
        if (player == null && !feedTab) return allow("no video");
        if (player == null && inbox != null && isSelected(inbox)) return allow("inbox");
        if (inbox != null || me != null)
            return leave("TikTok feed", 0, navTop, first(inbox, me), inbox);
        if (hasIdPart("comment_edit") || hasIdPart("comment_input")) return allow("comments");
        // No bottom bar means one video was opened on its own: from a chat, a profile or a search.
        return lock("single TikTok", 0, s.h);
    }

    // ---------------------------------------------------------------- Facebook

    private static final Pattern TAB = Pattern.compile("^(.+?),? tab (\\d+) of (\\d+)", Pattern.CASE_INSENSITIVE);

    private Decision facebook() {
        if (s.activity.contains("StoryViewer")) {
            if (!b("facebook_stories")) return allow("story");
            Decision d = leave("Facebook story", 0, s.h, null, null);
            d.back = true;
            return d;
        }
        Node current = null, home = null;
        int tabsTop = s.h, tabsBottom = 0;
        for (Node n : s.nodes) {
            if (!onScreen(n)) continue;
            Matcher m = TAB.matcher(n.desc.trim());
            if (!m.find()) continue;
            tabsTop = Math.min(tabsTop, n.t);
            tabsBottom = Math.max(tabsBottom, n.b);
            if ("1".equals(m.group(2))) home = n;
            if (isSelected(n)) current = n;
        }
        if (current == null) {
            // Newer builds drop the "tab 1 of 6" part and say "Reels, selected" or just "Reels, 3 new".
            for (Node n : s.nodes)
                if (onScreen(n) && n.selected && (n.desc.startsWith("Reels") || n.desc.startsWith("Home"))
                        && n.h() < s.h * 0.15) {
                    current = n; tabsTop = n.t; tabsBottom = n.b;
                    if (n.desc.startsWith("Home")) home = n;
                }
        }
        if (current != null) {
            boolean navAtTop = tabsTop < s.h / 2;
            int areaTop = navAtTop ? tabsBottom : s.h * 10 / 100;
            int areaBottom = navAtTop ? s.h : tabsTop;
            String name = current.desc.toLowerCase(Locale.ROOT);
            if (current == home || name.startsWith("home")) {
                if (!b("facebook_feed")) return allow("Facebook wall");
                int tray = b("facebook_stories") ? 0 : trayBottom();
                Decision d = cover("Facebook feed", Math.max(areaTop, tray), areaBottom, null);
                if (tray > 0) hold(d, areaTop); else if (!b("facebook_stories")) d.rewind = bigList();
                return d;
            }
            if (!b("facebook")) return allow("other tab");
            if (name.startsWith("reels") || name.startsWith("video") || name.startsWith("watch"))
                return leave("Facebook Reels", areaTop, areaBottom, home, null);
            return allow("other tab");
        }
        if (b("facebook") && facebookReel()) {
            if (s.fromChat) return lock("Facebook reel from a friend", 0, s.h);
            Decision d = leave("Facebook reel", 0, s.h, null, null);
            d.back = true;
            return d;
        }
        return allow("nothing to block");
    }

    /** Facebook hides its ids, so look for the shape: a tall list > a tall button > a tall video. */
    private boolean facebookReel() {
        for (Node n : s.nodes) {
            if (n.desc.startsWith("FbShortsComposerAttachmentComponentSpec")) return true;
            if (!n.cls.endsWith("SurfaceView") && !n.cls.endsWith("TextureView") || !big(n)) continue;
            for (Node p = n.parent; p != null; p = p.parent)
                if (p.scrollable && big(p) && p.cls.contains("RecyclerView")) return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- X

    private static final String[] X_FEEDS = {"home", "explore", "search", "search and explore", "grok", "notifications", "communities", "videos", "video", "jobs", "spaces", "premium"};
    private static final String[] X_CHATS = {"messages", "direct messages", "message", "chat", "chats", "inbox"};

    /**
     * X was rebuilt without names on its parts, so this goes by what a person sees:
     * which button is lit, what the title says, and whether a video fills the screen.
     * Allowed: messages, profiles, bookmarks, and single posts opened from those.
     */
    private Decision x() {
        Node chats = xTab(X_CHATS), lit = null;
        String litPart = "";
        int navTop = s.h;
        boolean bar = chats != null;
        if (chats != null) navTop = chats.t;
        for (String f : X_FEEDS) {
            Node n = xTab(f);
            if (n == null) continue;
            bar = true; navTop = Math.min(navTop, n.t);
            if (isSelected(n)) { lit = n; litPart = xPart(f); }
        }
        // Pages opened from the side menu keep a feed button lit, so titles come first.
        if (title("bookmarks", "history", "all bookmarks")) return allow("bookmarks");
        if (title("settings", "settings and privacy", "lists", "drafts", "edit profile")) return allow("other page");
        if (says("edit profile", "set up profile") || says("following") && says("followers")) return allow("profile");
        if (s.keyboardTop < s.h) return allow("typing");
        boolean post = title("post", "tweet", "article", "thread");
        if (!post && !bar && b("x_videos") && xPlayer()) return xVideo();
        if (post) return allow("single post on X");
        // The side menu slides over whatever was open. It is the way to bookmarks, so leave it be.
        if (says("bookmarks") && says("profile")) return allow("side menu");
        if (lit != null && !b(litPart)) return allow("X page allowed");
        if (lit != null) return leave("X feed", s.h * 12 / 100, navTop, chats, chats);
        if (chats != null && isSelected(chats)) return allow("messages");
        if (!bar && s.inPlayer && b("x_videos")) return xVideo();
        return allow("nothing to block");
    }

    private static String xPart(String label) {
        if (label.equals("notifications")) return "x_notifications";
        return label.equals("explore") || label.startsWith("search") ? "x_explore" : "x_home";
    }

    private Node xTab(String... labels) {
        for (Node n : s.nodes) {
            if (!onScreen(n) || n.t < s.h * 0.82 || n.w() > s.w * 0.4 || n.w() == 0) continue;
            for (String l : labels)
                if (label(n.desc, l) || label(n.text, l)) {
                    Node c = n;
                    while (!c.clickable && c.parent != null && c.parent.w() < s.w * 0.4) c = c.parent;
                    return c;
                }
        }
        return null;
    }

    /** "Home", "Home tab", "Home, 3 new" and "Home. New items" all mean Home. "Homepage" does not. */
    private static boolean label(String v, String want) {
        String x = v.trim().toLowerCase(Locale.ROOT);
        if (!x.startsWith(want)) return false;
        String rest = x.substring(want.length());
        return rest.isEmpty() || rest.startsWith(",") || rest.startsWith(".") || rest.startsWith(" tab");
    }

    /** A page title: these exact words, near the top. */
    private boolean title(String... words) {
        for (Node n : s.nodes) {
            if (!onScreen(n) || n.b > s.h * 0.16 || n.h() > s.h * 0.08) continue;
            for (String w : words) if (n.text.trim().equalsIgnoreCase(w) || n.desc.trim().equalsIgnoreCase(w)) return true;
        }
        return false;
    }

    /** These words on a button or label anywhere, on their own or after a number ("120 Following"). */
    private boolean says(String... words) {
        for (Node n : s.nodes) {
            if (!onScreen(n) || n.h() > s.h * 0.12) continue;
            String v = (n.text.isEmpty() ? n.desc : n.text).trim().toLowerCase(Locale.ROOT);
            if (v.length() > 40) continue;
            for (String w : words) if (v.equals(w) || v.matches("[\\d.,kmb ]+ " + w)) return true;
        }
        return false;
    }

    /**
     * While X shows whose video this is, nothing gets in the way: skip, drag, hold for speed all work.
     * A different name means they swiped on, so out they go. With no name to read, the lock does the job.
     */
    private Decision xVideo() {
        Node bar = null;
        for (Node n : s.nodes) if (onScreen(n) && n.cls.endsWith("SeekBar") && n.w() > s.w * 0.5 && n.t > s.h * 0.6) bar = n;
        Node film = null;
        for (Node n : s.nodes) if (n.id.contains("ImmersiveVideo") && onScreen(n) && n.w() > s.w * 0.9 && n.h() > s.h * 0.6) film = n;   // Open foldables are short and wide.
        String name = null; boolean same = false; int names = 0;
        if (bar != null && film != null) for (Node n : s.nodes) {
            String v = n.text.trim();
            if (!onScreen(n) || n.b > bar.t || n.t < bar.t - s.h * 0.35 || !v.matches("@\\w{1,15}")) continue;
            if (v.equalsIgnoreCase(s.xOwner)) same = true;
            else if (!v.equalsIgnoreCase(name)) { name = v; names++; }
        }
        if (same || s.xOwner.isEmpty() && names == 1) { Decision d = allow("X video"); d.owner = same ? s.xOwner : name; return d; }
        if (!s.xOwner.isEmpty() && names == 1) { Decision d = leave("next X video", 0, s.h, null, null); d.back = true; return d; }
        return lock("single X video", 0, xVideoEnd());
    }

    /** The lock stops above the seek bar, so dragging it works as usual. While it is hidden the lock covers the whole video. */
    private int xVideoEnd() {
        int end = s.h;
        for (Node n : s.nodes)
            if (onScreen(n) && n.cls.endsWith("SeekBar") && n.w() > s.w * 0.3 && n.t > s.h * 0.5) end = Math.min(end, n.t - s.h * 15 / 1000);
        return end;
    }

    private boolean xPlayer() {
        if (s.activity.contains("Immersive") || s.activity.contains("MediaPlayer") || hasIdPart("ImmersiveVideo")) return true;
        for (Node n : s.nodes) {
            if (!onScreen(n)) continue;
            boolean video = n.cls.endsWith("SurfaceView") || n.cls.endsWith("TextureView") || n.cls.endsWith("PlayerView");
            if (video && n.w() > s.w * 0.9 && n.h() > s.h * 0.68) return true;
            if (n.cls.endsWith("SeekBar") && n.w() > s.w * 0.5 && n.t > s.h * 0.6) return true;
        }
        return false;
    }

    private int[] xGuard() {
        Node chats = xTab(X_CHATS);
        if (chats == null) return null;
        int[] g = null;
        List<Node> open = new ArrayList<Node>();
        for (String f : X_FEEDS) {
            Node n = xTab(f);
            if (n == null) continue;
            if (!b(xPart(f))) { open.add(n); continue; }
            if (g == null) g = new int[]{n.l, n.t, n.r, n.b};
            else { g[0] = Math.min(g[0], n.l); g[1] = Math.min(g[1], n.t); g[2] = Math.max(g[2], n.r); g[3] = Math.max(g[3], n.b); }
        }
        // One stop has to cover them all, so skip it if an allowed button sits in between.
        for (Node n : open) if (g != null && (n.l + n.r) / 2 > g[0] && (n.l + n.r) / 2 < g[2]) return null;
        boolean clear = g != null && (chats.l >= g[2] - 4 || chats.r <= g[0] + 4);
        return clear && s.keyboardTop >= s.h ? g : null;
    }

    // ---------------------------------------------------------------- phone browsers

    /** How much of a web page the rules need: 0 nothing, the address says it all. 1 just where the page sits. 2 what is on it. */
    public static int pageNeeded(Screen s) { return new Rules(s).web()[0]; }

    /** {how much of the page is needed, is it a feed, is it one video}, going by the address alone. */
    private int[] web() {
        String site = siteFor(s.url), p = split(s.url)[1];
        if (site == null) return new int[]{0, 0, 0};
        boolean feed = false, single = false, unsure = p.isEmpty();
        if (site.equals(YT)) {
            feed = p.equals("/shorts") || p.startsWith("/shorts/");
            unsure = false;   // Never guess on YouTube. Long videos must always work.
        } else if (site.equals(IG)) {
            feed = (p.equals("/reels") || p.startsWith("/reels/")) && b("instagram_reels") || p.equals("/explore") && b("instagram_explore");
            single = p.matches("(/[\\w.]+)?/reel/.+") && b("instagram_reels");
            unsure = unsure && b("instagram_feed");
        } else if (site.equals(TT)) {
            feed = p.matches("(/[a-z]{2,3}(-[A-Za-z]{2,4}){0,2})?/(foryou|following|friends|explore|live|shortdrama)") || p.matches("/[a-z]{2}(-[A-Za-z]{2})?");
            single = p.matches("/@[^/]+/(video|photo)/.+");
        } else if (site.equals(X)) {
            feed = p.matches("/(home|i/grok)(/.*)?") && b("x_home") || p.matches("/explore(/.*)?") && b("x_explore") || p.matches("/notifications(/.*)?") && b("x_notifications");
            unsure = unsure && b("x_home");
        } else {
            boolean reels = p.matches("/(reel|reels)");
            feed = reels ? b("facebook") : p.equals("/home.php") && b("facebook_feed");
            single = p.startsWith("/reel/") && b("facebook");
            unsure = unsure && b("facebook_feed");
        }
        return new int[]{unsure ? 2 : feed || single ? 1 : 0, feed ? 1 : 0, single ? 1 : 0};
    }

    private Decision browser() {
        if (siteFor(s.url) == null) return allow("other site");
        int[] w = web();
        // Some browsers show only "instagram.com". Look for feed buttons so sign-in pages are left alone.
        boolean feed = w[0] == 2 ? looksLikeFeed() : w[1] == 1, single = w[2] == 1;
        int top = s.barBottom > 0 && s.barBottom < s.h / 2 ? s.barBottom : s.h * 4 / 100, bottom = s.h * 93 / 100;
        for (Node n : s.nodes)
            if (n.cls.endsWith("WebView") && onScreen(n) && n.h() > s.h * 0.4) { top = Math.max(top, n.t); bottom = Math.min(s.h, n.b); break; }
        if (feed) { Decision d = cover("feed in a browser", top, bottom, null); d.backButton = true; return d; }
        if (single) return lock("single video in a browser", top, bottom);
        return allow("not a feed");
    }

    private boolean looksLikeFeed() {
        for (Node n : s.nodes) {
            if (n.t < s.barBottom && s.barBottom < s.h / 2) continue;
            String v = (n.desc.isEmpty() ? n.text : n.desc).trim().toLowerCase(Locale.ROOT);
            if (v.equals("reels") || v.equals("for you") || v.equals("what's happening") || v.equals("explore") || v.startsWith("story by") || v.startsWith("what's on your mind") || v.startsWith("reels,"))
                return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- finding things

    private boolean big(Node n) { return n.w() > s.w * 0.9 && n.h() > s.h * 0.72; }

    private boolean onScreen(Node n) {
        int mid = (n.t + n.b) / 2;
        boolean underShield = s.shielded && (s.shieldBottom == 0 || mid >= s.shieldTop && mid <= s.shieldBottom);
        boolean underGuard = s.guard != null && n.l >= s.guard[0] - 4 && n.r <= s.guard[2] + 4 && n.t >= s.guard[1] - 4 && n.b <= s.guard[3] + 4;
        return (n.visible || underShield || underGuard) && n.w() > 0 && n.h() > 0 && n.r > 0 && n.l < s.w && n.b > 0 && n.t < s.h;
    }

    private Node id(String name) {
        for (Node n : s.nodes) if (n.id.equals(name) && onScreen(n)) return n;
        return null;
    }

    private Node idStarts(String prefix) {
        for (Node n : s.nodes) if (n.id.startsWith(prefix) && onScreen(n)) return n;
        return null;
    }

    private boolean hasIdPart(String part) {
        for (Node n : s.nodes) if (n.id.contains(part) && onScreen(n)) return true;
        return false;
    }

    private boolean any(String... names) {
        for (String n : names) if (id(n) != null) return true;
        return false;
    }

    /** Anything as big as a shared reel or post? A chat with only words can't open one. */
    private boolean media() {
        for (Node n : s.nodes) if (onScreen(n) && n.w() >= s.w * 0.3 && n.h() >= s.h * 0.13 && n.h() <= s.h * 0.55 && !n.scrollable) return true;
        return false;
    }

    /** Move an answer from inside a small window to where that window is on the phone. */
    public static void place(Decision d, int x, int y) {
        if (x == 0 && y == 0) return;
        d.top += y; d.bottom += y; if (d.stripTop > 0) d.stripTop += y;
        if (d.floor != null) { d.floor[0] += y; d.floor[1] += y; }
        for (int[] r : new int[][]{d.hole, d.guard}) if (r != null) { r[0] += x; r[1] += y; r[2] += x; r[3] += y; }
        if (d.here != null) { d.here[0] += x; d.here[1] += x; }
    }

    /** A grid of pictures or videos, two or three side by side, whatever Instagram calls them this month. Gives its top, or 0. */
    private int wall() {
        int top = s.h;
        Set<Integer> columns = new HashSet<Integer>(), tiles = new HashSet<Integer>();
        for (Node n : s.nodes) {
            if (!onScreen(n) || n.w() < s.w * 0.28 || n.w() > s.w * 0.52 || n.h() < n.w() * 0.9 || n.h() > s.h * 0.5) continue;
            top = Math.min(top, n.t); columns.add(n.l * 20 / s.w); tiles.add(n.l * 20 / s.w * 1000 + n.t * 50 / s.h);
        }
        return columns.size() >= 2 && tiles.size() >= 3 ? top : 0;
    }

    /** A match that fills most of the screen, so thumbnails and mini players don't count. */
    private Node tall(String... names) {
        for (String name : names)
            for (Node n : s.nodes)
                if (n.id.equals(name) && onScreen(n) && n.h() > s.h * 0.5 && n.w() > s.w * 0.6
                        && n.l < s.w * 0.4 && n.r > s.w * 0.6) return n;
        return null;
    }

    private boolean isSelected(Node n) {
        if (n.selected) return true;
        for (Node c : s.nodes)
            if (c.selected && (c.parent == n || c.parent != null && c.parent.parent == n)) return true;
        return n.parent != null && n.parent.selected && n.parent.w() < s.w / 2;
    }

    private boolean selected(String name) { Node n = id(name); return n != null && isSelected(n); }

    private Node bottomTab(String label) {
        for (Node n : s.nodes) {
            if (!onScreen(n) || n.t < s.h * 0.82 || n.w() > s.w * 0.4) continue;
            if (starts(n.desc, label) || starts(n.text, label)) {
                Node c = n;
                while (!c.clickable && c.parent != null && c.parent.w() < s.w * 0.4) c = c.parent;
                return c;
            }
        }
        return null;
    }

    private static boolean starts(String v, String label) {
        return v.equals(label) || v.startsWith(label + ",") || v.startsWith(label + " tab") || v.startsWith(label + ".");
    }

    private int topOf(String... names) {
        int top = s.h;
        for (String name : names) {
            Node n = id(name);
            if (n != null && n.t > s.h * 0.6) top = Math.min(top, n.t);
        }
        return top;
    }

    private int bottomOf(int fallback, String... names) {
        for (String name : names) {
            Node n = id(name);
            if (n != null && n.b < s.h * 0.4) return n.b;
        }
        return fallback;
    }

    /** Bottom edge of the row of stories, or 0 when it is not on screen. */
    private int trayBottom() {
        for (Node n : s.nodes)
            if (onScreen(n) && (n.id.contains("reels_tray") || n.id.contains("stories_tray") || n.id.contains("story_tray"))
                    && rowish(n)) return n.b;
        // Two or more "...story" bubbles side by side also give the row away.
        for (Node a : s.nodes) {
            if (!bubble(a)) continue;
            int friends = 0, bottom = a.b;
            for (Node b : s.nodes)
                if (b != a && bubble(b) && Math.abs(b.t - a.t) < s.h * 0.03 && Math.abs(b.l - a.l) > s.w * 0.1) {
                    friends++; bottom = Math.max(bottom, b.b);
                }
            if (friends == 0) continue;
            for (Node p = a.parent; p != null; p = p.parent) if (rowish(p)) bottom = Math.max(bottom, p.b);
            return bottom;
        }
        for (Node n : s.nodes)
            if (n.scrollable && onScreen(n) && rowish(n) && n.w() > s.w * 0.85 && n.h() > s.h * 0.07) return n.b;
        return 0;
    }

    /**
     * Are comments really open? A lone reel has an "Add a comment" bar along the bottom all the time,
     * so that bar means nothing. Look for the list of comments, the panel it slides up in, or someone typing.
     */
    private boolean commentsOpen() {
        boolean bar = hasIdPart("comment_thread") || hasIdPart("comment_composer");
        if (bar && s.keyboardTop < s.h) return true;
        for (Node n : s.nodes) {
            if (!onScreen(n) || n.h() < s.h * 0.25 || n.w() < s.w * 0.8) continue;
            if (n.id.equals("sticky_header_list") || n.id.contains("comment") && !n.id.contains("clips")) return true;
            if (bar && n.id.contains("bottom_sheet") && n.t > s.h * 0.05) return true;
        }
        return false;
    }

    /** Media as wide as the screen: an opened post, not a thumbnail in a grid. */
    private boolean fullWidth(String... names) {
        for (String name : names)
            for (Node n : s.nodes) if (n.id.equals(name) && onScreen(n) && n.w() > s.w * 0.9 && n.h() > s.h * 0.15) return true;
        return false;
    }

    private Decision home(int tray, int navTop, Node inbox) {
        return floor(hold(cover("home feed", tray, navTop, inbox), topBar()), navTop);
    }

    /** Close the gap around the bottom buttons, where the feed still shows and still moves. */
    private Decision floor(Decision d, int navTop) {
        if (navTop >= s.h || s.keyboardTop < s.h) return d;
        d.floor = new int[]{navTop, s.h};
        int l = s.w, t = s.h, r = 0, b = 0;
        for (String name : new String[]{"feed_tab", "clips_tab", "direct_tab", "search_tab", "profile_tab"}) {
            Node n = id(name);
            if (n == null) continue;
            l = Math.min(l, n.l); t = Math.min(t, n.t); r = Math.max(r, n.r); b = Math.max(b, n.b);
        }
        if (r > l && (l > s.w * 0.02 || r < s.w * 0.98)) d.hole = new int[]{l, t, r, b};
        Node home = id("feed_tab");
        if (home != null) d.here = new int[]{home.l, home.r};
        return d;
    }

    private int topBar() {
        Node n = first(id("main_feed_action_bar"), id("action_bar_container"));
        return n != null && n.t > 0 && n.t < s.h * 0.2 ? n.t : s.h * 4 / 100;
    }

    /** Keep the page still when someone drags it by the stories. */
    private Decision hold(Decision d, int from) {
        if (d.top - from < s.h * 0.03) return d;
        d.stripTop = from;
        for (Node n : s.nodes)
            if (n.scrollable && onScreen(n) && rowish(n) && n.w() > s.w * 0.85 && n.h() > s.h * 0.05 && n.b <= d.top + 8) { d.row = n; break; }
        return d;
    }

    private boolean bubble(Node n) {
        return onScreen(n) && !n.id.startsWith("row_feed") && n.w() < s.w * 0.5 && n.h() > s.h * 0.04
                && n.t < s.h * 0.5 && n.desc.toLowerCase(Locale.ROOT).contains("story");
    }

    private boolean rowish(Node n) { return n.t < s.h * 0.5 && n.b < s.h * 0.62 && n.h() < s.h * 0.36; }

    private Node bigList() {
        for (Node n : s.nodes) if (n.scrollable && n.h() > s.h * 0.5 && n.w() > s.w * 0.9 && !n.cls.contains("ViewPager")) return n;
        return null;
    }

    private static Node first(Node... ns) { for (Node n : ns) if (n != null) return n; return null; }

    private static Decision allow(String why) { Decision d = new Decision(); d.why = why; return d; }

    private static Decision make(Kind k, String why, int top, int bottom) {
        Decision d = new Decision(); d.kind = k; d.why = why; d.top = top; d.bottom = bottom; return d;
    }

    private static Decision lock(String why, int top, int bottom) { return make(Kind.LOCK, why, top, bottom); }

    private static Decision cover(String why, int top, int bottom, Node messages) {
        Decision d = make(Kind.COVER, why, top, bottom); d.messages = messages; return d;
    }

    private static Decision leave(String why, int top, int bottom, Node jump, Node messages) {
        Decision d = cover(why, top, bottom, messages); d.jump = jump; return d;
    }
}
