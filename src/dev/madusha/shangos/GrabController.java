package dev.madusha.shangos;

/**
 * Picking a tile up to move it: which app is picked up, whether it has moved, and what OK, Back and
 * the app's menu do meanwhile. No View and no Activity: the grid, the launcher and the saved order
 * are reached through three narrow interfaces, so the rules are unit tested with a fake grid.
 *
 * <p>The rules: OK held on a tile picks it up when the list can be rearranged (Home, or Apps sorted
 * by hand) and opens the menu when it cannot; the menu's Move picks it up once the menu has
 * closed. While picked up the d-pad moves it; OK puts it down, and a tile put down where it was
 * picked up opens its menu; Back puts it down where it is.
 */
final class GrabController {
    /** The tiles being rearranged. */
    interface Grid {
        /** How many tiles there are. */
        int size();

        /** The index of {@code pkg}'s tile, -1 if it has none. */
        int indexOf(String pkg);

        App appAt(int index);

        /** Tiles per row. */
        int columns();

        /** True on Home, and on the Apps list when it is sorted by hand. */
        boolean reorderable();

        /** Shows the tile picked up (or put down). */
        void lift(String pkg, boolean on);

        /** Moves the app at {@code from} to {@code to}, the ones between shifting by one place. */
        void move(int from, int to);

        void focus(String pkg);

        /** Runs {@code r} once {@code pkg}'s tile is ready for it (the next frame). */
        void post(String pkg, Runnable r);
    }

    /** What happens around the grid. */
    interface Host {
        /** The app's menu, with Move when {@code move} is not null. */
        void menu(App app, Runnable move);

        void click();

        /** A tile moved one place sideways or one row up or down (each -1, 0 or 1). */
        void moved(int directionX, int directionY);

        /** The picked-up tile is now at {@code index}. */
        void step(int index);

        /** "Arrows move it, OK puts it down." */
        void instruct();
    }

    /**
     * Saves the order with {@code pkg} just before (or, {@code after}, just after) {@code over}.
     * Called once per tile picked up, when it is put down, not at every step.
     */
    interface Order {
        void moveOver(String pkg, String over, boolean after);
    }

    private final Grid grid;
    private final Host host;
    private final Order order;

    /** The app whose tile is picked up, null when none is. */
    private String grabbed;

    private boolean moved;

    /** The tile has moved since it was last saved, and the way it moved last (towards the end). */
    private boolean unsaved, forward;

    /** The OK press that picked the tile up is still down: its release must not put it down. */
    private boolean ignoreRelease;

    GrabController(Grid grid, Host host, Order order) {
        this.grid = grid;
        this.host = host;
        this.order = order;
    }

    boolean active() {
        return grabbed != null;
    }

    /** True while {@code pkg}'s tile is picked up. Asked on every key press: no allocation. */
    boolean isGrabbed(String pkg) {
        return pkg.equals(grabbed);
    }

    /**
     * The grid is built again or the launcher went behind another app: the tile is put down where
     * it is, and a move not yet saved is saved.
     */
    void reset() {
        save();
        grabbed = null;
    }

    /** Hold OK on {@code app}'s tile: picked up, or its menu when the list cannot be rearranged. */
    void hold(App app) {
        if (grid.indexOf(app.pkg) < 0) return;
        if (!grid.reorderable()) {
            showMenu(app);
            return;
        }
        pickUp(app.pkg, true);
    }

    /** The app's menu, with Move when the list can be rearranged. */
    void showMenu(App app) {
        host.menu(app, grid.reorderable() ? () -> moveFromMenu(app) : null);
    }

    /** Move, chosen in the menu: picked up once the menu has closed and given the focus back. */
    private void moveFromMenu(App app) {
        if (grid.indexOf(app.pkg) < 0) return;
        grid.post(
                app.pkg,
                () -> {
                    grid.focus(app.pkg);
                    pickUp(app.pkg, false);
                    host.instruct();
                });
    }

    /** {@code pressPending}: the OK press that picked it up is still down; ignore its release. */
    private void pickUp(String pkg, boolean pressPending) {
        grabbed = pkg;
        moved = false;
        ignoreRelease = pressPending;
        grid.lift(pkg, true);
        host.click();
    }

    /** The d-pad while picked up: {@code step} places (a row is {@code columns}), if there is room. */
    void nudge(int step) {
        if (grabbed == null) return;
        int from = grid.indexOf(grabbed);
        if (from < 0) return;
        int to = from + step;
        if (to < 0 || to >= grid.size()) return;
        grid.move(from, to);
        moved = true;
        unsaved = true;
        forward = step > 0;
        boolean sideways = Math.abs(step) == 1;
        host.moved(sideways ? step : 0, sideways ? 0 : step / grid.columns());
        grid.focus(grabbed);
        grid.lift(grabbed, true);
        host.step(to);
    }

    /** OK: puts the tile down; put down where it was picked up, the app's menu opens instead. */
    void release() {
        if (ignoreRelease) {
            ignoreRelease = false;
            return;
        }
        finish(true);
    }

    /** Back puts the tile down where it is. True if one was picked up. */
    boolean cancel() {
        if (grabbed == null) return false;
        finish(false);
        return true;
    }

    /**
     * Saves where the tile was put down: next to the tile it now sits beside, on the side it came
     * from. The same order the steps would have saved one by one, written once.
     */
    private void save() {
        if (!unsaved || grabbed == null) return;
        unsaved = false;
        int at = grid.indexOf(grabbed);
        int beside = forward ? at - 1 : at + 1;
        if (at < 0 || beside < 0 || beside >= grid.size()) return;
        order.moveOver(grabbed, grid.appAt(beside).pkg, forward);
    }

    private void finish(boolean menuIfUnmoved) {
        save();
        String pkg = grabbed;
        grabbed = null;
        int at = pkg == null ? -1 : grid.indexOf(pkg);
        if (at < 0) return;
        grid.lift(pkg, false);
        if (!moved && menuIfUnmoved) showMenu(grid.appAt(at));
        else host.click();
    }
}
