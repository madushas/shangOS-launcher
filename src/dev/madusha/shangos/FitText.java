package dev.madusha.shangos;

import android.content.Context;
import android.text.Layout;
import android.view.View;
import android.widget.TextView;

/**
 * A TextView that is never shorter than its text. Boxes here are sized in design units, so large
 * text could be cut in half; this grows the box downwards to whole lines (two at most).
 */
final class FitText extends TextView {
    FitText(Context context) {
        super(context);
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        super.onMeasure(widthSpec, heightSpec);
        Layout layout = getLayout();
        int given = View.MeasureSpec.getSize(heightSpec);
        if (View.MeasureSpec.getMode(heightSpec) != View.MeasureSpec.EXACTLY
                || given <= 0
                || layout == null
                || layout.getLineCount() == 0) return;
        int limit = getMaxLines() > 0 ? Math.min(2, getMaxLines()) : 2;
        int lines = Math.min(layout.getLineCount(), limit);
        int needed =
                layout.getLineBottom(lines - 1) + getCompoundPaddingTop() + getCompoundPaddingBottom();
        if (needed > given) setMeasuredDimension(getMeasuredWidth(), needed);
    }
}
