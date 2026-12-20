package dev.madusha.shangos;

/**
 * Where a grid of app tiles sits and which apps it shows: Home's row, the Apps tab or the panel
 * below Home ({@link AppGrid}). All sizes are layout units.
 */
final class GridSpec {
    /** Every app (the Apps tab, the panel below Home) or those not hidden (Home). */
    final boolean all;

    /** Most rows shown; {@link Integer#MAX_VALUE} for as many as there are apps. */
    final int maxRows;

    final float y, height, padTop;

    /** The grid is a window on a panel: its rows end at its edges. */
    final boolean window;

    /** Names are always shown under the tiles, whatever the setting. */
    final boolean names;

    private GridSpec(
            boolean all,
            int maxRows,
            float y,
            float height,
            float padTop,
            boolean window,
            boolean names) {
        this.all = all;
        this.maxRows = maxRows;
        this.y = y;
        this.height = height;
        this.padTop = padTop;
        this.window = window;
        this.names = names;
    }

    /** Home's row, or its {@code rows} rows when the panel below is switched off. */
    static GridSpec home(int rows) {
        return new GridSpec(
                false,
                rows,
                Metrics.homeTilesY(rows),
                Metrics.homeViewportH(rows),
                Metrics.homeRowPad(rows),
                false,
                false);
    }

    /** Content first Home's one row of apps, with the Continue watching row under it. */
    static GridSpec content(boolean allBelow) {
        return new GridSpec(
                false,
                1,
                ContentLayout.appsY(allBelow),
                ContentLayout.appsH(),
                ContentLayout.APPS_PAD,
                false,
                false);
    }

    /** The Apps tab. */
    static GridSpec apps() {
        return new GridSpec(
                true,
                Integer.MAX_VALUE,
                Metrics.APPS_TILES_Y,
                Metrics.appsViewportH(),
                10,
                false,
                false);
    }

    /** The grid on the panel below Home. */
    static GridSpec panel(float y, float height) {
        return new GridSpec(true, Integer.MAX_VALUE, y, height, 10, true, true);
    }

    int pageRows() {
        return maxRows != Integer.MAX_VALUE
                ? maxRows
                : Math.max(1, (int) (height / Metrics.rowH()));
    }
}
