package dev.madusha.shangos;

import android.app.Activity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.List;

/** The Apps tab: the greeting, the Search pill and the grid of every app. */
final class AppsPage implements AppGrid.Page {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Hero hero;
    private final Feedback feedback;
    private final Pages.Host host;
    private final Selection selection;
    private final Runnable openSearch;
    private AppGrid grid;
    private FrameLayout heroView;
    private TextView searchButton;

    AppsPage(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Hero hero,
            Feedback feedback,
            Pages.Host host,
            Selection selection,
            Runnable openSearch) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.hero = hero;
        this.feedback = feedback;
        this.host = host;
        this.selection = selection;
        this.openSearch = openSearch;
    }

    /** Adds the Apps tab to {@code content}. */
    void build(FrameLayout content) {
        heroView = hero.build(false);
        if (hero.backdrop() != null) content.addView(hero.backdrop(), ui.pos(960, 220, 0, 72));
        content.addView(
                heroView,
                ui.pos(864, Metrics.heroSlotH(), 48, Metrics.appsHeroY(Metrics.heroSlotH())));
        searchButton =
                SearchPanel.button(
                        ui, host.light(), SearchPanel.ENTRY_H, feedback, openSearch);
        searchButton.setOnKeyListener(
                (v, key, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (key == KeyEvent.KEYCODE_DPAD_UP) {
                        if (host.topBarHidden()) return false;
                        host.pageTab().requestFocus();
                        return true;
                    }
                    if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (grid != null && grid.size() > 0) {
                            feedback.moved(0, 1);
                            grid.focusSelected();
                        }
                        return true;
                    }
                    return key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
                });
        content.addView(
                searchButton,
                ui.pos(
                        SearchPanel.ENTRY_W,
                        SearchPanel.ENTRY_H,
                        960 - Metrics.INSET - SearchPanel.ENTRY_W,
                        ChromeLayout.bottom() + 2));
        if (!KidPolicy.canSearch(prefs.currentProfile())) searchButton.setVisibility(View.GONE);
        grid =
                new AppGrid(
                        activity,
                        ui,
                        prefs,
                        repo,
                        feedback,
                        host,
                        selection,
                        GridSpec.apps(),
                        new AppsGridSource(prefs, repo, ui, true),
                        this);
        grid.build(content);
    }

    void clear() {
        host.wallpaper().stageOff();
        if (grid != null) grid.clear();
    }

    void pause() {
        if (grid != null) grid.pause();
    }

    /** See {@link AppGrid#rise}. */
    boolean rise() {
        return grid != null && grid.rise(heroView, null);
    }

    void entering(List<View> out) {
        if (grid != null) grid.entering(out);
    }

    void focusFirst() {
        if (grid != null && grid.size() > 0) grid.focusSelected();
        else if (searchButton != null && searchButton.getVisibility() == View.VISIBLE)
            searchButton.requestFocus();
        else if (!host.topBarHidden()) host.pageTab().requestFocus();
    }

    void refreshHero() {
        App app = grid == null ? null : grid.selectedApp();
        if (app != null) hero.select(app);
    }

    boolean rewindGrid() {
        return grid != null && grid.rewind();
    }

    boolean grabActive() {
        return grid != null && grid.grabActive();
    }

    boolean cancelGrab() {
        return grid != null && grid.cancelGrab();
    }

    int gridScroll() {
        return grid != null ? grid.scrollY() : 0;
    }

    // ---- AppGrid.Page ----

    @Override
    public void selected(GridItem item) {
        if (item.app != null) hero.select(item.app);
    }

    @Override
    public void blurred() {}

    @Override
    public boolean below(int column, float x) {
        return false;
    }

    @Override
    public void above(float x) {
        if (searchButton != null && searchButton.getVisibility() == View.VISIBLE) {
            feedback.moved(0, -1);
            searchButton.requestFocus();
        } else if (!host.topBarHidden()) host.pageTab().requestFocus();
    }

    @Override
    public void openFolder(Folders.Folder folder) {}
}
