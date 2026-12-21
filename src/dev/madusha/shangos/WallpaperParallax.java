package dev.madusha.shangos;

import android.os.SystemClock;
import android.view.View;

/**
 * The picture and the light shift a little as focus moves along the row ({@link Wallpaper#follow}).
 * Both are moved by RenderThread property animations, so nothing is redrawn on the UI thread; moves
 * that come quickly one after another jump the few pixels at once instead (a one-second slide of a
 * full-screen picture would repaint the whole screen every frame).
 */
final class WallpaperParallax {
    /** A move within this long of the one before is "rapid": no long full-screen animation. */
    static final long RAPID_MS = 450;

    private final Pace pace = new Pace(RAPID_MS);
    private final View picture, glowHolder;
    private final Ui ui;
    private final Wallpaper.Host host;

    WallpaperParallax(View picture, View glowHolder, Ui ui, Wallpaper.Host host) {
        this.picture = picture;
        this.glowHolder = glowHolder;
        this.ui = ui;
        this.host = host;
    }

    /** Focus is on tile {@code index} of a row with {@code columns}: the picture leans to it. */
    void follow(int index, int columns) {
        picture.animate().cancel();
        glowHolder.animate().cancel();
        float position = Metrics.rowPosition(index, columns);
        float arc = 1 - position * position;
        boolean rapid = pace.rapid(SystemClock.uptimeMillis());
        if (!host.motion() || host.dimmed()) rest();
        else if (!rapid) {
            picture.animate()
                    .translationX(-position * ui.px(11))
                    .translationY(ui.px(arc * 2.2f))
                    .setDuration(1000)
                    .setInterpolator(Motion.DRIFT)
                    .start();
            glowHolder
                    .animate()
                    .translationX(-position * ui.px(20))
                    .translationY(ui.px(arc * 3f))
                    .setDuration(1000)
                    .setInterpolator(Motion.DRIFT)
                    .start();
        } else {
            picture.setTranslationX(-position * ui.px(11));
            picture.setTranslationY(ui.px(arc * 2.2f));
            glowHolder.setTranslationX(-position * ui.px(20));
            glowHolder.setTranslationY(ui.px(arc * 3f));
        }
    }

    /** Back to the middle, at once. */
    void rest() {
        picture.animate().cancel();
        glowHolder.animate().cancel();
        picture.setTranslationX(0);
        picture.setTranslationY(0);
        glowHolder.setTranslationX(0);
        glowHolder.setTranslationY(0);
    }
}
