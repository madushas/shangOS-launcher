package dev.madusha.shangos;

import java.util.function.Supplier;

/**
 * One row of Settings as the screen draws it: what its catalogue entry ({@link SettingsRows}) names
 * and what it does here. A row is a value with a chevron, or a switch bound to a preference; its
 * title and kind come from the catalogue, so a row cannot be drawn that the catalogue does not
 * list. Rows hold no View: they are made once and drawn each time a section is shown.
 */
final class SettingsRow {
    /** The help under the list while the row has focus: a thumbnail (0 for none), a title, words. */
    static final class Preview {
        final int thumb;
        final String title, body;

        Preview(int thumb, String title, String body) {
            this.thumb = thumb;
            this.title = title;
            this.body = body;
        }
    }

    final String id, titleKey;

    /** The value shown on the right of a {@link SettingsRows.Kind#VALUE} row; null for a switch. */
    final Supplier<String> value;

    /** The preference a {@link SettingsRows.Kind#SWITCH} row flips; null for a value. */
    final String toggle;

    /** What OK does (after a switch has flipped). */
    final Runnable action;

    /** Read when the row takes focus; null for none. */
    final Supplier<Preview> preview;

    private SettingsRow(
            String id,
            Supplier<String> value,
            String toggle,
            Runnable action,
            Supplier<Preview> preview) {
        SettingsRows.Spec spec = SettingsRows.of(id);
        if (spec == null) throw new IllegalArgumentException("not in SettingsRows: " + id);
        boolean isSwitch = spec.kind == SettingsRows.Kind.SWITCH;
        if (isSwitch != (toggle != null) || isSwitch == (value != null))
            throw new IllegalArgumentException(id + " is " + spec.kind + " in SettingsRows");
        this.id = id;
        this.titleKey = spec.titleKey;
        this.value = value;
        this.toggle = toggle;
        this.action = action;
        this.preview = preview;
    }

    /** A value with a chevron. */
    static SettingsRow value(
            String id, Supplier<String> value, Runnable action, Supplier<Preview> preview) {
        return new SettingsRow(id, value, null, action, preview);
    }

    /** A switch bound to {@code preference}; {@code action} runs after it has flipped. */
    static SettingsRow toggle(
            String id, String preference, Runnable action, Supplier<Preview> preview) {
        return new SettingsRow(id, null, preference, action, preview);
    }
}
