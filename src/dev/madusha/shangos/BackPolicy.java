package dev.madusha.shangos;

/**
 * What the Back key does, decided from a snapshot of the launcher and nothing else: no View, no
 * Activity, so every row is unit tested. {@link Navigator} fills a {@link State}, asks {@link
 * #decide} and carries out the answer. The rows, first match wins (docs/dev/ARCHITECTURE.md, "Back"):
 *
 * <ol>
 *   <li>a tile is picked up: put it down where it is
 *   <li>Settings, no dialog, a row has focus: back to the list of sections
 *   <li>a dialog is open: ignored for a moment after returning from a system page, else closed
 *   <li>any page but Home: Home
 *   <li>Home, panel down, widgets past the first page: back to the first page, focus the Home tab
 *   <li>Home, panel up: its grid to the top, and when it is there the panel slides down
 *   <li>Home, grid scrolled: to the top
 *   <li>Home, nothing to rewind: the Home tab takes focus
 * </ol>
 */
final class BackPolicy {
    private BackPolicy() {}

    enum Action {
        /** Put the picked-up tile down where it is. */
        CANCEL_GRAB,
        /** Settings: focus moves from a row to its section. */
        SETTINGS_TO_SECTIONS,
        /** A dialog is open but Back came too soon after returning from a system page. */
        IGNORE,
        CLOSE_OVERLAY,
        SHOW_HOME,
        /** Home's widgets show their first page; the Home tab takes focus. */
        WIDGETS_TO_FIRST_PAGE,
        /** The panel below Home is up and its grid is scrolled: scroll it to the top. */
        STAGE_GRID_TO_TOP,
        /** The panel below Home is up and its grid is at the top: the panel slides down. */
        STAGE_DOWN,
        /** Home's grid is scrolled: scroll it to the top. */
        GRID_TO_TOP,
        FOCUS_HOME_TAB
    }

    /** What Back depends on. One instance is reused; the fields are plain data. */
    static final class State {
        /** "home", "apps" or "settings". */
        String page = "home";

        /** A tile is picked up to be moved (Home row, Apps grid or the panel below Home). */
        boolean grabActive;

        /** Settings: focus is on a row (not on the list of sections). */
        boolean settingsRowFocused;

        boolean overlayOpen;

        /** The Kids limits lock is up: Back can never close it (only a parent PIN can). */
        boolean locked;

        /** Back is ignored for a second after returning from a system page opened from a dialog. */
        boolean guardActive;

        /** 1 while the panel below Home is up, else 0. */
        int stageLevel;

        /** The widget page Home is on, 0 for the first (or when there are no widgets). */
        int widgetPage;

        /** Pixels the grid that Back would rewind is scrolled (the panel's when it is up). */
        int gridScroll;
    }

    static Action decide(State s) {
        if (s.locked) return Action.IGNORE;
        if (s.grabActive) return Action.CANCEL_GRAB;
        boolean settings = s.page.equals("settings");
        if (settings && !s.overlayOpen && s.settingsRowFocused) return Action.SETTINGS_TO_SECTIONS;
        if (s.overlayOpen) return s.guardActive ? Action.IGNORE : Action.CLOSE_OVERLAY;
        if (!s.page.equals("home")) return Action.SHOW_HOME;
        boolean up = s.stageLevel == 1;
        if (!up && s.widgetPage > 0) return Action.WIDGETS_TO_FIRST_PAGE;
        if (up) return s.gridScroll > 0 ? Action.STAGE_GRID_TO_TOP : Action.STAGE_DOWN;
        if (s.gridScroll > 0) return Action.GRID_TO_TOP;
        return Action.FOCUS_HOME_TAB;
    }
}
