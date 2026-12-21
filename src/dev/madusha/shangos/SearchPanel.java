package dev.madusha.shangos;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewParent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * The All apps search overlay: a full-screen panel with a search field, an honest result count or
 * empty message, and the installed apps matching through {@link AppSearch} in the shared {@link
 * AppGrid} tile pool. Down from the field enters the grid, Up from the top result row returns to
 * the field, OK/Enter with a sole result launches it, and Back closes without launching and returns
 * focus to the opener. An open app menu replaces the overlay and Back lands on the opener, like the
 * folder panel. No voice input or permission.
 */
final class SearchPanel {
    /** The entry pill's width and height for the Apps tab, in design units. */
    static final float ENTRY_W = 112, ENTRY_H = 32;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final AppGrid.Host host;
    private final Overlays overlays;
    private final Runnable fallbackFocus;

    private boolean active;
    private FrameLayout overlay;
    private EditText field;
    private TextView status;
    private AppGrid grid;
    private SearchGridSource source;
    private Selection selection;

    SearchPanel(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            AppGrid.Host host,
            Overlays overlays,
            Runnable fallbackFocus) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.host = host;
        this.overlays = overlays;
        this.fallbackFocus = fallbackFocus;
    }

    boolean isOpen() {
        return active;
    }

    /**
     * A focusable Search pill for the Apps tab and the all apps panel header: glass at rest, the
     * white focused block on focus, with content description "Search apps".
     */
    static TextView button(Ui ui, boolean light, float height, Feedback feedback, Runnable action) {
        TextView button =
                ui.text(
                        ui.string(R.string.search_title),
                        Metrics.CAPTION,
                        Theme.ink(light, 0xFF),
                        "sans-serif-medium");
        button.setGravity(Gravity.CENTER);
        button.setSingleLine(true);
        button.setPadding(ui.px(10), 0, ui.px(10), 0);
        ui.focus(button);
        Drawable rest = ui.glass(button, light, height / 2f);
        GradientDrawable focused = ui.shape(Theme.focusFill(light), height / 2f);
        Runnable paint =
                () -> {
                    boolean f = button.hasFocus();
                    button.setBackground(f ? focused : rest);
                    button.setTextColor(f ? Theme.focusInk(light) : Theme.ink(light, 0xFF));
                    button.setContentDescription(ui.string(R.string.search_title));
                };
        paint.run();
        button.setOnFocusChangeListener((v, f) -> {
            paint.run();
            button.animate().cancel();
            float scale = f ? 1.04f : 1f;
            if (feedback.motion())
                button.animate()
                        .scaleX(scale)
                        .scaleY(scale)
                        .setDuration(220)
                        .setInterpolator(Motion.EASE)
                        .start();
            else {
                button.setScaleX(scale);
                button.setScaleY(scale);
            }
        });
        button.setOnClickListener(v -> {
            feedback.click();
            action.run();
        });
        return button;
    }

    /** Opens the search overlay over the current page; a no-op while another overlay is open. */
    void open() {
        if (!KidPolicy.canSearch(prefs.currentProfile())) return;
        if (active) {
            if (overlays.isCurrent(overlay)) return;
            detach();
        }
        if (overlays.isOpen()) return;
        active = true;
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlay = o;
        overlays.onCancel(() -> cleanup(true));

        TextView title =
                ui.text(
                        R.string.search_title,
                        Metrics.DISPLAY,
                        Theme.WHITE,
                        "sans-serif-medium");
        title.setLetterSpacing(-.02f);
        o.addView(title, ui.pos(300, 44, 48, 22));
        status = ui.line("", Metrics.CAPTION, Theme.white(0x99), "sans-serif");
        status.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        o.addView(status, ui.pos(360, 24, 960 - 48 - 360, 32));

        field = new EditText(activity);
        field.setSingleLine(true);
        field.setHint(R.string.search_title);
        field.setHintTextColor(Theme.white(0x66));
        field.setTextColor(Theme.WHITE);
        field.setContentDescription(ui.string(R.string.search_title));
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, ui.px(Metrics.HEADING));
        field.setPadding(ui.px(20), 0, ui.px(20), 0);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        Runnable ring =
                () -> {
                    GradientDrawable bg = ui.shape(Theme.white(0x1F), Metrics.CONTROL);
                    if (field.hasFocus()) bg.setStroke(ui.px(1.5f), Theme.WHITE);
                    field.setBackground(bg);
                };
        ring.run();
        field.setOnFocusChangeListener((v, f) -> {
            ring.run();
            if (!f) hideKeyboard();
        });
        o.addView(field, ui.pos(864, 52, 48, 78));

        source = new SearchGridSource(prefs, repo, ui);
        selection = new Selection(null);
        grid =
                new AppGrid(
                        activity,
                        ui,
                        prefs,
                        repo,
                        feedback,
                        gridHost,
                        selection,
                        GridSpec.search(),
                        source,
                        page);
        grid.build(o);
        wireField();
        updateStatus();
        overlays.post(() -> {
            if (!active || field == null) return;
            field.requestFocus();
            showKeyboard();
        });
    }

    /** The app list changed while the overlay is open: filter the new list, keeping focus safe. */
    void refresh() {
        if (!active) return;
        if (!overlays.isCurrent(overlay)) {
            detach();
            return;
        }
        if (field == null || grid == null || source == null) return;
        boolean tileFocused = grid.focusedIndex() >= 0;
        String key = selection == null ? null : selection.key;
        source.rebuild();
        grid.update(false);
        updateStatus();
        if (tileFocused && key != null) {
            if (!grid.focusKey(key)) focusField();
        } else if (!field.hasFocus()) {
            field.requestFocus();
        }
    }

    void pause() {
        if (active && overlays.isCurrent(overlay) && grid != null) grid.pause();
    }

    private InputMethodManager keyboard() {
        return (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
    }

    private void showKeyboard() {
        if (field == null) return;
        InputMethodManager km = keyboard();
        if (km != null) km.showSoftInput(field, 0);
    }

    private void hideKeyboard() {
        if (field == null) return;
        InputMethodManager km = keyboard();
        if (km != null) km.hideSoftInputFromWindow(field.getWindowToken(), 0);
    }

    private void focusField() {
        if (field == null) return;
        field.requestFocus();
    }

    private void wireField() {
        field.addTextChangedListener(
                new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

                    public void onTextChanged(CharSequence s, int a, int b, int c) {}

                    public void afterTextChanged(Editable s) {
                        if (!active || source == null || grid == null || field == null) return;
                        String next = s == null ? "" : s.toString();
                        if (!source.query(next)) return;
                        grid.update(true);
                        updateStatus();
                        if (!field.hasFocus() && source.count() == 0) field.requestFocus();
                    }
                });
        field.setOnKeyListener((v, key, e) -> {
            if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                    moveToResults();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_CENTER
                    || key == KeyEvent.KEYCODE_ENTER
                    || key == KeyEvent.KEYCODE_NUMPAD_ENTER) {
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) submit();
                return true;
            }
            return false;
        });
        field.setOnEditorActionListener((v, action, e) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH
                    || action == EditorInfo.IME_ACTION_DONE
                    || action == EditorInfo.IME_ACTION_GO) {
                submit();
                return true;
            }
            return false;
        });
    }

    private void moveToResults() {
        if (field == null) return;
        if (grid == null || source == null || source.count() == 0) {
            field.requestFocus();
            return;
        }
        hideKeyboard();
        if (!grid.focusIndex(0)) field.requestFocus();
    }

    private void submit() {
        if (!active || source == null || field == null) return;
        int action = SearchState.enterAction(source.count());
        if (action == SearchState.ENTER_LAUNCH) {
            ArrayList<GridItem> items = source.items();
            if (!items.isEmpty() && items.get(0).app != null) launch(items.get(0).app, null);
        } else if (action == SearchState.ENTER_FOCUS_FIRST) {
            moveToResults();
        } else {
            field.requestFocus();
        }
    }

    private void updateStatus() {
        if (status == null || source == null || field == null) return;
        String text = SearchState.status(ui, source.loaded(), source.query(), source.count());
        status.setText(text);
        status.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void launch(App app, View origin) {
        if (app == null || !active) return;
        cleanup(false);
        overlays.close(false);
        host.launch(app, origin);
    }

    /** Hides the keyboard, stops the grid and releases the wallpaper stage. */
    private void cleanup(boolean cancelled) {
        if (!active) return;
        active = false;
        hideKeyboard();
        if (grid != null) grid.clear();
        host.wallpaper().stageOff();
        if (cancelled && overlay != null) {
            final View closed = overlay;
            overlays.post(() -> {
                if (active || fallbackFocus == null) return;
                View focused = activity.getCurrentFocus();
                if (focused == null || !focused.isAttachedToWindow() || inside(focused, closed))
                    fallbackFocus.run();
            });
        }
        detach();
    }

    /** Drops references to views closed or replaced by another overlay, without writing to them. */
    private void detach() {
        active = false;
        overlay = null;
        field = null;
        status = null;
        grid = null;
        source = null;
        selection = null;
    }

    private static boolean inside(View view, View ancestor) {
        if (view == null || ancestor == null) return false;
        for (ViewParent p = view.getParent(); p != null; p = p.getParent())
            if (p == ancestor) return true;
        return false;
    }

    private final AppGrid.Host gridHost =
            new AppGrid.Host() {
                // The full-screen overlay is always dark, whatever the wallpaper behind it.
                public boolean light() {
                    return false;
                }

                public Wallpaper wallpaper() {
                    return host.wallpaper();
                }

                public void launch(App app, View origin) {
                    SearchPanel.this.launch(app, origin);
                }

                public void menu(GridItem item, Runnable move, String place, String folderId) {
                    if (!active) return;
                    cleanup(false);
                    host.menu(item, move, place, folderId);
                }
            };

    private final AppGrid.Page page =
            new AppGrid.Page() {
                public void selected(GridItem item) {}

                public void blurred() {}

                public boolean below(int column, float x) {
                    return false;
                }

                public void above(float x) {
                    if (!active) return;
                    focusField();
                    showKeyboard();
                }

                public void openFolder(Folders.Folder folder) {}
            };
}
