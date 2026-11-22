package dev.madusha.shangos;

import android.app.Activity;
import android.widget.LinearLayout;

/** Grey tiles that shimmer while the list of apps is read: one row of them. */
final class AppSkeleton {
    private AppSkeleton() {}

    static LinearLayout row(Activity activity, Ui ui, boolean light, boolean moving) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setContentDescription("Finding your apps");
        for (int i = 0; i < Metrics.columns; i++) {
            LinearLayout cell = new LinearLayout(activity);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.addView(
                    new Shimmer(activity, light, ui.px(Metrics.RADIUS), moving),
                    new LinearLayout.LayoutParams(ui.px(Metrics.tileW), ui.px(Metrics.tileH)));
            LinearLayout.LayoutParams name = new LinearLayout.LayoutParams(ui.px(70), ui.px(8));
            name.topMargin = ui.px(16);
            name.leftMargin = ui.px(31);
            cell.addView(new Shimmer(activity, light, ui.px(4), moving), name);
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(
                            ui.px(Metrics.tileW), ui.px(Metrics.tileH + 32));
            if (i > 0) lp.leftMargin = ui.px(Metrics.gap);
            row.addView(cell, lp);
        }
        return row;
    }
}
