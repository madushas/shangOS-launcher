package dev.madusha.shangos;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.animation.OvershootInterpolator;
import android.widget.*;

import java.util.*;

/**
 * Settings → Home widgets. OK turns a widget on or off; Hold OK picks it up, Up and Down move it,
 * OK or Back puts it down. On the right, miniature pages show how the widgets fill Home, updated
 * with every change.
 */
final class WidgetEditor {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final ScreenHost host;
    final ArrayList<String> order;
    final HashSet<String> off = new HashSet<>();
    final HashMap<String, Runnable> paints = new HashMap<>();
    final LinearLayout list;
    final FrameLayout pages;
    final TextView hint;
    String moving;
    boolean ignoreUp;

    /**
     * Opens the editor over Home. {@code settingsRow} is the Settings row to select when it closes.
     */
    WidgetEditor(
            Activity activity,
            Ui ui,
            Prefs prefs,
            Overlays overlays,
            ScreenHost host,
            String settingsRow) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.host = host;
        inputs = !InputsWidget.list(activity).isEmpty();
        network = Net.enabled(prefs);
        order = WidgetBoard.order(prefs);
        list = new LinearLayout(activity);
        pages = new FrameLayout(activity);
        for (String id : WidgetBoard.IDS) if (!WidgetBoard.on(prefs, id)) off.add(id);
        FrameLayout o = overlays.open(Theme.SCRIM_DEEP);
        overlays.announce(ui.string(R.string.settings_row_widgets_title));
        overlays.onCancel(() -> host.backToSettings(settingsRow));
        FrameLayout panel = new FrameLayout(activity);
        panel.setBackground(ui.shape(Theme.panel(ui.oled()), Metrics.CARD));
        panel.setElevation(ui.px(24));
        panel.setClipChildren(false);
        float h = Math.max(440, 98 + order.size() * 61 + 20); // grows with the number of widgets
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ui.px(760), ui.px(h));
        lp.gravity = Gravity.CENTER;
        o.addView(panel, lp);
        panel.addView(
                ui.text(R.string.settings_row_widgets_title, 24, Color.WHITE, "sans-serif-medium"),
                ui.pos(420, 32, 28, 26));
        hint = ui.text("", 13, Theme.textWhite(0xB3), "sans-serif");
        hint.setSingleLine(true);
        panel.addView(hint, ui.pos(420, 18, 29, 64));
        setHint();
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        list.setPadding(ui.px(8), 0, ui.px(8), 0);
        panel.addView(list, ui.pos(436, order.size() * 61, 20, 98));
        pages.setClipChildren(false);
        panel.addView(pages, ui.pos(262, 370, 472, 34));
        for (String id : order) list.addView(row(id), rowParams());
        drawPages();
        if (host.motion()) {
            panel.setScaleX(.96f);
            panel.setScaleY(.96f);
            panel.animate()
                    .scaleX(1)
                    .scaleY(1)
                    .setDuration(360)
                    .setInterpolator(Motion.TILE)
                    .start();
        }
        host.post(() -> list.getChildAt(0).requestFocus());
    }

    LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, ui.px(54));
        p.bottomMargin = ui.px(7);
        return p;
    }

    final boolean inputs, network;

    boolean available(String id) {
        return WidgetCatalog.available(id, inputs, network);
    }

    String unavailable(String id) {
        return WidgetCatalog.of(id).needsInputs
                ? ui.string(R.string.widget_editor_unavailable_inputs)
                : Flavor.NETWORK
                        ? ui.string(R.string.widget_editor_unavailable_offline)
                        : ui.string(R.string.widget_editor_unavailable_offline_build);
    }

    void setHint() {
        hint.setText(
                ui.string(
                        moving != null
                                ? R.string.widget_editor_hint_moving
                                : R.string.widget_editor_hint_idle));
    }

    View row(String id) {
        FrameLayout row = new FrameLayout(activity);
        ui.focus(row);
        row.setClipChildren(false);
        View disc = new View(activity);
        row.addView(disc, ui.pos(32, 32, 12, 11));
        Glyph glyph = new Glyph(activity).kind(WidgetBoard.glyph(id));
        row.addView(glyph, ui.pos(18, 18, 19, 18));
        TextView name = ui.text(WidgetBoard.title(ui, id), 15, Color.WHITE, "sans-serif-medium");
        row.addView(name, ui.pos(224, 19, 56, 9));
        final TextView size = ui.line("", Metrics.CAPTION, Theme.textWhite(0xB3), "sans-serif-medium");
        size.setGravity(Gravity.END);
        row.addView(size, ui.pos(68, 19, 288, 9));
        TextView about =
                ui.text(
                        available(id) ? WidgetBoard.about(ui, id) : unavailable(id),
                        11.5f,
                        Theme.textWhite(0x99),
                        "sans-serif");
        about.setSingleLine(true);
        about.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(about, ui.pos(288, 15, 56, 31));
        final Switch sw = new Switch(activity, ui);
        row.addView(sw, ui.pos(44, 26, 368, 14));
        TextView grip = ui.text("≡", 22, Theme.INK, "sans-serif-medium");
        grip.setGravity(Gravity.CENTER);
        grip.setAlpha(0);
        row.addView(grip, ui.pos(40, 24, 368, 13));
        Runnable paint =
                () -> {
                    boolean f = row.hasFocus(),
                            m = id.equals(moving),
                            lit = f || m,
                            on = !off.contains(id) && available(id);
                    row.setBackground(ui.shape(lit ? Theme.PANEL_FOCUS : Theme.PANEL_ROW, Metrics.CONTROL));
                    name.setTextColor(lit ? Theme.INK : Color.WHITE);
                    about.setTextColor(lit ? Theme.DETAIL_ON_FOCUS : Theme.textWhite(0x99));
                    disc.setBackground(ui.oval(on ? Theme.BLUE : lit ? Theme.black(0x1A) : Theme.white(0x26)));
                    glyph.color(on ? Color.WHITE : lit ? Theme.INK : Theme.textWhite(0xCC));
                    sw.paint(on, lit, false, host.motion());
                    sw.setAlpha(m ? 0 : 1);
                    grip.setAlpha(m ? 1 : 0);
                    row.setAlpha(available(id) ? 1 : .5f);
                    size.setTextColor(lit ? Theme.DETAIL_ON_FOCUS : Theme.textWhite(0xB3));
                    size.setText(on ? sizeName(current(id)) : "");
                    // The row is one stop: what the widget is and whether it is shown.
                    row.setContentDescription(
                            ui.string(
                                    R.string.widget_editor_row_description,
                                    WidgetBoard.title(ui, id),
                                    available(id) ? WidgetBoard.about(ui, id) : unavailable(id),
                                    ui.string(on ? R.string.common_on : R.string.common_off)
                                            + (on ? ", " + sizeName(current(id)) : "")));
                };
        paints.put(id, paint);
        paint.run();
        row.setOnFocusChangeListener((v, f) -> {
            paint.run();
            lift(row, f);
            if (f) host.step(list.indexOfChild(row));
        });
        row.setOnClickListener(v -> {
            if (moving != null) return;
            host.click();
            if (!available(id)) {
                row.animate().cancel();
                row.setTranslationX(0);
                if (host.motion())
                    row.animate()
                            .translationX(ui.px(6))
                            .setDuration(70)
                            .withEndAction(() ->
                                    row.animate()
                                            .translationX(0)
                                            .setDuration(320)
                                            .setInterpolator(new OvershootInterpolator(3f))
                                            .start())
                            .start();
                return;
            }
            if (!off.remove(id)) off.add(id);
            save();
            paint.run();
            drawPages();
            if (id.equals("weather") && !off.contains(id))
                Toast.makeText(activity, R.string.widget_editor_toast_weather_on, Toast.LENGTH_LONG)
                        .show();
        });
        row.setOnLongClickListener(v -> {
            host.click();
            moving = id;
            ignoreUp = true;
            setHint();
            paint.run();
            lift(row, true);
            return true;
        });
        row.setOnKeyListener((v, key, e) -> {
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            if (!id.equals(moving)) {
                if (moving != null
                        || key != KeyEvent.KEYCODE_DPAD_LEFT && key != KeyEvent.KEYCODE_DPAD_RIGHT)
                    return false;
                int step = key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1;
                if (down) resize(id, ui.rtl() ? -step : step);
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_CENTER
                    || key == KeyEvent.KEYCODE_ENTER
                    || key == KeyEvent.KEYCODE_BACK) {
                if (!down) {
                    if (ignoreUp && key != KeyEvent.KEYCODE_BACK) ignoreUp = false;
                    else drop(row);
                }
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (down) move(row, id, key == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1);
                return true;
            }
            return key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        });
        A11y.decorateChildren(row); // the row's description is the widget name
        return row;
    }

    BoardPacker.Size current(String id) {
        BoardPacker.Size picked = WidgetCatalog.chosen(prefs.widgetSizes(), id);
        return picked != null ? picked : WidgetCatalog.size(id);
    }

    String sizeName(BoardPacker.Size size) {
        return ui.string(
                size == BoardPacker.Size.S
                        ? R.string.widget_size_small
                        : size == BoardPacker.Size.W
                                ? R.string.widget_size_wide
                                : R.string.widget_size_large);
    }

    /** Left and Right step through the sizes a card supports. */
    void resize(String id, int step) {
        if (off.contains(id) || !available(id)) return;
        BoardPacker.Size[] all = WidgetCatalog.sizes(id);
        int at = java.util.Arrays.asList(all).indexOf(current(id));
        int next = Math.max(0, Math.min(all.length - 1, at + step));
        if (next == at) return;
        host.click();
        prefs.setWidgetSizes(WidgetCatalog.withSize(prefs.widgetSizes(), id, all[next]));
        paints.get(id).run();
        drawPages();
    }

    void lift(View row, boolean f) {
        boolean m = moving != null && row.hasFocus();
        float s = m ? 1.045f : f ? 1.02f : 1;
        row.animate().cancel();
        if (host.motion())
            row.animate().scaleX(s).scaleY(s).setDuration(300).setInterpolator(Motion.TILE).start();
        else {
            row.setScaleX(s);
            row.setScaleY(s);
        }
        row.setElevation(ui.px(m ? 22 : f ? 10 : 0));
        row.setTranslationZ(ui.px(m ? 10 : 0));
    }

    /**
     * Swaps the picked-up row with its neighbour. The neighbour moves in the list (the focused row
     * stays attached, so it keeps focus) and both glide from their old places.
     */
    void move(View row, String id, int d) {
        int i = order.indexOf(id), j = i + d;
        if (j < 0 || j >= order.size()) return;
        View other = list.getChildAt(j);
        int rowTop = row.getTop(), otherTop = other.getTop();
        Collections.swap(order, i, j);
        list.removeView(other);
        list.addView(other, i, rowParams());
        for (View v : new View[] {row, other}) {
            float from = v == row ? rowTop - otherTop : otherTop - rowTop;
            v.animate().cancel();
            v.setTranslationY(from);
            if (host.motion())
                v.animate().translationY(0).setDuration(300).setInterpolator(Motion.EASE).start();
            else v.setTranslationY(0);
        }
        row.animate().scaleX(1.045f).scaleY(1.045f).setDuration(300).start();
        host.step(j);
        save();
        drawPages();
    }

    void drop(View row) {
        moving = null;
        host.click();
        setHint();
        for (Runnable r : paints.values()) r.run();
        lift(row, true);
        save();
    }

    void save() {
        WidgetBoard.save(prefs, order, off);
    }

    /**
     * Miniature Home pages: the greeting, the widgets of each page, and the apps that stay
     * underneath.
     */
    void drawPages() {
        pages.removeAllViews();
        pages.addView(
                ui.text(
                        R.string.widget_editor_preview_title,
                        13,
                        Theme.textWhite(0x99),
                        "sans-serif-medium"),
                ui.pos(240, 16, 2, 0));
        ArrayList<ArrayList<BoardPacker.Slot>> layout = WidgetBoard.slotPages(prefs, inputs);
        if (layout.isEmpty()) {
            TextView t =
                    ui.text(
                            R.string.widget_editor_preview_empty,
                            12.5f,
                            Theme.textWhite(0x80),
                            "sans-serif");
            pages.addView(t, ui.pos(250, 18, 2, 30));
            return;
        }
        float mw = 122, mh = 69, k = (mw - 16) / BoardPacker.gridWidth();
        for (int p = 0; p < Math.min(6, layout.size()); p++) {
            float x = (p % 2) * (mw + 14), y = 28 + (p / 2) * (mh + 30);
            FrameLayout mini = new FrameLayout(activity);
            GradientDrawable bg = ui.shape(Theme.white(0x14), 8);
            bg.setStroke(Math.max(1, ui.px(.8f)), Theme.white(0x26));
            mini.setBackground(bg);
            pages.addView(mini, ui.pos(mw, mh, x, y));
            View g1 = new View(activity);
            g1.setBackground(ui.shape(Theme.white(0x66), 1.5f));
            mini.addView(g1, ui.pos(30, 3.5f, 8, 8));
            View g2 = new View(activity);
            g2.setBackground(ui.shape(Theme.white(0x33), 1.5f));
            mini.addView(g2, ui.pos(20, 2.5f, 8, 14));
            ArrayList<BoardPacker.Slot> ids = layout.get(p);
            // The cards where the board really puts them, scaled into the miniature.
            float kv = 36 / BoardPacker.gridHeight();
            for (BoardPacker.Slot slot : ids) {
                float bx = 8 + slot.x() * k, by = 19 + slot.y() * kv;
                float bw = slot.width() * k, bh = slot.height() * kv;
                View b = new View(activity);
                b.setBackground(ui.shape(Theme.white(0x33), 3));
                mini.addView(b, ui.pos(bw, bh, bx, by));
                Glyph g = new Glyph(activity).kind(WidgetBoard.glyph(slot.id)).color(Theme.textWhite(0xD9));
                mini.addView(g, ui.pos(12, 12, bx + bw / 2 - 6, by + bh / 2 - 6));
            }
            float aw = (mw - 16 - 5 * 3) / 6f;
            for (int a = 0; a < 6; a++) {
                View app = new View(activity);
                app.setBackground(ui.shape(Theme.white(0x26), 2));
                mini.addView(app, ui.pos(aw, 7, 8 + a * (aw + 3), mh - 11));
            }
            ArrayList<String> names = new ArrayList<>();
            for (BoardPacker.Slot slot : ids) names.add(WidgetBoard.title(ui, slot.id));
            TextView label = ui.text(String.join(" · ", names), 11, Theme.textWhite(0xA6), "sans-serif");
            label.setSingleLine(true);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            pages.addView(label, ui.pos(mw, 15, x + 1, y + mh + 6));
        }
    }
}
