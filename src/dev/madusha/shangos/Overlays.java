package dev.madusha.shangos;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Dialogs drawn over Home: menus, notices and full-screen panels. One is open at a time; while it
 * is, the page and tabs behind it take no focus, and closing it returns focus to where it was.
 */
final class Overlays {
    /** What the overlays need from the launcher around them. */
    interface Host {
        FrameLayout root();

        ViewGroup content();

        ViewGroup nav();

        ViewGroup capsule();

        boolean motion();

        /** The sound of choosing something / of moving to row {@code index}. */
        void click();

        void step(int index);

        View currentFocus();

        /** Focus a safe page target when a closed overlay's return view is hidden or gone. */
        void fallbackFocus();
    }

    /** A choice row (menus, pickers, buttons): its height and the gap under it, in design units. */
    static final float CHOICE_H = 42, CHOICE_GAP = 4, CHOICE_STRIDE = CHOICE_H + CHOICE_GAP;

    /** A value row (Settings, Privacy, Setup lists). */
    static final float VALUE_H = 44;

    static float valueGap() {
        return 2 + Metrics.space() / 4;
    }

    /** A pill button: width and height in design units. */
    static final float BUTTON_W = 150, BUTTON_H = 44;

    private final Host host;
    private final Ui ui;
    private FrameLayout overlay;
    private View returnTo, pendingReturn, closingRoot;
    private Runnable onCancel;
    private Runnable fallbackCancel;
    private View lastFocus;
    private ViewTreeObserver.OnGlobalFocusChangeListener focusWatcher;

    Overlays(Host host, Ui ui) {
        this.host = host;
        this.ui = ui;
    }

    boolean isOpen() {
        return overlay != null;
    }

    /** The currently open overlay root, or null; used to check an async callback's owner. */
    FrameLayout current() {
        return overlay;
    }

    /** True while {@code view} is still the open overlay (not closed or replaced by another). */
    boolean isCurrent(View view) {
        return view != null && overlay == view;
    }

    /**
     * While the first-run guide is on, a menu or dialog opened from it replaces the guide's screen.
     * With a {@code cancel} set, every overlay opened is over the guide's own flat backdrop (no Home
     * shows through) and, closed with Back, runs it (the guide shows its step again instead of
     * vanishing); null ends this.
     */
    void cancelFallback(Runnable cancel) {
        fallbackCancel = cancel;
    }

    /**
     * What to do if the overlay is closed with Back (not when it is closed by choosing something).
     */
    void onCancel(Runnable action) {
        onCancel = action;
    }

    /**
     * Closes the open overlay. {@code cancelled} means Back was pressed: the cancel action then
     * runs.
     */
    void close(boolean cancelled) {
        if (overlay == null) return;
        final FrameLayout o = overlay;
        overlay = null;
        if (focusWatcher != null) {
            ViewTreeObserver vto = o.getViewTreeObserver();
            if (vto.isAlive()) vto.removeOnGlobalFocusChangeListener(focusWatcher);
            focusWatcher = null;
        }
        Runnable cancel = onCancel;
        onCancel = null;
        trapFocus(false);
        // A fade's end action is skipped when the animation is cancelled, which left the picker
        // stuck over Home:
        // the closing overlay takes no focus, and is removed on a timer, not by the animation.
        o.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        o.animate().cancel();
        if (host.motion()) {
            o.animate().alpha(0).setDuration(180).start();
            host.root().postDelayed(() -> host.root().removeView(o), 200);
        } else host.root().removeView(o);
        closingRoot = o;
        final View r = returnTo;
        returnTo = null;
        if (r != null) pendingReturn = r;
        host.root().post(() -> restoreAfterClose(o, r));
        // Last, so that an action which opens the next overlay (a wizard's "previous step") finds
        // this one
        // fully closed and its focus trap released, instead of having that trap undone right after.
        if (cancelled && cancel != null) cancel.run();
    }

    /**
     * Restores focus after {@code closed} went away: only a return view that is still attached and
     * shown may take focus; otherwise, if no new overlay opened and the focused view is not safe
     * (for example a hidden top-bar button during Movie night), asks the host for a page fallback.
     */
    private void restoreAfterClose(View closed, View r) {
        if (r != null && pendingReturn != r) return;
        if (r != null) pendingReturn = null;
        boolean restored = false;
        if (r != null && OverlayFocus.canRestore(r.isAttachedToWindow(), r.isShown())) {
            r.requestFocus();
            restored = r.hasFocus();
        }
        boolean overlayOpen = overlay != null;
        boolean focusedSafe = overlayOpen;
        if (!overlayOpen) {
            View focused = host.currentFocus();
            focusedSafe =
                    focused != null
                            && focused.isAttachedToWindow()
                            && focused.isShown()
                            && !insideAny(focused, closed);
        }
        if (OverlayFocus.needsFallback(overlayOpen, restored, focusedSafe)) host.fallbackFocus();
    }

    /** Runs {@code action} on the root view's next turn (used to focus a new overlay's content). */
    void post(Runnable action) {
        host.root().post(action);
    }

    /** True if {@code view} is inside the open overlay. */
    private boolean inside(View view) {
        return insideAny(view, overlay);
    }

    private static boolean insideAny(View view, View ancestor) {
        if (view == null || ancestor == null) return false;
        for (ViewParent p = view.getParent(); p != null; p = p.getParent())
            if (p == ancestor) return true;
        return view == ancestor;
    }

    private boolean returnable(View view) {
        return view != null
                && view.isAttachedToWindow()
                && view.isShown()
                && !insideAny(view, closingRoot);
    }

    /**
     * Gives focus back to the open overlay: after another screen (a system settings page) was shown
     * on top, no view holds focus any more and the first D-pad press would land somewhere
     * arbitrary. Returns to the row that had it.
     */
    void restoreFocus() {
        if (overlay == null) return;
        View now = host.currentFocus();
        if (now != null && inside(now)) return;
        View target =
                lastFocus != null && lastFocus.isAttachedToWindow() && inside(lastFocus)
                        ? lastFocus
                        : null;
        if (target == null) {
            ArrayList<View> focusable = overlay.getFocusables(View.FOCUS_DOWN);
            if (!focusable.isEmpty()) target = focusable.get(0);
        }
        if (target != null) target.requestFocus();
    }

    private void trapFocus(boolean on) {
        int mode = on ? ViewGroup.FOCUS_BLOCK_DESCENDANTS : ViewGroup.FOCUS_BEFORE_DESCENDANTS;
        // Accessibility focus is trapped too: TalkBack must not reach the page behind the dialog.
        int a11y =
                on
                        ? View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                        : View.IMPORTANT_FOR_ACCESSIBILITY_AUTO;
        for (ViewGroup group : new ViewGroup[] {host.content(), host.nav(), host.capsule()}) {
            group.setDescendantFocusability(mode);
            group.setImportantForAccessibility(a11y);
        }
    }

    /** Says a state change once (a page, a mode, an opened panel) through the launcher's root. */
    void announce(CharSequence text) {
        A11y.announce(host.root(), text);
    }

    /** Opens an empty overlay with the given scrim colour and returns it to fill. */
    FrameLayout open(int scrim) {
        // One overlay replacing another (About, then Privacy) keeps the original place to return
        // to. An overlay opened straight after a menu closes uses the menu's return target while
        // that focus restore is still posted, so Back still lands on the tile that opened it.
        View back;
        if (overlay != null) {
            back = returnTo;
        } else {
            View current = host.currentFocus();
            if (returnable(pendingReturn)) back = pendingReturn;
            else back = returnable(current) ? current : null;
        }
        if (back != null && back == pendingReturn) pendingReturn = null;
        returnTo = null;
        close(false);
        returnTo = back;
        onCancel = fallbackCancel;
        trapFocus(true);
        overlay = new FrameLayout(host.root().getContext());
        overlay.setBackgroundColor(fallbackCancel != null ? Theme.backdrop(ui.oled()) : scrim);
        overlay.setClipChildren(false);
        // The scrim covers the whole display; its contents sit in the centred base stage.
        overlay.setPadding(ui.baseLeftPx, ui.baseTopPx, ui.baseLeftPx, ui.baseTopPx);
        overlay.setTranslationZ(ui.px(120));
        host.root().addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        lastFocus = null;
        focusWatcher =
                (oldFocus, newFocus) -> {
                    if (newFocus != null && inside(newFocus)) lastFocus = newFocus;
                };
        overlay.getViewTreeObserver().addOnGlobalFocusChangeListener(focusWatcher);
        if (host.motion()) {
            overlay.setAlpha(0);
            overlay.animate()
                    .alpha(1)
                    .setDuration(220)
                    .setInterpolator(Motion.EASE)
                    .withLayer()
                    .start();
        }
        return overlay;
    }

    /**
     * The one way every row answers focus: it grows a little, with the same curve as the tiles. A
     * row has no shadow of its own (the white fill is what says "here"), so nothing pops in.
     */
    private void lift(View row, boolean focused) {
        row.animate().cancel();
        if (host.motion())
            row.animate()
                    .scaleX(focused ? 1.02f : 1)
                    .scaleY(focused ? 1.02f : 1)
                    .setDuration(300)
                    .setInterpolator(Motion.TILE)
                    .start();
        else {
            row.setScaleX(1);
            row.setScaleY(1);
        }
    }

    /** A focusable row for a dark panel. */
    TextView row(LinearLayout list, String label, boolean checked, Runnable action) {
        TextView row = ui.line(label, Metrics.BODY, Color.WHITE, "sans-serif-medium");
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(ui.px(18), 0, ui.px(18), 0);
        ui.focus(row);
        Runnable paint =
                () -> {
                    boolean f = row.hasFocus();
                    row.setBackground(f ? ui.shape(Theme.PANEL_FOCUS, Metrics.CONTROL) : null);
                    row.setTextColor(f ? Theme.PANEL_FOCUS_INK : Color.WHITE);
                    row.setText((checked ? "✓  " : "") + label);
                    row.setContentDescription(
                            checked ? ui.string(R.string.overlays_row_selected, label) : label);
                };
        paint.run();
        row.setOnFocusChangeListener(
                (v, f) -> {
                    paint.run();
                    lift(row, f);
                    if (f) host.step(list.indexOfChild(row));
                });
        row.setOnClickListener(
                v -> {
                    host.click();
                    action.run();
                });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.px(CHOICE_H));
        lp.bottomMargin = ui.px(CHOICE_GAP);
        list.addView(row, lp);
        return row;
    }

    /**
     * A pill button for the first-run guide and dialogs. The main one is brighter glass; the others
     * are faint. On focus either turns white with dark text and grows a little, like every row.
     */
    TextView button(LinearLayout row, String label, boolean main, Runnable action) {
        TextView button = ui.line(label, Metrics.BODY, Color.WHITE, "sans-serif-medium");
        button.setGravity(Gravity.CENTER);
        ui.focus(button);
        Runnable paint =
                () -> {
                    boolean f = button.hasFocus();
                    int fill = f ? Theme.PANEL_FOCUS : main ? Theme.BUTTON_MAIN : Theme.PANEL_ROW;
                    button.setBackground(ui.shape(fill, BUTTON_H / 2f));
                    button.setTextColor(f ? Theme.PANEL_FOCUS_INK : Theme.WHITE);
                    button.setContentDescription(label);
                };
        paint.run();
        button.setOnFocusChangeListener(
                (v, f) -> {
                    paint.run();
                    lift(button, f);
                });
        button.setOnClickListener(
                v -> {
                    host.click();
                    action.run();
                });
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(ui.px(BUTTON_W), ui.px(BUTTON_H));
        lp.setMarginEnd(ui.px(10));
        row.addView(button, lp);
        return button;
    }

    /**
     * A row with a name on the left and a live value on the right (permission states, switches).
     * The value is read again on every repaint: call {@link #repaint} after something outside
     * changed it.
     */
    /** Tag for a narrow list: the value sits under the name instead of beside it. */
    static final String STACKED = "stacked";

    View valueRow(
            LinearLayout list,
            String title,
            Supplier<String> value,
            Runnable action,
            Runnable onFocus) {
        FrameLayout row = new FrameLayout(list.getContext());
        ui.focus(row);
        TextView name = ui.line(title, Metrics.BODY, Color.WHITE, "sans-serif-medium");
        boolean stacked = STACKED.equals(list.getTag());
        row.addView(name, stacked ? ui.pos(300, 20, 14, 8) : ui.pos(240, 20, 18, 12));
        TextView detail = ui.line(value.get(), 14, Theme.detail(false, false), "sans-serif");
        detail.setGravity(stacked ? Gravity.START : Gravity.END);
        row.addView(detail, stacked ? ui.pos(300, 20, 14, 30) : ui.pos(210, 20, 268, 12));
        Runnable paint =
                () -> {
                    boolean focused = row.hasFocus();
                    row.setBackground(
                            ui.shape(
                                    focused ? Theme.PANEL_FOCUS : Theme.PANEL_ROW,
                                    Metrics.CONTROL));
                    name.setTextColor(focused ? Theme.PANEL_FOCUS_INK : Color.WHITE);
                    detail.setTextColor(Theme.detail(focused, false));
                    detail.setText(value.get());
                    row.setContentDescription(title + ", " + value.get());
                };
        row.setTag(paint);
        paint.run();
        row.setOnFocusChangeListener(
                (v, focused) -> {
                    paint.run();
                    lift(row, focused);
                    if (focused) {
                        if (onFocus != null) onFocus.run();
                        host.step(list.indexOfChild(row));
                    }
                });
        row.setOnClickListener(
                v -> {
                    host.click();
                    action.run();
                    paint.run();
                });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.px(stacked ? 56 : VALUE_H));
        lp.bottomMargin = ui.px(valueGap());
        list.addView(row, lp);
        A11y.decorateChildren(row); // one stop: title and value are in the description
        return row;
    }

    /** Re-reads the value shown by a {@link #valueRow}. */
    static void repaint(View row) {
        if (row != null && row.getTag() instanceof Runnable) ((Runnable) row.getTag()).run();
    }

    /** A dark glass panel centred on the overlay; a {@code height} of 0 fits its content. */
    FrameLayout panel(FrameLayout overlay, float width, float height) {
        FrameLayout panel = new FrameLayout(overlay.getContext());
        panel.setBackground(ui.darkGlass(panel, Metrics.CARD));
        panel.setElevation(ui.px(24));
        FrameLayout.LayoutParams lp =
                new FrameLayout.LayoutParams(
                        ui.px(width),
                        height > 0 ? ui.px(height) : ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.CENTER;
        overlay.addView(panel, lp);
        return panel;
    }

    /** A centred glass menu. {@code pick} receives the chosen index. */
    void menu(String title, String[] items, int checked, IntConsumer pick) {
        FrameLayout o = open(Theme.SCRIM);
        int rows = Math.min(items.length, 7);
        float h = 74 + rows * CHOICE_STRIDE + 18;
        FrameLayout panel = panel(o, 400, h);
        announce(title);
        TextView heading = ui.line(title, 20, Color.WHITE, "sans-serif-medium");
        heading.setAccessibilityHeading(true);
        panel.addView(heading, ui.pos(352, Metrics.rowHeight(28), 24, 24));
        ScrollView sv = new ScrollView(o.getContext());
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        sv.setPadding(ui.px(10), 0, ui.px(10), 0);
        LinearLayout list = new LinearLayout(o.getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(ui.px(4), ui.px(4), ui.px(4), ui.px(10));
        list.setClipToPadding(false);
        list.setClipChildren(false);
        sv.addView(list);
        panel.addView(sv, ui.pos(400, h - 66, 0, 62));
        View first = null;
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            View r =
                    row(
                            list,
                            items[i],
                            i == checked,
                            () -> {
                                close(false);
                                pick.accept(index);
                            });
            if (i == Math.max(0, checked) || first == null && i == 0) first = r;
        }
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
        final View focus = first;
        host.root()
                .post(
                        () -> {
                            if (focus != null) focus.requestFocus();
                        });
    }

    /** A message with a Done button; the panel is as tall as the message needs. */
    void notice(String title, String message) {
        notice(title, message, null);
    }

    /**
     * A message with a Done button. {@code onClose} (optional) runs after it closes, whether by
     * Done or Back, so a caller can bring its own screen back.
     */
    void notice(String title, String message, Runnable onClose) {
        FrameLayout o = open(Theme.SCRIM);
        FrameLayout panel = panel(o, 460, 0);
        announce(title);
        LinearLayout column = new LinearLayout(o.getContext());
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(ui.px(28), ui.px(26), ui.px(28), ui.px(18));
        panel.addView(column, new FrameLayout.LayoutParams(-1, -2));
        column.addView(ui.text(title, Metrics.TITLE, Color.WHITE, "sans-serif-medium"));
        TextView body = ui.text(message, Metrics.BODY, Theme.textWhite(0xD9), "sans-serif");
        body.setLineSpacing(ui.px(5), 1);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(-1, -2);
        bodyLp.topMargin = ui.px(12);
        bodyLp.bottomMargin = ui.px(22);
        column.addView(body, bodyLp);
        LinearLayout list = new LinearLayout(o.getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(ui.px(140), -2);
        listLp.gravity = Gravity.END;
        column.addView(list, listLp);
        TextView done = row(list, ui.string(R.string.common_done), false, () -> {
            close(false);
            if (onClose != null) onClose.run();
        });
        done.setGravity(Gravity.CENTER);
        if (onClose != null) onCancel(onClose);
        host.root().post(done::requestFocus);
    }
}
