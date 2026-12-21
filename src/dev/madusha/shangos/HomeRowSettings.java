package dev.madusha.shangos;

import android.content.Context;

import java.util.ArrayList;
import java.util.function.Consumer;

/**
 * Settings, Home rows: the Content first row controls. Reads the saved {@link HomeRows} string,
 * offers honest D-pad actions for each toggle, the rail order swap when both rails exist and the
 * reset, saves the canonical string through {@link Prefs#setHomeRows(String)} and asks Settings to
 * rebuild around the row so Content first picks up the change.
 */
final class HomeRowSettings {
    private final Context context;
    private final Prefs prefs;
    private final Overlays overlays;
    private final Consumer<String> reload;

    HomeRowSettings(Context context, Prefs prefs, Overlays overlays, Consumer<String> reload) {
        this.context = context;
        this.prefs = prefs;
        this.overlays = overlays;
        this.reload = reload;
    }

    String label() {
        return HomeRows.summary(Ui.words(context), prefs.homeRows());
    }

    String about() {
        return context.getString(R.string.home_rows_about);
    }

    void menu(String row) {
        final String saved = prefs.homeRows();
        ArrayList<String> items = new ArrayList<>();
        ArrayList<Runnable> actions = new ArrayList<>();
        final boolean cont = HomeRows.hasContinue(saved);
        final boolean recent = HomeRows.hasRecent(saved);
        items.add(
                context.getString(
                        cont
                                ? R.string.home_rows_hide_continue
                                : R.string.home_rows_show_continue));
        actions.add(() -> save(HomeRows.enabled(saved, HomeRows.CONTINUE, !cont), row));
        items.add(
                context.getString(
                        recent ? R.string.home_rows_hide_recent : R.string.home_rows_show_recent));
        actions.add(() -> save(HomeRows.enabled(saved, HomeRows.RECENT, !recent), row));
        if (HomeRows.canSwap(saved)) {
            ArrayList<String> rails = HomeRows.railRows(saved);
            boolean continueFirst =
                    rails.indexOf(HomeRows.CONTINUE) < rails.indexOf(HomeRows.RECENT);
            items.add(
                    context.getString(
                            continueFirst
                                    ? R.string.home_rows_put_recent_first
                                    : R.string.home_rows_put_continue_first));
            actions.add(() -> save(HomeRows.swapRails(saved), row));
        }
        items.add(context.getString(R.string.home_rows_reset));
        actions.add(() -> save(HomeRows.reset(), row));
        overlays.menu(
                context.getString(R.string.settings_row_home_rows_title),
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
