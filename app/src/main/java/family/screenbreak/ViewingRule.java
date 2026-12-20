package family.screenbreak;

import java.util.Locale;

enum ViewingRule {
    ROUND("每轮观看时长", "minutes", 30),
    WEEKDAY("工作日每日上限", "weekdayMinutes", 30),
    WEEKEND("周末每日上限", "weekendMinutes", 60),
    REST("最短休息时长", "restMinutes", 30),
    RESET("每日恢复时间", "resetMinute", 0);

    final String title, key;
    final int initial;

    ViewingRule(String title, String key, int initial) {
        this.title = title;
        this.key = key;
        this.initial = initial;
    }

    int adjust(int current, int by) {
        if (this == RESET) return Math.floorMod(current + by, 1440);
        return Math.max(1, Math.min(1440, current + by));
    }

    int parse(String digits) {
        if (digits.isEmpty() || digits.length() > 4) return -1;
        int n = Integer.parseInt(digits);
        if (this == RESET) {
            if (digits.length() != 4 || n / 100 >= 24 || n % 100 >= 60) return -1;
            return n / 100 * 60 + n % 100;
        }
        return n >= 1 && n <= 1440 ? n : -1;
    }

    String format(int value) {
        return this == RESET ? String.format(Locale.ROOT, "%02d:%02d", value / 60, value % 60)
                             : value + " 分钟";
    }
}
