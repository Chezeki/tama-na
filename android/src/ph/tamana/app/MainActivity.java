package ph.tamana.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import org.json.JSONObject;

/** One screen, drawn by assets/index.html. The app has no internet permission, so it can only load itself. */
public final class MainActivity extends Activity {
    private WebView web;
    private Store store;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        try { web = new WebView(this); }
        catch (RuntimeException e) {   // Android draws web pages with an app of its own, and that one can be off or in the middle of an update.
            android.widget.TextView t = new android.widget.TextView(this); t.setPadding(60, 160, 60, 60); t.setTextSize(18);
            t.setText("Android System WebView is off or being updated, so this page can't be shown right now. Try again in a minute. What you blocked stays blocked.");
            setContentView(t); return;
        }
        web.setBackgroundColor(getResources().getColor(R.color.paper));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "App");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html" + ("check".equals(getIntent().getStringExtra("page")) ? "#check" : ""));
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (web != null && "check".equals(i.getStringExtra("page"))) web.evaluateJavascript("location.hash='check'", null);
    }

    /** Version, health and whether it is installed, for each app. */
    private JSONObject health() throws Exception {
        JSONObject out = new JSONObject();
        String[][] apps = {{Rules.IG, "com.instagram.android"}, {Rules.TT, "com.ss.android.ugc.trill", "com.zhiliaoapp.musically"},
                {Rules.YT, "com.google.android.youtube"}, {Rules.FB, "com.facebook.katana"}, {Rules.X, "com.twitter.android"}};
        for (String[] a : apps)
            for (int i = 1; i < a.length; i++) {
                String v;
                try { v = getPackageManager().getPackageInfo(a[i], 0).versionName; } catch (Exception e) { continue; }
                String h = store.health(a[0]);
                if (!String.valueOf(v).equals(store.version(a[0]))) h = store.version(a[0]).isEmpty() ? "" : "new";
                out.put(a[0], new JSONObject().put("version", v).put("state", h));
                break;
            }
        return out;
    }

    @Override protected void onResume() { super.onResume(); if (web != null) web.evaluateJavascript("window.refresh&&refresh()", null); }
    @Override public void onBackPressed() { if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override protected void onDestroy() { if (web != null) web.destroy(); super.onDestroy(); }

    private boolean enabled() {
        String on = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (on == null) return false;
        ComponentName me = new ComponentName(this, GuardService.class);
        for (String p : on.split(":")) if (me.equals(ComponentName.unflattenFromString(p))) return true;
        return false;
    }

    private void go(Intent i) { try { startActivity(i); } catch (RuntimeException e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); } }

    private final class Bridge {
        @JavascriptInterface public String state() throws Exception {
            JSONObject apps = new JSONObject(), left = new JSONObject();
            for (String app : new String[]{Rules.IG, Rules.FB, Rules.X, Rules.TT, Rules.YT, Rules.WEB})
                for (String a : Rules.parts(app)) { apps.put(a, store.on(a)); left.put(a, store.left(a)); }
            return new JSONObject().put("enabled", enabled()).put("running", GuardService.live != null).put("apps", apps).put("left", left).put("scroll", store.scroll()).put("health", health()).put("checks", store.checks()).put("busy", store.busyMs())
                    .put("note", store.note()).put("week", store.week()).put("report", store.report().length() > 0).put("error", store.error().length() > 0)
                    .put("android", Build.VERSION.SDK_INT).put("samsung", "samsung".equalsIgnoreCase(Build.MANUFACTURER)).toString();
        }
        @JavascriptInterface public void setApp(String app, boolean on) { store.setOn(app, on); }
        @JavascriptInterface public void scrollMode(String mode, int at) { store.scrollMode(mode, at); tell(); }
        @JavascriptInterface public void scrollStart(boolean go) { store.scrollStart(go); tell(); }
        @JavascriptInterface public String redeem(String code) { String out = store.redeem(code); tell(); return out; }
        private void tell() { GuardService g = GuardService.live; if (g != null) g.recheck(); }
        @JavascriptInterface public void pair() { store.pair(); }
        @JavascriptInterface public void buzz() { web.post(new Runnable() { @Override public void run() { web.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); } }); }
        @JavascriptInterface public void setNote(String n) { store.setNote(n); }
        @JavascriptInterface public void openAccessibility() { go(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        @JavascriptInterface public void openAppInfo() { go(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
        @JavascriptInterface public boolean startReport() { GuardService g = GuardService.live; if (g == null) return false; g.armGrab(); return true; }
        @JavascriptInterface public void shareReport() {
            go(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Tama Na screen report")
                    .putExtra(Intent.EXTRA_TEXT, store.report().length() > 0 ? store.report() : "TAMA NA ERROR\nphone " + Build.MODEL + " android " + Build.VERSION.SDK_INT + "\n" + store.error()), "Share the report"));
        }
    }
}
