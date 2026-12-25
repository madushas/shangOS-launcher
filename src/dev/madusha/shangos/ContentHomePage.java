package dev.madusha.shangos;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * The Content first Home: {@link ContentHero}, the mixed app/folder shelf and the card rows enabled
 * by {@link HomeRows#railRows(String)} (Continue watching and/or Recently opened, sharing one paged
 * slot; the app shelf stays in its 0.8.4 place). Down on the last row reaches All apps below Home.
 *
 * <p>Focus rule: the hero starts expanded; a featured Continue card is focused on launch (full
 * hero), else the app shelf. Moving Down from the app shelf into a rail or down a rail switches the
 * hero to its compact title band and lifts the rows by {@link ContentLayout#collapse(boolean)};
 * returning up to the app shelf or hero restores expanded. Left/Right in a rail keeps the state,
 * preserving the 0.8.4 launch and row browsing. Empty rails take no focus or heading.
 */
final class ContentHomePage implements HomePageView, AppGrid.Page, ContentRails.Host {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final Pages.Host host;
    private final Selection selection;
    private final Runnable openSearch;
    private final FolderPanel folderPanel;
    private final NowPlayingSession session;
    private final NowPlayingSession.Listener listener = this::onNowPlayingChanged;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** The newest programme of each app, from the last time the Continue row was read. */
    private final HashMap<String, ContentItem> programmes = new HashMap<>();

    private AppGrid grid;
    private AllApps stage;
    private ContentHero hero;
    private FrameLayout heroView;
    private TextView appsHeading;
    private ContentRails rails;
    private boolean below, heroExpanded = true;
    private boolean railFocused, autoFocusPending;
    private int stageLevel;

    private final Runnable progressTick =
            new Runnable() {
                public void run() {
                    if (session == null || !session.active() || !session.playing()) return;
                    syncProgress();
                    if (!needsTick()) return;
                    handler.postDelayed(this, 1000);
                }
            };

    ContentHomePage(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Feedback feedback,
            Pages.Host host,
            Overlays overlays,
            Selection selection,
            NowPlayingSession session,
            Runnable openSearch) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.host = host;
        this.selection = selection;
        this.session = session;
        this.openSearch = openSearch;
        folderPanel = new FolderPanel(activity, ui, prefs, repo, feedback, host, overlays);
    }

    // ---- building ----

    @Override
    public void build(FrameLayout content) {
        programmes.clear();
        below = prefs.appsBelow();
        heroExpanded = true;
        rails = null;
        FrameLayout page = content;
        if (below) {
            stage =
                    new AllApps(
                            activity,
                            ui,
                            prefs,
                            repo,
                            feedback,
                            host,
                            host.light(),
                            stageLevel,
                            openSearch);
            page = stage.attach(content);
        }
        hero = new ContentHero(activity, ui, prefs, repo, feedback, host.light(), session);
        heroView = hero.build();
        if (!ui.oled() && hero.backdrop() != null)
            page.addView(hero.backdrop(), ui.pos(960, 540, 0, 0));
        boolean heroShown = ContentLayout.fullHeroFits(below);
        heroExpanded = heroShown;
        hero.setExpanded(heroShown);
        page.addView(
                heroView,
                ui.pos(
                        ContentLayout.HERO_W,
                        ContentLayout.heroH(below, heroShown),
                        Metrics.INSET - 2,
                        ContentLayout.heroY(below, heroShown)));
        appsHeading =
                ContentHeading.make(ui, host.light(), ui.string(R.string.content_heading_your_apps));
        page.addView(
                appsHeading,
                ui.pos(
                        520,
                        ContentLayout.labelH(),
                        Metrics.INSET,
                        ContentLayout.appsLabelY(below, true)));
        wireHero();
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
                        new HomeGridSource(prefs, repo, ui),
                        this);
        grid.build(page);
        rails =
                new ContentRails(
                        activity,
                        ui,
                        prefs,
                        repo,
                        feedback,
                        host.light(),
                        session,
                        page,
                        prefs.homeRows(),
                        ContentLayout.cardsLabelY(below, true),
                        this);
        if (below) stage.finish(grid, selection.pkg());
        railFocused = false;
        autoFocusPending = rails.hasContinue();
        refreshHero();
        session.addListener(listener);
        onNowPlayingChanged();
        rails.loadAll();
    }

    private void wireHero() {
        hero.button().setOnKeyListener(this::heroKey);
        hero.button().setOnClickListener(v -> openCurrent());
        hero.previous().setOnKeyListener(this::heroKey);
        hero.next().setOnKeyListener(this::heroKey);
    }

    @Override
    public void clear() {
        handler.removeCallbacks(progressTick);
        session.removeListener(listener);
        rails = null;
        programmes.clear();
        hero = null;
        heroView = null;
        appsHeading = null;
        below = false;
        heroExpanded = true;
        railFocused = false;
        autoFocusPending = false;
        if (stage != null) {
            stageLevel = stage.level();
            stage.clear();
            stage = null;
        }
        host.wallpaper().stageOff();
        if (grid != null) {
            grid.clear();
            grid = null;
        }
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
        if (rails != null) {
            List<WatchRail> rows = rails.all();
            if (!rows.isEmpty()) {
                ArrayList<View> views = new ArrayList<>();
                for (WatchRail rail : rows) views.add(rail.view());
                Rise.play(ui, views, null);
            }
        }
        return true;
    }

    @Override
    public void entering(List<View> out) {
        if (grid != null) grid.entering(out);
        if (heroView != null) out.add(heroView);
        if (rails != null) for (WatchRail rail : rails.all()) out.add(rail.view());
    }

    // ---- focus and Back ----

    @Override
    public void focusFirst() {
        if (stage != null && stage.level() == 1) {
            stage.focus();
            return;
        }
        if (rails != null && rails.focusFeatured()) {
            autoFocusPending = false;
            setHeroExpanded(true);
            return;
        }
        if (grid != null) grid.focusSelected();
        setHeroExpanded(true);
    }

    @Override
    public void refreshHero() {
        countApps();
        App app = grid == null ? null : grid.selectedApp();
        if (app != null && !railFocused) showApp(app);
    }

    /** The row holds one line of favourites: say how many more there are. */
    private void countApps() {
        if (!(appsHeading instanceof TextView) || !repo.loaded()) return;
        int more = HomeData.shelf(prefs, repo).size() - ContentLayout.appColumns();
        ((TextView) appsHeading)
                .setText(
                        more > 0
                                ? ui.string(R.string.content_heading_more_apps, more)
                                : ui.string(R.string.content_heading_your_apps));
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
        if (rails != null) rails.loadAll();
        scheduleTick();
    }

    @Override
    public void pause() {
        handler.removeCallbacks(progressTick);
        if (grid != null) grid.pause();
        if (stage != null) stage.pause();
        folderPanel.pause();
    }

    @Override
    public void refreshWidgets() {
        session.refresh();
        if (rails != null) rails.loadAll();
    }

    // ---- now playing ----

    private void onNowPlayingChanged() {
        if (rails == null) return;
        rails.syncAllNowPlaying();
        WatchRail cont = rails.continueRail();
        ContentItem np = cont == null ? null : cont.nowPlayingItem();
        if (hero != null) {
            ContentItem current = hero.item();
            if (np != null
                    && railFocused
                    && (current == null || current.kind == ContentItem.NOW_PLAYING)) hero.show(np);
            else if (np == null && current != null && current.kind == ContentItem.NOW_PLAYING) {
                App app = grid == null ? null : grid.selectedApp();
                if (app != null) showApp(app);
            }
        }
        scheduleTick();
    }

    private boolean needsTick() {
        boolean heroNowPlaying =
                hero != null && hero.item() != null && hero.item().kind == ContentItem.NOW_PLAYING;
        boolean railNowPlaying = rails != null && rails.displayedHasNowPlaying();
        return ContentRows.needsProgressTick(heroNowPlaying, railNowPlaying);
    }

    private void syncProgress() {
        float progress = session.progress();
        if (rails != null) rails.updateProgress(progress);
        if (hero != null && hero.item() != null && hero.item().kind == ContentItem.NOW_PLAYING)
            hero.updateProgress(progress, session.positionText());
    }

    private void scheduleTick() {
        handler.removeCallbacks(progressTick);
        if (session.active() && session.has()) syncProgress();
        if (needsTick() && session.active() && session.has() && session.playing())
            handler.postDelayed(progressTick, 1000);
    }

    // ---- the hero ----

    private void showApp(App app) {
        WatchRail cont = rails == null ? null : rails.continueRail();
        ContentItem now = cont == null ? null : cont.nowPlayingItem();
        if (now != null && app.pkg.equals(now.pkg)) {
            hero.show(now);
            scheduleTick();
            return;
        }
        ContentItem programme = cont != null && cont.loadDone() ? programmes.get(app.pkg) : null;
        hero.show(
                programme != null
                        ? programme
                        : ContentItem.app(
                                ui,
                                app.pkg,
                                AppOrder.label(prefs, app),
                                Recency.describe(
                                        ui,
                                        System.currentTimeMillis(),
                                        Recency.lastOpened(prefs.recent(), app.pkg))));
        scheduleTick();
    }

    /** Switches the hero and lays the rows out with {@link ContentLayout} (idempotent). */
    private void setHeroExpanded(boolean expanded) {
        // The full hero is shown only when it fits above the rows; otherwise the title band is.
        boolean shown = expanded && ContentLayout.fullHeroFits(below);
        if (heroExpanded == shown) return;
        heroExpanded = shown;
        if (hero != null) hero.setExpanded(shown);
        if (heroView != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) heroView.getLayoutParams();
            lp.height = ui.px(ContentLayout.heroH(below, shown));
            lp.topMargin = ui.px(ContentLayout.heroY(below, shown));
            heroView.setLayoutParams(lp);
        }
        if (appsHeading != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) appsHeading.getLayoutParams();
            lp.topMargin = ui.px(ContentLayout.appsLabelY(below, expanded));
            appsHeading.setLayoutParams(lp);
        }
        if (grid != null) grid.placeWindow(ContentLayout.appsY(below, expanded));
        if (rails != null) rails.moveTo(ContentLayout.cardsLabelY(below, expanded));
    }

    /** Up leaves for the tab bar, Down for the apps, Left/Right move between hero controls. */
    private boolean heroKey(View v, int code, KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (code == KeyEvent.KEYCODE_DPAD_UP) {
            if (host.topBarHidden()) return false;
            host.pageTab().requestFocus();
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
            setHeroExpanded(true);
            if (grid != null) grid.focusSelected();
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            List<View> controls = hero.controls();
            int at = controls.indexOf(v);
            // The controls are placed in the reading direction: the keys swap in RTL.
            int step = Direction.logical(code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1, ui.rtl());
            int to = at + step;
            if (at >= 0 && to >= 0 && to < controls.size()) controls.get(to).requestFocus();
            return true;
        }
        return false;
    }

    private void openCurrent() {
        ContentItem item = hero == null ? null : hero.item();
        if (item == null) return;
        if (item.kind == ContentItem.NOW_PLAYING) {
            feedback.click();
            session.togglePlayPause();
            return;
        }
        if (item.kind == ContentItem.FOLDER) {
            openFolderById(item.folderId);
            return;
        }
        open(item, hero.button());
    }

    // ---- AppGrid.Page: focus moves in Home's row of items ----

    @Override
    public void selected(GridItem item) {
        railFocused = false;
        if (stage != null) stage.hint(true);
        if (hero == null) return;
        setHeroExpanded(true);
        if (item.isFolder()) showFolder(item.folder, item.members.size());
        else showApp(item.app);
    }

    @Override
    public void blurred() {
        if (stage != null) stage.hint(false);
    }

    @Override
    public void openFolder(Folders.Folder folder) {
        folderPanel.open(folder);
    }

    @Override
    public void openFolder(String folderId) {
        openFolderById(folderId);
    }

    private void openFolderById(String folderId) {
        if (folderId == null) return;
        Folders.Folder folder = Folders.find(Folders.parse(prefs.folders()), folderId);
        if (folder != null) folderPanel.open(folder);
    }

    private void showFolder(Folders.Folder folder, int count) {
        if (hero != null) hero.show(ContentItem.folder(ui, folder.id, folder.name, count));
        scheduleTick();
    }

    @Override
    public boolean below(int column, float x) {
        autoFocusPending = false;
        if (rails != null && rails.focusFromShelf(x)) {
            setHeroExpanded(false);
            return true;
        }
        return stage != null && stage.down(column);
    }

    @Override
    public void above(float x) {
        setHeroExpanded(true);
        if (hero != null) hero.button().requestFocus();
        else if (!host.topBarHidden()) host.pageTab().requestFocus();
    }

    // ---- ContentRails.Host: focus moves among and between the card rows ----

    @Override
    public void railFocused(WatchRail rail, ContentItem item, int index) {
        railFocused = true;
        autoFocusPending = false;
        if (stage != null) stage.hint(false);
        if (hero == null) return;
        hero.show(item);
        if (item.kind == ContentItem.NOW_PLAYING && session.active() && session.has()) {
            rail.updateNowPlayingProgress(session.progress());
            hero.updateProgress(session.progress(), session.positionText());
        }
        scheduleTick();
    }

    @Override
    public void railLoaded(WatchRail rail, List<ContentItem> items) {
        if (rail.isContinueRow()) {
            programmes.clear();
            for (ContentItem item : items)
                if (item.kind == ContentItem.PROGRAMME) programmes.putIfAbsent(item.pkg, item);
        }
        if (autoFocusPending) {
            if (rails != null && rails.focusFeatured()) {
                autoFocusPending = false;
                setHeroExpanded(true);
            } else if (rails == null || rails.continueLoaded()) {
                autoFocusPending = false;
            }
        }
        refreshHero(); // the app in focus may have something to resume now
        scheduleTick();
    }

    @Override
    public void railFocusLost(WatchRail rail) {
        railFocused = false;
        setHeroExpanded(true);
        if (grid != null) grid.focusSelected();
    }

    @Override
    public boolean railUp(float x) {
        if (grid == null) return false;
        AppTile tile = grid.nearestTile(x);
        if (tile == null || !tile.requestFocus()) return false;
        setHeroExpanded(true);
        scheduleTick();
        return true;
    }

    @Override
    public boolean railDown(int index) {
        return stage != null && stage.down(index);
    }

    @Override
    public void railPagedDown() {
        setHeroExpanded(false);
    }

    @Override
    public void railPagedUp(boolean expand) {
        setHeroExpanded(expand);
    }

    @Override
    public void railDisplayChanged() {
        scheduleTick();
    }

    @Override
    public void open(ContentItem item, View origin) {
        if (item.kind == ContentItem.FOLDER) {
            openFolderById(item.folderId);
            return;
        }
        if (item.kind == ContentItem.ALLOW) {
            askForListings();
            return;
        }
        if (item.kind == ContentItem.NOW_PLAYING) {
            App app = repo.app(item.pkg);
            if (app != null) host.launch(app, origin);
            return;
        }
        if (item.kind == ContentItem.PROGRAMME && item.intentUri != null) {
            try {
                Intent intent = Intent.parseUri(item.intentUri, Intent.URI_INTENT_SCHEME);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                feedback.click();
                host.launchIntent(intent, item.pkg);
                return;
            } catch (Exception ignored) {
                // The app's own link failed: fall back to opening the app.
            }
        }
        App app = repo.app(item.pkg);
        if (app != null) host.launch(app, origin);
        else
            Toast.makeText(
                            activity,
                            ui.string(R.string.content_toast_not_installed),
                            Toast.LENGTH_SHORT)
                    .show();
    }

    /** The system's permission dialog the first time, the app's settings page after a refusal. */
    private void askForListings() {
        if (!KidPolicy.isAdult(prefs.currentProfile())) return;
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
