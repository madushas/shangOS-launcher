package dev.madusha.shangos;

/**
 * The arithmetic of the page dock under the widget board: one quiet dot per page, the current one
 * a wider pill, the row centred as a whole. Pure and unit tested by {@link PageDockTest}; the
 * animated views are in {@link WidgetBoard}.
 */
final class PageDock {
    private PageDock() {}

    static final float DOT = 7, ACTIVE = 20, GAP = 12;

    /** The width of each dot: the current page is the wide pill. */
    static float[] widths(int pages, int current) {
        if (pages <= 0) return new float[0];
        float[] out = new float[pages];
        for (int i = 0; i < pages; i++) out[i] = i == current ? ACTIVE : DOT;
        return out;
    }

    /** The total width of the dock with every gap. */
    static float width(int pages, int current) {
        if (pages <= 0) return 0;
        float total = (pages - 1) * GAP;
        for (float w : widths(pages, current)) total += w;
        return total;
    }

    /**
     * The start of each dot, centred in a dock {@code dockW} wide. With {@code rtl} the first page
     * sits at the right edge, so the row mirrors with the layout.
     */
    static float[] offsets(int pages, int current, float dockW, boolean rtl) {
        float[] widths = widths(pages, current);
        float[] out = new float[pages];
        float x = (dockW - width(pages, current)) / 2f;
        for (int i = 0; i < pages; i++) {
            int at = rtl ? pages - 1 - i : i;
            out[at] = x;
            x += widths[i] + GAP;
        }
        return out;
    }
}
