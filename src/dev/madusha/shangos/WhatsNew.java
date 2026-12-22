package dev.madusha.shangos;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Offline What's new: reads the bundled {@code res/raw/changelog} off the main thread, parses the
 * current version's section with {@link ReleaseNotes}, and shows it in a scrollable full-screen
 * overlay. Shown once after an update on Home, and on demand from About. OK, Back or close marks
 * the current version seen; a missing section shows an honest fallback.
 */
final class WhatsNew {
    private final Activity activity;
    private final Ui ui;
    private final Overlays overlays;
    private final Prefs prefs;
    private final ScreenHost host;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final ExecutorService IO =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread t = new Thread(r, "shangOS release notes");
                        t.setDaemon(true);
                        t.setPriority(Thread.MIN_PRIORITY + 1);
                        return t;
                    });

    private static volatile String cached;
    private int requestSeq;

    WhatsNew(Activity activity, Ui ui, Overlays overlays, Prefs prefs, ScreenHost host) {
        this.activity = activity;
        this.ui = ui;
        this.overlays = overlays;
        this.prefs = prefs;
        this.host = host;
    }

    /** About → What's new: current version's notes on demand, with an honest fallback. */
    void show() {
        FrameLayout owner = overlays.current();
        showFor(AboutScreen.version(activity), true, owner, null, null);
    }

    /**
     * One-time notice after an update; {@code eligible} is rechecked at show time (Home still
     * showing, setup not auto-showing, no overlay opened meanwhile). The callback runs on close.
     */
    void showAfterUpdate(
            String version, Runnable onClosed, java.util.function.BooleanSupplier eligible) {
        showFor(version, false, null, onClosed, eligible);
    }

    private void showFor(
            String version,
            boolean fromSettings,
            FrameLayout owner,
            Runnable extraOnClosed,
            java.util.function.BooleanSupplier eligible) {
        final String target = version == null ? "" : version;
        final int token = ++requestSeq;
        load(changelog -> {
            if (token != requestSeq) return; // a newer request superseded this one
            boolean alive = !activity.isDestroyed() && !activity.isFinishing();
            if (fromSettings) {
                if (!NoticeGate.allowFromSettings(
                        !alive, owner != null && overlays.isCurrent(owner))) return;
            } else if (!NoticeGate.allowAutomaticNow(
                    !alive, eligible != null && eligible.getAsBoolean())) {
                return;
            }
            String notes = ReleaseNotes.notesFor(changelog, target);
            String fallback =
                    changelog == null
                            ? activity.getString(R.string.whats_new_changelog_unreadable)
                            : target.isEmpty()
                                    ? activity.getString(R.string.whats_new_no_notes_build)
                                    : activity.getString(
                                            R.string.whats_new_no_notes_version, target);
            showOverlay(target, notes.isEmpty() ? fallback : notes, fromSettings, extraOnClosed);
        });
    }

    private void showOverlay(
            String version, String body, boolean fromSettings, Runnable extraOnClosed) {
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        final boolean[] marked = {false};
        Runnable markSeen =
                () -> {
                    if (marked[0]) return;
                    marked[0] = true;
                    if (!version.isEmpty()) prefs.setLastSeenVersion(version);
                    if (extraOnClosed != null) extraOnClosed.run();
                };
        if (fromSettings) {
            overlays.onCancel(
                    () -> {
                        markSeen.run();
                        host.backToSettings(SettingsRows.ABOUT);
                    });
        } else {
            overlays.onCancel(markSeen);
        }
        TextView title = ui.text(R.string.whats_new_title, 34, Theme.WHITE, "sans-serif-medium");
        overlays.announce(title.getText());
        title.setLetterSpacing(-.02f);
        o.addView(title, ui.pos(700, 44, 48, 30));
        o.addView(
                ui.line(
                        version.isEmpty()
                                ? ui.string(R.string.whats_new_release_notes)
                                : ui.string(R.string.whats_new_version_label, version),
                        14,
                        Theme.textWhite(0xB3),
                        "sans-serif"),
                ui.pos(860, 20, 49, 78));
        ScrollView scroll = new ScrollView(activity);
        scroll.setFocusable(true);
        scroll.setFocusableInTouchMode(true);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setBackground(ui.shape(Theme.white(0x14), 18));
        scroll.setPadding(ui.px(20), ui.px(16), ui.px(20), ui.px(16));
        scroll.setClipToPadding(false);
        scroll.setClipChildren(true);
        scroll.setClipToOutline(true);
        scroll.setContentDescription(ui.string(R.string.whats_new_scroll_description));
        TextView text = ui.text(body, 14, Theme.textWhite(0xD9), "sans-serif");
        text.setSingleLine(false);
        text.setLineSpacing(ui.px(4), 1);
        scroll.addView(text);
        Runnable close =
                () -> {
                    overlays.close(false);
                    markSeen.run();
                };
        scroll.setOnKeyListener(
                (v, keyCode, event) -> {
                    if (event.getAction() != KeyEvent.ACTION_DOWN
                            || event.getRepeatCount() != 0) return false;
                    if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                            || keyCode == KeyEvent.KEYCODE_ENTER
                            || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                        close.run();
                        return true;
                    }
                    return false;
                });
        o.addView(scroll, ui.pos(864, 370, 48, 110));
        o.addView(
                ui.text(R.string.whats_new_hint, 12, Theme.textWhite(0x80), "sans-serif"),
                ui.pos(500, 16, 49, 496));
        host.post(scroll::requestFocus);
    }

    private void load(java.util.function.Consumer<String> onMain) {
        final String hit = cached;
        if (hit != null) {
            MAIN.post(() -> onMain.accept(hit));
            return;
        }
        final Context app = activity.getApplicationContext();
        try {
            IO.execute(
                    () -> {
                        String text = readChangelog(app);
                        MAIN.post(() -> onMain.accept(text));
                    });
        } catch (RuntimeException e) {
            onMain.accept(null);
        }
    }

    private static String readChangelog(Context context) {
        String hit = cached;
        if (hit != null) return hit;
        try (InputStream in = context.getResources().openRawResource(R.raw.changelog)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            String text = out.toString(StandardCharsets.UTF_8.name());
            cached = text;
            return text;
        } catch (IOException | RuntimeException e) {
            Dbg.d("notes", "changelog read failed: " + e.getClass().getSimpleName());
            return null;
        }
    }
}
