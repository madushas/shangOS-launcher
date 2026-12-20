package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class HomeLayoutTest {
    private static List<String> keys(List<HomeItem> items) {
        ArrayList<String> out = new ArrayList<>();
        for (HomeItem item : items) out.add(item.key());
        return out;
    }

    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    private static List<String> list(String... values) {
        return Arrays.asList(values);
    }

    private static String serialized(String saved) {
        return HomeLayout.serialize(HomeLayout.parse(saved));
    }

    @Test
    public void parseAndSerializeTokensInLinesOrCommasDroppingBadOnes() {
        String saved = "a:pkg.one\nf:fun\na:pkg.one\nbogus\na:\nf:bad id\n\n a:pkg.two , f:two ";
        ArrayList<HomeItem> items = HomeLayout.parse(saved);
        assertEquals(list("a:pkg.one", "f:fun", "a:pkg.two", "f:two"), keys(items));
        assertEquals("a:pkg.one\nf:fun\na:pkg.two\nf:two", HomeLayout.serialize(items));
        assertEquals("a:pkg.one", serialized("a:pkg.one\na:pkg.one"));
        assertTrue(HomeLayout.parse(null).isEmpty());
        assertTrue(HomeLayout.parse("").isEmpty());
        assertEquals("", HomeLayout.serialize(null));
        // serialize removes duplicates too
        assertEquals(
                "a:x",
                HomeLayout.serialize(Arrays.asList(HomeItem.app("x"), null, HomeItem.app("x"))));
    }

    @Test
    public void fromOrderSkipsHiddenAndEmitsFoldersAtFirstVisibleMember() {
        List<Folders.Folder> folders =
                Arrays.asList(
                        new Folders.Folder("f1", "One", list("b", "d")),
                        new Folders.Folder("f2", "Two", list("hiddenFolderApp")));
        ArrayList<HomeItem> items =
                HomeLayout.fromOrder(
                        list("a", "hidden", "b", "a", "", "c", "d", "hiddenFolderApp", "e"),
                        set("hidden", "hiddenFolderApp"),
                        folders);
        assertEquals(list("a:a", "f:f1", "a:c", "a:e"), keys(items));
        // A hidden first member moves the folder to its next visible member's position.
        assertEquals(
                list("a:a", "f:f1"),
                keys(HomeLayout.fromOrder(list("a", "b", "d"), set("b"), folders)));
        // Null/empty inputs are safe.
        assertTrue(HomeLayout.fromOrder(null, null, null).isEmpty());
        assertTrue(HomeLayout.fromOrder(Collections.emptyList(), null, null).isEmpty());
    }

    @Test
    public void reconcileDropsInvalidItemsKeepsOrderAndAppendsMissingApps() {
        List<Folders.Folder> folders =
                Arrays.asList(
                        new Folders.Folder("ok", "Ok", list("inFolder", "hiddenMember")),
                        new Folders.Folder("empty", "Empty", list("gone")),
                        new Folders.Folder("hiddenOnly", "Hidden", list("hiddenMember")));
        List<HomeItem> items =
                Arrays.asList(
                        HomeItem.app("b"),
                        HomeItem.app("gone"),
                        HomeItem.app("hidden"),
                        HomeItem.app("inFolder"),
                        HomeItem.folder("missing"),
                        HomeItem.folder("ok"),
                        HomeItem.folder("ok"),
                        HomeItem.folder("empty"),
                        HomeItem.folder("hiddenOnly"),
                        HomeItem.app("a"),
                        HomeItem.app("b"));
        ArrayList<HomeItem> out =
                HomeLayout.reconcile(
                        items,
                        list("c", "b", "hidden", "inFolder", "a", "newInOrder"),
                        set("hidden", "hiddenMember"),
                        folders,
                        list("a", "b", "c", "hidden", "inFolder", "hiddenMember", "extra"));
        assertEquals(list("a:b", "f:ok", "a:a", "a:c", "a:extra"), keys(out));
        // Inputs are unchanged.
        assertEquals(11, items.size());
        assertEquals(3, folders.size());
    }

    @Test
    public void reconcileRemovesFolderWithNoInstalledNonHiddenMember() {
        List<Folders.Folder> folders =
                Arrays.asList(
                        new Folders.Folder("ok", "Ok", list("x", "hidden")),
                        new Folders.Folder("gone", "Gone", list("missing")));
        ArrayList<HomeItem> out =
                HomeLayout.reconcile(
                        Arrays.asList(HomeItem.folder("ok"), HomeItem.folder("gone")),
                        Collections.emptyList(),
                        set("hidden"),
                        folders,
                        Arrays.asList("x", "hidden"));
        assertEquals(list("f:ok"), keys(out));
        List<HomeItem> onlyHidden =
                HomeLayout.reconcile(
                        Arrays.asList(HomeItem.folder("ok")),
                        Collections.emptyList(),
                        set("x", "hidden"),
                        folders,
                        Arrays.asList("x", "hidden"));
        assertTrue(onlyHidden.isEmpty());
    }

    @Test
    public void moveOverMatchesAppListSemantics() {
        List<HomeItem> items = HomeLayout.parse("a:a\na:b\nf:f\na:c\na:d");
        assertEquals(
                list("a:b", "a:a", "f:f", "a:c", "a:d"),
                keys(HomeLayout.moveOver(items, "a:a", "a:b", true)));
        assertEquals(
                list("a:a", "f:f", "a:b", "a:c", "a:d"),
                keys(HomeLayout.moveOver(items, "a:b", "f:f", true)));
        assertEquals(
                list("a:a", "f:f", "a:b", "a:c", "a:d"),
                keys(HomeLayout.moveOver(items, "a:b", "a:c", false)));
        assertEquals(
                list("a:a", "a:c", "a:b", "f:f", "a:d"),
                keys(HomeLayout.moveOver(items, "a:c", "a:b", false)));
        assertEquals(
                list("a:d", "a:a", "a:b", "f:f", "a:c"),
                keys(HomeLayout.moveOver(items, "a:d", "a:a", false)));
        assertEquals(keys(items), keys(HomeLayout.moveOver(items, "a:a", "a:a", true)));
        assertEquals(keys(items), keys(HomeLayout.moveOver(items, "a:a", "missing", true)));
        assertEquals(keys(items), keys(HomeLayout.moveOver(items, "missing", "a:a", true)));
        assertEquals(keys(items), keys(HomeLayout.moveOver(items, null, "a:a", true)));
        // input unchanged
        assertEquals(list("a:a", "a:b", "f:f", "a:c", "a:d"), keys(items));
        assertTrue(HomeLayout.moveOver(null, "a:a", "a:b", true).isEmpty());
    }

    @Test
    public void removeEnsureAndReplaceHelpers() {
        List<HomeItem> items = HomeLayout.parse("a:a\nf:f1\na:b\nf:f2\na:c");

        assertEquals(list("f:f1", "a:b", "f:f2", "a:c"), keys(HomeLayout.removeApp(items, "a")));
        assertEquals(keys(items), keys(HomeLayout.removeApp(items, null)));
        assertEquals(5, items.size());

        assertEquals(
                list("a:a", "f:f1", "a:b", "f:f2", "a:c"),
                keys(HomeLayout.ensureFolder(items, "f1")));
        assertEquals(
                list("a:a", "f:f1", "a:b", "f:f2", "a:c", "f:new"),
                keys(HomeLayout.ensureFolder(items, "new")));
        assertEquals(keys(items), keys(HomeLayout.ensureFolder(items, "bad id")));
        assertTrue(HomeLayout.ensureFolder(null, "new").size() == 1);

        assertEquals(list("a:a", "a:b", "f:f2", "a:c"), keys(HomeLayout.removeFolder(items, "f1")));
        assertEquals(keys(items), keys(HomeLayout.removeFolder(items, "nope")));

        ArrayList<HomeItem> replaced =
                HomeLayout.replaceFolderWithApps(
                        items, "f1", list("b", "hidden", "a", "b", "", "c"), set("hidden"));
        // a, b and c already exist elsewhere, so only the folder item disappears.
        assertEquals(list("a:a", "a:b", "f:f2", "a:c"), keys(replaced));
        // Input unchanged.
        assertEquals(5, items.size());
        ArrayList<HomeItem> plain =
                HomeLayout.replaceFolderWithApps(
                        HomeLayout.parse("a:x\nf:f1\na:y"),
                        "f1",
                        list("m", "hidden", "m", "n"),
                        set("hidden"));
        assertEquals(list("a:x", "a:m", "a:n", "a:y"), keys(plain));
        assertEquals(
                keys(items),
                keys(HomeLayout.replaceFolderWithApps(items, "nope", list("z"), null)));
        assertEquals(
                keys(items),
                keys(HomeLayout.replaceFolderWithApps(items, "bad id", list("z"), null)));
    }

    @Test
    public void reconcileEqualsFromOrderForMigrationCase() {
        List<Folders.Folder> folders =
                Collections.singletonList(new Folders.Folder("f", "F", list("x")));
        Set<String> hidden = set("h");
        List<String> order = list("a", "h", "x", "b");
        ArrayList<HomeItem> migrated = HomeLayout.fromOrder(order, hidden, folders);
        Collection<String> installed = list("a", "b", "c", "x", "h");
        ArrayList<HomeItem> rec = HomeLayout.reconcile(migrated, order, hidden, folders, installed);
        assertEquals(list("a:a", "f:f", "a:b", "a:c"), keys(rec));
        assertFalse(rec.isEmpty());
    }
}
