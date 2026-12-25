package dev.madusha.shangos;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Path;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Home with every app on a second panel below it (Settings, Appearance, All apps). Two panels on
 * one stage: Down on the last row of Home slides the second panel up (Home fades back), Up on
 * the first row of the grid, or Back, slides it down. Only the header of the second panel shows
 * on Home, at the bottom edge: a chevron that bobs, and "All apps" with the count.
 *
 * <p>While one panel is up the other cannot take focus, so no focus search lands on a tile that
 * is off screen.
 */
final class AllApps {
    /** Where the second panel's header sits on Home, and where it sits once the stage is up. */
    static final float PEEK_Y = Metrics.ALL_APPS_PEEK_Y, TOP_Y = 100;

    /** How far the stage slides. */
    static final float SLIDE = PEEK_Y - TOP_Y;

    /** Where the grid starts inside the second panel (below its header), and how tall it is. */
    static final float GRID_Y = 28, GRID_H = 513 - TOP_Y - GRID_Y;

    private static final float SCRIM_H = 76, REST = .74f, TITLE_W = 290;
    private static final long SLIDE_MS = 460, FADE_MS = 300;
    /** How many times the bob plays after the panel settles, then Home rests. */
    private static final int BOB_CYCLES = 3;
    private static final float HOME_SHARE = .3f, GRID_TRAIL = 36;

    private final Activity activity;
    private final Ui ui;
    private final AppRepo repo;
    private final Feedback feedback;
    private final Prefs prefs;
    private final AppGrid.Host host;
    private final boolean light;
    private final Runnable openSearch;
    private final FrameLayout stage, home, panel;
    private final Chevron chevron;
    private LinearLayout capsule;
    private TextView label, searchButton;
    private TextView title; // the grid's position and the focused app, like the shelf title
    private final StringBuilder titleText = new StringBuilder(48);
    private int titleAt = -1; // what the title shows now: position and package
    private String titlePkg = "";
    private View stack;
    private final boolean tight = Metrics.homeRowPad(1) < 12;
    private View gridView;
    /** Home's row of apps, and the grid of all apps on the panel. */
    private AppGrid row, grid;
    /** The key the panel's grid focuses when it is first built. */
    private String selectedKey = "";
    private ObjectAnimator bob;
    private int level;

    AllApps(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            AppGrid.Host host,
            boolean light,
            int level,
            Runnable openSearch) {
        this.activity = activity;
        this.ui = ui;
        this.repo = repo;
        this.feedback = feedback;
        this.prefs = prefs;
        this.host = host;
        this.light = light;
        this.level = level;
        this.openSearch = openSearch;
        stage = new FrameLayout(activity);
        // The second panel is 540 tall from PEEK_Y, so it reaches past the base; clip at the base
        // edge (the screen edge on 16:9) so its closing fade never draws into a 4:3 letterbox.
        stage.setClipChildren(true);
        home = new FrameLayout(activity);
        home.setClipChildren(false);
        panel = new FrameLayout(activity);
        panel.setClipChildren(false);
        chevron = new Chevron(activity, Theme.text(light, 0xDD), ui.px(2));
    }

    /** The small title above Home's row of apps. */
    static TextView shelf(Ui ui, boolean light) {
        TextView title =
                ui.text(
                        ui.string(R.string.all_apps_shelf_title),
                        Metrics.CAPTION,
                        Theme.text(light, 0x99),
                        "sans-serif-medium");
        title.setLetterSpacing(.06f);
        return title;
    }

    /** Puts the stage in {@code content}; Home's views go into the returned panel. */
    FrameLayout attach(FrameLayout content) {
        content.addView(stage, ui.pos(960, 540, 0, 0));
        stage.addView(home, ui.pos(960, 540, 0, 0));
        if (!light) { // a soft floor under the header, so it reads on a bright wallpaper
            View scrim = new View(activity);
            GradientDrawable fade =
                    new GradientDrawable(
                            GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[] {Theme.black(0x00), Theme.black(0x4D)});
            scrim.setBackground(fade);
            home.addView(scrim, ui.pos(960, SCRIM_H, 0, 540 - SCRIM_H));
        }
        stage.addView(panel, ui.pos(960, 540, 0, PEEK_Y));
        return home;
    }

    /** Home is built: adds the header, with the app focused last as the grid's choice. */
    void finish(AppGrid homeRow, String selected) {
        row = homeRow;
        selectedKey = selected;
        java.util.List<App> all =
                Promo.on ? Promo.apps(ui) : AppOrder.visible(repo, prefs, true);
        label =
                ui.text(
                        ui.string(R.string.all_apps_label, all.size()),
                        Metrics.BODY,
                        Theme.ink(light, 0xEE),
                        "sans-serif-medium");
        int shown = Math.min(4, all.size());
        stack = shown > 0 ? new IconStack(activity, ui, repo, all.subList(0, shown)) : null;
        capsule = new LinearLayout(activity);
        capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPaddingRelative(ui.px(6), 0, ui.px(14), 0);
        capsule.setBackground(ui.glass(capsule, light, 11));
        if (stack != null)
            capsule.addView(
                    stack,
                    new LinearLayout.LayoutParams(
                            ui.px(IconStack.width(shown)), ui.px(IconStack.SIZE)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(ui.px(shown > 0 ? 10 : 8));
        capsule.addView(label, lp);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ui.px(14), ui.px(9));
        cp.setMarginStart(ui.px(10));
        capsule.addView(chevron, cp);
        // Cozy's tall tiles leave 14 units under their names: only the chevron shows on Home.
        FrameLayout.LayoutParams where =
                new FrameLayout.LayoutParams(
                        -2, ui.px(tight ? 18 : Metrics.PEEK_H), Gravity.CENTER_HORIZONTAL);
        where.topMargin = ui.px(tight ? 6 : 0);
        panel.addView(capsule, where);
        titleAt = -1;
        titlePkg = "";
        title = shelf(ui, light);
        title.setText("");
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setGravity(Gravity.CENTER_VERTICAL);
        float headH = tight ? 18 : Metrics.PEEK_H;
        float headY = tight ? 6 : 0;
        panel.addView(title, ui.pos(TITLE_W, headH, Metrics.INSET + 4, headY));
        searchButton = SearchPanel.button(ui, light, headH, feedback, openSearch);
        searchButton.setOnKeyListener(
                (v, key, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (key == KeyEvent.KEYCODE_DPAD_UP) {
                        if (e.getRepeatCount() == 0) up();
                        return true;
                    }
                    if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                        ensureGrid();
                        feedback.moved(0, 1);
                        grid.focusSelected();
                        return true;
                    }
                    return key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
                });
        panel.addView(
                searchButton,
                ui.pos(
                        SearchPanel.ENTRY_W,
                        headH,
                        960 - Metrics.INSET - SearchPanel.ENTRY_W,
                        headY));
        apply(level, false);
        capsule.setAlpha(level == 1 ? 1 : REST);
        if (level == 0 && feedback.motion()) { // the handle settles in after Home
            capsule.setAlpha(0);
            capsule.setTranslationY(ui.px(8));
            capsule.animate()
                    .alpha(REST)
                    .translationY(0)
                    .setStartDelay(260)
                    .setDuration(360)
                    .setInterpolator(Motion.EASE);
        }
    }

    /**
     * The panel's grid, built the first time the panel is opened rather than with Home: most Home
     * builds (every return from an app, every refresh) never show it, and it is dozens of tiles.
     */
    private void ensureGrid() {
        if (grid != null) return;
        grid =
                new AppGrid(
                        activity,
                        ui,
                        prefs,
                        repo,
                        feedback,
                        host,
                        new Selection(selectedKey),
                        GridSpec.panel(GRID_Y, GRID_H),
                        new AppsGridSource(prefs, repo, ui, true),
                        panelPage);
        grid.build(panel);
        gridView = panel.getChildAt(panel.getChildCount() - 1); // the grid's window
        // finish() may have run with the panel already up (a rebuild kept it): match apply().
        gridView.setAlpha(level == 1 ? 1 : 0);
        gridView.setTranslationY(level == 1 ? 0 : ui.px(GRID_TRAIL));
    }

    /** Focus is on Home's row (the way down is open): the handle brightens and grows a little. */
    void hint(boolean on) {
        if (capsule == null || level == 1) return;
        float scale = on ? 1.05f : 1f;
        capsule.animate().cancel();
        capsule.animate()
                .alpha(on ? 1f : REST)
                .scaleX(scale)
                .scaleY(scale)
                .setStartDelay(0)
                .setDuration(on ? 220 : 160)
                .setInterpolator(Motion.EASE);
    }

    /** Home pressed on Home: the next rebuild shows Home, not the grid. */
    void park() {
        level = 0;
    }

    int level() {
        return level;
    }

    /** Focus goes to the grid (after a rebuild that kept the stage up). */
    void focus() {
        if (level == 1) ensureGrid();
        if (grid != null) grid.focusSelected();
    }

    /** Down on Home's last row: the stage goes up and the grid's tile in {@code column} is focused. */
    boolean down(int column) {
        if (level == 1 || row == null) return false;
        ensureGrid();
        apply(1, true);
        if (!grid.focusIndex(column)) {
            apply(0, false);
            return false;
        }
        feedback.moved(0, 1);
        return true;
    }

    /** Up on the grid's first row: the stage comes down, Home's tiles are made again. */
    void up() {
        if (level == 0) return;
        int column = grid == null ? 0 : Math.max(0, grid.focusedIndex()) % Metrics.columns;
        feedback.moved(0, -1);
        apply(0, true);
        row.refresh();
        if (!row.focusColumn(column)) row.focusSelected();
    }

    /** Back: the grid scrolls to its top, else the stage comes down. Always true while it is up. */
    boolean back() {
        if (grid != null && grid.rewind()) return true;
        up();
        return true;
    }

    boolean cancelGrab() {
        return grid != null && grid.cancelGrab();
    }

    boolean grabActive() {
        return grid != null && grid.grabActive();
    }

    /** Pixels the panel's grid is scrolled. */
    int gridScroll() {
        return grid != null ? grid.scrollY() : 0;
    }

    void pause() {
        if (grid != null) grid.pause();
    }

    void clear() {
        stopBob();
        if (grid != null) grid.clear();
        grid = null;
        gridView = null;
    }

    /** The panel's grid has no greeting and no handle to brighten: only Up leaves it. */
    private final AppGrid.Page panelPage =
            new AppGrid.Page() {
                public void selected(GridItem item) {
                    if (item.app != null) showTitle(item);
                }

                public void blurred() {}

                public boolean below(int column, float x) {
                    return false;
                }

                public void above(float x) {
                    if (searchButton != null && searchButton.getVisibility() == View.VISIBLE) {
                        feedback.moved(0, -1);
                        searchButton.requestFocus();
                    } else up();
                }

                public void openFolder(Folders.Folder folder) {}
            };

    /**
     * "37 of 142 \u00B7 Name" above the grid. Only a changed position is written (a held key repeats
     * faster than it moves), into one reused builder; the one string TextView keeps is all it makes.
     */
    private void showTitle(GridItem item) {
        if (title == null || grid == null) return;
        int at = grid.focusedIndex();
        if (!GridTitle.valid(at, grid.size())) return;
        if (at == titleAt && item.key.equals(titlePkg)) return;
        titleAt = at;
        titlePkg = item.key;
        title.setText(GridTitle.write(ui, titleText, at, grid.size(), item.label));
    }

    private void apply(int to, boolean animate) {
        level = to;
        boolean up = to == 1;
        if (searchButton != null)
            searchButton.setVisibility(
                    up && KidPolicy.canSearch(prefs.currentProfile()) ? View.VISIBLE : View.GONE);
        home.setDescendantFocusability(
                up ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_AFTER_DESCENDANTS);
        panel.setDescendantFocusability(
                up ? ViewGroup.FOCUS_AFTER_DESCENDANTS : ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        // Depth: the panel travels the whole way, Home only a third of it as it fades, and the
        // grid trails its panel a little and settles after it.
        float homeY = up ? -ui.px(SLIDE * HOME_SHARE) : 0;
        float panelY = up ? -ui.px(SLIDE) : 0;
        float gridY = up ? 0 : ui.px(GRID_TRAIL);
        home.animate().cancel();
        panel.animate().cancel();
        chevron.animate().cancel();
        capsule.animate().cancel();
        title.animate().cancel();
        if (gridView != null) gridView.animate().cancel();
        if (animate && feedback.motion()) {
            home.animate()
                    .alpha(up ? 0 : 1)
                    .translationY(homeY)
                    .setStartDelay(0)
                    .setDuration(FADE_MS)
                    .setInterpolator(Motion.SHEET)
                    .withLayer();
            panel.animate()
                    .translationY(panelY)
                    .setDuration(SLIDE_MS)
                    .setInterpolator(Motion.SHEET);
            if (gridView != null)
                gridView.animate()
                        .alpha(up ? 1 : 0)
                        .translationY(gridY)
                        .setStartDelay(up ? 80 : 0)
                        .setDuration(up ? 380 : 200)
                        .setInterpolator(Motion.SHEET)
                        .withLayer();
            title.animate()
                    .alpha(up ? 1 : 0)
                    .translationY(gridY)
                    .setStartDelay(up ? 80 : 0)
                    .setDuration(up ? 380 : 200)
                    .setInterpolator(Motion.SHEET);
            chevron.animate().rotation(up ? 180 : 0).setDuration(FADE_MS);
            capsule.animate()
                    .alpha(up ? 1 : REST)
                    .scaleX(1)
                    .scaleY(1)
                    .setStartDelay(0)
                    .setDuration(FADE_MS);
        } else {
            home.setAlpha(up ? 0 : 1);
            home.setTranslationY(homeY);
            panel.setTranslationY(panelY);
            if (gridView != null) {
                gridView.setAlpha(up ? 1 : 0);
                gridView.setTranslationY(gridY);
            }
            title.setAlpha(up ? 1 : 0);
            title.setTranslationY(gridY);
            chevron.setRotation(up ? 180 : 0);
        }
        if (tight) { // Cozy: the name and the icons show only once the panel is up
            label.setVisibility(up ? View.VISIBLE : View.GONE);
            if (stack != null) stack.setVisibility(up ? View.VISIBLE : View.GONE);
        }
        stopBob();
        // The bob is an affordance while the panel is down, not a wallpaper: it plays a few times
        // and rests, so an idle Home is still still (a forever-REVERSE animator burns a whole core
        // on the sticks this runs on).
        if (!up && feedback.motion()) {
            bob = ObjectAnimator.ofFloat(chevron, View.TRANSLATION_Y, 0, ui.px(3));
            bob.setDuration(760);
            bob.setRepeatCount(BOB_CYCLES);
            bob.setRepeatMode(ObjectAnimator.REVERSE);
            bob.start();
        }
    }

    private void stopBob() {
        if (bob != null) bob.cancel();
        bob = null;
        chevron.setTranslationY(0);
    }

    /** A downward chevron, drawn once into a cached path. */
    private static final class Chevron extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Chevron(Context context, int color, float stroke) {
            super(context);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStrokeWidth(stroke);
            paint.setColor(color);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            path.reset();
            path.moveTo(w * .1f, h * .2f);
            path.lineTo(w * .5f, h * .8f);
            path.lineTo(w * .9f, h * .2f);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawPath(path, paint);
        }
    }
}
