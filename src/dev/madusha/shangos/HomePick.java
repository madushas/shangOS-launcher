package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The first-run guide's "pick your Home row": the apps chosen so far, in the order they were
 * chosen, and the order and hidden set that choice makes. Pure, so it can be tested.
 */
final class HomePick {
    private final ArrayList<String> picks = new ArrayList<>();

    /** Chooses {@code pkg}, or takes it back if it was chosen. True if it is chosen now. */
    boolean toggle(String pkg) {
        if (picks.remove(pkg)) return false;
        picks.add(pkg);
        return true;
    }

    boolean has(String pkg) {
        return picks.contains(pkg);
    }

    int count() {
        return picks.size();
    }

    /** The chosen apps, first choice first. */
    List<String> picks() {
        return new ArrayList<>(picks);
    }

    /**
     * The saved order and hidden set once the choice is applied: the chosen apps come first, in
     * the order chosen, and are shown on Home; with {@code hideRest} every other app is hidden from
     * Home (it stays in the list of all apps). With nothing chosen nothing changes. Apps that are
     * not installed are ignored.
     */
    AppList.Edit apply(
            List<String> order, Set<String> hidden, Collection<String> installed, boolean hideRest) {
        ArrayList<String> ids = new ArrayList<>(order);
        Set<String> h = new HashSet<>(hidden);
        if (picks.isEmpty()) return new AppList.Edit(ids, h);
        ArrayList<String> chosen = new ArrayList<>();
        for (String pkg : picks) if (installed.contains(pkg)) chosen.add(pkg);
        for (int i = chosen.size() - 1; i >= 0; i--) {
            AppList.Edit one = AppList.moveFirst(ids, h, chosen.get(i));
            ids = one.order;
            h = one.hidden;
        }
        if (hideRest) for (String pkg : installed) if (!chosen.contains(pkg)) h.add(pkg);
        return new AppList.Edit(ids, h);
    }
}
