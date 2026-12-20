package family.screenbreak;

import static family.screenbreak.PinAttempts.Result.*;

public final class PinAttemptsTest {
    public static void main(String[] args) {
        for (boolean enabled : new boolean[] {false, true}) {
            for (int previous = 0; previous < 5; previous++) {
                assert PinAttempts.evaluate(true, previous, enabled, false) == ACCEPTED;
                assert PinAttempts.evaluate(false, previous, enabled, true) == COOLDOWN;
                assert PinAttempts.evaluate(true, previous, enabled, true) == COOLDOWN;
                if (previous < 4) assert PinAttempts.evaluate(false, previous, enabled, false) == REJECTED;
            }
        }
        assert PinAttempts.evaluate(false, 4, true, false) == STANDBY;
        assert PinAttempts.evaluate(false, 4, false, false) == COOLDOWN;
        System.out.println("PASS PIN threshold, correct PIN, standby switch and cooldown");
    }
}
