package dev.madusha.shangos;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

/**
 * Settings → Home screen: whether shangOS is the TV's home screen, and the way back to the TV's own
 * launcher.
 */
final class HomeScreen {
    // Stock launchers that shangos.sh may have switched off to let shangOS be the home screen.
    static final String[] STOCK_HOMES = {
        "com.google.android.tvlauncher",
        "com.google.android.apps.tv.launcherx",
        "com.google.android.leanbacklauncher"
    };

    private final Context context;
    private final Overlays overlays;

    HomeScreen(Context context, Overlays overlays) {
        this.context = context;
        this.overlays = overlays;
    }

    /** True when pressing Home on the remote opens shangOS. */
    boolean isDefault() {
        ResolveInfo r =
                context.getPackageManager()
                        .resolveActivity(SystemHome.intent(), PackageManager.MATCH_DEFAULT_ONLY);
        return r != null
                && r.activityInfo != null
                && context.getPackageName().equals(r.activityInfo.packageName);
    }

    void show() {
        if (!isDefault()) {
            overlays.notice(
                    context.getString(R.string.home_screen_title),
                    context.getString(R.string.home_screen_notice_body));
            return;
        }
        overlays.menu(
                context.getString(R.string.home_screen_title),
                new String[] {
                    context.getString(R.string.home_screen_keep_shangos),
                    context.getString(R.string.home_screen_return_tv)
                },
                0,
                choice -> {
                    if (choice == 1) restore();
                });
    }

    /**
     * Clears the "always use shangOS as Home" choice. Deprecated since API 30 with no replacement
     * for this one job (RoleManager can grant the Home role but not take it back), and still works
     * for the app's own package.
     */
    @SuppressWarnings("deprecation")
    private void forgetPreferredHome(PackageManager pm) {
        pm.clearPackagePreferredActivities(context.getPackageName());
    }

    /**
     * Hands Home back to the TV's own launcher. A launcher switched off over ADB can only be
     * switched on over ADB.
     */
    private void restore() {
        PackageManager pm = context.getPackageManager();
        boolean off = false;
        for (String pkg : STOCK_HOMES)
            try {
                int state = pm.getApplicationEnabledSetting(pkg);
                off |=
                        state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
                                || state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            } catch (IllegalArgumentException notInstalled) {
            }
        ComponentName other = SystemHome.other(context);
        if (off || other == null) {
            overlays.notice(
                    context.getString(R.string.home_screen_return_tv),
                    context.getString(R.string.home_screen_restore_body));
            return;
        }
        forgetPreferredHome(pm);
        context.startActivity(
                SystemHome.intent().setComponent(other).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
