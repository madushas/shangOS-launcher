package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Small, still previews and visual choice cards for the first-run guide: what a Home style,
 * layout size, names mode or All apps position looks like, so a step is read at a glance instead
 * of parsed from a list of words.
 */
final class SetupVisuals {
    private SetupVisuals() {}

    static FrameLayout option(
            Context context,
            Ui ui,
            float w,
            float h,
            String label,
            boolean selected,
            FrameLayout art,
            Runnable pick) {
        FrameLayout card = new FrameLayout(context);
        ui.focus(card);
        TextView name =
                ui.line(label, 14, Theme.textWhite(selected ? 0xFF : 0xCC), "sans-serif-medium");
        name.setGravity(Gravity.CENTER);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(name, ui.pos(w - 16, 22, 8, h - 28));
        card.addView(art, ui.pos(w - 20, h - 48, 10, 8));
        if (selected) {
            View mark = new View(context);
            mark.setBackground(ui.shape(Theme.WHITE, 3));
            card.addView(mark, ui.pos(8, 3, w - 18, 9));
        }
        card.setContentDescription(label);
        card.setOnFocusChangeListener(
                (v, focused) -> {
                    GradientDrawable bg = ui.shape(Theme.PANEL_ROW, Metrics.CONTROL);
                    bg.setStroke(
                            ui.px(focused ? 2.2f : selected ? 1.6f : 1f),
                            focused ? Theme.WHITE : selected ? Theme.white(0xDD) : Theme.white(0x33));
                    card.setBackground(bg);
                    card.setElevation(ui.px(focused ? 8 : 0));
                });
        GradientDrawable bg = ui.shape(Theme.PANEL_ROW, Metrics.CONTROL);
        bg.setStroke(
                ui.px(selected ? 1.6f : 1f), selected ? Theme.white(0xDD) : Theme.white(0x33));
        card.setBackground(bg);
        card.setOnClickListener(v -> pick.run());
        return card;
    }

    /** A tiny Home: the widget board over a dock, or the Content first hero, shelf and cards. */
    static FrameLayout home(Context context, Ui ui, float w, float h, boolean content) {
        FrameLayout root = screen(context, ui, w, h);
        if (!content) {
            block(root, ui, 8, 8, 26, 5, Theme.white(0x66), 3);
            block(root, ui, w - 28, 8, 20, 5, Theme.white(0x44), 3);
            float top = 21, bottom = h - 27, gap = 4;
            float leftW = (w - 24) * .56f, rightW = w - 24 - leftW - gap;
            block(root, ui, 8, top, leftW, bottom - top, Theme.white(0x26), 5);
            block(root, ui, 8 + leftW + gap, top, rightW, (bottom - top - gap) / 2f, Theme.white(0x1F), 5);
            block(root, ui, 8 + leftW + gap, top + (bottom - top + gap) / 2f, rightW, (bottom - top - gap) / 2f, Theme.white(0x1F), 5);
            dock(root, ui, 8, bottom + 6, w - 16);
        } else {
            block(root, ui, 8, 8, 26, 5, Theme.white(0x66), 3);
            block(root, ui, w - 28, 8, 20, 5, Theme.white(0x44), 3);
            block(root, ui, 8, 20, w * .42f, 5, Theme.white(0x99), 2);
            block(root, ui, 8, 29, w * .32f, 3, Theme.white(0x55), 2);
            block(root, ui, 8, 36, w * .38f, 3, Theme.white(0x38), 2);
            block(root, ui, 8, 44, 26, 7, Theme.WHITE, 4);
            block(root, ui, w * .64f, 16, w * .32f, h * .36f, Theme.white(0x26), 5);
            float y = h - 31;
            row(root, ui, 8, y, w - 16, 4, 5, 7, Theme.white(0x44));
            block(root, ui, 8, y - 8, 28, 4, Theme.white(0x99), 2);
        }
        return root;
    }

    /** A tile row at the chosen size: dense, balanced, or small tiles with generous air. */
    static FrameLayout size(Context context, Ui ui, float w, float h, String layout) {
        FrameLayout root = screen(context, ui, w, h);
        tileRow(root, ui, 8, h, w - 16, layout);
        return root;
    }

    /** The tile row alone, used by the wide layout option: real counts and spacing at a larger scale. */
    private static void tileRow(FrameLayout root, Ui ui, float x0, float h, float rowW, String layout) {
        boolean compact = Metrics.COMPACT.equals(layout), cozy = Metrics.COZY.equals(layout);
        int n = compact ? 6 : cozy ? 4 : 5;
        float side = compact ? 42 : cozy ? 66 : 50;
        float tile = compact || cozy ? 120 : 140;
        float gap = (960 - 2 * side - n * tile) / (n - 1);
        float k = (rowW + 2 * x0) / 960f; // the preview stands for the whole screen width
        float tw = tile * k;
        float th = Math.min(tw * 9f / 16f, h * .58f);
        float y = (h - th) / 2f;
        for (int i = 0; i < n; i++) {
            float x = side * k + i * (tile + gap) * k;
            block(root, ui, x, y, tw, th, Theme.white(i == 0 ? 0x38 : 0x22), 4);
            block(root, ui, x + tw * .22f, y + th * .27f, tw * .56f, th * .46f, Theme.white(0x44), 3);
        }
    }

    /** A horizontal option row with the label on the left and a wide preview on the right. */
    static FrameLayout wideOption(
            Context context,
            Ui ui,
            float w,
            float h,
            String label,
            boolean selected,
            String layout,
            Runnable pick) {
        FrameLayout card = new FrameLayout(context);
        ui.focus(card);
        TextView name =
                ui.line(label, 15, Theme.textWhite(selected ? 0xFF : 0xCC), "sans-serif-medium");
        name.setSingleLine(true);
        name.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        card.addView(name, ui.pos(164, 26, 16, (h - 26) / 2f));
        float artW = w - 214, artH = h - 12;
        FrameLayout preview = new FrameLayout(context);
        preview.setBackground(ui.shape(Theme.black(0x80), 10));
        preview.setClipToOutline(true);
        preview.setClipChildren(true);
        card.addView(preview, ui.pos(artW, artH, 194, 6));
        tileRow(preview, ui, 10, artH, artW - 20, layout);
        card.setContentDescription(label);
        GradientDrawable bg = ui.shape(Theme.PANEL_ROW, Metrics.CONTROL);
        bg.setStroke(
                ui.px(selected ? 1.8f : 1f), selected ? Theme.white(0xE6) : Theme.white(0x26));
        card.setBackground(bg);
        card.setOnFocusChangeListener(
                (v, focused) -> {
                    GradientDrawable g = ui.shape(Theme.PANEL_ROW, Metrics.CONTROL);
                    g.setStroke(
                            ui.px(focused ? 2.4f : selected ? 1.8f : 1f),
                            focused ? Theme.WHITE : selected ? Theme.white(0xE6) : Theme.white(0x26));
                    card.setBackground(g);
                    card.setElevation(ui.px(focused ? 6 : 0));
                });
        card.setOnClickListener(v -> pick.run());
        return card;
    }

    /** Names under tiles: only the focused one, or every one softly. */
    static FrameLayout names(Context context, Ui ui, float w, float h, boolean always) {
        FrameLayout root = screen(context, ui, w, h);
        float gap = 10, tw = (w - 16 - gap * 2) / 3f, th = Math.min(tw * 9f / 16f, h * .55f);
        float y = (h - th) / 2f - 5;
        for (int i = 0; i < 3; i++) {
            float x = 8 + i * (tw + gap);
            block(root, ui, x, y, tw, th, Theme.white(i == 1 ? 0x38 : 0x22), 4);
            block(root, ui, x + tw * .22f, y + th * .26f, tw * .56f, th * .48f, Theme.white(0x44), 3);
            if (always || i == 1)
                block(root, ui, x + tw * .18f, y + th + 3, tw * .64f, 3,
                        Theme.white(always && i != 1 ? 0x66 : 0xCC), 2);
        }
        return root;
    }

    /** Where All apps lives: below Home's edge handle, or in its own top tab. */
    static FrameLayout allApps(Context context, Ui ui, float w, float h, boolean below) {
        FrameLayout root = screen(context, ui, w, h);
        if (below) {
            block(root, ui, 8, 10, w - 16, h * .5f, Theme.white(0x22), 5);
            block(root, ui, 12, 14, w * .38f, 4, Theme.white(0x44), 2);
            block(root, ui, w * .5f, h - 19, 30, 7, Theme.WHITE, 4);
        } else {
            block(root, ui, 8, 7, 26, 6, Theme.WHITE, 3);
            block(root, ui, 38, 8, 22, 4, Theme.white(0x44), 2);
            block(root, ui, 8, 20, w - 16, h - 29, Theme.white(0x22), 5);
            block(root, ui, 12, 25, w * .38f, 4, Theme.white(0x44), 2);
        }
        return root;
    }

    private static FrameLayout screen(Context context, Ui ui, float w, float h) {
        FrameLayout root = new FrameLayout(context);
        root.setBackground(ui.shape(Theme.black(0x80), 10));
        root.setClipToOutline(true);
        root.setClipChildren(true);
        return root;
    }

    private static void dock(FrameLayout root, Ui ui, float x, float y, float w) {
        float gap = 4, tw = (w - 5 * gap) / 6f, th = Math.min(tw * 9f / 16f, 14);
        for (int i = 0; i < 6; i++)
            block(root, ui, x + i * (tw + gap), y, tw, th, Theme.white(i == 0 ? 0x55 : 0x30), 3);
    }

    private static void row(FrameLayout root, Ui ui, float x, float y, float w, float h, int n, float gap, int color) {
        float tw = (w - (n - 1) * gap) / n;
        for (int i = 0; i < n; i++) block(root, ui, x + i * (tw + gap), y, tw, h, color, 2);
    }

    private static void block(FrameLayout root, Ui ui, float x, float y, float w, float h, int color, float r) {
        if (w <= 0 || h <= 0) return;
        View v = new View(root.getContext());
        v.setBackground(ui.shape(color, r));
        root.addView(v, ui.pos(w, h, x, y));
    }
    /** A small tick drawn in code (no text glyph, works in every language). */
    static View tick(Context context, Ui ui, int color) {
        View v =
                new View(context) {
                    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                    private final Path path = new Path();

                    @Override
                    protected void onDraw(Canvas canvas) {
                        float w = getWidth(), h = getHeight();
                        paint.setColor(color);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(Math.max(ui.px(1.5f), w * .13f));
                        paint.setStrokeCap(Paint.Cap.ROUND);
                        paint.setStrokeJoin(Paint.Join.ROUND);
                        path.reset();
                        path.moveTo(w * .2f, h * .52f);
                        path.lineTo(w * .42f, h * .74f);
                        path.lineTo(w * .82f, h * .27f);
                        canvas.drawPath(path, paint);
                    }
                };
        v.setWillNotDraw(false);
        return v;
    }

    /** Performance in three bars: Light one, Auto two, Quality all three. */
    static FrameLayout speed(Context context, Ui ui, float w, float h, int index) {
        FrameLayout root = screen(context, ui, w, h);
        int lit = index == Prefs.PERF_LIGHT ? 1 : index == Prefs.PERF_QUALITY ? 3 : 2;
        float barW = 22, gap = 12, total = barW * 3 + gap * 2;
        float baseY = h * .68f;
        float[] heights = {h * .22f, h * .34f, h * .46f};
        for (int i = 0; i < 3; i++) {
            block(root, ui, (w - total) / 2f + i * (barW + gap), baseY - heights[i], barW,
                    heights[i], Theme.white(i < lit ? 0xEE : 0x2E), 8);
        }
        if (index == Prefs.PERF_AUTO) {
            View dot = new View(context);
            dot.setBackground(ui.shape(Theme.WHITE, 8));
            root.addView(dot, ui.pos(16, 16, (w - 16) / 2f, h * .18f));
        }
        return root;
    }

}
