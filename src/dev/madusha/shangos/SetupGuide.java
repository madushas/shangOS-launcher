package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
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
final class SetupGuide {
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
            STYLE = SetupPlan.STYLE;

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
        return prefs.setupDone() ? 0 : SetupPlan.resume(plan(), prefs.setupStep());
    }

    /** True when the guide was started and left before the end. */
    boolean inProgress() {
        return !prefs.setupDone() && prefs.setupStep() > 0;
    }

    /** "Step 3 of 4" for Settings while the guide is unfinished, otherwise empty. */
    String progress() {
        return inProgress() ? SetupPlan.progress(resumeStep(), plan().length) : "";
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
        TextView body = ui.text(body(step), Metrics.BODY, Theme.white(0xBF), "sans-serif");
        body.setLineSpacing(ui.px(5), 1);
        body.setSingleLine(false);
        boolean showCode = step == HOME && !isHome(activity);
        o.addView(body, ui.pos(showCode ? 570 : 740, 70, 49, 126));

        // The choices sit on a card of their own, so they read as one group.
        View card = new View(activity);
        card.setBackground(ui.shape(Theme.surface(ui.oled()), Metrics.CARD));
        o.addView(card, ui.pos(40, 202, 584, 258));
        LinearLayout list = column();
        o.addView(list, ui.pos(560, 240, 52, 212));
        switch (step) {
            case LOOK:
                lookRows(list, again);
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
        if (current > 0) overlays.button(buttons, "Back", false, () -> go(step, -1));
        if (current < count - 1) {
            primary = overlays.button(buttons, "Next", true, () -> go(step, 1));
            overlays.button(buttons, "Skip setup", false, this::finish);
        } else primary = overlays.button(buttons, "Done", true, this::finish);
        final View focus = primary;
        host.post(
                () -> {
                    if (!rows.isEmpty() && current != WELCOME) rows.get(0).requestFocus();
                    else focus.requestFocus();
                });
    }

    // ---- The steps ----
    private void lookRows(LinearLayout list, Runnable again) {
        rows.add(
                overlays.valueRow(
                        list,
                        "Wallpaper",
                        () -> Wallpaper.NAMES[Wallpaper.choice(prefs)],
                        () -> overlays.menu(
                                        "Wallpaper",
                                        Wallpaper.names(prefs),
                                        Wallpaper.choice(prefs),
                                        choice -> {
                                            prefs.setWallpaper(choice);
                                            host.lookChanged();
                                            host.post(again);
                                        }),
                        null));
    }

    private void performanceRows(LinearLayout list, Runnable again) {
        rows.add(
                overlays.valueRow(
                        list,
                        "Performance",
                        host::performanceLabel,
                        () ->
                                overlays.menu(
                                        "Performance",
                                        Prefs.PERF_NAMES,
                                        prefs.perf(),
                                        choice -> {
                                            prefs.setPerf(choice);
                                            host.performanceChanged();
                                            host.post(again);
                                        }),
                        null));
    }

    private void placeRows(LinearLayout list, Runnable again) {
        rows.add(
                overlays.valueRow(
                        list,
                        "City",
                        cities::label,
                        () -> cities.show(() -> host.post(again)),
                        null));
    }

    private void privacyRows(LinearLayout list, Runnable again) {
        rows.add(
                overlays.valueRow(
                        list,
                        "Weather",
                        () -> Net.weatherEnabled(prefs) ? "On" : "Off",
                        privacy::toggleWeather,
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        "Remote posters",
                        privacy::postersLabel,
                        () -> privacy.pickPosters(() -> host.post(again)),
                        null));
    }

    private void permissionRows(LinearLayout list) {
        rows.add(
                overlays.valueRow(
                        list,
                        "Up Next access",
                        () -> privacy.granted(WatchNext.LISTINGS) ? "Allowed" : "Not allowed",
                        () -> {
                            if (!privacy.granted(WatchNext.LISTINGS)) host.requestListings();
                        },
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        "Usage access",
                        () -> privacy.usageAccess() ? "Allowed" : "Not allowed",
                        () -> privacy.openSystem(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)),
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        "Notification access",
                        () -> privacy.notificationAccess() ? "Allowed" : "Not allowed",
                        () ->
                                privacy.openSystem(
                                        new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)),
                        null));
    }

    private void homeRows(LinearLayout list) {
        rows.add(
                overlays.valueRow(
                        list,
                        "Home screen",
                        () -> isHome(activity) ? "This app" : "Another app",
                        () -> privacy.openSystem(new Intent(Settings.ACTION_HOME_SETTINGS)),
                        null));
        rows.add(
                overlays.valueRow(
                        list,
                        "App permissions",
                        () -> "Open",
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
        code.setContentDescription("QR code for " + HOME_URL);
        card.addView(code, ui.pos(148, 148, 12, 12));
        o.addView(card, ui.pos(172, 172, 690, 130));
        TextView caption =
                ui.text(
                        "Scan it to see how, or open\n" + HOME_URL.replace("https://", ""),
                        12,
                        Theme.white(0xC7),
                        "sans-serif");
        caption.setGravity(Gravity.CENTER_HORIZONTAL);
        caption.setSingleLine(false);
        caption.setLineSpacing(ui.px(3), 1);
        o.addView(caption, ui.pos(240, 40, 656, 312));
        TextView script =
                ui.text("From a computer:  ./shangos.sh wizard", 12, Theme.white(0x99), "sans-serif");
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
                ui.text(activity.getString(R.string.app_name), Metrics.CAPTION, Theme.white(0xCC), "sans-serif-medium"),
                ui.pos(200, 18, 50, 30));
        TextView counter =
                ui.text((current + 1) + " of " + count, Metrics.CAPTION, Theme.white(0x99), "sans-serif-medium");
        counter.setGravity(Gravity.RIGHT);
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
            case WELCOME:
                return "Welcome to " + activity.getString(R.string.app_name);
            case LOOK:
                return "Pick a wallpaper";
            case PERFORMANCE:
                return "Made to fit your TV";
            case PRIVACY:
                return "Your privacy";
            case STYLE:
                return "How should Home look?";
            case LAYOUT:
                return "How big should the tiles be?";
            case NAMES:
                return "Names, and where your apps live";
            case HOME_ROW:
                return "Which apps belong on Home?";
            case EXTRAS:
                return HomeStyle.content(prefs.homeStyle())
                        ? "The screen saver"
                        : "Widgets and the screen saver";
            case PLACE:
                return "Where is this TV?";
            case PERMISSIONS:
                return "Optional permissions";
            default:
                return "Make it your home screen";
        }
    }

    private String body(int step) {
        switch (step) {
            case WELCOME:
                return "A calm, fast home screen with no ads, no sponsored rows and no tracking."
                        + " This takes about a minute, every step can be skipped, and everything"
                        + " can be changed later in Settings.";
            case LOOK:
                return "Pick the picture behind Home from the list. Change it any time in Settings.";
            case PERFORMANCE:
                return "It checked this TV: "
                        + Hardware.describe(activity)
                        + ". "
                        + recommendation(Hardware.detect(activity))
                        + " Auto follows that advice; Quality and Light override it. You can change"
                        + " it any time in Settings.";
            case PRIVACY:
                return Flavor.NETWORK
                        ? "It works fully offline. Only two optional features use the internet, and"
                                + " both can be turned off here. Nothing else ever leaves this TV."
                        : "This build has no internet permission at all, so the system blocks every"
                                + " connection. There is nothing to configure here.";
            case STYLE:
                return HomeStyle.about()
                        + " You can switch any time in Settings, Appearance, Home style.";
            case LAYOUT:
                return "Compact fits 6 apps in a row, Comfortable 5, Cozy 4 (larger and more spaced"
                        + " out, for big screens or sitting far away). Home starts again with the"
                        + " new size when this guide closes.";
            case NAMES:
                return "Names under the tiles show on the selected app, or on every app. All apps"
                        + " can sit below Home (press Down on the last row) or on a tab of their"
                        + " own; changing that starts Home again when this guide closes.";
            case HOME_ROW:
                return "Choose the apps you open most, in the order you want them. Skip it to keep"
                        + " every app. \"Hide the others\" takes the rest off Home; they stay in"
                        + " the list of all apps.";
            case EXTRAS:
                if (HomeStyle.content(prefs.homeStyle()))
                    return "The screen saver is your wallpaper drifting slowly under a large clock;"
                            + " many TVs only let a computer choose it.";
                return "Choose which widgets sit above your apps, and whether Home is widgets and"
                        + " one row or two rows of apps. The screen saver is your wallpaper"
                        + " drifting slowly under a large clock; many TVs only let a computer choose it.";
            case PLACE:
                return "Choose your city for the weather and the sunrise from a list built into the"
                        + " app: nothing is looked up and nothing leaves this TV. Skip it to use the main city"
                        + " of the TV's time zone. You can change it in Settings.";
            case PERMISSIONS:
                return "Each one switches on a feature of Home, and none is required. They are"
                        + " asked for one at a time, and you can take any of them back in"
                        + " Settings, Privacy.";
            default:
                return isHome(activity)
                        ? "All set: this is the app your Home button opens."
                        : "Not yet. Open Home screen below if your TV offers a choice. If it does"
                                + " not, scan the code: the page shows how to do it from a phone"
                                + " and a computer. It is reversible.";
        }
    }

    private static String recommendation(Hardware.Tier tier) {
        switch (tier) {
            case LIGHT:
                return "A still wallpaper keeps it quick and cool, so Light is recommended.";
            case QUALITY:
                return "It has room to spare, so slow gliding light behind Home is on.";
            default:
                return "It can afford slow gliding light behind Home, kept gentle.";
        }
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(activity);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }
}
