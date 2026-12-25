package dev.madusha.shangos;

import android.app.Activity;
import android.view.View;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * The Quick panel (0.9.2): one full-screen overlay over {@link Overlays} built from the pure
 * {@link QuickActions} catalogue. Focus starts on the first action, OK runs it, Back closes and
 * returns focus to the opener (or Home's first tile when the opener is hidden by Movie night).
 * Inputs reuses {@link InputsWidget} discovery and switching; Screen saver uses
 * {@link ScreenSaverSettings}; Settings opens the Settings page; Switch profile closes the panel
 * and opens the real {@link ProfileSwitch} through {@code Navigator.switchProfile}.
 */
final class QuickPanel {
    interface Host {
        boolean movieNightActive();

        /** Toggles Movie night, applies dim/chrome, and returns the new state. */
        boolean toggleMovieNight();

        boolean switchProfileAvailable();

        /** Returns true when the profile switch screen opened; false when unavailable. */
        boolean switchProfile();

        void openSettings();

        /** Safe focus when the opener is hidden (the top bar is off during Movie night). */
        void focusFirst();
    }

    private final Activity activity;
    private final Ui ui;
    private final Overlays overlays;
    private final ScreenSaverSettings screenSaver;
    private final Host host;

    private boolean active;
    private FrameLayout overlay;
    private ArrayList<InputsWidget.Input> inputs;
    private TextView infoTitle, infoBody;

    QuickPanel(
            Activity activity,
            Ui ui,
            Overlays overlays,
            ScreenSaverSettings screenSaver,
            Host host) {
        this.activity = activity;
        this.ui = ui;
        this.overlays = overlays;
        this.screenSaver = screenSaver;
        this.host = host;
    }

    /** Opens the panel; a no-op while another overlay is open or it is already open. */
    void open() {
        if (QuickActions.isPanelOpen(active, overlays.isCurrent(overlay))) return;
        if (active) detach();
        if (overlays.isOpen()) return;
        ArrayList<InputsWidget.Input> discovered = InputsWidget.list(activity);
        ArrayList<QuickActions.Action> actions =
                QuickActions.actions(
                        discovered.size(),
                        host.switchProfileAvailable(),
                        host.movieNightActive());
        active = true;
        inputs = discovered;
        // A sheet on the end side: Home stays in view, dimmed.
        FrameLayout o = overlays.open(Theme.black(0x66));
        overlays.announce(ui.stringName(QuickActions.TITLE));
        overlay = o;
        overlays.onCancel(this::cancel);
        FrameLayout sheet = new FrameLayout(activity);
        sheet.setBackground(ui.shape(Theme.panel(ui.oled()), Metrics.CARD));
        sheet.setClipChildren(false);
        o.addView(sheet, ui.pos(368, 516, 572, 12));
        TextView title =
                ui.line(ui.stringName(QuickActions.TITLE), Metrics.TITLE, Theme.WHITE, "sans-serif-medium");
        sheet.addView(title, ui.pos(320, 30, 28, 22));
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setTag(Overlays.STACKED);
        sheet.addView(list, ui.pos(336, 324, 16, 66));
        infoTitle = ui.line("", Metrics.BODY, Theme.WHITE, "sans-serif-medium");
        sheet.addView(infoTitle, ui.pos(312, 22, 28, 398));
        infoBody = ui.text("", Metrics.CAPTION, Theme.textWhite(0xC7), "sans-serif");
        infoBody.setMaxLines(3);
        infoBody.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sheet.addView(infoBody, ui.pos(312, 56, 28, 424));
        if (feedbackMotion()) {
            sheet.setTranslationX(ui.px(ui.rtl() ? -48 : 48));
            sheet.animate().translationX(0).setDuration(260).setInterpolator(Motion.EASE).start();
        }
        View first = null;
        for (QuickActions.Action action : actions) {
            final String label = ui.stringName(action.labelKey);
            final String detail = ui.stringName(action.detailKey);
            View row =
                    overlays.valueRow(
                            list,
                            label,
                            () -> actionValue(action),
                            () -> run(action),
                            () -> info(label, detail));
            if (first == null) first = row;
        }
        if (!actions.isEmpty()) {
            info(ui.stringName(actions.get(0).labelKey), ui.stringName(actions.get(0).detailKey));
        }
        sheet.addView(
                ui.text(R.string.common_back_to_close, Metrics.CAPTION, Theme.textWhite(0x80), "sans-serif"),
                ui.pos(312, 18, 28, 488));
        final View target = first;
        final FrameLayout opened = o;
        overlays.post(
                () -> {
                    if (active
                            && overlay == opened
                            && overlays.isCurrent(opened)
                            && target != null
                            && target.isAttachedToWindow()) target.requestFocus();
                });
    }

    private boolean feedbackMotion() {
        return android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    private String actionValue(QuickActions.Action action) {
        if (action.valueCount >= 0)
            return ui.pluralName(action.valueKey, action.valueCount, action.valueCount);
        return ui.stringName(action.valueKey);
    }

    private void info(String title, String body) {
        if (infoTitle != null) infoTitle.setText(title);
        if (infoBody != null) infoBody.setText(body);
    }

    private void run(QuickActions.Action action) {
        if (!active || action == null) return;
        if (QuickActions.INPUTS.equals(action.id)) {
            pickInput();
        } else if (QuickActions.SCREEN_SAVER.equals(action.id)) {
            openScreenSaver();
        } else if (QuickActions.MOVIE_NIGHT.equals(action.id)) {
            toggleMovieNight();
        } else if (QuickActions.SETTINGS.equals(action.id)) {
            openSettings();
        } else if (QuickActions.SWITCH_PROFILE.equals(action.id)) {
            switchProfile();
        }
    }

    private void pickInput() {
        final ArrayList<InputsWidget.Input> list =
                inputs == null ? new ArrayList<>() : new ArrayList<>(inputs);
        if (list.isEmpty()) return;
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) names[i] = list.get(i).name;
        detach();
        overlays.menu(
                ui.string(R.string.quick_inputs_menu_title),
                names,
                -1,
                choice -> {
                    if (choice < 0 || choice >= list.size()) return;
                    InputsWidget.launch(
                            activity,
                            list.get(choice),
                            intent -> {
                                try {
                                    activity.startActivity(intent, Motion.instant(activity));
                                } catch (RuntimeException e) {
                                    Toast.makeText(
                                                    activity,
                                                    R.string.quick_toast_unavailable,
                                                    Toast.LENGTH_SHORT)
                                            .show();
                                }
                            });
                });
    }

    private void openScreenSaver() {
        detach();
        overlays.close(false);
        screenSaver.openQuick();
    }

    private void toggleMovieNight() {
        final FrameLayout closed = overlay;
        detach();
        host.toggleMovieNight();
        overlays.close(false);
        overlays.post(() -> focusIfLost(closed));
    }

    private void openSettings() {
        detach();
        overlays.close(false);
        host.openSettings();
    }

    private void switchProfile() {
        final FrameLayout closed = overlay;
        detach();
        overlays.close(false);
        if (!host.switchProfile()) {
            overlays.notice(
                    ui.string(R.string.quick_switch_profile_label),
                    ui.string(R.string.quick_switch_profile_unavailable));
            return;
        }
        overlays.post(() -> focusIfLost(closed));
    }

    private void cancel() {
        final FrameLayout closed = overlay;
        detach();
        overlays.post(() -> focusIfLost(closed));
    }

    private void focusIfLost(View closed) {
        if (active) return;
        View focused = activity.getCurrentFocus();
        boolean safe =
                focused != null
                        && focused.isAttachedToWindow()
                        && focused.getVisibility() == View.VISIBLE
                        && !inside(focused, closed);
        if (!safe) host.focusFirst();
    }

    private static boolean inside(View view, View ancestor) {
        if (view == null || ancestor == null) return false;
        for (ViewParent p = view.getParent(); p != null; p = p.getParent())
            if (p == ancestor) return true;
        return false;
    }

    private void detach() {
        active = false;
        overlay = null;
        inputs = null;
        infoTitle = null;
        infoBody = null;
    }

    /** True while this panel's overlay is still the one open. */
    boolean isOpen() {
        return QuickActions.isPanelOpen(active, overlays.isCurrent(overlay));
    }
}
