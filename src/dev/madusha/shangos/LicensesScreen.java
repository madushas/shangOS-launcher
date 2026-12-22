package dev.madusha.shangos;

import android.app.Activity;
import android.graphics.Color;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Open-source licences: what the app includes or uses, who made it, under which licence, and the
 * full text.
 */
final class LicensesScreen {
    private final Activity activity;
    private final Ui ui;
    private final Overlays overlays;
    private final ScreenHost host;
    /** The Settings row this screen returns to. */
    private final String settingsRow;
    private TextView infoTitle, infoBody;

    LicensesScreen(
            Activity activity, Ui ui, Overlays overlays, ScreenHost host, String settingsRow) {
        this.activity = activity;
        this.ui = ui;
        this.overlays = overlays;
        this.host = host;
        this.settingsRow = settingsRow;
    }

    /** The list; {@code focusRow} is the credit to select. */
    void show(int focusRow) {
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlays.onCancel(() -> host.backToSettings(settingsRow));
        TextView title = ui.text(R.string.licences_title, 34, Color.WHITE, "sans-serif-medium");
        overlays.announce(title.getText());
        title.setLetterSpacing(-.02f);
        o.addView(title, ui.pos(700, 44, 48, 32));
        o.addView(
                ui.line(
                        R.string.licences_subtitle,
                        13,
                        Theme.textWhite(0xC7),
                        "sans-serif"),
                ui.pos(860, 20, 49, 80));
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        o.addView(list, ui.pos(500, 370, 40, 116));
        FrameLayout card = new FrameLayout(activity);
        card.setBackground(ui.shape(Theme.white(0x1A), Metrics.CARD));
        o.addView(card, ui.pos(352, 360, 560, 122));
        infoTitle = ui.text("", 19, Color.WHITE, "sans-serif-medium");
        card.addView(infoTitle, ui.pos(316, 26, 18, 18));
        infoBody = ui.text("", 13, Theme.textWhite(0xC7), "sans-serif");
        infoBody.setSingleLine(false);
        infoBody.setLineSpacing(ui.px(4), 1);
        card.addView(infoBody, ui.pos(316, 290, 18, 56));
        View[] rows = new View[Credits.ALL.length];
        for (int i = 0; i < rows.length; i++) {
            final int index = i;
            final Credits.Credit credit = Credits.ALL[i];
            String name = ui.string(credit.name);
            rows[i] =
                    overlays.valueRow(
                            list,
                            name,
                            () -> credit.spdx,
                            () -> fullText(credit, index),
                            () -> {
                                infoTitle.setText(name);
                                infoBody.setText(
                                        ui.string(
                                                R.string.licences_info,
                                                ui.string(credit.use),
                                                ui.string(credit.author),
                                                credit.url));
                            });
        }
        o.addView(
                ui.text(R.string.common_back_to_close, 12, Theme.textWhite(0x80), "sans-serif"),
                ui.pos(300, 16, 49, 500));
        host.post(() -> rows[Math.max(0, Math.min(rows.length - 1, focusRow))].requestFocus());
    }

    /** One licence in full, scrolled with Up and Down. */
    private void fullText(Credits.Credit credit, int index) {
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlays.onCancel(() -> host.post(() -> show(index)));
        TextView title =
                ui.line(
                        R.string.licences_full_title,
                        26,
                        Color.WHITE,
                        "sans-serif-medium",
                        ui.string(credit.name),
                        credit.spdx);
        overlays.announce(title.getText());
        o.addView(title, ui.pos(860, 34, 48, 30));
        ScrollView scroll = new ScrollView(activity);
        scroll.setFocusable(true);
        scroll.setFocusableInTouchMode(true);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setBackground(ui.shape(Theme.white(0x14), 18));
        scroll.setPadding(ui.px(20), ui.px(16), ui.px(20), ui.px(16));
        scroll.setClipToPadding(false);
        scroll.setContentDescription(
                ui.string(R.string.licences_scroll_description, ui.string(credit.name)));
        TextView text = ui.text(read(credit.text), 12, Theme.textWhite(0xD9), "sans-serif");
        text.setSingleLine(false);
        text.setLineSpacing(ui.px(3), 1);
        scroll.addView(text);
        o.addView(scroll, ui.pos(864, 392, 48, 84));
        o.addView(
                ui.text(R.string.licences_scroll_hint, 12, Theme.textWhite(0x80), "sans-serif"),
                ui.pos(500, 16, 49, 500));
        host.post(scroll::requestFocus);
    }

    private String read(int rawResource) {
        try (InputStream in = activity.getResources().openRawResource(rawResource)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        } catch (IOException | RuntimeException e) {
            return ui.string(R.string.licences_unreadable);
        }
    }
}
