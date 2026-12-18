package dev.madusha.shangos;

import android.view.View;
import java.util.List;

/** The first appearance of Home: the views rise into place one after another. */
final class Rise {
    private Rise() {}

    /** Starts the rise of {@code views} (40 ms apart) and the fade-in of {@code board}, if any. */
    static void play(Ui ui, List<View> views, View board) {
        for (int i = 0; i < views.size(); i++) {
            View v = views.get(i);
            v.setAlpha(0);
            v.setTranslationY(ui.px(14));
            v.animate()
                    .alpha(1)
                    .translationY(0)
                    .setStartDelay(i * 40L)
                    .setDuration(380)
                    .setInterpolator(Motion.EASE)
                    .withLayer()
                    .start();
        }
        if (board != null) {
            board.setAlpha(0);
            board.animate().alpha(1).setStartDelay(80).setDuration(420).start();
        }
    }
}
