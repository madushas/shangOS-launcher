package dev.madusha.shangos;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/**
 * A Home widget: a glass card in the widget row (design units, like the rest of Home). Subclasses
 * add their own focusable items; WidgetBoard moves focus between them, across widgets and across
 * pages.
 */
abstract class Widget extends FrameLayout {
    final WidgetBoard.Host host;
    final float w, h;
    final Ui ui;
    boolean active;
    /** The card at rest and highlighted: built once, so focus never allocates. */
    private final Drawable rest;

    /** The card's own title lines, repainted when the card as a whole takes focus. */
    private final java.util.ArrayList<TextView> focusTexts = new java.util.ArrayList<>();

    private Drawable highlight;

    Widget(Context context, WidgetBoard.Host host, float width) {
        this(context, host, width, BoardPacker.cellH());
    }

    Widget(Context context, WidgetBoard.Host host, float width, float height) {
        super(context);
        this.host = host;
        ui = host.ui(); // shared: a Ui built from the unit would take it for the design width
        w = width;
        h = height;
        setClipChildren(false);
        setClipToPadding(false);
        rest = ui.glass(this, light(), Metrics.CARD);
        setBackground(rest);
    }

    /** The card at rest: frosted glass, or the plain translucent fill. */
    final Drawable restBackground() {
        return rest;
    }

    /**
     * The card with focus on it as a whole (Weather, System, Sun and Moon): translucent with a
     * hairline edge, so the text keeps its colour.
     */
    private Drawable highlight() {
        if (highlight == null) {
            GradientDrawable g = ui.shape(Theme.widgetFill(light(), ui.oled()), Metrics.CARD);
            g.setStroke(Math.max(1, ui.px(1.2f)), Theme.widgetLine(light(), ui.oled()));
            highlight = g;
        }
        return highlight;
    }

    /** Text box height for one line at the screen's text scale (never clips at Large or XL). */
    float textBox(float size) {
        return Math.max(Metrics.textH(size), ui.textUnits(size) + 2);
    }

    /** A card's title, the same size and weight on every widget. */
    final TextView header(String value, float x, float y, float width) {
        TextView t = text(value, Metrics.CAPTION, textInk(0xCC), "sans-serif-medium");
        focusTexts.add(t);
        addView(t, pos(width, textBox(Metrics.CAPTION), x, y));
        return t;
    }

    /**
     * Makes the whole card one control (a page of cards without buttons can still be left): focus
     * lifts it a little with the highlight, the hero says what {@code hero} sets, and OK runs
     * {@code click} (may be null).
     */
    final void cardFocus(int index, Runnable hero, Runnable click) {
        ui.focus(this);
        setPivotX(px(w / 2));
        setPivotY(px(h / 2));
        setOnFocusChangeListener(
                (v, f) -> {
                    setBackground(f ? highlight() : rest);
                    // The card's own title lines follow the card's focus state.
                    for (TextView t : focusTexts)
                        t.setTextColor(f ? focusInk() : textInk(0xCC));
                    animate().cancel();
                    float s = f ? 1.04f : 1;
                    // A modest shadow: the card is large, and its shadow is drawn every frame.
                    if (motion())
                        animate()
                                .scaleX(s)
                                .scaleY(s)
                                .translationY(f ? -px(3) : 0)
                                .setDuration(f ? 460 : 300)
                                .setInterpolator(f ? Motion.WIDGET : Motion.EASE)
                                .start();
                    else {
                        setScaleX(s);
                        setScaleY(s);
                    }
                    setElevation(px(f ? 10 : 0));
                    if (f) {
                        hero.run();
                        host.step(index);
                    }
                });
        setOnClickListener(
                v -> {
                    host.open();
                    press(this, 1.04f);
                    if (click != null) click.run();
                });
    }

    /**
     * Starts or stops the widget's own work (listeners, timers); only the visible page is active.
     */
    void setActive(boolean value) {
        active = value;
    }

    /** Home came back from an app: re-read anything that may have changed meanwhile. */
    void refresh() {}

    /** The board is being torn down: drop anything the widget registered outside its views. */
    void clear() {}

    boolean light() {
        return host.light();
    }

    boolean motion() {
        return host.motion();
    }

    int px(float v) {
        return ui.px(v);
    }

    int ink(int alpha) {
        return Theme.ink(light(), alpha);
    }

    /** Text colour: {@link #ink}, raised to a legible alpha in high contrast. */
    int textInk(int alpha) {
        return Theme.text(light(), alpha);
    }

    /**
     * Colours of a focused control: a dark pill with white text on the pale wallpaper, a white pill
     * elsewhere.
     */
    int focusFill() {
        return Theme.focusFill(light());
    }

    int focusInk() {
        return Theme.focusInk(light());
    }

    int restFill() {
        return Theme.restFill(light());
    }

    LayoutParams pos(float width, float height, float x, float y) {
        return ui.pos(width, height, x, y);
    }

    TextView text(String value, float size, int color, String family) {
        return ui.line(value, size, color, family);
    }

    GradientDrawable round(int color, float radius) {
        return ui.shape(color, radius);
    }

    GradientDrawable oval(int color) {
        return ui.oval(color);
    }

    /** Makes a view a focusable control with the shared lift, sound and hero text. */
    void control(
            View v,
            int index,
            float scale,
            java.util.function.Consumer<Boolean> paint,
            java.util.function.Supplier<String[]> hero,
            Runnable click) {
        ui.focus(v);
        v.setOnFocusChangeListener(
                (view, f) -> {
                    paint.accept(f);
                    v.animate().cancel();
                    float s = f ? scale : 1;
                    if (motion())
                        v.animate()
                                .scaleX(s)
                                .scaleY(s)
                                .setDuration(f ? 460 : 300)
                                .setInterpolator(f ? Motion.WIDGET : Motion.EASE)
                                .start();
                    else {
                        v.setScaleX(s);
                        v.setScaleY(s);
                    }
                    v.setElevation(px(f ? 12 : 0));
                    if (f) {
                        String[] h = hero.get();
                        host.hero(h[0], h[1], h[2]);
                        host.step(index);
                    }
                });
        v.setOnClickListener(
                view -> {
                    host.open();
                    press(v, scale);
                    click.run();
                });
        paint.accept(false);
    }

    /**
     * A tile in the style of Control Center: a round glyph, a name and a status line; the glyph
     * turns blue when on. Control and Inputs use it.
     */
    final class Tile extends FrameLayout {
        final View disc;
        final Glyph glyph;
        final TextView name, state;
        boolean focused, on;
        String key, detail = "";
        int tint = Theme.BLUE;

        Tile(String kind, String title, float tileW, float tileH, int index, Runnable action) {
            super(Widget.this.getContext());
            setClipChildren(false);
            key = title;
            float tb = textBox(Metrics.CAPTION);
            disc = new View(getContext());
            addView(disc, pos(36, 36, 12, (tileH - 36) / 2));
            glyph = new Glyph(getContext()).kind(kind);
            addView(glyph, pos(20, 20, 20, (tileH - 20) / 2));
            name = text(title, Metrics.CAPTION, textInk(0xF2), "sans-serif-medium");
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(name, pos(tileW - 62, tb, 58, tileH / 2 - tb - 1));
            state = text("", Metrics.CAPTION, textInk(0x99), "sans-serif");
            state.setSingleLine(true);
            state.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(state, pos(tileW - 62, tb, 58, tileH / 2 + 1));
            setPivotX(px(tileW / 2));
            setPivotY(px(tileH / 2));
            control(
                    this,
                    index,
                    1.06f,
                    f -> {
                        focused = f;
                        paint();
                    },
                    () -> new String[] {"tile:" + key, name.getText().toString(), detail},
                    action);
        }

        void paint() {
            setBackground(round(focused ? focusFill() : restFill(), 20));
            int discFill =
                    on
                            ? tint
                            : focused
                                    ? (light() ? Theme.white(0x33) : Theme.black(0x1A))
                                    : (light() ? Theme.black(0x14) : Theme.white(0x24));
            disc.setBackground(oval(discFill));
            glyph.color(on ? Color.WHITE : focused ? focusInk() : textInk(0xE6));
            name.setTextColor(focused ? focusInk() : textInk(0xF2));
            state.setTextColor(focused ? Theme.textOnFocus(light(), 0xA6) : textInk(0x99));
        }

        void set(String status, String hero, boolean active) {
            if (!status.contentEquals(state.getText())) state.setText(status);
            detail = hero;
            if (active != on) {
                on = active;
                paint();
            }
        }
    }

    void press(View v, float scale) {
        if (!motion()) return;
        v.animate().cancel();
        v.animate()
                .scaleX(scale * .96f)
                .scaleY(scale * .96f)
                .setDuration(70)
                .setInterpolator(Motion.EASE)
                .withEndAction(
                        () ->
                                v.animate()
                                        .scaleX(v.hasFocus() ? scale : 1)
                                        .scaleY(v.hasFocus() ? scale : 1)
                                        .setDuration(420)
                                        .setInterpolator(Motion.WIDGET)
                                        .start())
                .start();
    }
}
