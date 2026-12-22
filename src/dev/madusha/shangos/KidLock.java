package dev.madusha.shangos;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Enforces Kids time limits at the launcher level: a full-screen lock over Home when a Kid profile
 * is past its daily allowance or inside bedtime, the central launch guard, and a parent unlock
 * through an adult's PIN that grants a short override.
 *
 * <p>The lock is one {@link Overlays} panel, so Home's tiles, tabs, quick panel, search and profile
 * button are behind a focus trap and {@link BackPolicy} ignores Back while it is up. A parent
 * unlock verifies an adult PIN with {@link ProfileGate} (through {@link Host}); success stores an
 * in-memory override for that Kid profile and dismisses the lock, and the lock returns when the
 * override expires. Overrides are process memory only, keyed by profile, and expire on the
 * monotonic clock: force-stop, reboot or process death drops them (an Activity recreate keeps
 * them).
 *
 * <p>This is honest launcher-level enforcement: it cannot close an app that is already in front
 * (press Home to come back to the lock), and it is not a system restriction. Usage is the TV's
 * foreground time today from the optional usage-access grant; without that grant limits are off and
 * nothing is blocked.
 */
final class KidLock {
    /** What the lock asks of the launcher: run the shared PIN gate. */
    interface Host {
        void verify(String profileId, String actionTitle, Runnable onVerified, Runnable onCancel);
    }

    /**
     * How often a resumed launcher re-checks the clock; one Handler callback, no per-frame work.
     */
    static final long TICK_MS = 30_000L;

    /** Expiry per profile id on the monotonic clock (process memory only). */
    private static final KidOverrides OVERRIDES = new KidOverrides();

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final Host host;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean resumed;
    private boolean usageGranted;
    private boolean usageChecked;
    private boolean usageKnown;
    private int usageGeneration;
    private long cachedUsedMillis;
    private long cachedEpochDay = Long.MIN_VALUE;
    private long cachedUptime;
    private FrameLayout lockOverlay;

    private final Runnable tick = this::onTick;

    KidLock(Activity activity, Ui ui, Prefs prefs, Overlays overlays, Host host) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.host = host;
    }

    // ---- override (transient, per profile, process memory only) ----

    static void grantOverride(String profileId, int minutes, long nowMillis) {
        OVERRIDES.grant(profileId, minutes, nowMillis);
    }

    static long overrideExpiry(String profileId, long nowMillis) {
        return OVERRIDES.expiry(profileId, nowMillis);
    }

    /** Drops an id's override: its profile was deleted, or a new profile reuses the id. */
    static void forgetOverride(String profileId) {
        OVERRIDES.forget(profileId);
    }

    // ---- state ----

    /** True while the lock panel is the open overlay. */
    boolean locked() {
        return lockOverlay != null && overlays.isCurrent(lockOverlay);
    }

    /**
     * True when the current Kid profile may not use the TV now. Adults, disabled limits, an active
     * override and a missing usage-access grant all answer false.
     */
    boolean blocked() {
        Profiles.Profile profile = prefs.currentProfile();
        if (!KidPolicy.isKid(profile)) return false;
        if (!usageAvailable()) return false;
        KidLimits.Config config = KidLimits.decode(prefs.kidLimits(profile.id));
        if (!config.enabled()) return false;
        long now = SystemClock.uptimeMillis();
        KidLimitGate.Override override =
                KidLimitGate.Override.until(
                        overrideExpiry(profile.id, now), KidLimitGate.DEFAULT_OVERRIDE_MINUTES);
        return KidLimitGate.decide(
                        config, LocalDateTime.now(), usedToday(now), usageKnown, override, now)
                .blocked();
    }

    /** The launch guard: true (and shows the lock) when this launch must not happen. */
    boolean guard() {
        if (!blocked()) return false;
        // A launch can be started from a folder panel or another launcher overlay: clear it so the
        // lock really replaces the way in (a PIN gate is never reachable from a launch action).
        if (overlays.isOpen() && !locked()) overlays.close(false);
        showLock();
        return true;
    }

    private boolean usageAvailable() {
        if (!usageChecked) {
            usageGranted = UsageAccess.granted(activity);
            usageChecked = true;
        }
        return usageGranted;
    }

    /** Cached foreground millis today, plus the launcher's own foreground time since the read. */
    private long usedToday(long nowUptime) {
        if (!usageKnown) return 0;
        // Same rule as KidLimits.usedTodayMillis: an earlier day resets, a same-day or future
        // cached reading is kept (a backwards clock must not hand back a fresh allowance).
        return KidLimits.estimatedUsedMillis(
                cachedUsedMillis,
                cachedEpochDay,
                LocalDate.now().toEpochDay(),
                nowUptime - cachedUptime);
    }

    private KidLimitGate.Decision decision() {
        Profiles.Profile profile = prefs.currentProfile();
        long now = SystemClock.uptimeMillis();
        KidLimits.Config config =
                profile == null
                        ? KidLimits.Config.OFF
                        : KidLimits.decode(prefs.kidLimits(profile.id));
        KidLimitGate.Override override =
                profile == null
                        ? KidLimitGate.Override.NONE
                        : KidLimitGate.Override.until(
                                overrideExpiry(profile.id, now),
                                KidLimitGate.DEFAULT_OVERRIDE_MINUTES);
        return KidLimitGate.decide(
                config, LocalDateTime.now(), usedToday(now), usageKnown, override, now);
    }

    // ---- lifecycle ----

    void onResume() {
        resumed = true;
        usageChecked = false;
        usageGranted = UsageAccess.granted(activity);
        usageChecked = true;
        refreshUsage();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    void onPause() {
        resumed = false;
        handler.removeCallbacks(tick);
    }

    private void onTick() {
        if (!resumed) return;
        if (usageKnown && cachedEpochDay != LocalDate.now().toEpochDay()) refreshUsage();
        check();
        handler.postDelayed(tick, TICK_MS);
    }

    /** One bounded background reading; stale answers after pause or a newer read are dropped. */
    private void refreshUsage() {
        if (!usageGranted) return;
        final int token = ++usageGeneration;
        final long epochDay = LocalDate.now().toEpochDay();
        WidgetBoard.IO.execute(() -> {
            UsageAccess.Today today = UsageAccess.usedToday(activity.getApplicationContext());
            overlays.post(() -> {
                if (!resumed || token != usageGeneration) return;
                usageKnown = today.available;
                if (today.available) {
                    cachedUsedMillis = today.usedMillis;
                    cachedEpochDay = epochDay;
                    cachedUptime = SystemClock.uptimeMillis();
                }
                check();
            });
        });
    }

    private void check() {
        if (!resumed) return;
        if (blocked()) {
            if (!locked()) showLock();
        } else if (locked()) {
            dismissLock();
        }
    }

    private void dismissLock() {
        if (locked()) overlays.close(false);
        lockOverlay = null;
    }

    // ---- the lock panel ----

    private void showLock() {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        if (overlays.isOpen()) return; // a PIN gate or notice owns the screen; it re-shows us
        KidLimitGate.Decision decision = decision();
        if (!decision.blocked()) return;
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        lockOverlay = o;
        overlays.onCancel(null);
        boolean bedtime = decision.state == KidLimitGate.State.BLOCKED_BEDTIME;
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ui.px(560), -2);
        lp.gravity = Gravity.CENTER;
        o.addView(column, lp);

        TextView title =
                ui.text(
                        bedtime ? R.string.kid_lock_bedtime_title : R.string.kid_lock_time_title,
                        34,
                        Theme.WHITE,
                        "sans-serif-medium");
        title.setGravity(Gravity.CENTER);
        column.addView(title);
        overlays.announce(title.getText());
        TextView left =
                ui.text(
                        bedtime
                                ? ui.string(
                                        R.string.kid_lock_bedtime_ends,
                                        KidLimits.clockText(ui, decision.endsAtMinuteOfDay))
                                : ui.string(R.string.kid_lock_time_ends),
                        20,
                        Theme.WHITE,
                        "sans-serif-medium");
        left.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(-1, -2);
        leftLp.topMargin = ui.px(14);
        column.addView(left, leftLp);
        TextView body =
                ui.text(
                        bedtime
                                ? ui.string(
                                        R.string.kid_lock_bedtime_body,
                                        Profiles.displayName(prefs.currentProfile(), ui))
                                : ui.string(R.string.kid_lock_time_body),
                        Metrics.BODY,
                        Theme.textWhite(0xC7),
                        "sans-serif");
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(ui.px(4), 1);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(-1, -2);
        bodyLp.topMargin = ui.px(18);
        bodyLp.bottomMargin = ui.px(28);
        column.addView(body, bodyLp);

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setClipChildren(false);
        column.addView(list, new LinearLayout.LayoutParams(-1, -2));
        View unlock =
                overlays.row(list, ui.string(R.string.kid_lock_unlock), false, this::askParent);
        overlays.post(unlock::requestFocus);
    }

    // ---- parent unlock ----

    private void askParent() {
        final Profiles.Profile kid = prefs.currentProfile();
        if (!KidPolicy.isKid(kid)) return;
        ArrayList<Profiles.Profile> adults = new ArrayList<>();
        for (Profiles.Profile p : prefs.profiles())
            if (p != null && KidPolicy.isAdult(p) && PinHash.isValid(prefs.pinHash(p.id)))
                adults.add(p);
        if (adults.isEmpty()) {
            overlays.notice(
                    ui.string(R.string.kid_lock_no_pin_title),
                    ui.string(R.string.kid_lock_no_pin_body),
                    this::showLockIfBlocked);
            return;
        }
        if (adults.size() == 1) {
            verifyAdult(adults.get(0), kid);
            return;
        }
        String[] names = new String[adults.size()];
        for (int i = 0; i < names.length; i++) names[i] = Profiles.displayName(adults.get(i), ui);
        overlays.menu(
                ui.string(R.string.kid_lock_choose_adult),
                names,
                -1,
                choice -> {
                    if (choice >= 0 && choice < adults.size()) verifyAdult(adults.get(choice), kid);
                });
        overlays.onCancel(this::showLockIfBlocked);
    }

    private void verifyAdult(final Profiles.Profile adult, final Profiles.Profile kid) {
        host.verify(
                adult.id,
                ui.string(R.string.kid_lock_verify_action, Profiles.displayName(adult, ui)),
                () -> {
                    grantOverride(
                            kid.id,
                            KidLimitGate.DEFAULT_OVERRIDE_MINUTES,
                            SystemClock.uptimeMillis());
                    dismissLock();
                },
                this::showLockIfBlocked);
    }

    private void showLockIfBlocked() {
        if (blocked()) showLock();
    }
}
