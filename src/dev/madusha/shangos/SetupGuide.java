package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * First-run setup, also reachable from Settings: a few short steps that explain the privacy
 * choices, ask for each optional permission one at a time (with its state shown, and nothing
 * granted silently), and check whether this is the home screen. Every step can be skipped and
 * nothing here is required for the launcher to work.
 */
final class SetupGuide implements SetupLanguage.Host {
    /** What the guide needs from the launcher. */
    interface Host {
        void post(Runnable action);

        /** Shows the system's own permission dialog for reading the Continue watching list. */
        void requestListings();

        /**
         * "Auto (Light)", "Quality"...: the current choice and, for Auto, what the hardware check
         * picked.
         */
        String performanceLabel();

        /** The choice changed: apply it to what is on screen. */
        void performanceChanged();

        /** A wallpaper was chosen: show it now (the guide is still open over Home). */
        void lookChanged();

        /**
         * The guide has closed: bring the text and glass colours in line with the chosen wallpaper.
         */
        void lookApplied();

        /** Apps or names chosen in the guide show on Home: build it again (the guide is closed). */
        void homeChanged();
    }

    // The steps and their order are SetupPlan's; the numbers are what Prefs.setupStep stores.
    private static final int WELCOME = SetupPlan.WELCOME,
            LOOK = SetupPlan.LOOK,
            PERFORMANCE = SetupPlan.PERFORMANCE,
            PRIVACY = SetupPlan.PRIVACY,
            PLACE = SetupPlan.PLACE,
            PERMISSIONS = SetupPlan.PERMISSIONS,
            HOME = SetupPlan.HOME,
            LAYOUT = SetupPlan.LAYOUT,
            NAMES = SetupPlan.NAMES,
            HOME_ROW = SetupPlan.HOME_ROW,
            EXTRAS = SetupPlan.EXTRAS,
            STYLE = SetupPlan.STYLE,
            LANGUAGE = SetupPlan.LANGUAGE;

    /** Intent extra: show the guide again after the activity is rebuilt. */
    static final String REOPEN = "reopen_setup";

    /**
     * The website page that shows how to make shangOS the Home screen; the QR code on the last step
     * (while it is not Home yet) encodes exactly this. Made by {@code tools/qr-drawable.py} into
     * {@code res/drawable/qr_home.xml}.
     */
    static final String HOME_URL = "https://shangos.madusha.dev/make-default-home";

    /**
     * The website's setup guide; the install scripts print a QR code for it (tools/qr-art.py,
     * from {@code res/drawable/qr_setup.xml}).
     */
    static final String SETUP_URL = "https://shangos.madusha.dev/setup";

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final PrivacyScreen privacy;
    private final CityPicker cities;
    private final SetupChoices choices;
    private final Host host;
    private ArrayList<View> rows = new ArrayList<>();

    SetupGuide(
            Activity activity,
            Ui ui,
            Prefs prefs,
            Overlays overlays,
            PrivacyScreen privacy,
            CityPicker cities,
            SetupChoices choices,
            Host host) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.privacy = privacy;
        this.cities = cities;
        this.choices = choices;
        this.host = host;
    }

    /** True when this app is what the Home button opens. */
    static boolean isHome(Activity activity) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        ResolveInfo found =
                activity.getPackageManager()
                        .resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
        return found != null
                && found.activityInfo != null
                && activity.getPackageName().equals(found.activityInfo.packageName);
    }

    /** First run only: the guide opens by itself until it has been finished or skipped once. */
    boolean shouldAutoShow() {
        return !prefs.setupDone() && !overlays.isOpen();
    }

    /** Statuses may have changed while a system page was open: read them again. */
    void refresh() {
        if (overlays.isOpen()) for (View r : rows) Overlays.repaint(r);
    }

    /** The steps that apply now (picking Home's apps needs the list of apps). */
    private int[] plan() {
        return SetupPlan.steps(choices.hasApps());
    }

    /** The position to open: where an unfinished guide was left, else the first. */
    int resumeStep() {
        return prefs.setupDone() || !prefs.setupStarted()
                ? 0
                : SetupPlan.resume(plan(), prefs.setupStep());
    }

    /** True when the guide was started and left before the end. */
    boolean inProgress() {
        return !prefs.setupDone() && prefs.setupStarted() && resumeStep() > 0;
    }

    /** "Step 3 of 4" for Settings while the guide is unfinished, otherwise empty. */
    String progress() {
        return inProgress()
                ? ui.string(R.string.setup_progress, resumeStep() + 1, plan().length)
                : "";
    }

    /**
     * Back goes to the previous step, so one Back too many (system permission pages need one or two
     * of their own) costs a step, not the whole guide. Back on the first step leaves the guide:
     * that counts as skipping, and Settings, Setup guide opens it again.
     */
    private void back(int step) {
        int at = SetupPlan.resume(plan(), step);
        if (at > 0) show(at - 1);
        else {
            prefs.setSetupDone();
            closed();
        }
    }

    private void finish() {
        prefs.setSetupDone();
        overlays.cancelFallback(null);
        overlays.close(false);
        closed();
    }

    /**
     * The guide is gone: Home follows what was chosen. A new layout size needs every grid built
     * again, so the Activity starts over; apps and names only need Home rebuilt.
     */
    private void closed() {
        overlays.cancelFallback(null);
        if (choices.takeRestart()) {
            activity.recreate();
            return;
        }
        if (choices.takeChanged()) host.homeChanged();
        host.lookApplied();
    }

    /** The step {@code delta} places from {@code step}, in the steps that apply now. */
    private void go(int step, int delta) {
        show(SetupPlan.resume(plan(), step) + delta);
    }

    /** Shows the step at {@code position} of the steps that apply now. */
    void show(int position) {
        int[] plan = plan();
        final int count = plan.length;
        final int current = Math.max(0, Math.min(count - 1, position));
        final int step = plan[current];
        // Leaving for a system page, or by mistake, must not restart the guide.
        prefs.setSetupStep(step);
        // By step, not position: the list of apps may load while a step is open.
        Runnable again = () -> go(step, 0);
        // A menu opened from a step comes back to the step on Back, over the same backdrop; no
        // step shows Home through (the choices are words, not a preview).
        overlays.cancelFallback(again);
        FrameLayout o = overlays.open(Theme.backdrop(ui.oled()));
        overlays.onCancel(() -> back(step));
        rows = new ArrayList<>();
        header(o, current, count);
        TextView title = ui.text(title(step), Metrics.DISPLAY, Theme.WHITE, "sans-serif-medium");
        title.setSingleLine(true);
        o.addView(title, ui.pos(860, 44, 48, 78));
        TextView body = ui.text(body(step), Metrics.BODY, Theme.textWhite(0xBF), "sans-serif");
        body.setLineSpacing(ui.px(5), 1);
        body.setSingleLine(false);
        boolean showCode = step == HOME && !isHome(activity);
        o.addView(body, ui.pos(showCode ? 570 : 740, 70, 49, 126));

        // The choices sit on a card of their own, so they read as one group.
        View card = new View(activity);
        card.setBackground(ui.shape(Theme.surface(ui.oled()), Metrics.CARD));
        o.addView(card, ui.pos(584, 258, 40, 202));
        LinearLayout list = column();
        o.addView(list, ui.pos(560, 240, 52, 212));
        switch (step) {
            case LANGUAGE:
                SetupLanguage.rows(activity, ui, prefs, list, rows, this);
                break;
            case LOOK:
                lookRows(list, rows, again);
                break;
            case STYLE:
                choices.style(list, rows, again);
                break;
            case LAYOUT:
                choices.layout(list, rows, again);
                break;
            case NAMES:
                choices.names(list, rows, again);
                break;
            case HOME_ROW:
                choices.homeRow(list, rows, again);
                break;
            case EXTRAS:
                choices.extras(list, rows, again);
                break;
            case PERFORMANCE:
                performanceRows(list, again);
                break;
            case PRIVACY:
                privacyRows(list, again);
                break;
            case PLACE:
                placeRows(list, again);
                break;
            case PERMISSIONS:
                permissionRows(list);
                break;
            case HOME:
                homeRows(list);
                if (showCode) addCode(o);
                break;
            default:
                break;
        }

        // Buttons at the bottom: Back, the main one (Next, or Done), and Skip.
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        o.addView(buttons, ui.pos(584, 44, 40, 466));
        View primary;
        if (current > 0)
            overlays.button(buttons, ui.string(R.string.common_back), false, () -> go(step, -1));
        if (current < count - 1) {
            primary =
                    overlays.button(
                            buttons, ui.string(R.string.common_next), true, () -> go(step, 1));
            overlays.button(buttons, ui.string(R.string.setup_skip), false, this::finish);
        } else
            primary = overlays.button(buttons, ui.string(R.string.common_done), true, this::finish);
        final View focus = primary;
        host.post(
                () -> {
                    if (!rows.isEmpty()) rows.get(0).requestFocus();
                    else focus.requestFocus();
                });
    }

    // ---- The steps ----

    @Override
    public void languageNext() {
        go(LANGUAGE, 1);
    }

    @Override
    public void languageChosen(LocaleChoice choice) {
        // The activity is rebuilt in the new language; it reopens the guide at the next step.
        prefs.setSetupStep(WELCOME);
        prefs.setLanguage(choice.tag);
        AppLocale.apply(activity, prefs);
        overlays.cancelFallback(null);
        activity.getIntent().putExtra(REOPEN, true);
        activity.recreate();
    }

    /** The wallpapers as a grid of thumbnails: seeing the pictures beats reading names. */
    private void lookRows(LinearLayout list, ArrayList<View> rows, Runnable again) {
        final int count = Wallpaper.count(prefs);
        final int chosen = Wallpaper.choice(prefs);
        final int cols = 6, gap = 7;
        final float cellW = (560 - gap * (cols - 1)) / (float) cols, thumbH = 48, cellH = 68;
        ArrayList<FrameLayout> cells = new ArrayList<>();
        ArrayList<TextView> labels = new ArrayList<>();
        ArrayList<View> rings = new ArrayList<>();
        for (int start = 0; start < count; start += cols) {
            LinearLayout line = new LinearLayout(activity);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setClipChildren(false);
            line.setClipToPadding(false);
            for (int i = start; i < Math.min(count, start + cols); i++) {
                final int index = i;
                FrameLayout cell = new FrameLayout(activity);
                ui.focus(cell);
                cell.setContentDescription(Wallpaper.name(ui, index));
                ImageView img = new ImageView(activity);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setBackground(ui.shape(Theme.white(0x1F), Metrics.CONTROL));
                img.setClipToOutline(true);
                if (Wallpaper.THUMBS[index] == Wallpaper.PHOTO_THUMB)
                    img.setImageBitmap(PhotoStore.thumbnail(activity));
                else img.setImageResource(Wallpaper.THUMBS[index]);
                cell.addView(img, ui.pos(cellW, thumbH, 0, 0));
                View ring = new View(activity);
                ring.setBackground(ui.shape(Color.TRANSPARENT, Metrics.CONTROL));
                cell.addView(ring, ui.pos(cellW, thumbH, 0, 0));
                TextView label =
                        ui.text(
                                Wallpaper.name(ui, index),
                                Metrics.MICRO,
                                Theme.textWhite(index == chosen ? 0xFF : 0x99),
                                "sans-serif-medium");
                label.setGravity(Gravity.CENTER);
                label.setSingleLine(true);
                label.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(label, ui.pos(cellW, 18, 0, thumbH + 4));
                cell.setOnFocusChangeListener(
                        (v, focused) -> paintLook(cells, labels, rings, index, focused));
                cell.setOnClickListener(
                        v -> {
                            prefs.setWallpaper(index);
                            host.lookChanged();
                            for (int j = 0; j < cells.size(); j++)
                                paintLook(cells, labels, rings, j, cells.get(j).hasFocus());
                        });
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(ui.px(cellW), ui.px(cellH));
                if (i > start) lp.setMarginStart(ui.px(gap));
                line.addView(cell, lp);
                cells.add(cell);
                labels.add(label);
                rings.add(ring);
                if (i == chosen) rows.add(cell);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, ui.px(cellH));
            if (start > 0) lp.topMargin = ui.px(5);
            list.addView(line, lp);
        }
        for (int i = 0; i < count; i++) paintLook(cells, labels, rings, i, i == chosen);
        for (View c : cells) {
            if (!rows.contains(c)) rows.add(c);
        }
    }

    private void paintLook(
            ArrayList<FrameLayout> cells,
            ArrayList<TextView> labels,
            ArrayList<View> rings,
            int index,
            boolean focused) {
        boolean selected = prefs.wallpaper() == index || Wallpaper.choice(prefs) == index;
        GradientDrawable ring = ui.shape(Color.TRANSPARENT, Metrics.CONTROL);
        ring.setStroke(
                ui.px(focused ? 2.4f : selected ? 1.6f : 1f),
                focused ? Theme.WHITE : selected ? Theme.white(0xE6) : Theme.white(0x33));
        rings.get(index).setBackground(ring);
        labels.get(index).setTextColor(Theme.textWhite(focused || selected ? 0xFF : 0x99));
        cells.get(index).setElevation(ui.px(focused ? 6 : 0));
    }

    private void performanceRows(LinearLayout list, Runnable again) {
        String[] labels = Prefs.perfNames(ui);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        int selected = Math.max(0, Math.min(labels.length - 1, prefs.perf()));
        for (int i = 0; i < labels.length; i++) {
            final int choice = i;
            View card =
                    SetupVisuals.option(
                            activity,
                            ui,
                            180,
                            190,
                            labels[i],
                            i == selected,
                            SetupVisuals.speed(activity, ui, 160, 142, i),
                            () -> {
                                prefs.setPerf(choice);
                                host.performanceChanged();
                                host.post(again);
                            });
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(ui.px(180), ui.px(190));
            if (i > 0) lp.setMarginStart(ui.px(10));
            row.addView(card, lp);
            if (i == selected) rows.add(card);
        }
        list.addView(row, new LinearLayout.LayoutParams(-1, ui.px(190)));
    }

    private void placeRows(LinearLayout list, Runnable again) {
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.settings_row_city_title),
                        cities::label,
                        () -> cities.show(() -> host.post(again)),
                        null));
    }

    private void privacyRows(LinearLayout list, Runnable again) {
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_weather),
                        () ->
                                Net.weatherEnabled(prefs)
                                        ? ui.string(R.string.common_on)
                                        : ui.string(R.string.common_off),
                        privacy::toggleWeather,
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_remote_posters),
                        privacy::postersLabel,
                        () -> privacy.pickPosters(() -> host.post(again)),
                        null));
    }

    private void permissionRows(LinearLayout list) {
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_up_next_access),
                        () ->
                                privacy.granted(WatchNext.LISTINGS)
                                        ? ui.string(R.string.common_allowed)
                                        : ui.string(R.string.common_not_allowed),
                        () -> {
                            if (!privacy.granted(WatchNext.LISTINGS)) host.requestListings();
                        },
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_usage_access),
                        () ->
                                privacy.usageAccess()
                                        ? ui.string(R.string.common_allowed)
                                        : ui.string(R.string.common_not_allowed),
                        () -> privacy.openSystem(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)),
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_notification_access),
                        () ->
                                privacy.notificationAccess()
                                        ? ui.string(R.string.common_allowed)
                                        : ui.string(R.string.common_not_allowed),
                        () ->
                                privacy.openSystem(
                                        new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)),
                        null));
    }

    private void homeRows(LinearLayout list) {
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.settings_row_home_screen_title),
                        () ->
                                isHome(activity)
                                        ? ui.string(R.string.setup_home_screen_value_this)
                                        : ui.string(R.string.setup_home_screen_value_other),
                        () -> privacy.openSystem(new Intent(Settings.ACTION_HOME_SETTINGS)),
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.setup_app_permissions_label),
                        () -> ui.string(R.string.common_open),
                        () ->
                                privacy.openSystem(
                                        new Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:" + activity.getPackageName()))),
                        null));
    }

    /**
     * The QR code for the page that shows how to make shangOS the Home screen, on a white card (a
     * QR code needs a light margin), with the same address in words.
     */
    private void addCode(FrameLayout o) {
        FrameLayout card = new FrameLayout(activity);
        card.setBackground(ui.shape(Color.WHITE, Metrics.CARD));
        ImageView code = new ImageView(activity);
        code.setImageResource(R.drawable.qr_home);
        code.setScaleType(ImageView.ScaleType.FIT_XY);
        code.setContentDescription(ui.string(R.string.setup_qr_description, HOME_URL));
        card.addView(code, ui.pos(148, 148, 12, 12));
        o.addView(card, ui.pos(172, 172, 690, 130));
        TextView caption =
                ui.text(
                        ui.string(R.string.setup_qr_caption, HOME_URL.replace("https://", "")),
                        12,
                        Theme.textWhite(0xC7),
                        "sans-serif");
        caption.setGravity(Gravity.CENTER_HORIZONTAL);
        caption.setSingleLine(false);
        caption.setLineSpacing(ui.px(3), 1);
        o.addView(caption, ui.pos(240, 40, 656, 312));
        TextView script =
                ui.text(ui.string(R.string.setup_qr_script), 12, Theme.textWhite(0x99), "sans-serif");
        script.setGravity(Gravity.CENTER_HORIZONTAL);
        o.addView(script, ui.pos(280, 18, 636, 360));
    }

    /**
     * The top of every step: the name, "3 of 9", and one segment per step (done ones brighter, the
     * current one full), so where you are in the guide is seen at a glance. No colour: the lamp is
     * kept for the one button to press.
     */
    private void header(FrameLayout o, int current, int count) {
        o.addView(
                ui.text(activity.getString(R.string.app_name), Metrics.CAPTION, Theme.textWhite(0xCC), "sans-serif-medium"),
                ui.pos(200, 18, 50, 30));
        TextView counter =
                ui.text(
                        ui.string(R.string.setup_header_counter, current + 1, count),
                        Metrics.CAPTION,
                        Theme.textWhite(0x99),
                        "sans-serif-medium");
        counter.setGravity(Gravity.END);
        o.addView(counter, ui.pos(120, 18, 790, 30));
        float gap = 6, total = 860;
        float w = (total - gap * (count - 1)) / count;
        for (int i = 0; i < count; i++) {
            View seg = new View(activity);
            int colour = i < current ? Theme.white(0x8C) : i == current ? Theme.WHITE : Theme.white(0x26);
            seg.setBackground(ui.shape(colour, 1.5f));
            o.addView(seg, ui.pos(w, 3, 50 + i * (w + gap), 58));
        }
    }

    private String title(int step) {
        switch (step) {
            case LANGUAGE:
                return ui.string(R.string.setup_step_language_title);
            case WELCOME:
                return ui.string(R.string.setup_step_welcome_title, ui.string(R.string.app_name));
            case LOOK:
                return ui.string(R.string.setup_step_look_title);
            case PERFORMANCE:
                return ui.string(R.string.setup_step_performance_title);
            case PRIVACY:
                return ui.string(R.string.setup_step_privacy_title);
            case STYLE:
                return ui.string(R.string.setup_step_style_title);
            case LAYOUT:
                return ui.string(R.string.setup_step_layout_title);
            case NAMES:
                return ui.string(R.string.setup_step_names_title);
            case HOME_ROW:
                return ui.string(R.string.setup_step_home_row_title);
            case EXTRAS:
                return ui.string(
                        HomeStyle.content(prefs.homeStyle())
                                ? R.string.setup_step_extras_title_content
                                : R.string.setup_step_extras_title_widgets);
            case PLACE:
                return ui.string(R.string.setup_step_place_title);
            case PERMISSIONS:
                return ui.string(R.string.setup_step_permissions_title);
            default:
                return ui.string(R.string.setup_step_home_title);
        }
    }

    private String body(int step) {
        switch (step) {
            case LANGUAGE:
                return ui.string(R.string.setup_step_language_body);
            case WELCOME:
                return ui.string(R.string.setup_step_welcome_body);
            case LOOK:
                return ui.string(R.string.setup_step_look_body);
            case PERFORMANCE:
                return ui.string(
                        R.string.setup_step_performance_body,
                        HardwareInfo.describe(activity),
                        recommendation(Hardware.detect(activity)));
            case PRIVACY:
                return ui.string(
                        Flavor.NETWORK
                                ? R.string.setup_step_privacy_body_online
                                : R.string.setup_step_privacy_body_offline);
            case STYLE:
                return ui.string(
                        R.string.setup_step_style_body, ui.string(R.string.home_style_about));
            case LAYOUT:
                return ui.string(R.string.setup_step_layout_body);
            case NAMES:
                return ui.string(R.string.setup_step_names_body);
            case HOME_ROW:
                return ui.string(R.string.setup_step_home_row_body);
            case EXTRAS:
                return ui.string(
                        HomeStyle.content(prefs.homeStyle())
                                ? R.string.setup_step_extras_body_content
                                : R.string.setup_step_extras_body_widgets);
            case PLACE:
                return ui.string(R.string.setup_step_place_body);
            case PERMISSIONS:
                return ui.string(R.string.setup_step_permissions_body);
            default:
                return ui.string(
                        isHome(activity)
                                ? R.string.setup_step_home_body_done
                                : R.string.setup_step_home_body_pending);
        }
    }

    private String recommendation(Hardware.Tier tier) {
        switch (tier) {
            case LIGHT:
                return ui.string(R.string.setup_recommendation_light);
            case QUALITY:
                return ui.string(R.string.setup_recommendation_quality);
            default:
                return ui.string(R.string.setup_recommendation_balanced);
        }
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(activity);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }
}
