package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Rect;
import android.widget.ScrollView;

/**
 * A scroll view that does not scroll by itself when a child takes focus. Android jumps to the
 * focused child at once, which would undo {@link Glide}; here the page decides how far to move.
 */
final class CalmScroll extends ScrollView {
    CalmScroll(Context context) {
        super(context);
    }

    @Override
    protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
        return 0;
    }
}
