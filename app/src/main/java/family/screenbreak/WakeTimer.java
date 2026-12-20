package family.screenbreak;

import android.service.notification.NotificationListenerService;
import android.util.Log;

/**
 * Optional TV service. Use only Android's connection callback to check the
 * visible timer. No notification callbacks, queries, storage or cancellation.
 */
public final class WakeTimer extends NotificationListenerService {
    private static boolean connected;

    static boolean isConnected() { return connected; }

    @Override public void onListenerConnected() {
        super.onListenerConnected();
        connected = true;
        Log.i(Monitor.TAG, "Wake timer connected");
        Monitor.sync(this, true);
    }

    @Override public void onListenerDisconnected() {
        connected = false;
        super.onListenerDisconnected();
    }

    @Override public void onDestroy() {
        connected = false;
        super.onDestroy();
    }
}
