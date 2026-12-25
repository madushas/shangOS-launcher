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

        /** Down on the last row at screen x: true if something below Home takes the focus. */
        boolean below(int column, float x);

        /** The tile after {@code from} whose app name starts with {@code initial}, or -1. */
        int find(char initial, int from);

        /** How many rows of tiles are on screen at once: Page Up and Page Down move this many. */
        int pageRows();

        /** Focus arrived on {@code item}: the hero and the remembered selection follow it. */
        void selected(GridItem item);

        /** The wallpaper's light follows the focused column. */
        void follow(int index);

        /** The first row was focused: scroll the grid back to its top. */
        void scrollToTop();

        /** OK: open {@code item} (launch its app or open its folder); {@code origin} is the card. */
        void open(GridItem item, View origin);

        /** Scrolls the page smoothly until {@code tile} (with room for its glow) is in view. */
        void reveal(AppTile tile);

        /** The Menu key: the item's menu (open, move, rename, folder options, App info...). */
        void menu(GridItem item);

        /** Hold OK: pick the tile up to move it (and, if it is put down unmoved, its menu). */
        void hold(GridItem item);

        /** True while {@code key}'s tile is picked up. */
        boolean grabbed(String key);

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

    /** The item shown and its place in the grid; null and -1 until {@link #bind}. */
    GridItem item;

    App app;
    String key;

    int index = -1;

    final AppArt art;
    final FolderTile folderArt;
    final FrameLayout face;
    final Shine shine;
    final GradientDrawable rim;
    final TextView label;
    final TileMotion movement;
    private final Ui ui;
    private final AppRepo repo;
    private final Host host;
    final GridSpec spec;

    AppTile(Context context, Ui ui, AppRepo repo, Host host, GridSpec spec) {
        super(context);
        this.ui = ui;
        this.repo = repo;
        this.host = host;
        this.spec = spec;
        setClipChildren(false);
        setClipToPadding(false);
        ui.focus(this);
        face = new FrameLayout(context);
        GradientDrawable faceBg = ui.shape(Tint.NEUTRAL, spec.radius);
        faceBg.setStroke(Math.max(1, ui.px(.6f)), Theme.white(0x1F));
        face.setBackground(faceBg);
        face.setClipToOutline(Layers.clip());
        face.setElevation(Layers.elevation(ui.px(2)));
        face.setCameraDistance(ui.px(900));
        art = new AppArt(context, ui, repo, spec.radius, spec.content);
        face.addView(art, new FrameLayout.LayoutParams(-1, -1));
        folderArt = new FolderTile(context, ui, repo, spec.radius);
        folderArt.setVisibility(GONE);
        face.addView(folderArt, new FrameLayout.LayoutParams(-1, -1));
        shine = new Shine(context);
        shine.setAlpha(0);
        face.addView(shine, new FrameLayout.LayoutParams(-1, -1));
        rim = ui.shape(Color.TRANSPARENT, spec.radius);
        rim.setStroke(ui.px(spec.content ? 1.8f : 1.2f), Theme.white(spec.content ? 0xFF : 0xF0));
        rim.setAlpha(0);
        face.setForeground(rim);
        addView(face, ui.pos(spec.tileW, spec.tileH, 0, 0));
        label =
                ui.text(
                        "",
                        spec.labelSize,
                        Theme.ink(host.light(), 0xFF),
                        "sans-serif-medium");
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        ui.shadow(label, 6, host.light());
        addView(label, ui.pos(spec.tileW + 28, spec.labelH, -14, spec.labelTop));
        // The tile is one labelled control: its picture, folder preview, shine and name are not
        // separate stops for TalkBack (the name is already in the tile's description).
        A11y.hideSubtree(face);
        A11y.decorative(label);
        movement = new TileMotion(this, ui, host);
        setOnFocusChangeListener((v, focused) -> onFocus(focused));
        setOnClickListener(v -> host.open(item, face));
        setOnLongClickListener(
                v -> {
                    host.hold(item);
                    return true;
                });
        setOnKeyListener((v, key, e) -> onKey(key, e));
    }

    /**
     * The tile shows {@code entry}, number {@code number} in the grid: its picture, name and
     * description, and none of what it showed before (focus, lift, press, a name fading).
     */
    void bind(GridItem entry, int number) {
        boolean held = isFocused(); // focus stays on this view: the item on it changed
        item = entry;
        app = entry.app;
        key = entry.key;
        index = number;
        animate().cancel();
        setAlpha(1);
        setTranslationX(0);
        setTranslationY(0);
        movement.reset();
        if (entry.isFolder()) {
            art.setVisibility(GONE);
            folderArt.setVisibility(VISIBLE);
            folderArt.bind(entry.members);
        } else {
            folderArt.setVisibility(GONE);
            art.setVisibility(VISIBLE);
            art.rebind(app);
        }
        label.animate().cancel();
        label.setText(entry.label);
        label.setTranslationY(0);
        label.setAlpha(Metrics.nameAlpha(host.names(), false));
        rim.setAlpha(0);
        setTranslationZ(0);
        face.setElevation(Layers.elevation(ui.px(2)));
        describe();
        if (held) onFocus(true); // the hero, the stage and the scroll follow the new item
    }

    /** The tile's spoken label: what it is and what OK and hold OK do. */
    private void describe() {
        if (item == null) {
            setContentDescription("");
            return;
        }
        setContentDescription(
                item.isFolder()
                        ? ui.string(
                                R.string.app_tile_folder_description,
                                item.label,
                                item.members.size())
                        : ui.string(R.string.app_tile_open_description, item.label));
    }

    /** Debug builds: puts the tile's clipping and shadow back after {@link Layers} changed them. */
    void layers() {
        face.setClipToOutline(Layers.clip());
        face.setElevation(Layers.elevation(ui.px(isFocused() ? 14 : 2)));
    }

    private void onFocus(boolean f) {
        movement.focus(f);
        face.setElevation(Layers.elevation(ui.px(f ? 14 : 2)));
        rim.setAlpha(f ? (spec.content ? 240 : 210) : 0);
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
        if (!spec.content) tintShadow();
        host.selected(item);
        host.follow(index);
        if (index < spec.columns) host.scrollToTop();
        else host.reveal(this);
    }

    /**
     * The shadow under the lifted card takes the colour of the app's icon: a faint glow of its own.
     * The colour is known once the icon has been read (then this runs again).
     */
    private void tintShadow() {
        if (app == null) {
            face.setOutlineSpotShadowColor(Theme.black(0xFF));
            return;
        }
        int accent =
                repo.accent(
                        app,
                        () -> {
                            if (isAttachedToWindow() && isFocused()) tintShadow();
                        });
        face.setOutlineSpotShadowColor(
                accent == Tint.NEUTRAL ? Theme.black(0xFF) : Theme.black(0xFF) | (accent & 0x00FFFFFF));
    }

    /** Picks the tile up or puts it down: bigger, with what to do next in the label. */
    void setGrabbed(boolean value) {
        movement.grab(value);
        label.setText(
                value
                        ? ui.string(R.string.app_tile_move_ok)
                        : item == null ? "" : item.label);
        if (value && item != null)
            setContentDescription(
                    ui.string(R.string.app_tile_move_description, item.label));
        else describe();
    }

    /** Keys while the tile is picked up: the d-pad moves it, OK puts it down. */
    private boolean onGrabKey(int key, KeyEvent e) {
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) {
            if (!down) host.drop();
            return true;
        }
        // In a mirrored grid the left key moves to the next item, so the step follows the layout.
        int horizontal =
                key == KeyEvent.KEYCODE_DPAD_LEFT
                        ? -1
                        : key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : 0;
        int step =
                horizontal != 0
                        ? Direction.logical(horizontal, ui.rtl())
                        : key == KeyEvent.KEYCODE_DPAD_UP
                                ? -spec.columns
                                : key == KeyEvent.KEYCODE_DPAD_DOWN ? spec.columns : 0;
        if (step == 0) return false;
        if (down && (e.getRepeatCount() == 0 || e.getRepeatCount() % 3 == 0)) host.nudge(step);
        return true;
    }

    private boolean onKey(int keyCode, KeyEvent e) {
        if (item == null) return false;
        if (host.grabbed(key)) return onGrabKey(keyCode, e);
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            movement.press(e.getAction() == KeyEvent.ACTION_DOWN);
            return false;
        }
        if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            if (e.getRepeatCount() == 0) host.menu(item);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_MOVE_HOME || keyCode == KeyEvent.KEYCODE_MOVE_END) {
            int to = keyCode == KeyEvent.KEYCODE_MOVE_HOME ? 0 : host.count() - 1;
            if (to != index) host.moveTo(to, 0, Integer.compare(to, index));
            return true;
        }
        boolean chord = e.isCtrlPressed() || e.isAltPressed() || e.isMetaPressed();
        int typed = chord ? 0 : e.getUnicodeChar();
        if (typed > 0 && Character.isLetterOrDigit(typed)) {
            int to = e.getRepeatCount() == 0 ? host.find((char) typed, index) : -1;
            if (to >= 0 && to != index)
                host.moveTo(to, 0, Integer.compare(to / spec.columns, index / spec.columns));
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_PAGE_UP
                || keyCode == KeyEvent.KEYCODE_PAGE_DOWN
                || keyCode == KeyEvent.KEYCODE_CHANNEL_UP
                || keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            boolean up =
                    keyCode == KeyEvent.KEYCODE_PAGE_UP
                            || keyCode == KeyEvent.KEYCODE_CHANNEL_UP;
            int rows = (up ? -1 : 1) * host.pageRows();
            int page = GridJump.next(index, spec.columns, host.count(), rows);
            if (page >= 0 && page != index && e.getRepeatCount() % 3 == 0) {
                int dy = Integer.compare(page / spec.columns, index / spec.columns);
                host.moveTo(page, 0, dy);
            }
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                && index + spec.columns >= host.count()
                && e.getRepeatCount() == 0) {
            int[] l = new int[2];
            getLocationOnScreen(l);
            if (host.below(index % spec.columns, l[0] + getWidth() / 2f)) return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP
                && index < spec.columns
                && e.getRepeatCount() > 0)
            return true; // holding Up at the top row stays in the grid; one press leaves it
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP && index < spec.columns) {
            int[] l = new int[2];
            getLocationOnScreen(l);
            host.above(l[0] + getWidth() / 2f);
            return true;
        }
        // One logical step per horizontal key press (mirrored in RTL), then the grid's bounds.
        int horizontalStep =
                keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                        ? Direction.logical(
                                keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1, ui.rtl())
                        : 0;
        int next = -1;
        if (horizontalStep < 0 && index % spec.columns > 0) next = index - 1;
        if (horizontalStep > 0
                && index % spec.columns < spec.columns - 1
                && index + 1 < host.count()) next = index + 1;
        int rows = GridJump.rowsFor(e.getRepeatCount());
        if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && index + spec.columns < host.count())
            next = GridJump.next(index, spec.columns, host.count(), rows);
        if (keyCode == KeyEvent.KEYCODE_DPAD_UP && index >= spec.columns)
            next = GridJump.next(index, spec.columns, host.count(), -rows);
        if (next >= 0) {
            if (e.getRepeatCount() == 0 || e.getRepeatCount() % 2 == 0)
                host.moveTo(
                        next,
                        Integer.compare(next % spec.columns, index % spec.columns),
                        Integer.compare(next / spec.columns, index / spec.columns));
            return true;
        }
        return keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_DOWN;
    }

    @Override
    protected void onDetachedFromWindow() {
        movement.stop();
        super.onDetachedFromWindow();
    }
}
