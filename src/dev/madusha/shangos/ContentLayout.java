package dev.madusha.shangos;

/**
 * Where everything sits on the Content first Home, in the launcher's 960 x 540 units. It is built
 * from the bottom up, so the cards keep the safe margin whatever the layout size is: the cards,
 * their title, Home's row of apps with its title, then the hero text above them. The most it may
 * reach up is {@link #HERO_TOP_MIN}, just under the chrome; a layout size whose tiles are too tall
 * for the description (Cozy) leaves the description out instead of reaching further.
 *
 * <p>The rail rows (Continue watching and/or Recently opened, at most two) share one paged slot:
 * only one is on screen at a time and Down/Up pages between them, so {@link #railSlots(int)} is 1
 * for any positive rail count and the expanded/compact geometry is the same for every enabled-row
 * combination. In the compact state the hero is just its title band ({@link #compactHeroH()}), its
 * top stays below the chrome, and the app shelf and rail slot move up by the height the hero gave
 * back, keeping every title and focused lift clear and the bottom inside the safe margin.
 *
 * <p>Pure (it reads {@link Metrics}), so the numbers are unit tested for every layout size.
 */
final class ContentLayout {
    private ContentLayout() {}

    /**
     * Widest a Continue watching card gets, the gap between cards, and the height of a row title.
     */
    static final float CARD_MAX_W = 204, CARD_GAP = 12, LABEL_H = 18;

    /** A row heading's height at the screen's text scale (the base is 18). */
    static float labelH() {
        return Metrics.textH(LABEL_H);
    }

    /** Card overlay metrics, so title, caption and the progress bar never collide. */
    static final float CARD_PAD = 10, CARD_TITLE_TEXT = 15f, CARD_CAPTION_TEXT = 13f;

    static final float CARD_TITLE_H = 19, CARD_CAPTION_H = 17, CARD_BAR_H = 3;

    /** The overlay text heights at the screen's text scale (the bar itself stays a hairline). */
    static float cardTitleH() {
        return Metrics.textH(CARD_TITLE_H);
    }

    static float cardCaptionH() {
        return Metrics.textH(CARD_CAPTION_H);
    }

    /** Space above Home's tiles inside their window, and between the two rows. */
    static final float APPS_PAD = 8, ROW_GAP = 6;

    /** Clear space under a title before its row; the focused scale/lift already sits in it. */
    static final float SECTION_GAP = 6, HERO_GAP = 12;

    /** How much of the all apps handle's strip Content first leaves clear above it. */
    static final float HANDLE_CLEAR = 12;

    /** The hero must stay below the chrome, whose bottom is {@link ChromeLayout#bottom()}. */
    static final float HERO_TOP_MIN = 70;

    /** Inside the hero: where each line starts, and the size of the text block. */
    static final float SOURCE_Y = 0, SOURCE_H = 18, SOURCE_ICON_W = 32, SOURCE_ICON_H = 18;

    static final float SOURCE_X = 40;

    /**
     * The hero text lines, in design units at text scale 1: source row, title, meta, description.
     * The methods below grow them with the screen's full text scale, so a Larger or Extra large
     * label is never clipped and the action row moves down with them.
     */
    static final float TITLE_Y = 18, TITLE_H = 38;

    static final float META_Y = 57, META_H = 14;
    static final float DESC_Y = 75, DESC_H = 32;
    static final float HERO_W = 480, DESC_W = 360, BUTTON_H = 32, BUTTON_W = 112;

    static float sourceH() {
        return Metrics.textH(SOURCE_H);
    }

    /** The tightest room above the rows: with the all-apps panel below. */
    private static float heroRoom() {
        return appsLabelY(true) - HERO_GAP - HERO_TOP_MIN;
    }

    private static float titleAndButtonH() {
        return titleH() + 6 + buttonH();
    }

    /** At large text the source line, then the meta line, make way for the title and button. */
    static boolean showSource() {
        return sourceH() + 1 + Metrics.textH(META_H) + titleAndButtonH() <= heroRoom();
    }

    static boolean showMeta() {
        return showSource() || 1 + Metrics.textH(META_H) + titleAndButtonH() <= heroRoom();
    }

    static float titleY() {
        return showSource() ? sourceH() : 0;
    }

    static float titleH() {
        return Metrics.textH(TITLE_H);
    }

    static float metaY() {
        return titleY() + titleH() + (showMeta() ? 1 : 0);
    }

    static float metaH() {
        return showMeta() ? Metrics.textH(META_H) : 0;
    }

    static float descY() {
        return metaY() + metaH() + 4;
    }

    /** Height of the description that fits: 0, one line or two lines. */
    static float descH() {
        return Metrics.textH(DESC_H);
    }

    static float buttonH() {
        return Metrics.textH(BUTTON_H);
    }

    /** The source app badge's radius, transport buttons and the narrow progress bar. */
    static final float SOURCE_RADIUS = 4, TRACK_W = 84, TRANSPORT = 30, TRANSPORT_GAP = 6;

    /**
     * Content first's app tiles: a little smaller and tighter than the other Home's, so the row
     * reads as a shelf of apps beside the larger Continue watching cards, as in the prototype.
     * Compact is 96 x 54 with eight columns, Comfortable 112 x 63 with seven, and Cozy keeps five
     * smaller 96 x 54 tiles with roughly 95 units of negative space between them.
     */
    static float appTileW() {
        if (Metrics.COZY.equals(Metrics.layoutSize())) return 96;
        if (Metrics.COMPACT.equals(Metrics.layoutSize())) return 96;
        return 112;
    }

    static float appTileH() {
        return Math.round(appTileW() * 9 / 16f);
    }

    static float appGap() {
        if (Metrics.COZY.equals(Metrics.layoutSize())) return (860 - 5 * appTileW()) / 4f;
        if (Metrics.COMPACT.equals(Metrics.layoutSize())) return 10;
        return 12;
    }

    static int appColumns() {
        float usable = 960 - 2 * Metrics.INSET;
        return Math.max(1, (int) Math.floor((usable + appGap()) / (appTileW() + appGap())));
    }

    static float appLabelSize() {
        return Metrics.COMPACT.equals(Metrics.layoutSize()) ? 11f : 12f;
    }

    /** Centre of app tile {@code column} in the one-row shelf, in design units. */
    static float appCentre(int column) {
        return Metrics.INSET + column * (appTileW() + appGap()) + appTileW() / 2f;
    }

    /** How far a card's focused scale and lift reach above its resting top edge. */
    static float cardFocusOverflow() {
        return cardH() * .05f + 2.5f;
    }

    /** How far an app tile's focused scale and lift reach above its resting top edge. */
    static float appFocusOverflow() {
        return appTileH() * .05f + 3f;
    }

    /** A card is a little wider than an app tile, at most {@link #CARD_MAX_W}, and 16:9. */
    static float cardW() {
        if (Metrics.COMPACT.equals(Metrics.layoutSize())) return 160;
        if (Metrics.COZY.equals(Metrics.layoutSize())) return 176;
        return CARD_MAX_W;
    }

    /** Gap between cards: tighter at Compact, wider at Cozy, as with the app rows. */
    static float cardGap() {
        if (Metrics.COMPACT.equals(Metrics.layoutSize())) return 10;
        if (Metrics.COZY.equals(Metrics.layoutSize())) return 28;
        return CARD_GAP;
    }

    static float cardH() {
        return Math.round(cardW() * 9 / 16f);
    }

    /** Where the overlay lines sit inside a card. */
    static float cardBarY() {
        return cardH() - CARD_PAD + 1;
    }

    static float cardCaptionY() {
        return cardBarY() - 3 - cardCaptionH();
    }

    static float cardTitleY() {
        return cardCaptionY() - 2 - cardTitleH();
    }

    /**
     * True when the layout is tall enough to show the programme's description. Enlarged text also
     * leaves it out: with it the action row would climb into the chrome.
     */
    static boolean description() {
        return Metrics.tileH < 90
                && Metrics.screenTextScale() <= 1.0001f
                && descY() + descH() + 4 + buttonH() <= heroRoom();
    }

    /** Where the action row starts when there is a description line; compact when there is not. */
    static float actionsY(boolean withDescription) {
        if (withDescription && description()) return descY() + descH() + 4;
        return metaY() + metaH() + 6;
    }

    /** The tallest action row (keeps the page geometry fixed across items). */
    static float actionsY() {
        return actionsY(true);
    }

    /** The title band and the button: what the hero shows while a card has focus. */
    static float compactHeroH() {
        return actionsY(false) + buttonH();
    }

    /** The hero keeps its full height in every state, so the rows never move. */
    /** The hero's full height in the expanded or compact title-band state. */
    static float heroH(boolean expanded) {
        return expanded ? actionsY(true) + buttonH() : compactHeroH();
    }

    static float heroH() {
        return heroH(false, true);
    }

    /** The button is never hidden, so the full hero always fits: its height is fixed and the rows
     *  never move when focus leaves the hero. */
    static boolean fullHeroFits(boolean allBelow) {
        return appsLabelY(allBelow) - HERO_GAP - HERO_TOP_MIN >= heroH(true);
    }

    /** The height actually shown: the full hero only when it fits, else the compact title band, so
     *  it is never squeezed into the rows below.
     */
    static float heroH(boolean allBelow, boolean expanded) {
        return expanded && fullHeroFits(allBelow) ? heroH(true) : compactHeroH();
    }

    /** How far the rows move up when the hero is in its compact title-band state. */
    static float collapse(boolean expanded) {
        return expanded ? 0 : heroH(true) - compactHeroH();
    }

    /**
     * The lowest edge of the cards: the safe margin, or higher when the panel with all apps sits
     * below Home and shows its handle there ({@code allBelow}); the handle keeps its own clear
     * strip above it rather than a second full safe margin.
     */
    static float bottom(boolean allBelow) {
        return Metrics.SCREEN_H - Metrics.SAFE - (allBelow ? Metrics.PEEK_H - HANDLE_CLEAR : 0);
    }

    /** Rail rows share one vertical slot, so any number of enabled rails (up to two) needs one. */
    static int railSlots(int enabledRailRows) {
        return enabledRailRows <= 0 ? 0 : 1;
    }

    static float cardsY(boolean allBelow, boolean expanded) {
        return cardsY(allBelow) - collapse(expanded);
    }

    static float cardsY(boolean allBelow) {
        return bottom(allBelow) - cardH();
    }

    /** The title of the cards row; clear of a focused card's lift. */
    static float cardsLabelY(boolean allBelow, boolean expanded) {
        return cardsLabelY(allBelow) - collapse(expanded);
    }

    static float cardsLabelY(boolean allBelow) {
        return cardsY(allBelow) - cardFocusOverflow() - SECTION_GAP - labelH();
    }

    /** Height of the window of Home's one row of apps: the tile, its name and the space above. */
    static float appsH() {
        return appTileH() + 30 + APPS_PAD;
    }

    static float appsY(boolean allBelow, boolean expanded) {
        return appsY(allBelow) - collapse(expanded);
    }

    static float appsY(boolean allBelow) {
        return cardsLabelY(allBelow) - ROW_GAP - appsH();
    }

    /** The title of the apps row sits above the tiles, clear of a focused tile's lift. */
    static float appsLabelY(boolean allBelow, boolean expanded) {
        return appsLabelY(allBelow) - collapse(expanded);
    }

    static float appsLabelY(boolean allBelow) {
        return appsY(allBelow) + APPS_PAD - appFocusOverflow() - SECTION_GAP - labelH();
    }

    /**
     * The hero's top edge: anchored below the chrome and fixed across the compact state (the title
     * band keeps the same top, and the rows below move up instead).
     */
    static float heroY(boolean allBelow, boolean expanded) {
        return Math.max(HERO_TOP_MIN, appsLabelY(allBelow) - HERO_GAP - heroH(allBelow, true));
    }

    static float heroY(boolean allBelow) {
        return Math.max(HERO_TOP_MIN, appsLabelY(allBelow) - HERO_GAP - heroH(allBelow, true));
    }

    /** Height of one card row inside its window (title, gap and cards). */
    static float railH() {
        return labelH() + cardFocusOverflow() + SECTION_GAP + cardH() + 24;
    }

    /** Where the card track starts inside the card-row window. */
    static float railTrackY() {
        return labelH() + cardFocusOverflow() + SECTION_GAP;
    }

    /** The width of a row of {@code cards} cards with the gaps between them. */
    static float railWidth(int cards) {
        return cards <= 0 ? 0 : cards * cardW() + (cards - 1) * cardGap();
    }

    /** The card nearest to a focus x (card centres in the layout) among {@code cards}. */
    static int nearestCard(float x, int cards) {
        if (cards <= 0) return 0;
        int best = 0;
        float distance = Float.MAX_VALUE;
        for (int i = 0; i < cards; i++) {
            float centre = Metrics.INSET + i * (cardW() + cardGap()) + cardW() / 2f;
            float d = Math.abs(centre - x);
            if (d < distance) {
                distance = d;
                best = i;
            }
        }
        return best;
    }

    /**
     * How far the row of cards is scrolled left when card {@code index} has focus, so the card is
     * fully on screen between the side margins. {@code current} is how far it is scrolled now.
     */
    static float scrollFor(int index, int cards, float current) {
        float left = Metrics.INSET + index * (cardW() + cardGap());
        float right = left + cardW();
        float off = current;
        if (right - off > 960 - Metrics.INSET) off = right - (960 - Metrics.INSET);
        if (left - off < Metrics.INSET) off = left - Metrics.INSET;
        float max = Math.max(0, railWidth(cards) + 2 * Metrics.INSET - 960);
        return Math.max(0, Math.min(off, max));
    }
}
