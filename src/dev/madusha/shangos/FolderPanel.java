package dev.madusha.shangos;

import android.app.Activity;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * The folder panel: a full-screen overlay with the folder's name and a D-pad grid of its installed,
 * non-hidden members, using the same {@link AppGrid} and app tile style as the rest of Home. OK
 * launches an app and its Menu opens the app menu (with Remove from folder); Back closes the panel
 * and returns focus to the folder tile that opened it. The overlay traps focus so the d-pad cannot
 * leak to Home behind it.
 */
final class FolderPanel {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final Pages.Host host;
    private final Overlays overlays;
    private AppGrid grid;

    FolderPanel(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            Pages.Host host,
            Overlays overlays) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.host = host;
        this.overlays = overlays;
    }

    void open(Folders.Folder requested) {
        Folders.Folder folder =
                requested == null
                        ? null
                        : Folders.find(Folders.parse(prefs.folders()), requested.id);
        if (folder == null) return;
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        TextView title = ui.line(folder.name, Metrics.DISPLAY, Theme.WHITE, "sans-serif-medium");
        title.setLetterSpacing(-.02f);
        title.setAccessibilityHeading(true);
        o.addView(title, ui.pos(760, 44, 48, 28));
        overlays.announce(folder.name);
        int count = HomeData.visibleMembers(folder, prefs, repo).size();
        o.addView(
                ui.text(
                        ui.plural(R.plurals.common_app_count, count, count),
                        Metrics.CAPTION,
                        Theme.textWhite(0x99),
                        "sans-serif"),
                ui.pos(600, 20, 49, 76));
        grid =
                new AppGrid(
                        activity,
                        ui,
                        prefs,
                        repo,
                        feedback,
                        host,
                        new Selection(null),
                        GridSpec.folder(),
                        new FolderGridSource(prefs, repo, ui, folder.id),
                        page);
        grid.build(o);
        overlays.post(() -> {
            if (grid != null) grid.focusIndex(0);
        });
    }

    void pause() {
        if (grid != null) grid.pause();
    }

    private final AppGrid.Page page =
            new AppGrid.Page() {
                public void selected(GridItem item) {}

                public void blurred() {}

                public boolean below(int column, float x) {
                    return false;
                }

                public void above(float x) {}

                public void openFolder(Folders.Folder folder) {}
            };
}
