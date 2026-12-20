package family.screenbreak;

import android.app.*;
import android.content.*;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.*;
import android.util.Log;
import android.view.*;
import java.time.ZoneId;

public final class Monitor extends Service {
    static final String TAG = "ScreenBreak";
    private static final String CHANNEL = "screen_time";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = () -> refresh(new State(this).awake());
    private Panel overlay;
    private WindowManager windows;
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(action) || Intent.ACTION_SHUTDOWN.equals(action)) {
                BootReceiver.cancelWake();
                refresh(false);
            } else if (Intent.ACTION_SCREEN_ON.equals(action)) {
                refresh(true);
                BootReceiver.onWake(context);
            } else {
                check.run();
            }
        }
    };

    static void sync(Context context) {
        sync(context, false);
    }

    static void sync(Context context, boolean systemRebind) {
        Intent service = new Intent(context, Monitor.class);
        State state = new State(context);
        if (state.ready()) {
            // STR may stop the process and send both wake broadcasts before
            // Android reconnects the timer. Inspect the saved clocks before
            // the first refresh replaces them, even during a locked break.
            if (systemRebind && state.awake() && state.recentResume()) {
                Log.i(TAG, "Timer reconnected after suspend");
                BootReceiver.onWake(context);
            }
            context.startForegroundService(service);
        } else {
            context.stopService(service);
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        windows = getSystemService(WindowManager.class);
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL, "观看计时", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.moon).setContentTitle("小憩时光")
            .setContentText("观看时间监测已开启").setOngoing(true).setContentIntent(open).build());
        IntentFilter events = new IntentFilter(Intent.ACTION_SCREEN_ON);
        events.addAction(Intent.ACTION_SCREEN_OFF);
        events.addAction(Intent.ACTION_SHUTDOWN);
        events.addAction(Intent.ACTION_TIME_CHANGED);
        events.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        events.addAction(Intent.ACTION_DATE_CHANGED);
        registerReceiver(screen, events);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        check.run();
        return START_STICKY;
    }

    private void refresh(boolean awake) {
        handler.removeCallbacks(check);
        State state = new State(this);
        if (!state.ready()) {
            stopSelf();
            return;
        }
        state.update(awake);
        if (awake) {
            long delay = state.timer.delay(SystemClock.uptimeMillis(),
                System.currentTimeMillis(), ZoneId.systemDefault());
            if (state.timer.locked && state.canSetDebugging()) {
                delay = Math.min(delay, ViewingClock.LOCKED_CHECKPOINT_MS);
            }
            handler.postDelayed(check, delay);
        }
        if (!awake || !state.timer.locked) {
            removeOverlay();
        } else if (overlay == null) {
            showOverlay();
        }
    }

    private void showOverlay() {
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.OPAQUE);
        params.setTitle("ScreenBreak");
        Panel panel = new Panel(this, () -> {
            State fresh = new State(this);
            fresh.releaseStandby();
            Log.i(TAG, "Parent unlocked");
            if (fresh.ready()) check.run();
            else { removeOverlay(); stopSelf(); }
        });
        try {
            windows.addView(panel, params);
            overlay = panel;
            panel.requestFocus();
        } catch (WindowManager.BadTokenException | SecurityException e) {
            Log.e(TAG, "Overlay unavailable", e);
            handler.removeCallbacks(check);
            handler.postDelayed(check, 5000);
            return;
        }
        Log.i(TAG, "Break started");
        pausePlayer();
    }

    private void pausePlayer() {
        try {
            AudioManager audio = getSystemService(AudioManager.class);
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE));
            audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE));
        } catch (RuntimeException e) {
            Log.w(TAG, "Player did not accept pause", e);
        }
    }

    private void removeOverlay() {
        if (overlay != null) {
            windows.removeViewImmediate(overlay);
            overlay = null;
        }
    }

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        unregisterReceiver(screen);
        removeOverlay();
        super.onDestroy();
    }

    @Override protected void dump(java.io.FileDescriptor fd, java.io.PrintWriter out, String[] args) {
        State state = new State(this);
        Session session = state.timer;
        out.println("enabled=" + session.enabled + " minutes=" + session.get(ViewingRule.ROUND)
            + " locked=" + session.locked + " overlay=" + (overlay != null)
            + " counting=" + (session.since >= 0) + " boot=" + session.boot
            + " theme=" + (state.hacker() ? "hacker" : "classic")
            + " wakeTimer=" + WakeTimer.isConnected()
            + " standby=" + state.standby() + " standbyAvailable=" + TimerStart.available()
            + " weekday=" + session.get(ViewingRule.WEEKDAY) + " weekend=" + session.get(ViewingRule.WEEKEND)
            + " rest=" + session.get(ViewingRule.REST) + " reset=" + ViewingRule.RESET.format(session.get(ViewingRule.RESET))
            + " dailyLeftMs=" + session.dailyLeft(SystemClock.uptimeMillis())
            + " restLeftMs=" + session.restLeft(System.currentTimeMillis())
            + " remainingMs=" + session.remaining(SystemClock.uptimeMillis()));
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
