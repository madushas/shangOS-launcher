package dev.madusha.shangos;

import android.text.TextUtils;
import android.widget.TextView;

/** The Content first Home's row titles: bright, sentence case, with a soft shadow on a picture. */
final class ContentHeading {
    private ContentHeading() {}

    static TextView make(Ui ui, boolean light, String text) {
        TextView title =
                ui.line(text, Metrics.BODY, Theme.ink(light, 0xF2), "sans-serif-medium");
        title.setLetterSpacing(-.015f);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.getPaint().setFakeBoldText(true);
        ui.shadow(title, 6, light);
        return title;
    }
}
