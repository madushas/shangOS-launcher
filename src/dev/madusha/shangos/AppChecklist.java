package dev.madusha.shangos;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Full-screen D-pad checklist of installed apps, shared by Kids allowed apps and adult per-app
 * locks. Rows show their current checkmark; OK toggles and saves immediately without rebuilding
 * the list, so scroll and focus stay put. Back or Save closes and returns focus to the opener.
 */
final class AppChecklist {
    private AppChecklist() {}

    static void open(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Overlays overlays,
            String profileId,
            boolean kidAllowed,
            Runnable onDone) {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        Profiles.Profile profile = Profiles.find(prefs.profiles(), profileId);
        String name =
                profile == null
                        ? ui.string(R.string.profile_settings_this_profile)
                        : Profiles.displayName(profile, ui);
        Set<String> selected =
                new LinkedHashSet<>(kidAllowed ? prefs.kidAllowed(profileId) : prefs.lockedApps(profileId));
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlays.onCancel(
                () -> {
                    if (onDone != null) onDone.run();
                });

        TextView heading =
                ui.line(
                        kidAllowed
                                ? ui.string(R.string.checklist_allowed_title, name)
                                : ui.string(R.string.checklist_locked_title),
                        32,
                        Theme.WHITE,
                        "sans-serif-medium");
        o.addView(heading, ui.pos(780, 44, 48, 26));
        overlays.announce(heading.getText());
        o.addView(
                ui.line(
                        kidAllowed
                                ? ui.string(R.string.checklist_allowed_subtitle, name)
                                : ui.string(R.string.checklist_locked_subtitle, name),
                        13,
                        Theme.textWhite(0xC7),
                        "sans-serif"),
                ui.pos(864, 20, 49, 72));

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        list.setPadding(ui.px(4), ui.px(4), ui.px(4), ui.px(10));
        scroll.addView(list);
        o.addView(scroll, ui.pos(544, 368, 40, 106));

        ArrayList<App> apps = new ArrayList<>();
        for (App app : repo.apps()) {
            if (app == null || app.pkg == null) continue;
            if (kidAllowed
                    && profile != null
                    && profile.hidden != null
                    && profile.hidden.contains(app.pkg)) continue;
            apps.add(app);
        }
        apps.sort(
                Comparator.comparing(
                        app -> AppOrder.label(prefs, app).toLowerCase(java.util.Locale.ROOT)));
        View first = null;
        int index = 0;
        for (App app : apps) {
            final String pkg = app.pkg;
            final String label = AppOrder.label(prefs, app);
            TextView row = ui.line("", Metrics.BODY, Theme.WHITE, "sans-serif-medium");
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.px(18), 0, ui.px(18), 0);
            ui.focus(row);
            final int at = index++;
            Runnable paint =
                    () -> {
                        boolean focused = row.hasFocus();
                        boolean checked = selected.contains(pkg);
                        row.setBackground(
                                focused
                                        ? ui.shape(Theme.PANEL_FOCUS, Metrics.CONTROL)
                                        : null);
                        row.setTextColor(focused ? Theme.PANEL_FOCUS_INK : Theme.WHITE);
                        row.setText((checked ? "\u2713  " : "    ") + label);
                        row.setContentDescription(
                                ui.string(
                                        checked
                                                ? R.string.checklist_row_selected
                                                : R.string.checklist_row_unselected,
                                        label));
                    };
            paint.run();
            row.setOnFocusChangeListener(
                    (v, focused) -> {
                        paint.run();
                        if (focused) {
                            row.animate().cancel();
                            float s = 1.015f;
                            row.setScaleX(s);
                            row.setScaleY(s);
                        } else {
                            row.setScaleX(1f);
                            row.setScaleY(1f);
                        }
                    });
            row.setOnClickListener(
                    v -> {
                        if (selected.contains(pkg)) selected.remove(pkg);
                        else selected.add(pkg);
                        if (kidAllowed) prefs.setKidAllowed(profileId, selected);
                        else prefs.setLockedApps(profileId, selected);
                        paint.run();
                    });
            LinearLayout.LayoutParams lp =
                    new LinearLayout.LayoutParams(-1, ui.px(Overlays.CHOICE_H));
            lp.bottomMargin = ui.px(Overlays.CHOICE_GAP);
            list.addView(row, lp);
            if (first == null) first = row;
        }
        if (apps.isEmpty()) {
            list.addView(
                    ui.text(
                            R.string.checklist_empty,
                            Metrics.BODY,
                            Theme.textWhite(0xC7),
                            "sans-serif"));
        }

        FrameLayout card = new FrameLayout(activity);
        card.setBackground(ui.shape(Theme.white(0x1A), Metrics.CARD));
        o.addView(card, ui.pos(300, 258, 610, 108));
        card.addView(
                ui.text(
                        kidAllowed
                                ? ui.string(R.string.checklist_card_kids_title)
                                : ui.string(R.string.checklist_locked_title),
                        17,
                        Theme.WHITE,
                        "sans-serif-medium"),
                ui.pos(260, 24, 20, 18));
        TextView body =
                ui.text(
                        kidAllowed
                                ? ui.string(R.string.checklist_kids_about)
                                : ui.string(
                                        R.string.checklist_locked_about,
                                        ui.string(R.string.pin_help)),
                        12.5f,
                        Theme.textWhite(0xC7),
                        "sans-serif");
        body.setSingleLine(false);
        body.setLineSpacing(ui.px(3), 1);
        card.addView(body, ui.pos(260, 204, 20, 46));
        o.addView(
                ui.text(R.string.checklist_hint, 12, Theme.textWhite(0x80), "sans-serif"),
                ui.pos(400, 16, 49, 484));

        TextView save =
                ui.line(R.string.common_save, Metrics.BODY, Theme.WHITE, "sans-serif-medium");
        save.setGravity(Gravity.CENTER);
        ui.focus(save);
        save.setContentDescription(ui.string(R.string.checklist_save_description));
        Runnable paintSave =
                () -> {
                    boolean focused = save.hasFocus();
                    save.setBackground(
                            ui.shape(
                                    focused ? Theme.PANEL_FOCUS : Theme.BUTTON_MAIN,
                                    Overlays.BUTTON_H / 2f));
                    save.setTextColor(focused ? Theme.PANEL_FOCUS_INK : Theme.WHITE);
                };
        save.setOnFocusChangeListener((v, focused) -> paintSave.run());
        paintSave.run();
        save.setOnClickListener(
                v -> {
                    overlays.close(false);
                    if (onDone != null) onDone.run();
                });
        o.addView(save, ui.pos(150, Overlays.BUTTON_H, 762, 462));

        final View focus = first != null ? first : save;
        overlays.post(
                () -> {
                    if (overlays.isCurrent(o)
                            && focus.isAttachedToWindow()
                            && focus.getVisibility() == View.VISIBLE) focus.requestFocus();
                });
    }
}
