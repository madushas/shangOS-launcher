package dev.madusha.shangos;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;

/** Picking a tile up, moving it and putting it down, against a fake grid (3 tiles per row). */
public class GrabControllerTest {
    /** Tiles are plain package names; every call that reaches the grid or the host is logged. */
    private final List<String> log = new ArrayList<>();

    private final ArrayList<String> tiles = new ArrayList<>(Arrays.asList("a", "b", "c", "d", "e", "f", "g"));
    private final ArrayList<Runnable> posted = new ArrayList<>();
    private boolean reorderable = true;
    private boolean tileVanishes;
    private int saved;
    private GridItem lastMenuItem;
    private boolean lastMenuHadMove;
    private GrabController grabs;

    private final GrabController.Grid grid =
            new GrabController.Grid() {
                public int size() {
                    return tiles.size();
                }

                public int indexOf(String pkg) {
                    return tileVanishes ? -1 : tiles.indexOf(pkg);
                }

                public GridItem itemAt(int index) {
                    return item(tiles.get(index));
                }

                public int columns() {
                    return 3;
                }

                public boolean reorderable() {
                    return reorderable;
                }

                public void lift(String pkg, boolean on) {
                    log.add((on ? "lift " : "drop ") + pkg);
                }

                public void move(int from, int to) {
                    log.add("move " + from + ">" + to);
                    TileSlots.rotate(tiles, from, to);
                }

                public void focus(String pkg) {
                    log.add("focus " + pkg);
                }

                public void post(String pkg, Runnable r) {
                    posted.add(r);
                }
            };

    private final GrabController.Host host =
            new GrabController.Host() {
                public void menu(GridItem item, Runnable move) {
                    lastMenuItem = item;
                    lastMenuHadMove = move != null;
                    log.add("menu " + item.key);
                    if (move != null) posted.add(move);
                }

                public void click() {
                    log.add("click");
                }

                public void moved(int directionX, int directionY) {
                    log.add("moved " + directionX + "," + directionY);
                }

                public void step(int index) {
                    log.add("step " + index);
                }

                public void instruct() {
                    log.add("instruct");
                }
            };

    private static App app(String pkg) {
        return new App(pkg, pkg, null);
    }

    private static GridItem item(String key) {
        if (key.startsWith("f:"))
            return GridItem.folder(new Folders.Folder(key.substring(2), "Folder", null), null);
        return GridItem.app(app(key), key);
    }

    @Before
    public void make() {
        grabs =
                new GrabController(
                        grid,
                        host,
                        (pkg, over, after) -> {
                            saved++;
                            log.add("save " + pkg + (after ? " after " : " before ") + over);
                        });
    }

    private void flush() {
        List<Runnable> now = new ArrayList<>(posted);
        posted.clear();
        for (Runnable r : now) r.run();
    }

    // ---- picking up ----

    @Test
    public void holdingOkPicksTheTileUpWhenTheListCanBeRearranged() {
        grabs.hold(item("c"));
        assertTrue(grabs.active());
        assertTrue(grabs.isGrabbed("c"));
        assertFalse(grabs.isGrabbed("b"));
        assertEquals(Arrays.asList("lift c", "click"), log);
    }

    @Test
    public void holdingOkOnASortedListOpensTheMenuWithoutMove() {
        reorderable = false;
        grabs.hold(item("c"));
        assertFalse(grabs.active());
        assertEquals("c", lastMenuItem.key);
        assertFalse(lastMenuHadMove);
    }

    @Test
    public void holdingOkOnATileThatIsGoneDoesNothing() {
        tileVanishes = true;
        grabs.hold(item("c"));
        assertFalse(grabs.active());
        assertTrue(log.isEmpty());
    }

    @Test
    public void theReleaseOfThePressThatPickedItUpIsIgnored() {
        grabs.hold(item("c"));
        grabs.release();
        assertTrue(grabs.active());
        assertEquals(Arrays.asList("lift c", "click"), log);
    }

    @Test
    public void okAfterThatPutsItDownWhereItWasAndOpensTheMenu() {
        grabs.hold(item("c"));
        grabs.release(); // the pending release
        log.clear();
        grabs.release();
        assertFalse(grabs.active());
        assertEquals(Arrays.asList("drop c", "menu c"), log);
        assertTrue(lastMenuHadMove);
    }

    // ---- Move from the menu ----

    @Test
    public void theMenusMoveIsOfferedOnlyWhenTheListCanBeRearranged() {
        grabs.showMenu(item("b"));
        assertTrue(lastMenuHadMove);
        reorderable = false;
        grabs.showMenu(item("b"));
        assertFalse(lastMenuHadMove);
    }

    @Test
    public void moveFromTheMenuPicksUpOnlyAfterTheMenuHasClosed() {
        grabs.showMenu(item("b"));
        log.clear();
        Runnable move = posted.remove(0);
        move.run(); // chosen in the menu
        assertFalse(grabs.active());
        assertEquals(1, posted.size()); // waits for the next frame
        flush();
        assertTrue(grabs.isGrabbed("b"));
        assertEquals(Arrays.asList("focus b", "lift b", "click", "instruct"), log);
    }

    @Test
    public void aTileMovedFromTheMenuDoesNotIgnoreTheFirstRelease() {
        grabs.showMenu(item("b"));
        posted.remove(0).run();
        flush();
        log.clear();
        grabs.release(); // no OK press is pending: this one puts it down
        assertFalse(grabs.active());
        assertEquals(Arrays.asList("drop b", "menu b"), log);
    }

    // ---- moving ----

    @Test
    public void rightMovesItOnePlaceInPlaceAndSavesNothingYet() {
        grabs.hold(item("b"));
        log.clear();
        grabs.nudge(1);
        assertEquals(
                Arrays.asList("move 1>2", "moved 1,0", "focus b", "lift b", "step 2"), log);
        assertEquals(Arrays.asList("a", "c", "b", "d", "e", "f", "g"), tiles);
        assertEquals(0, saved);
    }

    @Test
    public void manyStepsAreSavedOnceWhenTheTileIsPutDown() {
        grabs.hold(item("a"));
        grabs.nudge(1);
        grabs.nudge(1);
        grabs.nudge(3);
        grabs.nudge(-1);
        assertEquals(0, saved);
        assertTrue(grabs.cancel());
        assertEquals(1, saved);
        assertTrue(log.contains("save a before f")); // last moved towards the start: before f
    }

    @Test
    public void theSaveIsRelativeToTheNeighbourItEndedBesideOnTheSideItCameFrom() {
        grabs.hold(item("c"));
        grabs.nudge(1); // a b d c e ...
        grabs.nudge(-1); // back where it was, but last moved towards the start
        grabs.cancel();
        assertEquals("save c before d", log.get(log.size() - 3));
        assertEquals(Arrays.asList("a", "b", "c", "d", "e", "f", "g"), tiles);
    }

    @Test
    public void leftMovesItBeforeItsNeighbour() {
        grabs.hold(item("c"));
        log.clear();
        grabs.nudge(-1);
        assertEquals("move 2>1", log.get(0));
        assertEquals(Arrays.asList("a", "c", "b", "d", "e", "f", "g"), tiles);
        grabs.cancel();
        assertTrue(log.contains("save c before b"));
    }

    @Test
    public void downMovesItARowAndReportsTheVerticalDirection() {
        grabs.hold(item("a"));
        log.clear();
        grabs.nudge(3);
        assertEquals("move 0>3", log.get(0));
        assertEquals("moved 0,1", log.get(1));
        assertEquals("step 3", log.get(log.size() - 1));
        assertEquals(Arrays.asList("b", "c", "d", "a", "e", "f", "g"), tiles);
        grabs.cancel();
        assertTrue(log.contains("save a after d"));
    }

    @Test
    public void upMovesItARowTheOtherWay() {
        grabs.hold(item("e"));
        log.clear();
        grabs.nudge(-3);
        assertEquals("move 4>1", log.get(0));
        assertEquals("moved 0,-1", log.get(1));
        grabs.cancel();
        assertTrue(log.contains("save e before b"));
    }

    @Test
    public void movesPastTheEndsAreIgnored() {
        grabs.hold(item("a"));
        log.clear();
        grabs.nudge(-1);
        grabs.nudge(-3);
        assertTrue(log.isEmpty());
        assertEquals(0, saved);
        grabs.cancel();
        grabs.hold(item("g"));
        log.clear();
        grabs.nudge(1);
        grabs.nudge(3);
        assertTrue(log.isEmpty());
    }

    @Test
    public void aTileThatHasBeenMovedIsPutDownWithoutItsMenu() {
        grabs.hold(item("b"));
        grabs.release(); // the pending release
        grabs.nudge(1);
        log.clear();
        grabs.release();
        assertEquals(Arrays.asList("save b after c", "drop b", "click"), log);
        assertNull(lastMenuItem);
    }

    @Test
    public void theTileKeepsFollowingItsAppAfterEveryMove() {
        grabs.hold(item("a"));
        grabs.nudge(1);
        grabs.nudge(1);
        grabs.nudge(3);
        // right, right, then down a row: it lands after the tile three places on (f)
        assertEquals(Arrays.asList("b", "c", "d", "e", "f", "a", "g"), tiles);
        assertTrue(grabs.isGrabbed("a"));
        assertEquals(0, saved);
    }

    @Test
    public void nudgingWhenNothingIsPickedUpDoesNothing() {
        grabs.nudge(1);
        assertTrue(log.isEmpty());
    }

    // ---- Back, and leaving ----

    @Test
    public void backWithNothingPickedUpIsNotUsed() {
        assertFalse(grabs.cancel());
        assertTrue(log.isEmpty());
    }

    @Test
    public void backPutsTheTileDownWhereItIsWithoutTheMenu() {
        grabs.hold(item("c"));
        log.clear();
        assertTrue(grabs.cancel());
        assertFalse(grabs.active());
        assertEquals(Arrays.asList("drop c", "click"), log);
        assertNull(lastMenuItem);
    }

    @Test
    public void resetForgetsThePickedUpTileWithoutTouchingTheGrid() {
        grabs.hold(item("c"));
        log.clear();
        grabs.reset();
        assertFalse(grabs.active());
        assertFalse(grabs.isGrabbed("c"));
        assertTrue(log.isEmpty());
    }

    @Test
    public void resetSavesAMoveThatHasNotBeenSavedYet() {
        grabs.hold(item("b"));
        grabs.nudge(1);
        grabs.reset(); // the launcher goes behind another app
        assertEquals(1, saved);
        assertTrue(log.contains("save b after c"));
        assertFalse(grabs.active());
        grabs.reset();
        assertEquals(1, saved);
    }

    @Test
    public void aFolderTileIsPickedUpMovedAndSavedByItsHomeKey() {
        tiles.clear();
        tiles.addAll(Arrays.asList("a", "f:fun", "b"));
        grabs.hold(item("f:fun"));
        grabs.release(); // the pending release
        grabs.nudge(1);
        log.clear();
        grabs.release();
        assertFalse(grabs.active());
        assertEquals(Arrays.asList("a", "b", "f:fun"), tiles);
        assertTrue(log.contains("save f:fun after b"));
    }

    @Test
    public void aTileThatVanishedWhilePickedUpIsForgottenQuietly() {
        grabs.hold(item("c"));
        tileVanishes = true;
        log.clear();
        grabs.release(); // the pending release
        grabs.release();
        assertFalse(grabs.active());
        assertTrue(log.isEmpty());
        assertNotNull(grabs);
    }
}
