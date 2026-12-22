package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings, System, Kids limits: the value summary and the D-pad editor for one Kid profile's
 * allowance, bedtime and weekday mask (stored per profile through {@link Prefs}, encoded by {@link
 * KidLimits}). Adults have no limits to edit; with no Kid profile the row says so. Usage access is
 * the existing optional grant and is only explained here (never requested), and the editor says
 * plainly that limits are launcher-level and cannot close an open app.
 */
final class KidLimitSettings {
    /** Allowance choices in minutes; 0 is off. */
    private static final int[] ALLOWANCES = {
        0, 15, 30, 45, 60, 90, 120, 180, 240, 300, 360, 480, 600, 720
    };

    /** Bedtime choices step through the day in half hours. */
    private static final int BEDTIME_STEP = 30;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final Runnable changed;
    private boolean dirty;

    KidLimitSettings(Activity activity, Ui ui, Prefs prefs, Overlays overlays, Runnable changed) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.changed = changed;
    }

    // ---- the Settings row ----

    String label() {
        List<Profiles.Profile> kids = kids();
        if (kids.isEmpty()) return ui.string(R.string.kid_limits_no_kids);
        Profiles.Profile first = null;
        int on = 0;
        for (Profiles.Profile kid : kids) {
            if (!config(kid).enabled()) continue;
            on++;
            if (first == null) first = kid;
        }
        if (first == null) return ui.string(R.string.common_off);
        String summary = summary(config(first));
        if (!UsageAccess.granted(activity)) return ui.string(R.string.kid_limits_needs_usage);
        return on > 1 ? ui.string(R.string.kid_limits_summary_more, summary, on - 1) : summary;
    }

    String about() {
        return ui.string(R.string.kid_limits_about);
    }

    // ---- the editor ----

    void open() {
        final List<Profiles.Profile> kids = kids();
        if (kids.isEmpty()) {
            overlays.notice(
                    ui.string(R.string.settings_row_kids_limits_title),
                    ui.string(R.string.kid_limits_no_kids_help));
            return;
        }
        if (kids.size() == 1) {
            kidMenu(kids.get(0));
            return;
        }
        ArrayList<String> names = new ArrayList<>();
        for (Profiles.Profile kid : kids) names.add(Profiles.displayName(kid, ui));
        overlays.menu(
                ui.string(R.string.kid_limits_choose_kid),
                names.toArray(new String[0]),
                -1,
                choice -> {
                    if (choice >= 0 && choice < kids.size()) kidMenu(kids.get(choice));
                });
        overlays.onCancel(this::finish);
    }

    private void kidMenu(final Profiles.Profile kid) {
        final KidLimits.Config config = config(kid);
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        if (!UsageAccess.granted(activity)) {
            labels.add(
                    row(R.string.kid_limits_usage_row, ui.string(R.string.kid_limits_not_granted)));
            actions.add(this::openUsageAccess);
        }
        labels.add(row(R.string.kid_limits_weekday_row, minutesText(config.weekdayMinutes)));
        actions.add(() -> allowanceMenu(kid, true));
        labels.add(row(R.string.kid_limits_weekend_row, minutesText(config.weekendMinutes)));
        actions.add(() -> allowanceMenu(kid, false));
        labels.add(
                row(
                        R.string.kid_limits_bedtime_row,
                        config.bedtimeOn() ? windowText(config) : ui.string(R.string.common_off)));
        actions.add(() -> bedtimeMenu(kid));
        labels.add(row(R.string.kid_limits_bedtime_start_row, clockText(config.bedtimeStart)));
        actions.add(() -> timeMenu(kid, true));
        labels.add(row(R.string.kid_limits_bedtime_end_row, clockText(config.bedtimeEnd)));
        actions.add(() -> timeMenu(kid, false));
        labels.add(row(R.string.kid_limits_days_row, daysText(config.weekdayMask)));
        actions.add(() -> daysMenu(kid));
        labels.add(ui.string(R.string.kid_limits_turn_off));
        actions.add(() -> {
            save(kid, KidLimits.Config.OFF);
            kidMenu(kid);
        });
        labels.add(ui.string(R.string.common_done));
        actions.add(this::finish);
        overlays.menu(
                ui.string(R.string.kid_limits_editor_title, Profiles.displayName(kid, ui)),
                labels.toArray(new String[0]),
                -1,
                index -> {
                    if (index >= 0 && index < actions.size()) actions.get(index).run();
                });
        overlays.onCancel(this::finish);
    }

    private void allowanceMenu(final Profiles.Profile kid, final boolean weekday) {
        final KidLimits.Config config = config(kid);
        int current = weekday ? config.weekdayMinutes : config.weekendMinutes;
        String[] labels = new String[ALLOWANCES.length];
        int checked = -1;
        for (int i = 0; i < ALLOWANCES.length; i++) {
            labels[i] = minutesText(ALLOWANCES[i]);
            if (ALLOWANCES[i] == current) checked = i;
        }
        overlays.menu(
                ui.string(
                        weekday
                                ? R.string.kid_limits_weekday_row
                                : R.string.kid_limits_weekend_row),
                labels,
                checked,
                choice -> {
                    if (choice < 0 || choice >= ALLOWANCES.length) return;
                    save(
                            kid,
                            new KidLimits.Config(
                                    weekday ? ALLOWANCES[choice] : config.weekdayMinutes,
                                    weekday ? config.weekendMinutes : ALLOWANCES[choice],
                                    config.bedtimeStart,
                                    config.bedtimeEnd,
                                    config.weekdayMask));
                    kidMenu(kid);
                });
        overlays.onCancel(this::finish);
    }

    private void bedtimeMenu(final Profiles.Profile kid) {
        final KidLimits.Config config = config(kid);
        overlays.menu(
                ui.string(R.string.kid_limits_bedtime_title),
                new String[] {
                    ui.string(R.string.common_off), ui.string(R.string.kid_limits_bedtime_on)
                },
                config.bedtimeOn() ? 1 : 0,
                choice -> {
                    if (choice == 0) save(kid, config.withBedtime(0, 0));
                    else if (!config.bedtimeOn())
                        save(kid, config.withBedtime(20 * 60 + 30, 7 * 60));
                    kidMenu(kid);
                });
        overlays.onCancel(this::finish);
    }

    private void timeMenu(final Profiles.Profile kid, final boolean start) {
        final KidLimits.Config config = config(kid);
        int count = KidLimits.MINUTES_PER_DAY / BEDTIME_STEP;
        String[] labels = new String[count];
        int current = start ? config.bedtimeStart : config.bedtimeEnd;
        int checked = -1;
        for (int i = 0; i < count; i++) {
            int minute = i * BEDTIME_STEP;
            labels[i] = clockText(minute);
            if (minute == current) checked = i;
        }
        overlays.menu(
                ui.string(
                        start
                                ? R.string.kid_limits_bedtime_start_row
                                : R.string.kid_limits_bedtime_end_row),
                labels,
                checked,
                choice -> {
                    if (choice < 0 || choice >= count) return;
                    int minute = choice * BEDTIME_STEP;
                    save(
                            kid,
                            new KidLimits.Config(
                                    config.weekdayMinutes,
                                    config.weekendMinutes,
                                    start ? minute : config.bedtimeStart,
                                    start ? config.bedtimeEnd : minute,
                                    config.weekdayMask));
                    kidMenu(kid);
                });
        overlays.onCancel(this::finish);
    }

    private void daysMenu(final Profiles.Profile kid) {
        final KidLimits.Config config = config(kid);
        String[] labels = new String[8];
        for (int i = 0; i < 7; i++)
            labels[i] =
                    (KidLimits.isWeekday(i + 1, config.weekdayMask) ? "\u2713  " : "")
                            + ui.string(dayLabel(i + 1));
        labels[7] = ui.string(R.string.common_done);
        overlays.menu(
                ui.string(R.string.kid_limits_days_title),
                labels,
                -1,
                choice -> {
                    if (choice < 0) return;
                    if (choice == 7) {
                        kidMenu(kid);
                        return;
                    }
                    save(kid, config.withWeekdayMask(config.weekdayMask ^ (1 << choice)));
                    daysMenu(kid);
                });
        overlays.onCancel(this::finish);
    }

    private void openUsageAccess() {
        try {
            activity.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
        } catch (RuntimeException e) {
            overlays.notice(
                    ui.string(R.string.kid_limits_usage_row),
                    ui.string(R.string.kid_limits_usage_unavailable));
        }
    }

    // ---- saving and words ----

    private List<Profiles.Profile> kids() {
        ArrayList<Profiles.Profile> out = new ArrayList<>();
        for (Profiles.Profile p : prefs.profiles()) if (p != null && KidPolicy.isKid(p)) out.add(p);
        return out;
    }

    private KidLimits.Config config(Profiles.Profile kid) {
        return kid == null ? KidLimits.Config.OFF : KidLimits.decode(prefs.kidLimits(kid.id));
    }

    private void save(Profiles.Profile kid, KidLimits.Config config) {
        if (kid == null) return;
        prefs.setKidLimits(kid.id, KidLimits.encode(config));
        dirty = true;
    }

    /** Leaves the editor; Settings is rebuilt only when something was actually saved. */
    private void finish() {
        if (!dirty) return;
        dirty = false;
        changed.run();
    }

    private String summary(KidLimits.Config config) {
        String allowance =
                config.weekdayMinutes == config.weekendMinutes
                        ? minutesText(config.weekdayMinutes)
                        : ui.string(
                                R.string.kid_limits_allowance_pair,
                                minutesText(config.weekdayMinutes),
                                minutesText(config.weekendMinutes));
        if (!config.bedtimeOn()) return allowance;
        String bedtime = windowText(config);
        if (config.weekdayMinutes == 0 && config.weekendMinutes == 0) return bedtime;
        return ui.string(R.string.kid_limits_summary, allowance, bedtime);
    }

    private String windowText(KidLimits.Config config) {
        return ui.string(
                R.string.kid_limits_window,
                clockText(config.bedtimeStart),
                clockText(config.bedtimeEnd));
    }

    private String minutesText(int minutes) {
        if (minutes <= 0) return ui.string(R.string.common_off);
        return ui.plural(R.plurals.kid_limits_minutes, minutes, minutes);
    }

    private String clockText(int minuteOfDay) {
        int minute = Math.max(0, Math.min(KidLimits.MINUTES_PER_DAY - 1, minuteOfDay));
        return ui.string(R.string.kid_limits_clock, minute / 60, minute % 60);
    }

    private String daysText(int mask) {
        ArrayList<String> names = new ArrayList<>();
        for (int i = 1; i <= 7; i++)
            if (KidLimits.isWeekday(i, mask)) names.add(ui.string(dayLabel(i)));
        return names.isEmpty()
                ? ui.string(R.string.kid_limits_no_weekdays)
                : String.join(", ", names);
    }

    private static int dayLabel(int dayOfWeek) {
        switch (dayOfWeek) {
            case 1:
                return R.string.kid_limits_day_1;
            case 2:
                return R.string.kid_limits_day_2;
            case 3:
                return R.string.kid_limits_day_3;
            case 4:
                return R.string.kid_limits_day_4;
            case 5:
                return R.string.kid_limits_day_5;
            case 6:
                return R.string.kid_limits_day_6;
            default:
                return R.string.kid_limits_day_7;
        }
    }

    private String row(int title, String value) {
        return ui.string(R.string.kid_limits_row_value, ui.string(title), value);
    }
}
