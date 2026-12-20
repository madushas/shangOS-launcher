package dev.madusha.shangos;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

/**
 * Sun and Moon: where the sun is on its arc between today's sunrise and sunset (the city you chose
 * in Settings, else the time zone's), the two times, and the moon's phase with its lit part. All of
 * it is computed on the TV: no network, no permission.
 */
final class SunMoonWidget extends Widget {
    private static final long MINUTE = 60_000L;
    private static final int PAD = 18;

    private final Daylight daylight;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Arc arc;
    private final MoonDisc moon;
    private final TextView sunrise, sunset, phase, lit;
    private String detail = "";
    private final Runnable tick =
            new Runnable() {
                public void run() {
                    update();
                    handler.postDelayed(this, MINUTE);
                }
            };

    SunMoonWidget(Context context, WidgetBoard.Host host, float width) {
        super(context, host, width);
        cardFocus(0, () -> host.hero("sunmoon", "Sun and Moon", detail), null);
        daylight = new Daylight(context, host.prefs());
        header("Sun and Moon", PAD, 14, w - 2 * PAD);
        arc = new Arc(context);
        addView(arc, pos(w - 2 * PAD, 58, PAD, 36));
        sunrise = text("", Metrics.CAPTION, ink(0xB3), "sans-serif");
        addView(sunrise, pos((w - 2 * PAD) / 2, 16, PAD, 100));
        sunset = text("", Metrics.CAPTION, ink(0xB3), "sans-serif");
        sunset.setGravity(android.view.Gravity.RIGHT);
        addView(sunset, pos((w - 2 * PAD) / 2, 16, w / 2, 100));
        moon = new MoonDisc(context);
        addView(moon, pos(40, 40, PAD, 124));
        phase = text("", Metrics.BODY, ink(0xFF), "sans-serif-medium");
        addView(phase, pos(w - 2 * PAD - 52, 20, PAD + 52, 126));
        lit = text("", Metrics.CAPTION, ink(0x99), "sans-serif");
        addView(lit, pos(w - 2 * PAD - 52, 16, PAD + 52, 146));
        update();
    }

    @Override
    void setActive(boolean value) {
        if (value == active) return; // a second call must not stop the timer
        super.setActive(value);
        handler.removeCallbacks(tick);
        if (value) {
            update();
            handler.postDelayed(tick, MINUTE);
        }
    }

    @Override
    void refresh() {
        update();
    }

    private void update() {
        long now = System.currentTimeMillis();
        long[] sun = daylight.times(now);
        arc.set(sun[0], sun[1], now, daylight.isDay(now));
        String rise = Formats.time(getContext(), sun[0]), set = Formats.time(getContext(), sun[1]);
        sunrise.setText("Sunrise  " + rise);
        sunset.setText("Sunset  " + set);
        double p = Moon.phase(now);
        moon.set(p);
        int percent = (int) Math.round(Moon.lit(p) * 100);
        phase.setText(Moon.name(p));
        lit.setText(percent + "% lit");
        detail =
                "Sunrise "
                        + rise
                        + ", sunset "
                        + set
                        + ". "
                        + Moon.name(p)
                        + ", "
                        + percent
                        + "% lit.";
    }

    /**
     * The sun on a half-circle from sunrise (left) to sunset (right): the part of the day that has
     * passed is drawn in the sun's colour, the rest quiet.
     */
    private final class Arc extends View {
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint passed = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sun = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private final Path path = new Path();
        private float t = -1;
        private boolean day;

        Arc(Context context) {
            super(context);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(ui.px(2));
            line.setStrokeCap(Paint.Cap.ROUND);
            line.setColor(ink(0x33));
            passed.setStyle(Paint.Style.STROKE);
            passed.setStrokeWidth(ui.px(2));
            passed.setStrokeCap(Paint.Cap.ROUND);
            passed.setColor(Theme.SUN);
            sun.setStyle(Paint.Style.FILL);
        }

        void set(long rise, long set, long now, boolean isDay) {
            boolean changed = isDay != day;
            day = isDay;
            float next =
                    set > rise && now >= rise && now <= set
                            ? (now - rise) / (float) (set - rise)
                            : -1;
            if (next == t && !changed) return; // nothing moved: no redraw
            t = next;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), r = Math.min(w / 2 - ui.px(10), h - ui.px(6));
            float cx = w / 2, cy = h - ui.px(6);
            oval.set(cx - r, cy - r, cx + r, cy + r);
            path.reset();
            path.addArc(oval, 180, 180);
            c.drawPath(path, line);
            if (t > 0) {
                path.reset();
                path.addArc(oval, 180, 180 * t);
                c.drawPath(path, passed);
            }
            // Where the sun is now: on the arc while the day runs, on the horizon at night.
            float x = cx, y = cy;
            if (t >= 0) {
                double angle = Math.PI * (1 - t);
                x = cx + r * (float) Math.cos(angle);
                y = cy - r * (float) Math.sin(angle);
            }
            if (day) {
                sun.setColor(Theme.SUN & 0x00FFFFFF | Theme.black(0x38));
                c.drawCircle(x, y, ui.px(13), sun);
                sun.setColor(Theme.SUN);
            } else sun.setColor(ink(0x66));
            c.drawCircle(x, y, ui.px(day ? 7 : 4), sun);
        }
    }

    /**
     * The moon's disc: the lit part on one side, its edge the terminator. The lit shape is worked
     * out once per phase and size (a half disc, plus or minus an ellipse), so drawing allocates
     * nothing.
     */
    private static final class MoonDisc extends View {
        private final Paint lit = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private final Path half = new Path(), ellipse = new Path(), shape = new Path();
        private double phase;

        MoonDisc(Context context) {
            super(context);
            lit.setColor(Theme.MOON);
            dark.setColor(Theme.white(0x33));
        }

        void set(double p) {
            if (p == phase && !shape.isEmpty()) return;
            phase = p;
            build();
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            build();
        }

        private void build() {
            float w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2f, cx = w / 2, cy = h / 2;
            if (r <= 0) return;
            double k = Moon.lit(phase);
            boolean waxing = Moon.waxing(phase);
            float edge = (float) Math.abs(2 * k - 1) * r;
            oval.set(cx - r, cy - r, cx + r, cy + r);
            half.reset();
            half.addArc(oval, waxing ? -90 : 90, 180);
            half.close();
            ellipse.reset();
            ellipse.addOval(cx - edge, cy - r, cx + edge, cy + r, Path.Direction.CW);
            // Past half (gibbous) the ellipse adds lit area; before half (crescent) it takes it
            // away.
            shape.reset();
            shape.op(half, ellipse, k > .5 ? Path.Op.UNION : Path.Op.DIFFERENCE);
        }

        @Override
        protected void onDraw(Canvas c) {
            c.drawCircle(
                    getWidth() / 2f,
                    getHeight() / 2f,
                    Math.min(getWidth(), getHeight()) / 2f,
                    dark);
            c.drawPath(shape, lit);
        }
    }
}
