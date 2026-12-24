package dev.madusha.shangos;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewParent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * The unified search overlay: one field over grouped results (Apps, Programmes, Settings and
 * actions) built by the pure {@link SearchIndex} and drawn by the recycling {@link SearchResults}.
 * Installed apps keep {@link AppSearch}'s ordering and custom labels; Watch Next programmes are
 * read off the main thread; Settings rows come from {@link SettingsRows} and quick actions from
 * {@link QuickActions}, each carrying the id the panel acts on.
 *
 * <p>Down from the field enters the results, Up from the top result row returns to the field,
 * OK/Enter with a sole result opens it, OK on a row launches the app, opens the programme intent
 * through the host's central launch guard, or opens the Settings screen/action, and Menu opens an
 * app's menu where applicable. Back closes without acting and returns focus to the opener. Kids
 * cannot open search, and the app list is filtered for the current profile like every other
 * surface. Typed only: no voice input or microphone permission.
 */
final class SearchPanel {
    /** What the overlay needs from the launcher around it. */
    interface Host {
        Wallpaper wallpaper();

        void launch(App app, View origin);

        void menu(GridItem item, Runnable move, String place, String folderId);

        /** The central launch guard for programme intents (Kids allowlist, per-app PIN). */
        void launchIntent(Intent intent, String pkgHint);

        /** Opens the Settings page with {@code rowId} in focus. */
        void openSetting(String rowId);

        void openQuickPanel();

        boolean switchProfileAvailable();

        void switchProfile();
    }

    /** The entry pill's width and height for the Apps tab, in design units. */
    static final float ENTRY_W = 112, ENTRY_H = 32;

    private static final String ACTION_QUICK_PANEL = "quick_panel";
    private static final String ACTION_SWITCH_PROFILE = "switch_profile";

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Performance performance;
    private final Feedback feedback;
    private final Host host;
    private final Overlays overlays;
    private final Runnable fallbackFocus;

    private boolean active;
    private FrameLayout overlay;
    private EditText field;
    private TextView status, empty;
    private SearchResults results;
    private ArrayList<SearchIndex.Group> groups = new ArrayList<>();
    private ArrayList<SearchIndex.Programme> programmes = new ArrayList<>();
    private Map<String, String> customLabels = new HashMap<>();
    private String lastQuery = "";
    private boolean programmesLoading;
    private int programmeRequest;

    SearchPanel(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Performance performance,
            Feedback feedback,
            Host host,
            Overlays overlays,
            Runnable fallbackFocus) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.performance = performance;
        this.feedback = feedback;
        this.host = host;
        this.overlays = overlays;
        this.fallbackFocus = fallbackFocus;
    }

    /**
     * A focusable Search pill for the Apps tab and the all apps panel header: glass at rest, the
     * white focused block on focus, with content description "Search".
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
        groups = new ArrayList<>();
        programmes = new ArrayList<>();
        programmesLoading = false;
        lastQuery = "";
        FrameLayout o = overlays.open(Theme.fullPanel(ui.oled()));
        overlays.announce(ui.string(R.string.search_title));
        overlay = o;
        overlays.onCancel(() -> cleanup(true));

        TextView title =
                ui.text(R.string.search_title, Metrics.DISPLAY, Theme.WHITE, "sans-serif-medium");
        title.setLetterSpacing(-.02f);
        o.addView(title, ui.pos(300, 44, 48, 22));
        status = ui.line("", Metrics.CAPTION, Theme.textWhite(0x99), "sans-serif");
        status.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        o.addView(status, ui.pos(360, 24, 960 - 48 - 360, 32));

        field = new EditText(activity);
        field.setSingleLine(true);
        field.setHint(R.string.search_title);
        field.setHintTextColor(Theme.textWhite(0x66));
        field.setTextColor(Theme.WHITE);
        field.setContentDescription(ui.string(R.string.search_title));
        ui.textSize(field, Metrics.HEADING);
        field.setPadding(ui.px(20), 0, ui.px(20), 0);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(SearchIndex.MAX_QUERY)});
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

        empty = ui.text("", 16, Theme.textWhite(0x99), "sans-serif");
        empty.setVisibility(View.GONE);
        o.addView(empty, ui.pos(864, 28, 48, 160));

        results =
                new SearchResults(
                        activity,
                        ui,
                        repo,
                        feedback,
                        resultsHost,
                        o,
                        48,
                        144,
                        864,
                        Metrics.SCREEN_H - 144 - Metrics.SAFE);
        wireField();
        rebuild();
        loadProgrammes();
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
        if (field == null || results == null) return;
        programmes = keptProgrammes();
        rebuild();
        loadProgrammes();
    }

    /** The held programmes that are still visible and still owned by an installed app. */
    private ArrayList<SearchIndex.Programme> keptProgrammes() {
        ArrayList<SearchIndex.Programme> out = new ArrayList<>();
        Profiles.Profile profile = prefs.currentProfile();
        for (SearchIndex.Programme p : programmes) {
            if (p.pkg == null) continue;
            if (!ProfileRules.packageVisible(profile, p.pkg, prefs.kidAllowed())) continue;
            if (repo.app(p.pkg) == null) continue;
            out.add(p);
        }
        return out;
    }

    void pause() {
        // The results hold no motion of their own; nothing keeps running behind another app.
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

    private String query() {
        return field == null || field.getText() == null ? "" : field.getText().toString();
    }

    // ---- results ----

    /** Re-reads apps, Settings and actions for the query and shows the grouped hits. */
    private void rebuild() {
        if (results == null || field == null) return;
        String focused = results.focusedKey();
        customLabels = AppNames.parse(prefs.appNames());
        // An empty field lists what is installed (apps and Continue watching), as before; the
        // launcher's own Settings rows and actions join once the user types, so the empty state
        // still means "nothing to search yet" and stays calm.
        boolean typed = !SearchIndex.query(query()).isEmpty();
        ArrayList<SearchIndex.Setting> settings = new ArrayList<>();
        ArrayList<SearchIndex.Action> actions = new ArrayList<>();
        if (typed) {
            SettingsRows.Context context =
                    new SettingsRows.Context(
                            prefs.appsBelow(),
                            performance.tier().animates(),
                            Flavor.DEBUG,
                            HomeStyle.content(prefs.homeStyle()));
            for (SettingsRows.Spec spec : SettingsRows.all()) {
                if (!spec.visible(context)) continue;
                settings.add(
                        new SearchIndex.Setting(
                                spec.id,
                                ui.stringName(spec.titleKey),
                                ui.stringName(spec.section.titleKey)));
            }
            actions.add(
                    new SearchIndex.Action(
                            ACTION_QUICK_PANEL,
                            ui.stringName(QuickActions.TITLE),
                            ui.stringName(QuickActions.SUBTITLE)));
            if (host.switchProfileAvailable())
                actions.add(
                        new SearchIndex.Action(
                                ACTION_SWITCH_PROFILE,
                                ui.stringName("quick_switch_profile_label"),
                                ui.stringName(QuickActions.SWITCH_PROFILE_DETAIL)));
        }
        groups =
                SearchIndex.search(
                        visibleApps(), this::customLabel, programmes, settings, actions, query());
        boolean queryChanged = !query().equals(lastQuery);
        lastQuery = query();
        results.update(groups);
        if (queryChanged) results.scrollToTop();
        updateStatus();
        if (focused != null && !results.focusKey(focused) && field != null) field.requestFocus();
    }

    /** Every installed app the current profile may see, hidden ones included for adults. */
    private ArrayList<App> visibleApps() {
        ArrayList<App> out = new ArrayList<>();
        Profiles.Profile profile = prefs.currentProfile();
        for (App app : repo.apps()) {
            if (app == null) continue;
            if (!KidPolicy.isAdult(profile)
                    && !KidPolicy.canLaunch(profile, app.pkg, prefs.kidAllowed())) continue;
            out.add(app);
        }
        return out;
    }

    private String customLabel(App app) {
        String label = app.pkg == null ? null : customLabels.get(app.pkg);
        if (label == null) label = app.label;
        return label == null ? "" : label;
    }

    /** Reads Watch Next off the main thread; the results update when it arrives. */
    private void loadProgrammes() {
        final int token = ++programmeRequest;
        final Context context = activity.getApplicationContext();
        programmesLoading = true;
        WidgetBoard.IO.execute(() -> {
            final ArrayList<WatchNext.Program> read = WatchNext.query(context);
            overlays.post(() -> {
                if (token != programmeRequest || !active || field == null || results == null)
                    return;
                programmesLoading = false;
                programmes = programmes(read);
                rebuild();
            });
        });
    }

    private ArrayList<SearchIndex.Programme> programmes(ArrayList<WatchNext.Program> read) {
        ArrayList<SearchIndex.Programme> out = new ArrayList<>();
        if (read == null) return out;
        Profiles.Profile profile = prefs.currentProfile();
        for (WatchNext.Program p : read) {
            if (p == null || p.pkg == null) continue;
            if (!ProfileRules.packageVisible(profile, p.pkg, prefs.kidAllowed())) continue;
            App app = repo.app(p.pkg);
            if (app == null) continue;
            out.add(
                    new SearchIndex.Programme(
                            String.valueOf(p.id),
                            p.pkg,
                            AppOrder.label(prefs, app),
                            p.title,
                            p.episodeTitle,
                            p.intentUri));
        }
        return out;
    }

    private void updateStatus() {
        if (status == null || empty == null) return;
        int count = SearchIndex.count(groups);
        String text = SearchState.status(ui, repo.loaded(), query(), count);
        status.setText(text);
        status.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        boolean loaded = repo.loaded();
        String message =
                loaded && !programmesLoading && count == 0
                        ? SearchState.emptyMessage(ui, query())
                        : "";
        empty.setText(message);
        empty.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
    }

    // ---- keys ----

    private void wireField() {
        field.addTextChangedListener(
                new TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int a, int b, int c) {}

                    public void onTextChanged(CharSequence s, int a, int b, int c) {}

                    public void afterTextChanged(Editable s) {
                        if (!active || field == null || results == null) return;
                        rebuild();
                        if (!field.hasFocus() && SearchIndex.count(groups) == 0)
                            field.requestFocus();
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
        if (field == null || results == null) return;
        if (SearchIndex.count(groups) == 0) {
            field.requestFocus();
            return;
        }
        hideKeyboard();
        if (!results.focusFirst()) field.requestFocus();
    }

    private void submit() {
        if (!active || field == null) return;
        int action = SearchState.enterAction(SearchIndex.count(groups));
        if (action == SearchState.ENTER_LAUNCH) {
            SearchIndex.Hit first = SearchIndex.first(groups);
            if (first != null) open(first, null);
        } else if (action == SearchState.ENTER_FOCUS_FIRST) {
            moveToResults();
        } else {
            // OK with no results keeps the field focused and brings the keyboard back, so the
            // user can fix the query instead of being left on a dead field.
            field.requestFocus();
            showKeyboard();
        }
    }

    // ---- opening a result ----

    private void open(SearchIndex.Hit hit, View origin) {
        if (!active || hit == null) return;
        switch (hit.kind) {
            case SearchIndex.KIND_APP:
                if (hit.app == null) return;
                cleanup(false);
                overlays.close(false);
                host.launch(hit.app, origin);
                return;
            case SearchIndex.KIND_PROGRAMME:
                openProgramme(hit);
                return;
            case SearchIndex.KIND_SETTING:
                openSetting(hit.rowId);
                return;
            case SearchIndex.KIND_ACTION:
                runAction(hit.actionId);
                return;
            default:
        }
    }

    private void openProgramme(SearchIndex.Hit hit) {
        Intent intent = null;
        if (hit.intentUri != null) {
            try {
                intent = Intent.parseUri(hit.intentUri, Intent.URI_INTENT_SCHEME);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            } catch (Exception ignored) {
                intent = null; // the app's own link is unreadable: fall back to the app
            }
        }
        if (intent != null) {
            cleanup(false);
            overlays.close(false);
            host.launchIntent(intent, hit.pkg);
            return;
        }
        App app = hit.pkg == null ? null : repo.app(hit.pkg);
        if (app != null) {
            cleanup(false);
            overlays.close(false);
            host.launch(app, null);
        } else {
            Toast.makeText(
                            activity,
                            ui.string(R.string.content_toast_not_installed),
                            Toast.LENGTH_SHORT)
                    .show();
        }
    }

    private void openSetting(String rowId) {
        if (rowId == null) return;
        cleanup(false);
        overlays.close(false);
        host.openSetting(rowId);
    }

    private void runAction(String actionId) {
        if (ACTION_QUICK_PANEL.equals(actionId)) {
            cleanup(false);
            overlays.close(false);
            host.openQuickPanel();
        } else if (ACTION_SWITCH_PROFILE.equals(actionId)) {
            if (!host.switchProfileAvailable()) return;
            cleanup(false);
            overlays.close(false);
            host.switchProfile();
        }
    }

    /** Menu on an app result: the existing app menu replaces the overlay, like the folder panel. */
    private void menu(SearchIndex.Hit hit) {
        if (hit == null || hit.app == null) return;
        cleanup(false);
        overlays.close(false);
        host.menu(GridItem.app(hit.app, hit.label), null, GridSource.APPS, null);
    }

    // ---- closing ----

    /** Hides the keyboard, releases the results and the wallpaper stage. */
    private void cleanup(boolean cancelled) {
        if (!active) return;
        active = false;
        hideKeyboard();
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
        empty = null;
        results = null;
        lastQuery = "";
        programmesLoading = false;
    }

    private static boolean inside(View view, View ancestor) {
        if (view == null || ancestor == null) return false;
        for (ViewParent p = view.getParent(); p != null; p = p.getParent())
            if (p == ancestor) return true;
        return false;
    }

    private final SearchResults.Host resultsHost =
            new SearchResults.Host() {
                public void open(SearchIndex.Hit hit, View origin) {
                    SearchPanel.this.open(hit, origin);
                }

                public void menu(SearchIndex.Hit hit) {
                    SearchPanel.this.menu(hit);
                }

                public void above() {
                    if (!active) return;
                    focusField();
                    showKeyboard();
                }
            };
}
