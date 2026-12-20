package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * Settings → System → Backup & restore. Opens the backup menu (back up, restore, what is
 * included), starts the SAF document pickers with no storage permission, routes their results,
 * validates the chosen file off the main thread, asks before replacing anything, and starts the
 * Activity over after a successful restore so every screen shows the restored state.
 */
final class BackupSettings {
    /** Request codes for the SAF pickers; must not collide with the wallpaper or tile-art ones. */
    static final int REQUEST_EXPORT = 7825;

    static final int REQUEST_RESTORE = 7826;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final Overlays overlays;
    private final AppRepo repo;

    private int pending;
    private boolean working;
    private BackupIo.Staged staged;

    BackupSettings(Activity activity, Ui ui, Prefs prefs, Overlays overlays, AppRepo repo) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.overlays = overlays;
        this.repo = repo;
    }

    /** Opens the Backup & restore menu. */
    void menu() {
        if (working) {
            overlays.notice("Backup & restore", "A backup or restore is still in progress.");
            return;
        }
        overlays.menu(
                "Backup & restore",
                new String[] {"Back up settings", "Restore from file", "What is included?"},
                -1,
                choice -> {
                    if (choice == 0) startExport();
                    else if (choice == 1) startRestore();
                    else showIncluded();
                });
    }

    private void showIncluded() {
        overlays.notice(
                "What is included?",
                "Included: your settings (appearance, wallpaper and photo, name, Home style,"
                        + " layout, folders, app order, hidden apps, custom app names, widgets,"
                        + " motion, sound, performance, weather and temperature preferences,"
                        + " setup progress), your photo, and custom tile pictures for installed"
                        + " apps.\n\nNot included: PINs (when they exist), signing keys (never"
                        + " stored), recent apps, weather and pinned-city caches, crash records,"
                        + " permission grants (they stay with this TV), and What's new"
                        + " bookkeeping. A backup is a local file you choose; it is not"
                        + " encrypted.");
    }

    private void startExport() {
        if (working) return;
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE, "shangos-backup.zip");
        pending = REQUEST_EXPORT;
        try {
            activity.startActivityForResult(intent, REQUEST_EXPORT);
        } catch (RuntimeException e) {
            pending = 0;
            overlays.notice("Backup & restore", "This TV can't open a file picker.");
        }
    }

    private void startRestore() {
        if (working) return;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(
                Intent.EXTRA_MIME_TYPES,
                new String[] {"application/zip", "application/octet-stream"});
        pending = REQUEST_RESTORE;
        try {
            activity.startActivityForResult(intent, REQUEST_RESTORE);
        } catch (RuntimeException e) {
            pending = 0;
            overlays.notice("Backup & restore", "This TV can't open a file picker.");
        }
    }

    /** Result of the SAF pickers (called by MainActivity.onActivityResult). */
    void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_EXPORT && requestCode != REQUEST_RESTORE) return;
        boolean matches = pending == requestCode;
        pending = 0;
        if (!matches) return; // recreated while the picker was open: no pending request
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQUEST_EXPORT) export(uri);
        else prepareRestore(uri);
    }

    private void export(Uri uri) {
        working = true;
        ArrayList<String> installed = HomeData.installed(repo);
        String version = AboutScreen.version(activity);
        BackupIo.export(
                activity,
                uri,
                prefs,
                installed,
                version,
                (ok, message) -> {
                    working = false;
                    if (activity.isDestroyed() || activity.isFinishing()) return;
                    if (ok)
                        overlays.notice(
                                "Backup saved",
                                "Your settings and pictures were saved to the file you chose."
                                        + " Keep it private: it is not encrypted.");
                    else
                        overlays.notice(
                                "Could not back up",
                                message == null ? "Could not save the backup." : message);
                });
    }

    private void prepareRestore(Uri uri) {
        working = true;
        BackupIo.prepareRestore(
                activity,
                uri,
                prefs,
                (result, message) -> {
                    working = false;
                    if (activity.isDestroyed() || activity.isFinishing()) {
                        BackupIo.discard(activity, result);
                        return;
                    }
                    if (result == null) {
                        overlays.notice(
                                "Could not restore",
                                message == null
                                        ? "This file could not be read as a shangOS backup."
                                        : message);
                        return;
                    }
                    confirmRestore(result);
                });
    }

    private void confirmRestore(BackupIo.Staged result) {
        staged = result;
        FrameLayout o = overlays.open(Theme.SCRIM);
        FrameLayout panel = overlays.panel(o, 460, 0);
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(ui.px(28), ui.px(26), ui.px(28), ui.px(18));
        panel.addView(column, new FrameLayout.LayoutParams(-1, -2));
        column.addView(ui.text("Restore settings?", Metrics.TITLE, Theme.WHITE, "sans-serif-medium"));
        TextView body =
                ui.text(
                        "This replaces your current shangOS settings and pictures.",
                        Metrics.BODY,
                        Theme.white(0xD9),
                        "sans-serif");
        body.setLineSpacing(ui.px(5), 1);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(-1, -2);
        bodyLp.topMargin = ui.px(12);
        bodyLp.bottomMargin = ui.px(22);
        column.addView(body, bodyLp);
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setClipChildren(false);
        LinearLayout.LayoutParams buttonsLp = new LinearLayout.LayoutParams(-1, -2);
        buttonsLp.gravity = Gravity.RIGHT;
        column.addView(buttons, buttonsLp);
        TextView cancel =
                overlays.button(
                        buttons,
                        "Cancel",
                        false,
                        () -> {
                            BackupIo.Staged held = staged;
                            staged = null;
                            overlays.close(false);
                            if (held != null) BackupIo.discard(activity, held);
                        });
        overlays.button(
                buttons,
                "Restore",
                true,
                () -> {
                    BackupIo.Staged held = staged;
                    staged = null;
                    overlays.close(false);
                    if (held != null) apply(held);
                });
        overlays.onCancel(
                () -> {
                    BackupIo.Staged held = staged;
                    staged = null;
                    if (held != null) BackupIo.discard(activity, held);
                });
        overlays.post(cancel::requestFocus);
    }

    private void apply(BackupIo.Staged result) {
        working = true;
        ArrayList<String> installed = HomeData.installed(repo);
        BackupIo.applyRestore(
                activity,
                prefs,
                result,
                installed,
                (ok, message) -> {
                    working = false;
                    if (activity.isDestroyed() || activity.isFinishing()) return;
                    if (ok) {
                        activity.recreate();
                    } else {
                        overlays.notice(
                                "Could not restore",
                                message == null
                                        ? "Could not restore the backup. Your settings were left"
                                                + " unchanged."
                                        : message);
                    }
                });
    }

    /** The Activity is going away: drop pending requests and any staged restore. */
    void onDestroy() {
        pending = 0;
        working = false;
        BackupIo.Staged held = staged;
        staged = null;
        if (held != null) BackupIo.discard(activity, held);
    }
}
