package dev.madusha.shangos;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.function.Supplier;

/**
 * The Settings page: category pills across the top, then a full-height unboxed list of the
 * section's rows on the left and a live preview column on the right, split by weights. Left and
 * Right on a pill switch section; Down enters the rows; the preview follows the row in focus and
 * falls back to the section's own title and sentence. A row is a value with a chevron or a switch
 * bound to a preference; the dialogs they open (wallpaper, name, city, ...) are separate classes,
 * and {@link SettingsPages} builds the rows.
 */
final class SettingsScreen {
    /** What Settings needs from the launcher, besides the shared {@link ScreenHost}. */
    interface Host {
        /** True on a pale wallpaper (dark text). */
        boolean light();

        /** The frame the page is drawn into. */
        FrameLayout content();

        /** The Settings tab: focus moves there when going up from the first row. */
        View settingsTab();

        /** True while Movie night hides the top bar (no tab above to focus). */
        boolean topBarHidden();

        void clockVisible(boolean visible);

        /** The top-bar Now Playing chip was switched on or off. */
        void nowPlayingChipChanged();

        /** The living wallpaper or the performance choice changed. */
        void ambientChanged();

        /** Frosted glass was switched on or off. */
        void glassChanged();

        /** Rebuild Settings and select the row {@code id} (see {@link SettingsRows}). */
        void reload(String id);

        /** The performance choice and the tier it gives on this TV. */
        Performance performance();
    }

    private static final SettingsRows.Section[] SECTIONS = SettingsRows.Section.values();

    // Layout, in the launcher's 960 x 540 units.
    private static final int PILL_X = 48, PILL_Y = 84, PILL_H = 40, PILL_GAP = 8;
    private static final int BODY_X = 48, BODY_BOTTOM = 504;
    private static final int GAP = 24;
    // Rows are tighter in Compact and further apart in Cozy.
    private final int ROW_H = Metrics.COMPACT.equals(Metrics.layoutSize()) ? 50
            : Metrics.COZY.equals(Metrics.layoutSize()) ? 62 : 56;
    private final int ROW_GAP = (int) Metrics.space() / 2;
    private static final int LIST_WEIGHT = 3, PREVIEW_WEIGHT = 2;
    // The preview column's width follows from the weights: (864 - 24) * 2 / 5.
    private static final int BODY_W = 864;
    private static final int PREVIEW_W = (BODY_W - GAP) * PREVIEW_WEIGHT / (LIST_WEIGHT + PREVIEW_WEIGHT);
    private static final int PREVIEW_IMAGE_H = PREVIEW_W * 9 / 16;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final ScreenHost screens;
    private final Host host;
    private final SettingsPages pages;

    /** The section shown: an index into {@link #SECTIONS}. */
    private int group;
    private final ArrayList<View> pills = new ArrayList<>();
    private LinearLayout pillRow;
    private ArrayList<View> rows = new ArrayList<>();
    private final ArrayList<String> rowIds = new ArrayList<>();
    private LinearLayout list;
    private ScrollView scroll;
    private TextView previewTitle, previewBody;
    private ImageView previewImage;
    private Indicator indicator;
    private ValueAnimator glide;
    private int lastRow;

    /** Row id to focus once the rows exist (and after a rebuild, e.g. when apps finish loading). */
    private String restoreRow;

    SettingsScreen(
            Activity activity,
            Ui ui,
            Prefs prefs,
            ScreenHost screens,
            Host host,
            SettingsPages pages) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.screens = screens;
        this.host = host;
        this.pages = pages;
    }

    /** Another page is shown: forget the views. */
    void clear() {
        pills.clear();
        rows = new ArrayList<>();
        rowIds.clear();
    }

    /** The next build shows the section of row {@code id} (a dialog is returning to it). */
    void showSectionOf(String id) {
        SettingsRows.Spec spec = SettingsRows.of(id);
        if (spec != null) group = spec.section.ordinal();
    }

    /** Focus goes to the row of category pills (from the tab bar's Down key). */
    void focusSections() {
        restoreRow = null;
        if (group < pills.size()) pills.get(group).requestFocus();
    }

    /** Selects the row {@code id} of the section shown once the page is laid out. */
    void focusRow(String id) {
        restoreRow = id;
        screens.post(this::focusRestore);
    }

    /** Focuses the pending row again after a rebuild; falls back to the pills. */
    private void focusRestore() {
        if (restoreRow == null) return;
        int at = rowIds.indexOf(restoreRow);
        if (at >= 0) {
            View row = rows.get(at);
            row.requestFocus();
            revealWhenLaidOut(row);
        } else focusSections();
    }

    /** The row was focused before the first layout: scroll it clear once the list has a height. */
    private void revealWhenLaidOut(View row) {
        ScrollView sv = scroll;
        if (sv == null) return;
        if (sv.getHeight() > 0) {
            reveal(row);
            return;
        }
        sv.addOnLayoutChangeListener(
                new View.OnLayoutChangeListener() {
                    @Override
                    public void onLayoutChange(
                            View v,
                            int left,
                            int top,
                            int right,
                            int bottom,
                            int oldLeft,
                            int oldTop,
                            int oldRight,
                            int oldBottom) {
                        sv.removeOnLayoutChangeListener(this);
                        if (row.getParent() != null) reveal(row);
                    }
                });
    }

    /**
     * True when focus is on a row (not on the pills): Back then returns to the pills (see
     * {@link BackPolicy}); from the pills it leaves Settings.
     */
    boolean rowFocused() {
        View now = activity.getCurrentFocus();
        return now != null && rows.contains(now);
    }

    /** A switch row's state: "motion" also follows the system's animation setting. */
    private boolean isOn(String toggle) {
        return toggle.equals("motion") ? screens.motion() : prefs.flag(toggle);
    }

    private int ink(int alpha) {
        return Theme.ink(host.light(), alpha);
    }

    /** Builds the Settings page into the launcher's content frame. */
    void show(boolean focus) {
        FrameLayout content = host.content();
        pills.clear();
        // Heights follow the text size, so a Larger or Extra large pill never clips its box.
        float pillH = Metrics.rowHeight(PILL_H);
        float bodyY = PILL_Y + pillH + 20;
        float bodyH = BODY_BOTTOM - bodyY;
        pillRow = new LinearLayout(activity);
        pillRow.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(pillRow, ui.pos(BODY_W, pillH, PILL_X, PILL_Y));
        for (int g = 0; g < SECTIONS.length; g++) {
            View pill = pill(g);
            pills.add(pill);
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.MATCH_PARENT);
            if (g > 0) lp.setMarginStart(ui.px(PILL_GAP));
            pillRow.addView(pill, lp);
        }

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(body, ui.pos(BODY_W, bodyH, BODY_X, bodyY));

        FrameLayout left = new FrameLayout(activity);
        // The list scrolls itself (reveal) so a focused row is never cut at the edge.
        scroll =
                new ScrollView(activity) {
                    @Override
                    protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
                        return 0;
                    }
                };
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(ui.px(24));
        list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        left.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        // A slim bar beside the rows says where the visible part sits in the list.
        indicator = new Indicator(activity);
        FrameLayout.LayoutParams ind = new FrameLayout.LayoutParams(ui.px(4), -1);
        ind.gravity = Gravity.END | Gravity.TOP;
        ind.setMargins(0, ui.px(8), ui.px(8), ui.px(8));
        left.addView(indicator, ind);
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> indicator.update(scroll, list));
        body.addView(left, new LinearLayout.LayoutParams(0, -1, LIST_WEIGHT));

        FrameLayout right = new FrameLayout(activity);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, -1, PREVIEW_WEIGHT);
        rp.setMarginStart(ui.px(GAP));
        body.addView(right, rp);
        previewImage = new ImageView(activity);
        previewImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        previewImage.setBackground(ui.shape(Theme.white(0x1F), Metrics.CONTROL));
        previewImage.setClipToOutline(true);
        previewImage.setVisibility(View.GONE);
        A11y.decorative(previewImage); // the preview text describes it
        // A column, so a two-line heading pushes the sentence down instead of being clipped.
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        right.addView(column, new FrameLayout.LayoutParams(-1, -1));
        column.addView(previewImage, new LinearLayout.LayoutParams(-1, ui.px(PREVIEW_IMAGE_H)));
        previewTitle = ui.text("", Metrics.TITLE, Theme.text(host.light(), 0xFF), "sans-serif-medium");
        previewTitle.setMaxLines(2);
        previewTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        column.addView(previewTitle, new LinearLayout.LayoutParams(-1, -2));
        previewBody = ui.text("", Metrics.BODY, Theme.text(host.light(), 0xB3), "sans-serif");
        previewBody.setMaxLines(6);
        previewBody.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = ui.px(8);
        column.addView(previewBody, bp);

        build();
        if (restoreRow != null) screens.post(this::focusRestore);
        else if (focus) screens.post(this::focusSections);
    }

    /** The page is left for Home or Apps: a pending restored row must not follow it back. */
    void leave() {
        restoreRow = null;
    }

    /** Fills the list with the rows of the section shown and previews the section itself. */
    private void build() {
        SettingsRows.Section section = SECTIONS[group];
        list.removeAllViews();
        rows = new ArrayList<>();
        rowIds.clear();
        for (SettingsRow row : pages.rows(section)) {
            rows.add(render(list, row));
            rowIds.add(row.id);
        }
        scroll.scrollTo(0, 0);
        list.post(() -> indicator.update(scroll, list));
        previewSection();
        lastRow = 0;
        paintPills();
    }

    /** The preview column's fallback: the section's own title and sentence. */
    private void previewSection() {
        SettingsRows.Section section = SECTIONS[group];
        preview(0, ui.stringName(section.titleKey), ui.stringName(section.aboutKey));
    }

    /** The live preview column: a picture (0 for none), a heading and a sentence. */
    private void preview(int thumb, String heading, String body) {
        if (previewTitle == null) return;
        if (thumb != 0) {
            if (thumb == Wallpaper.PHOTO_THUMB)
                previewImage.setImageBitmap(PhotoStore.thumbnail(activity));
            else previewImage.setImageResource(thumb);
            previewImage.setVisibility(View.VISIBLE);
        } else previewImage.setVisibility(View.GONE);
        previewTitle.setText(heading);
        previewBody.setText(body);
        LinearLayout.LayoutParams tp = (LinearLayout.LayoutParams) previewTitle.getLayoutParams();
        tp.topMargin = thumb != 0 ? ui.px(16) : 0;
        previewTitle.setLayoutParams(tp);
    }

    /** Shows another section's rows at once, with a short fade. */
    private void select(int target) {
        if (target == group) return;
        group = target;
        paintPills();
        build();
        list.setAlpha(0);
        list.setTranslationY(ui.px(8));
        list.animate()
                .alpha(1)
                .translationY(0)
                .setDuration(screens.motion() ? 200 : 0)
                .setInterpolator(Motion.EASE)
                .withLayer()
                .start();
    }

    private void paintPills() {
        for (View pill : pills) pill.getOnFocusChangeListener().onFocusChange(pill, pill.hasFocus());
    }

    /** One category pill. */
    private View pill(int g) {
        TextView item =
                ui.text(
                        ui.stringName(SECTIONS[g].titleKey),
                        Metrics.BODY,
                        Theme.text(host.light(), 0xFF),
                        "sans-serif-medium");
        item.setGravity(Gravity.CENTER);
        item.setPadding(ui.px(18), 0, ui.px(18), 0);
        ui.focus(item);
        String sectionTitle = ui.stringName(SECTIONS[g].titleKey);
        item.setOnFocusChangeListener(
                (v, f) -> {
                    boolean current = g == group;
                    boolean pale = host.light();
                    item.setContentDescription(
                            current
                                    ? ui.string(R.string.tab_selected_description, sectionTitle)
                                    : sectionTitle);
                    float r = Metrics.rowHeight(PILL_H) / 2f;
                    if (f) item.setBackground(ui.shape(Theme.focusFill(pale), r));
                    else if (current)
                        item.setBackground(
                                ui.shape(pale ? Theme.black(0x33) : Theme.white(0x29), r));
                    else item.setBackground(ui.shape(Theme.glass(pale, ui.oled()), r));
                    item.setTextColor(
                            f ? Theme.focusInk(pale) : Theme.text(pale, current ? 0xFF : 0xB3));
                });
        // A focus change alone never switches sections: only a key or click on a pill does.
        item.setOnClickListener(
                v -> {
                    if (g != group) switchSection(g);
                    rowToFocus().requestFocus();
                });
        item.setOnKeyListener(
                (v, key, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (key == KeyEvent.KEYCODE_DPAD_UP) {
                        if (!host.topBarHidden()) host.settingsTab().requestFocus();
                        return true;
                    }
                    if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                        rowToFocus().requestFocus();
                        return true;
                    }
                    if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        // The pills mirror in RTL, so the physical key maps to a visual direction.
                        int step =
                                key == KeyEvent.KEYCODE_DPAD_RIGHT
                                        ? (ui.rtl() ? -1 : 1)
                                        : (ui.rtl() ? 1 : -1);
                        int target = g + step;
                        if (target >= 0 && target < pills.size()) {
                            switchSection(target);
                            pills.get(target).requestFocus();
                        }
                        return true;
                    }
                    return false;
                });
        return item;
    }

    /** Moves to another section from the pills (Left/Right or a click) and keeps focus there. */
    private void switchSection(int target) {
        if (target < 0 || target >= pills.size() || target == group) return;
        restoreRow = null;
        screens.step(target);
        select(target);
    }

    /** The row to enter when going down from the pills. */
    private View rowToFocus() {
        return rows.isEmpty() ? pills.get(group) : rows.get(Math.min(lastRow, rows.size() - 1));
    }

    /** Scrolls the list so the focused row sits clear of the faded edges. */
    private void reveal(View row) {
        ScrollView sv = scroll;
        if (sv == null || row.getParent() == null || row.getParent().getParent() != sv) return;
        ViewGroup column = (ViewGroup) row.getParent();
        int top = row.getTop(), bottom = row.getBottom(), margin = ui.px(16);
        int h = sv.getHeight(), y = sv.getScrollY();
        int max = Math.max(0, column.getHeight() - h), target = y;
        if (top - margin < y) target = top - margin;
        else if (bottom + margin > y + h) target = bottom + margin - h;
        target = Math.max(0, Math.min(max, target));
        if (glide != null) glide.cancel();
        if (target == y) return;
        if (!screens.motion()) {
            sv.scrollTo(0, target);
            return;
        }
        glide = ValueAnimator.ofInt(y, target);
        glide.setDuration(200);
        glide.setInterpolator(Motion.EASE);
        glide.addUpdateListener(a -> sv.scrollTo(0, (int) a.getAnimatedValue()));
        glide.start();
    }

    /**
     * Draws a row: its name on the left and, on the right, a value with a chevron or a switch
     * bound to a preference. The list is unboxed (no panel behind it); the row in focus fills with
     * the same bright pill as the tab bar.
     */
    private View render(LinearLayout parent, SettingsRow def) {
        String label = ui.stringName(def.titleKey);
        Supplier<String> value = def.value;
        String toggle = def.toggle;
        FrameLayout row = new FrameLayout(activity);
        ui.focus(row);
        TextView name = ui.line(label, Metrics.HEADING, Color.WHITE, "sans-serif-medium");
        // The name stops short of the value (at 300) or the switch (at 436).
        float nameW = value != null ? 264 : toggle != null ? 400 : 456;
        row.addView(name, ui.pos(nameW, ui.rowHeight(24), 24, 14));
        TextView detail = null;
        if (value != null) {
            String text = value.get();
            detail =
                    ui.line(
                            text + (text.isEmpty() ? ui.chevron() : "   " + ui.chevron()),
                            Metrics.BODY,
                            Theme.detail(false, host.light()),
                            "sans-serif");
            detail.setGravity(Gravity.END);
            row.addView(detail, ui.pos(180, ui.rowHeight(24), 300, 14));
        }
        final Switch toggleView = toggle != null ? new Switch(activity, ui) : null;
        if (toggleView != null) row.addView(toggleView, ui.pos(44, 26, 436, 14));
        final TextView valueView = detail;
        Runnable paint =
                () -> {
                    boolean f = row.hasFocus(), pale = host.light();
                    row.setBackground(f ? ui.shape(Theme.focusFill(pale), Metrics.CONTROL) : null);
                    int on = Theme.focusInk(pale);
                    name.setTextColor(f ? on : Theme.text(pale, 0xFF));
                    if (valueView != null)
                        valueView.setTextColor(
                                f ? Theme.detail(true, pale) : Theme.detail(false, pale));
                    if (toggleView != null)
                        toggleView.paint(isOn(toggle), f, pale, screens.motion());
                    // The row says its value or switch state, not just its name.
                    String state =
                            toggle != null
                                    ? ui.string(
                                            isOn(toggle) ? R.string.common_on : R.string.common_off)
                                    : value != null ? value.get() : "";
                    row.setContentDescription(
                            state.isEmpty()
                                    ? label
                                    : ui.string(
                                            R.string.settings_row_state_description, label, state));
                };
        paint.run();
        row.setOnFocusChangeListener(
                (v, f) -> {
                    paint.run();
                    if (!f) return;
                    lastRow = parent.indexOfChild(row);
                    if (def.preview != null) {
                        SettingsRow.Preview p = def.preview.get();
                        preview(p.thumb, p.title, p.body);
                    } else previewSection();
                    screens.step(lastRow);
                    reveal(row);
                });
        row.setOnClickListener(
                v -> {
                    screens.click();
                    if (toggle != null) {
                        boolean enabled = isOn(toggle);
                        prefs.setFlag(toggle, !enabled);
                        paint.run();
                    }
                    def.action.run();
                });
        row.setOnKeyListener(
                (v, key, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    restoreRow = null;
                    int at = parent.indexOfChild(row);
                    if (key == KeyEvent.KEYCODE_DPAD_UP) {
                        if (at == 0) pills.get(group).requestFocus();
                        else parent.getChildAt(at - 1).requestFocus();
                        return true;
                    }
                    if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (at < parent.getChildCount() - 1)
                            parent.getChildAt(at + 1).requestFocus();
                        return true;
                    }
                    if (key
                            == (ui.rtl()
                                    ? KeyEvent.KEYCODE_DPAD_RIGHT
                                    : KeyEvent.KEYCODE_DPAD_LEFT)) {
                        focusSections();
                        return true;
                    }
                    return key
                            == (ui.rtl()
                                    ? KeyEvent.KEYCODE_DPAD_LEFT
                                    : KeyEvent.KEYCODE_DPAD_RIGHT);
                });
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(-1, ui.px(Metrics.rowHeight(ROW_H)));
        lp.bottomMargin = ui.px(ROW_GAP);
        parent.addView(row, lp);
        A11y.decorateChildren(row); // one stop per row, with its value or switch state
        return row;
    }

    /** A slim bar beside the rows: where the visible part sits in the whole list. */
    private final class Indicator extends View {
        private final android.graphics.Paint paint =
                new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private float top, size = 1;

        Indicator(Activity context) {
            super(context);
            setVisibility(INVISIBLE);
        }

        void update(ScrollView sv, View column) {
            int total = column.getHeight(), shown = sv.getHeight();
            boolean needed = total > shown + 4 && shown > 0;
            setVisibility(needed ? VISIBLE : INVISIBLE);
            if (!needed) return;
            size = shown / (float) total;
            top = sv.getScrollY() / (float) total;
            invalidate();
        }

        @Override
        protected void onDraw(android.graphics.Canvas canvas) {
            float w = getWidth(), h = getHeight();
            paint.setColor(ink(0x24));
            canvas.drawRoundRect(0, 0, w, h, w / 2, w / 2, paint);
            paint.setColor(ink(0xB3));
            canvas.drawRoundRect(0, top * h, w, (top + size) * h, w / 2, w / 2, paint);
        }
    }
}
