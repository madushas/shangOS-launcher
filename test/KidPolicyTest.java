package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class KidPolicyTest {
    private static Profiles.Profile adult() {
        return new Profiles.Profile("me", "Me", Profiles.Kind.ADULT);
    }

    private static Profiles.Profile kid(Set<String> hidden) {
        return new Profiles.Profile(
                "kid", "Kid", Profiles.Kind.KID, "", hidden, "", null, null, 0, "");
    }

    @Test
    public void visibleAppsAndLaunchFollowAllowlistForKids() {
        List<String> all = Arrays.asList("com.a", "com.b", "com.hidden", "com.x", null, "com.a");
        Set<String> allowed =
                new HashSet<>(Arrays.asList("com.a", "com.x", "com.hidden", "bad\npkg"));
        assertEquals(
                Arrays.asList("com.a", "com.b", "com.hidden", "com.x"),
                KidPolicy.visibleApps(Profiles.Kind.ADULT, Collections.emptySet(), all));
        assertEquals(
                Arrays.asList("com.a", "com.hidden", "com.x"),
                KidPolicy.visibleApps(Profiles.Kind.KID, allowed, all));
        assertTrue(KidPolicy.visibleApps(Profiles.Kind.KID, Collections.emptySet(), all).isEmpty());
        assertTrue(KidPolicy.visibleApps(Profiles.Kind.KID, null, all).isEmpty());
        assertTrue(KidPolicy.visibleApps((Profiles.Kind) null, allowed, all).isEmpty());
        assertTrue(KidPolicy.visibleApps(Profiles.Kind.ADULT, allowed, null).isEmpty());
        Set<String> hidden = Collections.singleton("com.hidden");
        assertEquals(
                Arrays.asList("com.a", "com.x"), KidPolicy.visibleApps(kid(hidden), allowed, all));

        Profiles.Profile adult = adult();
        Profiles.Profile kid = kid(hidden);
        assertTrue(KidPolicy.canLaunch(adult, "com.b", Collections.emptySet()));
        assertTrue(
                "adults can open a hidden app",
                KidPolicy.canLaunch(adult, "com.hidden", Collections.emptySet()));
        assertTrue(KidPolicy.canLaunch(kid, "com.a", allowed));
        assertFalse("non-allowlisted app is blocked", KidPolicy.canLaunch(kid, "com.b", allowed));
        assertFalse(
                "hidden allowed app is blocked for kids",
                KidPolicy.canLaunch(kid, "com.hidden", allowed));
        assertFalse(
                "empty allowlist hides everything",
                KidPolicy.canLaunch(kid, "com.a", Collections.emptySet()));
        assertFalse(KidPolicy.canLaunch(null, "com.a", allowed));
        assertFalse(KidPolicy.canLaunch(kid, null, allowed));
        assertFalse(KidPolicy.canLaunch(kid, "bad\npkg", allowed));
        assertFalse(KidPolicy.canLaunch(adult, "bad\npkg", allowed));
    }

    @Test
    public void kidCannotEscapeThroughSettingsMenuSearchQuickPanelOrSwitch() {
        Profiles.Profile adult = adult();
        Profiles.Profile kid = kid(Collections.emptySet());
        assertTrue(KidPolicy.canOpenSettings(adult));
        assertTrue(KidPolicy.canOpenMenu(adult));
        assertTrue(KidPolicy.canSearch(adult));
        assertTrue(KidPolicy.canUseQuickPanel(adult));
        assertTrue(KidPolicy.canSwitchProfile(adult));
        assertFalse(KidPolicy.canOpenSettings(kid));
        assertFalse(KidPolicy.canOpenMenu(kid));
        assertFalse(KidPolicy.canSearch(kid));
        assertFalse(KidPolicy.canUseQuickPanel(kid));
        assertFalse(KidPolicy.canSwitchProfile(kid));
        assertFalse(KidPolicy.canOpenSettings(null));
        assertFalse(KidPolicy.canOpenMenu(null));
        assertFalse(KidPolicy.canSearch(null));
        assertFalse(KidPolicy.canUseQuickPanel(null));
        assertFalse(KidPolicy.canSwitchProfile(null));
    }

    @Test
    public void perAppPinLocksApplyToAdultsOnly() {
        Profiles.Profile adult = adult();
        Profiles.Profile kid = kid(Collections.emptySet());
        Set<String> locked = Collections.singleton("com.bank");
        assertTrue(KidPolicy.requiresPin(adult, "com.bank", locked));
        assertFalse(KidPolicy.requiresPin(adult, "com.other", locked));
        assertFalse(KidPolicy.requiresPin(adult, "com.bank", Collections.emptySet()));
        assertFalse(KidPolicy.requiresPin(adult, "com.bank", null));
        assertFalse(KidPolicy.requiresPin(kid, "com.bank", locked));
        assertFalse(KidPolicy.requiresPin(null, "com.bank", locked));
        assertFalse(KidPolicy.requiresPin(adult, null, locked));
    }

    @Test
    public void launchUriAndPackageHelpersCoverEveryTargetKind() {
        Profiles.Profile adult = adult();
        Profiles.Profile kid = kid(Collections.emptySet());
        Set<String> allowed = Collections.singleton("com.a");
        assertEquals("com.a", KidPolicy.packageOf("com.a"));
        assertEquals("com.a", KidPolicy.packageOf("package:com.a"));
        assertEquals("com.a", KidPolicy.packageOf("android-app://com.a/watch?x=1"));
        assertEquals("com.a", KidPolicy.packageOf("android-app://com.a/"));
        assertNull(KidPolicy.packageOf("https://example.com/watch"));
        assertNull(KidPolicy.packageOf("content://provider/item"));
        assertNull(KidPolicy.packageOf(""));
        assertNull(KidPolicy.packageOf(null));
        assertTrue(KidPolicy.canLaunchUri(adult, "android-app://com.b/play", allowed));
        assertTrue(KidPolicy.canLaunchUri(kid, "android-app://com.a/play", allowed));
        assertTrue(KidPolicy.canLaunchUri(kid, "package:com.a", allowed));
        assertFalse(KidPolicy.canLaunchUri(kid, "android-app://com.b/play", allowed));
        assertFalse(KidPolicy.canLaunchUri(kid, "https://example.com", allowed));
        assertTrue(KidPolicy.canLaunchPackage(adult, "com.a", allowed));
        assertFalse(KidPolicy.canLaunchPackage(null, "com.a", allowed));
    }
}
