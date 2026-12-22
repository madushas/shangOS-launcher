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
            overlays.notice(
                    ui.string(R.string.settings_row_backup_title),
                    ui.string(R.string.backup_in_progress));
            return;
        }
        overlays.menu(
                ui.string(R.string.settings_row_backup_title),
                new String[] {
                    ui.string(R.string.backup_menu_export),
                    ui.string(R.string.backup_menu_restore),
                    ui.string(R.string.backup_menu_included)
                },
                -1,
                choice -> {
                    if (choice == 0) startExport();
                    else if (choice == 1) startRestore();
                    else showIncluded();
                });
    }

    private void showIncluded() {
        overlays.notice(
                ui.string(R.string.backup_included_title),
                ui.string(R.string.backup_included_body));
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
            overlays.notice(
                    ui.string(R.string.settings_row_backup_title),
                    ui.string(R.string.backup_no_picker));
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
            overlays.notice(
                    ui.string(R.string.settings_row_backup_title),
                    ui.string(R.string.backup_no_picker));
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
                                ui.string(R.string.backup_saved_title),
                                ui.string(R.string.backup_saved_body));
                    else
                        overlays.notice(
                                ui.string(R.string.backup_error_title),
                                message == null
                                        ? ui.string(R.string.backup_error_message)
                                        : message);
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
                                ui.string(R.string.backup_restore_error_title),
                                message == null
                                        ? ui.string(R.string.backup_restore_invalid_message)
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
        column.addView(
                ui.text(
                        R.string.backup_confirm_title,
                        Metrics.TITLE,
                        Theme.WHITE,
                        "sans-serif-medium"));
        TextView body =
                ui.text(
                        ui.string(R.string.backup_confirm_body),
                        Metrics.BODY,
                        Theme.textWhite(0xD9),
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
        buttonsLp.gravity = Gravity.END;
        column.addView(buttons, buttonsLp);
        TextView cancel =
                overlays.button(
                        buttons,
                        ui.string(R.string.common_cancel),
                        false,
                        () -> {
                            BackupIo.Staged held = staged;
                            staged = null;
                            overlays.close(false);
                            if (held != null) BackupIo.discard(activity, held);
                        });
        overlays.button(
                buttons,
                ui.string(R.string.common_restore),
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
                                ui.string(R.string.backup_restore_error_title),
                                message == null
                                        ? ui.string(R.string.backup_restore_failed_unchanged)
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
