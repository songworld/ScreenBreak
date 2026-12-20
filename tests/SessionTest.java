package family.screenbreak;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static family.screenbreak.Session.MINUTE;
import static family.screenbreak.ViewingRule.*;

public final class SessionTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final String FRIDAY = "2026-12-18T10:00";
    private static final String SATURDAY = "2026-12-19T10:00";
    private static int scenarios;

    static class TV {
        final Session s = new Session();
        int boot = 10;
        long now = 70000;
        long wall;
        boolean awake = true;

        TV(String time) {
            wall = LocalDateTime.parse(time).atZone(ZONE).toInstant().toEpochMilli();
            tick(0);
            scenarios++;
        }

        void tick(long millis) {
            now += millis;
            wall += millis;
            s.reconcile(boot, now, wall, ZONE, awake);
        }

        void minutes(int n) { tick(MINUTE*n); }

        void change(ViewingRule rule, int value) {
            tick(0);
            s.change(rule, value, wall, ZONE);
            tick(0);
        }

        void sleep(int minutes) {
            awake = false;
            tick(0);
            awake = true;
            minutes(minutes);
        }

        void reboot(int minutes) {
            boot++;
            now = 2000;
            wall += minutes * MINUTE;
            tick(0);
        }
    }

    public static void main(String[] args) {
        TV weekday = new TV(FRIDAY);
        Session s = weekday.s;
        assert s.enabled && s.get(ROUND)==30 && s.get(REST)==30;
        assert s.get(WEEKDAY)==30 && s.get(WEEKEND)==60 && s.get(RESET)==0;
        assert !s.weekend() && s.dailyLeft(weekday.now)==30*MINUTE;
        weekday.tick(30*MINUTE-1);
        assert !s.locked && s.remaining(weekday.now)==1 && s.delay(weekday.now,weekday.wall,ZONE)==1;
        weekday.tick(1);
        assert s.locked && s.dailyLeft(weekday.now)==0 && s.since==-1;
        weekday.minutes(30);
        assert s.locked && s.restLeft(weekday.wall)==0;
        weekday.reboot(10);
        assert s.locked && s.dailyLeft(weekday.now)==0;
        weekday.tick(s.untilReset(weekday.wall, ZONE));
        assert !s.locked && s.weekend() && s.dailyLeft(weekday.now)==60*MINUTE;

        TV weekend = new TV(SATURDAY);
        s = weekend.s;
        weekend.minutes(30);
        assert s.locked && s.dailyLeft(weekend.now)==30*MINUTE;
        assert s.delay(weekend.now,weekend.wall,ZONE)==30*MINUTE;
        weekend.tick(30*MINUTE-1);
        assert s.locked && s.restLeft(weekend.wall)==1;
        weekend.tick(1);
        assert !s.locked && s.remaining(weekend.now)==30*MINUTE;
        weekend.minutes(30);
        assert s.locked && s.dailyLeft(weekend.now)==0;
        weekend.minutes(31);
        assert s.locked;
        weekend.sleep(13*60);
        assert !s.locked && s.weekend() && s.dailyLeft(weekend.now)==60*MINUTE;

        TV paused = new TV(SATURDAY);
        s = paused.s;
        paused.minutes(12);
        paused.sleep(60);
        paused.reboot(5);
        assert s.dailyLeft(paused.now)==48*MINUTE && s.remaining(paused.now)==18*MINUTE;
        paused.minutes(18);
        paused.reboot(20);
        assert s.locked && s.restLeft(paused.wall)==10*MINUTE;
        paused.sleep(9);
        assert s.locked;
        paused.sleep(1);
        assert !s.locked && s.dailyLeft(paused.now)==30*MINUTE;

        TV partial = new TV(FRIDAY);
        s = partial.s;
        partial.change(WEEKDAY,35);
        partial.change(ROUND,20);
        partial.change(REST,8);
        partial.minutes(20);
        assert s.locked && s.restLeft(partial.wall)==8*MINUTE;
        partial.minutes(8);
        assert !s.locked && s.remaining(partial.now)==15*MINUTE;
        partial.minutes(15);
        assert s.locked && s.dailyUsed==35*MINUTE;
        partial.minutes(8);
        assert s.locked;
        partial.change(WEEKDAY,45);
        assert !s.locked && s.remaining(partial.now)==10*MINUTE;

        TV late = new TV("2026-12-20T23:25");
        s = late.s;
        late.minutes(30);
        late.minutes(5);
        assert !s.weekend() && s.dailyLeft(late.now)==30*MINUTE;
        assert s.locked && s.restLeft(late.wall)==25*MINUTE;
        late.minutes(25);
        assert !s.locked && s.remaining(late.now)==30*MINUTE;

        TV custom = new TV("2026-12-18T23:45");
        s = custom.s;
        custom.change(RESET, 6*60+30);
        custom.minutes(30);
        assert s.locked && !s.weekend() && s.dailyUsed==30*MINUTE;
        custom.sleep(374);
        assert s.locked && s.untilReset(custom.wall,ZONE)==MINUTE;
        custom.minutes(1);
        assert !s.locked && s.weekend() && s.dailyUsed==0;

        TV split = new TV("2026-12-18T23:48");
        s = split.s;
        split.minutes(15);
        assert s.weekend() && s.used==15*MINUTE && s.dailyUsed==3*MINUTE;
        split.minutes(15);
        assert s.locked && s.dailyUsed==18*MINUTE;

        TV overnight = new TV("2026-12-18T21:00");
        s = overnight.s;
        overnight.minutes(21);
        overnight.sleep(10*60);
        assert s.weekend() && s.remaining(overnight.now)==30*MINUTE;
        assert s.dailyLeft(overnight.now)==60*MINUTE;

        TV guard = new TV(SATURDAY);
        s = guard.s;
        guard.minutes(10);
        s.standbyLock = true;
        guard.tick(0);
        guard.sleep(24*60);
        assert s.locked && s.dailyUsed==0;
        s.standbyLock = false;
        guard.tick(0);
        assert !s.locked && s.dailyLeft(guard.now)==60*MINUTE;

        TV guardedRest = new TV(SATURDAY);
        s = guardedRest.s;
        guardedRest.minutes(30);
        s.standbyLock=true;
        guardedRest.sleep(5);
        s.standbyLock=false;
        guardedRest.tick(0);
        assert s.locked && s.restLeft(guardedRest.wall)==25*MINUTE;
        guardedRest.minutes(25);
        assert !s.locked && s.remaining(guardedRest.now)==30*MINUTE;

        TV edits = new TV(FRIDAY);
        s = edits.s;
        edits.minutes(12);
        edits.change(RESET, 11*60);
        assert s.dailyUsed==12*MINUTE;
        edits.change(ROUND,10);
        assert s.locked && s.restLeft(edits.wall)==30*MINUTE;
        s.enabled=false;
        edits.minutes(7);
        assert !s.locked && s.since==-1;
        s.enabled=true;
        edits.tick(0);
        assert s.locked && s.dailyUsed==12*MINUTE;
        edits.change(REST, 5);
        assert !s.locked && s.dailyLeft(edits.now)==18*MINUTE;

        TV disabled = new TV(FRIDAY);
        s = disabled.s;
        disabled.minutes(10);
        s.enabled=false;
        disabled.tick(0);
        disabled.minutes(50);
        s.enabled=true;
        disabled.tick(0);
        assert s.remaining(disabled.now)==20*MINUTE;
        disabled.change(WEEKDAY,5);
        assert s.locked && s.dailyLeft(disabled.now)==0;
        disabled.change(WEEKDAY,30);
        assert !s.locked && s.dailyLeft(disabled.now)==20*MINUTE;

        // Upgrade from 1.4: only the elapsed time since its most recent checkpoint.
        assert ViewingClock.migrate(70000, 76000, 10000)==4000;
        assert ViewingClock.migrate(70000, 76000+8*60*MINUTE, 30000)==15000;
        assert ViewingClock.migrate(-1, 76000, 10000)==-1;
        assert ViewingClock.migrate(80000, 76000, 10000)==-1;
        assert !ViewingClock.missedSleep(10000, 16000, 76000, 82000);
        assert ViewingClock.missedSleep(10000, 16000, 76000, 82000+8*60*MINUTE);

        // MiTV boot 439, 08:38:12.396 sleep, 08:38:54.159 wake, 08:38:58.102
        // rebind. Model a checkpoint 12 s before sleep. Use relative elapsed
        // times and the measured 5502 ms of uptime between sleep and wake.
        long before = 3136882 - 12000;
        long reconnect = 3142384 + 3943;
        long saved = 29000000;
        long resumed = saved + 12000 + 41763 + 3943;
        assert ViewingClock.recentResume(439,439,before,reconnect,saved,resumed);
        assert !ViewingClock.recentResume(439,439,reconnect,reconnect+500,saved+57706,resumed+500);
        assert !ViewingClock.recentResume(439,440,before,reconnect,saved,resumed);
        assert !ViewingClock.recentResume(-1,-1,before,reconnect,saved,resumed);
        assert !ViewingClock.recentResume(439,439,-1,reconnect,saved,resumed);
        assert !ViewingClock.recentResume(439,439,before,reconnect,saved,-1);
        assert !ViewingClock.recentResume(439,439,before,reconnect+MINUTE,saved,resumed+MINUTE);
        // Even with no running round, an independent checkpoint identifies
        // a long overnight suspend. A normal service reconnect does not.
        assert ViewingClock.recentResume(439,439,10000,48000,76000,114000+480*MINUTE);
        assert !ViewingClock.recentResume(439,439,10000,48000,76000,114000);

        TV interrupted = new TV(FRIDAY);
        interrupted.minutes(11);
        s = interrupted.s;
        if (ViewingClock.missedSleep(s.since, interrupted.now+9000, interrupted.now,
                                    interrupted.now+9000+4*60*MINUTE)) s.since=-1;
        interrupted.wall += 4*60*MINUTE;
        interrupted.tick(9000);
        assert !s.locked && s.dailyLeft(interrupted.now)==19*MINUTE;
        interrupted.minutes(19);
        assert s.locked && s.dailyLeft(interrupted.now)==0;
        interrupted.wall += 60*MINUTE;
        interrupted.tick(1000);
        assert s.locked && s.restLeft(interrupted.wall)==0;

        assert RESET.parse("0000")==0 && RESET.parse("2359")==1439 && RESET.parse("0630")==390;
        assert RESET.parse("2400")==-1 && RESET.parse("1260")==-1 && RESET.parse("90")==-1;
        assert RESET.adjust(0,-1)==1439 && RESET.adjust(1439,1)==0;
        assert ROUND.parse("0")==-1 && ROUND.parse("1441")==-1 && ROUND.parse("1440")==1440;
        assert WEEKEND.adjust(1440,5)==1440 && REST.adjust(1,-1)==1;
        System.out.println("PASS " + scenarios + " viewing scenarios and time input validation");
    }
}
