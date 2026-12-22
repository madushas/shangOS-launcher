package dev.madusha.shangos;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

/** A settings switch: a pill track and a round knob that slides to show on or off. */
final class Switch extends FrameLayout {
    private final Ui ui;
    private final View track, knob;

    Switch(Context context, Ui ui) {
        super(context);
        this.ui = ui;
        setFocusable(false);
        setClickable(false);
        setClipChildren(false);
        track = new View(context);
        addView(track, new LayoutParams(-1, -1));
        knob = new View(context);
        LayoutParams kp = new LayoutParams(ui.px(22), ui.px(22), Gravity.CENTER_VERTICAL);
        kp.setMarginStart(ui.px(2));
        addView(knob, kp);
        knob.setBackground(ui.shape(Theme.KNOB, 11));
        knob.setElevation(ui.px(1.5f));
    }

    /**
     * Draws the switch for its state. A switch on a focused row is off-coloured for the white fill;
     * else it follows the wallpaper ({@code pale}) like the row's ink.
     */
    void paint(boolean on, boolean focused, boolean pale, boolean motion) {
        track.setBackground(
                ui.shape(on ? Theme.ON : focused ? Theme.offOnFocus() : Theme.ink(pale, 0x33), 13));
        float x = on ? ui.px(18) : 0;
        if (ui.rtl()) x = -x; // the knob rests at the start (right in RTL)
        knob.animate().cancel();
        if (motion)
            knob.animate().translationX(x).setDuration(200).setInterpolator(Motion.EASE).start();
        else knob.setTranslationX(x);
    }
}
