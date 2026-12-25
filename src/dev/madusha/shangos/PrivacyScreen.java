package dev.madusha.shangos;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.SigningInfo;
import android.graphics.Color;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Locale;

/**
 * The About and Privacy screens: what the app can reach, what you allowed, and which build this is.
 */
final class PrivacyScreen {
    private static final int NETWORK_ACTIVITY_ROW = 3;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final ScreenHost host;
    /** The Settings row this screen returns to. */
    private final String settingsRow;
    private TextView infoTitle, infoBody;
    private ArrayList<View> rows;

    PrivacyScreen(
            Activity activity,
            Ui ui,
            Prefs prefs,
            Overlays overlays,
            ScreenHost host,
            String settingsRow) {
        this.settingsRow = settingsRow;
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.host = host;
    }

    static String version(Activity activity) {
        try {
            return activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0)
                    .versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** One line for Settings: what, if anything, this build may send over the network. */
    static String summary(Context context, Prefs prefs) {
        if (!Flavor.NETWORK) return context.getString(R.string.privacy_summary_no_network);
        if (prefs.offline()) return context.getString(R.string.privacy_offline_mode);
        ArrayList<String> uses = new ArrayList<>();
        if (prefs.weather()) uses.add(context.getString(R.string.privacy_use_weather));
        if (prefs.postersMode() != Prefs.POSTERS_OFF)
            uses.add(context.getString(R.string.privacy_use_posters));
        if (prefs.updateCheck()) uses.add(context.getString(R.string.privacy_use_update_check));
        if (uses.isEmpty()) return context.getString(R.string.privacy_summary_idle);
        String joined = uses.get(0);
        for (int i = 1; i < uses.size(); i++)
            joined = context.getString(R.string.privacy_summary_pair, joined, uses.get(i));
        return joined;
    }

    private TextView paragraph(String text, float size, int color) {
        TextView t = ui.text(text, size, color, "sans-serif");
        t.setLineSpacing(ui.px(4), 1);
        t.setSingleLine(false);
        return t;
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(activity);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    // ---- State of each permission ----
    boolean granted(String permission) {
        return activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressWarnings("deprecation")
    boolean usageAccess() {
        try {
            AppOpsManager ops = (AppOpsManager) activity.getSystemService(Activity.APP_OPS_SERVICE);
            return ops.checkOpNoThrow(
                            AppOpsManager.OPSTR_GET_USAGE_STATS,
                            android.os.Process.myUid(),
                            activity.getPackageName())
                    == AppOpsManager.MODE_ALLOWED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    boolean notificationAccess() {
        try {
            NotificationManager nm =
                    (NotificationManager) activity.getSystemService(Activity.NOTIFICATION_SERVICE);
            return nm.isNotificationListenerAccessGranted(
                    new ComponentName(activity, MediaListener.class));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * SHA-256 of the certificate this build is signed with, as apksigner prints it: compare it with
     * the fingerprint published for a release before trusting a sideloaded file.
     */
    private String signerSha256() {
        try {
            SigningInfo info =
                    activity.getPackageManager()
                            .getPackageInfo(
                                    activity.getPackageName(),
                                    PackageManager.GET_SIGNING_CERTIFICATES)
                            .signingInfo;
            if (info == null) return "";
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(info.getApkContentsSigners()[0].toByteArray());
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < digest.length; i++)
                s.append(i == 16 ? "\n" : i > 0 ? ":" : "")
                        .append(String.format(Locale.US, "%02X", digest[i]));
            return s.toString();
        } catch (Exception e) {
            return "";
        }
    }

    void openSystem(Intent intent) {
        try {
            activity.startActivity(intent);
        } catch (RuntimeException e) {
            Toast.makeText(activity, R.string.privacy_toast_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    String postersLabel() {
        return !Net.enabled(prefs)
                ? activity.getString(R.string.common_off)
                : posterOptions()[prefs.postersMode()];
    }

    private String[] posterOptions() {
        return new String[] {
            activity.getString(R.string.common_off),
            activity.getString(R.string.privacy_posters_wifi_short),
            activity.getString(R.string.privacy_posters_always)
        };
    }

    boolean networkAvailable() {
        if (Net.enabled(prefs)) return true;
        Toast.makeText(activity, R.string.privacy_toast_network_off, Toast.LENGTH_SHORT).show();
        return false;
    }

    /** Weather is opt-in: this flips it, naming the service when it is turned on. */
    void toggleWeather() {
        if (!networkAvailable()) return;
        boolean on = !prefs.weather();
        prefs.setWeather(on);
        if (on)
            Toast.makeText(activity, R.string.privacy_toast_weather_on, Toast.LENGTH_LONG).show();
    }

    /** The posters menu; {@code after} runs once a choice was made. */
    void pickPosters(Runnable after) {
        if (!networkAvailable()) return;
        overlays.menu(
                ui.string(R.string.privacy_row_remote_posters),
                new String[] {
                    ui.string(R.string.common_off),
                    ui.string(R.string.privacy_posters_wifi_only),
                    ui.string(R.string.privacy_posters_always)
                },
                prefs.postersMode(),
                choice -> {
                    prefs.setPostersMode(choice);
                    after.run();
                });
    }

    /** Statuses may have changed while a system settings page was open: read them again. */
    void refresh() {
        if (rows != null && overlays.isOpen()) for (View r : rows) Overlays.repaint(r);
    }

    // ---- The Privacy screen ----
    private void info(String title, String body) {
        if (infoTitle != null) {
            infoTitle.setText(title);
            infoBody.setText(body);
        }
    }

    /**
     * Everything this app can reach, in one place: the network, the three optional features, each
     * permission with its state, and the fingerprint of this build. OK on a row changes it or opens
     * the matching system screen.
     */
    void show(int focusRow) {
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlays.onCancel(() -> host.backToSettings(settingsRow));
        TextView title = ui.text(R.string.privacy_title, 34, Color.WHITE, "sans-serif-medium");
        overlays.announce(title.getText());
        title.setLetterSpacing(-.02f);
        o.addView(title, ui.pos(500, 44, 48, 32));
        o.addView(
                ui.line(
                        ui.string(
                                Flavor.NETWORK
                                        ? R.string.privacy_subtitle_network
                                        : R.string.privacy_subtitle_offline_build),
                        13,
                        Theme.textWhite(0xC7),
                        "sans-serif"),
                ui.pos(820, 20, 49, 80));
        LinearLayout list = column();
        list.setClipChildren(false);
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.addView(list, new ScrollView.LayoutParams(-1, -2));
        o.addView(scroll, ui.pos(500, 370, 40, 116));
        FrameLayout card = new FrameLayout(activity);
        card.setBackground(ui.shape(Theme.white(0x1A), Metrics.CARD));
        o.addView(card, ui.pos(352, 360, 560, 122));
        infoTitle = ui.text("", 19, Color.WHITE, "sans-serif-medium");
        card.addView(infoTitle, ui.pos(316, 26, 18, 18));
        infoBody = paragraph("", 13, Theme.textWhite(0xC7));
        card.addView(infoBody, ui.pos(316, 300, 18, 56));

        rows = new ArrayList<>();
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_network),
                        () ->
                                !Flavor.NETWORK
                                        ? ui.string(R.string.privacy_network_value_none)
                                        : prefs.offline()
                                                ? ui.string(R.string.privacy_offline_mode)
                                                : ui.string(R.string.common_allowed),
                        () -> {
                            if (!Flavor.NETWORK) {
                                Toast.makeText(
                                                activity,
                                                R.string.privacy_toast_no_network_permission,
                                                Toast.LENGTH_SHORT)
                                        .show();
                                return;
                            }
                            prefs.setOffline(!prefs.offline());
                        },
                        () ->
                                info(
                                        ui.string(R.string.privacy_row_network),
                                        ui.string(
                                                Flavor.NETWORK
                                                        ? R.string.privacy_info_network
                                                        : R.string
                                                                .privacy_info_network_offline_build))));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_weather),
                        () ->
                                Net.weatherEnabled(prefs)
                                        ? ui.string(R.string.common_on)
                                        : ui.string(R.string.common_off),
                        this::toggleWeather,
                        () ->
                                info(
                                        ui.string(R.string.privacy_row_weather),
                                        ui.string(R.string.privacy_info_weather))));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_remote_posters),
                        this::postersLabel,
                        () -> pickPosters(() -> host.post(() -> show(2))),
                        () ->
                                info(
                                        ui.string(R.string.privacy_row_remote_posters),
                                        ui.string(R.string.privacy_info_remote_posters))));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_network_activity),
                        () -> NetReceipt.summaryOf(ui, prefs.netReceipt()),
                        this::showNetworkActivity,
                        () ->
                                info(
                                        ui.string(R.string.privacy_row_network_activity),
                                        ui.string(R.string.privacy_info_network_activity))));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_up_next_access),
                        () ->
                                granted("android.permission.READ_TV_LISTINGS")
                                        ? ui.string(R.string.common_allowed)
                                        : ui.string(R.string.common_not_allowed),
                        () ->
                                openSystem(
                                        new Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.parse("package:" + activity.getPackageName()))),
                        () ->
                                info(
                                        ui.string(R.string.privacy_row_up_next_access),
                                        ui.string(R.string.privacy_info_up_next_access))));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_usage_access),
                        () ->
                                usageAccess()
                                        ? ui.string(R.string.common_allowed)
                                        : ui.string(R.string.common_not_allowed),
                        () -> openSystem(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)),
                        () ->
                                info(
                                        ui.string(R.string.privacy_row_usage_access),
                                        ui.string(R.string.privacy_info_usage_access))));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_notification_access),
                        () ->
                                notificationAccess()
                                        ? ui.string(R.string.common_allowed)
                                        : ui.string(R.string.common_not_allowed),
                        () ->
                                openSystem(
                                        new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)),
                        () ->
                                info(
                                        ui.string(R.string.privacy_row_notification_access),
                                        ui.string(R.string.privacy_info_notification_access))));
        rows.add(
                overlays.valueRow(
                        list,
                        ui.string(R.string.privacy_row_this_build),
                        () -> version(activity),
                        () -> {},
                        () ->
                                info(
                                        ui.string(R.string.privacy_row_this_build),
                                        activity.getString(
                                                R.string.privacy_info_this_build,
                                                signerSha256()))));
        o.addView(
                ui.text(R.string.common_back_to_close, 12, Theme.textWhite(0x80), "sans-serif"),
                ui.pos(300, 16, 49, 500));
        host.post(() -> rows.get(Math.max(0, Math.min(rows.size() - 1, focusRow))).requestFocus());
    }

    /**
     * The bounded recent network receipt: time, host, kind and outcome per entry, plain-language
     * outcome meanings, and Clear. Back returns to the Privacy screen with the row selected.
     */
    private void showNetworkActivity() {
        NetReceipt receipt = NetReceipt.parse(prefs.netReceipt());
        ArrayList<NetReceipt.Entry> entries = new ArrayList<>(receipt.entries());
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlays.onCancel(() -> show(NETWORK_ACTIVITY_ROW));
        TextView title =
                ui.text(R.string.privacy_activity_title, 34, Color.WHITE, "sans-serif-medium");
        overlays.announce(title.getText());
        title.setLetterSpacing(-.02f);
        o.addView(title, ui.pos(500, 44, 48, 24));
        TextView intro =
                paragraph(ui.string(R.string.privacy_activity_intro), 13, Theme.textWhite(0xC7));
        o.addView(intro, ui.pos(864, 72, 48, 68));
        if (entries.isEmpty()) {
            o.addView(
                    ui.text(R.string.privacy_activity_empty, 16, Theme.textWhite(0xD9), "sans-serif"),
                    ui.pos(400, 24, 48, 180));
        } else {
            int firstColumn = Math.min(15, entries.size());
            LinearLayout left = column();
            LinearLayout right = column();
            o.addView(left, ui.pos(420, 315, 48, 144));
            o.addView(right, ui.pos(420, 315, 492, 144));
            for (int i = 0; i < entries.size(); i++) {
                NetReceipt.Entry e = entries.get(i);
                String label =
                        Formats.time(activity, e.time)
                                + " · "
                                + (e.host.isEmpty()
                                        ? ui.string(R.string.privacy_activity_no_host)
                                        : e.host)
                                + " · "
                                + NetReceipt.kindLabel(ui, e.kind)
                                + " · "
                                + NetReceipt.outcomeLabel(ui, e.outcome);
                TextView row = ui.line(label, 13, Theme.textWhite(0xD9), "sans-serif");
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setContentDescription(label);
                LinearLayout target = i < firstColumn ? left : right;
                target.addView(row, new LinearLayout.LayoutParams(-1, ui.px(21)));
            }
        }
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setClipChildren(false);
        o.addView(buttons, ui.pos(300, 44, 48, 466));
        TextView clear =
                overlays.button(
                        buttons,
                        ui.string(R.string.common_clear),
                        false,
                        () -> {
                            prefs.clearNetReceipt();
                            showNetworkActivity();
                        });
        TextView hint =
                ui.text(R.string.privacy_back_to_privacy, 12, Theme.textWhite(0x80), "sans-serif");
        o.addView(hint, ui.pos(300, 16, 620, 482));
        host.post(
                () -> {
                    if (overlays.isCurrent(o) && clear.isAttachedToWindow())
                        clear.requestFocus();
                });
    }
}
