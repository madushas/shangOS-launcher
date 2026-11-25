package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * One app on Home or the Apps tab: a card with its picture, a label that appears on focus, and the
 * remote-control keys that move between tiles. The tile never touches the Activity; everything it
 * needs from the launcher is in {@link Host}.
 */
final class AppTile extends FrameLayout {

    /** What a tile needs from the page that holds it. */
    interface Host {
        boolean motion();

        /** True on a pale wallpaper (dark text). */
        boolean light();

        /** Direction of the last d-pad move: -1, 0 or 1. */
        int directionX();

        int directionY();

        /** How many tiles this page has. */
        int count();

        /** Down on the last row: true if something below Home takes the focus (see AllApps). */
        boolean below(int column);

        /** The tile after {@code from} whose app name starts with {@code initial}, or -1. */
        int find(char initial, int from);

        /** How many rows of tiles are on screen at once: Page Up and Page Down move this many. */
        int pageRows();

        /** Focus arrived on {@code app}: the hero and the remembered selection follow it. */
        void selected(App app);

        /** The wallpaper's light follows the focused column. */
        void follow(int index);

        /** The first row was focused: scroll the grid back to its top. */
        void scrollToTop();

        /** OK: open {@code app}; its window grows out of {@code origin}, the card. */
        void launch(App app, View origin);

        /** Scrolls the page smoothly until {@code tile} (with room for its glow) is in view. */
        void reveal(AppTile tile);

        /** The Menu key: the app's menu (open, first position, hide, App info, Uninstall). */
        void menu(App app);

        /** Hold OK: pick the tile up to move it (and, if it is put down unmoved, its menu). */
        void hold(App app);

        /** True while {@code app}'s tile is picked up. */
        boolean grabbed(App app);

        /** While picked up, the d-pad moved it by {@code step} places (a row is a row of tiles). */
        void nudge(int step);

        /** While picked up, OK put it down. */
        void drop();

        /** True when names are always shown under the tiles, not only on the focused one. */
        boolean names();

        /** Focus left this tile (it may land on another one next). */
        void blurred();

        /** D-pad up from the first row: the widget above x (screen pixels), else the tab bar. */
        void above(float x);

        /** D-pad move to tile {@code next}; the direction feeds the tilt and the sound. */
        void moveTo(int next, int directionX, int directionY);
    }

    /** The app shown and its place in the grid; null and -1 until {@link #bind}. */
    App app;

    int index = -1;

    final AppArt art;
    final FrameLayout face;
    final Shine shine;
    final GradientDrawable rim;
    final TextView label;
    final TileMotion movement;
    private final Ui ui;
    private final AppRepo repo;
    private final Host host;

    AppTile(Context context, Ui ui, AppRepo repo, Host host) {
        super(context);
        this.ui = ui;
        this.repo = repo;
        this.host = host;
        setClipChildren(false);
        setClipToPadding(false);
        setFocusable(true);
        setFocusableInTouchMode(true);
        setSoundEffectsEnabled(false);
        face = new FrameLayout(context);
        GradientDrawable faceBg = ui.shape(Tint.NEUTRAL, Metrics.RADIUS);
        faceBg.setStroke(Math.max(1, ui.px(.6f)), 0x1FFFFFFF);
        face.setBackground(faceBg);
        face.setClipToOutline(Layers.clip());
        face.setElevation(Layers.elevation(ui.px(2)));
        face.setCameraDistance(ui.px(900));
        art = new AppArt(context, ui, repo);
        face.addView(art, new FrameLayout.LayoutParams(-1, -1));
        shine = new Shine(context);
        shine.setAlpha(0);
        face.addView(shine, new FrameLayout.LayoutParams(-1, -1));
        rim = ui.shape(Color.TRANSPARENT, Metrics.RADIUS);
        rim.setStroke(ui.px(1.2f), 0xF0FFFFFF);
        rim.setAlpha(0);
        face.setForeground(rim);
        addView(face, ui.pos(Metrics.tileW, Metrics.tileH, 0, 0));
        label =
                ui.text(
                        "",
                        Metrics.labelSize(),
                        Theme.ink(host.light(), 0xFF),
                        "sans-serif-medium");
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        ui.shadow(label, 6, host.light());
        addView(label, ui.pos(Metrics.tileW + 28, 22, -14, Metrics.tileH + 12));
        movement = new TileMotion(this, ui, host);
        setOnFocusChangeListener((v, focused) -> onFocus(focused));
        setOnClickListener(v -> host.launch(app, face));
        setOnLongClickListener(
                v -> {
                    host.hold(app);
                    return true;
                });
        setOnKeyListener((v, key, e) -> onKey(key, e));
    }

    /**
     * The tile shows {@code item}, number {@code number} in the grid: its picture, name and
     * description, and none of what it showed before (focus, lift, press, a name fading).
     */
    void bind(App item, int number) {
        boolean held = isFocused(); // focus stays on this view: the app on it changed
        app = item;
        index = number;
        animate().cancel();
        setAlpha(1);
        setTranslationX(0);
        setTranslationY(0);
        movement.reset();
        art.rebind(item);
        label.animate().cancel();
        label.setText(item.label);
        label.setTranslationY(0);
        label.setAlpha(Metrics.nameAlpha(host.names(), false));
        rim.setAlpha(0);
        setTranslationZ(0);
        face.setElevation(Layers.elevation(ui.px(2)));
        setContentDescription(item.label + ". OK: open. Hold OK: organize app.");
        if (held) onFocus(true); // the hero, the stage and the scroll follow the new app
    }

    /** Debug builds: puts the tile's clipping and shadow back after {@link Layers} changed them. */
    void layers() {
        face.setClipToOutline(Layers.clip());
        face.setElevation(Layers.elevation(ui.px(isFocused() ? 14 : 2)));
    }

    private void onFocus(boolean f) {
        movement.focus(f);
        face.setElevation(Layers.elevation(ui.px(f ? 14 : 2)));
        rim.setAlpha(f ? 210 : 0);
        label.animate().cancel();
        boolean always = host.names();
        float alpha = Metrics.nameAlpha(always, f);
        if (host.motion())
            label.animate()
                    .alpha(alpha)
                    .translationY(f || always ? 0 : -ui.px(3))
                    .setDuration(f ? 260 : 140)
                    .setInterpolator(Motion.EASE)
                    .start();
        else label.setAlpha(alpha);
        setTranslationZ(ui.px(f ? 20 : 0));
        if (!f) {
            host.blurred();
            return;
        }
        tintShadow();
        host.selected(app);
        host.follow(index);
        if (index < Metrics.columns) host.scrollToTop();
        else host.reveal(this);
    }

    /**
     * The shadow under the lifted card takes the colour of the app's icon: a faint glow of its own.
     * The colour is known once the icon has been read (then this runs again).
     */
    private void tintShadow() {
        int accent =
                repo.accent(
                        app,
                        () -> {
                            if (isAttachedToWindow() && isFocused()) tintShadow();
                        });
        face.setOutlineSpotShadowColor(
                accent == Tint.NEUTRAL ? 0xFF000000 : 0xFF000000 | (accent & 0x00FFFFFF));
    }

    /** Picks the tile up or puts it down: bigger, with what to do next in the label. */
    void setGrabbed(boolean value) {
        movement.grab(value);
        label.setText(value ? "Move · OK to place" : app.label);
    }

    /** Keys while the tile is picked up: the d-pad moves it, OK puts it down. */
    private boolean onGrabKey(int key, KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
            if (!down) host.drop();
            return true;
        }
        int step =
                key == KeyEvent.KEYCODE_DPAD_LEFT
                        ? -1
                        : key == KeyEvent.KEYCODE_DPAD_RIGHT
                                ? 1
                                : key == KeyEvent.KEYCODE_DPAD_UP
                                        ? -Metrics.columns
                                        : key == KeyEvent.KEYCODE_DPAD_DOWN ? Metrics.columns : 0;
        if (step == 0) return false;
        if (down && (e.getRepeatCount() == 0 || e.getRepeatCount() % 3 == 0)) host.nudge(step);
        return true;
    }

    private boolean onKey(int key, KeyEvent e) {
        if (app == null) return false;
        if (host.grabbed(app)) return onGrabKey(key, e);
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
            movement.press(e.getAction() == KeyEvent.ACTION_DOWN);
            return false;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (key == KeyEvent.KEYCODE_MENU) {
            if (e.getRepeatCount() == 0) host.menu(app);
            return true;
        }
        if (key == KeyEvent.KEYCODE_MOVE_HOME || key == KeyEvent.KEYCODE_MOVE_END) {
            int to = key == KeyEvent.KEYCODE_MOVE_HOME ? 0 : host.count() - 1;
            if (to != index) host.moveTo(to, 0, Integer.compare(to, index));
            return true;
        }
        boolean chord = e.isCtrlPressed() || e.isAltPressed() || e.isMetaPressed();
        int typed = chord ? 0 : e.getUnicodeChar();
        if (typed > 0 && Character.isLetterOrDigit(typed)) {
            int to = e.getRepeatCount() == 0 ? host.find((char) typed, index) : -1;
            if (to >= 0 && to != index)
                host.moveTo(to, 0, Integer.compare(to / Metrics.columns, index / Metrics.columns));
            return true;
        }
        if (key == KeyEvent.KEYCODE_PAGE_UP
                || key == KeyEvent.KEYCODE_PAGE_DOWN
                || key == KeyEvent.KEYCODE_CHANNEL_UP
                || key == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            boolean up = key == KeyEvent.KEYCODE_PAGE_UP || key == KeyEvent.KEYCODE_CHANNEL_UP;
            int rows = (up ? -1 : 1) * host.pageRows();
            int page = GridJump.next(index, Metrics.columns, host.count(), rows);
            if (page >= 0 && page != index && e.getRepeatCount() % 3 == 0) {
                int dy = Integer.compare(page / Metrics.columns, index / Metrics.columns);
                host.moveTo(page, 0, dy);
            }
            return true;
        }
        if (key == KeyEvent.KEYCODE_DPAD_DOWN
                && index + Metrics.columns >= host.count()
                && e.getRepeatCount() == 0
                && host.below(index % Metrics.columns)) return true;
        if (key == KeyEvent.KEYCODE_DPAD_UP && index < Metrics.columns && e.getRepeatCount() > 0)
            return true; // holding Up at the top row stays in the grid; one press leaves it
        if (key == KeyEvent.KEYCODE_DPAD_UP && index < Metrics.columns) {
            int[] l = new int[2];
            getLocationOnScreen(l);
            host.above(l[0] + getWidth() / 2f);
            return true;
        }
        int next = -1;
        if (key == KeyEvent.KEYCODE_DPAD_LEFT && index % Metrics.columns > 0) next = index - 1;
        if (key == KeyEvent.KEYCODE_DPAD_RIGHT
                && index % Metrics.columns < Metrics.columns - 1
                && index + 1 < host.count()) next = index + 1;
        int rows = GridJump.rowsFor(e.getRepeatCount());
        if (key == KeyEvent.KEYCODE_DPAD_DOWN && index + Metrics.columns < host.count())
            next = GridJump.next(index, Metrics.columns, host.count(), rows);
        if (key == KeyEvent.KEYCODE_DPAD_UP && index >= Metrics.columns)
            next = GridJump.next(index, Metrics.columns, host.count(), -rows);
        if (next >= 0) {
            if (e.getRepeatCount() == 0 || e.getRepeatCount() % 2 == 0)
                host.moveTo(
                        next,
                        Integer.compare(next % Metrics.columns, index % Metrics.columns),
                        Integer.compare(next / Metrics.columns, index / Metrics.columns));
            return true;
        }
        return key == KeyEvent.KEYCODE_DPAD_LEFT
                || key == KeyEvent.KEYCODE_DPAD_RIGHT
                || key == KeyEvent.KEYCODE_DPAD_DOWN;
    }

    @Override
    protected void onDetachedFromWindow() {
        movement.stop();
        super.onDetachedFromWindow();
    }
}
