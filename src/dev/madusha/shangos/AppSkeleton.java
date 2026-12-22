package dev.madusha.shangos;

import android.app.Activity;
import android.widget.LinearLayout;

/** Grey tiles that shimmer while the list of apps is read: one row of them. */
final class AppSkeleton {
    private AppSkeleton() {}

    static LinearLayout row(
            Activity activity, Ui ui, boolean light, boolean moving, GridSpec spec) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setContentDescription(ui.string(R.string.apps_loading_description));
        for (int i = 0; i < spec.columns; i++) {
            LinearLayout cell = new LinearLayout(activity);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.addView(
                    new Shimmer(activity, light, ui.px(spec.radius), moving),
                    new LinearLayout.LayoutParams(ui.px(spec.tileW), ui.px(spec.tileH)));
            LinearLayout.LayoutParams name = new LinearLayout.LayoutParams(ui.px(70), ui.px(8));
            name.topMargin = ui.px(16);
            name.setMarginStart(ui.px(31));
            cell.addView(new Shimmer(activity, light, ui.px(4), moving), name);
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(ui.px(spec.tileW), ui.px(spec.tileH + 32));
            if (i > 0) lp.setMarginStart(ui.px(spec.gap));
            row.addView(cell, lp);
        }
        return row;
    }
}
