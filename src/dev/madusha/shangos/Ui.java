package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.LocaleList;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.PluralsRes;
import androidx.annotation.StringRes;

import java.util.Locale;

/**
 * View helpers. Layout is in "design units" on the 960 x 540 design base; one unit is the stage
 * scale (pixels per design unit, see {@link StageMath}), so the design fits any TV. The base is
 * centred in the display: {@link #baseLeft}/{@link #baseTop} are the bands around it in design
 * units, and {@link #stageParams} places a base-sized layer at that offset. Screens position
 * themselves in base units as before; the offset is applied once by the layer that holds them.
 */
final class Ui implements Words {
    final Context context;
    final float unit;

    /** The design bands around the 960 x 540 base, in design units (left = right, top = bottom). */
    final float baseLeft, baseTop;

    /** The base offset in pixels, for layers that are laid out against the whole display. */
    final int baseLeftPx, baseTopPx;

    /** How much text is enlarged for this screen (see {@link Metrics#textScale}); 1 on a TV. */
    final float textScale;

    /** The blurred wallpaper behind glass panels; shared by every Ui of the launcher. */
    final Frost frost;

    /** The current look preset; screens read it through {@link #glass} and {@link #darkGlass}. */
    private LookPreset look;

    Ui(Context context, StageMath.Stage stage) {
        this(context, stage, new Frost(), LookPreset.ORIGINAL);
    }

    Ui(Context context, StageMath.Stage stage, LookPreset look) {
        this(context, stage, new Frost(), look);
    }

    Ui(Context context, StageMath.Stage stage, Frost frost) {
        this(context, stage, frost, LookPreset.ORIGINAL);
    }

    Ui(Context context, StageMath.Stage stage, Frost frost, LookPreset look) {
        this.context = context;
        this.unit = stage.scale;
        this.baseLeft = stage.baseLeft;
        this.baseTop = stage.baseTop;
        this.baseLeftPx = stage.baseLeftPx();
        this.baseTopPx = stage.baseTopPx();
        this.frost = frost;
        this.look = look == null ? LookPreset.ORIGINAL : look;
        this.textScale =
                Metrics.textScale(unit, context.getResources().getDisplayMetrics().density);
        // The pure layout classes (ContentLayout, Overlays heights, ...) read this one number.
        Metrics.screenTextScale(textScale);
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
     * Right-to-left layout: follows the TV's own RTL locale in any build, or the debug-only
     * pseudo-RTL check ({@code ar-XB}). No Arabic translation ships yet, so text falls back to
     * English while the layout mirrors.
     */
    boolean rtl() {
        return context.getResources().getConfiguration().getLayoutDirection()
                == android.view.View.LAYOUT_DIRECTION_RTL;
    }

    /** The chevron that points "into" a row: it follows the reading direction. */
    String chevron() {
        return rtl() ? "‹" : "›";
    }

    /**
     * Frame layout params in design units; a negative size is passed through (MATCH_PARENT /
     * WRAP_CONTENT). Positions are start-relative: in RTL the same x is measured from the right
     * edge, so a mirrored layout needs no per-screen maths.
     */
    FrameLayout.LayoutParams pos(float w, float h, float x, float y) {
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(w < 0 ? (int) w : px(w), h < 0 ? (int) h : px(h));
        lp.gravity = Gravity.TOP | Gravity.START;
        if (rtl()) lp.setMarginStart(px(x));
        else lp.leftMargin = px(x);
        lp.topMargin = px(y);
        return lp;
    }

    /**
     * Layout params for the centred 960 x 540 base stage inside the display: exactly the screen on
     * 16:9, inset by the bands otherwise. Screens added inside it keep their base coordinates.
     */
    FrameLayout.LayoutParams stageParams() {
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(px(StageMath.BASE_W), px(StageMath.BASE_H));
        lp.leftMargin = baseLeftPx;
        lp.topMargin = baseTopPx;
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
     * The bundled typeface, so every TV draws the same letters: Inter (OFL, res/font, subset to
     * Latin) normally, or Noto Sans Sinhala / Noto Sans Tamil when the active UI language is
     * Sinhala or Tamil (both are OFL and include Latin, so brand names and numbers still draw).
     * "...semibold" families get SemiBold, "...medium" Medium, any other Regular. If the font
     * cannot be read, the system face is used.
     */
    Typeface face(String family) {
        boolean semibold = family.contains("semibold");
        boolean medium = family.contains("medium");
        try {
            switch (script()) {
                case "si":
                    return context.getResources()
                            .getFont(
                                    semibold
                                            ? R.font.noto_sinhala_semibold
                                            : medium
                                                    ? R.font.noto_sinhala_medium
                                                    : R.font.noto_sinhala_regular);
                case "ta":
                    return context.getResources()
                            .getFont(
                                    semibold
                                            ? R.font.noto_tamil_semibold
                                            : medium
                                                    ? R.font.noto_tamil_medium
                                                    : R.font.noto_tamil_regular);
                default:
                    return context.getResources()
                            .getFont(
                                    semibold
                                            ? R.font.inter_semibold
                                            : medium ? R.font.inter_medium : R.font.inter_regular);
            }
        } catch (RuntimeException e) {
            return Typeface.create(family, Typeface.NORMAL);
        }
    }

    /** The language code of the active UI locale ("si", "ta"), or "" when no script font applies. */
    private String script() {
        LocaleList locales = context.getResources().getConfiguration().getLocales();
        if (locales.size() == 0) return "";
        Locale locale = locales.get(0);
        return LocaleChoice.script(locale == null ? "" : locale.getLanguage());
    }

    /** The bundled Inter SemiBold face, for the Content first hero title. */
    Typeface faceBold() {
        return face("sans-serif-semibold");
    }

    /** Turns focusability of an already-built view on or off (D-pad and touch mode). */
    static void focusable(android.view.View v, boolean on) {
        v.setFocusable(on);
        v.setFocusableInTouchMode(on);
    }

    /** Makes {@code v} a focusable, silent D-pad target (the launcher plays its own sounds). */
    <T extends android.view.View> T focus(T v) {
        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        v.setSoundEffectsEnabled(false);
        return v;
    }

    /** A string resource with optional format arguments. */
    static String string(Context context, @StringRes int id, Object... args) {
        return args == null || args.length == 0
                ? context.getString(id)
                : context.getString(id, args);
    }

    /** A plural resource with optional format arguments. */
    static String plural(Context context, @PluralsRes int id, int quantity, Object... args) {
        return args == null || args.length == 0
                ? context.getResources().getQuantityString(id, quantity)
                : context.getResources().getQuantityString(id, quantity, args);
    }

    String string(@StringRes int id, Object... args) {
        return string(context, id, args);
    }

    String plural(@PluralsRes int id, int quantity, Object... args) {
        return plural(context, id, quantity, args);
    }

    /** A string resource named by a pure-logic class (for example {@link SettingsRows}). */
    @Override
    public String stringName(String name, Object... args) {
        int id = StringTable.id(name);
        if (id == 0) throw new IllegalArgumentException("missing string resource: " + name);
        return string(id, args);
    }

    @Override
    public String pluralName(String name, int quantity, Object... args) {
        int id = StringTable.pluralId(name);
        if (id == 0) throw new IllegalArgumentException("missing plural resource: " + name);
        return plural(id, quantity, args);
    }

    /**
     * An application-safe Context carrying the same configuration (including the chosen UI
     * locale) as {@code context}, so a retained {@link Words} lookup never holds an Activity or a
     * view tree for the process lifetime.
     */
    private static Context appSafeContext(Context context) {
        if (context == null) return null;
        Context app = context.getApplicationContext();
        if (app == null || app == context) return context;
        try {
            Context configured =
                    app.createConfigurationContext(context.getResources().getConfiguration());
            return configured != null ? configured : app;
        } catch (RuntimeException e) {
            return app;
        }
    }

    /**
     * {@link Words} lookup for code that has a Context but no Ui (background formatting, Prefs,
     * CrashGuard). Retains only an application-safe configured Context, never the Activity passed
     * in, while preserving its locale/resources for the lookup.
     */
    static Words words(final Context context) {
        final Context safe = appSafeContext(context);
        return new Words() {
            @Override
            public String stringName(String name, Object... args) {
                int id = StringTable.id(name);
                if (id == 0) throw new IllegalArgumentException("missing string resource: " + name);
                return string(safe, id, args);
            }

            @Override
            public String pluralName(String name, int quantity, Object... args) {
                int id = StringTable.pluralId(name);
                if (id == 0) throw new IllegalArgumentException("missing plural resource: " + name);
                return plural(safe, id, quantity, args);
            }
        };
    }

    /** Pixels for text of {@code units}: the one type-scale conversion (never {@link #px}). */
    int textPx(float units) {
        return Metrics.textPx(units, unit, textScale);
    }

    /** Sets a view's text size from the one type scale (design units, not raw pixels). */
    void textSize(TextView t, float units) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx(units));
    }

    /**
     * How tall text of {@code units} really is, back in design units (it includes the minimum
     * pixel floor). A box sized to this holds the line at any Text size without extra slack.
     */
    float textUnits(float units) {
        return textPx(units) / unit;
    }

    /** A text box height that holds text at the screen's full scale without clipping. */
    float rowHeight(float units) {
        return Metrics.rowHeight(units);
    }

    /** Text of {@code size} design units (see the type scale in {@link Metrics}). */
    TextView text(String value, float size, int color, String family) {
        TextView t = new TextView(context);
        t.setText(value);
        t.setTextColor(color);
        textSize(t, size);
        t.setTypeface(face(family));
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Text from a string resource (with optional format arguments). */
    TextView text(@StringRes int id, float size, int color, String family, Object... args) {
        return text(string(id, args), size, color, family);
    }

    /** {@link #text} on a single line, ending in an ellipsis. */
    TextView line(String value, float size, int color, String family) {
        TextView t = text(value, size, color, family);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    /** {@link #line} from a string resource (with optional format arguments). */
    TextView line(@StringRes int id, float size, int color, String family, Object... args) {
        return line(string(id, args), size, color, family);
    }
}
