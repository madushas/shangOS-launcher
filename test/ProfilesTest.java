package dev.madusha.shangos;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class ProfilesTest {
    private static Profiles.Profile profile(String id, String name, Profiles.Kind kind) {
        return new Profiles.Profile(id, name, kind);
    }

    @Test
    public void defaultRegistryIsMeAdultWithSafeDefaults() {
        ArrayList<Profiles.Profile> list = Profiles.defaultRegistry();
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
        assertEquals(0, me.wallpaper);
        assertEquals("", me.greeting);
        assertEquals(list, Profiles.parse(""));
        assertEquals(list, Profiles.parse(null));
        assertEquals(list, Profiles.parse("not a profile"));
        assertEquals(Profiles.encode(list), Profiles.encode(Profiles.parse("")));
    }

    @Test
    public void codecRoundTripsEscapingNewlinesAndUnicode() {
        Set<String> hidden =
                new LinkedHashSet<>(Arrays.asList("com.pkg.one", "com.pkg_2", "org.example.a1"));
        assertEquals(
                0,
                new Profiles.Profile(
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
                new Profiles.Profile(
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
        String saved = Profiles.encode(list);
        ArrayList<String> lines = new ArrayList<>(Arrays.asList(saved.split("\n", -1)));
        assertEquals("each record is one line", 2, lines.size());
        assertTrue(saved.contains("Kids ✓"));
        assertTrue(saved.contains("%0A"));
        assertEquals(list, Profiles.parse(saved));
        assertEquals(saved, Profiles.encode(Profiles.parse(saved)));
    }

    @Test
    public void malformedTruncatedDuplicateOversizeAndUnknownKindsFallBackSafely() {
        String kidOnly =
                Profiles.encode(
                        Collections.singletonList(profile("kid", "Kid", Profiles.Kind.KID)));
        // A registry with no adult is rejected as a whole, falling back to Me.
        assertEquals("me", Profiles.parse(kidOnly).get(0).id);
        assertEquals(Profiles.Kind.ADULT, Profiles.parse(kidOnly).get(0).kind);
        // Malformed / truncated percent escapes and unknown kinds drop those records.
        assertEquals("me", Profiles.parse("me|Me|bogus|||widgets|comfortable|0|\n").get(0).id);
        assertEquals("me", Profiles.parse("me|Me|adult|%ZZ||widgets|comfortable|0|").get(0).id);
        assertEquals("me", Profiles.parse("me|Me|adult|short").get(0).id);
        assertEquals("me", Profiles.parse("BAD|Bad|adult||||widgets|comfortable|0|").get(0).id);
        assertEquals("me", Profiles.parse("../me|Bad|adult||||widgets|comfortable|0|").get(0).id);
        // Duplicate ids keep the first valid record and still satisfy the adult invariant.
        String duplicate =
                Profiles.encode(
                                Arrays.asList(
                                        profile("me", "First", Profiles.Kind.ADULT),
                                        profile("kid", "Kid", Profiles.Kind.KID)))
                        + "\n"
                        + Profiles.encode(
                                Collections.singletonList(
                                        profile("kid", "Second", Profiles.Kind.KID)));
        ArrayList<Profiles.Profile> parsed = Profiles.parse(duplicate);
        assertEquals(2, parsed.size());
        assertEquals("Kid", Profiles.find(parsed, "kid").name);
        // Extra records over the cap are dropped, never more than MAX_PROFILES.
        StringBuilder broken = new StringBuilder();
        for (int i = 0; i < Profiles.MAX_PROFILES + 4; i++) {
            if (i > 0) broken.append('\n');
            broken.append(profile("p" + i, "P" + i, Profiles.Kind.ADULT)).append("|ignored");
        }
        assertEquals(
                "unparseable records fall back to Me", 1, Profiles.parse(broken.toString()).size());
        ArrayList<Profiles.Profile> over = new ArrayList<>();
        for (int i = 0; i < Profiles.MAX_PROFILES + 4; i++)
            over.add(profile("p" + i, "P" + i, i == 0 ? Profiles.Kind.ADULT : Profiles.Kind.KID));
        ArrayList<Profiles.Profile> limit = Profiles.parse(Profiles.encode(over));
        assertEquals(Profiles.MAX_PROFILES, limit.size());
        assertEquals("p0", limit.get(0).id);
        assertEquals("p0", Profiles.encode(over).split("\n")[0].split("\\|")[0]);
        // Raw text with > MAX_PROFILES valid encoded records is capped at the first 8.
        StringBuilder rawMany = new StringBuilder("me|Me|adult||||widgets|comfortable|0|");
        for (int i = 1; i <= Profiles.MAX_PROFILES + 2; i++)
            rawMany.append("\np")
                    .append(i)
                    .append("|P")
                    .append(i)
                    .append("|kid||||widgets|comfortable|0|");
        ArrayList<Profiles.Profile> rawParsed = Profiles.parse(rawMany.toString());
        assertEquals(Profiles.MAX_PROFILES, rawParsed.size());
        assertEquals("me", rawParsed.get(0).id);
        assertFalse(Profiles.isCanonical(rawMany.toString()));
        assertFalse(Profiles.isCanonical(duplicate));
        String canonical =
                Profiles.encode(
                        Arrays.asList(
                                profile("me", "Me", Profiles.Kind.ADULT),
                                profile("kid", "Kid", Profiles.Kind.KID)));
        assertTrue(Profiles.isCanonical(canonical));
        assertFalse(Profiles.isCanonical(""));
        assertFalse(Profiles.isCanonical(null));
        assertFalse(Profiles.isCanonical("garbage"));
    }

    @Test
    public void nullKindFailsClosedAndWithKindDoesNotPromote() {
        Profiles.Profile unknown = new Profiles.Profile("kid", "Kid", null);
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
                new Profiles.Profile(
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
        ArrayList<Profiles.Profile> list = Profiles.defaultRegistry();
        ArrayList<Profiles.Profile> added =
                Profiles.add(list, profile("kid", "Kid", Profiles.Kind.KID));
        assertEquals(2, added.size());
        assertEquals(1, list.size());
        assertEquals(
                "duplicate id refused",
                2,
                Profiles.add(added, profile("kid", "X", Profiles.Kind.KID)).size());
        assertEquals(
                "invalid id refused",
                2,
                Profiles.add(added, profile("Bad Id", "X", Profiles.Kind.KID)).size());
        assertEquals(
                "missing id refused",
                2,
                Profiles.add(added, profile(null, "X", Profiles.Kind.KID)).size());
        ArrayList<Profiles.Profile> renamed = Profiles.rename(added, "kid", "  Kiddo  ");
        assertEquals("Kiddo", Profiles.find(renamed, "kid").name);
        assertEquals(
                "blank rename refused",
                "Kiddo",
                Profiles.find(Profiles.rename(renamed, "kid", " "), "kid").name);
        Profiles.Profile kid = Profiles.find(renamed, "kid");
        assertEquals(
                "unknown id rename is unchanged", renamed, Profiles.rename(renamed, "ghost", "G"));
        assertTrue(Profiles.delete(renamed, "kid").size() == 1);
        assertEquals("last adult cannot be deleted", 2, Profiles.delete(added, "me").size());
        assertEquals("me", Profiles.find(Profiles.delete(added, "me"), "me").id);
        // Kind changes: last adult cannot become a kid; another adult can, and then me can be
        // deleted.
        assertEquals(2, Profiles.setKind(added, "me", Profiles.Kind.KID).size());
        assertEquals(
                "me", Profiles.find(Profiles.setKind(added, "me", Profiles.Kind.KID), "me").id);
        assertEquals(
                Profiles.Kind.ADULT,
                Profiles.find(Profiles.setKind(added, "me", Profiles.Kind.KID), "me").kind);
        ArrayList<Profiles.Profile> secondAdult =
                Profiles.add(added, profile("alex", "Alex", Profiles.Kind.ADULT));
        ArrayList<Profiles.Profile> changed =
                Profiles.setKind(secondAdult, "alex", Profiles.Kind.KID);
        assertEquals(Profiles.Kind.KID, Profiles.find(changed, "alex").kind);
        ArrayList<Profiles.Profile> meKid = Profiles.setKind(changed, "me", Profiles.Kind.KID);
        assertEquals(
                "no adult left refuses change",
                Profiles.Kind.ADULT,
                Profiles.find(meKid, "me").kind);
        assertEquals(2, Profiles.delete(secondAdult, "me").size());
        assertNull(Profiles.find(Profiles.delete(secondAdult, "me"), "me"));
        // Over-cap add is refused.
        ArrayList<Profiles.Profile> full = Profiles.defaultRegistry();
        for (int i = 1; i < Profiles.MAX_PROFILES; i++)
            full.add(profile("p" + i, "P" + i, Profiles.Kind.KID));
        assertEquals(
                Profiles.MAX_PROFILES,
                Profiles.add(full, profile("extra", "Extra", Profiles.Kind.KID)).size());
        // Update preserves fields and refuses removing the last adult.
        Profiles.Profile kid2 =
                new Profiles.Profile(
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
        ArrayList<Profiles.Profile> updated = Profiles.update(added, kid2);
        assertEquals(kid2, Profiles.find(updated, "kid"));
        assertEquals(added, Profiles.update(added, profile("me", "Me", Profiles.Kind.KID)));
        assertEquals(added, Profiles.update(added, profile("ghost", "G", Profiles.Kind.ADULT)));
        assertEquals(kid, Profiles.find(renamed, "kid"));
        // Active id falls back to "me" or another adult when saved is missing/invalid.
        assertEquals("kid", Profiles.activeId(added, "kid"));
        assertEquals("me", Profiles.activeId(added, "ghost"));
        assertEquals("alex", Profiles.activeId(secondAdult, "alex"));
        assertEquals("me", Profiles.activeId(secondAdult, "ghost"));
        assertEquals("me", Profiles.activeId(added, null));
        // Package cleaning keeps valid unique-ish packages and drops malformed ones.
        assertEquals(
                new HashSet<>(Arrays.asList("com.a", "com.b")),
                Profiles.cleanPackages(new HashSet<>(Arrays.asList("com.a", "com.b", "bad", null))));
        assertTrue(Profiles.cleanPackages(null).isEmpty());
    }
}
