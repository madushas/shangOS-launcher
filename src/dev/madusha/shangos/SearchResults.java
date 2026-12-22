package dev.madusha.shangos;

// Android imports first, then Java, like the rest of the launcher.
import android.app.Activity;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The unified search results: grouped sections (Apps, Programmes, Settings and actions) of
 * focusable rows, recycled through {@link TileSlots} exactly like the tile grid recycles tiles, so
 * a query matching every app still keeps only the rows on screen (plus a focus lead) alive. Rows
 * are bound from the scroll callback before the frame that shows them is drawn; a scroll inside
 * already-bound rows costs nothing.
 *
 * <p>Down from a row moves to the next result (section titles are skipped), Up from the first row
 * asks the panel for its field, OK opens the hit through the {@link Host}, and Menu opens an app's
 * menu. Apps show their tile picture; programmes show their app's; Settings and actions show a
 * glyph. The rows are one overlay's private list, not a general widget.
 */
final class SearchResults {
    /** What a row asks the panel: open a hit, open an app's menu, or go back up to the field. */
    interface Host {
        void open(SearchIndex.Hit hit, View origin);

        void menu(SearchIndex.Hit hit);

        void above();
    }

    /** Height of one row (a result or a section title), in design units. */
    static final float ROW_H = 56;

    private final Ui ui;
    private final AppRepo repo;
    private final Feedback feedback;
    private final Host host;
    private final ScrollView scroll;
    private final FrameLayout content;
    private final int rowH, viewportH;

    private final ArrayList<Entry> entries = new ArrayList<>();
    private final ArrayList<Row> pool = new ArrayList<>();
    private TileSlots slots = new TileSlots(0, 1, 1, 1);
    private int[] slotRow = new int[0];
    private int focusRow = -1, shownFirst = -1, shownLast = -1, lastCount = -1;

    SearchResults(
            Activity activity,
            Ui ui,
            AppRepo repo,
            Feedback feedback,
            Host host,
            FrameLayout parent,
            float x,
            float y,
            float width,
            float height) {
        this.ui = ui;
        this.repo = repo;
        this.feedback = feedback;
        this.host = host;
        rowH = ui.px(ROW_H);
        viewportH = ui.px(height);
        scroll = new CalmScroll(activity);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = new FrameLayout(activity);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        scroll.setOnScrollChangeListener((v, sx, sy, oldX, oldY) -> sync());
        parent.addView(scroll, ui.pos(width, height, x, y));
    }

    /** Shows {@code groups}, rebuilding the row pool if it is too small. */
    void update(List<SearchIndex.Group> groups) {
        for (Row row : pool) if (row.hasFocus()) row.clearFocus();
        gather(groups);
        announceCount();
        int keep = TileSlots.reusablePool(entries.size(), 1, rowH, viewportH, pool.size());
        if (keep == 0) {
            build();
            return;
        }
        slots = new TileSlots(entries.size(), 1, rowH, viewportH, keep);
        content.setLayoutParams(new ScrollView.LayoutParams(-1, slots.contentHeight()));
        focusRow = -1;
        shownFirst = shownLast = -1;
        for (int s = 0; s < slotRow.length; s++) slotRow[s] = -1;
        for (Row row : pool) row.setVisibility(View.GONE);
        sync();
    }

    /** Puts the list back at its top (a new query), binding the rows that show there. */
    void scrollToTop() {
        scroll.scrollTo(0, 0);
        shownFirst = shownLast = -1;
        sync();
    }

    /** Focuses the first result; false when there is none. */
    boolean focusFirst() {
        for (int i = 0; i < entries.size(); i++) if (!entries.get(i).header()) return focusIndex(i);
        return false;
    }

    /** The key of the hit whose row has focus, or null. */
    String focusedKey() {
        for (Row row : pool)
            if (row.hasFocus() && row.entry != null && row.entry.hit != null)
                return row.entry.hit.key;
        return null;
    }

    /** Focuses the hit with {@code key} if it is still shown; false when it is gone. */
    boolean focusKey(String key) {
        if (key == null) return false;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if (!entry.header() && key.equals(entry.hit.key)) return focusIndex(i);
        }
        return false;
    }

    /**
     * Says how many hits there are, once per change (not once per keystroke that keeps the same
     * count). The list itself is never a live region, so it cannot talk over the user's typing.
     */
    private void announceCount() {
        int hits = 0;
        for (Entry entry : entries) if (!entry.header()) hits++;
        if (hits == lastCount) return;
        lastCount = hits;
        A11y.announce(
                content, ui.plural(R.plurals.search_result_count, hits, hits));
    }

    private void gather(List<SearchIndex.Group> groups) {
        entries.clear();
        if (groups == null) return;
        for (SearchIndex.Group group : groups) {
            if (group == null || group.hits.isEmpty()) continue;
            entries.add(Entry.header(ui.stringName(SearchState.groupTitleKey(group.id))));
            for (SearchIndex.Hit hit : group.hits) entries.add(Entry.hit(hit));
        }
    }

    private void build() {
        content.removeAllViews();
        pool.clear();
        slots = new TileSlots(entries.size(), 1, rowH, viewportH);
        slotRow = new int[slots.pool];
        for (int s = 0; s < slots.pool; s++) {
            slotRow[s] = -1;
            Row row = new Row(content.getContext());
            row.setVisibility(View.GONE);
            content.addView(row, new FrameLayout.LayoutParams(-1, rowH));
            pool.add(row);
        }
        content.setLayoutParams(new ScrollView.LayoutParams(-1, slots.contentHeight()));
        focusRow = -1;
        shownFirst = shownLast = -1;
        sync();
    }

    // ---- which rows have views ----

    /**
     * Binds the rows that show now; called on every scroll and does nothing while they are the
     * same.
     */
    private void sync() {
        if (slots.rows == 0) return;
        int y = scroll.getScrollY();
        int first = slots.first(y), last = slots.last(y);
        if (first == shownFirst && last == shownLast) return;
        shownFirst = first;
        shownLast = last;
        for (int r = first; r <= last; r++) bindRow(r, false);
    }

    /**
     * Gives row {@code r} its slot's row view. {@code wanted}: focus is going to this row, so it
     * may take the slot of the row focus is leaving; a scroll alone never does.
     */
    private void bindRow(int r, boolean wanted) {
        int s = slots.slot(r);
        if (slotRow[s] == r) return;
        if (!wanted && slotRow[s] == focusRow && focusRow >= 0) return;
        slotRow[s] = r;
        Row row = pool.get(s);
        int top = slots.rowTop(r);
        row.offsetTopAndBottom(top - row.getTop());
        ((FrameLayout.LayoutParams) row.getLayoutParams()).topMargin = top;
        row.setVisibility(View.VISIBLE);
        row.bind(entries.get(r), r);
    }

    private Row rowAt(int index) {
        if (index < 0 || index >= entries.size()) return null;
        int s = slots.slot(index);
        return slotRow[s] == index ? pool.get(s) : null;
    }

    /** Binds {@code index} (scrolling first if it is out of reach) and focuses it. */
    private boolean focusIndex(int index) {
        int y = scroll.getScrollY();
        int to = slots.runway(index, y);
        if (to != y) scroll.scrollTo(0, to);
        bindRow(index, true);
        Row row = rowAt(index);
        return row != null && row.requestFocus();
    }

    private int nextSelectable(int from, int direction) {
        for (int i = from + direction; i >= 0 && i < entries.size(); i += direction)
            if (!entries.get(i).header()) return i;
        return -1;
    }

    private void move(int index, int direction) {
        int next = nextSelectable(index, direction);
        if (next < 0) {
            if (direction < 0) host.above();
            return;
        }
        focusIndex(next);
    }

    /** Scrolls just enough that row {@code index} sits clear of the window's edges. */
    private void reveal(int index) {
        int margin = ui.px(8);
        int top = slots.rowTop(index), y = scroll.getScrollY();
        int max = Math.max(0, slots.contentHeight() - viewportH);
        int target = y;
        if (top - margin < y) target = top - margin;
        else if (top + rowH + margin > y + viewportH) target = top + rowH + margin - viewportH;
        target = Math.max(0, Math.min(max, target));
        if (target != y) scroll.scrollTo(0, target);
    }

    // ---- entries ----

    /** One line of the flat list: a section title, or a hit. */
    private static final class Entry {
        final String header;
        final SearchIndex.Hit hit;

        private Entry(String header, SearchIndex.Hit hit) {
            this.header = header;
            this.hit = hit;
        }

        static Entry header(String text) {
            return new Entry(text, null);
        }

        static Entry hit(SearchIndex.Hit hit) {
            return new Entry(null, hit);
        }

        boolean header() {
            return header != null;
        }
    }

    // ---- one recycled row ----

    private final class Row extends FrameLayout {
        private final FrameLayout icon;
        private final AppArt art;
        private final Glyph glyph;
        private final TextView label, detail;
        private Entry entry;
        private int index = -1;

        Row(android.content.Context context) {
            super(context);
            setClipChildren(false);
            icon = new FrameLayout(context);
            addView(icon, ui.pos(40, 40, 16, 8));
            art = new AppArt(context, ui, repo, 10);
            icon.addView(art, new FrameLayout.LayoutParams(-1, -1));
            glyph = new Glyph(context);
            icon.addView(glyph, new FrameLayout.LayoutParams(ui.px(24), ui.px(24), Gravity.CENTER));
            label = ui.text("", 17, Theme.WHITE, "sans-serif-medium");
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            // One row is 56 high: size each line to its real text and stack the second under it.
            float labelH = Math.max(22, ui.textUnits(17) + 2);
            float detailH = Math.max(18, ui.textUnits(13) + 2);
            addView(label, ui.pos(-1, labelH, 68, 7));
            detail = ui.line("", 13, Theme.textWhite(0xB3), "sans-serif");
            detail.setSingleLine(true);
            detail.setEllipsize(TextUtils.TruncateAt.END);
            addView(detail, ui.pos(-1, detailH, 68, 7 + labelH));
            setOnFocusChangeListener((v, focused) -> {
                paint(focused);
                if (focused) {
                    focusRow = index;
                    reveal(index);
                } else if (focusRow == index) focusRow = -1;
            });
            setOnClickListener(v -> {
                if (entry != null && entry.hit != null) {
                    feedback.click();
                    host.open(entry.hit, this);
                }
            });
            setOnKeyListener((v, key, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (key == KeyEvent.KEYCODE_DPAD_UP) {
                    feedback.moved(0, -1);
                    move(index, -1);
                    return true;
                }
                if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                    feedback.moved(0, 1);
                    move(index, 1);
                    return true;
                }
                if (key == KeyEvent.KEYCODE_MENU) {
                    if (e.getRepeatCount() == 0
                            && entry != null
                            && entry.hit != null
                            && entry.hit.kind == SearchIndex.KIND_APP) host.menu(entry.hit);
                    return true;
                }
                return key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
            });
        }

        void bind(Entry next, int number) {
            entry = next;
            index = number;
            if (next.header()) {
                setFocusable(false);
                icon.setVisibility(GONE);
                label.setText(next.header);
                label.setTextColor(Theme.textWhite(0x99));
                ui.textSize(label, Metrics.CAPTION);
                label.setTranslationY(ui.px(10));
                detail.setVisibility(GONE);
                setBackground(null);
                label.setAccessibilityHeading(true);
                setContentDescription(next.header);
                A11y.decorateChildren(this);
                return;
            }
            ui.focus(this);
            SearchIndex.Hit hit = next.hit;
            icon.setVisibility(VISIBLE);
            ui.textSize(label, 17);
            label.setText(hit.label);
            label.setTranslationY(0);
            detail.setText(hit.detail);
            detail.setVisibility(hit.detail.isEmpty() ? GONE : VISIBLE);
            bindIcon(hit);
            paint(isFocused());
            setContentDescription(hit.detail.isEmpty() ? hit.label : hit.label + ", " + hit.detail);
            A11y.decorateChildren(this);
        }

        private void bindIcon(SearchIndex.Hit hit) {
            art.setVisibility(GONE);
            glyph.setVisibility(GONE);
            if (hit.kind == SearchIndex.KIND_APP || hit.kind == SearchIndex.KIND_PROGRAMME) {
                App app = hit.app != null ? hit.app : (hit.pkg == null ? null : repo.app(hit.pkg));
                if (app != null) {
                    art.rebind(app);
                    art.setVisibility(VISIBLE);
                    return;
                }
            }
            String kind;
            if (hit.kind == SearchIndex.KIND_PROGRAMME) kind = "play";
            else if (hit.kind == SearchIndex.KIND_ACTION)
                kind = "switch_profile".equals(hit.actionId) ? "switch" : "quick";
            else kind = "gear";
            glyph.kind(kind);
            glyph.setVisibility(VISIBLE);
        }

        private void paint(boolean focused) {
            setBackground(focused ? ui.shape(Theme.focusFill(false), Metrics.CONTROL) : null);
            label.setTextColor(focused ? Theme.focusInk(false) : Theme.WHITE);
            detail.setTextColor(focused ? Theme.detail(true, false) : Theme.detail(false, false));
            glyph.color(focused ? Theme.focusInk(false) : Theme.textWhite(0xCC));
        }
    }
}
