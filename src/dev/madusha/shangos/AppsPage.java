package dev.madusha.shangos;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;

import java.util.List;

/** The Apps tab: the greeting and the grid of every app. */
final class AppsPage implements AppGrid.Page {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Hero hero;
    private final Feedback feedback;
    private final Pages.Host host;
    private final Selection selection;
    private AppGrid grid;
    private FrameLayout heroView;

    AppsPage(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Hero hero,
            Feedback feedback,
            Pages.Host host,
            Selection selection) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.hero = hero;
        this.feedback = feedback;
        this.host = host;
        this.selection = selection;
    }

    /** Adds the Apps tab to {@code content}. */
    void build(FrameLayout content) {
        heroView = hero.build(false);
        if (hero.backdrop() != null) content.addView(hero.backdrop(), ui.pos(960, 220, 0, 72));
        content.addView(heroView, ui.pos(864, 88, 48, 100));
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
                        new AppsGridSource(prefs, repo, true),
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
        if (grid != null) grid.focusSelected();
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
        host.pageTab().requestFocus();
    }

    @Override
    public void openFolder(Folders.Folder folder) {}
}
