package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * The Home and Apps pages as the launcher sees them: builds the one that is shown into the content
 * frame and passes everything else on to it. {@link HomePage} and {@link AppsPage} do the work;
 * what they share (which app is selected) lives here.
 */
final class Pages {
    /** What the pages need from the launcher. */
    interface Host extends AppGrid.Host, SearchPanel.Host {
        /** True while the launcher is in front. */
        boolean started();

        /** The tab bar's tab {@code index}. */
        View tab(int index);

        /** The tab of the page being shown. */
        View pageTab();

        /** True while Movie night hides the top bar (there is no tab above to focus). */
        boolean topBarHidden();

        /** The central launch guard for deep links, programme intents and widgets. */
        void launchIntent(Intent intent, String pkgHint);
    }

    private final Prefs prefs;
    private final AppRepo repo;
    private final Selection selection = new Selection(AppOrder.PINNED[0]);
    private final SearchPanel search;
    private final HomePage widgetsHome;
    private final ContentHomePage contentHome;
    private final AppsPage apps;
    /** The Home page built last: the style can change between builds, never during one. */
    private HomePageView home;
    private boolean onHome = true;

    Pages(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Performance performance,
            Hero hero,
            Feedback feedback,
            Overlays overlays,
            Host host,
            NowPlayingSession session) {
        this.prefs = prefs;
        this.repo = repo;
        search =
                new SearchPanel(
                        activity,
                        ui,
                        prefs,
                        repo,
                        performance,
                        feedback,
                        host,
                        overlays,
                        () -> focusFirst());
        widgetsHome =
                new HomePage(
                        activity,
                        ui,
                        prefs,
                        repo,
                        hero,
                        feedback,
                        host,
                        overlays,
                        selection,
                        session,
                        search::open);
        contentHome =
                new ContentHomePage(
                        activity,
                        ui,
                        prefs,
                        repo,
                        feedback,
                        host,
                        overlays,
                        selection,
                        session,
                        search::open);
        home = widgetsHome;
        apps =
                new AppsPage(
                        activity, ui, prefs, repo, hero, feedback, host, selection, search::open);
    }

    /** The apps to show: all of them (the Apps tab) or those not hidden (Home). */
    ArrayList<App> visibleApps(boolean all) {
        return AppOrder.visible(repo, prefs, all);
    }

    // ---- selection ----

    /** The app whose tile gets focus when a page is shown. */
    void select(String pkg) {
        selection.key = pkg;
    }

    /** The Home tile (app package or {@code f:id} folder key) that gets focus. */
    void selectKey(String key) {
        selection.key = key;
    }

    /** Opens the folder panel for {@code folderId} when Home is showing. */
    void openFolder(String folderId) {
        if (onHome) home.openFolder(folderId);
    }

    /** Opens the All apps search overlay (the Search key and the Search pills). */
    void openSearch() {
        if (!KidPolicy.canSearch(prefs.currentProfile())) return;
        search.open();
    }

    /** The installed app list changed while the overlay may be open: filter it again. */
    void refreshSearch() {
        search.refresh();
    }

    /** Home starts on the first pinned app, its first widget page and without the panel. */
    void selectDefault() {
        selection.reset();
        home.park();
    }

    // ---- building ----

    /** A page is about to be rebuilt: stop its tiles and remember what it was showing. */
    void clear() {
        if (onHome) home.clear();
        else apps.clear();
    }

    /** Adds the Home ({@code onHome}) or Apps page to {@code content}. */
    void build(FrameLayout content, boolean onHome) {
        this.onHome = onHome;
        if (onHome) home = HomeStyle.content(prefs.homeStyle()) ? contentHome : widgetsHome;
        if (onHome) home.build(content);
        else apps.build(content);
    }

    /** See {@link AppGrid#rise}: false when there are no tiles to show yet. */
    boolean rise() {
        return onHome ? home.rise() : apps.rise();
    }

    /** The views that slide in with the page: the messages and the tiles. */
    List<View> entering() {
        ArrayList<View> views = new ArrayList<>();
        if (onHome) home.entering(views);
        else apps.entering(views);
        return views;
    }

    // ---- focus and Back ----

    /** Focuses the selected app's tile, else the first one. */
    void focusFirst() {
        if (onHome) home.focusFirst();
        else apps.focusFirst();
    }

    /** The hero shows the selected app again: it may have been opened since it was last shown. */
    void refreshHero() {
        if (onHome) home.refreshHero();
        else apps.refreshHero();
    }

    /** Home's first widget, or null when there are none. */
    View firstWidget() {
        return onHome ? home.firstWidget() : null;
    }

    boolean rewindWidgets() {
        return onHome && home.rewindWidgets();
    }

    boolean rewindGrid() {
        return onHome ? home.rewindGrid() : apps.rewindGrid();
    }

    boolean grabActive() {
        return onHome ? home.grabActive() : apps.grabActive();
    }

    boolean cancelGrab() {
        return onHome ? home.cancelGrab() : apps.cancelGrab();
    }

    /** 1 while the panel below Home is up, else 0. */
    int level() {
        return onHome ? home.level() : 0;
    }

    int widgetPage() {
        return onHome ? home.widgetPage() : 0;
    }

    int gridScroll() {
        return onHome ? home.gridScroll() : apps.gridScroll();
    }

    // ---- lifecycle ----

    void resume() {
        home.resume();
    }

    void pause() {
        home.pause();
        apps.pause();
        search.pause();
    }

    void refreshWidgets() {
        home.refreshWidgets();
    }

    /** Forget the widgets, so the next build starts on their first page. */
    void resetWidgets() {
        home.resetWidgets();
    }
}
