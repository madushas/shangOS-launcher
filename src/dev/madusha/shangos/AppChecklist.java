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
        String name = profile == null ? "this profile" : profile.name;
        Set<String> selected =
                new LinkedHashSet<>(kidAllowed ? prefs.kidAllowed(profileId) : prefs.lockedApps(profileId));
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlays.onCancel(
                () -> {
                    if (onDone != null) onDone.run();
                });

        o.addView(
                ui.line(
                        kidAllowed ? "Allowed apps for " + name : "Locked apps",
                        32,
                        Theme.WHITE,
                        "sans-serif-medium"),
                ui.pos(780, 44, 48, 26));
        o.addView(
                ui.line(
                        kidAllowed
                                ? "Choose the apps " + name + " can see and open. OK toggles."
                                : "Choose apps that ask for " + name + "'s PIN before opening."
                                        + " OK toggles.",
                        13,
                        Theme.white(0xC7),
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
                                label + (checked ? ", selected" : ", not selected"));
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
                            "No installed apps found.",
                            Metrics.BODY,
                            Theme.white(0xC7),
                            "sans-serif"));
        }

        FrameLayout card = new FrameLayout(activity);
        card.setBackground(ui.shape(Theme.white(0x1A), Metrics.CARD));
        o.addView(card, ui.pos(300, 258, 610, 108));
        card.addView(
                ui.text(
                        kidAllowed ? "Kids mode" : "Locked apps",
                        17,
                        Theme.WHITE,
                        "sans-serif-medium"),
                ui.pos(260, 24, 20, 18));
        TextView body =
                ui.text(
                        kidAllowed
                                ? "A kid profile sees and opens only the apps checked here. Hidden"
                                        + " apps are not listed and stay hidden. Its Home, folders"
                                        + " and app lists show the same list.\n\nKids mode limits"
                                        + " this launcher only; Android, other launchers or ADB can"
                                        + " bypass it."
                                : "A locked app asks for this profile's PIN when opened. If no"
                                        + " PIN is set, set one in Settings \u2192 Profile first."
                                        + " Locks apply to adult profiles only; kids are bounded"
                                        + " by their allowed apps.\n\n" + PinPad.HELP,
                        12.5f,
                        Theme.white(0xC7),
                        "sans-serif");
        body.setSingleLine(false);
        body.setLineSpacing(ui.px(3), 1);
        card.addView(body, ui.pos(260, 204, 20, 46));
        o.addView(
                ui.text("Back saves and closes", 12, Theme.white(0x80), "sans-serif"),
                ui.pos(400, 16, 49, 484));

        TextView save = ui.line("Save", Metrics.BODY, Theme.WHITE, "sans-serif-medium");
        save.setGravity(Gravity.CENTER);
        ui.focus(save);
        save.setContentDescription("Save and close");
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
