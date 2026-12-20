package dev.madusha.shangos;

/**
 * Where everything sits on the Content first Home, in the launcher's 960 x 540 units. It is built
 * from the bottom up, so the cards keep the safe margin whatever the layout size is: the cards,
 * their title, Home's row of apps with its title, then the hero text above them. The most it may
 * reach up is {@link #HERO_TOP_MIN}, just under the tab bar; a layout size whose tiles are too tall
 * for the description (Cozy) leaves the description out instead of reaching further. Pure (it reads
 * {@link Metrics}), so the numbers are unit tested for every layout size.
 */
final class ContentLayout {
    private ContentLayout() {}

    /**
     * Widest a Continue watching card gets, the gap between cards, and the height of a row title.
     */
    static final float CARD_MAX_W = 168, CARD_GAP = 14, LABEL_H = 16;

    /** Space above Home's tiles inside their window, and between the two rows. */
    static final float APPS_PAD = 6, ROW_GAP = 4;

    /** The hero must stay below the tab bar (which ends at 72). */
    static final float HERO_TOP_MIN = 76;

    /** Inside the hero: where each line starts, and the size of the text block. */
    static final float SOURCE_Y = 0, TITLE_Y = 16, META_Y = 58, DESC_Y = 80, DESC_H = 40;

    static final float HERO_W = 540, BUTTON_H = 32, BUTTON_W = 112;

    /** A card is a little wider than an app tile, at most {@link #CARD_MAX_W}, and 16:9. */
    static float cardW() {
        return Math.min(CARD_MAX_W, Math.round(Metrics.tileW * 1.2f));
    }

    static float cardH() {
        return Math.round(cardW() * 9 / 16f);
    }

    /** True when the layout is tall enough to show the programme's description. */
    static boolean description() {
        return Metrics.tileH < 90;
    }

    /** Where the buttons start inside the hero. */
    static float actionsY() {
        return description() ? DESC_Y + DESC_H + 2 : DESC_Y + 2;
    }

    static float heroH() {
        return actionsY() + BUTTON_H;
    }

    /**
     * The lowest edge of the cards: the safe margin, or higher when the panel with all apps sits
     * below Home and shows its handle there ({@code allBelow}).
     */
    static float bottom(boolean allBelow) {
        return Metrics.SCREEN_H - Metrics.SAFE - (allBelow ? Metrics.PEEK_H : 0);
    }

    static float cardsY(boolean allBelow) {
        return bottom(allBelow) - cardH();
    }

    /** The title of the cards row. */
    static float cardsLabelY(boolean allBelow) {
        return cardsY(allBelow) - LABEL_H - 2;
    }

    /** Height of the window of Home's one row of apps: the tile, its name and the space above. */
    static float appsH() {
        return Metrics.rowH() + APPS_PAD;
    }

    static float appsY(boolean allBelow) {
        return cardsLabelY(allBelow) - ROW_GAP - appsH();
    }

    /** The title of the apps row sits just above the tiles. */
    static float appsLabelY(boolean allBelow) {
        return appsY(allBelow) + APPS_PAD - LABEL_H - 2;
    }

    static float heroY(boolean allBelow) {
        return appsLabelY(allBelow) - 6 - heroH();
    }

    /** The width of a row of {@code cards} cards with the gaps between them. */
    static float railWidth(int cards) {
        return cards <= 0 ? 0 : cards * cardW() + (cards - 1) * CARD_GAP;
    }

    /**
     * How far the row of cards is scrolled left when card {@code index} has focus, so the card is
     * fully on screen between the side margins. {@code current} is how far it is scrolled now.
     */
    static float scrollFor(int index, int cards, float current) {
        float left = Metrics.INSET + index * (cardW() + CARD_GAP);
        float right = left + cardW();
        float off = current;
        if (right - off > 960 - Metrics.INSET) off = right - (960 - Metrics.INSET);
        if (left - off < Metrics.INSET) off = left - Metrics.INSET;
        float max = Math.max(0, railWidth(cards) + 2 * Metrics.INSET - 960);
        return Math.max(0, Math.min(off, max));
    }
}
