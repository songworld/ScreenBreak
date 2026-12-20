package family.screenbreak;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;

import static family.screenbreak.ViewingRule.*;

/** Uptime measures viewing. Local civil time defines the budget day and breaks. */
final class Session {
    static final long MINUTE = 60000;
    private final EnumMap<ViewingRule,Integer> rules = new EnumMap<>(ViewingRule.class);
    int boot = -1;
    boolean enabled = true;
    boolean locked;
    boolean standbyLock;
    long day = Long.MIN_VALUE;
    long dailyUsed, used;
    long since = -1;
    long restAt = -1;

    Session() {
        for (ViewingRule rule : ViewingRule.values()) rules.put(rule, rule.initial);
    }

    int get(ViewingRule rule) { return rules.get(rule); }

    void set(ViewingRule rule, int value) {
        rules.put(rule, rule.adjust(value, 0));
    }

    private long boundary(long epochDay, ZoneId zone) {
        return LocalDate.ofEpochDay(epochDay).atTime(get(RESET)/60, get(RESET)%60)
            .atZone(zone).toInstant().toEpochMilli();
    }

    long budgetDay(long wall, ZoneId zone) {
        long date = Instant.ofEpochMilli(wall).atZone(zone).toLocalDate().toEpochDay();
        return wall < boundary(date, zone) ? date - 1 : date;
    }

    boolean weekend() {
        return day != Long.MIN_VALUE && LocalDate.ofEpochDay(day).getDayOfWeek().getValue() >= 6;
    }

    private long active(long now) {
        return since < 0 ? 0 : Math.max(0, now - since);
    }

    private long dailyBudget() {
        return get(weekend() ? WEEKEND : WEEKDAY) * MINUTE;
    }

    long dailyLeft(long now) {
        return Math.max(0, dailyBudget() - dailyUsed - active(now));
    }

    long remaining(long now) {
        if (locked) return 0;
        return Math.max(0, Math.min(dailyLeft(now), get(ROUND)*MINUTE - used - active(now)));
    }

    long restLeft(long wall) {
        return restAt < 0 ? 0 : Math.max(0, get(REST)*MINUTE - Math.max(0, wall - restAt));
    }

    long untilReset(long wall, ZoneId zone) {
        return Math.max(1, boundary(budgetDay(wall, zone) + 1, zone) - wall);
    }

    boolean limited(long now, long wall) {
        return enabled && (dailyLeft(now) == 0 || restLeft(wall) > 0);
    }

    private void charge(long elapsed, long wall) {
        long available = Math.min(dailyBudget() - dailyUsed, get(ROUND)*MINUTE - used);
        long amount = Math.max(0, Math.min(available, elapsed));
        dailyUsed += amount;
        used += amount;
        if (amount > 0 && amount == available) startRest(wall);
    }

    private void startRest(long wall) {
        used = 0;
        restAt = wall;
    }

    void reconcile(int currentBoot, long now, long wall, ZoneId zone, boolean awake) {
        boolean running = currentBoot == boot && since >= 0;
        long elapsed = running ? active(now) : 0;
        since = -1;
        boot = currentBoot;
        long current = budgetDay(wall, zone);
        if (day == Long.MIN_VALUE) day = current;
        if (current > day) {
            // A late callback can span the reset. Only split actual running time.
            long cut = boundary(current, zone);
            long after = Math.min(elapsed, Math.max(0, wall - cut));
            if (elapsed > after) charge(elapsed - after, cut);
            // A paused, unfinished round should not reduce tomorrow's first round.
            if (!running) used = 0;
            day = current;
            dailyUsed = 0;
            elapsed = after;
        }
        if (elapsed > 0 && restAt < 0) charge(elapsed, wall);
        if (restAt >= 0 && restLeft(wall) == 0) restAt = -1;
        if (enabled && restAt < 0 && used >= get(ROUND)*MINUTE) startRest(wall);
        locked = standbyLock || limited(now, wall);
        if (enabled && awake && !locked) since = now;
    }

    // Commit under the old rules before editing. A setting change never refunds usage.
    void change(ViewingRule rule, int value, long wall, ZoneId zone) {
        set(rule, value);
        if (rule == RESET) day = budgetDay(wall, zone);
    }

    long delay(long now, long wall, ZoneId zone) {
        long delay = untilReset(wall, zone);
        if (!locked) delay = Math.min(delay, Math.min(remaining(now), ViewingClock.CHECKPOINT_MS));
        else if (restLeft(wall) > 0) delay = Math.min(delay, restLeft(wall));
        return Math.max(1, delay);
    }
}
