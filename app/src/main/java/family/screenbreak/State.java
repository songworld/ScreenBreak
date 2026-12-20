package family.screenbreak;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Base64;

import java.time.ZoneId;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class State {
    private final Context context;
    private final SharedPreferences prefs;
    final Session timer = new Session();
    private final int boot;

    State(Context context) {
        this.context = context;
        prefs = context.getSharedPreferences("family", Context.MODE_PRIVATE);
        boot = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        boolean legacy = !prefs.contains("budgetDay");
        for (ViewingRule rule : ViewingRule.values()) {
            int value = prefs.getInt(rule.key, rule.initial);
            if (legacy && rule == ViewingRule.ROUND && value == 1) value = rule.initial;
            timer.set(rule, value);
        }
        timer.enabled = prefs.getBoolean("enabled", true);
        timer.standbyLock = standbyLocked();
        timer.locked = timer.standbyLock;
        // Older builds have no daily ledger or timestamp for an existing break.
        if (!legacy) {
            timer.day = prefs.getLong("budgetDay", Long.MIN_VALUE);
            timer.dailyUsed = prefs.getLong("dailyUsed", 0);
            timer.restAt = prefs.getLong("restAt", -1);
            timer.locked = timer.standbyLock || prefs.getBoolean("locked", false);
            timer.used = prefs.getLong("used", 0);
            timer.boot = prefs.getInt("boot", -1);
            long elapsed = SystemClock.elapsedRealtime();
            long uptime = SystemClock.uptimeMillis();
            if (timer.boot == boot) {
                timer.since = prefs.contains("sinceUptime") ? prefs.getLong("sinceUptime", -1)
                    : ViewingClock.migrate(prefs.getLong("since", -1), elapsed, uptime);
                if (ViewingClock.missedSleep(timer.since, uptime, prefs.getLong("sampleElapsed", -1), elapsed)) {
                    timer.since = -1;
                }
            }
        }
    }

    boolean awake() {
        return context.getSystemService(PowerManager.class).isInteractive();
    }

    boolean recentResume() {
        return ViewingClock.recentResume(timer.boot, boot,
            prefs.getLong("sampleUptime", -1), SystemClock.uptimeMillis(),
            prefs.getLong("sampleElapsed", -1), SystemClock.elapsedRealtime());
    }

    void update(boolean screenOn) {
        timer.reconcile(boot, SystemClock.uptimeMillis(), System.currentTimeMillis(),
            ZoneId.systemDefault(), screenOn);
        persist();
    }

    void toggleMonitoring() {
        boolean screenOn = awake();
        timer.reconcile(boot, SystemClock.uptimeMillis(), System.currentTimeMillis(),
            ZoneId.systemDefault(), screenOn);
        timer.enabled = !timer.enabled;
        update(screenOn);
        Monitor.sync(context);
    }

    void editRule(ViewingRule rule, int value) {
        long now = SystemClock.uptimeMillis();
        long wall = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        boolean screenOn = awake();
        timer.reconcile(boot, now, wall, zone, screenOn);
        timer.change(rule, value, wall, zone);
        timer.reconcile(boot, now, wall, zone, screenOn);
        persist();
        Monitor.sync(context);
    }

    void releaseStandby() {
        timer.standbyLock = false;
        update(awake());
    }

    private void persist() {
        SharedPreferences.Editor editor = prefs.edit();
        for (ViewingRule rule : ViewingRule.values()) editor.putInt(rule.key, timer.get(rule));
        editor.putBoolean("enabled", timer.enabled).putBoolean("standbyLock", timer.standbyLock)
            .putLong("budgetDay", timer.day).putLong("dailyUsed", timer.dailyUsed)
            .putLong("restAt", timer.restAt).putInt("boot", timer.boot).putBoolean("locked", timer.locked)
            .putLong("used", timer.used).putLong("sinceUptime", timer.since)
            .putLong("sampleUptime", SystemClock.uptimeMillis())
            .putLong("sampleElapsed", SystemClock.elapsedRealtime()).remove("since").apply();
    }

    boolean canSetDebugging() {
        return context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")
            == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    boolean configured() {
        return prefs.contains("hash");
    }

    boolean ready() {
        return configured() && (timer.enabled || standbyLocked())
            && Settings.canDrawOverlays(context);
    }

    boolean hacker() {
        return prefs.getBoolean("hacker", false);
    }

    void setHacker(boolean value) {
        prefs.edit().putBoolean("hacker", value).apply();
    }

    boolean standbyLocked() {
        return prefs.getBoolean("standbyLock", false);
    }

    boolean standby() {
        return prefs.getBoolean("standby", false);
    }

    void setStandby(boolean value) {
        prefs.edit().putBoolean("standby", value).apply();
    }

    int errors() {
        return prefs.getInt("errors", 0);
    }

    private static byte[] derive(String pin, byte[] salt) {
        try {
            PBEKeySpec key = new PBEKeySpec(pin.toCharArray(), salt, 60000, 256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(key).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    void setPin(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        prefs.edit().putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString("hash", Base64.encodeToString(derive(pin, salt), Base64.NO_WRAP))
            .remove("errors").remove("until").apply();
    }

    long waitSeconds() {
        if (prefs.getInt("errorBoot", -1) != boot) return 0;
        return Math.max(0, (prefs.getLong("until", 0) - SystemClock.elapsedRealtime() + 999) / 1000);
    }

    PinAttempts.Result verify(String pin) {
        if (waitSeconds() > 0 || !configured()) return PinAttempts.Result.COOLDOWN;
        byte[] salt = Base64.decode(prefs.getString("salt", ""), Base64.NO_WRAP);
        boolean ok = MessageDigest.isEqual(derive(pin, salt),
            Base64.decode(prefs.getString("hash", ""), Base64.NO_WRAP));
        PinAttempts.Result result = PinAttempts.evaluate(ok, errors(), standby(), false);
        boolean threshold = result == PinAttempts.Result.STANDBY || result == PinAttempts.Result.COOLDOWN;
        SharedPreferences.Editor edit = prefs.edit()
            .putInt("errors", result == PinAttempts.Result.REJECTED ? errors() + 1 : 0)
            .putInt("errorBoot", boot)
            .putLong("until", threshold ? SystemClock.elapsedRealtime() + PinAttempts.COOLDOWN_MS : 0);
        if (result == PinAttempts.Result.STANDBY) {
            // Save the lock before asking the TV to sleep, including on a settings sign-in failure.
            timer.standbyLock = true;
            update(awake());
            edit.commit();
        } else edit.apply();
        return result;
    }
}
