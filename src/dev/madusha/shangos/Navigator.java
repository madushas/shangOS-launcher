package dev.madusha.shangos;

import android.view.View;
import android.widget.FrameLayout;

import java.util.Collections;

/**
 * Which page is shown and how the launcher moves between them: Home, Apps and Settings, the
 * rebuild of a page, the entrance of its parts, Home pressed on Home, and the Back key (decided by
 * {@link BackPolicy}, carried out here). Also answers the tab bar ({@link Chrome.Host}), because
 * the tabs only ever ask which page is shown and to show another.
 *
 * <p>Built before the parts it drives (the parts' hosts point back at it), then given them once by
 * {@link #wire}; nothing calls it between the two.
 */
final class Navigator implements Chrome.Host, QuickPanel.Host {
    private final Prefs prefs;
    private final Ui ui;
    private final Feedback feedback;
    private final Performance performance;
    private final FrameLayout root, content;
    private final BackPolicy.State backState = new BackPolicy.State();
    private final MovieNight movieNight = new MovieNight();

    private String page = "home";

    /** The wallpaper is pale (Daybreak by day): text and glyphs turn dark and glass turns white. */
    private boolean light;

    /** The first page after the launcher starts rises in (Pages.rise). */
    private boolean intro = true;

    /** An app was opened from here and Home has not come back to the front yet. */
    private boolean appOpen;

    private Wallpaper wallpaper;
    private Chrome chrome;
    private Hero hero;
    private Pages pages;
    private SettingsScreen settings;
    private Overlays overlays;
    private DaylightSync daylightSync;
    private AppRepo repo;
    private PowerMenu powerMenu;
    private Lifecycle lifecycle;
    private PageMotion pageMotion;
    private QuickPanel quickPanel;
    private ProfileLink profiles;
    private KidLock kidLock;

    Navigator(
            Prefs prefs,
            Ui ui,
            Feedback feedback,
            Performance performance,
            FrameLayout root,
            FrameLayout content) {
        this.prefs = prefs;
        this.ui = ui;
        this.feedback = feedback;
        this.performance = performance;
        this.root = root;
        this.content = content;
    }

    /** Gives the navigator the parts it drives; also decides the first text colour. */
    void wire(
            Wallpaper wallpaper,
            Chrome chrome,
            Hero hero,
            Pages pages,
            SettingsScreen settings,
            Overlays overlays,
            DaylightSync daylightSync,
            AppRepo repo,
            PowerMenu powerMenu,
            Lifecycle lifecycle) {
        this.wallpaper = wallpaper;
        this.chrome = chrome;
        this.hero = hero;
        this.pages = pages;
        this.settings = settings;
        this.overlays = overlays;
        this.daylightSync = daylightSync;
        this.repo = repo;
        this.powerMenu = powerMenu;
        this.lifecycle = lifecycle;
        pageMotion = new PageMotion(ui, content);
        // Daybreak (pale by day, dark after sunset) is the default wallpaper, so the text colour
        // is decided before the first frame.
        light = daylightSync.pale();
    }

    void bindQuickPanel(QuickPanel panel) {
        quickPanel = panel;
    }

    void bindProfiles(ProfileLink link) {
        profiles = link;
    }

    void bindKidLock(KidLock lock) {
        kidLock = lock;
    }

    // ---- state the collaborators read ----

    @Override
    public String page() {
        return page;
    }

    @Override
    public boolean light() {
        return light;
    }

    /** Null until {@link #wire}: hosts that can be asked earlier check. */
    Wallpaper wallpaper() {
        return wallpaper;
    }

    /** An app was opened from here: Home keeps it selected for the way back. */
    void opened(App app) {
        pages.select(app.pkg);
        appOpen = true;
    }

    /** The order or visibility of {@code app} changed (its menu): rebuild the page around it. */
    void changed(App app) {
        changedKey(app.pkg);
    }

    /** A Home item (app package or folder key) changed: rebuild the page focusing it. */
    void changedKey(String key) {
        pages.selectKey(key);
        showPage(page, true);
    }

    /** Opens the folder panel for {@code folderId} when Home is showing. */
    void openFolder(String folderId) {
        if (page.equals("home")) pages.openFolder(folderId);
    }

    /** Home's apps or names were chosen elsewhere (the first-run guide): build the page again. */
    void refresh() {
        if (page.equals("home")) showPage(page, true);
    }

    /** True once after an app was opened from here (Home is back in front: focus its tile). */
    boolean takeReturning() {
        boolean returning = appOpen;
        appOpen = false;
        return returning;
    }

    /**
     * The remote's Search key: opens app search on the All apps surfaces (the Apps tab, or Home
     * when all apps are below it) unless another overlay is open, in which case the overlay keeps
     * the key. False everywhere else, so normal key handling is unchanged.
     */
    boolean searchKey() {
        if (overlays == null
                || pages == null
                || overlays.isOpen()
                || pages.grabActive()) return false;
        if (!ProfileRules.canSearch(prefs.currentProfile())) {
            overlays.notice(
                    ui.string(R.string.common_not_available_kids_mode),
                    ui.string(R.string.navigator_search_kids));
            return true;
        }
        if (!page.equals("apps") && !(page.equals("home") && prefs.appsBelow())) return false;
        pages.openSearch();
        return true;
    }

    /**
     * The remote's Menu key, and the top-bar quick-panel button: opens the Quick panel unless an
     * overlay or the first-run guide is open, a grab is in progress, or the profile may not use it.
     */
    boolean quickPanel() {
        if (overlays == null
                || pages == null
                || overlays.isOpen()
                || pages.grabActive()
                || quickPanel == null) return false;
        if (!KidPolicy.canUseQuickPanel(prefs.currentProfile())) {
            overlays.notice(
                    ui.string(R.string.common_not_available_kids_mode),
                    ui.string(R.string.navigator_quick_panel_kids));
            return false;
        }
        quickPanel.open();
        return quickPanel.isOpen();
    }

    /** Home pressed. On Home itself (the launcher was in front): back to the first app and widget. */
    void homePressed(boolean wasInFront) {
        // Coming back from an app: Home was never torn down, so reuse it (every tile, widget and
        // listener stays) instead of inflating the page again. Only focus and the hero catch up.
        if (ReturnPolicy.reuse(wasInFront, page, content.getChildCount() > 0)) {
            root.post(
                    () -> {
                        hero.hold(false);
                        pages.focusFirst();
                        pages.refreshHero();
                    });
            return;
        }
        // Home pressed on Home: back to the first app and widget page.
        if (wasInFront) pages.selectDefault();
        showPage("home", true);
    }

    /** The page is built again in the same place (the colours or the apps changed). */
    void rebuild() {
        showPage(page, true);
    }

    // ---- showing a page ----

    @Override
    public void showPage(String next, boolean focus) {
        if ("settings".equals(next) && !KidPolicy.canOpenSettings(prefs.currentProfile())) {
            if (overlays != null && !overlays.isOpen())
                overlays.notice(
                        ui.string(R.string.common_not_available_kids_mode),
                        ui.string(R.string.navigator_settings_kids));
            return;
        }
        String previous = page;
        boolean transition = repo.loaded() && !previous.equals(next) && feedback.motion();
        pageMotion.cancel();
        pages.clear();
        content.animate().cancel();
        content.setAlpha(1);
        content.setTranslationX(0);
        content.removeAllViews();
        if ("settings".equals(previous) && !"settings".equals(next)) settings.leave();
        settings.clear();
        page = next;
        // A tab keeps focus while it switches pages: its own label (with "selected") is the one
        // announcement, so don't say the page again. Every other way in announces the page.
        if (!previous.equals(next) && (chrome == null || !chrome.tabFocused())) announcePage(next);
        hero.reset(page.equals("home"));
        light = daylightSync.pale();
        ui.frost.setEnabled(prefs.glass() && performance.tier() != Hardware.Tier.LIGHT);
        chrome.paint();
        chrome.setClockVisible(prefs.clock());
        chrome.moveIndicator(transition);
        wallpaper.update();
        wallpaper.rest();
        wallpaper.syncAmbient();
        chrome.shade().animate().cancel();
        chrome.shade().setAlpha(page.equals("settings") ? 1 : 0);
        if (page.equals("settings")) {
            settings.show(focus);
            animatePage(previous, transition, !focus);
            return;
        }
        pages.build(content, page.equals("home"));
        boolean cold = intro && repo.loaded() && !transition && feedback.motion();
        if (cold && pages.rise()) intro = false;
        final boolean greet = page.equals("home") && !appOpen;
        if (focus)
            root.post(
                    () -> {
                        hero.hold(greet);
                        pages.focusFirst();
                    });
        animatePage(previous, transition, !focus);
    }

    /** {@code quick}: browsing with the tab bar, so the page changes at once (150 ms). */
    private void animatePage(String previous, boolean transition, boolean quick) {
        if (!transition) return;
        int direction = tabIndex(page) >= tabIndex(previous) ? 1 : -1;
        pageMotion.enter(
                page.equals("settings") ? Collections.emptyList() : pages.entering(),
                direction,
                quick);
    }

    private static int tabIndex(String page) {
        return page.equals("home") ? 0 : page.equals("apps") ? 1 : 2;
    }

    /** Says the page once when it changes, so a tab switch is heard even though focus stays put. */
    private void announcePage(String shown) {
        int id =
                shown.equals("settings")
                        ? R.string.tab_settings
                        : shown.equals("apps") ? R.string.tab_apps : R.string.tab_home;
        A11y.announce(content, ui.string(id));
    }

    /** Settings again, with the row {@code id} (see {@link SettingsRows}) selected. */
    void reload(String id) {
        if (!KidPolicy.canOpenSettings(prefs.currentProfile())) return;
        settings.showSectionOf(id);
        showPage("settings", false);
        settings.focusRow(id);
        profileChanged();
    }

    /** The profile list or current name changed: refresh the top-bar button and chip room. */
    void profileChanged() {
        if (chrome != null) chrome.refreshProfile();
    }

    // ---- Back ----

    /** Fills the snapshot {@link BackPolicy} decides from. */
    private BackPolicy.State snapshot() {
        BackPolicy.State s = backState;
        s.page = page;
        s.grabActive = pages.grabActive();
        s.settingsRowFocused = settings.rowFocused();
        s.overlayOpen = overlays.isOpen();
        s.locked = kidLock != null && kidLock.locked();
        s.guardActive = lifecycle.backGuardActive();
        s.stageLevel = pages.level();
        s.widgetPage = pages.widgetPage();
        s.gridScroll = pages.gridScroll();
        return s;
    }

    void back() {
        switch (BackPolicy.decide(snapshot())) {
            case CANCEL_GRAB:
                pages.cancelGrab();
                break;
            case SETTINGS_TO_SECTIONS:
                settings.focusSections();
                break;
            case IGNORE:
                break; // see Lifecycle.onResume
            case CLOSE_OVERLAY:
                overlays.close(true);
                break;
            case SHOW_HOME:
                showPage("home", true);
                break;
            case WIDGETS_TO_FIRST_PAGE:
                pages.rewindWidgets();
                if (movieNight.isActive()) pages.focusFirst();
                else chrome.tab(0).requestFocus();
                break;
            case STAGE_GRID_TO_TOP:
            case STAGE_DOWN:
            case GRID_TO_TOP:
                if (!pages.rewindGrid()) {
                    if (movieNight.isActive()) pages.focusFirst();
                    else chrome.tab(0).requestFocus();
                }
                break;
            case FOCUS_HOME_TAB:
                if (movieNight.isActive()) pages.focusFirst();
                else chrome.tab(0).requestFocus();
                break;
        }
    }

    // ---- what the tab bar asks ----

    @Override
    public boolean motion() {
        return feedback.motion();
    }

    @Override
    public void click() {
        feedback.click();
    }

    @Override
    public View firstWidget() {
        return pages.firstWidget();
    }

    @Override
    public void power() {
        if (!KidPolicy.isAdult(prefs.currentProfile())) {
            overlays.notice(
                    ui.string(R.string.common_not_available_kids_mode),
                    ui.string(R.string.navigator_power_kids));
            return;
        }
        feedback.click();
        powerMenu.open();
    }

    @Override
    public void openQuickPanel() {
        quickPanel();
    }

    @Override
    public void focusFirst() {
        if (page.equals("settings")) settings.focusSections();
        else pages.focusFirst();
    }

    // ---- Quick panel and Movie night ----

    @Override
    public boolean movieNightActive() {
        return movieNight.isActive();
    }

    @Override
    public boolean toggleMovieNight() {
        boolean on = movieNight.toggle();
        A11y.announce(
                root,
                ui.string(
                        on ? R.string.announce_movie_night_on
                                : R.string.announce_movie_night_off));
        if (chrome != null) chrome.setMovieNight(on);
        if (wallpaper != null) {
            if (on) wallpaper.stageOff();
            wallpaper.syncAmbient();
        }
        return on;
    }

    @Override
    public boolean switchProfileAvailable() {
        return profiles != null
                && ProfileRules.switchAvailable(prefs.profiles(), prefs.currentProfile());
    }

    @Override
    public boolean switchProfile() {
        if (profiles == null || !switchProfileAvailable()) return false;
        profiles.openSwitch();
        return true;
    }

    @Override
    public void openProfileSwitch() {
        if (profiles == null) return;
        profiles.openSwitch();
    }

    @Override
    public void openSettings() {
        if (!KidPolicy.canOpenSettings(prefs.currentProfile())) return;
        showPage("settings", true);
    }
}
