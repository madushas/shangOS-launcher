package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.function.Consumer;

/**
 * Settings, Home rows: the Content first row controls. Reads the saved {@link HomeRows} string,
 * offers honest D-pad actions for each toggle, the rail order swap when both rails exist and the
 * reset, saves the canonical string through {@link Prefs#setHomeRows(String)} and asks Settings to
 * rebuild around the row so Content first picks up the change.
 */
final class HomeRowSettings {
    private final Prefs prefs;
    private final Overlays overlays;
    private final Consumer<String> reload;

    HomeRowSettings(Prefs prefs, Overlays overlays, Consumer<String> reload) {
        this.prefs = prefs;
        this.overlays = overlays;
        this.reload = reload;
    }

    String label() {
        return HomeRows.summary(prefs.homeRows());
    }

    String about() {
        return "Which rows Content first Home shows and in which order. Your apps always show."
                + " Continue watching holds Now Playing and Watch Next programmes, plus the"
                + " Allow access card when Watch Next listings are not granted (on TVs that"
                + " offer that permission). Recently opened is a"
                + " separate row for apps you used recently. When Recently opened is off, recent"
                + " apps appear at the end of Continue watching (after programmes, before the"
                + " access card, within the row limits) only if Continue watching is on; with"
                + " both rails off no card row is shown. With both rails on, Down and Up page"
                + " between them in the saved order.";
    }

    void menu(String row) {
        final String saved = prefs.homeRows();
        ArrayList<String> items = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        final boolean cont = HomeRows.hasContinue(saved);
        final boolean recent = HomeRows.hasRecent(saved);
        items.add(cont ? "Hide Continue watching row" : "Show Continue watching row");
        actions.add(() -> save(HomeRows.enabled(saved, HomeRows.CONTINUE, !cont), row));
        items.add(recent ? "Hide Recently opened row" : "Show Recently opened row");
        actions.add(() -> save(HomeRows.enabled(saved, HomeRows.RECENT, !recent), row));
        if (HomeRows.canSwap(saved)) {
            ArrayList<String> rails = HomeRows.railRows(saved);
            boolean continueFirst =
                    rails.indexOf(HomeRows.CONTINUE) < rails.indexOf(HomeRows.RECENT);
            items.add(
                    continueFirst
                            ? "Put Recently opened before Continue watching"
                            : "Put Continue watching before Recently opened");
            actions.add(() -> save(HomeRows.swapRails(saved), row));
        }
        items.add("Reset to default (Continue + Apps)");
        actions.add(() -> save(HomeRows.reset(), row));
        overlays.menu(
                "Home rows",
                items.toArray(new String[0]),
                -1,
                choice -> {
                    if (choice >= 0 && choice < actions.size()) actions.get(choice).run();
                });
    }

    private void save(String rows, String row) {
        prefs.setHomeRows(rows);
        reload.accept(row);
    }
}
