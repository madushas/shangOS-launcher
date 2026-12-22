package dev.madusha.shangos;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The profile switcher overlay: one D-pad row per profile with its kind (Adult/Kid) and the current
 * profile marked, plus "Manage profiles…" (adult only; Settings opens for an adult and an honest
 * notice for a kid). Back cancels and returns focus. Switching follows {@link ProfileRules}:
 * entering Kids mode verifies the current adult PIN, adult to pinned adult verifies the target
 * PIN, adult to unpinned adult switches directly, and leaving Kids mode verifies a pinned adult
 * target PIN; a kid cannot switch directly to another kid or to an unpinned adult.
 */
final class ProfileSwitch {
    interface Host {
        /** Verify {@code profileId}'s PIN, then run {@code onVerified}; {@code onCancel} reopens. */
        void verify(String profileId, String actionTitle, Runnable onVerified, Runnable onCancel);

        /** Make {@code profileId} active, stop media, clear focus and rebuild the launcher. */
        void switchTo(String profileId);

        /** Close the overlay and open Settings at the Profile row. */
        void openProfileSettings();
    }

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final Host host;
    private boolean active;
    private FrameLayout overlay;
    private final ArrayList<View> rows = new ArrayList<>();

    ProfileSwitch(Activity activity, Ui ui, Prefs prefs, Overlays overlays, Host host) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.host = host;
    }

    boolean isOpen() {
        return active && overlays.isCurrent(overlay);
    }

    /** Opens (or replaces the current overlay with) the profile list. */
    void open() {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        rows.clear();
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlay = o;
        active = true;
        overlays.onCancel(null);
        TextView title =
                ui.text(R.string.profile_switch_title, 34, Theme.WHITE, "sans-serif-medium");
        title.setLetterSpacing(-.02f);
        o.addView(title, ui.pos(500, 44, 48, 28));
        overlays.announce(title.getText());
        o.addView(
                ui.line(
                        ui.string(R.string.profile_switch_subtitle),
                        13,
                        Theme.textWhite(0xC7),
                        "sans-serif"),
                ui.pos(820, 20, 49, 76));

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        list.setPadding(ui.px(4), ui.px(4), ui.px(4), ui.px(10));
        scroll.addView(list);
        o.addView(scroll, ui.pos(510, 392, 40, 108));

        Profiles.Profile current = prefs.currentProfile();
        List<Profiles.Profile> all = prefs.profiles();
        View focus = null;
        for (Profiles.Profile p : all) {
            if (p == null) continue;
            boolean now = current != null && p.id.equals(current.id);
            String kind =
                    ui.string(
                            KidPolicy.isAdult(p)
                                    ? R.string.profile_kind_adult
                                    : R.string.profile_kind_kid);
            String rowTitle =
                    (now ? "\u2713 " : "") + Profiles.displayName(p, ui);
            String value = now ? ui.string(R.string.profile_switch_current, kind) : kind;
            View row = overlays.valueRow(list, rowTitle, () -> value, () -> choose(p.id), () -> {});
            rows.add(row);
            if (focus == null || now) focus = row;
        }
        boolean canManage = ProfileRules.canManageProfiles(current);
        View manage =
                overlays.valueRow(
                        list,
                        ui.string(R.string.profile_switch_manage),
                        () ->
                                canManage
                                        ? ui.string(R.string.profile_switch_manage_settings)
                                        : ui.string(R.string.profile_switch_manage_adult_only),
                        this::manage,
                        () -> {});
        rows.add(manage);
        if (focus == null) focus = manage;

        FrameLayout card = new FrameLayout(activity);
        card.setBackground(ui.shape(Theme.white(0x1A), Metrics.CARD));
        o.addView(card, ui.pos(340, 250, 580, 108));
        card.addView(
                ui.text(R.string.profile_switch_card_title, 17, Theme.WHITE, "sans-serif-medium"),
                ui.pos(300, 24, 20, 18));
        TextView body =
                ui.text(
                        ui.string(R.string.profile_switch_body, ui.string(R.string.pin_help)),
                        12.5f,
                        Theme.textWhite(0xC7),
                        "sans-serif");
        body.setSingleLine(false);
        body.setLineSpacing(ui.px(3), 1);
        card.addView(body, ui.pos(300, 196, 20, 48));
        o.addView(
                ui.text(R.string.common_back_to_close, 12, Theme.textWhite(0x80), "sans-serif"),
                ui.pos(300, 16, 49, 500));

        final View target = focus;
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

    private boolean hasPin(String id) {
        return PinHash.isValid(prefs.pinHash(id));
    }

    private void choose(String profileId) {
        Profiles.Profile current = prefs.currentProfile();
        Profiles.Profile target = Profiles.find(prefs.profiles(), profileId);
        if (target == null) return;
        ProfileRules.Switch action =
                ProfileRules.switchAction(
                        current, target, hasPin(current.id), hasPin(target.id));
        switch (action) {
            case NO_CHANGE:
                overlays.close(false);
                return;
            case SWITCH_DIRECT:
                host.switchTo(target.id);
                return;
            case VERIFY_CURRENT:
                host.verify(
                        current.id,
                        ui.string(
                                R.string.profile_switch_switch_to,
                                Profiles.displayName(target, ui)),
                        () -> host.switchTo(target.id),
                        this::reopenAfterCancel);
                return;
            case VERIFY_TARGET:
                host.verify(
                        target.id,
                        ui.string(
                                R.string.profile_switch_switch_to,
                                Profiles.displayName(target, ui)),
                        () -> host.switchTo(target.id),
                        this::reopenAfterCancel);
                return;
            case BLOCK_CURRENT_NO_PIN:
                overlays.notice(
                        ui.string(R.string.profile_settings_set_parent_pin_title),
                        ui.string(
                            R.string.profile_switch_block_current_no_pin,
                            Profiles.displayName(current, ui)));
                return;
            case BLOCK_KID_TO_KID:
                overlays.notice(
                        ui.string(R.string.profile_switch_block_kid_title),
                        ui.string(R.string.profile_switch_block_kid_to_kid));
                return;
            case BLOCK_TARGET_NO_PIN:
                overlays.notice(
                        ui.string(R.string.profile_switch_block_target_title),
                        ui.string(
                                R.string.profile_switch_block_target_no_pin,
                                Profiles.displayName(target, ui)));
                return;
            case BLOCKED:
            default:
                overlays.notice(
                        ui.string(R.string.profile_switch_blocked_title),
                        ui.string(R.string.profile_switch_blocked));
        }
    }

    private void reopenAfterCancel() {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        open();
    }

    private void manage() {
        Profiles.Profile current = prefs.currentProfile();
        if (!ProfileRules.canManageProfiles(current)) {
            overlays.notice(
                    ui.string(R.string.profile_settings_manage_title),
                    ui.string(R.string.profile_switch_manage_adult_only_message));
            return;
        }
        host.openProfileSettings();
    }
}
