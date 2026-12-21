package dev.madusha.shangos;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Locale;

/**
 * Applies the chosen UI language to the launcher: wraps the base context in {@code
 * MainActivity.attachBaseContext} so resources come from the picked locale, and sets the process
 * default {@link Locale} so {@link Formats} and date formatting agree with it. System default
 * restores the locale captured once at process start.
 */
final class AppLocale {
    private AppLocale() {}

    private static Locale systemLocale;

    /** Captured before any override so switching back to System restores the TV's own locale. */
    private static Locale systemLocale() {
        if (systemLocale == null) systemLocale = Locale.getDefault();
        return systemLocale;
    }

    static Context wrap(Context base) {
        Locale system = systemLocale();
        LocaleChoice choice = LocaleChoice.of(Prefs.readLanguage(base), Flavor.DEBUG);
        Locale locale = choice.locale();
        if (locale == null) {
            Locale.setDefault(system);
            return base;
        }
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        return base.createConfigurationContext(config);
    }

    /**
     * Applies the saved choice to the process default immediately (the Activity then recreates).
     */
    static void apply(Prefs prefs) {
        LocaleChoice choice = LocaleChoice.of(prefs.language(), Flavor.DEBUG);
        Locale locale = choice.locale();
        Locale.setDefault(locale == null ? systemLocale() : locale);
    }
}
