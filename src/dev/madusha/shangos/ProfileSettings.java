package dev.madusha.shangos;

import android.app.Activity;
import android.widget.FrameLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * Settings, System: Profile. Shows the current profile and opens its menu: Switch profile, Enter
 * or Leave Kids mode, Manage profiles (add adult/kid, rename, delete, choose a kid profile's
 * allowed apps), Set/Change PIN and Remove PIN for the current profile, and honest help. PINs are
 * hashed off the main thread via {@link PinHash}; removal verifies the current PIN through
 * {@link ProfileGate}. The existing Appearance "Your name" row edits the greeting of the active
 * profile through {@link Prefs}.
 */
final class ProfileSettings {
    interface Host {
        AppRepo repo();

        void openSwitch();

        void verify(String profileId, String actionTitle, Runnable onVerified, Runnable onCancel);

        void switchTo(String profileId);

        /** Rebuild the launcher after the active profile was deleted or changed. */
        void recreate();

        /** Rebuild Settings with the Profile row selected (after a rename). */
        void reloadSettingsRow();

        /** The profile list changed (added/deleted): refresh the top-bar profile button. */
        void profileChanged();
    }

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final Host host;
    private final KidLimitSettings kidLimits;

    private int pinGeneration;
    private boolean pinActive;
    private FrameLayout pinOverlay;
    private PinPad pinPad;

    ProfileSettings(
            Activity activity,
            Ui ui,
            Prefs prefs,
            Overlays overlays,
            Host host,
            KidLimitSettings kidLimits) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.host = host;
        this.kidLimits = kidLimits;
    }

    String label() {
        Profiles.Profile current = prefs.currentProfile();
        return KidPolicy.isKid(current)
                ? ui.string(
                        R.string.profile_settings_label_kid,
                        Profiles.displayName(current, ui))
                : Profiles.displayName(current, ui);
    }

    String about() {
        return ui.string(R.string.profile_settings_about);
    }

    void open() {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        if (!KidPolicy.canOpenSettings(prefs.currentProfile())) {
            overlays.notice(
                    ui.string(R.string.common_not_available_kids_mode),
                    ui.string(R.string.profile_settings_kids_only_adults));
            return;
        }
        final Profiles.Profile current = prefs.currentProfile();
        boolean kid = KidPolicy.isKid(current);
        boolean hasPin = PinHash.isValid(prefs.pinHash(current.id));
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        labels.add(ui.string(R.string.profile_settings_switch));
        actions.add(host::openSwitch);
        labels.add(
                kid
                        ? ui.string(R.string.profile_settings_leave_kids)
                        : ui.string(R.string.profile_settings_enter_kids));
        actions.add(this::toggleKids);
        labels.add(ui.string(R.string.profile_settings_manage));
        actions.add(this::manageMenu);
        labels.add(
                hasPin
                        ? ui.string(R.string.profile_settings_change_pin)
                        : ui.string(R.string.profile_settings_set_pin));
        actions.add(this::createPin);
        if (hasPin) {
            labels.add(ui.string(R.string.profile_settings_remove_pin));
            actions.add(this::removePin);
        }
        labels.add(ui.string(R.string.profile_settings_about_pins));
        actions.add(() ->
                overlays.notice(
                        ui.string(R.string.profile_settings_pins_notice_title), honestHelp()));
        overlays.menu(
                ui.string(
                        kid
                                ? R.string.profile_settings_menu_title_kid
                                : R.string.profile_settings_menu_title_adult,
                        Profiles.displayName(current, ui)),
                labels.toArray(new String[0]),
                -1,
                index -> {
                    if (index >= 0 && index < actions.size()) actions.get(index).run();
                });
    }

    private String honestHelp() {
        return ui.string(R.string.profile_settings_honest_help, ui.string(R.string.pin_help));
    }

    private boolean hasPin(String id) {
        return PinHash.isValid(prefs.pinHash(id));
    }

    private String profileName(String id) {
        Profiles.Profile p = Profiles.find(prefs.profiles(), id);
        return p == null
                    ? ui.string(R.string.profile_settings_this_profile)
                    : Profiles.displayName(p, ui);
    }

    // ---- Kids mode ----

    private void toggleKids() {
        Profiles.Profile current = prefs.currentProfile();
        if (KidPolicy.isKid(current)) leaveKids();
        else enterKids();
    }

    private void enterKids() {
        final Profiles.Profile current = prefs.currentProfile();
        if (!KidPolicy.isAdult(current)) {
            overlays.notice(
                    ui.string(R.string.profile_settings_enter_kids_title),
                    ui.string(R.string.profile_settings_enter_kids_unavailable));
            return;
        }
        ArrayList<String> names = new ArrayList<>();
        final ArrayList<Profiles.Profile> kids = new ArrayList<>();
        for (Profiles.Profile p : prefs.profiles())
            if (p != null && KidPolicy.isKid(p)) {
                kids.add(p);
                names.add(Profiles.displayName(p, ui));
            }
        if (kids.isEmpty()) {
            overlays.notice(
                    ui.string(R.string.profile_settings_enter_kids_title),
                    ui.string(R.string.profile_settings_no_kid_profile));
            return;
        }
        if (kids.size() == 1) {
            enterKid(current, kids.get(0));
            return;
        }
        overlays.menu(
                ui.string(R.string.profile_settings_enter_kids_title),
                names.toArray(new String[0]),
                -1,
                choice -> {
                    if (choice >= 0 && choice < kids.size()) enterKid(current, kids.get(choice));
                });
    }

    private void enterKid(Profiles.Profile current, Profiles.Profile kid) {
        ProfileRules.Switch action =
                ProfileRules.switchAction(current, kid, hasPin(current.id), hasPin(kid.id));
        if (action == ProfileRules.Switch.BLOCK_CURRENT_NO_PIN) {
            overlays.notice(
                    ui.string(R.string.profile_settings_set_parent_pin_title),
                    ui.string(
                            R.string.profile_settings_set_parent_pin_message,
                            Profiles.displayName(current, ui)));
            return;
        }
        if (action == ProfileRules.Switch.VERIFY_CURRENT) {
            host.verify(
                    current.id,
                    ui.string(
                            R.string.profile_settings_enter_kid_action,
                            Profiles.displayName(kid, ui)),
                    () -> host.switchTo(kid.id),
                    null);
            return;
        }
        if (action == ProfileRules.Switch.SWITCH_DIRECT) {
            host.switchTo(kid.id);
            return;
        }
        overlays.notice(
                ui.string(R.string.profile_settings_enter_kids_title),
                ui.string(R.string.profile_settings_cant_enter_kid));
    }

    private void leaveKids() {
        final Profiles.Profile current = prefs.currentProfile();
        ArrayList<String> names = new ArrayList<>();
        final ArrayList<Profiles.Profile> adults = new ArrayList<>();
        for (Profiles.Profile p : prefs.profiles())
            if (p != null && KidPolicy.isAdult(p) && hasPin(p.id)) {
                adults.add(p);
                names.add(Profiles.displayName(p, ui));
            }
        if (adults.isEmpty()) {
            overlays.notice(
                    ui.string(R.string.profile_settings_leave_kids_title),
                    ui.string(R.string.profile_settings_leave_no_adult_pin));
            return;
        }
        if (adults.size() == 1) {
            leaveTo(current, adults.get(0));
            return;
        }
        overlays.menu(
                ui.string(R.string.profile_settings_leave_kids_title),
                names.toArray(new String[0]),
                -1,
                choice -> {
                    if (choice >= 0 && choice < adults.size())
                        leaveTo(current, adults.get(choice));
                });
    }

    private void leaveTo(Profiles.Profile current, Profiles.Profile adult) {
        ProfileRules.Switch action =
                ProfileRules.switchAction(current, adult, false, hasPin(adult.id));
        if (action == ProfileRules.Switch.VERIFY_TARGET) {
            host.verify(
                    adult.id,
                    ui.string(R.string.profile_settings_leave_kids_title),
                    () -> host.switchTo(adult.id),
                    null);
            return;
        }
        overlays.notice(
                ui.string(R.string.profile_settings_leave_kids_title),
                ui.string(
                        R.string.profile_settings_leave_ask_adult_pin,
                        Profiles.displayName(adult, ui)));
    }

    // ---- Manage profiles ----

    private void manageMenu() {
        overlays.menu(
                ui.string(R.string.profile_settings_manage_title),
                new String[] {
                    ui.string(R.string.profile_settings_add_adult),
                    ui.string(R.string.profile_settings_add_kid),
                    ui.string(R.string.profile_settings_rename),
                    ui.string(R.string.profile_settings_delete),
                    ui.string(R.string.profile_settings_kids_allowed),
                    ui.string(R.string.settings_row_kids_limits_title),
                    ui.string(R.string.common_back)
                },
                -1,
                choice -> {
                    switch (choice) {
                        case 0:
                            addProfile(Profiles.Kind.ADULT);
                            break;
                        case 1:
                            addProfile(Profiles.Kind.KID);
                            break;
                        case 2:
                            renameMenu();
                            break;
                        case 3:
                            deleteMenu();
                            break;
                        case 4:
                            kidsAllowedMenu();
                            break;
                        case 5:
                            kidLimits.open();
                            break;
                        case 6:
                            open();
                            break;
                        default:
                            break;
                    }
                });
    }

    private String[] profileLabels(List<Profiles.Profile> profiles, String activeId) {
        String[] labels = new String[profiles.size()];
        for (int i = 0; i < profiles.size(); i++) {
            Profiles.Profile p = profiles.get(i);
            String kind =
                    ui.string(
                            KidPolicy.isAdult(p)
                                    ? R.string.profile_kind_adult
                                    : R.string.profile_kind_kid);
            boolean current = p.id.equals(activeId);
            labels[i] =
                    (current ? "\u2713 " : "")
                            + ui.string(
                                    R.string.profile_settings_profile_label,
                                    Profiles.displayName(p, ui),
                                    kind);
        }
        return labels;
    }

    private void addProfile(final Profiles.Kind kind) {
        if (prefs.profiles().size() >= Profiles.MAX_PROFILES) {
            overlays.notice(
                    ui.string(R.string.profile_settings_limit_title),
                    ui.string(R.string.profile_settings_limit_message, Profiles.MAX_PROFILES));
            return;
        }
        final boolean kid = kind == Profiles.Kind.KID;
        new TextPrompt(activity, ui, overlays)
                .show(
                        ui.string(
                                kid
                                        ? R.string.profile_settings_add_kid_title
                                        : R.string.profile_settings_add_adult_title),
                        ui.string(
                                kid
                                        ? R.string.profile_settings_add_kid_message
                                        : R.string.profile_settings_add_adult_message),
                        ui.string(R.string.profile_settings_name_hint),
                        "",
                        Profiles.MAX_NAME,
                        ui.string(R.string.common_add),
                        text ->
                                ProfileRules.validProfileName(text)
                                        ? null
                                        : ui.string(R.string.profile_settings_name_error),
                        text -> {
                            String clean = ProfileRules.cleanProfileName(text);
                            String id = ProfileRules.newProfileId(prefs.profiles(), kind);
                            if (clean == null || id == null) {
                                overlays.notice(
                                        ui.string(R.string.profile_settings_add_error_title),
                                        ui.string(R.string.profile_settings_add_error));
                                return;
                            }
                            // An id can be reused after a delete: never inherit its old tile art.
                            TileArtStore.forgetProfile(activity, id);
                            boolean ok =
                                    prefs.createProfile(new Profiles.Profile(ui, id, clean, kind));
                            if (!ok) {
                                overlays.notice(
                                        ui.string(R.string.profile_settings_add_error_title),
                                        ui.string(R.string.profile_settings_add_error));
                                return;
                            }
                            // An id can be reused after a delete: never inherit its old override.
                            KidLock.forgetOverride(id);
                            host.profileChanged();
                            if (kid)
                                overlays.notice(
                                        ui.string(R.string.profile_settings_kid_added_title),
                                        ui.string(
                                                R.string.profile_settings_kid_added_message,
                                                clean));
                            else
                                overlays.notice(
                                        ui.string(R.string.profile_settings_adult_added_title),
                                        ui.string(
                                                R.string.profile_settings_adult_added_message,
                                                clean));
                        });
    }

    private void renameMenu() {
        final List<Profiles.Profile> list = new ArrayList<>(prefs.profiles());
        if (list.isEmpty()) return;
        overlays.menu(
                ui.string(R.string.profile_settings_rename_title),
                profileLabels(list, prefs.activeProfile()),
                -1,
                choice -> {
                    if (choice >= 0 && choice < list.size()) renamePrompt(list.get(choice));
                });
    }

    private void renamePrompt(final Profiles.Profile target) {
        new TextPrompt(activity, ui, overlays)
                .show(
                        ui.string(R.string.profile_settings_rename_title),
                        ui.string(
                                R.string.profile_settings_rename_message,
                                Profiles.displayName(target, ui)),
                        ui.string(R.string.profile_settings_name_hint),
                        Profiles.displayName(target, ui),
                        Profiles.MAX_NAME,
                        ui.string(R.string.common_save),
                        text ->
                                ProfileRules.validProfileName(text)
                                        ? null
                                        : ui.string(R.string.profile_settings_name_error),
                        text -> {
                            String clean = ProfileRules.cleanProfileName(text);
                            Profiles.Profile now = Profiles.find(prefs.profiles(), target.id);
                            if (clean == null || now == null) {
                                overlays.notice(
                                        ui.string(R.string.profile_settings_rename_title),
                                        ui.string(R.string.profile_settings_rename_error));
                                return;
                            }
                            if (!prefs.updateProfile(now.withName(clean))) {
                                overlays.notice(
                                        ui.string(R.string.profile_settings_rename_title),
                                        ui.string(R.string.profile_settings_rename_error));
                                return;
                            }
                            host.reloadSettingsRow();
                        });
    }

    private void deleteMenu() {
        final List<Profiles.Profile> list = new ArrayList<>(prefs.profiles());
        if (list.isEmpty()) return;
        overlays.menu(
                ui.string(R.string.profile_settings_delete_title),
                profileLabels(list, prefs.activeProfile()),
                -1,
                choice -> {
                    if (choice >= 0 && choice < list.size()) confirmDelete(list.get(choice));
                });
    }

    private void confirmDelete(final Profiles.Profile target) {
        overlays.menu(
                ui.string(
                        R.string.profile_settings_delete_confirm_title,
                        Profiles.displayName(target, ui)),
                new String[] {ui.string(R.string.common_delete), ui.string(R.string.common_cancel)},
                -1,
                choice -> {
                    if (choice != 0) return;
                    String activeBefore = prefs.activeProfile();
                    boolean ok = prefs.deleteProfile(target.id);
                    if (!ok) {
                        overlays.notice(
                                ui.string(R.string.profile_settings_delete_title),
                                ui.string(R.string.profile_settings_delete_last_adult));
                        return;
                    }
                    KidLock.forgetOverride(target.id);
                    TileArtStore.forgetProfile(activity, target.id);
                    if (target.id.equals(activeBefore)) host.recreate();
                    else host.reloadSettingsRow();
                });
    }

    private void kidsAllowedMenu() {
        final ArrayList<Profiles.Profile> kids = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();
        for (Profiles.Profile p : prefs.profiles())
            if (p != null && KidPolicy.isKid(p)) {
                kids.add(p);
                names.add(Profiles.displayName(p, ui));
            }
        if (kids.isEmpty()) {
            overlays.notice(
                    ui.string(R.string.profile_settings_kids_allowed_title),
                    ui.string(R.string.profile_settings_no_kid_yet));
            return;
        }
        if (kids.size() == 1) {
            openKidsAllowed(kids.get(0));
            return;
        }
        overlays.menu(
                ui.string(R.string.profile_settings_choose_kid_title),
                names.toArray(new String[0]),
                -1,
                choice -> {
                    if (choice >= 0 && choice < kids.size())
                        openKidsAllowed(kids.get(choice));
                });
    }

    private void openKidsAllowed(Profiles.Profile kid) {
        AppChecklist.open(
                activity,
                ui,
                prefs,
                host.repo(),
                overlays,
                kid.id,
                true,
                host::reloadSettingsRow);
    }

    // ---- current profile PIN ----

    private void createPin() {
        final Profiles.Profile current = prefs.currentProfile();
        if (activity.isDestroyed() || activity.isFinishing()) return;
        final String profileId = current.id;
        final String profileName = Profiles.displayName(current, ui);
        final int token = ++pinGeneration;
        final FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        pinOverlay = o;
        pinActive = true;
        overlays.onCancel(() -> cancelPin(token, o));
        final PinPad created =
                new PinPad(
                        activity,
                        ui,
                        PinPad.Mode.CREATE,
                        ui.string(R.string.profile_settings_set_pin_title),
                        ui.string(R.string.profile_settings_set_pin_for, profileName),
                        null,
                        new PinPad.Listener() {
                            @Override
                            public void onSubmit(String pin) {
                                savePin(token, o, profileId, pin, ProfileSettings.this.pinPad);
                            }

                            @Override
                            public void onCancel() {
                                if (pinActive
                                        && token == pinGeneration
                                        && pinOverlay == o
                                        && overlays.isCurrent(o)) overlays.close(true);
                            }
                        });
        pinPad = created;
        o.addView(created, new FrameLayout.LayoutParams(-1, -1));
        overlays.post(
                () -> {
                    if (pinActive
                            && token == pinGeneration
                            && pinOverlay == o
                            && overlays.isCurrent(o)
                            && pinPad == created) created.focusInitial();
                });
    }

    private void cancelPin(int token, FrameLayout opened) {
        if (token != pinGeneration || pinOverlay != opened) return;
        pinActive = false;
        pinGeneration++;
        pinPad = null;
        pinOverlay = null;
    }

    private void savePin(
            final int token,
            final FrameLayout opened,
            final String profileId,
            final String pin,
            final PinPad pad) {
        if (pad == null || !pinActive || token != pinGeneration || pinOverlay != opened) return;
        pad.setBusy(true, ui.string(R.string.profile_settings_saving_pin));
        WidgetBoard.IO.execute(() -> {
            String hash = null;
            try {
                hash = PinHash.create(pin);
            } catch (RuntimeException e) {
                hash = null;
            }
            final String result = hash;
            overlays.post(() -> {
                if (activity.isDestroyed() || activity.isFinishing()) {
                    stalePin(token, opened);
                    return;
                }
                if (!pinActive
                        || token != pinGeneration
                        || pinOverlay != opened
                        || pinPad != pad
                        || !overlays.isCurrent(opened)) {
                    stalePin(token, opened);
                    return;
                }
                if (result == null) {
                    pad.setBusy(false, null);
                    pad.showError(ui.string(R.string.profile_settings_save_pin_error));
                    return;
                }
                prefs.setPinHash(profileId, result);
                pinActive = false;
                pinGeneration++;
                pinPad = null;
                pinOverlay = null;
                overlays.close(false);
                overlays.notice(
                        ui.string(R.string.profile_settings_pin_set_title),
                        ui.string(
                                R.string.profile_settings_pin_set_message,
                                profileName(profileId),
                                ui.string(R.string.pin_help)));
            });
        });
    }

    private void stalePin(int token, FrameLayout opened) {
        if (token == pinGeneration && pinOverlay == opened) {
            pinActive = false;
            pinGeneration++;
            pinPad = null;
            pinOverlay = null;
        }
    }

    private void removePin() {
        final Profiles.Profile current = prefs.currentProfile();
        if (!PinHash.isValid(prefs.pinHash(current.id))) {
            overlays.notice(
                    ui.string(R.string.profile_settings_remove_pin_title),
                    ui.string(
                            R.string.profile_settings_no_pin_for,
                            Profiles.displayName(current, ui)));
            return;
        }
        host.verify(
                current.id,
                ui.string(R.string.profile_settings_remove_pin_title),
                () -> {
                    prefs.setPinHash(current.id, "");
                    overlays.notice(
                            ui.string(R.string.profile_settings_pin_removed_title),
                            ui.string(
                                R.string.profile_settings_pin_removed_message,
                                Profiles.displayName(current, ui)));
                },
                null);
    }
}
