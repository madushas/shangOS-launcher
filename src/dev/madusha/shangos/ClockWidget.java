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

import org.json.JSONObject;

/**
 * Clock: the time and date, and on a wide card today's weather (when a forecast is cached), the
 * sun's arc between sunrise and sunset, and the moon's phase. Ticks on the next minute while
 * visible. All of it is computed on the TV: no network of its own (the Weather widget owns the
 * fetch) and no permission.
 */
final class ClockWidget extends Widget {
    private final float PAD = Metrics.pad();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final boolean wide;
    private final TextView time, date, weather;
    private final Daylight daylight;
    private final Arc arc;
    private final MoonDisc moon;
    private final TextView sunrise, sunset, phase, lit;
    private String detail = "";
    private final Runnable tick =
            new Runnable() {
                public void run() {
                    if (!active) return;
                    update();
                    handler.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L + 50);
                }
            };

    ClockWidget(Context context, WidgetBoard.Host host, float width, float height) {
        super(context, host, width, height);
        wide = w >= 320;
        daylight = new Daylight(context, host.prefs());
        cardFocus(
                0,
                () -> host.hero("clock", ui.string(R.string.widget_title_clock), detail),
                null);
        float tb = textBox(Metrics.CAPTION);
        header(ui.string(R.string.widget_title_clock), PAD, 10, 160);
        if (wide) {
            time = text("", Metrics.DISPLAY, textInk(0xFF), "sans-serif");
            time.setLetterSpacing(-.02f);
            time.setFontFeatureSettings("tnum");
            time.setSingleLine(true);
            float timeH = textBox(Metrics.DISPLAY);
            addView(time, pos(178, timeH, PAD, 34));
            float dateY = 34 + timeH + 4;
            date = text("", Metrics.CAPTION, textInk(0xD9), "sans-serif-medium");
            date.setSingleLine(true);
            date.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(date, pos(178, tb, PAD, dateY));
            weather = text("", Metrics.CAPTION, textInk(0xB3), "sans-serif");
            weather.setSingleLine(true);
            weather.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(weather, pos(178, tb, PAD, dateY + tb + 2));

            float rightX = 202, rightW = w - PAD - rightX;
            arc = new Arc(context);
            addView(arc, pos(rightW, 46, rightX, 28));
            sunrise = text("", Metrics.CAPTION, textInk(0xB3), "sans-serif");
            addView(sunrise, pos(rightW / 2, tb, rightX, 71));
            sunset = text("", Metrics.CAPTION, textInk(0xB3), "sans-serif");
            sunset.setGravity(android.view.Gravity.END);
            addView(sunset, pos(rightW / 2, tb, rightX + rightW / 2, 71));
            moon = new MoonDisc(context);
            addView(moon, pos(28, 28, rightX, 96));
            phase = text("", Metrics.CAPTION, textInk(0xFF), "sans-serif-medium");
            phase.setSingleLine(true);
            phase.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(phase, pos(rightW - 34, tb, rightX + 34, 93));
            lit = text("", Metrics.CAPTION, textInk(0x99), "sans-serif");
            lit.setSingleLine(true);
            lit.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(lit, pos(rightW - 34, tb, rightX + 34, 93 + tb + 2));
        } else {
            time = text("", Metrics.DISPLAY, textInk(0xFF), "sans-serif");
            time.setLetterSpacing(-.02f);
            time.setFontFeatureSettings("tnum");
            time.setSingleLine(true);
            addView(time, pos(w - 2 * PAD, textBox(Metrics.DISPLAY), PAD, 12 + tb + 6));
            date = text("", Metrics.CAPTION, textInk(0xB3), "sans-serif");
            date.setSingleLine(true);
            date.setEllipsize(android.text.TextUtils.TruncateAt.END);
            addView(date, pos(w - 2 * PAD, tb, PAD, 12 + tb + 6 + textBox(Metrics.DISPLAY) + 4));
            weather = null;
            arc = null;
            moon = null;
            sunrise = null;
            sunset = null;
            phase = null;
            lit = null;
        }
        update();
    }

    @Override
    void setActive(boolean value) {
        boolean was = active;
        super.setActive(value);
        handler.removeCallbacks(tick);
        if (value) {
            update();
            handler.postDelayed(tick, 60_000L - System.currentTimeMillis() % 60_000L + 50);
        }
    }

    @Override
    void clear() {
        handler.removeCallbacks(tick);
    }

    @Override
    void refresh() {
        update();
    }

    private void update() {
        long now = System.currentTimeMillis();
        StringBuilder d = new StringBuilder();
        String clock = Formats.time(getContext(), now), day = Formats.date(now);
        time.setText(clock);
        date.setText(day);
        d.append(clock).append(" · ").append(day);
        if (wide) {
            String extra = weatherNow(host.prefs(), ui);
            weather.setText(extra);
            if (!extra.isEmpty()) d.append(" · ").append(extra);
            long[] sun = daylight.times(now);
            arc.set(sun[0], sun[1], now, daylight.isDay(now));
            String rise = Formats.time(getContext(), sun[0]), set = Formats.time(getContext(), sun[1]);
            sunrise.setText(rise);
            sunset.setText(set);
            double p = Moon.phase(now);
            moon.set(p);
            int percent = (int) Math.round(Moon.lit(p) * 100);
            String name = Moon.name(ui, p);
            phase.setText(name);
            lit.setText(ui.string(R.string.sunmoon_lit_percent, percent));
            d.append(" · ")
                    .append(ui.string(R.string.sunmoon_detail, rise, set, name, percent));
        }
        detail = d.toString();
        setContentDescription(ui.string(R.string.widget_title_clock) + ", " + detail);
        A11y.decorateChildren(this);
    }

    /** "4° Clear" from the cached forecast, or "" when there is none or the network is off. */
    static String weatherNow(Prefs prefs, Ui ui) {
        if (!Net.weatherEnabled(prefs)) return "";
        try {
            String raw = prefs.weatherJson();
            if (raw.isEmpty()) return "";
            JSONObject data = new JSONObject(raw);
            if (!data.has("current")) return "";
            JSONObject cur = data.getJSONObject("current");
            double temp = cur.getDouble("temperature_2m");
            int code = cur.optInt("weather_code");
            return Math.round(temp) + "° " + Glyph.weatherName(ui, code);
        } catch (Exception ignored) {
            return "";
        }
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
