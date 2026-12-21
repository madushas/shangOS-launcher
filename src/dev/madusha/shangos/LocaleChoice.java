package dev.madusha.shangos;

import java.util.Locale;

/**
 * Pure language choices for the launcher: the tags shipped now, their labels (as {@code R.string}
 * resource names), normalization and mapping to a {@link Locale}. Only System default and English
 * are choices in release builds; the pseudo locale ({@code en-XA}) is offered in debug builds to
 * test layouts without machine translations.
 */
final class LocaleChoice {
    static final String SYSTEM = "", ENGLISH = "en", PSEUDO = "en-XA";

    /** Stable saved tag: "", "en" or (debug only) "en-XA". */
    final String tag;

    private LocaleChoice(String tag) {
        this.tag = tag;
    }

    /** The choices to show, in order; Pseudo is listed only in debug builds. */
    static LocaleChoice[] supported(boolean debug) {
        if (debug) {
            return new LocaleChoice[] {
                new LocaleChoice(SYSTEM), new LocaleChoice(ENGLISH), new LocaleChoice(PSEUDO)
            };
        }
        return new LocaleChoice[] {new LocaleChoice(SYSTEM), new LocaleChoice(ENGLISH)};
    }

    /** A saved tag normalized to a supported canonical tag; unknown or disabled tags are System. */
    static String normalizeTag(String tag, boolean debug) {
        if (tag == null) return SYSTEM;
        String value = tag.trim();
        if (value.isEmpty()) return SYSTEM;
        if (value.equalsIgnoreCase(ENGLISH)) return ENGLISH;
        if (debug && value.equalsIgnoreCase(PSEUDO)) return PSEUDO;
        return SYSTEM;
    }

    static LocaleChoice of(String tag, boolean debug) {
        return new LocaleChoice(normalizeTag(tag, debug));
    }

    /** The position of {@code tag} in {@link #supported(boolean)}, defaulting to System. */
    static int indexOf(String tag, boolean debug) {
        String normalized = normalizeTag(tag, debug);
        LocaleChoice[] all = supported(debug);
        for (int i = 0; i < all.length; i++) if (all[i].tag.equals(normalized)) return i;
        return 0;
    }

    /** The choice at {@code index}, clamped to the supported list. */
    static LocaleChoice at(int index, boolean debug) {
        LocaleChoice[] all = supported(debug);
        return all[Math.max(0, Math.min(all.length - 1, index))];
    }

    boolean isSystem() {
        return SYSTEM.equals(tag);
    }

    boolean isPseudo() {
        return PSEUDO.equals(tag);
    }

    /** The locale to apply, or null for System default. */
    Locale locale() {
        return isSystem() ? null : Locale.forLanguageTag(tag);
    }

    /**
     * The primary locale of a configuration's locale list ({@code getLocales().get(0)}), or
     * {@code fallback} (then {@link Locale#ROOT}) when the list is missing or empty.
     */
    static Locale primaryLocale(Locale[] locales, Locale fallback) {
        if (locales != null && locales.length > 0 && locales[0] != null) return locales[0];
        return fallback != null ? fallback : Locale.ROOT;
    }

    /** The {@code R.string} resource name of this choice's picker label. */
    String labelKey() {
        if (isPseudo()) return "language_pseudo";
        if (ENGLISH.equals(tag)) return "language_english";
        return "language_system";
    }
}
