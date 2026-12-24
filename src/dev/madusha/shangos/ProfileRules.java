package dev.madusha.shangos;

import java.util.List;
import java.util.Set;

/**
 * Pure profile access decisions shared by the launcher UI: switching profiles (who must enter a
 * PIN), launching apps and URIs (Kids allowlist, adult per-app locks), which surfaces are open to
 * the current profile, visibility of the profile button/Settings tab, and profile name/id helpers.
 * Null/unknown profiles and targets fail closed. Unit tested, no Android classes.
 */
final class ProfileRules {
    private ProfileRules() {}

    /** What a requested profile switch needs before it may happen. */
    enum Switch {
        NO_CHANGE,
        SWITCH_DIRECT,
        /** Verify the current (adult) profile's PIN: entering Kids mode. */
        VERIFY_CURRENT,
        /** Verify the target profile's PIN: adult to pinned adult, or kid to pinned adult. */
        VERIFY_TARGET,
        /** Adult to kid refused until the current adult sets a PIN. */
        BLOCK_CURRENT_NO_PIN,
        /** Kid to kid is not a direct switch. */
        BLOCK_KID_TO_KID,
        /** Kid to adult refused while that adult has no PIN. */
        BLOCK_TARGET_NO_PIN,
        BLOCKED
    }

    /** What the central launch guard must do for a target package/URI. */
    enum Launch {
        ALLOW,
        BLOCKED,
        PIN_REQUIRED,
        PIN_NOT_SET
    }

    /**
     * Rules for switching from {@code current} to {@code target}. Entering Kids mode always needs
     * the current adult's PIN; leaving Kids mode needs a pinned adult target's PIN; an adult to an
     * unpinned adult is direct; an adult to a pinned adult needs that target's PIN.
     */
    static Switch switchAction(
            Profiles.Profile current, Profiles.Profile target, boolean currentHasPin, boolean targetHasPin) {
        if (current == null
                || target == null
                || !Profiles.validId(current.id)
                || !Profiles.validId(target.id)) return Switch.BLOCKED;
        if (current.id.equals(target.id)) return Switch.NO_CHANGE;
        boolean currentAdult = KidPolicy.isAdult(current);
        boolean currentKid = KidPolicy.isKid(current);
        boolean targetAdult = KidPolicy.isAdult(target);
        boolean targetKid = KidPolicy.isKid(target);
        if (!currentAdult && !currentKid) return Switch.BLOCKED;
        if (currentKid) {
            if (targetKid) return Switch.BLOCK_KID_TO_KID;
            if (!targetAdult) return Switch.BLOCKED;
            return targetHasPin ? Switch.VERIFY_TARGET : Switch.BLOCK_TARGET_NO_PIN;
        }
        if (targetAdult) return targetHasPin ? Switch.VERIFY_TARGET : Switch.SWITCH_DIRECT;
        if (targetKid) return currentHasPin ? Switch.VERIFY_CURRENT : Switch.BLOCK_CURRENT_NO_PIN;
        return Switch.BLOCKED;
    }

    /** Rules for launching a package by the current profile. */
    static Launch launch(
            Profiles.Profile current,
            String pkg,
            Set<String> kidAllowed,
            Set<String> locked,
            boolean hasPin) {
        if (current == null || !Profiles.validPkg(pkg)) return Launch.BLOCKED;
        if (!KidPolicy.canLaunch(current, pkg, kidAllowed)) return Launch.BLOCKED;
        if (KidPolicy.requiresPin(current, pkg, locked)) {
            return hasPin ? Launch.PIN_REQUIRED : Launch.PIN_NOT_SET;
        }
        return Launch.ALLOW;
    }

    /**
     * Rules for launching an intent/URI that may carry a package hint and/or a ContentItem URI.
     * Kids require both the owning package and any URI to pass {@link KidPolicy}; an adult's known
     * locked package needs the PIN while adult system intents without a package stay allowed.
     */
    static Launch launchUri(
            Profiles.Profile current,
            String pkgHint,
            String uriOrPackage,
            Set<String> kidAllowed,
            Set<String> locked,
            boolean hasPin) {
        return launchUri(
                current, pkgHint, null, null, uriOrPackage, kidAllowed, locked, hasPin);
    }

    /**
     * The same decision when the intent itself also names packages: its package and its
     * component's package are checked as well as the hint and the URI, so an allowlisted hint
     * cannot smuggle in a blocked app.
     */
    static Launch launchUri(
            Profiles.Profile current,
            String pkgHint,
            String intentPackage,
            String componentPackage,
            String uriOrPackage,
            Set<String> kidAllowed,
            Set<String> locked,
            boolean hasPin) {
        if (current == null) return Launch.BLOCKED;
        if (KidPolicy.isKid(current)) {
            List<String> targets =
                    targets(pkgHint, intentPackage, componentPackage, uriOrPackage);
            if (targets.isEmpty()) return Launch.BLOCKED;
            if (uriOrPackage != null && !KidPolicy.canLaunchUri(current, uriOrPackage, kidAllowed))
                return Launch.BLOCKED;
            for (String target : targets)
                if (!KidPolicy.canLaunch(current, target, kidAllowed)) return Launch.BLOCKED;
            return Launch.ALLOW;
        }
        if (!KidPolicy.isAdult(current)) return Launch.BLOCKED;
        if (pendingPinPackage(
                        current,
                        pkgHint,
                        intentPackage,
                        componentPackage,
                        uriOrPackage,
                        locked)
                != null) {
            return hasPin ? Launch.PIN_REQUIRED : Launch.PIN_NOT_SET;
        }
        return Launch.ALLOW;
    }

    /**
     * The adult package that needs the PIN for a launch intent: both the explicit package hint
     * (for example a Watch Next programme's app) and any package in the URI are checked, so a
     * mismatched hint cannot bypass a lock on the URI package (or the reverse). Null when none
     * applies (kids and system intents with no package).
     */
    static String pendingPinPackage(
            Profiles.Profile current, String pkgHint, String uriOrPackage, Set<String> locked) {
        return pendingPinPackage(current, pkgHint, null, null, uriOrPackage, locked);
    }

    /** As above, also checking the intent's package and its component's package. */
    static String pendingPinPackage(
            Profiles.Profile current,
            String pkgHint,
            String intentPackage,
            String componentPackage,
            String uriOrPackage,
            Set<String> locked) {
        if (!KidPolicy.isAdult(current)) return null;
        for (String pkg : targets(pkgHint, intentPackage, componentPackage, uriOrPackage))
            if (KidPolicy.requiresPin(current, pkg, locked)) return pkg;
        return null;
    }

    /**
     * Every valid package a launch intent names (hint, intent package, component package and the
     * URI's package), in that order, without duplicates. Null and malformed values are skipped.
     */
    static List<String> targets(
            String pkgHint, String intentPackage, String componentPackage, String uriOrPackage) {
        List<String> out = new java.util.ArrayList<>();
        addTarget(out, pkgHint);
        addTarget(out, intentPackage);
        addTarget(out, componentPackage);
        addTarget(out, KidPolicy.packageOf(uriOrPackage));
        return out;
    }

    private static void addTarget(List<String> out, String pkg) {
        if (Profiles.validPkg(pkg) && !out.contains(pkg)) out.add(pkg);
    }

    static boolean canOpenSettings(Profiles.Profile profile) {
        return KidPolicy.canOpenSettings(profile);
    }

    static boolean canOpenMenu(Profiles.Profile profile) {
        return KidPolicy.canOpenMenu(profile);
    }

    static boolean canSearch(Profiles.Profile profile) {
        return KidPolicy.canSearch(profile);
    }

    static boolean canUseQuickPanel(Profiles.Profile profile) {
        return KidPolicy.canUseQuickPanel(profile);
    }

    /** Reordering, hiding, renaming and folders are adult-only personalisation. */
    static boolean canEditHome(Profiles.Profile profile) {
        return KidPolicy.isAdult(profile);
    }

    static boolean canManageProfiles(Profiles.Profile profile) {
        return KidPolicy.isAdult(profile);
    }

    /** Both adults and kids may open the profile list; a kid can only leave through a PIN gate. */
    static boolean canOpenProfileSwitch(Profiles.Profile profile) {
        return KidPolicy.isAdult(profile) || KidPolicy.isKid(profile);
    }

    /** Settings tab entry: adults only (kids get a notice if anything asks for Settings). */
    static boolean canShowSettingsTab(Profiles.Profile profile) {
        return KidPolicy.canOpenSettings(profile);
    }

    /** Top-bar profile button: multiple profiles exist, or the current profile is a kid. */
    static boolean showProfileButton(List<Profiles.Profile> profiles, Profiles.Profile current) {
        if (current == null) return false;
        return KidPolicy.isKid(current) || (profiles != null && profiles.size() > 1);
    }

    /** Quick panel Switch profile entry: same applicability as the profile button. */
    static boolean switchAvailable(List<Profiles.Profile> profiles, Profiles.Profile current) {
        return showProfileButton(profiles, current);
    }

    /** App/card visibility: adult valid packages, or kid allowlisted non-hidden packages. */
    static boolean packageVisible(Profiles.Profile profile, String pkg, Set<String> kidAllowed) {
        return KidPolicy.canLaunch(profile, pkg, kidAllowed);
    }

    /**
     * Media surfaces (Now Playing chip/widget/cards): adults keep the existing behavior even when a
     * session reports no package; kids see a session only when its app is allowed and not hidden.
     */
    static boolean mediaAllowed(Profiles.Profile profile, String pkg, Set<String> kidAllowed) {
        if (KidPolicy.isAdult(profile)) return true;
        return KidPolicy.canLaunch(profile, pkg, kidAllowed);
    }

    /** Profile names: trimmed, 1..40 code points, no control characters. */
    static boolean validProfileName(String name) {
        if (name == null) return false;
        String trimmed = name.trim();
        if (trimmed.isEmpty()) return false;
        int count = trimmed.codePointCount(0, trimmed.length());
        if (count < 1 || count > Profiles.MAX_NAME) return false;
        for (int i = 0; i < trimmed.length(); ) {
            int cp = trimmed.codePointAt(i);
            if (Character.isISOControl(cp)) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    /** The cleaned profile name, or null when {@link #validProfileName} rejects it. */
    static String cleanProfileName(String name) {
        if (!validProfileName(name)) return null;
        return name.trim();
    }

    /** A free stable profile id ("adult"/"adult2", "kid"/"kid2", ...), or null when none fits. */
    static String newProfileId(List<Profiles.Profile> profiles, Profiles.Kind kind) {
        String base = kind == Profiles.Kind.ADULT ? "adult" : "kid";
        for (int i = 1; i < 10000; i++) {
            String id = i == 1 ? base : base + i;
            if (id.length() > Profiles.MAX_ID) return null;
            if (Profiles.find(profiles, id) == null) return id;
        }
        return null;
    }
}
