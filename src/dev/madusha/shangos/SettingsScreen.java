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
 * The Settings page, in the usual settings layout: the sections down the left, and on the right one
 * panel with the section's title, a sentence about it and its rows, with help for the row in focus
 * underneath. Moving down the sections shows each one at once; Right enters the rows, Left comes
 * back. A row is a value with a chevron or a switch bound to a preference; the dialogs they open
 * (wallpaper, name, city, ...) are separate classes, and {@link SettingsPages} builds the rows.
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

    // Layout, in the launcher's 960 x 540 units, on an 8 unit grid.
    private static final int RAIL_X = 48, RAIL_W = 224, ITEM_H = 48, ITEM_GAP = 8, TOP = 104;
    private static final int PANEL_X = 304, PANEL_W = 608, PANEL_H = 392, ROW_H = 56, ROW_GAP = 8;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final ScreenHost screens;
    private final Host host;
    private final SettingsPages pages;

    /** The section shown: an index into {@link #SECTIONS}. */
    private int group;
    private final ArrayList<View> rail = new ArrayList<>();
    private ArrayList<View> rows = new ArrayList<>();
    private final ArrayList<String> rowIds = new ArrayList<>();
    private LinearLayout list;
    private ScrollView scroll;
    private TextView title, about, help;
    private ImageView helpImage;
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
        rail.clear();
        rows = new ArrayList<>();
        rowIds.clear();
    }

    /** The next build shows the section of row {@code id} (a dialog is returning to it). */
    void showSectionOf(String id) {
        SettingsRows.Spec spec = SettingsRows.of(id);
        if (spec != null) group = spec.section.ordinal();
    }

    /** Focus goes to the list of sections (from the tab bar's Down key). */
    void focusSections() {
        restoreRow = null;
        if (group < rail.size()) rail.get(group).requestFocus();
    }

    /** Selects the row {@code id} of the section shown once the page is laid out. */
    void focusRow(String id) {
        restoreRow = id;
        screens.post(this::focusRestore);
    }

    /** Focuses the pending row again after a rebuild; falls back to the section list. */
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
     * True when focus is on a row (not on the list of sections): Back then goes to the section (see
     * {@link BackPolicy}); from the list it leaves Settings.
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

    /** The help line for the row in focus, with a picture for the wallpaper rows. */
    private void preview(int thumb, String heading, String body) {
        if (help == null) return;
        if (thumb != 0) {
            if (thumb == Wallpaper.PHOTO_THUMB)
                helpImage.setImageBitmap(PhotoStore.thumbnail(activity));
            else helpImage.setImageResource(thumb);
            helpImage.setVisibility(View.VISIBLE);
        } else helpImage.setVisibility(View.GONE);
        help.setText(body);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) help.getLayoutParams();
        lp.setMarginStart(ui.px(thumb != 0 ? 104 : 24));
        lp.width = ui.px(thumb != 0 ? 480 : 560);
        help.setLayoutParams(lp);
    }

    /** Builds the Settings page into the launcher's content frame. */
    void show(boolean focus) {
        FrameLayout content = host.content();
        rail.clear();
        for (int g = 0; g < SECTIONS.length; g++) {
            View item = sectionItem(g);
            rail.add(item);
            content.addView(
                    item,
                    ui.pos(
                            RAIL_W,
                            Metrics.rowHeight(ITEM_H),
                            RAIL_X,
                            TOP + g * (Metrics.rowHeight(ITEM_H) + ITEM_GAP)));
        }
        FrameLayout panel = new FrameLayout(activity);
        panel.setBackground(ui.glass(panel, host.light(), Metrics.CARD));
        content.addView(panel, ui.pos(PANEL_W, PANEL_H, PANEL_X, TOP));
        // Heights follow the text size so a Larger or Extra large label never clips its box.
        float titleH = Metrics.rowHeight(40), aboutH = Metrics.rowHeight(24);
        title = ui.text("", 32, Theme.text(host.light(), 0xFF), "sans-serif-medium");
        panel.addView(title, ui.pos(540, titleH, 24, 20));
        about = ui.text("", 16, Theme.text(host.light(), 0xB3), "sans-serif");
        panel.addView(about, ui.pos(540, aboutH, 24, 22 + titleH));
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
        // A slim bar beside the rows says where the visible part sits in the list, so nobody
        // thinks it ends early. The list gives up height as the title and the help line grow, so
        // the help never runs past the panel's bottom edge.
        float helpH = Metrics.rowHeight(40), helpY = PANEL_H - 8 - helpH;
        float listY = 24 + titleH + aboutH + 8, listH = helpY - 8 - listY;
        panel.addView(scroll, ui.pos(PANEL_W - 32, listH, 8, listY));
        indicator = new Indicator(activity);
        panel.addView(indicator, ui.pos(4, listH - 16, PANEL_W - 16, listY + 8));
        scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> indicator.update(scroll, list));
        helpImage = new ImageView(activity);
        helpImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        helpImage.setBackground(ui.shape(Theme.white(0x1F), 6));
        helpImage.setClipToOutline(true);
        helpImage.setVisibility(View.GONE);
        A11y.decorative(helpImage); // the help text describes it
        panel.addView(helpImage, ui.pos(64, Metrics.rowHeight(36), 24, helpY + 4));
        help = ui.text("", 15, Theme.text(host.light(), 0xD9), "sans-serif");
        help.setMaxLines(2);
        help.setEllipsize(android.text.TextUtils.TruncateAt.END);
        panel.addView(help, ui.pos(560, helpH, 24, helpY));
        build();
        paintSections();
        if (restoreRow != null) screens.post(this::focusRestore);
        else if (focus) screens.post(this::focusSections);
    }

    /** The page is left for Home or Apps: a pending restored row must not follow it back. */
    void leave() {
        restoreRow = null;
    }

    /** Fills the panel with the rows of the section shown. */
    private void build() {
        SettingsRows.Section section = SECTIONS[group];
        title.setText(ui.stringName(section.titleKey));
        about.setText(ui.stringName(section.aboutKey));
        list.removeAllViews();
        rows = new ArrayList<>();
        rowIds.clear();
        for (SettingsRow row : pages.rows(section)) {
            rows.add(render(list, row));
            rowIds.add(row.id);
        }
        scroll.scrollTo(0, 0);
        list.post(() -> indicator.update(scroll, list));
        preview(0, "", "");
        lastRow = 0;
    }

    /** Shows another section's rows at once, with a short fade. */
    private void select(int target) {
        if (target == group) return;
        group = target;
        paintSections();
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

    private void paintSections() {
        for (View item : rail) item.getOnFocusChangeListener().onFocusChange(item, item.hasFocus());
    }

    /** One entry of the list of sections. */
    private View sectionItem(int g) {
        FrameLayout item = new FrameLayout(activity);
        ui.focus(item);
        String sectionTitle = ui.stringName(SECTIONS[g].titleKey);
        item.setContentDescription(sectionTitle);
        TextView name = ui.text(sectionTitle, 18, Theme.text(host.light(), 0xFF), "sans-serif-medium");
        item.addView(name, ui.pos(RAIL_W - 40, 24, 20, 12));
        A11y.decorateChildren(item); // the item's description is the label
        item.setOnFocusChangeListener(
                (v, f) -> {
                    boolean current = g == group;
                    boolean pale = host.light();
                    item.setContentDescription(
                            current
                                    ? ui.string(R.string.tab_selected_description, sectionTitle)
                                    : sectionTitle);
                    int mark = pale ? Theme.black(0x33) : Theme.white(0x29);
                    item.setBackground(
                            f
                                    ? ui.shape(Theme.focusFill(pale), Metrics.CONTROL)
                                    : current ? ui.shape(mark, Metrics.CONTROL) : null);
                    name.setTextColor(
                            f ? Theme.focusInk(pale) : Theme.text(pale, current ? 0xFF : 0xB3));
                });
        // A focus change alone never switches sections: when a page is opened or rebuilt the
        // system may focus the first rail item before the wanted row is focused, and that must
        // not pull the page back to Appearance. Only a key or click on the rail changes section.
        item.setOnClickListener(
                v -> {
                    if (g != group) switchSection(g);
                    rowToFocus().requestFocus();
                });
        item.setOnKeyListener(
                (v, key, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (key == KeyEvent.KEYCODE_DPAD_UP) {
                        if (g == 0) {
                            if (!host.topBarHidden()) host.settingsTab().requestFocus();
                        } else switchSection(g - 1);
                        return true;
                    }
                    if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (g < rail.size() - 1) switchSection(g + 1);
                        return true;
                    }
                    // Right enters the rows in a left-to-right layout; the mirrored layout swaps it.
                    if (key == (ui.rtl() ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT)) {
                        rowToFocus().requestFocus();
                        return true;
                    }
                    return key
                            == (ui.rtl()
                                    ? KeyEvent.KEYCODE_DPAD_RIGHT
                                    : KeyEvent.KEYCODE_DPAD_LEFT);
                });
        return item;
    }

    /** Moves to another section from the rail (Up or Down) and keeps focus on that entry. */
    private void switchSection(int target) {
        if (target < 0 || target >= rail.size() || target == group) return;
        restoreRow = null;
        screens.step(target);
        select(target);
        rail.get(target).requestFocus();
    }

    /** The row to enter when going right from the list of sections. */
    private View rowToFocus() {
        return rows.isEmpty() ? rail.get(group) : rows.get(Math.min(lastRow, rows.size() - 1));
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
     * Draws a row of the panel: its name on the left and, on the right, a value with a chevron or a
     * switch bound to a preference. Rows are one panel with hairlines between them, not a card
     * each; the row in focus fills with the same bright pill as the tab bar.
     */
    private View render(LinearLayout parent, SettingsRow def) {
        String label = ui.stringName(def.titleKey);
        Supplier<String> value = def.value;
        String toggle = def.toggle;
        FrameLayout row = new FrameLayout(activity);
        ui.focus(row);
        TextView name = ui.line(label, 18, Color.WHITE, "sans-serif-medium");
        row.addView(name, ui.pos(320, ui.rowHeight(24), 24, 16));
        TextView detail = null;
        if (value != null) {
            String text = value.get();
            detail =
                    ui.line(
                            text + (text.isEmpty() ? ui.chevron() : "   " + ui.chevron()),
                            16,
                            Theme.detail(false, host.light()),
                            "sans-serif");
            detail.setGravity(Gravity.END);
            row.addView(detail, ui.pos(240, ui.rowHeight(24), 312, 16));
        }
        final Switch toggleView = toggle != null ? new Switch(activity, ui) : null;
        if (toggleView != null) row.addView(toggleView, ui.pos(44, 26, 524, 15));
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
                    }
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
                        if (at == 0) {
                            if (!host.topBarHidden()) host.settingsTab().requestFocus();
                        } else parent.getChildAt(at - 1).requestFocus();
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
