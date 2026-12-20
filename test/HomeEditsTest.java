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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class HomeEditsTest {
    private static List<String> keys(List<HomeItem> items) {
        ArrayList<String> out = new ArrayList<>();
        for (HomeItem item : items) out.add(item.key());
        return out;
    }

    private static List<String> tags(List<Folders.Folder> folders) {
        ArrayList<String> out = new ArrayList<>();
        for (Folders.Folder f : folders) out.add(f.id + ":" + String.join(",", f.pkgs));
        return out;
    }

    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    @Test
    public void nextFolderIdUsesFreeFOneToF16AndStopsAtTheLimit() {
        assertEquals("f1", HomeEdits.nextFolderId(Collections.emptyList()));
        List<Folders.Folder> folders =
                Arrays.asList(
                        new Folders.Folder("f1", "One", null), new Folders.Folder("x", "X", null));
        assertEquals("f2", HomeEdits.nextFolderId(folders));
        ArrayList<Folders.Folder> full = new ArrayList<>();
        for (int i = 1; i <= Folders.MAX_FOLDERS; i++)
            full.add(new Folders.Folder("f" + i, "N" + i, null));
        assertNull(HomeEdits.nextFolderId(full));
        // With f1..f14 and a custom id (15 folders), f15 is free.
        full.remove(Folders.MAX_FOLDERS - 1);
        full.remove(Folders.MAX_FOLDERS - 2);
        full.add(new Folders.Folder("custom", "C", null));
        assertEquals("f15", HomeEdits.nextFolderId(full));
    }

    @Test
    public void movingAppIntoNewFolderPlacesFolderAtAppsHomePosition() {
        List<HomeItem> items = HomeLayout.parse("a:a\na:b\nf:old\na:c");
        List<Folders.Folder> folders =
                Arrays.asList(new Folders.Folder("old", "Old", Arrays.asList("c")));
        HomeEdits.Result result =
                HomeEdits.moveToFolder(folders, items, "b", null, "  Favourites  ");
        assertFalse(result.folderFull || result.invalidName);
        assertEquals("f:f1", result.focusKey);
        assertEquals(Arrays.asList("a:a", "f:f1", "f:old", "a:c"), keys(result.items));
        assertEquals(Arrays.asList("old:c", "f1:b"), tags(result.folders));
        assertEquals("Favourites", Folders.find(result.folders, "f1").name);
        // inputs unchanged
        assertEquals(4, items.size());
        assertEquals(1, folders.size());
    }

    @Test
    public void movingIntoExistingFolderKeepsItsPositionAndRemovesTheAppToken() {
        List<HomeItem> items = HomeLayout.parse("a:a\nf:fun\na:b\na:c");
        List<Folders.Folder> folders =
                Arrays.asList(new Folders.Folder("fun", "Fun", Arrays.asList("x")));
        HomeEdits.Result result = HomeEdits.moveToFolder(folders, items, "b", "fun", null);
        assertEquals(Arrays.asList("a:a", "f:fun", "a:c"), keys(result.items));
        assertEquals("f:fun", result.focusKey);
        assertEquals(Arrays.asList("fun:x,b"), tags(result.folders));
        // a folder absent from the layout takes the app's old position
        HomeEdits.Result absent =
                HomeEdits.moveToFolder(
                        folders, HomeLayout.parse("a:a\na:b\na:c"), "b", "fun", null);
        assertEquals(Arrays.asList("a:a", "f:fun", "a:c"), keys(absent.items));
        // an app from the Apps tab (not top-level on Home) appends the folder
        HomeEdits.Result appended =
                HomeEdits.moveToFolder(folders, HomeLayout.parse("a:a\na:c"), "b", "fun", null);
        assertEquals(Arrays.asList("a:a", "a:c", "f:fun"), keys(appended.items));
        // from the Apps tab a new folder is appended at Home's end even when the app has a Home
        // token
        HomeEdits.Result fromApps =
                HomeEdits.moveToFolder(
                        Collections.emptyList(),
                        HomeLayout.parse("a:a\na:b\na:c"),
                        "b",
                        null,
                        "New",
                        false);
        assertEquals(Arrays.asList("a:a", "a:c", "f:f1"), keys(fromApps.items));
    }

    @Test
    public void existingFolderFromAppsUsesTheAppsHomePositionWhileNewFolderAppends() {
        List<Folders.Folder> folders =
                Collections.singletonList(
                        new Folders.Folder("fun", "Fun", Collections.singletonList("x")));
        List<HomeItem> home = HomeLayout.parse("a:a\na:b\na:c");
        // Existing folder chosen from the Apps tab: the app has a top-level Home token, so the
        // absent folder takes its place even though placeAtAppPosition is false.
        HomeEdits.Result existing = HomeEdits.moveToFolder(folders, home, "b", "fun", null, false);
        assertEquals(Arrays.asList("a:a", "f:fun", "a:c"), keys(existing.items));
        assertEquals("f:fun", existing.focusKey);
        assertEquals(Arrays.asList("fun:x,b"), tags(existing.folders));
        // Existing folder for an app not on Home appends.
        HomeEdits.Result notOnHome =
                HomeEdits.moveToFolder(
                        folders, HomeLayout.parse("a:a\na:c"), "b", "fun", null, false);
        assertEquals(Arrays.asList("a:a", "a:c", "f:fun"), keys(notOnHome.items));
        // New folder created from the Apps tab always appends, even when the app has a Home token.
        HomeEdits.Result newFromApps =
                HomeEdits.moveToFolder(folders, home, "b", null, "New", false);
        assertEquals(Arrays.asList("a:a", "a:c", "f:f1"), keys(newFromApps.items));
        // New folder created from Home takes the app's top-level position.
        HomeEdits.Result newFromHome =
                HomeEdits.moveToFolder(folders, home, "b", null, "New", true);
        assertEquals(Arrays.asList("a:a", "f:f1", "a:c"), keys(newFromHome.items));
    }

    @Test
    public void movingOutOfTheLastFolderDeletesItAndAppendsTheFolderWhenAbsent() {
        List<HomeItem> items = HomeLayout.parse("a:a\nf:old\na:c");
        List<Folders.Folder> folders =
                Arrays.asList(new Folders.Folder("old", "Old", Arrays.asList("b")));
        List<HomeItem> noFolder = HomeLayout.parse("a:a\na:c");
        HomeEdits.Result result = HomeEdits.moveToFolder(folders, noFolder, "b", null, "New");
        assertEquals(Arrays.asList("a:a", "a:c", "f:f1"), keys(result.items));
        assertEquals(Arrays.asList("f1:b"), tags(result.folders));
        // move the only app of the old folder to an existing folder
        List<Folders.Folder> two =
                Arrays.asList(
                        new Folders.Folder("old", "Old", Arrays.asList("b")),
                        new Folders.Folder("stay", "Stay", Arrays.asList("c")));
        HomeEdits.Result moved =
                HomeEdits.moveToFolder(
                        two, HomeLayout.parse("a:a\nf:old\nf:stay"), "b", "stay", null);
        assertEquals(Arrays.asList("a:a", "f:stay"), keys(moved.items));
        assertEquals(Arrays.asList("stay:c,b"), tags(moved.folders));
    }

    @Test
    public void movingRejectsBadNamesAndFullFolderLists() {
        HomeEdits.Result bad =
                HomeEdits.moveToFolder(
                        Collections.emptyList(), HomeLayout.parse("a:a"), "a", null, "   ");
        assertTrue(bad.invalidName);
        assertEquals(Arrays.asList("a:a"), keys(bad.items));
        ArrayList<Folders.Folder> full = new ArrayList<>();
        for (int i = 1; i <= Folders.MAX_FOLDERS; i++)
            full.add(new Folders.Folder("f" + i, "N" + i, null));
        HomeEdits.Result fullResult =
                HomeEdits.moveToFolder(full, HomeLayout.parse("a:a"), "a", null, "New");
        assertTrue(fullResult.folderFull);
        assertFalse(fullResult.invalidName);
        assertEquals(1, fullResult.items.size());
    }

    @Test
    public void removingFromFolderPlacesTheAppBesideItOrAtItsOldPosition() {
        List<Folders.Folder> folders =
                Arrays.asList(new Folders.Folder("fun", "Fun", Arrays.asList("a", "b")));
        HomeEdits.Result kept =
                HomeEdits.removeFromFolder(folders, HomeLayout.parse("f:fun\na:c"), "a");
        assertEquals(Arrays.asList("f:fun", "a:a", "a:c"), keys(kept.items));
        assertEquals("a", kept.focusKey);
        assertEquals(Arrays.asList("fun:b"), tags(kept.folders));

        HomeEdits.Result empty =
                HomeEdits.removeFromFolder(
                        Collections.singletonList(
                                new Folders.Folder("fun", "Fun", Arrays.asList("a"))),
                        HomeLayout.parse("a:x\nf:fun\na:y"),
                        "a");
        assertEquals(Arrays.asList("a:x", "a:a", "a:y"), keys(empty.items));
        assertEquals("a", empty.focusKey);
        assertTrue(empty.folders.isEmpty());
        // an already-present top-level app is not duplicated
        HomeEdits.Result dup =
                HomeEdits.removeFromFolder(folders, HomeLayout.parse("a:c\na:a"), "a");
        assertEquals(Arrays.asList("a:c", "a:a"), keys(dup.items));
    }

    @Test
    public void deletingAfolderReturnsVisibleMembersAtItsPositionAndFocusesTheNearest() {
        List<Folders.Folder> folders =
                Arrays.asList(
                        new Folders.Folder(
                                "fun", "Fun", Arrays.asList("m1", "hidden", "m1", "gone", "m2")));
        List<HomeItem> items = HomeLayout.parse("a:a\nf:fun\na:m2\na:z");
        HomeEdits.Result result =
                HomeEdits.deleteFolder(
                        folders, items, "fun", set("hidden"), set("a", "m1", "m2", "hidden", "z"));
        assertEquals(Arrays.asList("a:a", "a:m1", "a:m2", "a:z"), keys(result.items));
        assertEquals("m1", result.focusKey);
        assertTrue(result.folders.isEmpty());
        // empty result leaves focus null
        HomeEdits.Result none =
                HomeEdits.deleteFolder(
                        Collections.singletonList(new Folders.Folder("f", "F", null)),
                        HomeLayout.parse("f:f"),
                        "f",
                        null,
                        null);
        assertTrue(none.items.isEmpty());
        assertNull(none.focusKey);
        // folder not present is safe
        HomeEdits.Result missing = HomeEdits.deleteFolder(folders, items, "nope", null, null);
        assertEquals(outOfOrderKeys(items), outOfOrderKeys(missing.items));
        // If nothing returns, the next tile at that position gets focus.
        HomeEdits.Result hiddenOnly =
                HomeEdits.deleteFolder(
                        Collections.singletonList(new Folders.Folder("f", "F", Arrays.asList("h"))),
                        HomeLayout.parse("a:a\nf:f\na:b"),
                        "f",
                        set("h"),
                        set("a", "b", "h"));
        assertEquals(Arrays.asList("a:a", "a:b"), keys(hiddenOnly.items));
        assertEquals("b", hiddenOnly.focusKey);
    }

    private static List<String> outOfOrderKeys(List<HomeItem> items) {
        return keys(items);
    }

    @Test
    public void moveFirstMovesAppsAndFoldersToTheFront() {
        List<HomeItem> items = HomeLayout.parse("a:a\na:b\nf:fun\na:c");
        assertEquals(
                Arrays.asList("a:c", "a:a", "a:b", "f:fun"), keys(HomeEdits.moveFirst(items, "c")));
        assertEquals(
                Arrays.asList("f:fun", "a:a", "a:b", "a:c"),
                keys(HomeEdits.moveFirst(items, "f:fun")));
        assertEquals(keys(items), keys(HomeEdits.moveFirst(items, "missing")));
        assertEquals(4, items.size());
    }

    @Test
    public void hidingAnAppClearsFolderMembershipAndEmptyFolders() {
        List<Folders.Folder> folders =
                Arrays.asList(
                        new Folders.Folder("one", "One", Arrays.asList("a")),
                        new Folders.Folder("two", "Two", Arrays.asList("b", "c")));
        List<HomeItem> items = HomeLayout.parse("a:a\nf:one\nf:two\na:d");
        HomeEdits.Result result = HomeEdits.hideApp(folders, items, "b");
        assertEquals(Arrays.asList("one:a", "two:c"), tags(result.folders));
        assertEquals(Arrays.asList("a:a", "f:one", "f:two", "a:d"), keys(result.items));
        assertEquals("b", result.focusKey);

        HomeEdits.Result last = HomeEdits.hideApp(folders, items, "a");
        assertEquals(Arrays.asList("two:b,c"), tags(last.folders));
        assertEquals(Arrays.asList("f:two", "a:d"), keys(last.items));
        assertEquals("a", last.focusKey);

        // showing again strips any stale membership
        HomeEdits.Result shown = HomeEdits.showApp(folders, items, "b");
        assertEquals(Arrays.asList("one:a", "two:c"), tags(shown.folders));
    }

    @Test
    public void gridItemKeysKeepAppsAndFoldersApart() {
        App app = new App("com.a", "A", null);
        GridItem a = GridItem.app(app, "Custom A");
        assertEquals("com.a", a.key);
        assertEquals("Custom A", a.label);
        assertFalse(a.isFolder());
        assertNotNull(a.app);
        GridItem f =
                GridItem.folder(
                        new Folders.Folder("fun", "Fun", Arrays.asList("com.a")),
                        Collections.singletonList(app));
        assertEquals("f:fun", f.key);
        assertEquals("Fun", f.label);
        assertTrue(f.isFolder());
        assertEquals(1, f.members.size());
    }
}
