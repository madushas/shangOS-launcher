package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class ProfilesTest {
    private static final Words W = TestStrings.words();
    private static Profiles.Profile profile(String id, String name, Profiles.Kind kind) {
        return new Profiles.Profile(W, id, name, kind);
    }

    @Test
    public void defaultRegistryIsMeAdultWithSafeDefaults() {
        ArrayList<Profiles.Profile> list = Profiles.defaultRegistry(W);
        assertEquals(1, list.size());
        Profiles.Profile me = list.get(0);
        assertEquals("me", me.id);
        assertEquals("Me", me.name);
        assertEquals(Profiles.Kind.ADULT, me.kind);
        assertEquals("", me.order);
        assertTrue(me.hidden.isEmpty());
        assertEquals("", me.folders);
        assertEquals(HomeStyle.WIDGETS, me.homeStyle);
        assertEquals("comfortable", me.layoutSize);
        assertEquals(Profiles.DEFAULT_WALLPAPER, me.wallpaper);
        assertEquals("", me.greeting);
        assertEquals(list, Profiles.parse(W, ""));
        assertEquals(list, Profiles.parse(W, null));
        assertEquals(list, Profiles.parse(W, "not a profile"));
        assertEquals(Profiles.encode(W, list), Profiles.encode(W, Profiles.parse(W, "")));
    }

    @Test
    public void codecRoundTripsEscapingNewlinesAndUnicode() {
        Set<String> hidden =
                new LinkedHashSet<>(Arrays.asList("com.pkg.one", "com.pkg_2", "org.example.a1"));
        assertEquals(
                0,
                new Profiles.Profile(W,
                                "kid",
                                "Kid",
                                Profiles.Kind.KID,
                                "",
                                new LinkedHashSet<>(
                                        Arrays.asList(
                                                "com.pkg,one",
                                                "line\nbreak",
                                                "p%z|q",
                                                "✓ 日本",
                                                "single")),
                                "",
                                null,
                                null,
                                0,
                                "")
                        .hidden.size());
        Profiles.Profile kid =
                new Profiles.Profile(W,
                        "kid-1",
                        "Kids ✓",
                        Profiles.Kind.KID,
                        "a,b\nc",
                        hidden,
                        "f1|Fun % 100\nline2",
                        HomeStyle.CONTENT,
                        "cozy",
                        3,
                        "Hello ✓ 日本語");
        Profiles.Profile adult = profile("me", "Me", Profiles.Kind.ADULT);
        ArrayList<Profiles.Profile> list = new ArrayList<>(Arrays.asList(adult, kid));
        String saved = Profiles.encode(W, list);
        ArrayList<String> lines = new ArrayList<>(Arrays.asList(saved.split("\n", -1)));
        assertEquals("each record is one line", 2, lines.size());
        assertTrue(saved.contains("Kids ✓"));
        assertTrue(saved.contains("%0A"));
        assertEquals(list, Profiles.parse(W, saved));
        assertEquals(saved, Profiles.encode(W, Profiles.parse(W, saved)));
    }

    @Test
    public void malformedTruncatedDuplicateOversizeAndUnknownKindsFallBackSafely() {
        String kidOnly =
                Profiles.encode(W,
                        Collections.singletonList(profile("kid", "Kid", Profiles.Kind.KID)));
        // A registry with no adult is rejected as a whole, falling back to Me.
        assertEquals("me", Profiles.parse(W, kidOnly).get(0).id);
        assertEquals(Profiles.Kind.ADULT, Profiles.parse(W, kidOnly).get(0).kind);
        // Malformed / truncated percent escapes and unknown kinds drop those records.
        assertEquals("me", Profiles.parse(W, "me|Me|bogus|||widgets|comfortable|0|\n").get(0).id);
        assertEquals("me", Profiles.parse(W, "me|Me|adult|%ZZ||widgets|comfortable|0|").get(0).id);
        assertEquals("me", Profiles.parse(W, "me|Me|adult|short").get(0).id);
        assertEquals("me", Profiles.parse(W, "BAD|Bad|adult||||widgets|comfortable|0|").get(0).id);
        assertEquals("me", Profiles.parse(W, "../me|Bad|adult||||widgets|comfortable|0|").get(0).id);
        // Duplicate ids keep the first valid record and still satisfy the adult invariant.
        String duplicate =
                Profiles.encode(W,
                                Arrays.asList(
                                        profile("me", "First", Profiles.Kind.ADULT),
                                        profile("kid", "Kid", Profiles.Kind.KID)))
                        + "\n"
                        + Profiles.encode(W,
                                Collections.singletonList(
                                        profile("kid", "Second", Profiles.Kind.KID)));
        ArrayList<Profiles.Profile> parsed = Profiles.parse(W, duplicate);
        assertEquals(2, parsed.size());
        assertEquals("Kid", Profiles.find(parsed, "kid").name);
        // Extra records over the cap are dropped, never more than MAX_PROFILES.
        StringBuilder broken = new StringBuilder();
        for (int i = 0; i < Profiles.MAX_PROFILES + 4; i++) {
            if (i > 0) broken.append('\n');
            broken.append(profile("p" + i, "P" + i, Profiles.Kind.ADULT)).append("|ignored");
        }
        assertEquals(
                "unparseable records fall back to Me", 1, Profiles.parse(W, broken.toString()).size());
        ArrayList<Profiles.Profile> over = new ArrayList<>();
        for (int i = 0; i < Profiles.MAX_PROFILES + 4; i++)
            over.add(profile("p" + i, "P" + i, i == 0 ? Profiles.Kind.ADULT : Profiles.Kind.KID));
        ArrayList<Profiles.Profile> limit = Profiles.parse(W, Profiles.encode(W, over));
        assertEquals(Profiles.MAX_PROFILES, limit.size());
        assertEquals("p0", limit.get(0).id);
        assertEquals("p0", Profiles.encode(W, over).split("\n")[0].split("\\|")[0]);
        // Raw text with > MAX_PROFILES valid encoded records is capped at the first 8.
        StringBuilder rawMany = new StringBuilder("me|Me|adult||||widgets|comfortable|0|");
        for (int i = 1; i <= Profiles.MAX_PROFILES + 2; i++)
            rawMany.append("\np")
                    .append(i)
                    .append("|P")
                    .append(i)
                    .append("|kid||||widgets|comfortable|0|");
        ArrayList<Profiles.Profile> rawParsed = Profiles.parse(W, rawMany.toString());
        assertEquals(Profiles.MAX_PROFILES, rawParsed.size());
        assertEquals("me", rawParsed.get(0).id);
        assertFalse(Profiles.isCanonical(W, rawMany.toString()));
        assertFalse(Profiles.isCanonical(W, duplicate));
        String canonical =
                Profiles.encode(W,
                        Arrays.asList(
                                profile("me", "Me", Profiles.Kind.ADULT),
                                profile("kid", "Kid", Profiles.Kind.KID)));
        assertTrue(Profiles.isCanonical(W, canonical));
        assertFalse(Profiles.isCanonical(W, ""));
        assertFalse(Profiles.isCanonical(W, null));
        assertFalse(Profiles.isCanonical(W, "garbage"));
    }

    @Test
    public void nullKindFailsClosedAndWithKindDoesNotPromote() {
        Profiles.Profile unknown = new Profiles.Profile(W, "kid", "Kid", null);
        assertEquals(Profiles.Kind.KID, unknown.kind);
        assertEquals(Profiles.Kind.KID, unknown.withKind(null).kind);
        assertEquals(Profiles.Kind.KID, unknown.withKind(Profiles.Kind.KID).kind);
        Profiles.Profile adult = profile("me", "Me", Profiles.Kind.ADULT);
        assertEquals(Profiles.Kind.ADULT, adult.withKind(null).kind);
        assertEquals(Profiles.Kind.KID, adult.withKind(Profiles.Kind.KID).kind);
    }

    @Test
    public void packageValidationIsStrict() {
        for (String pkg :
                new String[] {"com.a", "com.example.app", "a.b", "org.example_a1.App2", "A.B"})
            assertTrue(pkg, Profiles.validPkg(pkg));
        for (String pkg :
                new String[] {
                    null,
                    "",
                    "a",
                    "single",
                    "1com.a",
                    "com.1a",
                    "com..a",
                    ".com.a",
                    "com.a.",
                    "com.a-b",
                    "com.a,b",
                    "com.a/b",
                    "com.a?b",
                    "com.a b",
                    "com.a\nb",
                    "com.a/evil",
                    "com.a.evil" + new String(new char[260]).replace('\0', 'x')
                }) assertFalse(String.valueOf(pkg), Profiles.validPkg(pkg));
    }

    @Test
    public void namesAreTrimmedBoundedAndFallbackSafely() {
        assertEquals("Me", profile("me", "  ", Profiles.Kind.ADULT).name);
        assertEquals("Profile", profile("kid", "\n", Profiles.Kind.KID).name);
        String longName = new String(new char[80]).replace('\0', 'a');
        Profiles.Profile trimmed = profile("me", " " + longName + " ", Profiles.Kind.ADULT);
        assertEquals(Profiles.MAX_NAME, trimmed.name.codePointCount(0, trimmed.name.length()));
        String unicode = new String(new char[50]).replace("\0", "✓");
        assertEquals(
                40,
                profile("me", unicode, Profiles.Kind.ADULT)
                        .name
                        .codePointCount(
                                0, profile("me", unicode, Profiles.Kind.ADULT).name.length()));
    }

    @Test
    public void personalisationValuesNormalizeSafely() {
        Profiles.Profile p =
                new Profiles.Profile(W,
                        "me",
                        "Me",
                        Profiles.Kind.ADULT,
                        null,
                        new HashSet<>(Arrays.asList(null, "", "com.ok.app", "bad\npkg", "single")),
                        null,
                        "nonsense",
                        "huge",
                        -4,
                        "  Hi  ");
        assertEquals("", p.order);
        assertEquals(Collections.singleton("com.ok.app"), p.hidden);
        assertEquals("", p.folders);
        assertEquals(HomeStyle.WIDGETS, p.homeStyle);
        assertEquals("comfortable", p.layoutSize);
        assertEquals(0, p.wallpaper);
        assertEquals("Hi", p.greeting);
        HashSet<String> copy = new HashSet<>(p.hidden);
        copy.add("x");
        assertEquals(1, p.hidden.size());
    }

    @Test
    public void registryOperationsValidateAndKeepAnAdult() {
        ArrayList<Profiles.Profile> list = Profiles.defaultRegistry(W);
        ArrayList<Profiles.Profile> added =
                Profiles.add(W, list, profile("kid", "Kid", Profiles.Kind.KID));
        assertEquals(2, added.size());
        assertEquals(1, list.size());
        assertEquals(
                "duplicate id refused",
                2,
                Profiles.add(W, added, profile("kid", "X", Profiles.Kind.KID)).size());
        assertEquals(
                "invalid id refused",
                2,
                Profiles.add(W, added, profile("Bad Id", "X", Profiles.Kind.KID)).size());
        assertEquals(
                "missing id refused",
                2,
                Profiles.add(W, added, profile(null, "X", Profiles.Kind.KID)).size());
        ArrayList<Profiles.Profile> renamed = Profiles.rename(W, added, "kid", "  Kiddo  ");
        assertEquals("Kiddo", Profiles.find(renamed, "kid").name);
        assertEquals(
                "blank rename refused",
                "Kiddo",
                Profiles.find(Profiles.rename(W, renamed, "kid", " "), "kid").name);
        Profiles.Profile kid = Profiles.find(renamed, "kid");
        assertEquals(
                "unknown id rename is unchanged", renamed, Profiles.rename(W, renamed, "ghost", "G"));
        assertTrue(Profiles.delete(W, renamed, "kid").size() == 1);
        assertEquals("last adult cannot be deleted", 2, Profiles.delete(W, added, "me").size());
        assertEquals("me", Profiles.find(Profiles.delete(W, added, "me"), "me").id);
        // Kind changes: last adult cannot become a kid; another adult can, and then me can be
        // deleted.
        assertEquals(2, Profiles.setKind(W, added, "me", Profiles.Kind.KID).size());
        assertEquals(
                "me", Profiles.find(Profiles.setKind(W, added, "me", Profiles.Kind.KID), "me").id);
        assertEquals(
                Profiles.Kind.ADULT,
                Profiles.find(Profiles.setKind(W, added, "me", Profiles.Kind.KID), "me").kind);
        ArrayList<Profiles.Profile> secondAdult =
                Profiles.add(W, added, profile("alex", "Alex", Profiles.Kind.ADULT));
        ArrayList<Profiles.Profile> changed =
                Profiles.setKind(W, secondAdult, "alex", Profiles.Kind.KID);
        assertEquals(Profiles.Kind.KID, Profiles.find(changed, "alex").kind);
        ArrayList<Profiles.Profile> meKid = Profiles.setKind(W, changed, "me", Profiles.Kind.KID);
        assertEquals(
                "no adult left refuses change",
                Profiles.Kind.ADULT,
                Profiles.find(meKid, "me").kind);
        assertEquals(2, Profiles.delete(W, secondAdult, "me").size());
        assertNull(Profiles.find(Profiles.delete(W, secondAdult, "me"), "me"));
        // Over-cap add is refused.
        ArrayList<Profiles.Profile> full = Profiles.defaultRegistry(W);
        for (int i = 1; i < Profiles.MAX_PROFILES; i++)
            full.add(profile("p" + i, "P" + i, Profiles.Kind.KID));
        assertEquals(
                Profiles.MAX_PROFILES,
                Profiles.add(W, full, profile("extra", "Extra", Profiles.Kind.KID)).size());
        // Update preserves fields and refuses removing the last adult.
        Profiles.Profile kid2 =
                new Profiles.Profile(W,
                        "kid",
                        "New",
                        Profiles.Kind.KID,
                        "a",
                        Collections.singleton("com.x.hidden"),
                        "f|F|a",
                        "content",
                        "cozy",
                        4,
                        "Hey");
        ArrayList<Profiles.Profile> updated = Profiles.update(W, added, kid2);
        assertEquals(kid2, Profiles.find(updated, "kid"));
        assertEquals(added, Profiles.update(W, added, profile("me", "Me", Profiles.Kind.KID)));
        assertEquals(added, Profiles.update(W, added, profile("ghost", "G", Profiles.Kind.ADULT)));
        assertEquals(kid, Profiles.find(renamed, "kid"));
        // Active id falls back to "me" or another adult when saved is missing/invalid.
        assertEquals("kid", Profiles.activeId(added, "kid"));
        assertEquals("me", Profiles.activeId(added, "ghost"));
        assertEquals("alex", Profiles.activeId(secondAdult, "alex"));
        assertEquals("me", Profiles.activeId(secondAdult, "ghost"));
        assertEquals("me", Profiles.activeId(added, null));
        // 0.9.x shared tile art goes to an adult, never to a Kid who happens to be active.
        assertEquals("me", Profiles.legacyArtOwner(added, "kid"));
        assertEquals("me", Profiles.legacyArtOwner(added, "me"));
        ArrayList<Profiles.Profile> noMe = new ArrayList<>();
        noMe.add(profile("kid", "Kid", Profiles.Kind.KID));
        noMe.add(profile("alex", "Alex", Profiles.Kind.ADULT));
        assertEquals("alex", Profiles.legacyArtOwner(noMe, "kid"));
        ArrayList<Profiles.Profile> kidOnly = new ArrayList<>();
        kidOnly.add(profile("kid", "Kid", Profiles.Kind.KID));
        assertEquals("kid", Profiles.legacyArtOwner(kidOnly, "kid"));
        assertEquals("me", Profiles.legacyArtOwner(null, null));
        // Package cleaning keeps valid unique-ish packages and drops malformed ones.
        assertEquals(
                new HashSet<>(Arrays.asList("com.a", "com.b")),
                Profiles.cleanPackages(new HashSet<>(Arrays.asList("com.a", "com.b", "bad", null))));
        assertTrue(Profiles.cleanPackages(null).isEmpty());
    }

    private static Words localeWords(final String defaultName, final String fallbackName) {
        return new Words() {
            @Override
            public String stringName(String name, Object... args) {
                if ("profiles_default_name".equals(name)) return defaultName;
                if ("profiles_fallback_name".equals(name)) return fallbackName;
                return TestStrings.words().stringName(name, args);
            }

            @Override
            public String pluralName(String name, int quantity, Object... args) {
                return TestStrings.words().pluralName(name, quantity, args);
            }
        };
    }

    @Test
    public void defaultAndFallbackNamesAreLocalizedResourcesNotLiterals() {
        assertEquals("Me", TestStrings.get("profiles_default_name"));
        assertEquals("Profile", TestStrings.get("profiles_fallback_name"));
        Words pseudo = localeWords("[Me-pseudo]", "[Profile-pseudo]");
        assertEquals("[Me-pseudo]", Profiles.defaultRegistry(pseudo).get(0).name);
        assertEquals("[Me-pseudo]", Profiles.parse(pseudo, "").get(0).name);
        assertEquals("[Me-pseudo]", Profiles.parse(pseudo, "not a profile").get(0).name);
        Profiles.Profile blankKid =
                new Profiles.Profile(pseudo, "kid", " \n", Profiles.Kind.KID);
        assertEquals("[Profile-pseudo]", blankKid.name);
        assertEquals("[Profile-pseudo]", Profiles.displayName(blankKid, pseudo));
        // Display fallback via resources even if a stored name became blank/invalid.
        Words emptyFallback = localeWords("", "");
        Profiles.Profile blankStored =
                new Profiles.Profile(emptyFallback, "kid", " ", Profiles.Kind.KID);
        assertEquals("[Profile-pseudo]", Profiles.displayName(blankStored, pseudo));
        assertEquals("[Me-pseudo]", Profiles.displayName(
                new Profiles.Profile(emptyFallback, "me", "", Profiles.Kind.ADULT), pseudo));
        // Stored user names (including older stored "Me" defaults) are user data, never renamed.
        Profiles.Profile storedOld =
                new Profiles.Profile(TestStrings.words(), "me", "Me", Profiles.Kind.ADULT);
        assertEquals("Me", Profiles.displayName(storedOld, pseudo));
        assertEquals(
                "Me",
                Profiles.parse(pseudo, "me|Me|adult||||widgets|comfortable|0|").get(0).name);
    }
}
