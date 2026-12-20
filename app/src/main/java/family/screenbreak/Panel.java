package family.screenbreak;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;

import java.util.Locale;
import java.time.ZoneId;
import static android.view.KeyEvent.*;

final class Panel extends View {
    private enum Page { PERMISSION, CREATE, CONFIRM, SIGN_IN, SETTINGS, RULES, DURATION, BREAK, PREVIEW, UNLOCK }
    private Page page;
    private final GlitchScreen glitch = new GlitchScreen();
    private static final String[] ROWS = {"观看监测", "观看时间设置", "提醒主题",
        "连续输错 5 次自动待机", "修改家长密码"};
    private final Runnable unlock;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final ViewingRule[] RULES = ViewingRule.values();
    private int selected, digit, ruleIndex;
    private String input = "", first = "";
    String message = "";
    private long lastKey;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (SystemClock.elapsedRealtime() - lastKey > 60000 && page != Page.BREAK
                && page != Page.PERMISSION) reset();
            invalidate();
            postDelayed(this, 1000);
        }
    };

    Panel(Context context, Runnable unlock) {
        super(context);
        this.unlock = unlock;
        setFocusableInTouchMode(true);
        setSystemUiVisibility(SYSTEM_UI_FLAG_FULLSCREEN | SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | SYSTEM_UI_FLAG_IMMERSIVE_STICKY | SYSTEM_UI_FLAG_LAYOUT_STABLE);
        reset();
    }

    void reset() {
        selected = ruleIndex = 0;
        first = "";
        if (unlock != null) show(Page.BREAK);
        else if (!Settings.canDrawOverlays(getContext())) show(Page.PERMISSION);
        else show(new State(getContext()).configured() ? Page.SIGN_IN : Page.CREATE);
    }

    private void show(Page next) {
        input = message = "";
        digit = 0;
        page = next;
        if (unlock == null) {
            int secure = android.view.WindowManager.LayoutParams.FLAG_SECURE;
            ((MainActivity)getContext()).getWindow().setFlags(page == Page.SETTINGS || page == Page.PREVIEW ? 0 : secure, secure);
        }
        lastKey = SystemClock.elapsedRealtime();
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        post(tick);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) reset();
    }

    private void back() {
        if (page == Page.BREAK) return;
        if (!input.isEmpty()) {
            input = input.substring(0, input.length() - 1);
            message = "";
        } else if (page == Page.UNLOCK) show(Page.BREAK);
        else if (page == Page.DURATION) show(Page.RULES);
        else if (page == Page.RULES || page == Page.PREVIEW) show(Page.SETTINGS);
        else if (page == Page.SETTINGS && unlock != null) show(Page.BREAK);
        else if (page == Page.CONFIRM) show(Page.CREATE);
        else if (page == Page.CREATE && new State(getContext()).configured()) show(Page.SETTINGS);
        else if (unlock == null) ((MainActivity)getContext()).finish();
        else show(Page.BREAK);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (key == KEYCODE_VOLUME_UP || key == KEYCODE_VOLUME_DOWN || key == KEYCODE_VOLUME_MUTE
            || key == KEYCODE_POWER || key == KEYCODE_HOME) return super.dispatchKeyEvent(event);
        if (event.getAction() != KeyEvent.ACTION_DOWN) return true;
        boolean ok = key == KEYCODE_DPAD_CENTER || key == KEYCODE_ENTER || key == KEYCODE_NUMPAD_ENTER;
        int dx = key == KEYCODE_DPAD_LEFT ? -1 : key == KEYCODE_DPAD_RIGHT ? 1 : 0;
        int dy = key == KEYCODE_DPAD_UP ? -1 : key == KEYCODE_DPAD_DOWN ? 1 : 0;
        if (event.getRepeatCount() > 0 && dx == 0 && dy == 0) return true;
        lastKey = SystemClock.elapsedRealtime();
        if (key == KEYCODE_BACK || key == KEYCODE_DEL || key == KEYCODE_ESCAPE) back();
        else if (page == Page.PREVIEW) {
            if (ok) show(Page.SETTINGS);
        } else if (page == Page.BREAK) {
            if (ok) show(Page.UNLOCK);
        } else if (page == Page.PERMISSION) {
            if (ok) ((MainActivity)getContext()).requestPermission();
        } else if (page == Page.SETTINGS) {
            settingsKey(dx, dy, ok, event.getRepeatCount());
        } else if (page == Page.RULES) {
            rulesKey(dx, dy, ok, event.getRepeatCount());
        } else if (dx != 0 || dy != 0) {
            digit = Keypad.move(digit, dx, dy, page == Page.DURATION);
        } else if (ok) {
            if (page == Page.DURATION && digit == Keypad.SAVE) saveDuration();
            else enter(Keypad.valueAt(digit));
        } else if (key >= KEYCODE_0 && key <= KEYCODE_9) enter(key - KEYCODE_0);
        else if (key >= KEYCODE_NUMPAD_0 && key <= KEYCODE_NUMPAD_9) enter(key - KEYCODE_NUMPAD_0);
        invalidate();
        return true;
    }

    private void settingsKey(int dx, int dy, boolean ok, int repeats) {
        selected = Math.max(0, Math.min(ROWS.length - 1, selected + dy));
        State s = new State(getContext());
        if (selected == 0 && ok) {
            s.toggleMonitoring();
        } else if (selected == 1 && ok) {
            show(Page.RULES);
        } else if (selected == 2 && (dx != 0 || ok)) {
            if (ok) show(Page.PREVIEW);
            else if (repeats == 0) s.setHacker(!s.hacker());
            return;
        } else if (selected == 3 && ok) {
            if (s.standby() || TimerStart.available()) s.setStandby(!s.standby());
            return;
        } else if (selected == 4 && ok) {
            show(Page.CREATE);
            return;
        }
    }

    private void rulesKey(int dx, int dy, boolean ok, int repeats) {
        ruleIndex = Math.max(0, Math.min(RULES.length - 1, ruleIndex + dy));
        if (ok) show(Page.DURATION);
        else if (dx != 0) {
            State state = new State(getContext());
            ViewingRule rule = RULES[ruleIndex];
            int step = repeats > 5 ? 5 : 1;
            state.editRule(rule, rule.adjust(state.timer.get(rule), dx * step));
        }
    }

    private void saveDuration() {
        ViewingRule rule = RULES[ruleIndex];
        int value = rule.parse(input);
        if (value < 0) {
            message = rule == ViewingRule.RESET ? "请输入 0000 至 2359 之间的有效时间" : "请输入 1 至 1440 之间的数值";
            input = "";
            digit = 0;
            return;
        }
        new State(getContext()).editRule(rule, value);
        show(Page.RULES);
    }

    private void enter(int value) {
        State s = new State(getContext());
        if ((page == Page.SIGN_IN || page == Page.UNLOCK) && s.waitSeconds() > 0) return;
        message = "";
        if (page == Page.DURATION) {
            if (input.length() < 4) input += value;
            if (input.length() == 4) digit = Keypad.SAVE;
            return;
        }
        input += value;
        if (input.length() < 4) return;
        if (page == Page.CREATE) {
            first = input;
            show(Page.CONFIRM);
        } else if (page == Page.CONFIRM) {
            if (!first.equals(input)) {
                show(Page.CREATE);
                message = "两次输入不一致，请重新设置";
            } else {
                s.setPin(input);
                first = "";
                show(Page.SETTINGS);
                Monitor.sync(getContext());
            }
        } else {
            verifyPin(s);
        }
    }

    private void verifyPin(State s) {
        PinAttempts.Result result = s.verify(input);
        input = "";
        digit = 0;
        if (result == PinAttempts.Result.ACCEPTED) {
            if (page == Page.UNLOCK) {
                if (s.timer.limited(SystemClock.uptimeMillis(), System.currentTimeMillis())) {
                    // A PIN authorizes administration, not an extra viewing allowance.
                    if (s.standbyLocked()) {
                        s.releaseStandby();
                        Monitor.sync(getContext());
                    }
                    show(Page.SETTINGS);
                } else {
                    show(Page.BREAK);
                    unlock.run();
                }
            } else show(Page.SETTINGS);
        } else if (result == PinAttempts.Result.STANDBY) {
            Monitor.sync(getContext());
            boolean sent = TimerStart.requestStandby();
            android.util.Log.i(Monitor.TAG, "Standby requested: " + sent);
            if (!sent) android.widget.Toast.makeText(getContext(),
                "待机不可用，已锁定观看", android.widget.Toast.LENGTH_LONG).show();
        } else if (result == PinAttempts.Result.REJECTED) {
            message = s.standby() ? "密码错误，再输错 " + (PinAttempts.LIMIT-s.errors()) + " 次将待机"
                : "密码不正确，请重试";
        }
    }

    private static final int WHITE = 0xfff4f9ff, MINT = 0xff8de8cc, GOLD = 0xffffe4a4,
        MUTED = 0xffb0c8db, NAVY = 0xff103449, TILE = 0xff23435d;

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        c.scale(getWidth()/960f, getHeight()/540f);
        State s = new State(getContext());
        boolean preview = page == Page.PREVIEW;
        if (page == Page.BREAK || preview || page == Page.PERMISSION) {
            boolean permission = page == Page.PERMISSION;
            boolean guard = s.standbyLocked() && !preview;
            boolean exhausted = !preview && s.timer.dailyLeft(SystemClock.uptimeMillis()) == 0;
            long wall = System.currentTimeMillis();
            long rest = preview ? s.timer.get(ViewingRule.REST)*Session.MINUTE : s.timer.restLeft(wall);
            long reset = s.timer.untilReset(wall, ZoneId.systemDefault());
            String when = exhausted && reset >= rest ? "每日 " + resetTime(s) + " 恢复" : "剩余休息 " + clock(rest);
            String action = preview ? "预览 · 按返回键退出" : guard ? "按确定键 · 家长解锁" : "按确定键 · 家长设置";
            if (!permission && s.hacker()) {
                String footer = guard || preview ? action : (exhausted ? "今日额度已用完  ·  " : "") + when + "    /    " + action;
                glitch.draw(c, footer);
                return;
            }
            landscape(c);
            moon(c, 480, 132, 58);
            String title = guard ? "请家长解锁" : exhausted ? "今天就看到这里吧" : "该休息啦";
            String subtitle = guard ? "密码连续输错 5 次，请输入家长密码" : when;
            label(c, permission ? "允许显示在其他应用上层" : title, 480, 265, 40, WHITE, true);
            label(c, permission ? "小憩时光需要悬浮窗权限，才能在观看时提醒休息" : subtitle, 480, 311, 19, MUTED, false);
            box(c, 368, 360, 224, 48, 24, MINT);
            label(c, permission ? "前往授权" : action, 480, 390, 16, NAVY, true);
            label(c, message, 480, 446, 16, GOLD, false);
            return;
        }
        landscape(c);
        if (page == Page.SETTINGS || page == Page.RULES) settings(c, s);
        else keypad(c, s);
    }

    private static String resetTime(State s) {
        return ViewingRule.RESET.format(s.timer.get(ViewingRule.RESET));
    }

    private static String clock(long millis) {
        long seconds = (millis + 999) / 1000;
        return seconds < 3600 ? String.format(Locale.ROOT, "%02d:%02d", seconds/60, seconds%60)
            : String.format(Locale.ROOT, "%d:%02d:%02d", seconds/3600, seconds/60%60, seconds%60);
    }

    private void ruleSettings(Canvas c, Session timer) {
        text(c, "观看时间设置", 345, 62, 25, WHITE, true, Paint.Align.LEFT);
        for (int i=0; i<RULES.length; i++) {
            ViewingRule rule = RULES[i];
            float y = 85 + i*68;
            boolean focused = ruleIndex == i;
            int color = focused ? NAVY : WHITE;
            box(c, 345, y, 532, 58, 12, focused ? MINT : TILE);
            text(c, rule.title, 371, y+35, 18, color, true, Paint.Align.LEFT);
            text(c, "‹    " + rule.format(timer.get(rule)) + "    ›", 847, y+35, 18, color, true, Paint.Align.RIGHT);
        }
        String[] hints = {"本轮到时后强制休息，当天额度用完则等待次日恢复。",
            "周一至周五每天可用的总时长。", "周六和周日每天可用的总时长。",
            "休息结束后，若仍有额度，将自动恢复观看。", "按电视本地时间重置每日额度，跨日仍需休息满设定时长。"};
        text(c, hints[ruleIndex], 346, 451, 15, WHITE, false, Paint.Align.LEFT);
        text(c, "左右键调整并保存  ·  确定键输入  ·  返回键退出", 346, 480, 14, MUTED, false, Paint.Align.LEFT);
    }

    private void settings(Canvas c, State s) {
        boolean active = s.timer.enabled;
        moon(c, 170, 145, 57);
        label(c, "小憩时光", 170, 274, 36, WHITE, true);
        long now = SystemClock.uptimeMillis();
        label(c, active ? "本轮剩余  " + clock(s.timer.remaining(now)) : "已暂停监测",
            170, 319, 19, active ? MINT : MUTED, false);
        label(c, "今日剩余  " + clock(s.timer.dailyLeft(now)), 170, 352, 17, WHITE, false);
        label(c, (s.timer.weekend() ? "周末" : "工作日") + "  ·  " + resetTime(s) + " 恢复", 170, 383, 14, MUTED, false);
        if (page == Page.RULES) {
            ruleSettings(c, s.timer);
            return;
        }
        text(c, "家长设置", 345, 62, 25, WHITE, true, Paint.Align.LEFT);
        for (int i = 0; i < ROWS.length; i++) {
            float y = 85 + i * 68;
            boolean focus = selected == i;
            int ink = focus ? NAVY : WHITE;
            box(c, 345, y, 532, 52, 12, focus ? MINT : TILE);
            text(c, ROWS[i], 371, y + 32, 18, ink, true, Paint.Align.LEFT);
            if (i == 0 || i == 3) {
                boolean on = i == 0 ? active : s.standby();
                boolean available = i == 0 || TimerStart.available();
                String status = !available ? "未授权" : on ? "开启" : "关闭";
                text(c, status, 789, y + 32, 16, ink, false, Paint.Align.RIGHT);
                box(c, 804, y+14, 46, 24, 12, on && available ? 0xff167963 : 0xff608099);
                circle(c, on && available ? 838 : 816, y+26, 9, WHITE);
            } else {
                String value = i == 1 ? s.timer.get(ViewingRule.ROUND) + " 分钟 / 轮    ›"
                    : i == 2 ? "‹    " + (s.hacker() ? "黑客" : "小憩时光") + "    ›" : "›";
                text(c, value, 847, y+32, 18, ink, true, Paint.Align.RIGHT);
            }
        }
        String hint;
        switch (selected) {
            case 0: hint = "按确定键切换。开启后随电视启动，待机时暂停计时。"; break;
            case 1: hint = "按确定键设置每轮时长、每日上限、最短休息时长和恢复时间。"; break;
            case 2: hint = "左右键切换并保存，按确定键全屏预览。"; break;
            case 3: hint = TimerStart.available() ? "设置和解锁共用计数。待机后唤醒仍需家长密码。"
                : "请先启用「小憩时光 · 开机计时」辅助服务，需 Android 9 及以上。"; break;
            default: hint = "按确定键设置新的 4 位数字密码。";
        }
        text(c, hint, 346, 447, 14, WHITE, false, Paint.Align.LEFT);
        text(c, WakeTimer.isConnected() ? "唤醒计时服务已连接" : "唤醒计时服务未连接，请检查系统通知使用权",
            346, 478, 14, WakeTimer.isConnected() ? MINT : GOLD, false, Paint.Align.LEFT);
    }

    private void keypad(Canvas c, State s) {
        boolean time = page == Page.DURATION;
        boolean reset = time && RULES[ruleIndex] == ViewingRule.RESET;

        String title = time ? "设置" + RULES[ruleIndex].title : page == Page.CREATE ? "设置 4 位家长密码"
            : page == Page.CONFIRM ? "再次输入家长密码" : page == Page.UNLOCK && s.standbyLocked() ? "家长解锁" : "输入家长密码";
        label(c, title, 480, 102, 30, WHITE, true);
        if (reset) {
            String digits = (input + "────").substring(0,4);
            label(c, digits.substring(0,2) + ":" + digits.substring(2), 480, 162, 24, MINT, true);
        } else if (time) label(c, (input.isEmpty() ? "—" : input) + " 分钟", 480, 162, 24, MINT, true);
        else for (int i=0; i<4; i++) circle(c, 426+i*36, 150, 7, i < input.length() ? MINT : 0xff52728b);
        long wait = s.waitSeconds();
        label(c, wait > 0 ? "请在 " + wait + " 秒后重试" : message, 480, 196, 15, GOLD, false);
        for (int i = 0; i < Keypad.SAVE; i++) {
            float x = 276 + (i % Keypad.COLUMNS) * 84, y = 215 + (i / Keypad.COLUMNS) * 70;
            box(c, x, y, 72, 58, 14, digit == i ? MINT : TILE);
            label(c, String.valueOf(Keypad.valueAt(i)), x+36, y+37, 24, digit == i ? NAVY : WHITE, true);
        }
        if (time) {
            box(c, 276, 355, 408, 44, 12, digit == Keypad.SAVE ? MINT : TILE);
            label(c, "保存设置", 480, 383, 16, digit == Keypad.SAVE ? NAVY : WHITE, true);
        }
        label(c, reset ? "按 24 小时制输入四位数字，如 0630  ·  返回键删除" : time ? "可设置 1 至 1440 分钟  ·  返回键删除" : "方向键选择数字  ·  确定键输入  ·  返回键删除", 480, time ? 433 : 395, 15, MUTED, false);
    }

    private void label(Canvas c, String value, float x, float y, float size, int color, boolean bold) {
        text(c, value, x, y, size, color, bold, Paint.Align.CENTER);
    }
    private void text(Canvas c, String value, float x, float y, float size, int color, boolean bold, Paint.Align align) {
        paint.setColor(color);
        paint.setTextAlign(align);
        paint.setTextSize(size);
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        c.drawText(value, x, y, paint);
    }
    private void box(Canvas c, float x, float y, float w, float h, float radius, int color) {
        paint.setColor(color);
        c.drawRoundRect(x, y, x+w, y+h, radius, radius, paint);
    }
    private void circle(Canvas c, float x, float y, float r, int color) {
        paint.setColor(color);
        c.drawCircle(x, y, r, paint);
    }

    private void star(Canvas c, float x, float y, float r) {
        Path p = new Path();
        p.moveTo(x, y-r);
        p.quadTo(x, y, x+r*.78f, y);
        p.quadTo(x, y, x, y+r);
        p.quadTo(x, y, x-r*.78f, y);
        p.quadTo(x, y, x, y-r);
        paint.setColor(GOLD);
        c.drawPath(p, paint);
    }

    private void moon(Canvas c, float x, float y, float r) {
        circle(c, x, y, r+27, 0x09ffe6ac);
        circle(c, x, y, r+12, 0x12ffe6ac);
        circle(c, x, y, r, GOLD);
        for (int d : new int[]{-1,1}) {
            circle(c, x+d*34, y+12, 6, 0xffffba8b);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xff744739);
            c.drawArc(x+d*19-8, y-9, x+d*19+8, y+5, 20, 140, false, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        circle(c, x, y+15, 3, 0xff995742);
        star(c, x+72, y-38, 11);
        star(c, x-78, y+7, 7);
        star(c, x-60, y-59, 5);
    }

    private void landscape(Canvas c) {
        paint.setShader(new LinearGradient(0, 0, 0, 540, 0xff0c203c, 0xff23536b, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, 960, 540, paint);
        paint.setShader(null);
        for (int i=1; i<=64; i++) {
            float x = (i*137+39)%960, y = (i*i*31+61)%421;
            if (x < 255 || x > 715 || y < 45) circle(c, x, y, i%3*.4f+.55f, 0x77c7eafe);
        }
        star(c, 70, 195, 5);
        star(c, 816, 102, 6);
        star(c, 902, 259, 4);
        Path p = new Path();
        p.moveTo(0,385);
        p.cubicTo(200,390,310,550,550,465);
        p.cubicTo(735,410,801,435,960,357);
        p.lineTo(960,540); p.lineTo(0,540); p.close();
        paint.setColor(0xff205067);
        c.drawPath(p, paint);
        p.reset();
        p.moveTo(0,414); p.cubicTo(345,552,670,412,960,451);
        p.lineTo(960,540); p.lineTo(0,540); p.close();
        paint.setColor(0xff163e53);
        c.drawPath(p, paint);
        p.reset();
        p.moveTo(0,436); p.cubicTo(200,449,501,585,960,419);
        p.lineTo(960,540); p.lineTo(0,540); p.close();
        paint.setColor(0xff102e43);
        c.drawPath(p, paint);
        tree(c, 49, 455, 93); tree(c, 94, 462, 62); tree(c, 134, 471, 34);
        tree(c, 868, 463, 73); tree(c, 919, 450, 110); tree(c, 828, 471, 41);
    }

    private void tree(Canvas c, float x, float y, float h) {
        Path p = new Path();
        for (int i=0; i<3; i++) {
            float top=y-h+i*h*.24f, w=h*(.15f+i*.04f);
            p.moveTo(x,top); p.lineTo(x+w,top+h*.46f); p.lineTo(x-w,top+h*.46f); p.close();
        }
        c.drawPath(p,paint);
        c.drawRect(x-h*.04f,y-h*.15f,x+h*.04f,y,paint);
    }
}
