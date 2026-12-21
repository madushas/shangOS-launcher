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

    /**
     * The only visibility path: ADULT sees every valid app; KID sees only allowlisted, non-hidden
     * apps. Null/unknown profiles and empty allowlists show nothing (fail closed).
     */
    static ArrayList<String> visibleApps(
            Profiles.Profile profile, Set<String> allowedPackages, Collection<String> allApps) {
        ArrayList<String> out = new ArrayList<>();
        if (profile == null || allApps == null) return out;
        boolean adult = profile.kind == Profiles.Kind.ADULT;
        if (!adult && profile.kind != Profiles.Kind.KID) return out;
        Set<String> allowed = adult ? null : cleanPackages(allowedPackages);
        Set<String> seen = new HashSet<>();
        for (String pkg : allApps) {
            if (!Profiles.validPkg(pkg) || !seen.add(pkg)) continue;
            if (!adult && (!allowed.contains(pkg) || profile.hidden.contains(pkg))) continue;
            out.add(pkg);
        }
        return out;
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
        if (uriOrPackage == null || uriOrPackage.isEmpty()) return null;
        for (int i = 0; i < uriOrPackage.length(); i++) {
            char c = uriOrPackage.charAt(i);
            if (Character.isWhitespace(c) || Character.isISOControl(c)) return null;
        }
        String text = uriOrPackage;
        if (text.startsWith("package:")) {
            String pkg = text.substring("package:".length());
            return Profiles.validPkg(pkg) ? pkg : null;
        }
        if (text.startsWith("android-app://")) {
            String rest = text.substring("android-app://".length());
            int end = rest.length();
            int slash = rest.indexOf('/');
            int query = rest.indexOf('?');
            int hash = rest.indexOf('#');
            if (slash >= 0) end = Math.min(end, slash);
            if (query >= 0) end = Math.min(end, query);
            if (hash >= 0) end = Math.min(end, hash);
            String pkg = rest.substring(0, end);
            return Profiles.validPkg(pkg) ? pkg : null;
        }
        if (text.contains("://")
                || text.contains("/")
                || text.contains(":")
                || text.contains("?")
                || text.contains("#")) return null;
        return Profiles.validPkg(text) ? text : null;
    }

    private static Set<String> cleanPackages(Set<String> packages) {
        Set<String> out = new HashSet<>();
        if (packages == null) return out;
        for (String pkg : packages) if (Profiles.validPkg(pkg)) out.add(pkg);
        return out;
    }
}
