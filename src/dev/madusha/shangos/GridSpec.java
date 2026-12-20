package dev.madusha.shangos;

/**
 * Where a grid of app tiles sits and which apps it shows: Home's row, the Apps tab or the panel
 * below Home ({@link AppGrid}). All sizes are layout units. The tile style is part of the spec so
 * Content first can use its smaller shelf tiles without changing the other grids.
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

    /** Content first's shelf: flat focus, tighter corners and calmer loading. */
    final boolean content;

    final int columns;
    final float tileW, tileH, gap, radius, labelSize;

    private GridSpec(
            boolean all,
            int maxRows,
            float y,
            float height,
            float padTop,
            boolean window,
            boolean names) {
        this(
                all,
                maxRows,
                y,
                height,
                padTop,
                window,
                names,
                Metrics.columns,
                Metrics.tileW,
                Metrics.tileH,
                Metrics.gap,
                TileShape.current()
                        .radius(Metrics.RADIUS, Math.min(Metrics.tileW, Metrics.tileH)),
                Metrics.labelSize(),
                false);
    }

    private GridSpec(
            boolean all,
            int maxRows,
            float y,
            float height,
            float padTop,
            boolean window,
            boolean names,
            int columns,
            float tileW,
            float tileH,
            float gap,
            float radius,
            float labelSize,
            boolean content) {
        this.all = all;
        this.maxRows = maxRows;
        this.y = y;
        this.height = height;
        this.padTop = padTop;
        this.window = window;
        this.names = names;
        this.columns = columns;
        this.tileW = tileW;
        this.tileH = tileH;
        this.gap = gap;
        this.radius = radius;
        this.labelSize = labelSize;
        this.content = content;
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
                true,
                ContentLayout.appColumns(),
                ContentLayout.appTileW(),
                ContentLayout.appTileH(),
                ContentLayout.appGap(),
                TileShape.current()
                        .radius(
                                Metrics.CONTENT_RADIUS,
                                Math.min(ContentLayout.appTileW(), ContentLayout.appTileH())),
                ContentLayout.appLabelSize(),
                true);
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

    /** The folder panel's full grid of its member apps, in the app tile style. */
    static GridSpec folder() {
        return new GridSpec(
                false,
                Integer.MAX_VALUE,
                112,
                Metrics.SCREEN_H - 112 - Metrics.SAFE,
                10,
                false,
                true);
    }

    /** The search overlay's full grid below its field, in the app tile style with names. */
    static GridSpec search() {
        return new GridSpec(
                false,
                Integer.MAX_VALUE,
                144,
                Metrics.SCREEN_H - 144 - Metrics.SAFE,
                10,
                false,
                true);
    }

    /** Height of one row: the tile and the space for the name under it. */
    float rowH() {
        return tileH + 36;
    }

    int pageRows() {
        return maxRows != Integer.MAX_VALUE
                ? maxRows
                : Math.max(1, (int) (height / rowH()));
    }

    /** How far tile {@code index} is from the middle of its row, in tile steps. */
    float fromRowCentre(int index) {
        return index % columns - (columns - 1) / 2f;
    }

    /** {@link #fromRowCentre} scaled so the row's ends are -1 and +1 (0 for a one-tile row). */
    float rowPosition(int index) {
        float half = (columns - 1) / 2f;
        return half == 0 ? 0 : fromRowCentre(index) / half;
    }
}
