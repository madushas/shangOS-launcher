package dev.madusha.shangos;

import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;

import java.util.Locale;

/**
 * Applies the chosen UI language to the launcher: wraps the base context in {@code
 * MainActivity.attachBaseContext} so resources come from the picked locale, and sets the process
 * default {@link Locale} so {@link Formats} and date formatting agree with it. System default
 * derives the locale from the current base configuration every time, so a changed TV language is
 * picked up without a stale cached value.
 */
final class AppLocale {
    private AppLocale() {}

    static Context wrap(Context base) {
        Configuration baseConfig = base.getResources().getConfiguration();
        LocaleChoice choice = LocaleChoice.of(Prefs.readLanguage(base), Flavor.DEBUG);
        Locale locale = choice.locale();
        if (locale == null) {
            Locale.setDefault(systemLocale(baseConfig));
            return base;
        }
        Locale.setDefault(locale);
        Configuration config = new Configuration(baseConfig);
        config.setLocale(locale);
        return base.createConfigurationContext(config);
    }

    /**
     * Applies the saved choice to the process default immediately (the Activity then recreates).
     */
    static void apply(Context context, Prefs prefs) {
        LocaleChoice choice = LocaleChoice.of(prefs.language(), Flavor.DEBUG);
        Locale locale = choice.locale();
        if (locale == null) {
            Context app = context.getApplicationContext();
            Context base = app != null ? app : context;
            locale = systemLocale(base.getResources().getConfiguration());
        }
        Locale.setDefault(locale);
    }

    private static Locale systemLocale(Configuration config) {
        LocaleList locales = config.getLocales();
        Locale[] all = new Locale[locales.size()];
        for (int i = 0; i < all.length; i++) all[i] = locales.get(i);
        return LocaleChoice.primaryLocale(all, Locale.getDefault());
    }
}
