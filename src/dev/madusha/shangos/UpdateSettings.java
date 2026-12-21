package dev.madusha.shangos;

import android.app.Activity;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Settings → Check for updates: the opt-in GitHub Releases check (0.9.3), off by default. Choosing
 * Check now enables the preference and runs one request through {@link Net}; choosing Off/Turn off
 * clears it and never touches the network. The network read runs on {@link WidgetBoard.IO}, posts
 * its notice on the main thread, drops stale/destroyed results and never downloads, installs or
 * opens a browser. All parsing and result mapping are pure in {@link UpdateCheck}.
 */
final class UpdateSettings {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final Object lock = new Object();
    private int generation;

    UpdateSettings(Activity activity, Ui ui, Prefs prefs, Overlays overlays) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
    }

    /** The Settings value: Off by default, Unavailable in an offline build, else On. */
    String label() {
        if (!prefs.updateCheck()) return ui.string(R.string.common_off);
        if (!Flavor.NETWORK) return ui.string(R.string.update_check_value_unavailable);
        return ui.string(R.string.common_on);
    }

    String about() {
        return ui.string(R.string.settings_update_check_about);
    }

    /**
     * Off/Check now when off; Check again/Turn off when already enabled. {@code reload} rebuilds
     * Settings at {@code row} so the value text follows the saved preference.
     */
    void menu(Consumer<String> reload, String row) {
        final boolean on = prefs.updateCheck();
        String[] items =
                on
                        ? new String[] {
                            ui.string(R.string.update_check_check_again),
                            ui.string(R.string.update_check_turn_off)
                        }
                        : new String[] {
                            ui.string(R.string.common_off),
                            ui.string(R.string.update_check_check_now)
                        };
        overlays.menu(
                ui.string(R.string.settings_row_update_check_title),
                items,
                on ? -1 : 0,
                choice -> {
                    if (on) {
                        if (choice == 0) {
                            overlays.post(this::checkNow);
                        } else if (choice == 1) {
                            disable();
                            reload.accept(row);
                        }
                    } else {
                        if (choice == 0) {
                            disable();
                            reload.accept(row);
                        } else if (choice == 1) {
                            prefs.setUpdateCheck(true);
                            reload.accept(row);
                            overlays.post(this::checkNow);
                        }
                    }
                });
    }

    /** Turns the opt-in off and invalidates any in-flight result so it cannot show afterwards. */
    private void disable() {
        synchronized (lock) {
            generation++;
        }
        prefs.setUpdateCheck(false);
    }

    /**
     * Runs one check if the guard allows it (full build, Offline mode off, preference on). The
     * network call is off the main thread; its notice lands on main only while the Activity is
     * alive and no newer check superseded it.
     */
    void checkNow() {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        final int ticket;
        synchronized (lock) {
            ticket = ++generation;
        }
        UpdateCheck.Reason blocked =
                UpdateCheck.guard(Flavor.NETWORK, prefs.offline(), prefs.updateCheck());
        if (blocked != UpdateCheck.Reason.NONE) {
            show(UpdateCheck.unavailable(blocked), ticket);
            return;
        }
        final String installed = PrivacyScreen.version(activity);
        WidgetBoard.IO.execute(() -> {
            UpdateCheck.Outcome result;
            try {
                byte[] bytes =
                        Net.fetch(
                                UpdateCheck.LATEST_URL,
                                Net.Kind.JSON,
                                UpdateCheck.MAX_RESPONSE_BYTES);
                String json = decodeUtf8(bytes);
                result =
                        json == null
                                ? UpdateCheck.unavailable(UpdateCheck.Reason.RESPONSE)
                                : UpdateCheck.fromJson(installed, json);
            } catch (Exception e) {
                result = UpdateCheck.unavailable(UpdateCheck.Reason.NETWORK);
            }
            final UpdateCheck.Outcome outcome = result;
            if (activity.isDestroyed() || activity.isFinishing()) return;
            activity.runOnUiThread(() -> show(outcome, ticket));
        });
    }

    private void show(UpdateCheck.Outcome outcome, int ticket) {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        synchronized (lock) {
            if (ticket != generation) return;
        }
        if (!UpdateCheck.shouldShow(outcome, prefs.updateCheck())) return;
        overlays.notice(ui.string(R.string.settings_row_update_check_title), body(outcome));
    }

    private String body(UpdateCheck.Outcome outcome) {
        switch (outcome.result) {
            case UPDATE_AVAILABLE:
                return ui.string(R.string.update_check_result_available, outcome.version);
            case UP_TO_DATE:
                return ui.string(R.string.update_check_result_up_to_date, outcome.version);
            default:
                switch (outcome.reason) {
                    case OFF:
                        return ui.string(R.string.update_check_result_off);
                    case OFFLINE_BUILD:
                        return ui.string(R.string.update_check_result_offline_build);
                    case OFFLINE_MODE:
                        return ui.string(R.string.update_check_result_offline_mode);
                    case NETWORK:
                        return ui.string(R.string.update_check_result_network);
                    case INSTALLED:
                        return ui.string(R.string.update_check_result_installed);
                    default:
                        return ui.string(R.string.update_check_result_response);
                }
        }
    }

    private static String decodeUtf8(byte[] bytes) {
        if (bytes == null) return null;
        try {
            CharsetDecoder decoder =
                    StandardCharsets.UTF_8
                            .newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .onUnmappableCharacter(CodingErrorAction.REPORT);
            return decoder.decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }
}
