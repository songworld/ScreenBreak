package family.screenbreak;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/** No event subscriptions. The optional standby action is invoked only on the fifth failure. */
public final class TimerStart extends AccessibilityService {
    private static TimerStart connected;

    static boolean available() {
        return android.os.Build.VERSION.SDK_INT >= 28 && connected != null;
    }

    static boolean requestStandby() {
        if (!available()) return false;
        try {
            return connected.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        } catch (RuntimeException e) {
            android.util.Log.w(Monitor.TAG, "TV declined standby", e);
            return false;
        }
    }

    @Override public void onDestroy() {
        if (connected == this) connected = null;
        super.onDestroy();
    }

    @Override public boolean onUnbind(android.content.Intent intent) {
        if (connected == this) connected = null;
        return super.onUnbind(intent);
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        connected = this;
        Monitor.sync(this, true);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {}
    @Override public void onInterrupt() {}
}
