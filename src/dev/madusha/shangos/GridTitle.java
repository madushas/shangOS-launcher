package dev.madusha.shangos;

/**
 * The title above the grid below Home: where the focus is in the list ("37 of 142") and the name of
 * the focused app. Pure text, so it can be tested; the view that shows it lives in {@link AllApps}.
 */
final class GridTitle {
    private GridTitle() {}

    /** True if {@code index} (0-based) is a place in a list of {@code total} apps. */
    static boolean valid(int index, int total) {
        return index >= 0 && index < total;
    }

    /**
     * Writes "37 of 142  ·  Name" into {@code out} (cleared first) and returns it. The position is
     * 1-based. With no name only the position is written; with no valid position, nothing.
     */
    static StringBuilder write(Words words, StringBuilder out, int index, int total, String name) {
        out.setLength(0);
        if (!valid(index, total)) return out;
        if (name != null && !name.isEmpty())
            out.append(
                    words.stringName(
                            "grid_title_position_name", index + 1, total, name));
        else out.append(words.stringName("grid_title_position", index + 1, total));
        return out;
    }

    /** {@link #write} into a fresh builder, as a string. */
    static String text(Words words, int index, int total, String name) {
        return write(words, new StringBuilder(32), index, total, name).toString();
    }
}
