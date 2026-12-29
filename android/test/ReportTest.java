import ph.tamana.app.*;
import ph.tamana.app.Rules.*;
import java.util.*;
import java.util.regex.*;

/** A report has to help fix a missed feed in any language, and must never carry a name, a caption or a message. */
public class ReportTest {
    static int bad, n;
    static void check(String name, boolean ok) { n++; if (!ok) { bad++; System.out.println("WRONG " + name); } }
    static Screen s;
    static Node add(String text, String desc, int l, int t, int r, int b) { Node x = new Node(); x.cls = "android.view.View"; x.text = text; x.desc = desc; x.l = l; x.t = t; x.r = r; x.b = b; s.nodes.add(x); return x; }
    static void bar(String app, int lit, int top, String... names) {
        s = new Screen(); s.app = app; s.w = 1440; s.h = 3120; s.keyboardTop = 3120; int w = 1440 / names.length;
        for (int i = 0; i < names.length; i++) { Node x = add("", names[i], i * w, top, i * w + w, top + 160); x.clickable = true; x.selected = i == lit; }
    }
    static void has(String name, String... want) { String o = ScreenMap.write(s); for (String w : want) { check(name + ": " + w, o.contains(w)); if (!o.contains(w)) System.out.println(o); } }

    /** Every word a report may use for a label. Anything else inside the brackets is a leak. */
    static final Set<String> OURS = new HashSet<>(Arrays.asList(("chars means or home reels video watch shorts story stories inbox messages profile explore search friends following for you like comment share shop menu selected "
            + "bookmarks history notifications grok communities post pause play mute unmute edit followers settings chat back suggested send a feed tab of").split(" ")));
    static final Pattern LABEL = Pattern.compile("(?:desc|text|\\]|lit) ?\\((\\d+ chars[^)]*)\\)");
    static void clean(String name, String... personal) {
        String o = ScreenMap.write(s);
        for (String p : personal) for (String w : p.split("[^\\p{L}\\p{N}\\p{M}]+"))
            if (w.length() > 2 && !OURS.contains(w.toLowerCase(Locale.ROOT))) check(name + " leaked \"" + w + "\"", !Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(w) + "(?![\\p{L}\\p{N}])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(o).find());
        check(name + " has foreign letters in it", o.matches("\\p{ASCII}*"));
        Matcher m = LABEL.matcher(o); int seen = 0;
        while (m.find()) { seen++; for (String w : m.group(1).split("[^A-Za-z]+")) if (!w.isEmpty()) check(name + " used the word " + w, OURS.contains(w)); }
        check(name + " still lists the labels", seen > 0);
    }

    public static void main(String[] a) {
        bar("x", 0, 2830, "Inicio", "Explorar", "Grok", "Notificaciones", "Mensajes");
        has("Spanish X", "bottom buttons: 5", "1 [0,2830,288,2990] lit (6 chars: means home)", "X messages button: [1152,2830,1440,2990] (8 chars: means messages or inbox)", "X feed button, x_explore: [288,2830,576,2990] (8 chars: means explore)", "X buttons read by place: true");
        bar("x", 1, 2830, "الرسائل", "الإشعارات", "Grok", "استكشف", "الرئيسية");
        has("Arabic X", "lit (9 chars: means notifications)", "(7 chars: means messages)", "(8 chars: means home)");
        bar("tiktok", 0, 2830, "ホーム", "友達", "+", "メッセージ", "プロフィール");
        has("Japanese TikTok", "TikTok home: [0,2830,288,2990] lit (3 chars: means home)", "TikTok inbox: [864,2830,1152,2990] (5 chars: means messages or inbox)", "TikTok profile: [1152,2830,1440,2990] (6 chars: means profile)");
        bar("facebook", 1, 300, "Accueil, onglet 1 sur 6", "Vidéo, onglet 2 sur 6", "Amis, onglet 3 sur 6", "Marketplace, onglet 4 sur 6", "Notifications, onglet 5 sur 6", "Menu, onglet 6 sur 6");
        has("French Facebook", "Facebook numbered button, the first: [0,300,240,460] (23 chars: means home)", "[240,300,480,460] lit (21 chars: means video)");
        bar("x", 2, 2830, "Zumba", "Krelo", "Grok", "Vontik", "Praxu");
        has("a language nobody knows", "bottom buttons: 5", "3 [576,2830,864,2990] lit (4 chars: grok)", "4 [864,2830,1152,2990] (6 chars)", "X messages button: [1152,2830,1440,2990] (5 chars)");
        bar("tiktok", 0, 2830, "Home", "Friends", "Create", "Inbox", "Profile");
        has("English stays the same", "(4 chars: home)", "(7 chars: friends)", "(6 chars)\n", "(5 chars: inbox)", "(7 chars: profile)");
        bar("facebook", 0, 300, "Home, tab 1 of 6", "Reels, tab 2 of 6", "Friends, tab 3 of 6", "Marketplace, tab 4 of 6", "Notifications, tab 5 of 6", "Menu, tab 6 of 6");
        has("English Facebook", "(16 chars: home tab 1 of 6)", "(17 chars: reels tab 2 of 6)");
        s = new Screen(); s.app = "x"; s.w = 1440; s.h = 3120; has("an empty screen", "bottom buttons: no clear row", "X messages button: not found");

        // Made-up people. Their words go everywhere a label can be, the main buttons included.
        String[] personal = {"Maria Santos", "Kumusta ka na, Jericho?", "Inicio, Lourdes Villanueva", "Perfil de Catalina", "Mensajes. Te quiero Benjamin", "0917 555 0134", "Historia de Guadalupe, 3 de 9, no vista",
                "Video ni Esperanza kahapon", "Reel de Fernando", "@catalina.reyes", "تعالي يا ياسمين الليلة", "恵子さんのストーリー", "Приватное сообщение от Наташи", "मुझे प्रिया ने बताया", "Password: hunter2secret", "ana.cruz@example.com", "Post, Rosalinda",
                "Nos vemos en casa de Ignacio a las ocho, trae el dinero y no se lo digas a Mercedes", "Buổi tối gặp Phương nhé", "Code 482913", "Nachrichten, Friedrich", "Following\nWilhelmina", "Mitteilungen von Adelheid"};
        for (String app : new String[]{"instagram", "tiktok", "youtube", "facebook", "x", "browser"}) for (int i = 0; i < personal.length; i++) {
            String[] five = new String[5]; for (int k = 0; k < 5; k++) five[k] = personal[(i + k) % personal.length];
            bar(app, i % 5, i % 2 == 0 ? 2830 : 300, five); clean(app + " buttons with \"" + personal[i] + "\"", personal);
            bar(app, 0, 2830, "Inicio", "Explorar", "Grok", "Notificaciones", "Mensajes");
            add("", "", 0, 120, 160, 280).clickable = true; add(personal[i], "", 200, 150, 700, 230);
            Node list = add("", "", 0, 300, 1440, 2800); list.scrollable = true;
            for (int k = 0; k < personal.length; k++) { Node x = add(personal[k], personal[(k + i) % personal.length], 40, 320 + k * 100, 1300, 400 + k * 100); x.parent = list; x.cls = k % 3 == 0 ? "android.widget.EditText" : x.cls; }
            clean(app + " page with \"" + personal[i] + "\"", personal);
        }
        System.out.println(n - bad + "/" + n + " report checks passed"); if (bad > 0) System.exit(1);
    }
}
