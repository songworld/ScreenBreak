package family.screenbreak;

import static family.screenbreak.Keypad.*;

public final class KeypadTest {
    public static void main(String[] args) {
        for (int i = 0; i < 10; i++) {
            assert valueAt(i) == "1234567890".charAt(i) - '0';
            for (boolean hasSave : new boolean[]{false, true}) {
                int right = move(i, 1, 0, hasSave);
                assert right / 5 == i / 5;
                assert move(right, -1, 0, hasSave) == i;
            }
            assert move(i, 0, -1, false) == (i + 5) % 10;
            assert move(i, 0, 1, false) == (i + 5) % 10;
            assert move(i, 0, 1, true) == (i < 5 ? i + 5 : SAVE);
        }
        assert move(0, -1, 0, false) == 4;
        assert move(9, 1, 0, true) == 5;
        assert move(SAVE, 0, -1, true) == 7;
        assert move(SAVE, 0, 1, true) == 2;
        assert move(SAVE, 1, 0, true) == SAVE;
        System.out.println("PASS remote keypad navigation and Save button");
    }
}
