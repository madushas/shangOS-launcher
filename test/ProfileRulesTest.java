package dev.madusha.shangos;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class ProfileRulesTest {
    private static final Words W = TestStrings.words();
    private static Profiles.Profile adult(String id) {
        return new Profiles.Profile(W, id, "Adult", Profiles.Kind.ADULT);
    }

    private static Profiles.Profile kid(String id) {
        return new Profiles.Profile(W, id, "Kid", Profiles.Kind.KID);
    }

    @Test
    public void switchRulesPinAllCrossKindChangesAndRequireAdultPins() {
        Profiles.Profile me = adult("me");
        Profiles.Profile alex = adult("alex");
        Profiles.Profile kid = kid("kid");
        Profiles.Profile kid2 = kid("kid2");
        assertEquals(ProfileRules.Switch.NO_CHANGE, ProfileRules.switchAction(me, me, false, false));
        assertEquals(ProfileRules.Switch.SWITCH_DIRECT, ProfileRules.switchAction(me, alex, false, false));
        assertEquals(
                ProfileRules.Switch.VERIFY_TARGET, ProfileRules.switchAction(me, alex, true, true));
        assertEquals(
                "adult to kid uses current adult PIN",
                ProfileRules.Switch.VERIFY_CURRENT,
                ProfileRules.switchAction(me, kid, true, false));
        assertEquals(
                "adult to kid without parent PIN is blocked with guidance",
                ProfileRules.Switch.BLOCK_CURRENT_NO_PIN,
                ProfileRules.switchAction(me, kid, false, false));
        assertEquals(
                "kid exit uses target adult PIN",
                ProfileRules.Switch.VERIFY_TARGET,
                ProfileRules.switchAction(kid, me, false, true));
        assertEquals(
                "kid cannot exit to an unpinned adult",
                ProfileRules.Switch.BLOCK_TARGET_NO_PIN,
                ProfileRules.switchAction(kid, me, false, false));
        assertEquals(
                "kid to kid is never a direct switch",
                ProfileRules.Switch.BLOCK_KID_TO_KID,
                ProfileRules.switchAction(kid, kid2, false, true));
        assertEquals(ProfileRules.Switch.BLOCKED, ProfileRules.switchAction(null, kid, true, true));
        assertEquals(ProfileRules.Switch.BLOCKED, ProfileRules.switchAction(me, null, true, true));
        assertEquals(
                ProfileRules.Switch.BLOCKED,
                ProfileRules.switchAction(
                        new Profiles.Profile(W, "Bad", "Bad", Profiles.Kind.ADULT), kid, true, true));
    }

    @Test
    public void launchRulesBlockKidsAndGateAdultLockedApps() {
        Profiles.Profile me = adult("me");
        Profiles.Profile kid = kid("kid");
        Set<String> allowed = new HashSet<>(Arrays.asList("com.allowed"));
        Set<String> locked = new HashSet<>(Arrays.asList("com.locked"));
        assertEquals(
                ProfileRules.Launch.ALLOW,
                ProfileRules.launch(me, "com.allowed", allowed, locked, true));
        assertEquals(
                ProfileRules.Launch.PIN_REQUIRED,
                ProfileRules.launch(me, "com.locked", allowed, locked, true));
        assertEquals(
                ProfileRules.Launch.PIN_NOT_SET,
                ProfileRules.launch(me, "com.locked", allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launch(null, "com.locked", allowed, locked, true));
        assertEquals(
                ProfileRules.Launch.ALLOW,
                ProfileRules.launch(kid, "com.allowed", allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launch(kid, "com.locked", allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launch(kid, "com.other", allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launch(me, "bad\npkg", allowed, locked, false));
        // Hidden kid apps are blocked by KidPolicy.canLaunch.
        Profiles.Profile hiddenKid =
                new Profiles.Profile(W,
                        "kid",
                        "Kid",
                        Profiles.Kind.KID,
                        "",
                        Collections.singleton("com.allowed"),
                        "",
                        null,
                        null,
                        0,
                        "");
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launch(hiddenKid, "com.allowed", allowed, locked, false));
    }

    @Test
    public void uriLaunchRequiresAllowedKidPackageAndHandlesAdultSystemIntents() {
        Profiles.Profile me = adult("me");
        Profiles.Profile kid = kid("kid");
        Set<String> allowed = new HashSet<>(Arrays.asList("com.allowed"));
        Set<String> locked = new HashSet<>(Arrays.asList("com.locked"));
        assertEquals(
                ProfileRules.Launch.ALLOW,
                ProfileRules.launchUri(kid, "com.allowed", "android-app://com.allowed/play", allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launchUri(kid, "com.allowed", "https://example.com/x", allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launchUri(kid, "com.other", null, allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launchUri(kid, null, "package:com.other", allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launchUri(kid, null, null, allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.ALLOW,
                ProfileRules.launchUri(me, null, null, allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.PIN_REQUIRED,
                ProfileRules.launchUri(me, "com.locked", null, allowed, locked, true));
        assertEquals(
                ProfileRules.Launch.PIN_NOT_SET,
                ProfileRules.launchUri(me, "com.locked", null, allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.ALLOW,
                ProfileRules.launchUri(me, "com.other", "android-app://com.other/x", allowed, locked, false));
        // An adult URI is checked for locks on both the hint package and the URI package.
        assertEquals(
                ProfileRules.Launch.PIN_REQUIRED,
                ProfileRules.launchUri(
                        me, "com.other", "android-app://com.locked/x", allowed, locked, true));
        assertEquals(
                ProfileRules.Launch.PIN_NOT_SET,
                ProfileRules.launchUri(
                        me, "com.other", "android-app://com.locked/x", allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.PIN_REQUIRED,
                ProfileRules.launchUri(
                        me, "com.locked", "android-app://com.other/x", allowed, locked, true));
        assertEquals("com.locked", ProfileRules.pendingPinPackage(me, "com.other", "android-app://com.locked/x", locked));
        assertEquals("com.locked", ProfileRules.pendingPinPackage(me, "com.locked", "android-app://com.other/x", locked));
        assertNull(ProfileRules.pendingPinPackage(me, "com.other", "android-app://com.other/x", locked));
        assertNull(ProfileRules.pendingPinPackage(kid, "com.locked", "android-app://com.locked/x", locked));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launchUri(null, "com.allowed", null, allowed, locked, true));
    }

    @Test
    public void uriLaunchChecksIntentAndComponentPackagesToo() {
        Profiles.Profile me = adult("me");
        Profiles.Profile kid = kid("kid");
        Set<String> allowed = new HashSet<>(Arrays.asList("com.allowed"));
        Set<String> locked = new HashSet<>(Arrays.asList("com.locked"));
        // An allowed hint cannot smuggle in a blocked app named by the intent or its component.
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launchUri(
                        kid, "com.allowed", "com.other", null, null, allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.BLOCKED,
                ProfileRules.launchUri(
                        kid, "com.allowed", null, "com.other", null, allowed, locked, false));
        assertEquals(
                ProfileRules.Launch.ALLOW,
                ProfileRules.launchUri(
                        kid,
                        "com.allowed",
                        "com.allowed",
                        "com.allowed",
                        null,
                        allowed,
                        locked,
                        false));
        // For an adult, a locked intent or component package still asks for the PIN.
        assertEquals(
                ProfileRules.Launch.PIN_REQUIRED,
                ProfileRules.launchUri(
                        me, "com.other", "com.locked", null, null, allowed, locked, true));
        assertEquals(
                ProfileRules.Launch.PIN_NOT_SET,
                ProfileRules.launchUri(
                        me, "com.other", null, "com.locked", null, allowed, locked, false));
        assertEquals(
                "com.locked",
                ProfileRules.pendingPinPackage(
                        me, "com.other", "com.locked", null, null, locked));
        assertEquals(
                Arrays.asList("com.a", "com.b"),
                ProfileRules.targets("com.a", "com.b", "com.a", null));
    }

    @Test
    public void surfaceCapabilitiesVisibilitiesAndProfileButton() {
        Profiles.Profile me = adult("me");
        Profiles.Profile kid = kid("kid");
        assertTrue(ProfileRules.canOpenSettings(me));
        assertFalse(ProfileRules.canOpenSettings(kid));
        assertTrue(ProfileRules.canOpenMenu(me));
        assertFalse(ProfileRules.canOpenMenu(kid));
        assertTrue(ProfileRules.canSearch(me));
        assertFalse(ProfileRules.canSearch(kid));
        assertTrue(ProfileRules.canUseQuickPanel(me));
        assertFalse(ProfileRules.canUseQuickPanel(kid));
        assertTrue(ProfileRules.canEditHome(me));
        assertFalse(ProfileRules.canEditHome(kid));
        assertTrue(ProfileRules.canManageProfiles(me));
        assertFalse(ProfileRules.canManageProfiles(kid));
        assertTrue(ProfileRules.canOpenProfileSwitch(me));
        assertTrue("kid uses the profile button as the PIN-gated exit", ProfileRules.canOpenProfileSwitch(kid));
        assertFalse(ProfileRules.canOpenProfileSwitch(null));
        assertTrue(ProfileRules.canShowSettingsTab(me));
        assertFalse(ProfileRules.canShowSettingsTab(kid));
        assertFalse(ProfileRules.canShowSettingsTab(null));

        ArrayList<Profiles.Profile> one = new ArrayList<>(Collections.singletonList(me));
        ArrayList<Profiles.Profile> two = new ArrayList<>(Arrays.asList(me, kid));
        assertFalse(ProfileRules.showProfileButton(one, me));
        assertTrue(ProfileRules.showProfileButton(two, me));
        assertTrue(ProfileRules.showProfileButton(two, kid));
        assertFalse(ProfileRules.showProfileButton(one, null));
        assertFalse(ProfileRules.switchAvailable(one, me));
        assertTrue(ProfileRules.switchAvailable(two, me));
        assertTrue(ProfileRules.switchAvailable(two, kid));

        assertTrue(ProfileRules.packageVisible(me, "com.a", allowedSet("com.a")));
        assertFalse(ProfileRules.packageVisible(me, "bad", allowedSet("com.a")));
        assertTrue(ProfileRules.packageVisible(kid, "com.a", allowedSet("com.a")));
        assertFalse(ProfileRules.packageVisible(kid, "com.b", allowedSet("com.a")));
        assertTrue(ProfileRules.mediaAllowed(me, null, Collections.emptySet()));
        assertFalse(ProfileRules.mediaAllowed(kid, null, allowedSet("com.a")));
        assertTrue(ProfileRules.mediaAllowed(kid, "com.a", allowedSet("com.a")));
        assertFalse(ProfileRules.mediaAllowed(kid, "com.b", allowedSet("com.a")));
    }

    @Test
    public void namesAndGeneratedIdsAreValidSafeAndUnique() {
        assertTrue(ProfileRules.validProfileName(" Kids "));
        assertTrue(ProfileRules.validProfileName("✓ 日本語"));
        assertFalse(ProfileRules.validProfileName(null));
        assertFalse(ProfileRules.validProfileName("  "));
        assertFalse(ProfileRules.validProfileName("bad\nname"));
        assertFalse(ProfileRules.validProfileName(new String(new char[41]).replace('\0', 'a')));
        assertEquals("Kids", ProfileRules.cleanProfileName("  Kids "));
        assertNull(ProfileRules.cleanProfileName(""));
        ArrayList<Profiles.Profile> list = new ArrayList<>(Collections.singletonList(adult("me")));
        assertEquals("kid", ProfileRules.newProfileId(list, Profiles.Kind.KID));
        assertEquals("adult", ProfileRules.newProfileId(list, Profiles.Kind.ADULT));
        list.add(kid("kid"));
        assertEquals("kid2", ProfileRules.newProfileId(list, Profiles.Kind.KID));
        list.add(kid("kid2"));
        assertEquals("kid3", ProfileRules.newProfileId(list, Profiles.Kind.KID));
        assertEquals("kid", ProfileRules.newProfileId(null, Profiles.Kind.KID));
    }

    private static Set<String> allowedSet(String pkg) {
        return new HashSet<>(Collections.singletonList(pkg));
    }
}
