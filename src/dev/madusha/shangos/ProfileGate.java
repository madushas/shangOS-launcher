package dev.madusha.shangos;

import android.app.Activity;
import android.os.SystemClock;
import android.widget.FrameLayout;

import java.util.List;

/**
 * The PIN gate overlay: verifies a profile's saved PIN with {@link PinPad}, off the main thread
 * ({@link PinHash#verify} runs on the widgets' background pool), and runs the callback once when
 * verified. Wrong entries stay on the gate with the process-shared {@link PinThrottle} rate limit
 * (failure is recorded when the background verify finishes even if the gate was cancelled or
 * replaced; only a verified success resets it, and the shared throttle survives recreate and
 * reopen until the process is force-stopped). Back or Cancel runs no action and returns focus to
 * the opener (or to a caller's onCancel overlay). Stale asynchronous results after destroy,
 * replacement or cancel are dropped.
 */
final class ProfileGate {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;

    private int generation;
    private boolean active;
    private FrameLayout overlay;
    private PinPad pad;
    private Runnable cancelAction;

    ProfileGate(Activity activity, Ui ui, Prefs prefs, Overlays overlays) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
    }

    /**
     * Opens the gate for {@code profileId}. {@code actionTitle} names what will happen after the
     * PIN is verified; {@code onVerified} runs exactly once on the main thread after closing the
     * gate; {@code onCancel} (optional) runs after Back/Cancel closes it.
     */
    boolean verify(
            String profileId, String actionTitle, Runnable onVerified, Runnable onCancel) {
        if (activity.isDestroyed() || activity.isFinishing()) return false;
        List<Profiles.Profile> list = prefs.profiles();
        Profiles.Profile target = Profiles.find(list, profileId);
        String hash = prefs.pinHash(profileId);
        if (target == null || !PinHash.isValid(hash)) {
            overlays.notice(
                    "PIN required",
                    "No PIN is set for that profile. An adult can set one in Settings, Profile.");
            return false;
        }
        final PinThrottle throttle = PinThrottle.shared("profile:" + profileId);
        final String title = target.name + " PIN";
        final String action = actionTitle == null || actionTitle.isEmpty() ? "Enter PIN" : actionTitle;
        if (overlay != null && overlays.isCurrent(overlay)) overlays.close(false);
        final int token = ++generation;
        active = true;
        cancelAction = onCancel;
        final FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlay = o;
        overlays.onCancel(() -> cancelled(token));
        final PinPad created =
                new PinPad(
                        activity,
                        ui,
                        PinPad.Mode.VERIFY,
                        title,
                        action,
                        throttle,
                        new PinPad.Listener() {
                            @Override
                            public void onSubmit(String pin) {
                                verifyPin(token, hash, throttle, pin, onVerified, o);
                            }

                            @Override
                            public void onCancel() {
                                if (active
                                        && token == generation
                                        && overlay == o
                                        && overlays.isCurrent(o)) overlays.close(true);
                            }
                        });
        pad = created;
        o.addView(created, new FrameLayout.LayoutParams(-1, -1));
        overlays.post(
                () -> {
                    if (active
                            && token == generation
                            && overlay == o
                            && overlays.isCurrent(o)
                            && pad == created) created.focusInitial();
                });
        return true;
    }

    private void verifyPin(
            final int token,
            final String hash,
            final PinThrottle throttle,
            String pin,
            final Runnable onVerified,
            final FrameLayout opened) {
        final PinPad currentPad = pad;
        if (currentPad == null) return;
        currentPad.setBusy(true, "Checking\u2026");
        WidgetBoard.IO.execute(
                () -> {
                    final boolean ok = PinHash.verify(pin, hash);
                    // Record before posting: cancel, replacement or destroy must not erase a
                    // completed wrong attempt, and only a verified success resets the throttle.
                    throttle.complete(ok, SystemClock.uptimeMillis());
                    overlays.post(
                            () -> {
                                if (activity.isDestroyed() || activity.isFinishing()) {
                                    stale(token, opened);
                                    return;
                                }
                                if (!active
                                        || token != generation
                                        || pad != currentPad
                                        || overlay != opened
                                        || !overlays.isCurrent(opened)) {
                                    stale(token, opened);
                                    return;
                                }
                                if (ok) {
                                    active = false;
                                    generation++;
                                    pad = null;
                                    overlay = null;
                                    cancelAction = null;
                                    overlays.close(false);
                                    if (onVerified != null) onVerified.run();
                                } else {
                                    currentPad.setBusy(false, null);
                                    currentPad.wrong();
                                }
                            });
                });
    }

    private void stale(int token, FrameLayout opened) {
        if (token == generation && overlay == opened) {
            active = false;
            generation++;
            pad = null;
            overlay = null;
            cancelAction = null;
        }
    }

    private void cancelled(int token) {
        if (!active || token != generation) return;
        active = false;
        generation++;
        pad = null;
        overlay = null;
        Runnable action = cancelAction;
        cancelAction = null;
        if (action != null) action.run();
    }
}
