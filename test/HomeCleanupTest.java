package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;

public class HomeCleanupTest {
    @Test
    public void dropsUninstalledNamesFoldersAndLayoutTokensAndReconciles() {
        String names = AppNames.set(AppNames.set("", "gone", "Gone"), "keep", "Kept");
        String folders =
                Folders.serialize(
                        Arrays.asList(
                                new Folders.Folder("one", "One", Arrays.asList("gone", "keep")),
                                new Folders.Folder("empty", "Empty", Arrays.asList("gone")),
                                new Folders.Folder("two", "Two", Arrays.asList("hidden"))));
        String layout = "a:gone\nf:one\nf:empty\na:keep\nf:two\na:hidden\na:new";
        HomeCleanup.Result result =
                HomeCleanup.clean(
                        names,
                        folders,
                        layout,
                        Arrays.asList("keep", "hidden", "new", "missing"),
                        new HashSet<>(Collections.singletonList("hidden")),
                        Arrays.asList("keep", "hidden", "new"));
        assertEquals("keep|Kept", result.appNames);
        assertEquals(
                Folders.serialize(
                        Arrays.asList(
                                new Folders.Folder("one", "One", Collections.singletonList("keep")),
                                new Folders.Folder(
                                        "two", "Two", Collections.singletonList("hidden")))),
                result.folders);
        assertEquals("f:one\na:new", result.homeLayout);
    }

    @Test
    public void nullInstalledLeavesEverythingAloneAndMalformedInputIsSafe() {
        HomeCleanup.Result unchanged =
                HomeCleanup.clean("bad%ZZ|x", "bad", "bogus", null, null, null);
        assertEquals("bad%ZZ|x", unchanged.appNames);
        assertEquals("bad", unchanged.folders);
        assertEquals("bogus", unchanged.homeLayout);

        HomeCleanup.Result malformed =
                HomeCleanup.clean(
                        "a|A\nbad line\nb|B",
                        "bad\nok|Ok|a",
                        "junk\na:a\na:b",
                        Collections.singletonList("a"),
                        Collections.emptySet(),
                        Arrays.asList("a", "b"));
        assertEquals("a|A\nb|B", malformed.appNames);
        assertEquals(
                Folders.serialize(
                        Collections.singletonList(
                                new Folders.Folder("ok", "Ok", Collections.singletonList("a")))),
                malformed.folders);
        // Hidden apps stay out of Home; installed visible ones are appended in order.
        HomeCleanup.Result visible =
                HomeCleanup.clean(
                        "",
                        "",
                        "a:a",
                        Arrays.asList("b", "a"),
                        new HashSet<>(Collections.singletonList("b")),
                        Arrays.asList("a", "b", "c"));
        assertEquals("a:a\na:c", visible.homeLayout);
    }

    @Test
    public void emptyOrTransientInstalledListLeavesPersonalisationUntouched() {
        String names = AppNames.set(AppNames.set("", "a", "Alpha"), "b", "Beta");
        String folders =
                Folders.serialize(
                        Collections.singletonList(
                                new Folders.Folder("fun", "Fun", Arrays.asList("a", "b"))));
        String layout = "a:c\nf:fun\na:a";
        for (Collection<String> installed :
                Arrays.<Collection<String>>asList(
                        Collections.emptyList(),
                        Collections.singletonList((String) null),
                        Arrays.asList((String) null, (String) null))) {
            HomeCleanup.Result result =
                    HomeCleanup.clean(
                            names,
                            folders,
                            layout,
                            Arrays.asList("a", "b", "c"),
                            Collections.emptySet(),
                            installed);
            assertEquals(names, result.appNames);
            assertEquals(folders, result.folders);
            assertEquals(layout, result.homeLayout);
        }
    }
}
