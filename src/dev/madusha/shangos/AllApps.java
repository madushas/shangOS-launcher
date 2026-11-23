package dev.madusha.shangos;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Path;
import android.view.Gravity;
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
    static final float PEEK_Y = 516, TOP_Y = 100;

    /** How far the stage slides. */
    static final float SLIDE = PEEK_Y - TOP_Y;

    /** Where the grid starts inside the second panel (below its header), and how tall it is. */
    static final float GRID_Y = 28, GRID_H = 513 - TOP_Y - GRID_Y;

    private static final float SCRIM_H = 76, REST = .74f;
    private static final long SLIDE_MS = 460, FADE_MS = 300;
    private static final float HOME_SHARE = .3f, GRID_TRAIL = 36;

    private final Activity activity;
    private final Ui ui;
    private final AppRepo repo;
    private final Feedback feedback;
    private final AppPages main;
    private final boolean light;
    private final FrameLayout stage, home, panel;
    private final Chevron chevron;
    private LinearLayout capsule;
    private TextView label;
    private View stack;
    private final boolean tight = Metrics.homeRowPad(1) < 12;
    private View gridView;
    private AppPages grid;
    private ObjectAnimator bob;
    private int level;

    AllApps(
            Activity activity,
            Ui ui,
            AppRepo repo,
            Feedback feedback,
            AppPages main,
            boolean light,
            int level) {
        this.activity = activity;
        this.ui = ui;
        this.repo = repo;
        this.feedback = feedback;
        this.main = main;
        this.light = light;
        this.level = level;
        stage = new FrameLayout(activity);
        stage.setClipChildren(false);
        home = new FrameLayout(activity);
        home.setClipChildren(false);
        panel = new FrameLayout(activity);
        panel.setClipChildren(false);
        chevron = new Chevron(activity, Theme.ink(light, 0xDD), ui.px(2));
    }

    /** The small title above Home's row of apps. */
    static TextView shelf(Ui ui, boolean light) {
        TextView title =
                ui.text(
                        "Favourites",
                        Metrics.CAPTION,
                        Theme.ink(light, 0x99),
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
                            new int[] {0x00000000, 0x4D000000});
            scrim.setBackground(fade);
            home.addView(scrim, ui.pos(960, SCRIM_H, 0, 540 - SCRIM_H));
        }
        stage.addView(panel, ui.pos(960, 540, 0, PEEK_Y));
        return home;
    }

    /** Home is built: adds the header and the grid, with the app focused last as its choice. */
    void finish(String selected) {
        java.util.List<App> all = main.visibleApps(true);
        label =
                ui.text(
                        "All apps  \u00B7  " + all.size(),
                        Metrics.BODY,
                        Theme.ink(light, 0xEE),
                        "sans-serif-medium");
        int shown = Math.min(4, all.size());
        stack = shown > 0 ? new IconStack(activity, ui, repo, all.subList(0, shown)) : null;
        capsule = new LinearLayout(activity);
        capsule.setGravity(Gravity.CENTER_VERTICAL);
        capsule.setPadding(ui.px(6), 0, ui.px(14), 0);
        capsule.setBackground(ui.glass(capsule, light, 11));
        if (stack != null)
            capsule.addView(
                    stack,
                    new LinearLayout.LayoutParams(
                            ui.px(IconStack.width(shown)), ui.px(IconStack.SIZE)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = ui.px(shown > 0 ? 10 : 8);
        capsule.addView(label, lp);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ui.px(14), ui.px(9));
        cp.leftMargin = ui.px(10);
        capsule.addView(chevron, cp);
        // Cozy's tall tiles leave 14 units under their names: only the chevron shows on Home.
        FrameLayout.LayoutParams where =
                new FrameLayout.LayoutParams(
                        -2, ui.px(tight ? 18 : Metrics.PEEK_H), Gravity.CENTER_HORIZONTAL);
        where.topMargin = ui.px(tight ? 6 : 0);
        panel.addView(capsule, where);
        grid = main.sibling(this, GRID_Y, GRID_H);
        grid.select(selected);
        grid.build(panel, false);
        gridView = panel.getChildAt(panel.getChildCount() - 1); // the grid's window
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
        if (grid != null) grid.focusFirst();
    }

    /** Down on Home's last row: the stage goes up and the grid's tile in {@code column} is focused. */
    boolean down(int column) {
        if (level == 1 || grid == null) return false;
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
        if (level == 0 || grid == null) return;
        int column = Math.max(0, grid.focusedIndex()) % Metrics.columns;
        feedback.moved(0, -1);
        apply(0, true);
        main.refreshTiles();
        main.focusIndex(column);
    }

    /** Back: the grid scrolls to its top, else the stage comes down. Always true while it is up. */
    boolean back() {
        if (grid != null && grid.rewindGrid()) return true;
        up();
        return true;
    }

    boolean cancelGrab() {
        return grid != null && grid.cancelGrab();
    }

    void pause() {
        if (grid != null) grid.pause();
    }

    void clear() {
        stopBob();
        if (grid != null) grid.clear();
        grid = null;
    }

    private void apply(int to, boolean animate) {
        level = to;
        boolean up = to == 1;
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
            chevron.setRotation(up ? 180 : 0);
        }
        if (tight) { // Cozy: the name and the icons show only once the panel is up
            label.setVisibility(up ? View.VISIBLE : View.GONE);
            if (stack != null) stack.setVisibility(up ? View.VISIBLE : View.GONE);
        }
        stopBob();
        if (!up && feedback.motion()) {
            bob = ObjectAnimator.ofFloat(chevron, View.TRANSLATION_Y, 0, ui.px(3));
            bob.setDuration(760);
            bob.setRepeatCount(ObjectAnimator.INFINITE);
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
