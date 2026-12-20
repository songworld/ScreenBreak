package family.screenbreak;

/** The uptime clock stops during suspend, unlike elapsedRealtime. */
final class ViewingClock {
    static final long CHECKPOINT_MS = 15000;
    static final long LOCKED_CHECKPOINT_MS = 30000;

    // A 1.4 timestamp is in elapsedRealtime. Carry at most one unsaved
    // interval across the upgrade, never the entire time since power-off.
    static long migrate(long since, long elapsed, long uptime) {
        if (since < 0 || since > elapsed) return -1;
        return Math.max(0, uptime - Math.min(CHECKPOINT_MS, elapsed - since));
    }

    // When SCREEN_OFF was lost, a long gap between checkpoints across
    // suspend must not be replayed as viewing time on the next start.
    static boolean missedSleep(long since, long uptime, long savedElapsed, long elapsed) {
        if (since < 0 || since > uptime || savedElapsed < 0 || elapsed < savedElapsed) return false;
        return elapsed - savedElapsed - (uptime - since) > 1000;
    }

    // A service rebind alone says nothing about power. Require a suspend
    // between two samples on this boot, with little awake time in between.
    static boolean recentResume(int savedBoot, int boot, long savedUptime, long uptime,
                                long savedElapsed, long elapsed) {
        return boot >= 0 && boot == savedBoot
            && missedSleep(savedUptime, uptime, savedElapsed, elapsed)
            && uptime - savedUptime <= 2 * LOCKED_CHECKPOINT_MS;
    }
}
