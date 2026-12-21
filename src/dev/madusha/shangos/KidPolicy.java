package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Pure Kids-mode policy over profile kind, a kid's allowed package set and per-app locks. Adults
 * keep every launcher surface and app; kids see and can launch only allowlisted, non-hidden
 * packages. Null/unknown profiles and packages fail closed, and an empty allowlist shows nothing.
 * Per-app PIN locks apply to adult profiles; a kid's access is already bounded by the allowlist.
 */
final class KidPolicy {
    private KidPolicy() {}

    static boolean isAdult(Profiles.Profile profile) {
        return profile != null && profile.kind == Profiles.Kind.ADULT;
    }

    static boolean isKid(Profiles.Profile profile) {
        return profile != null && profile.kind == Profiles.Kind.KID;
    }

    static ArrayList<String> visibleApps(
            Profiles.Kind kind, Set<String> allowedPackages, Collection<String> allApps) {
        ArrayList<String> out = new ArrayList<>();
        if (kind == null || allApps == null) return out;
        boolean kid = kind == Profiles.Kind.KID;
        Set<String> allowed = kid ? cleanPackages(allowedPackages) : null;
        Set<String> seen = new HashSet<>();
        for (String pkg : allApps) {
            if (!Profiles.validPkg(pkg) || !seen.add(pkg)) continue;
            if (kid && !allowed.contains(pkg)) continue;
            out.add(pkg);
        }
        return out;
    }

    static ArrayList<String> visibleApps(
            Profiles.Profile profile, Set<String> allowedPackages, Collection<String> allApps) {
        if (profile == null) return new ArrayList<>();
        ArrayList<String> out = visibleApps(profile.kind, allowedPackages, allApps);
        if (profile.kind != Profiles.Kind.KID) return out;
        ArrayList<String> filtered = new ArrayList<>();
        for (String pkg : out) if (!profile.hidden.contains(pkg)) filtered.add(pkg);
        return filtered;
    }

    static boolean canOpenSettings(Profiles.Profile profile) {
        return isAdult(profile);
    }

    static boolean canOpenMenu(Profiles.Profile profile) {
        return isAdult(profile);
    }

    static boolean canSearch(Profiles.Profile profile) {
        return isAdult(profile);
    }

    static boolean canUseQuickPanel(Profiles.Profile profile) {
        return isAdult(profile);
    }

    static boolean canSwitchProfile(Profiles.Profile profile) {
        return isAdult(profile);
    }

    /** True when the profile may launch {@code pkg} (valid package; kids allowlist only). */
    static boolean canLaunch(Profiles.Profile profile, String pkg, Set<String> allowedPackages) {
        if (profile == null || !Profiles.validPkg(pkg)) return false;
        if (profile.kind == Profiles.Kind.ADULT) return true;
        if (profile.kind != Profiles.Kind.KID) return false;
        if (profile.hidden.contains(pkg)) return false;
        return cleanPackages(allowedPackages).contains(pkg);
    }

    /** Same launch gate for card/watch-next targets that may carry a package or simple URI. */
    static boolean canLaunchUri(
            Profiles.Profile profile, String uriOrPackage, Set<String> allowedPackages) {
        return canLaunch(profile, packageOf(uriOrPackage), allowedPackages);
    }

    static boolean canLaunchPackage(
            Profiles.Profile profile, String pkg, Set<String> allowedPackages) {
        return canLaunch(profile, pkg, allowedPackages);
    }

    /** Computes whether launching {@code pkg} needs the PIN gate (per-app locks, adults only). */
    static boolean requiresPin(Profiles.Profile profile, String pkg, Set<String> lockedPackages) {
        if (!isAdult(profile) || !Profiles.validPkg(pkg)) return false;
        return cleanPackages(lockedPackages).contains(pkg);
    }

    /** Extracts a package from a plain package name, package: URI or android-app:// URI. */
    static String packageOf(String uriOrPackage) {
        if (uriOrPackage == null) return null;
        String text = uriOrPackage.trim();
        if (text.isEmpty()) return null;
        if (text.startsWith("package:")) {
            text = text.substring("package:".length());
        } else if (text.startsWith("android-app://")) {
            text = text.substring("android-app://".length());
            int end = text.length();
            int slash = text.indexOf('/');
            int query = text.indexOf('?');
            int hash = text.indexOf('#');
            if (slash >= 0) end = Math.min(end, slash);
            if (query >= 0) end = Math.min(end, query);
            if (hash >= 0) end = Math.min(end, hash);
            text = text.substring(0, end);
        } else if (text.contains("://") || text.contains("/") || text.contains(":")) {
            return null;
        }
        return Profiles.validPkg(text) ? text : null;
    }

    private static Set<String> cleanPackages(Set<String> packages) {
        Set<String> out = new HashSet<>();
        if (packages == null) return out;
        for (String pkg : packages) if (Profiles.validPkg(pkg)) out.add(pkg);
        return out;
    }
}
