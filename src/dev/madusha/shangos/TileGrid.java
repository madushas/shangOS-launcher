package dev.madusha.shangos;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import java.util.List;

/**
 * The tiles of an {@link AppGrid}, recycled. A grid of 150 apps is 30 rows tall but only the rows
 * on screen (and a few more for focus that runs ahead of a gliding scroll) have tiles: a ring of
 * {@link TileSlots#pool} rows in which row r lives in slot r mod pool. When a row scrolls into view
 * its slot's tiles are bound to its apps ({@link AppTile#bind}); the views, and with them real
 * Android focus, stay where they are. The arithmetic is {@link TileSlots}; this class moves views.
 *
 * <p>Rows are bound from the scroll callback, before the frame that shows them is drawn. Nothing
 * here allocates when no row changes, so a scroll that stays within its rows costs nothing; a
 * row that changes costs one {@code setText} per tile.
 */
final class TileGrid extends FrameLayout {
    private final Context context;
    private final Ui ui;
    private final AppRepo repo;
    private final AppTile.Host host;
    private final GridSpec spec;
    private final ScrollView scroll;
    private final Glide glide;

    /** Where the grid starts in the scroll content (the padding above it), and the window height. */
    private final int origin, viewportH;

    private final java.util.ArrayList<LinearLayout> slotRows = new java.util.ArrayList<>();
    private final java.util.ArrayList<AppTile> slotTiles = new java.util.ArrayList<>();
    private int[] slotRow = new int[0];
    private TileSlots slots = new TileSlots(0, 1, 1, 1);
    private List<GridItem> items = new java.util.ArrayList<>();
    private int focusRow = -1, shownFirst = -1, shownLast = -1;

    TileGrid(
            Context context,
            Ui ui,
            AppRepo repo,
            AppTile.Host host,
            GridSpec spec,
            ScrollView scroll,
            Glide glide,
            int origin,
            int viewportH) {
        super(context);
        this.context = context;
        this.ui = ui;
        this.repo = repo;
        this.host = host;
        this.spec = spec;
        this.scroll = scroll;
        this.glide = glide;
        this.origin = origin;
        this.viewportH = viewportH;
        setClipChildren(false);
        setClipToPadding(false);
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> sync());
    }

    /** Shows the first {@code count} of {@code list} (kept, and reordered in place by {@link #move}). */
    void show(List<GridItem> list, int count) {
        items = list;
        removeAllViews();
        slotRows.clear();
        slotTiles.clear();
        focusRow = -1;
        shownFirst = shownLast = -1;
        slots = new TileSlots(count, spec.columns, ui.px(spec.rowH()), viewportH);
        slotRow = new int[slots.pool];
        for (int s = 0; s < slots.pool; s++) {
            slotRow[s] = -1;
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            row.setGravity(Gravity.TOP);
            row.setVisibility(GONE);
            for (int c = 0; c < slots.columns; c++) {
                AppTile tile = new AppTile(context, ui, repo, host, spec);
                LinearLayout.LayoutParams tp =
                        new LinearLayout.LayoutParams(
                                ui.px(spec.tileW), ui.px(spec.tileH + 32));
                if (c > 0) tp.leftMargin = ui.px(spec.gap);
                row.addView(tile, tp);
                slotTiles.add(tile);
            }
            slotRows.add(row);
            addView(row, new FrameLayout.LayoutParams(-1, slots.rowH));
        }
        sync();
    }

    /**
     * Replaces the items in place, keeping the tile views alive; grows the pool with {@link #show}
     * only if the new count needs more rows than were built. Any tile holding focus is cleared
     * before rows are hidden and rebound so a tile never reports focus for a different item.
     * {@code resetScroll} puts the grid at its top first (a new search query).
     */
    void update(List<GridItem> list, int count, boolean resetScroll) {
        for (AppTile tile : slotTiles) if (tile.hasFocus()) tile.clearFocus();
        int keep =
                TileSlots.reusablePool(
                        count, spec.columns, ui.px(spec.rowH()), viewportH, slotRows.size());
        if (keep == 0) {
            if (resetScroll) {
                glide.stop();
                scroll.scrollTo(0, 0);
            }
            show(list, count);
            return;
        }
        items = list;
        slots = new TileSlots(count, spec.columns, ui.px(spec.rowH()), viewportH, keep);
        focusRow = -1;
        shownFirst = shownLast = -1;
        for (int s = 0; s < slotRow.length; s++) slotRow[s] = -1;
        for (LinearLayout row : slotRows) row.setVisibility(GONE);
        if (resetScroll) {
            glide.stop();
            scroll.scrollTo(0, 0);
        }
        sync();
    }

    int count() {
        return slots.count;
    }

    GridItem item(int index) {
        return items.get(index);
    }

    int indexOf(String key) {
        if (key == null) return -1;
        for (int i = 0; i < slots.count; i++) if (key.equals(items.get(i).key)) return i;
        return -1;
    }

    // ---- which rows have tiles ----

    private int relativeScroll() {
        return scroll.getScrollY() - origin;
    }

    /** Binds the rows that show now. Called on every scroll; does nothing while they are the same. */
    void sync() {
        if (slots.rows == 0) return;
        int y = relativeScroll();
        int first = slots.first(y), last = slots.last(y);
        if (first == shownFirst && last == shownLast) return;
        shownFirst = first;
        shownLast = last;
        for (int r = first; r <= last; r++) bindRow(r, false);
    }

    /** Focus is on row {@code row} (-1 for none): its tiles are not recycled while it has it. */
    void setFocusRow(int row) {
        focusRow = row;
    }

    /**
     * Gives row {@code r} its slot's tiles. {@code wanted}: focus is going to a tile of this row,
     * so it may take the slot of the row focus is leaving; a scroll alone never takes the slot of
     * the row that has focus (the row stays empty until the glide has caught up).
     */
    private void bindRow(int r, boolean wanted) {
        int s = slots.slot(r);
        if (slotRow[s] == r) return;
        if (!wanted && slotRow[s] == focusRow && focusRow >= 0) return;
        slotRow[s] = r;
        LinearLayout row = slotRows.get(s);
        int top = slots.rowTop(r);
        row.offsetTopAndBottom(top - row.getTop());
        ((FrameLayout.LayoutParams) row.getLayoutParams()).topMargin = top; // a layout pass agrees
        row.setVisibility(VISIBLE);
        for (int c = 0; c < slots.columns; c++) {
            AppTile tile = slotTiles.get(s * slots.columns + c);
            int index = r * slots.columns + c;
            if (index < slots.count) {
                tile.bind(items.get(index), index);
                tile.setVisibility(VISIBLE);
            } else {
                tile.setVisibility(GONE);
            }
        }
        // A row that was GONE has never been laid out, and a tile that gets focus in this very
        // event is asked its size (reveal) before the next layout pass: lay the row out now.
        int width = getWidth();
        if (width > 0) {
            row.measure(
                    MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(slots.rowH, MeasureSpec.EXACTLY));
            row.layout(0, top, width, top + slots.rowH);
        }
    }

    /** The tile for {@code index} if its row has tiles now, else null. */
    AppTile tileAt(int index) {
        if (index < 0 || index >= slots.count) return null;
        int r = slots.rowOf(index);
        int s = slots.slot(r);
        return slotRow[s] == r ? slotTiles.get(s * slots.columns + index % slots.columns) : null;
    }

    /**
     * The tile for {@code index}, with its row bound. A row farther than the focus lead from what
     * shows scrolls first, to within reach (the glide that follows covers the rest).
     */
    AppTile ensure(int index) {
        if (index < 0 || index >= slots.count) return null;
        int r = slots.rowOf(index);
        int y = relativeScroll();
        int to = slots.runway(r, y);
        if (to != y) {
            glide.stop();
            scroll.scrollTo(0, to + origin);
        }
        bindRow(r, true);
        return tileAt(index);
    }

    // ---- what the grid is asked ----

    /** The tiles on screen, in order, added to {@code out}. */
    void shown(List<View> out) {
        if (slots.rows == 0) return;
        int y = relativeScroll();
        for (int r = slots.first(y); r <= slots.last(y); r++)
            for (int c = 0; c < slots.columns; c++) {
                AppTile t = tileAt(r * slots.columns + c);
                if (t != null) out.add(t);
            }
    }

    /** The index of the tile that has focus, -1 if none. */
    int focusedIndex() {
        for (AppTile t : slotTiles) if (t.hasFocus()) return t.index;
        return -1;
    }

    /** Moves the item at {@code from} to {@code to}: only the tiles between them are bound again. */
    void move(int from, int to) {
        TileSlots.rotate(items, from, to);
        for (int i = Math.min(from, to); i <= Math.max(from, to); i++) {
            AppTile t = tileAt(i);
            if (t != null) t.bind(items.get(i), i);
        }
    }

    void stopMotion() {
        for (AppTile t : slotTiles) t.movement.stop();
    }

    void snapMotion() {
        for (AppTile t : slotTiles) t.movement.snap();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int rowW = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
        int rowH = MeasureSpec.makeMeasureSpec(slots.rowH, MeasureSpec.EXACTLY);
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).measure(rowW, rowH);
        setMeasuredDimension(width, slots.contentHeight());
    }
}
