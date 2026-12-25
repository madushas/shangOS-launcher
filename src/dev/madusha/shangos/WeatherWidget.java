package dev.madusha.shangos;

import android.content.Context;
import android.graphics.*;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.widget.*;

import org.json.*;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Weather for the main city of the TV's time zone (the place Daylight uses for sunrise): no
 * location permission. Forecasts come from Open-Meteo (open-meteo.com, free, no account or key);
 * the request carries only the city's rounded coordinates. The last forecast is kept, so Home shows
 * it at once and offline. OK switches between the next hours and the coming days.
 */
final class WeatherWidget extends Widget {
    static final long FRESH = 30 * 60000L;
    final float PAD = Metrics.pad();
    final TextView city, temp, condition, range, error;
    final Glyph glyph;
    final LinearLayout slots;
    final View divider;
    boolean daily, loading;
    JSONObject data;
    final Runnable tick =
            new Runnable() {
                public void run() {
                    if (!active) return;
                    load(false);
                    postDelayed(this, FRESH);
                }
            };

    WeatherWidget(Context context, WidgetBoard.Host host, float width, float height) {
        super(context, host, width, height);
        float tb = textBox(Metrics.CAPTION);
        boolean wide = w >= 320;
        Glyph pin = new Glyph(context).kind("pin").color(textInk(0xB3));
        addView(pin, pos(10, 10, PAD, 14));
        city = header(city(), PAD + 14, 12, w - 2 * PAD - 52);
        temp = text("—", 40, textInk(0xFF), "sans-serif-light");
        temp.setLetterSpacing(-.03f);
        float tempH = textBox(40);
        addView(temp, pos(150, tempH, PAD - 2, 36));
        glyph = new Glyph(context).kind("partly").color(textInk(0xF2));
        addView(glyph, pos(30, 30, w - PAD - 30, 42));
        condition = text("", Metrics.CAPTION, textInk(0xD9), "sans-serif-medium");
        condition.setSingleLine(true);
        condition.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addView(condition, pos(w - 2 * PAD - 36, tb, PAD, 38 + tempH));
        range = text("", Metrics.CAPTION, textInk(0x99), "sans-serif");
        range.setSingleLine(true);
        range.setEllipsize(android.text.TextUtils.TruncateAt.END);
        addView(range, pos(w - 2 * PAD - 36, tb, PAD, 38 + tempH + tb + 2));
        divider = new View(context);
        divider.setBackgroundColor(ink(0x1F));
        addView(divider, new LayoutParams(0, 0));
        divider.setVisibility(GONE);
        slots = new LinearLayout(context);
        float slotsW = wide ? w - 176 - PAD : 0;
        addView(slots, pos(wide ? slotsW : 0, 92, 176, 44));
        if (!wide) slots.setVisibility(GONE);
        error = text("", Metrics.CAPTION, textInk(0x99), "sans-serif");
        error.setGravity(Gravity.CENTER);
        error.setVisibility(GONE);
        addView(error, pos(w - PAD * 2, tb, PAD, 38 + tempH + tb * 2 + 4));
        cardFocus(
                0,
                this::heroNow,
                () -> {
                    if (data == null) {
                        load(true);
                        return;
                    }
                    daily = !daily;
                    fillSlots(true);
                    heroNow();
                });
        try {
            String raw = host.prefs().weatherJson();
            if (!raw.isEmpty() && key(place()).equals(host.prefs().weatherKey())) {
                data = new JSONObject(raw);
                fill();
            }
        } catch (JSONException ignored) {
        }
        if (data == null) placeholder();
    }

    @Override
    void setActive(boolean value) {
        if (value == active) return; // a second call must not stop the timer
        super.setActive(value);
        removeCallbacks(tick);
        if (value) post(tick);
    }

    /** The pinned city, else the time zone's main city; Miami in the promo demo (Promo). */
    Places.Place place() {
        return Promo.on
                ? new Places.Place(
                        Ui.string(getContext(), R.string.promo_city),
                        "",
                        "US",
                        Promo.MIAMI[0],
                        Promo.MIAMI[1])
                : Places.current(getContext(), host.prefs());
    }

    String city() {
        Places.Place p = place();
        return p == null ? Daylight.city() : p.name;
    }

    static boolean fahrenheit(Prefs prefs, Places.Place place) {
        String unit = prefs.tempUnit();
        if (!unit.equals("auto")) return unit.equals("f");
        if (Promo.on) return true;
        // A pinned city is judged by its own country.
        if (place != null && !place.country.isEmpty()) return Places.fahrenheitCountry(place);
        // By the TV's time zone, not its language: many TVs outside the US run in US English.
        String zone = TimeZone.getDefault().getID();
        if (zone.startsWith("US/")
                || zone.equals("Pacific/Honolulu")
                || zone.startsWith("America/Indiana/")
                || zone.startsWith("America/Kentucky/")
                || zone.startsWith("America/North_Dakota/")) return true;
        return zone.startsWith("America/")
                && Arrays.asList(
                                "New_York",
                                "Chicago",
                                "Denver",
                                "Los_Angeles",
                                "Phoenix",
                                "Anchorage",
                                "Adak",
                                "Boise",
                                "Detroit",
                                "Juneau",
                                "Menominee",
                                "Metlakatla",
                                "Nome",
                                "Sitka",
                                "Yakutat")
                        .contains(zone.substring(8));
    }

    private String key(Places.Place p) {
        return (p == null ? "?" : String.format(Locale.US, "%.2f,%.2f", p.lat, p.lon))
                + (fahrenheit(host.prefs(), p) ? "F" : "C");
    }

    void load(boolean force) {
        long at = host.prefs().weatherAt();
        if (loading || !force && data != null && System.currentTimeMillis() - at < FRESH) return;
        if (!Net.weatherEnabled(host.prefs())) {
            showError(ui.string(R.string.weather_off));
            return;
        }
        final Places.Place place = place();
        if (place == null) {
            showError(ui.string(R.string.weather_no_timezone));
            return;
        }
        loading = true;
        final Words words = Ui.words(getContext());
        final String key = key(place);
        final boolean f = key.endsWith("F");
        WidgetBoard.IO.execute(
                () -> {
                    JSONObject result = null;
                    String failure = null;
                    try {
                        String url =
                                String.format(
                                        Locale.US,
                                        "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&current=temperature_2m,weather_code,is_day"
                                            + "&hourly=temperature_2m,weather_code,is_day&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=6&forecast_hours=6%s",
                                        place.lat,
                                        place.lon,
                                        f ? "&temperature_unit=fahrenheit" : "");
                        result = new JSONObject(Net.json(url));
                        if (!result.has("current")) {
                            result = null;
                            failure = words.stringName("weather_read_failed");
                        }
                    } catch (Net.Disabled e) {
                        failure = words.stringName("weather_off_offline");
                    } catch (java.net.SocketTimeoutException e) {
                        failure = words.stringName("weather_timeout");
                    } catch (java.io.IOException e) {
                        failure = words.stringName("weather_unreachable");
                    } catch (JSONException e) {
                        failure = words.stringName("weather_read_failed");
                    }
                    final JSONObject done = result;
                    final String why = failure;
                    post(
                            () -> {
                                loading = false;
                                if (done != null) {
                                    host.prefs()
                                            .setWeatherCache(
                                                    done.toString(),
                                                    key,
                                                    System.currentTimeMillis());
                                    data = done;
                                    fill();
                                    if (hasFocus()) heroNow();
                                } else if (data == null)
                                    showError(
                                            why == null ? ui.string(R.string.weather_unavailable) : why);
                            });
                });
    }

    private void placeholder() {
        temp.setText("—");
        condition.setText(R.string.weather_loading);
        range.setText("");
        slots.removeAllViews();
    }

    private void showError(String message) {
        temp.setText("—");
        condition.setText("");
        range.setText("");
        slots.removeAllViews();
        error.setText(message);
        error.setVisibility(VISIBLE);
        setContentDescription(
                ui.string(R.string.weather_error_description, city.getText(), message));
    }

    private String deg(double v) {
        return Math.round(v) + "°";
    }

    private void fill() {
        try {
            error.setVisibility(GONE);
            JSONObject now = data.getJSONObject("current"), day = data.getJSONObject("daily");
            int code = now.optInt("weather_code");
            temp.setText(deg(now.getDouble("temperature_2m")));
            glyph.kind(Glyph.weather(code, now.optInt("is_day", 1) == 1));
            condition.setText(Glyph.weatherName(ui, code));
            range.setText(
                    ui.string(
                            R.string.weather_range,
                            deg(day.getJSONArray("temperature_2m_max").getDouble(0)),
                            deg(day.getJSONArray("temperature_2m_min").getDouble(0))));
            fillSlots(false);
            setContentDescription(
                    ui.string(
                            R.string.weather_widget_description,
                            city.getText(),
                            temp.getText(),
                            condition.getText()));
        } catch (JSONException e) {
            showError(ui.string(R.string.weather_unavailable));
        }
    }

    /** Five columns: the next hours (Now first), or the coming days (Today first). */
    private void fillSlots(boolean animate) {
        if (data == null) return;
        Runnable build =
                () -> {
                    slots.removeAllViews();
                    try {
                        JSONObject series = data.getJSONObject(daily ? "daily" : "hourly");
                        JSONArray times = series.getJSONArray("time"),
                                codes = series.getJSONArray("weather_code");
                        SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US),
                                dayName = new SimpleDateFormat("EEE", Locale.ENGLISH);
                        for (int i = 0; i < Math.min(5, times.length()); i++) {
                            LinearLayout col = new LinearLayout(getContext());
                            col.setOrientation(LinearLayout.VERTICAL);
                            col.setGravity(Gravity.CENTER_HORIZONTAL);
                            String t = times.getString(i),
                                    label =
                                            daily
                                                    ? (i == 0
                                                            ? ui.string(R.string.weather_today)
                                                            : dayName.format(in.parse(t)))
                                                    : (i == 0 ? ui.string(R.string.weather_now) : t.substring(11, 13));
                            TextView l = text(label, Metrics.CAPTION, textInk(0x99), "sans-serif-medium");
                            l.setGravity(Gravity.CENTER);
                            col.addView(
                                    l,
                                    new LinearLayout.LayoutParams(
                                            -1, px(Metrics.rowHeight(14))));
                            boolean isDay =
                                    daily
                                            || series.optJSONArray("is_day") == null
                                            || series.getJSONArray("is_day").optInt(i, 1) == 1;
                            Glyph g =
                                    new Glyph(getContext())
                                            .kind(Glyph.weather(codes.optInt(i), isDay))
                                            .color(textInk(0xE6));
                            LinearLayout.LayoutParams gp =
                                    new LinearLayout.LayoutParams(px(19), px(19));
                            gp.topMargin = px(5);
                            gp.bottomMargin = px(5);
                            col.addView(g, gp);
                            TextView v;
                            if (daily) {
                                String
                                        hi =
                                                deg(
                                                        series.getJSONArray("temperature_2m_max")
                                                                .getDouble(i)),
                                        lo =
                                                deg(
                                                        series.getJSONArray("temperature_2m_min")
                                                                .getDouble(i));
                                SpannableString s = new SpannableString(hi + " " + lo);
                                s.setSpan(
                                        new ForegroundColorSpan(textInk(0x80)),
                                        hi.length() + 1,
                                        s.length(),
                                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                                v = text("", Metrics.CAPTION, textInk(0xF2), "sans-serif-medium");
                                v.setText(s);
                            } else
                                v =
                                        text(
                                                deg(
                                                        series.getJSONArray("temperature_2m")
                                                                .getDouble(i)),
                                                Metrics.CAPTION,
                                                textInk(0xF2),
                                                "sans-serif-medium");
                            v.setGravity(Gravity.CENTER);
                            col.addView(
                                    v,
                                    new LinearLayout.LayoutParams(
                                            -1, px(Metrics.rowHeight(16))));
                            slots.addView(col, new LinearLayout.LayoutParams(0, -1, 1));
                        }
                    } catch (Exception ignored) {
                    }
                    // One card, one stop: the description above says everything a viewer needs.
                    A11y.decorateChildren(WeatherWidget.this);
                };
        if (!animate || !motion()) {
            build.run();
            return;
        }
        slots.animate().cancel();
        slots.animate()
                .alpha(0)
                .translationY(px(3))
                .setDuration(110)
                .withEndAction(
                        () -> {
                            build.run();
                            slots.setTranslationY(-px(3));
                            slots.animate()
                                    .alpha(1)
                                    .translationY(0)
                                    .setDuration(300)
                                    .setInterpolator(Motion.EASE)
                                    .start();
                        })
                .start();
    }

    private void heroNow() {
        if (data == null) {
            host.hero(
                    "weather",
                    city(),
                    error.getVisibility() == VISIBLE
                            ? ui.string(
                                    R.string.weather_error_retry, error.getText().toString())
                            : ui.string(R.string.weather_loading_forecast));
            return;
        }
        try {
            JSONObject now = data.getJSONObject("current"), day = data.getJSONObject("daily");
            String title = city() + "  " + deg(now.getDouble("temperature_2m"));
            String detail =
                    ui.string(
                            R.string.weather_hero_detail,
                            Glyph.weatherName(ui, now.optInt("weather_code")),
                            deg(day.getJSONArray("temperature_2m_max").getDouble(0)),
                            deg(day.getJSONArray("temperature_2m_min").getDouble(0)),
                            ui.string(
                                    daily
                                            ? R.string.weather_next_hours
                                            : R.string.weather_next_days));
            host.hero("weather:" + daily, title, detail);
        } catch (JSONException ignored) {
        }
    }
}
