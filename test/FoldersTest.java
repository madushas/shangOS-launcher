package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class FoldersTest {
    private static List<Folders.Folder> one(String id, String name, String... pkgs) {
        return Collections.singletonList(new Folders.Folder(id, name, Arrays.asList(pkgs)));
    }

    private static List<String> pkgs(List<Folders.Folder> folders, String id) {
        Folders.Folder f = Folders.find(folders, id);
        return f == null ? null : f.pkgs;
    }

    @Test
    public void roundTripsSpacesUnicodePercentPipeCommaAndLengthLimits() {
        List<Folders.Folder> in =
                Arrays.asList(
                        new Folders.Folder("Fun_1", "  TV & Café  ", Arrays.asList("a.b", "c-d")),
                        new Folders.Folder("x2", "100% | a,b", Arrays.asList("e|f", "g,h%)")));
        String saved = Folders.serialize(in);
        ArrayList<Folders.Folder> out = Folders.parse(saved);
        assertEquals(2, out.size());
        assertEquals("Fun_1", out.get(0).id);
        assertEquals("TV & Café", out.get(0).name);
        assertEquals(Arrays.asList("a.b", "c-d"), out.get(0).pkgs);
        assertEquals("100% | a,b", out.get(1).name);
        assertEquals(Arrays.asList("e|f", "g,h%)"), out.get(1).pkgs);
        assertEquals(saved, Folders.serialize(out));
        assertTrue(saved.contains("%7C"));
        assertTrue(saved.contains("%2C"));
        assertTrue(saved.contains("%25"));
    }

    @Test
    public void namesCountVisibleCodePointsAndRejectControlsAndLongValues() {
        String emoji = "\uD83D\uDE00"; // one code point, two chars
        StringBuilder twentyFour = new StringBuilder();
        for (int i = 0; i < 24; i++) twentyFour.append(emoji);
        assertEquals(24, twentyFour.codePointCount(0, twentyFour.length()));
        String saved =
                Folders.serialize(
                        Collections.singletonList(
                                new Folders.Folder("ok", twentyFour.toString(), null)));
        assertEquals(twentyFour.toString(), Folders.parse(saved).get(0).name);

        assertNull(Folders.cleanName("   "));
        assertNull(Folders.cleanName("a\nb"));
        assertNull(Folders.cleanName(twentyFour + "x"));
        assertEquals("short", Folders.cleanName("  short "));
        assertTrue(Folders.validId("A-z_09"));
        assertFalse(Folders.validId("has space"));
        assertFalse(Folders.validId("x".repeat(25)));
        assertFalse(Folders.validId(""));
        assertFalse(Folders.validId(null));
    }

    @Test
    public void malformedRecordDropsOnlyItself() {
        String good = "ok|Good|a";
        String badEscape = "bad|Bad%ZZ|b";
        String tooFew = "only|two";
        String tooMany = "a|b|c|d";
        String invalidId = "bad id|Bad|c";
        String longName = "x|" + "n".repeat(25) + "|d";
        String saved =
                String.join(
                        "\n",
                        badEscape,
                        "",
                        tooFew,
                        good,
                        tooMany,
                        invalidId,
                        longName,
                        "broken%2");
        ArrayList<Folders.Folder> out = Folders.parse(saved);
        assertEquals(1, out.size());
        assertEquals("ok", out.get(0).id);
        assertEquals("Good", out.get(0).name);

        assertTrue(Folders.parse(null).isEmpty());
        assertTrue(Folders.parse("").isEmpty());
        assertEquals("", Folders.serialize(null));
        assertEquals("", Folders.serialize(Collections.emptyList()));
    }

    @Test
    public void duplicatesAndLimitsAreDroppedSafely() {
        // 16 valid folders; the 17th is dropped.
        ArrayList<Folders.Folder> many = new ArrayList<>();
        for (int i = 0; i < 17; i++) many.add(new Folders.Folder("f" + i, "Folder " + i, null));
        assertEquals(Folders.MAX_FOLDERS, Folders.serialize(many).split("\n").length);

        // Duplicate id and duplicate app membership: first folder wins.
        String saved = "one|First|a,b\none|Second|c\ntwo|Other|b,d\nthree|Empty|\nfour|Dup|a,,e";
        ArrayList<Folders.Folder> out = Folders.parse(saved);
        assertEquals(4, out.size());
        assertEquals("First", Folders.find(out, "one").name);
        assertEquals(Arrays.asList("a", "b"), pkgs(out, "one"));
        assertEquals(Arrays.asList("d"), pkgs(out, "two"));
        assertEquals(Collections.emptyList(), pkgs(out, "three"));
        assertEquals(Arrays.asList("e"), pkgs(out, "four"));
    }

    @Test
    public void folderObjectsCopyTheirLists() {
        ArrayList<String> input = new ArrayList<>(Arrays.asList("a", "b"));
        Folders.Folder f = new Folders.Folder("id", "Name", input);
        input.add("c");
        assertEquals(Arrays.asList("a", "b"), f.pkgs);
        Folders.Folder g = f.withPkgs(Arrays.asList("x"));
        assertEquals(Arrays.asList("a", "b"), f.pkgs);
        assertEquals(Arrays.asList("x"), g.pkgs);
        Folders.Folder r = f.rename("New");
        assertEquals("New", r.name);
        assertEquals("Name", f.name);
    }

    @Test
    public void findFolderOfWithFolderAndRename() {
        List<Folders.Folder> folders =
                Folders.withFolder(Collections.emptyList(), "f1", "  Favourites  ", "yt");
        assertEquals(1, folders.size());
        assertEquals("Favourites", Folders.find(folders, "f1").name);
        assertEquals("f1", Folders.folderOf(folders, "yt"));
        assertNull(Folders.folderOf(folders, "other"));
        assertNotNull(Folders.find(folders, "f1"));

        // Invalid id/name or existing id returns an unchanged copy, not the same list.
        assertTrue(Folders.withFolder(Collections.emptyList(), "bad id", "Name", "a").isEmpty());
        assertTrue(Folders.withFolder(Collections.emptyList(), "ok", "  ", "a").isEmpty());
        List<Folders.Folder> same = Folders.withFolder(folders, "f1", "Other", "b");
        assertEquals(folders.get(0).name, same.get(0).name);

        // firstPkg moves out of any other folder.
        List<Folders.Folder> moved = Folders.withFolder(folders, "f2", "Second", "yt");
        assertEquals(2, moved.size());
        assertTrue(pkgs(moved, "f1").isEmpty());
        assertEquals(Collections.singletonList("yt"), pkgs(moved, "f2"));

        // Max folders returns unchanged copy.
        ArrayList<Folders.Folder> full = new ArrayList<>();
        for (int i = 0; i < Folders.MAX_FOLDERS; i++)
            full.add(new Folders.Folder("f" + i, "N" + i, null));
        assertEquals(Folders.MAX_FOLDERS, Folders.withFolder(full, "extra", "E", null).size());
        assertNull(Folders.find(Folders.withFolder(full, "extra", "E", null), "extra"));

        List<Folders.Folder> renamed = Folders.rename(folders, "f1", "  TV  ");
        assertEquals("TV", Folders.find(renamed, "f1").name);
        assertEquals("Favourites", Folders.find(folders, "f1").name);
        assertEquals("Favourites", Folders.find(Folders.rename(folders, "f1", " "), "f1").name);
        assertEquals("Favourites", Folders.find(Folders.rename(folders, "nope", "TV"), "f1").name);
    }

    @Test
    public void deleteAddAppAndRemoveAppNeverMutateInputs() {
        List<Folders.Folder> folders =
                Arrays.asList(
                        new Folders.Folder("f1", "One", Arrays.asList("a", "b")),
                        new Folders.Folder("f2", "Two", Arrays.asList("c")));

        List<Folders.Folder> added = Folders.addApp(folders, "f2", "a");
        assertEquals(Arrays.asList("b"), pkgs(added, "f1"));
        assertEquals(Arrays.asList("c", "a"), pkgs(added, "f2"));
        assertEquals("an app belongs to one folder", null, conflictingFolder(added, "a", "f2"));
        // adding an app already in the target leaves the order unchanged
        assertEquals(Arrays.asList("c", "a"), pkgs(Folders.addApp(added, "f2", "a"), "f2"));
        // unknown folder / empty package does nothing
        assertEquals(
                Collections.singletonList("c"), pkgs(Folders.addApp(folders, "nope", "z"), "f2"));
        assertTrue(Folders.addApp(Collections.emptyList(), "f2", "a").isEmpty());
        assertEquals(Arrays.asList("c"), pkgs(Folders.addApp(folders, "f2", " "), "f2"));

        List<Folders.Folder> removed = Folders.removeApp(folders, "a");
        assertEquals(Collections.singletonList("b"), pkgs(removed, "f1"));
        assertEquals(Arrays.asList("a", "b"), pkgs(folders, "f1")); // input untouched

        List<Folders.Folder> deleted = Folders.delete(folders, "f1");
        assertEquals(1, deleted.size());
        assertNull(Folders.find(deleted, "f1"));
        assertEquals(1, deleted.get(0).pkgs.size());
        assertEquals("members not deleted", "c", deleted.get(0).pkgs.get(0));

        assertTrue(Folders.withFolder(null, "a", "A", null).size() == 1);
        assertTrue(Folders.removeApp(null, "x").isEmpty());
        assertTrue(Folders.delete(null, "x").isEmpty());
    }

    private static String conflictingFolder(
            List<Folders.Folder> folders, String pkg, String expected) {
        int count = 0;
        for (Folders.Folder f : folders) if (f.pkgs.contains(pkg)) count++;
        return count == 1 && Folders.folderOf(folders, pkg).equals(expected) ? null : "conflict";
    }

    @Test
    public void serializationAlsoDropsInvalidAndDuplicateEntries() {
        List<Folders.Folder> dirty =
                Arrays.asList(
                        null,
                        new Folders.Folder("bad id", "Bad", null),
                        new Folders.Folder("ok", " ", null),
                        new Folders.Folder("ok", "Good", Arrays.asList("", "a", "a")),
                        new Folders.Folder("ok", "Dup", Collections.singletonList("b")));
        ArrayList<Folders.Folder> clean = Folders.parse(Folders.serialize(dirty));
        assertEquals(1, clean.size());
        assertEquals("Good", clean.get(0).name);
        assertEquals(Collections.singletonList("a"), clean.get(0).pkgs);
        assertTrue(Folders.parse("a|b").isEmpty());
    }
}
