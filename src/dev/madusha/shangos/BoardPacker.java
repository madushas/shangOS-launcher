package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.List;

/**
 * Packs Home widgets into 4 x 2 pages of 204 x 156 cells with 16-unit gaps (four cells and three
 * gaps are exactly the 864-unit row). A widget is small (one cell), wide (two cells across) or
 * large (two by two). Items keep their order and take the first free region that fits, scanning
 * top-left to bottom-right, so a later small card fills a hole left by a large one instead of
 * starting a new row; a group is never centred, it always starts at the page's first column.
 * Pure Java, unit tested by {@link BoardPackerTest}.
 */
final class BoardPacker {
    private BoardPacker() {}

    static final int COLS = 4, ROWS = 2;
    static final float CELL_W = 204, CELL_H = 156, GAP = 16;

    /** The grid follows the layout size: Compact packs tighter and larger, Cozy smaller and airier. */
    static float cellW() {
        if (Metrics.COMPACT.equals(Metrics.layoutSize())) return 210;
        if (Metrics.COZY.equals(Metrics.layoutSize())) return 192;
        return CELL_W;
    }

    static float cellH() {
        if (Metrics.COMPACT.equals(Metrics.layoutSize())) return 160;
        if (Metrics.COZY.equals(Metrics.layoutSize())) return 144;
        return CELL_H;
    }

    static float gap() {
        if (Metrics.COMPACT.equals(Metrics.layoutSize())) return 8;
        if (Metrics.COZY.equals(Metrics.layoutSize())) return 32;
        return GAP;
    }

    /** Top edge of the widget grid: Cozy holds it a little lower for extra air above. */
    static float topY() {
        return Metrics.COZY.equals(Metrics.layoutSize()) ? 84 : 76;
    }

    static float gridWidth() {
        return COLS * cellW() + (COLS - 1) * gap();
    }

    static float gridHeight() {
        return ROWS * cellH() + (ROWS - 1) * gap();
    }

    /** How many cells a widget takes. */
    enum Size {
        S(1, 1),
        W(2, 1),
        L(2, 2);

        final int cols, rows;

        Size(int cols, int rows) {
            this.cols = cols;
            this.rows = rows;
        }
    }

    /** A widget waiting to be placed: its id and its size. */
    static final class Item {
        final String id;
        final Size size, min, max;

        Item(String id, Size size) {
            this(id, size, size, size);
        }

        /** {@code min} to fit a small space, {@code max} to fill a hole. */
        Item(String id, Size size, Size min, Size max) {
            this.id = id;
            this.size = size;
            this.min = min;
            this.max = max;
        }
    }

    /** A placed widget: where its top-left cell is and how big it is. */
    static final class Slot {
        final String id;
        final Size size;
        final int col, row;

        Slot(String id, Size size, int col, int row) {
            this.id = id;
            this.size = size;
            this.col = col;
            this.row = row;
        }

        /** Left edge in design units from the page's start. */
        float x() {
            return col * (cellW() + gap());
        }

        /** Top edge in design units from the page's top. */
        float y() {
            return row * (cellH() + gap());
        }

        float width() {
            return size.cols * cellW() + (size.cols - 1) * gap();
        }

        float height() {
            return size.rows * cellH() + (size.rows - 1) * gap();
        }
    }

    /** One page packed in order; items with no room are left for the next page. */
    static ArrayList<Slot> pack(List<Item> items) {
        return packPage(items).slots;
    }

    /** Every page in order, each packed the same way; empty input gives no pages. */
    static ArrayList<ArrayList<Slot>> pages(List<Item> items) {
        ArrayList<ArrayList<Slot>> pages = new ArrayList<>();
        List<Item> rest = items;
        while (rest != null && !rest.isEmpty()) {
            Page page = packPage(rest);
            if (page.slots.isEmpty()) break; // defensive: nothing can ever fit
            pages.add(page.slots);
            rest = page.rest;
        }
        return pages;
    }

    private static final class Page {
        final ArrayList<Slot> slots = new ArrayList<>();
        final ArrayList<Item> rest = new ArrayList<>();
    }

    private static Page packPage(List<Item> items) {
        Page page = new Page();
        boolean[][] used = new boolean[ROWS][COLS];
        List<Item> placed = new ArrayList<>();
        for (Item item : items) {
            if (item == null || item.size == null) continue;
            Size size = item.size;
            int[] at = find(used, size);
            while (at == null && size.ordinal() > item.min.ordinal()) {
                size = Size.values()[size.ordinal() - 1];
                at = find(used, size);
            }
            if (at == null) {
                page.rest.add(item);
                continue;
            }
            fill(used, at[0], at[1], size);
            page.slots.add(new Slot(item.id, size, at[1], at[0]));
            placed.add(item);
        }
        grow(used, page.slots, placed);
        return page;
    }

    /** Gives each card the next larger size, up to its maximum, where the added cells are free. */
    private static void grow(boolean[][] used, List<Slot> slots, List<Item> items) {
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            if (slot.size.ordinal() >= items.get(i).max.ordinal()) continue;
            Size next = Size.values()[slot.size.ordinal() + 1];
            if (slot.row + next.rows > ROWS || slot.col + next.cols > COLS) continue;
            mark(used, slot.row, slot.col, slot.size, false);
            boolean fits = free(used, slot.row, slot.col, next);
            fill(used, slot.row, slot.col, fits ? next : slot.size);
            if (fits) slots.set(i, new Slot(slot.id, next, slot.col, slot.row));
        }
    }

    /** The first (row, col) region that fits, scanning row-major; null when the page is full. */
    private static int[] find(boolean[][] used, Size size) {
        for (int r = 0; r + size.rows <= ROWS; r++)
            for (int c = 0; c + size.cols <= COLS; c++)
                if (free(used, r, c, size)) return new int[] {r, c};
        return null;
    }

    private static boolean free(boolean[][] used, int row, int col, Size size) {
        for (int r = row; r < row + size.rows; r++)
            for (int c = col; c < col + size.cols; c++) if (used[r][c]) return false;
        return true;
    }

    private static void fill(boolean[][] used, int row, int col, Size size) {
        mark(used, row, col, size, true);
    }

    private static void mark(boolean[][] used, int row, int col, Size size, boolean value) {
        for (int r = row; r < row + size.rows; r++)
            for (int c = col; c < col + size.cols; c++) used[r][c] = value;
    }
}
