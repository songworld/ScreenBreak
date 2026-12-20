package family.screenbreak;

/** Two rows of five digits, with an optional Save button below the grid. */
final class Keypad {
    static final int COLUMNS = 5;
    static final int SAVE = 2 * COLUMNS;

    static int valueAt(int position) {
        return (position + 1) % SAVE;
    }

    static int move(int position, int dx, int dy, boolean hasSave) {
        if (hasSave && position == SAVE) {
            // Enter the nearest row at its center, wrapping down to the top.
            if (dy < 0) return COLUMNS + COLUMNS / 2;
            if (dy > 0) return COLUMNS / 2;
            return SAVE;
        }
        if (hasSave && position >= COLUMNS && dy > 0) return SAVE;
        if (dx != 0) {
            int rowStart = position / COLUMNS * COLUMNS;
            return rowStart + Math.floorMod(position + dx, COLUMNS);
        }
        return dy == 0 ? position : (position + COLUMNS) % SAVE;
    }
}
