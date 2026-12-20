package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;

/**
 * The Content first Home (Settings, Appearance, Home style): what you were watching fills the
 * screen ({@link ContentHero}), with your apps in one row under it and the Continue watching cards
 * under those ({@link WatchRail}). Focus on an app shows what it has to resume, or the app; focus
 * on a card shows that programme. With all apps below Home, Down on the cards slides to them, as on
 * the other style. The apps are the same {@link AppGrid} as everywhere else.
 */
final class ContentHomePage implements HomeLayout, AppGrid.Page, WatchRail.Host {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final Pages.Host host;
    private final Selection selection;

    /** The newest programme of each app, from the last time the cards were read. */
    private final HashMap<String, ContentItem> programmes = new HashMap<>();

    private AppGrid grid;
    private AllApps stage;
    private ContentHero hero;
    private WatchRail rail;
    private FrameLayout heroView;
    private boolean railFocused;
    private int stageLevel;

    ContentHomePage(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            Pages.Host host,
            Selection selection) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.host = host;
        this.selection = selection;
    }

    // ---- building ----

    @Override
    public void build(FrameLayout content) {
        boolean below = prefs.appsBelow();
        FrameLayout page = content;
        if (below) {
            stage =
                    new AllApps(
                            activity, ui, prefs, repo, feedback, host, host.light(), stageLevel);
            page = stage.attach(content);
        }
        hero = new ContentHero(activity, ui, prefs, feedback, host.light());
        heroView = hero.build();
        page.addView(hero.backdrop(), ui.pos(960, 540, 0, 0));
        page.addView(
                heroView,
                ui.pos(
                        ContentLayout.HERO_W,
                        ContentLayout.heroH(),
                        Metrics.INSET - 2,
                        ContentLayout.heroY(below)));
        TextView apps = AllApps.shelf(ui, host.light());
        apps.setText("Your apps");
        page.addView(
                apps,
                ui.pos(
                        300,
                        ContentLayout.LABEL_H,
                        Metrics.INSET + 4,
                        ContentLayout.appsLabelY(below)));
        hero.button().setOnKeyListener(this::heroKey);
        hero.button().setOnClickListener(v -> openCurrent());
        grid =
                new AppGrid(
                        activity,
                        ui,
                        prefs,
                        repo,
                        feedback,
                        host,
                        selection,
                        GridSpec.content(below),
                        this);
        grid.build(page);
        rail = new WatchRail(activity, ui, prefs, repo, feedback, host.light(), this);
        page.addView(
                rail.view(),
                ui.pos(
                        960,
                        ContentLayout.LABEL_H + ContentLayout.cardH() + 30,
                        0,
                        ContentLayout.cardsLabelY(below)));
        if (below) stage.finish(grid, selection.pkg);
        railFocused = false;
        refreshHero();
        rail.load();
    }

    @Override
    public void clear() {
        if (stage != null) {
            stageLevel = stage.level();
            stage.clear();
            stage = null;
        }
        host.wallpaper().stageOff();
        if (grid != null) grid.clear();
        if (hero != null) hero.clear();
        rail = null;
    }

    @Override
    public void park() {
        stageLevel = 0;
        if (stage != null) stage.park();
    }

    @Override
    public void resetWidgets() {}

    @Override
    public boolean rise() {
        if (grid == null || !grid.rise(heroView, null)) return false;
        Rise.play(ui, Collections.singletonList(rail.view()), null);
        return true;
    }

    @Override
    public void entering(List<View> out) {
        if (grid != null) grid.entering(out);
        if (heroView != null) out.add(heroView);
        if (rail != null) out.add(rail.view());
    }

    // ---- focus and Back ----

    @Override
    public void focusFirst() {
        if (stage != null && stage.level() == 1) {
            stage.focus();
            return;
        }
        if (grid != null) grid.focusSelected();
    }

    @Override
    public void refreshHero() {
        App app = grid == null ? null : grid.selectedApp();
        if (app != null && !railFocused) showApp(app);
    }

    @Override
    public View firstWidget() {
        return null;
    }

    @Override
    public boolean rewindWidgets() {
        return false;
    }

    @Override
    public boolean rewindGrid() {
        if (stage != null && stage.level() == 1) return stage.back();
        return grid != null && grid.rewind();
    }

    @Override
    public boolean grabActive() {
        return (grid != null && grid.grabActive()) || (stage != null && stage.grabActive());
    }

    @Override
    public boolean cancelGrab() {
        if (stage != null && stage.cancelGrab()) return true;
        return grid != null && grid.cancelGrab();
    }

    @Override
    public int level() {
        return stage != null ? stage.level() : 0;
    }

    @Override
    public int widgetPage() {
        return 0;
    }

    @Override
    public int gridScroll() {
        if (stage != null && stage.level() == 1) return stage.gridScroll();
        return grid != null ? grid.scrollY() : 0;
    }

    // ---- lifecycle ----

    @Override
    public void resume() {
        if (rail != null) rail.load();
    }

    @Override
    public void pause() {
        if (grid != null) grid.pause();
        if (stage != null) stage.pause();
    }

    @Override
    public void refreshWidgets() {
        if (rail != null) rail.load();
    }

    // ---- the hero ----

    private void showApp(App app) {
        ContentItem programme = programmes.get(app.pkg);
        hero.show(
                programme != null
                        ? programme
                        : ContentItem.app(
                                app.pkg,
                                app.label,
                                Recency.describe(
                                        System.currentTimeMillis(),
                                        Recency.lastOpened(prefs.recent(), app.pkg))));
    }

    /** Up leaves for the tab bar, Down for the apps; the button has nothing at its sides. */
    private boolean heroKey(View v, int code, KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
                host.pageTab().requestFocus();
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (grid != null) grid.focusSelected();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return true;
            default:
                return false;
        }
    }

    private void openCurrent() {
        ContentItem item = hero == null ? null : hero.item();
        if (item != null) open(item, hero.button());
    }

    // ---- AppGrid.Page: focus moves in Home's row of apps ----

    @Override
    public void selected(App app) {
        railFocused = false;
        if (stage != null) stage.hint(true);
        if (hero != null) showApp(app);
    }

    @Override
    public void blurred() {
        if (stage != null) stage.hint(false);
    }

    @Override
    public boolean below(int column) {
        if (rail != null && rail.count() > 0) return rail.focus(column);
        return stage != null && stage.down(column);
    }

    @Override
    public void above(float x) {
        if (hero != null) hero.button().requestFocus();
        else host.pageTab().requestFocus();
    }

    // ---- WatchRail.Host: focus moves among the cards ----

    @Override
    public void focused(ContentItem item, int index) {
        railFocused = true;
        if (stage != null) stage.hint(false);
        if (hero != null) hero.show(item);
    }

    @Override
    public View up(float x) {
        return grid == null ? null : grid.nearestTile(x);
    }

    @Override
    public boolean down(int index) {
        return stage != null && stage.down(index);
    }

    @Override
    public void loaded(List<ContentItem> items) {
        programmes.clear();
        for (ContentItem item : items)
            if (item.kind == ContentItem.PROGRAMME) programmes.putIfAbsent(item.pkg, item);
        refreshHero(); // the app in focus may have something to resume now
    }

    @Override
    public void open(ContentItem item, View origin) {
        if (item.kind == ContentItem.ALLOW) {
            askForListings();
            return;
        }
        if (item.kind == ContentItem.PROGRAMME && item.intentUri != null) {
            try {
                Intent intent = Intent.parseUri(item.intentUri, Intent.URI_INTENT_SCHEME);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                feedback.click();
                activity.startActivity(intent, Motion.instant(activity));
                return;
            } catch (Exception ignored) {
                // The app's own link failed: fall back to opening the app.
            }
        }
        App app = repo.app(item.pkg);
        if (app != null) host.launch(app, origin);
        else Toast.makeText(activity, "This app is not installed.", Toast.LENGTH_SHORT).show();
    }

    /** The system's permission dialog the first time, the app's settings page after a refusal. */
    private void askForListings() {
        feedback.click();
        if (activity.shouldShowRequestPermissionRationale(WatchNext.LISTINGS)
                || !prefs.askedListings()) {
            prefs.setAskedListings();
            activity.requestPermissions(new String[] {WatchNext.LISTINGS}, 7);
        } else
            activity.startActivity(
                    new Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:" + activity.getPackageName())));
    }
}
