package dev.madusha.shangos;

/**
 * The sizes of the app tiles, in the launcher's 960 x 540 units. One setting (Settings, Layout
 * size) picks how many tiles share a row; width, gap and corner follow, so a row is always 860
 * units wide inside 50-unit side margins, and a bigger TV can ask for fewer, larger tiles.
 */
final class Metrics {
    private Metrics() {}

    static final String COMPACT = "compact", COMFORTABLE = "comfortable", COZY = "cozy";

    /**
     * Corner radius of a tile, and of the pictures on cards (Up Next shows app tiles too, so its
     * cards use this, not their own number); generous, like tvOS.
     */
    static final float RADIUS = 24;

    /** Corner radius of a glass surface: a widget, the tab bar, a panel. The same as a tile's. */
    static final float CARD = RADIUS;

    /** Corner radius of a row or a picker cell inside a panel. A button is a full pill. */
    static final float CONTROL = 12;

    /** Content first Home's tiles and Continue watching cards: tighter, cinema-like corners. */
    static final float CONTENT_RADIUS = 12;

    /** Corner radius of the current-tab marker inside the tab bar. */
    static final float MARKER = 18;

    /**
     * The type scale, in design units: a big number, a title, a heading, body text, a caption and
     * the smallest label. New text picks one of these instead of a number of its own, so screens
     * agree with each other.
     */
    static final float DISPLAY = 34, TITLE = 22, HEADING = 18, BODY = 15, CAPTION = 13, MICRO = 11;

    /**
     * The smallest text, in pixels. At 720p the smallest label (10.5 units) is exactly this, so
     * nothing changes there; on a smaller picture, text stays readable instead of shrinking.
     */
    static final int MIN_TEXT_PX = 14;

    /** The most text is enlarged for a screen that asks for bigger things (see textScale). */
    static final float MAX_TEXT_SCALE = 1.15f;

    /**
     * Text size (Settings, Appearance): Normal, Large or Extra large, applied to the whole type
     * scale on top of the screen's own scale. The ceiling keeps a row, tab or label from outgrowing
     * its box even when a big Display size and Extra large are combined.
     */
    static final String TEXT_NORMAL = "normal", TEXT_LARGE = "large", TEXT_XLARGE = "xlarge";

    static final float TEXT_LARGE_FACTOR = 1.12f, TEXT_XLARGE_FACTOR = 1.25f;
    static final float MAX_TEXT_SCALE_USER = 1.6f;

    private static float textFactor = 1f;

    /**
     * The text scale of the screen being built (system Display size and Text size together; set by
     * {@link Ui} from {@link #textScale}). Layout classes that are pure but need a text height read
     * it here, exactly as they already read the tile metrics.
     */
    private static float screenScale = 1f;

    /** Applies the saved text size: a pure factor, read by {@link #textScale}. */
    static void applyTextSize(String size) {
        textFactor = TEXT_XLARGE.equals(size) ? TEXT_XLARGE_FACTOR
                : TEXT_LARGE.equals(size) ? TEXT_LARGE_FACTOR : 1f;
    }

    static float textFactor() {
        return textFactor;
    }

    /** Records the screen's full text scale (clamped like {@link #textScale}). */
    static void screenTextScale(float scale) {
        screenScale = Math.max(1, Math.min(MAX_TEXT_SCALE_USER, scale));
    }

    static float screenTextScale() {
        return screenScale;
    }

    /** A text height of {@code units} at the screen's full text scale (boxes, not font sizes). */
    static float textH(float units) {
        return units * screenScale;
    }

    /** The design-unit height that keeps a row or button readable at the chosen text size. */
    static float rowHeight(float base) {
        return base * screenScale;
    }

    static float tileW = 140, tileH = 79, gap = 40;

    /** The size {@link #apply} last chose; screens that need their own scales follow it. */
    private static String layout = COMFORTABLE;

    static String layoutSize() {
        return layout;
    }

    /** The dock of apps under the widget board: side..side+width, 6 tiles at comfortable, bottom 495. */
    static float DOCK_X = 48, DOCK_W = 864;
    static final float DOCK_BOTTOM = 495;

    // How much air the layout size leaves: the screen margin, the gap between things and the
    // padding inside a card. Compact is packed, Cozy is roomy.
    static float side() {
        return COMPACT.equals(layout) ? 40 : COZY.equals(layout) ? 64 : 48;
    }

    static float space() {
        return COMPACT.equals(layout) ? 8 : COZY.equals(layout) ? 24 : 16;
    }

    static float pad() {
        return COMPACT.equals(layout) ? 12 : COZY.equals(layout) ? 20 : 16;
    }

    static int dockColumns = 6;
    static float dockTileW = 134, dockTileH = 75.375f, dockGap = 12;

    /** Height of a tile row: the tile and the name under it. */
    static float rowH() {
        // The space under a row is what makes the Apps grid feel packed or airy.
        return tileH + (COMPACT.equals(layout) ? 30 : COZY.equals(layout) ? 52 : 36);
    }

    /**
     * Applies a layout size: Compact is the densest (6 tiles a row, 7 in the dock);
     * Comfortable is the balanced default (5 and 6); Cozy keeps fewer, smaller tiles (4 and
     * 5) surrounded by generous negative space, for big screens or sitting far away.
     */
    static void apply(String size) {
        layout = COMPACT.equals(size) ? COMPACT : COZY.equals(size) ? COZY : COMFORTABLE;
        INSET = side() + 2;
        DOCK_X = side();
        DOCK_W = 960 - 2 * side();
        if (COMPACT.equals(layout)) {
            set(6, 120, 0);
            setDock(7, 104);
        } else if (COZY.equals(layout)) {
            set(4, 120, 0);
            setDock(5, 96);
        } else {
            set(5, 140, 40);
            setDock(6, 118);
        }
        // The row always spans exactly the width between the side margins.
        gap = (960 - 2 * INSET - columns * tileW) / (columns - 1);
    }

    private static void setDock(int columns, float tile) {
        dockColumns = columns;
        dockTileW = tile;
        dockTileH = tile * 9f / 16f;
        dockGap = (DOCK_W - columns * tile) / (columns - 1);
    }

    /**
     * How much to enlarge text for this screen. An Android TV draws 960 dp across, so a design unit
     * is one dp and this is 1. When the TV's own Display size is set larger, or the screen is a
     * smaller one, fewer dp fit across, a dp is wider than a unit, and text grows with it (to
     * {@link #MAX_TEXT_SCALE}) so it stays as easy to read as the user asked. It never shrinks.
     *
     * @param unit pixels in one design unit (the {@link StageMath} stage scale, not the screen
     *     width / 960 on a display that is not 16:9)
     * @param density pixels in one dp, as the system reports it
     */
    static float textScale(float unit, float density) {
        if (unit <= 0 || density <= 0) return 1;
        float screen = Math.max(1, Math.min(MAX_TEXT_SCALE, density / unit));
        return Math.max(1, Math.min(MAX_TEXT_SCALE_USER, screen * textFactor));
    }

    /** Text of {@code units} design units, in pixels: scaled, but never below the floor. */
    static int textPx(float units, float unit, float scale) {
        return Math.max(MIN_TEXT_PX, Math.round(units * scale * unit));
    }

    /**
     * The size of an app's name under its tile: it follows the tile's width (a cozy tile is
     * wider, a compact one narrower), in half units, between 11.5 and 15. The usual tile keeps
     * the 13.5 it always had.
     */
    static float labelSize() {
        return Math.max(11.5f, Math.min(15f, Math.round(tileW * 0.097f * 2) / 2f));
    }

    /** The design height of the screen, and the title-safe margin (5%) kept clear at the bottom. */
    static final float SCREEN_H = 540, SAFE = 27;

    /** Side margin of every shelf and row, and the height of the All apps header. */
    static float INSET = 50;
    static final float PEEK_H = 22;

    /** Where the all apps handle's header sits at the bottom of Home (AllApps.PEEK_Y). */
    static final float ALL_APPS_PEEK_Y = 516;

    /** Where the scrolling tile area starts on Home, and on the Apps tab. */
    static final float HOME_TILES_Y = 388, APPS_TILES_Y = 200;

    /**
     * Space above Home's first row of tiles: 16 where there is room, less where the name under a
     * taller tile (Cozy) would reach into the bottom safe margin. Never below 4.
     */
    static float homeRowPad() {
        float room = SCREEN_H - SAFE - HOME_TILES_Y - (tileH + 34);
        return Math.max(4, Math.min(16, room));
    }

    /** Rows of tiles Home may show: one, with the widgets above, or two, without them. */
    static int homeRows(int saved) {
        return Math.max(1, Math.min(2, saved));
    }

    /** Space above Home's first row: as {@link #homeRowPad()} for one row, 10 for two. */
    static float homeRowPad(int rows) {
        return rows == 1 ? homeRowPad() : 10;
    }

    /** Where Home's tile area starts: fixed for one row, as low as the safe margin allows. */
    static float homeTilesY(int rows) {
        if (rows == 1) return HOME_TILES_Y;
        return Math.round(SCREEN_H - SAFE - homeRowPad(2) - rowH() - (tileH + 34));
    }

    /** Height of Home's scrolling tile area (150 for one row, as it always was). */
    static float homeViewportH(int rows) {
        return rows == 1 ? 150 : SCREEN_H - homeTilesY(rows);
    }

    /** Where the greeting sits: at the top with widgets, else just above the tiles. */
    static float homeHeroY(int rows, boolean widgets) {
        return widgets ? 96 : homeTilesY(rows) - 116;
    }

    /**
     * The greeting's height at the screen text scale (title box, gap and date line) and the slot
     * that holds it: the old 88 when the text fits, exactly the text height when it does not.
     */
    static float heroH() {
        return textH(54) + 6 + textH(22);
    }

    static float heroSlotH() {
        return Math.max(88, heroH());
    }

    /** Where Home's widget row starts (WidgetBoard reads this, so it is one source of truth). */
    static final float WIDGET_ROW_Y = 190;

    /**
     * Home's greeting height: the full title and date, or the title alone when the widget row
     * leaves no room for the date at this text scale.
     */
    static float homeHeroH(boolean widgets) {
        if (!widgets) return heroSlotH();
        return heroSlotH() <= WIDGET_ROW_Y - homeHeroY(1, true) ? heroSlotH() : textH(54);
    }

    /**
     * Home's greeting slot: its usual place, moved up only if the scaled text would reach the
     * widget row (when widgets are shown) or the tiles.
     */
    static float homeHeroY(int rows, boolean widgets, float heroH) {
        float y = Math.min(homeHeroY(rows, widgets), homeTilesY(rows) - heroH);
        return widgets ? Math.min(y, WIDGET_ROW_Y - heroH) : y;
    }

    /**
     * The Apps tab's greeting slot: its usual 100, moved up only if the scaled text would reach the
     * apps grid, never under the top bar.
     */
    static float appsHeroY(float heroH) {
        return Math.max(ChromeLayout.bottom() + 2, Math.min(100, APPS_TILES_Y - 8 - heroH));
    }

    /** The Apps tab's scrolling area ends at the safe margin, so focus scrolls clear of it. */
    static float appsViewportH() {
        return SCREEN_H - SAFE - APPS_TILES_Y;
    }

    /** How visible an app's name is under its tile: full on focus, dimmed or hidden otherwise. */
    static float nameAlpha(boolean always, boolean focused) {
        return focused ? 1f : always ? NAME_REST : 0f;
    }

    /** The resting opacity of a tile's name when names are always shown. */
    static final float NAME_REST = .72f;

    /** Wi-Fi strength (dBm) as 1 to 4 bars: the status icon's rule, here so it is unit tested. */
    static int bars(int rssi) {
        return rssi >= -55 ? 4 : rssi >= -67 ? 3 : rssi >= -78 ? 2 : 1;
    }

    /** Tiles per row: read by {@link AppTile} and {@link AppGrid}. */
    static int columns = 5;

    /**
     * How far tile {@code index} is from the middle of its row, in tile steps: -2 and +2 at the
     * ends of a five-tile row, -2.5 and +2.5 of a six-tile row. The parallax and the tile's depth
     * follow the layout size through this, not a fixed row of six.
     */
    static float fromRowCentre(int index) {
        return fromRowCentre(index, columns);
    }

    static float fromRowCentre(int index, int rowColumns) {
        return index % rowColumns - (rowColumns - 1) / 2f;
    }

    /** {@link #fromRowCentre} scaled so the row's ends are -1 and +1 (0 for a one-tile row). */
    static float rowPosition(int index) {
        return rowPosition(index, columns);
    }

    /** Row position for an explicit column count (the Content first shelf has its own). */
    static float rowPosition(int index, int rowColumns) {
        float half = (rowColumns - 1) / 2f;
        return half == 0 ? 0 : fromRowCentre(index, rowColumns) / half;
    }

    private static void set(int columns, float width, float spacing) {
        Metrics.columns = columns;
        tileW = width;
        tileH = Math.round(width * 9 / 16f);
        gap = spacing;
    }
}
