package dev.madusha.shangos;

import java.util.List;

/**
 * The arithmetic of a recycling grid of tiles ({@link TileGrid}), with no View in it. A grid of N
 * apps has N / columns rows but only a few rows of tiles are alive: row r always uses pool slot
 * r mod pool, so a row that scrolls into view takes the slot of one that scrolled out, and which
 * slot a row uses never has to be looked up.
 *
 * <p>The pool holds the rows that can be on screen at once (one more than fit, for the two partly
 * visible ones) plus {@link #FOCUS_LEAD}: the rows by which focus may run ahead of a scroll that is
 * still gliding. Within that distance of the window no two rows needed at once share a slot. A
 * focus move farther than that first scrolls ({@link #runway}) to within reach.
 *
 * <p>All positions are in pixels from the top of the grid; {@code scrollY} is the scroll position
 * relative to the top of the grid (negative while the padding above it is showing).
 */
final class TileSlots {
    /** How many rows beyond the window a focus move may reach without scrolling first. */
    static final int FOCUS_LEAD = 4;

    final int count, columns, rowH, viewportH, rows, pool;

    TileSlots(int count, int columns, int rowH, int viewportH) {
        this(count, columns, rowH, viewportH, 0);
    }

    /**
     * As the four-argument constructor, but keeps at least {@code keepPool} rows of tiles alive so
     * a live grid (search filtering) can reuse its tiles when the result count shrinks.
     */
    TileSlots(int count, int columns, int rowH, int viewportH, int keepPool) {
        this.count = count;
        this.columns = columns;
        this.rowH = rowH;
        this.viewportH = viewportH;
        rows = count <= 0 ? 0 : (count + columns - 1) / columns;
        pool = Math.max(keepPool, Math.min(rows, poolRows(viewportH, rowH)));
    }

    /** The rows that can be on screen at once, plus the focus lead. */
    static int poolRows(int viewportH, int rowH) {
        return (viewportH + rowH - 1) / rowH + 1 + FOCUS_LEAD;
    }

    /**
     * The pool to reuse for {@code count} with {@code builtPool} rows alive, or 0 when a grid must
     * rebuild its pool because it has none yet or the new count needs more rows.
     */
    static int reusablePool(int count, int columns, int rowH, int viewportH, int builtPool) {
        if (builtPool <= 0) return 0;
        int need = new TileSlots(count, columns, rowH, viewportH).pool;
        return need <= builtPool ? builtPool : 0;
    }

    int rowOf(int index) {
        return index / columns;
    }

    int rowTop(int row) {
        return row * rowH;
    }

    int contentHeight() {
        return rows * rowH;
    }

    int slot(int row) {
        return row % pool;
    }

    /** The first row that shows at {@code scrollY}. */
    int first(int scrollY) {
        return clamp(Math.floorDiv(scrollY, rowH), rows - 1);
    }

    /** The last row that shows at {@code scrollY}. */
    int last(int scrollY) {
        return clamp(Math.floorDiv(scrollY + viewportH - 1, rowH), rows - 1);
    }

    /** True if {@code row} is within focus-lead reach of what shows at {@code scrollY}. */
    boolean reachable(int row, int scrollY) {
        return row >= first(scrollY) - FOCUS_LEAD && row <= last(scrollY) + FOCUS_LEAD;
    }

    /**
     * Where to scroll first so that {@code row} is within reach: {@code scrollY} itself if it
     * already is, else a position that leaves the row {@code FOCUS_LEAD - 1} rows beyond the window
     * (the glide that follows covers those).
     */
    int runway(int row, int scrollY) {
        if (reachable(row, scrollY)) return scrollY;
        int lastShown = row - (FOCUS_LEAD - 1);
        int firstShown = row + (FOCUS_LEAD - 1);
        int to =
                row > last(scrollY)
                        ? rowTop(lastShown + 1) - viewportH
                        : rowTop(firstShown);
        return Math.max(0, Math.min(to, Math.max(0, contentHeight() - viewportH)));
    }

    private int clamp(int row, int max) {
        return Math.max(0, Math.min(row, max));
    }

    /** Moves the element at {@code from} to {@code to}, the ones in between shifting by one. */
    static <T> void rotate(List<T> list, int from, int to) {
        T moving = list.get(from);
        if (from < to) for (int i = from; i < to; i++) list.set(i, list.get(i + 1));
        else for (int i = from; i > to; i--) list.set(i, list.get(i - 1));
        list.set(to, moving);
    }
}
