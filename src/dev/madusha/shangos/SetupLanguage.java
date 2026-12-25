package dev.madusha.shangos;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;

/**
 * The first first-run step: every language under its own name so it can be found whatever the TV
 * is set to. The rows are live options; picking a different language rebuilds the Activity and
 * reopens the guide at Welcome.
 */
final class SetupLanguage {
    interface Host {
        void languageNext();

        void languageChosen(LocaleChoice choice);
    }

    private SetupLanguage() {}

    static void rows(
            Activity activity,
            Ui ui,
            Prefs prefs,
            LinearLayout list,
            ArrayList<View> rows,
            Host host) {
        LocaleChoice[] choices = LocaleChoice.supported(Flavor.DEBUG);
        int chosen = LocaleChoice.indexOf(prefs.language(), Flavor.DEBUG);
        final int cols = 3, gap = 7, cellH = 48;
        final float cellW = (560 - gap * (cols - 1)) / (float) cols;
        LinearLayout line = null;
        View selected = null;
        for (int i = 0; i < choices.length; i++) {
            final LocaleChoice choice = choices[i];
            if (i % cols == 0) {
                line = new LinearLayout(activity);
                line.setClipChildren(false);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.px(cellH));
                if (i > 0) lp.topMargin = ui.px(gap);
                list.addView(line, lp);
            }
            String own = choice.nativeName();
            String label = own != null ? own : ui.stringName(choice.labelKey());
            FrameLayout cell = new FrameLayout(activity);
            ui.focus(cell);
            cell.setContentDescription(label);
            TextView name = ui.text(label, Metrics.BODY, Theme.WHITE, "sans-serif-medium");
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER);
            cell.addView(name, ui.pos(cellW - 16, cellH, 8, 0));
            final boolean on = i == chosen;
            Runnable paint =
                    () -> {
                        GradientDrawable bg = ui.shape(Theme.PANEL_ROW, Metrics.CONTROL);
                        bg.setStroke(
                                ui.px(cell.hasFocus() ? 2.2f : on ? 1.6f : 1f),
                                cell.hasFocus()
                                        ? Theme.WHITE
                                        : on ? Theme.white(0xDD) : Theme.white(0x33));
                        cell.setBackground(bg);
                    };
            paint.run();
            cell.setOnFocusChangeListener((v, f) -> paint.run());
            cell.setOnClickListener(
                    v -> {
                        if (on) host.languageNext();
                        else host.languageChosen(choice);
                    });
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(ui.px(cellW), ui.px(cellH));
            if (i % cols > 0) lp.setMarginStart(ui.px(gap));
            line.addView(cell, lp);
            if (on) selected = cell;
        }
        if (selected != null) rows.add(selected);
    }
}
