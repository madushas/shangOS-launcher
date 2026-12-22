package dev.madusha.shangos;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Name, version, one paragraph about the app, and the way on to Privacy and Licences. */
final class AboutScreen {
    private final Activity activity;
    private final Ui ui;
    private final Overlays overlays;
    private final ScreenHost host;
    private final PrivacyScreen privacy;
    private final LicensesScreen licences;
    private final WhatsNew whatsNew;

    AboutScreen(
            Activity activity,
            Ui ui,
            Overlays overlays,
            ScreenHost host,
            PrivacyScreen privacy,
            LicensesScreen licences,
            WhatsNew whatsNew) {
        this.activity = activity;
        this.ui = ui;
        this.overlays = overlays;
        this.host = host;
        this.privacy = privacy;
        this.licences = licences;
        this.whatsNew = whatsNew;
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

    void show() {
        String name = activity.getString(R.string.app_name);
        FrameLayout o = overlays.open(Theme.SCRIM);
        overlays.announce(name);
        FrameLayout panel = overlays.panel(o, 560, 400);
        ImageView icon = new ImageView(activity);
        icon.setImageDrawable(activity.getDrawable(R.mipmap.app_icon));
        panel.addView(icon, ui.pos(64, 64, 26, 24));
        panel.addView(
                ui.text(name, 26, Color.WHITE, "sans-serif-medium"), ui.pos(400, 34, 106, 30));
        String build =
                ui.string(
                        Flavor.NETWORK
                                ? (Flavor.DEBUG
                                        ? R.string.about_build_version_debug
                                        : R.string.about_build_version)
                                : (Flavor.DEBUG
                                        ? R.string.about_build_version_offline_debug
                                        : R.string.about_build_version_offline),
                        version(activity));
        panel.addView(
                ui.text(build, 14, Theme.textWhite(0xB3), "sans-serif"), ui.pos(400, 20, 107, 66));
        panel.addView(
                paragraph(ui.string(R.string.about_description), 14, Theme.textWhite(0xD9)),
                ui.pos(500, 62, 27, 110));
        panel.addView(
                paragraph(ui.string(R.string.about_licence), 13, Theme.textWhite(0xB3)),
                ui.pos(500, 54, 27, 182));
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setClipChildren(false);
        panel.addView(buttons, ui.pos(500, 96, 26, 282));
        LinearLayout left = column(), right = column();
        buttons.addView(left, new LinearLayout.LayoutParams(ui.px(200), -1));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(ui.px(200), -1);
        gap.setMarginStart(ui.px(10));
        buttons.addView(right, gap);
        overlays.row(left, ui.string(R.string.whats_new_title), false, whatsNew::show);
        overlays.row(left, ui.string(R.string.about_privacy), false, () -> privacy.show(0));
        overlays.row(right, ui.string(R.string.about_licences), false, () -> licences.show(0));
        TextView done =
                overlays.row(
                        right, ui.string(R.string.common_done), false, () -> overlays.close(false));
        done.setGravity(Gravity.CENTER);
        host.post(done::requestFocus);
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
        c.setClipChildren(false); // a focused row grows a little
        return c;
    }
}
