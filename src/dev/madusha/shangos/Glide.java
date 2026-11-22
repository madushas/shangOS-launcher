package dev.madusha.shangos;

import android.view.Choreographer;
import android.widget.ScrollView;

/**
 * Scrolls a {@link ScrollView} towards a target by chasing it: each frame closes a share of the
 * remaining distance, so a new target (a held key) changes the course without a jump or a restart,
 * unlike {@code smoothScrollTo}, which starts a fresh fixed-length move every call. One frame
 * callback, no allocation per frame; it stops by itself.
 */
final class Glide {
    /** About how long the chase takes to close two thirds of the distance. */
    static final float TAU_MS = 85;

    private final ScrollView scroller;
    private final Choreographer.FrameCallback frame = this::onFrame;
    private float position, target;
    private long last;
    private boolean running;

    Glide(ScrollView scroller) {
        this.scroller = scroller;
    }

    /** The position after {@code dtMs} of chasing {@code target}; the target itself once within half a pixel. */
    static float step(float current, float target, float dtMs) {
        float next = current + (target - current) * (1 - (float) Math.exp(-dtMs / TAU_MS));
        return Math.abs(target - next) < .5f ? target : next;
    }

    /** Glides to {@code y} (pixels from the top). */
    void to(int y) {
        target = Math.max(0, y);
        if (running) return;
        position = scroller.getScrollY();
        last = 0;
        running = true;
        Choreographer.getInstance().postFrameCallback(frame);
    }

    /** Glides until {@code top} to {@code bottom} (pixels in the content) is in view. */
    void reveal(int top, int bottom) {
        float from = running ? target : scroller.getScrollY();
        int height = scroller.getHeight();
        if (top < from) to(top);
        else if (bottom > from + height) to(bottom - height);
    }

    /** Stops where it is. */
    void stop() {
        running = false;
        Choreographer.getInstance().removeFrameCallback(frame);
    }

    private void onFrame(long nanos) {
        if (!running) return;
        float dt = last == 0 ? 16.7f : Math.min(50, (nanos - last) / 1_000_000f);
        last = nanos;
        position = step(position, target, dt);
        int y = Math.round(position);
        scroller.scrollTo(0, y);
        if (position == target || scroller.getScrollY() != y) { // arrived, or at the end
            running = false;
            return;
        }
        Choreographer.getInstance().postFrameCallback(frame);
    }
}
