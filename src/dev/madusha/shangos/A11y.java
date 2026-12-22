package dev.madusha.shangos;

import android.view.View;

/**
 * The few accessibility rules the launcher follows, in one place: a control says what it does, a
 * picture that is only decoration is hidden, and a change worth hearing is announced once.
 *
 * <p>Labels always come from a string resource (or a value the screen already shows), never from a
 * resource id or a class name. Views are hidden with {@code IMPORTANT_FOR_ACCESSIBILITY_NO} rather
 * than by removing them, so TalkBack's focus order stays predictable and nothing is announced
 * twice (the tile owns its card's description, the card's children are decorative).
 */
final class A11y {
    private A11y() {}

    /** The control's spoken label. */
    static void label(View view, CharSequence text) {
        if (view != null) view.setContentDescription(text);
    }

    /** A picture, backdrop, separator or canvas that carries no information of its own. */
    static void decorative(View view) {
        if (view != null) view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** A container whose whole subtree is decoration (the parent already says everything). */
    static void hideSubtree(View view) {
        if (view != null)
            view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    /**
     * Hides every child (and its subtree): the parent is one labelled control and its text,
     * picture and switch are not separate stops.
     */
    static void decorateChildren(android.view.ViewGroup group) {
        if (group == null) return;
        for (int i = 0; i < group.getChildCount(); i++) hideSubtree(group.getChildAt(i));
    }

    /** A view that is only a drawing surface: not focusable by D-pad or by accessibility. */
    static void notFocusable(View view) {
        if (view == null) return;
        view.setFocusable(false);
        view.setFocusableInTouchMode(false);
        decorative(view);
    }

    /**
     * Says {@code text} once, through the view that owns the change. Callers announce a real state
     * change (page, mode, dialog title), never a value that merely ticks.
     */
    @SuppressWarnings("deprecation") // still the one-shot announcement API on the supported range
    static void announce(View view, CharSequence text) {
        if (view == null || text == null || text.length() == 0) return;
        view.announceForAccessibility(text);
    }
}
