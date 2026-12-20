package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * View helpers. Layout is in "design units": one unit is 1/960 of the screen width, so the design
 * scales to any TV.
 */
final class Ui {
    final Context context;
    final float unit;

    /** How much text is enlarged for this screen (see {@link Metrics#textScale}); 1 on a TV. */
    final float textScale;

    /** The blurred wallpaper behind glass panels; shared by every Ui of the launcher. */
    final Frost frost;

    /** The current look preset; screens read it through {@link #glass} and {@link #darkGlass}. */
    private LookPreset look;

    Ui(Context context, float designWidth) {
        this(context, designWidth, new Frost(), LookPreset.ORIGINAL);
    }

    Ui(Context context, float designWidth, LookPreset look) {
        this(context, designWidth, new Frost(), look);
    }

    Ui(Context context, float designWidth, Frost frost) {
        this(context, designWidth, frost, LookPreset.ORIGINAL);
    }

    Ui(Context context, float designWidth, Frost frost, LookPreset look) {
        this.context = context;
        this.unit = Screen.width(context) / designWidth;
        this.frost = frost;
        this.look = look == null ? LookPreset.ORIGINAL : look;
        this.textScale =
                Metrics.textScale(unit, context.getResources().getDisplayMetrics().density);
    }

    /** The look changed in Settings: glass colours follow on the next background/repaint. */
    void setLook(LookPreset value) {
        look = value == null ? LookPreset.ORIGINAL : value;
    }

    LookPreset look() {
        return look;
    }

    boolean oled() {
        return look.isOled();
    }

    int px(float units) {
        return Math.round(units * unit);
    }

    /**
     * Frame layout params in design units; a negative size is passed through (MATCH_PARENT /
     * WRAP_CONTENT).
     */
    FrameLayout.LayoutParams pos(float w, float h, float x, float y) {
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(w < 0 ? (int) w : px(w), h < 0 ? (int) h : px(h));
        lp.leftMargin = px(x);
        lp.topMargin = px(y);
        return lp;
    }

    GradientDrawable shape(int color, float radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(radius));
        return d;
    }

    /**
     * The glass of a card or bar on the wallpaper: the frosted picture behind {@code view} with a
     * veil, or the plain translucent fill when frost is off. {@code light} is a pale wallpaper.
     */
    android.graphics.drawable.Drawable glass(android.view.View view, boolean light, float radius) {
        boolean oled = oled();
        return frost.glass(
                view,
                Theme.glass(light, oled),
                Theme.veil(light, oled),
                Theme.line(light, oled),
                px(radius),
                Math.max(1, px(.8f)));
    }

    /** Dialogs and menus: always dark glass, frosted when it can be. */
    android.graphics.drawable.Drawable darkGlass(android.view.View view, float radius) {
        boolean oled = oled();
        return frost.glass(
                view,
                Theme.panel(oled),
                Theme.panelVeil(oled),
                Theme.panelLine(oled),
                px(radius),
                Math.max(1, px(.8f)));
    }

    /** A soft shadow under text on a wallpaper; none on a pale one, where it would smudge. */
    void shadow(TextView t, float radius, boolean light) {
        if (light) t.setShadowLayer(0, 0, 0, 0);
        else t.setShadowLayer(px(radius), 0, px(1), Theme.black(0x55));
    }

    GradientDrawable oval(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    /**
     * The bundled typeface (Inter, OFL: res/font, subset to Latin, 0.6.4), so every TV draws the
     * same letters. "...medium" families get the Medium weight; any other gets Regular. If the font
     * cannot be read, the system face is used.
     */
    Typeface face(String family) {
        try {
            return context.getResources()
                    .getFont(
                            family.contains("semibold")
                                    ? R.font.inter_semibold
                                    : family.contains("medium")
                                            ? R.font.inter_medium
                                            : R.font.inter_regular);
        } catch (RuntimeException e) {
            return Typeface.create(family, Typeface.NORMAL);
        }
    }

    /** The bundled Inter SemiBold face, for the Content first hero title. */
    Typeface faceBold() {
        return face("sans-serif-semibold");
    }

    /** Makes {@code v} a focusable, silent D-pad target (the launcher plays its own sounds). */
    <T extends android.view.View> T focus(T v) {
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.setSoundEffectsEnabled(false);
        return v;
    }

    /** Text of {@code size} design units (see the type scale in {@link Metrics}). */
    TextView text(String value, float size, int color, String family) {
        TextView t = new TextView(context);
        t.setText(value);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Metrics.textPx(size, unit, textScale));
        t.setTypeface(face(family));
        t.setIncludeFontPadding(false);
        return t;
    }

    /** {@link #text} on a single line, ending in an ellipsis. */
    TextView line(String value, float size, int color, String family) {
        TextView t = text(value, size, color, family);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
}
