package dev.madusha.shangos;

import java.util.ArrayList;

/**
 * The first-run guide's steps, in order, as plain numbers: which steps there are, which of them
 * apply right now, and where an unfinished guide resumes. Pure, so it can be tested.
 *
 * <p>A step's id never changes, because the id is what {@link Prefs#setupStep} stores: the guide
 * of 0.8.0 and before used 0 to 6, and those still mean the same steps. New steps get new ids (the Home style step is 11, shown third); the
 * order they are shown in is {@link #ORDER}.
 */
final class SetupPlan {
    static final int WELCOME = 0,
            LOOK = 1,
            PERFORMANCE = 2,
            PRIVACY = 3,
            PLACE = 4,
            PERMISSIONS = 5,
            HOME = 6,
            LAYOUT = 7,
            NAMES = 8,
            HOME_ROW = 9,
            EXTRAS = 10,
            STYLE = 11;

    /** Every step, in the order they are shown. */
    static final int[] ORDER = {
        WELCOME, LOOK, STYLE, LAYOUT, NAMES, HOME_ROW, EXTRAS, PERFORMANCE, PRIVACY, PLACE,
        PERMISSIONS, HOME
    };

    private SetupPlan() {}

    /**
     * The steps that apply now. Picking apps for Home needs the list of apps: until it is known
     * (or if there are none) that step is left out.
     */
    static int[] steps(boolean hasApps) {
        ArrayList<Integer> out = new ArrayList<>();
        for (int id : ORDER) if (id != HOME_ROW || hasApps) out.add(id);
        int[] steps = new int[out.size()];
        for (int i = 0; i < steps.length; i++) steps[i] = out.get(i);
        return steps;
    }

    /**
     * Where to resume: the position of step {@code savedId} in {@code steps}, else of the first
     * step after it in the full order (a step that is left out is passed over, never replayed from
     * the start), else the last. An id that is not a step at all starts from the first.
     */
    static int resume(int[] steps, int savedId) {
        int saved = orderIndex(savedId);
        if (saved < 0) return 0;
        for (int i = 0; i < steps.length; i++) if (orderIndex(steps[i]) >= saved) return i;
        return steps.length - 1;
    }

    /** "Step 3 of 11". {@code position} is 0-based. */
    static String progress(int position, int count) {
        return "Step " + (position + 1) + " of " + count;
    }

    private static int orderIndex(int id) {
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i] == id) return i;
        return -1;
    }
}
