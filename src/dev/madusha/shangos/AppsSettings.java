package dev.madusha.shangos;

import android.content.Context;

import java.util.ArrayList;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Settings, Home: how the Apps tab is ordered, and the apps hidden from Home. */
final class AppsSettings {
    private final Context context;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Overlays overlays;
    private final Supplier<ArrayList<String>> order;
    private final Consumer<String> reload;

    /** {@code order}: the saved order of every app; {@code reload} shows Settings again. */
    AppsSettings(
            Context context,
            Prefs prefs,
            AppRepo repo,
            Overlays overlays,
            Supplier<ArrayList<String>> order,
            Consumer<String> reload) {
        this.context = context;
        this.prefs = prefs;
        this.repo = repo;
        this.overlays = overlays;
        this.order = order;
        this.reload = reload;
    }

    /** The hidden apps that are installed, by name. */
    private ArrayList<App> hidden() {
        ArrayList<App> out = new ArrayList<>();
        Set<String> pkgs = prefs.hidden();
        for (String pkg : pkgs) {
            App app = repo.app(pkg);
            if (app != null) out.add(app);
        }
        out.sort(
                (a, b) ->
                        AppOrder.label(prefs, a)
                                .compareToIgnoreCase(AppOrder.label(prefs, b)));
        return out;
    }

    // ---- Apps order ----

    private static final int[] SORT_LABELS = {
        R.string.apps_sort_manual, R.string.apps_sort_az, R.string.apps_sort_recent
    };
    private static final String[] SORT_KEYS = {AppList.MANUAL, AppList.AZ, AppList.RECENT};

    private int sortIndex() {
        String m = prefs.appsSort();
        return m.equals(AppList.AZ) ? 1 : m.equals(AppList.RECENT) ? 2 : 0;
    }

    String sortLabel() {
        return context.getString(SORT_LABELS[sortIndex()]);
    }

    String sortAbout() {
        return context.getString(R.string.apps_sort_about);
    }

    private String[] sortLabels() {
        String[] labels = new String[SORT_LABELS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = context.getString(SORT_LABELS[i]);
        return labels;
    }

    void sortMenu(String row) {
        overlays.menu(
                context.getString(R.string.settings_row_apps_order_title),
                sortLabels(),
                sortIndex(),
                choice -> {
                    prefs.setAppsSort(SORT_KEYS[choice]);
                    reload.accept(row);
                });
    }

    // ---- Hidden apps ----

    String hiddenLabel() {
        int n = hidden().size();
        return n == 0
                ? context.getString(R.string.common_none)
                : context.getResources().getQuantityString(R.plurals.common_app_count, n, n);
    }

    String hiddenAbout() {
        return context.getString(R.string.apps_hidden_about);
    }

    /** Lists them; choosing one shows it on Home again and returns to Settings row {@code row}. */
    void showHidden(String row) {
        ArrayList<App> apps = hidden();
        if (apps.isEmpty()) {
            overlays.notice(
                    context.getString(R.string.settings_row_hidden_title),
                    context.getString(R.string.apps_hidden_none));
            return;
        }
        String[] names = new String[apps.size()];
        for (int i = 0; i < names.length; i++) names[i] = AppOrder.label(prefs, apps.get(i));
        overlays.menu(
                context.getString(R.string.apps_hidden_menu_title),
                names,
                -1,
                index -> {
                    AppList.Edit edit =
                            AppList.toggleHidden(order.get(), prefs.hidden(), apps.get(index).pkg);
                    prefs.setOrderAndHidden(edit.orderCsv(), edit.hidden);
                    reload.accept(row);
                });
    }
}
