package dev.madusha.shangos;

import java.util.Locale;

/**
 * Pure language choices for the launcher: the tags shipped now, their labels (as {@code R.string}
 * resource names), normalization and mapping to a {@link Locale}. Release builds offer System
 * default, English and the translated languages; the pseudo locales ({@code en-XA} and the
 * right-to-left check {@code ar-XB}) are offered in debug builds only.
 */
final class LocaleChoice {
    static final String SYSTEM = "",
            ENGLISH = "en",
            SINHALA = "si",
            TAMIL = "ta",
            SPANISH = "es",
            GERMAN = "de",
            FRENCH = "fr",
            PORTUGUESE_BR = "pt-BR",
            INDONESIAN = "id",
            ITALIAN = "it",
            PSEUDO = "en-XA";

    /**
     * Debug-only right-to-left check: a real RTL locale tag so the platform flips layout direction
     * (there is no Arabic translation; English text falls back and only the direction changes).
     */
    static final String RTL = "ar-XB";

    /** Stable saved tag: "", "en", one of the shipped language tags, or a debug pseudo tag. */
    final String tag;

    private LocaleChoice(String tag) {
        this.tag = tag;
    }

    /** The choices to show, in order; the two test locales are listed only in debug builds. */
    static LocaleChoice[] supported(boolean debug) {
        LocaleChoice[] release = {
            new LocaleChoice(SYSTEM),
            new LocaleChoice(ENGLISH),
            new LocaleChoice(SINHALA),
            new LocaleChoice(TAMIL),
            new LocaleChoice(SPANISH),
            new LocaleChoice(GERMAN),
            new LocaleChoice(FRENCH),
            new LocaleChoice(PORTUGUESE_BR),
            new LocaleChoice(INDONESIAN),
            new LocaleChoice(ITALIAN)
        };
        if (!debug) return release;
        LocaleChoice[] all = new LocaleChoice[release.length + 2];
        System.arraycopy(release, 0, all, 0, release.length);
        all[release.length] = new LocaleChoice(PSEUDO);
        all[release.length + 1] = new LocaleChoice(RTL);
        return all;
    }

    /**
     * A saved tag normalized to a supported canonical tag; unknown or disabled tags are System.
     * Matching ignores case and accepts an underscore separator ("pt_br" and "PT-br" are both
     * "pt-BR"), so an old or hand-edited value still lands on the right language.
     */
    static String normalizeTag(String tag, boolean debug) {
        if (tag == null) return SYSTEM;
        String value = tag.trim().replace('_', '-');
        if (value.isEmpty()) return SYSTEM;
        for (LocaleChoice choice : supported(false)) {
            if (!choice.isSystem() && choice.tag.equalsIgnoreCase(value)) return choice.tag;
        }
        if (debug && PSEUDO.equalsIgnoreCase(value)) return PSEUDO;
        if (debug && RTL.equalsIgnoreCase(value)) return RTL;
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

    /** The debug right-to-left check locale (see {@link #RTL}). */
    boolean isRtlPseudo() {
        return RTL.equals(tag);
    }

    /** The UI script that needs its own bundled font for {@code language}: "si", "ta", or "". */
    static String script(String language) {
        return "si".equals(language) || "ta".equals(language) ? language : "";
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

    /** The language's own name, readable before the UI is in it; null for system and test tags. */
    String nativeName() {
        switch (tag) {
            case ENGLISH:
                return "English";
            case SINHALA:
                return "\u0DC3\u0DD2\u0D82\u0DC4\u0DBD";
            case TAMIL:
                return "\u0BA4\u0BAE\u0BBF\u0BB4\u0BCD";
            case SPANISH:
                return "Espa\u00F1ol";
            case GERMAN:
                return "Deutsch";
            case FRENCH:
                return "Fran\u00E7ais";
            case PORTUGUESE_BR:
                return "Portugu\u00EAs (Brasil)";
            case INDONESIAN:
                return "Bahasa Indonesia";
            case ITALIAN:
                return "Italiano";
            default:
                return null;
        }
    }

    /** The {@code R.string} resource name of this choice's picker label. */
    String labelKey() {
        if (isPseudo()) return "language_pseudo";
        if (isRtlPseudo()) return "language_pseudo_rtl";
        switch (tag) {
            case ENGLISH:
                return "language_english";
            case SINHALA:
                return "language_sinhala";
            case TAMIL:
                return "language_tamil";
            case SPANISH:
                return "language_spanish";
            case GERMAN:
                return "language_german";
            case FRENCH:
                return "language_french";
            case PORTUGUESE_BR:
                return "language_portuguese_br";
            case INDONESIAN:
                return "language_indonesian";
            case ITALIAN:
                return "language_italian";
            default:
                return "language_system";
        }
    }
}
