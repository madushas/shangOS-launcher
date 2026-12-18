package dev.madusha.shangos;

/**
 * Where a vertical move lands in the grid of tiles: one row, several rows while a direction is
 * held, or a page. Pure, so it is unit tested; {@link AppTile} asks it, and the column is kept.
 */
final class GridJump {
    private GridJump() {}

    /** Key repeats after which a held Up or Down moves two rows, and then three, at a time. */
    static final int FASTER = 8, FASTEST = 20;

    /**
     * The next app after {@code from} whose name starts with {@code initial} (letters ignoring
     * case, digits as typed; leading symbols and spaces in a name are skipped), wrapping around
     * the list; -1 if no name does. Typing the same letter again moves on to the next such app.
     */
    static int nextWithInitial(java.util.List<String> names, int from, char initial) {
        int n = names.size();
        char want = Character.toLowerCase(initial);
        for (int step = 1; step <= n; step++) {
            String name = names.get(Math.floorMod(from + step, n));
            int i = 0;
            while (i < name.length() && !Character.isLetterOrDigit(name.charAt(i))) i++;
            if (i < name.length() && Character.toLowerCase(name.charAt(i)) == want)
                return Math.floorMod(from + step, n);
        }
        return -1;
    }

    /** How many rows one Up or Down event moves: 1, then 2 and 3 as the key is held down. */
    static int rowsFor(int repeat) {
        return repeat >= FASTEST ? 3 : repeat >= FASTER ? 2 : 1;
    }

    /**
     * The tile {@code rows} rows from {@code index} (negative is up) in a grid of {@code columns}
     * and {@code count} tiles: the same column, stopping at the first or last row; in a short last
     * row, its last tile. -1 when {@code index} is not in the grid.
     */
    static int next(int index, int columns, int count, int rows) {
        if (columns < 1 || index < 0 || index >= count) return -1;
        int lastRow = (count - 1) / columns;
        int row = Math.max(0, Math.min(lastRow, index / columns + rows));
        return Math.min(count - 1, row * columns + index % columns);
    }
}
