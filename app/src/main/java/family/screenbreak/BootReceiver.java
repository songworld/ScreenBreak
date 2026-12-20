package family.screenbreak;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;
import android.widget.Toast;

public final class BootReceiver extends BroadcastReceiver {
    private static final String STR_WAKE = "mitv.action.STR_BOOT_COMPLETED";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Runnable pendingWake;

    @Override public void onReceive(Context context, Intent intent) {
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction());
        boolean wake = STR_WAKE.equals(intent.getAction());
        if (boot || wake || Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) {
            Monitor.sync(context);
        }
        if (wake) onWake(context);
        if (!boot) return;
        PendingResult result = goAsync();
        Context app = context.getApplicationContext();
        MAIN.postDelayed(() -> {
            try {
                checkDebugging(app, true);
            } finally {
                result.finish();
            }
        }, 5000);
    }

    // Xiaomi sends both SCREEN_ON and STR_BOOT_COMPLETED, then finishes
    // restoring its power settings several seconds later. Coalesce the two
    // events without holding a BroadcastReceiver past its timeout.
    static void onWake(Context context) {
        cancelWake();
        Context app = context.getApplicationContext();
        pendingWake = () -> {
            pendingWake = null;
            checkDebugging(app, false);
        };
        MAIN.postDelayed(pendingWake, 15000);
    }

    static void cancelWake() {
        if (pendingWake != null) MAIN.removeCallbacks(pendingWake);
        pendingWake = null;
    }

    // Require a power broadcast or a suspend confirmed by the system clocks.
    // Recheck the administrator's grant at execution time.
    private static void checkDebugging(Context app, boolean boot) {
        State current = new State(app);
        if (!current.canSetDebugging() || !current.configured() || (!boot && !current.awake())) return;
        try {
            String source = boot ? "boot" : "wake";
            if (Settings.Global.getInt(app.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1) {
                Log.i(Monitor.TAG, "ADB already enabled at " + source);
                return;
            }
            boolean ok = Settings.Global.putInt(app.getContentResolver(), Settings.Global.ADB_ENABLED, 1);
            Log.i(Monitor.TAG, "ADB setting at " + source + ": " + ok);
            Toast.makeText(app, ok ? "小憩时光已恢复 ADB 调试" : "未能恢复 ADB 调试", Toast.LENGTH_LONG).show();
        } catch (SecurityException e) {
            Log.w(Monitor.TAG, "System denied debug setting", e);
        }
    }
}
