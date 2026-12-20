package dev.madusha.shangos;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Content first's configured rail rows: builds the enabled {@link WatchRail} rows from {@link
 * HomeRows#railRows(String)}, keeps the one visible paged slot, and moves focus safely between the
 * rails and the app shelf. The target rail is made visible and focused before the previous rail is
 * hidden, so a failed focus request never drops focus or leaves compact/expanded state stale. Pure
 * row-paging arithmetic lives in {@link ContentRows}; the page answers through the narrow {@link
 * Host}.
 */
final class ContentRails implements WatchRail.Host {
    /** What the page around the rails does when focus or content changes. */
    interface Host {
        void railFocused(WatchRail rail, ContentItem item, int index);

        void railLoaded(WatchRail rail, List<ContentItem> items);

        void railFocusLost(WatchRail rail);

        /** Up from the first rail: true if the page focused something above (app shelf). */
        boolean railUp(float x);

        /** Down from the last rail: true if the page focused something below (all apps). */
        boolean railDown(int index);

        /** Focus successfully paged down to the next rail: the hero switches to compact. */
        void railPagedDown();

        /** Focus successfully paged up to another rail; {@code expand} on the top rail. */
        void railPagedUp(boolean expand);

        void railDisplayChanged();

        void open(ContentItem item, View origin);
    }

    private final Ui ui;
    private final Feedback feedback;
    private final Host host;
    private final ArrayList<WatchRail> rails = new ArrayList<>();
    private WatchRail activeRail, displayRail;

    ContentRails(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            boolean light,
            NowPlayingSession session,
            FrameLayout page,
            String savedRows,
            float cardsLabelY,
            Host host) {
        this.ui = ui;
        this.feedback = feedback;
        this.host = host;
        boolean hasRecent = HomeRows.hasRecent(savedRows);
        for (String row : HomeRows.railRows(savedRows)) {
            boolean cont = HomeRows.CONTINUE.equals(row);
            WatchRail rail =
                    new WatchRail(
                            activity,
                            ui,
                            prefs,
                            repo,
                            feedback,
                            light,
                            session,
                            row,
                            cont && !hasRecent,
                            this);
            rails.add(rail);
            View view = rail.view();
            view.setVisibility(View.GONE);
            page.addView(view, ui.pos(960, ContentLayout.railH(), 0, cardsLabelY));
        }
    }

    List<WatchRail> all() {
        return rails;
    }

    WatchRail continueRail() {
        for (WatchRail rail : rails) if (rail.isContinueRow()) return rail;
        return null;
    }

    boolean hasContinue() {
        return continueRail() != null;
    }

    boolean continueLoaded() {
        WatchRail cont = continueRail();
        return cont == null || cont.loadDone();
    }

    void loadAll() {
        for (WatchRail rail : rails) rail.load();
    }

    void syncAllNowPlaying() {
        for (WatchRail rail : rails) rail.syncNowPlaying();
    }

    void updateProgress(float progress) {
        if (displayRail != null) displayRail.updateNowPlayingProgress(progress);
    }

    boolean displayedHasNowPlaying() {
        return displayRail != null && displayRail.nowPlayingItem() != null;
    }

    void moveTo(float cardsLabelY) {
        for (WatchRail rail : rails) {
            View view = rail.view();
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) view.getLayoutParams();
            lp.topMargin = ui.px(cardsLabelY);
            view.setLayoutParams(lp);
        }
    }

    /** Focuses the first featured rail card (when one exists) into the visible slot. */
    boolean focusFeatured() {
        WatchRail featured = null;
        for (WatchRail rail : rails) {
            ContentItem first = rail.first();
            if (first != null && first.featured()) {
                featured = rail;
                break;
            }
        }
        return featured != null && focusRail(featured, 0, 0, false, 0, false);
    }

    /** Down from the app shelf: focuses the active/first non-empty rail nearest {@code x}. */
    boolean focusFromShelf(float x) {
        int active = activeRail == null ? -1 : rails.indexOf(activeRail);
        int pick = ContentRows.activeOrFirst(active, cards());
        if (pick < 0) return false;
        return focusRail(rails.get(pick), 0, x, true, 1, true);
    }

    /** Shows the active or first non-empty rail, falling back to the Continue empty sentence. */
    void updateDisplay(boolean animate, int direction) {
        if (activeRail != null && activeRail.count() == 0) activeRail = null;
        int active = activeRail == null ? -1 : rails.indexOf(activeRail);
        int pick = ContentRows.activeOrFirst(active, cards());
        WatchRail target = pick >= 0 ? rails.get(pick) : firstEmptyStateRail();
        showRail(target, direction, animate);
    }

    private WatchRail firstEmptyStateRail() {
        for (WatchRail rail : rails) if (rail.showsEmpty()) return rail;
        return null;
    }

    private boolean[] cards() {
        boolean[] out = new boolean[rails.size()];
        for (int i = 0; i < rails.size(); i++) out[i] = rails.get(i).count() > 0;
        return out;
    }

    // ---- WatchRail.Host ----

    @Override
    public void focused(WatchRail row, ContentItem item, int index) {
        activeRail = row;
        host.railFocused(row, item, index);
    }

    @Override
    public void open(ContentItem item, View origin) {
        host.open(item, origin);
    }

    @Override
    public boolean up(WatchRail row, float x) {
        int at = rails.indexOf(row);
        int previous = ContentRows.previousWithCards(at, cards());
        if (previous >= 0) {
            boolean focused = focusRail(rails.get(previous), 0, x, true, -1, true);
            if (focused) host.railPagedUp(ContentRows.railUpExpands(previous));
            return focused;
        }
        return host.railUp(x);
    }

    @Override
    public boolean down(WatchRail row, int index) {
        int at = rails.indexOf(row);
        int next = ContentRows.nextWithCards(at, cards());
        if (next >= 0) {
            boolean focused = focusRail(rails.get(next), index, 0, false, 1, true);
            if (focused) host.railPagedDown();
            return focused;
        }
        return host.railDown(index);
    }

    @Override
    public void loaded(WatchRail row, List<ContentItem> items) {
        host.railLoaded(row, items);
        updateDisplay(false, 0);
    }

    @Override
    public boolean displayed(WatchRail row) {
        return row != null && row == displayRail;
    }

    @Override
    public void focusLost(WatchRail row) {
        if (activeRail == row) activeRail = null;
        updateDisplay(false, 0);
        host.railFocusLost(row);
    }

    // ---- visibility and focus transfer ----

    /**
     * Makes {@code target} visible and focuses card {@code index} (or nearest to {@code x}) before
     * hiding the old rail; only a successful focus commits the switch. A failure restores the old
     * visible rail and leaves focus/state untouched for the caller's fallback.
     */
    private boolean focusRail(
            WatchRail target, int index, float x, boolean nearest, int direction, boolean animate) {
        if (target == null) return false;
        boolean wasDisplayed = target == displayRail;
        if (!wasDisplayed) prepareVisible(target);
        boolean focused = nearest ? target.focusNearest(x) : target.focus(index);
        if (!focused) {
            if (!wasDisplayed) hideRail(target, null);
            return false;
        }
        if (!wasDisplayed) commitDisplay(displayRail, target, direction, animate);
        return true;
    }

    private void commitDisplay(WatchRail old, WatchRail target, int direction, boolean animate) {
        displayRail = target;
        hideRail(old, target);
        if (target != null) {
            prepareVisible(target);
            if (animate && feedback.motion()) {
                View view = target.view();
                view.setAlpha(0f);
                view.setTranslationY(ui.px(direction < 0 ? -12 : 12));
                view.animate()
                        .alpha(1f)
                        .translationY(0)
                        .setDuration(220)
                        .setInterpolator(Motion.EASE)
                        .start();
            }
        }
        host.railDisplayChanged();
    }

    /** Changes the visible row without moving focus (initial load, empty-row fallback). */
    private void showRail(WatchRail target, int direction, boolean animate) {
        if (target == displayRail) {
            if (target != null && target.view().getVisibility() != View.VISIBLE)
                target.view().setVisibility(View.VISIBLE);
            return;
        }
        WatchRail old = displayRail;
        displayRail = target;
        hideRail(old, target);
        if (target != null) {
            prepareVisible(target);
            if (animate && feedback.motion()) {
                View view = target.view();
                view.setAlpha(0f);
                view.setTranslationY(ui.px(direction < 0 ? -12 : 12));
                view.animate()
                        .alpha(1f)
                        .translationY(0)
                        .setDuration(220)
                        .setInterpolator(Motion.EASE)
                        .start();
            }
        }
        host.railDisplayChanged();
    }

    private void prepareVisible(WatchRail rail) {
        View view = rail.view();
        view.animate().cancel();
        view.setVisibility(View.VISIBLE);
        view.setAlpha(1f);
        view.setTranslationY(0);
    }

    private void hideRail(WatchRail rail, WatchRail except) {
        if (rail == null || rail == except) return;
        View view = rail.view();
        view.animate().cancel();
        view.setVisibility(View.GONE);
        view.setAlpha(1f);
        view.setTranslationY(0);
    }
}
