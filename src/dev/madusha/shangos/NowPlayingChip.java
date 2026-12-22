package dev.madusha.shangos;

import android.content.Context;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The compact Now Playing control in the top chrome: the track title and a play/pause glyph, with
 * previous and next when the media session offers them. It shows only while the Now Playing chip
 * setting is on, the shared session is active and its title has content; hidden, it sends focus
 * back to the last tab. OK toggles play/pause, Left and Right move between its transport controls
 * and the rest of the top bar, and Down leaves for the page.
 */
final class NowPlayingChip extends LinearLayout {
    /** What the chip needs from the chrome around it. */
    interface Host {
        /** The chrome's navigation sound. */
        void click();

        /** Focus returns to the last tab (Left out of the chip, or when the chip hides). */
        void focusLastTab();

        /** Right out of the chip reaches the quick-panel button. */
        void focusQuick();

        /** Down leaves the top bar for the current page. */
        void leaveBarDown();

        /** The chip was shown, hidden or changed: its parent may re-measure its width limit. */
        void chipChanged();
    }

    private final Ui ui;
    private final Prefs prefs;
    private final NowPlayingSession session;
    private final Host host;
    private LinearLayout main;
    private TextView title;
    private Glyph play;
    private FrameLayout previous, next;
    private final Glyph previousGlyph, nextGlyph;
    private final NowPlayingSession.Listener listener = this::refresh;
    private boolean light, mainFocused, prevFocused, nextFocused, prevShown, nextShown;
    private String shownTitle = "";
    private boolean shownPlaying;
    private int maxWidthPx;

    NowPlayingChip(Context context, Ui ui, Prefs prefs, NowPlayingSession session, Host host) {
        super(context);
        this.ui = ui;
        this.prefs = prefs;
        this.session = session;
        this.host = host;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setClipChildren(false);
        setClipToPadding(false);
        maxWidthPx = ui.px(ChromeLayout.CHIP_MAX);

        previous = new FrameLayout(context);
        previousGlyph = new Glyph(context).kind("previous");
        previous.addView(
                previousGlyph,
                new FrameLayout.LayoutParams(
                        ui.px(ChromeLayout.CHIP_GLYPH),
                        ui.px(ChromeLayout.CHIP_GLYPH),
                        Gravity.CENTER));
        ui.focus(previous);
        previous.setContentDescription(ui.string(R.string.now_playing_previous_track));
        previous.setOnClickListener(v -> {
            host.click();
            session.previous();
        });
        previous.setOnFocusChangeListener((v, focused) -> {
            prevFocused = focused;
            style();
        });
        previous.setOnKeyListener((v, key, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            // The capsule is laid out in the reading direction: in RTL the two keys swap.
            int step = horizontal(key);
            if (step < 0) {
                host.focusLastTab();
                return true;
            }
            if (step > 0) {
                main.requestFocus();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                host.leaveBarDown();
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams prevLp =
                new LinearLayout.LayoutParams(
                        ui.px(ChromeLayout.CHIP_CONTROL), ui.px(ChromeLayout.CHIP_CONTROL));
        prevLp.setMarginEnd(ui.px(ChromeLayout.CHIP_GAP));
        addView(previous, prevLp);

        main = new LinearLayout(context);
        main.setOrientation(HORIZONTAL);
        main.setGravity(Gravity.CENTER_VERTICAL);
        int pad = ui.px(ChromeLayout.CHIP_PAD_X);
        main.setPaddingRelative(pad, 0, pad, 0);
        title = ui.line("", ChromeLayout.CHIP_TEXT, Theme.ink(false, 0xF2), "sans-serif-medium");
        title.setGravity(Gravity.CENTER_VERTICAL);
        main.addView(title, new LinearLayout.LayoutParams(-2, -1));
        A11y.decorative(title);
        play = new Glyph(context).kind("play");
        LinearLayout.LayoutParams playLp =
                new LinearLayout.LayoutParams(
                        ui.px(ChromeLayout.CHIP_GLYPH), ui.px(ChromeLayout.CHIP_GLYPH));
        playLp.setMarginStart(ui.px(ChromeLayout.CHIP_GAP));
        main.addView(play, playLp);
        A11y.decorative(play); // the chip's description says what OK does
        ui.focus(main);
        main.setOnClickListener(v -> {
            host.click();
            session.togglePlayPause();
        });
        main.setOnFocusChangeListener((v, focused) -> {
            mainFocused = focused;
            style();
        });
        main.setOnKeyListener((v, key, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            int step = horizontal(key);
            if (step < 0) {
                if (prevShown) previous.requestFocus();
                else host.focusLastTab();
                return true;
            }
            if (step > 0) {
                if (nextShown) next.requestFocus();
                else host.focusQuick();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                host.leaveBarDown();
                return true;
            }
            return false;
        });
        addView(main, new LinearLayout.LayoutParams(-2, ui.px(ChromeLayout.CHIP_H)));

        next = new FrameLayout(context);
        nextGlyph = new Glyph(context).kind("next");
        next.addView(
                nextGlyph,
                new FrameLayout.LayoutParams(
                        ui.px(ChromeLayout.CHIP_GLYPH),
                        ui.px(ChromeLayout.CHIP_GLYPH),
                        Gravity.CENTER));
        ui.focus(next);
        next.setContentDescription(ui.string(R.string.now_playing_next_track));
        next.setOnClickListener(v -> {
            host.click();
            session.next();
        });
        next.setOnFocusChangeListener((v, focused) -> {
            nextFocused = focused;
            style();
        });
        next.setOnKeyListener((v, key, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            int step = horizontal(key);
            if (step < 0) {
                main.requestFocus();
                return true;
            }
            if (step > 0) {
                host.focusQuick();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                host.leaveBarDown();
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams nextLp =
                new LinearLayout.LayoutParams(
                        ui.px(ChromeLayout.CHIP_CONTROL), ui.px(ChromeLayout.CHIP_CONTROL));
        nextLp.setMarginStart(ui.px(ChromeLayout.CHIP_GAP));
        addView(next, nextLp);

        session.addListener(listener);
        refresh();
    }

    /** True while the chip can take focus (it is shown). */
    boolean visible() {
        return getVisibility() == VISIBLE;
    }

    /** Left out of the last tab: the previous control if shown, else the title button. */
    void focusFirst() {
        if (prevShown) previous.requestFocus();
        else main.requestFocus();
    }

    /** Left out of the power button: the next control if shown, else the title button. */
    void focusLast() {
        if (nextShown) next.requestFocus();
        else main.requestFocus();
    }

    /** The most width the whole chip may take, in pixels. */
    void setMaxWidth(int px) {
        int value = Math.max(0, px);
        if (value == maxWidthPx) return;
        maxWidthPx = value;
        applyMaxWidth();
        refresh();
    }

    /** Re-reads the shared session and setting: shows, hides or updates the controls in place. */
    void refresh() {
        String value = session.title();
        boolean prevAvailable = session.canPrevious(), nextAvailable = session.canNext();
        boolean room =
                maxWidthPx >= ui.px(ChromeLayout.chipMinWidth(prevAvailable, nextAvailable));
        boolean show =
                prefs.nowPlayingChip()
                        && session.active()
                        && session.has()
                        && ProfileRules.mediaAllowed(
                                prefs.currentProfile(), session.appPackage(), prefs.kidAllowed())
                        && value != null
                        && !value.trim().isEmpty()
                        && room;
        if (!show) {
            boolean hadFocus = hasFocus();
            if (getVisibility() != GONE) setVisibility(GONE);
            if (hadFocus) host.focusLastTab();
            host.chipChanged();
            return;
        }
        View focused = findFocus();
        boolean playing = session.playing();
        if (!value.equals(shownTitle)) {
            shownTitle = value;
            title.setText(value);
        }
        if (playing != shownPlaying) {
            shownPlaying = playing;
            play.kind(playing ? "pause" : "play");
        }
        main.setContentDescription(
                ui.string(
                        R.string.now_playing_chip_description,
                        value,
                        ui.string(
                                playing
                                        ? R.string.now_playing_action_pause
                                        : R.string.now_playing_action_play)));
        if (prevAvailable != prevShown) {
            prevShown = prevAvailable;
            previous.setVisibility(prevAvailable ? VISIBLE : GONE);
        }
        if (nextAvailable != nextShown) {
            nextShown = nextAvailable;
            next.setVisibility(nextAvailable ? VISIBLE : GONE);
        }
        if (getVisibility() != VISIBLE) setVisibility(VISIBLE);
        applyMaxWidth();
        if (focused != null && focused != main && focused.getVisibility() != VISIBLE)
            main.requestFocus();
        style();
        host.chipChanged();
    }

    /** Applies the wallpaper's light or dark ink and focus colours. */
    void paint(boolean light) {
        this.light = light;
        style();
    }

    /** Removes the chip's observer when the chrome goes away. */
    void clear() {
        session.removeListener(listener);
    }

    private void applyMaxWidth() {
        int used =
                ui.px(
                        ChromeLayout.CHIP_PAD_X * 2
                                + ChromeLayout.CHIP_GLYPH
                                + ChromeLayout.CHIP_GAP);
        if (prevShown) used += ui.px(ChromeLayout.CHIP_CONTROL + ChromeLayout.CHIP_GAP);
        if (nextShown) used += ui.px(ChromeLayout.CHIP_CONTROL + ChromeLayout.CHIP_GAP);
        int titleMax = Math.max(0, maxWidthPx - used);
        if (title.getMaxWidth() != titleMax) title.setMaxWidth(titleMax);
    }

    /** A horizontal key as a logical step (-1 back, +1 forward), mirrored in RTL. */
    private int horizontal(int key) {
        if (key != KeyEvent.KEYCODE_DPAD_LEFT && key != KeyEvent.KEYCODE_DPAD_RIGHT) return 0;
        return Direction.logical(key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1, ui.rtl());
    }

    private void style() {
        boolean pale = light;
        int restInk = Theme.ink(pale, 0xF2);
        int focusInk = Theme.focusInk(pale);
        if (mainFocused) {
            title.setTextColor(focusInk);
            title.setShadowLayer(0, 0, 0, 0);
            main.setBackground(ui.shape(Theme.focusFill(pale), ChromeLayout.chipRadius()));
        } else {
            title.setTextColor(restInk);
            ui.shadow(title, 6, pale);
            main.setBackground(null);
        }
        play.color(mainFocused ? focusInk : restInk);
        styleTransport(previous, previousGlyph, prevFocused, pale);
        styleTransport(next, nextGlyph, nextFocused, pale);
    }

    private void styleTransport(FrameLayout view, Glyph glyph, boolean focused, boolean pale) {
        if (focused) {
            view.setBackground(ui.oval(Theme.focusFill(pale)));
            glyph.color(Theme.focusInk(pale));
        } else {
            view.setBackground(null);
            glyph.color(Theme.ink(pale, 0xF2));
        }
    }
}
