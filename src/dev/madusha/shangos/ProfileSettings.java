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

    private int pinGeneration;
    private boolean pinActive;
    private FrameLayout pinOverlay;
    private PinPad pinPad;

    ProfileSettings(
            Activity activity, Ui ui, Prefs prefs, Overlays overlays, Host host) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.host = host;
    }

    String label() {
        Profiles.Profile current = prefs.currentProfile();
        return current.name + (KidPolicy.isKid(current) ? " (Kid)" : "");
    }

    String about() {
        return "Manage profiles, Kids mode and PINs. Kids mode limits what this launcher shows"
                + " and opens; it is not a system security boundary: Android, other launchers or"
                + " ADB can bypass it. Your name under Appearance is the greeting for this"
                + " profile.";
    }

    void open() {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        if (!KidPolicy.canOpenSettings(prefs.currentProfile())) {
            overlays.notice("Not available in Kids mode", "Profile settings are for adults.");
            return;
        }
        final Profiles.Profile current = prefs.currentProfile();
        boolean kid = KidPolicy.isKid(current);
        boolean hasPin = PinHash.isValid(prefs.pinHash(current.id));
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        labels.add("Switch profile\u2026");
        actions.add(host::openSwitch);
        labels.add(kid ? "Leave Kids mode\u2026" : "Enter Kids mode\u2026");
        actions.add(this::toggleKids);
        labels.add("Manage profiles\u2026");
        actions.add(this::manageMenu);
        labels.add(hasPin ? "Change PIN\u2026" : "Set PIN\u2026");
        actions.add(this::createPin);
        if (hasPin) {
            labels.add("Remove PIN");
            actions.add(this::removePin);
        }
        labels.add("About PINs and Kids mode");
        actions.add(
                () ->
                        overlays.notice(
                                "PINs and Kids mode",
                                honestHelp()));
        overlays.menu(
                "Profile: " + current.name + (kid ? " (Kid)" : " (Adult)"),
                labels.toArray(new String[0]),
                -1,
                index -> {
                    if (index >= 0 && index < actions.size()) actions.get(index).run();
                });
    }

    private static String honestHelp() {
        return PinPad.HELP
                + "\n\nKids mode limits this launcher only: Android, other launchers, ADB or TV"
                + " settings can bypass it. Kids see only their allowed, non-hidden apps, and"
                + " can't open Settings, search, the app menu, the Quick panel, change Home, or"
                + " switch profile without an adult PIN. Custom tile pictures are shared across"
                + " profiles in this version (per-profile pictures are planned for 1.0), and"
                + " recently opened apps are a single TV-wide list filtered for each profile.";
    }

    private boolean hasPin(String id) {
        return PinHash.isValid(prefs.pinHash(id));
    }

    private String profileName(String id) {
        Profiles.Profile p = Profiles.find(prefs.profiles(), id);
        return p == null ? "this profile" : p.name;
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
            overlays.notice("Enter Kids mode", "Not available for this profile.");
            return;
        }
        ArrayList<String> names = new ArrayList<>();
        final ArrayList<Profiles.Profile> kids = new ArrayList<>();
        for (Profiles.Profile p : prefs.profiles())
            if (p != null && KidPolicy.isKid(p)) {
                kids.add(p);
                names.add(p.name);
            }
        if (kids.isEmpty()) {
            overlays.notice(
                    "Enter Kids mode",
                    "No kid profile yet. Open Manage profiles, Add kid profile, then choose the"
                            + " apps it can use.");
            return;
        }
        if (kids.size() == 1) {
            enterKid(current, kids.get(0));
            return;
        }
        overlays.menu(
                "Enter Kids mode",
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
                    "Set a parent PIN first",
                    "Set a PIN for "
                            + current.name
                            + " before entering Kids mode. An adult PIN is needed to leave Kids"
                            + " mode again.");
            return;
        }
        if (action == ProfileRules.Switch.VERIFY_CURRENT) {
            host.verify(
                    current.id,
                    "Enter " + kid.name + " (Kids mode)",
                    () -> host.switchTo(kid.id),
                    null);
            return;
        }
        if (action == ProfileRules.Switch.SWITCH_DIRECT) {
            host.switchTo(kid.id);
            return;
        }
        overlays.notice("Enter Kids mode", "This kid profile can't be entered right now.");
    }

    private void leaveKids() {
        final Profiles.Profile current = prefs.currentProfile();
        ArrayList<String> names = new ArrayList<>();
        final ArrayList<Profiles.Profile> adults = new ArrayList<>();
        for (Profiles.Profile p : prefs.profiles())
            if (p != null && KidPolicy.isAdult(p) && hasPin(p.id)) {
                adults.add(p);
                names.add(p.name);
            }
        if (adults.isEmpty()) {
            overlays.notice(
                    "Leave Kids mode",
                    "No adult profile has a PIN yet. Ask an adult to set a PIN on an adult"
                            + " profile in Settings \u2192 Profile first.");
            return;
        }
        if (adults.size() == 1) {
            leaveTo(current, adults.get(0));
            return;
        }
        overlays.menu(
                "Leave Kids mode",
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
                    "Leave Kids mode",
                    () -> host.switchTo(adult.id),
                    null);
            return;
        }
        overlays.notice(
                "Leave Kids mode",
                "Ask an adult to set a PIN on " + adult.name + " in Settings \u2192 Profile first.");
    }

    // ---- Manage profiles ----

    private void manageMenu() {
        overlays.menu(
                "Manage profiles",
                new String[] {
                    "Add adult profile\u2026",
                    "Add kid profile\u2026",
                    "Rename profile\u2026",
                    "Delete profile\u2026",
                    "Kids allowed apps\u2026",
                    "Back"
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
                            open();
                            break;
                        default:
                            break;
                    }
                });
    }

    private static String[] profileLabels(List<Profiles.Profile> profiles, String activeId) {
        String[] labels = new String[profiles.size()];
        for (int i = 0; i < profiles.size(); i++) {
            Profiles.Profile p = profiles.get(i);
            String kind = KidPolicy.isAdult(p) ? "Adult" : "Kid";
            boolean current = p.id.equals(activeId);
            labels[i] = (current ? "\u2713 " : "") + p.name + " \u00B7 " + kind;
        }
        return labels;
    }

    private void addProfile(final Profiles.Kind kind) {
        if (prefs.profiles().size() >= Profiles.MAX_PROFILES) {
            overlays.notice(
                    "Profile limit",
                    "You can have up to " + Profiles.MAX_PROFILES + " profiles. Delete one to make"
                            + " room.");
            return;
        }
        final boolean kid = kind == Profiles.Kind.KID;
        new TextPrompt(activity, ui, overlays)
                .show(
                        kid ? "Add kid profile" : "Add adult profile",
                        kid ? "Name the kid profile." : "Name the adult profile.",
                        "Profile name",
                        "",
                        Profiles.MAX_NAME,
                        "Add",
                        text ->
                                ProfileRules.validProfileName(text)
                                        ? null
                                        : "Enter a name of 1 to 40 characters.",
                        text -> {
                            String clean = ProfileRules.cleanProfileName(text);
                            String id = ProfileRules.newProfileId(prefs.profiles(), kind);
                            if (clean == null || id == null) {
                                overlays.notice(
                                        "Add profile", "Could not add that profile. Try again.");
                                return;
                            }
                            boolean ok =
                                    prefs.createProfile(new Profiles.Profile(id, clean, kind));
                            if (!ok) {
                                overlays.notice(
                                        "Add profile", "Could not add that profile. Try again.");
                                return;
                            }
                            host.profileChanged();
                            if (kid)
                                overlays.notice(
                                        "Kid profile added",
                                        "Choose apps for "
                                                + clean
                                                + " in Manage profiles, Kids allowed apps. A kid"
                                                + " profile starts with no allowed apps.");
                            else
                                overlays.notice(
                                        "Adult profile added",
                                        "Switch to " + clean + " from Switch profile.");
                        });
    }

    private void renameMenu() {
        final List<Profiles.Profile> list = new ArrayList<>(prefs.profiles());
        if (list.isEmpty()) return;
        overlays.menu(
                "Rename profile",
                profileLabels(list, prefs.activeProfile()),
                -1,
                choice -> {
                    if (choice >= 0 && choice < list.size()) renamePrompt(list.get(choice));
                });
    }

    private void renamePrompt(final Profiles.Profile target) {
        new TextPrompt(activity, ui, overlays)
                .show(
                        "Rename profile",
                        "Choose a new name for " + target.name + ".",
                        "Profile name",
                        target.name,
                        Profiles.MAX_NAME,
                        "Save",
                        text ->
                                ProfileRules.validProfileName(text)
                                        ? null
                                        : "Enter a name of 1 to 40 characters.",
                        text -> {
                            String clean = ProfileRules.cleanProfileName(text);
                            Profiles.Profile now = Profiles.find(prefs.profiles(), target.id);
                            if (clean == null || now == null) {
                                overlays.notice("Rename profile", "Could not rename that profile.");
                                return;
                            }
                            if (!prefs.updateProfile(now.withName(clean))) {
                                overlays.notice("Rename profile", "Could not rename that profile.");
                                return;
                            }
                            host.reloadSettingsRow();
                        });
    }

    private void deleteMenu() {
        final List<Profiles.Profile> list = new ArrayList<>(prefs.profiles());
        if (list.isEmpty()) return;
        overlays.menu(
                "Delete profile",
                profileLabels(list, prefs.activeProfile()),
                -1,
                choice -> {
                    if (choice >= 0 && choice < list.size()) confirmDelete(list.get(choice));
                });
    }

    private void confirmDelete(final Profiles.Profile target) {
        overlays.menu(
                "Delete " + target.name + "?",
                new String[] {"Delete", "Cancel"},
                -1,
                choice -> {
                    if (choice != 0) return;
                    String activeBefore = prefs.activeProfile();
                    boolean ok = prefs.deleteProfile(target.id);
                    if (!ok) {
                        overlays.notice(
                                "Delete profile",
                                "The last adult profile can't be deleted. Add another adult first.");
                        return;
                    }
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
                names.add(p.name);
            }
        if (kids.isEmpty()) {
            overlays.notice(
                    "Kids allowed apps",
                    "No kid profile yet. Add a kid profile first in Manage profiles.");
            return;
        }
        if (kids.size() == 1) {
            openKidsAllowed(kids.get(0));
            return;
        }
        overlays.menu(
                "Choose kid profile",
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
        final String profileName = current.name;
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
                        "Set PIN",
                        "For " + profileName,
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
        pad.setBusy(true, "Saving PIN\u2026");
        WidgetBoard.IO.execute(
                () -> {
                    String hash = null;
                    try {
                        hash = PinHash.create(pin);
                    } catch (RuntimeException e) {
                        hash = null;
                    }
                    final String result = hash;
                    overlays.post(
                            () -> {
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
                                    pad.showError("Could not save the PIN. Try again.");
                                    return;
                                }
                                prefs.setPinHash(profileId, result);
                                pinActive = false;
                                pinGeneration++;
                                pinPad = null;
                                pinOverlay = null;
                                overlays.close(false);
                                overlays.notice(
                                        "PIN set",
                                        "PIN set for "
                                                + profileName(profileId)
                                                + ".\n\n"
                                                + PinPad.HELP);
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
            overlays.notice("Remove PIN", "No PIN is set for " + current.name + ".");
            return;
        }
        host.verify(
                current.id,
                "Remove PIN",
                () -> {
                    prefs.setPinHash(current.id, "");
                    overlays.notice(
                            "PIN removed",
                            "The PIN for "
                                    + current.name
                                    + " was removed. Entering Kids mode needs a parent PIN again,"
                                    + " and locked apps ask you to set one before opening.");
                },
                null);
    }
}
