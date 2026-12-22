package ph.tamana.app;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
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
        web = new WebView(this);
        web.setBackgroundColor(getResources().getColor(R.color.paper));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "App");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override protected void onResume() { super.onResume(); web.evaluateJavascript("window.refresh&&refresh()", null); }
    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }
    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }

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
            for (String a : new String[]{Rules.IG, Rules.TT, Rules.YT, Rules.FB, Store.WALL, Rules.X, Rules.WEB}) { apps.put(a, store.on(a)); left.put(a, store.left(a)); }
            return new JSONObject().put("enabled", enabled()).put("running", GuardService.live != null).put("apps", apps).put("left", left).put("checks", store.checks()).put("busy", store.busyMs())
                    .put("note", store.note()).put("week", store.week()).put("report", store.report().length() > 0).put("error", store.error().length() > 0)
                    .put("android", Build.VERSION.SDK_INT).put("samsung", "samsung".equalsIgnoreCase(Build.MANUFACTURER)).toString();
        }
        @JavascriptInterface public void setApp(String app, boolean on) { store.setOn(app, on); }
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
