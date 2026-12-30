package ph.tamana.bench;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.view.accessibility.AccessibilityEvent;

/** Switched on for a moment, this splits the screen with the app in front and then switches itself off. Android 9 to 11 offer no other way to a script. */
public class Splitter extends AccessibilityService {
    @Override protected void onServiceConnected() {
        new Handler().postDelayed(new Runnable() { @Override public void run() {
            Fake.log("SPLIT " + performGlobalAction(7));   // GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            new Handler().postDelayed(new Runnable() { @Override public void run() { try { AccessibilityService.class.getMethod("disableSelf").invoke(Splitter.this); } catch (Exception e) { Fake.log("SPLIT " + e); } } }, 800);
        } }, 600);
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }
}
