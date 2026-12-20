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
final class ContentHomePage implements HomePageView, AppGrid.Page, WatchRail.Host {
    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Feedback feedback;
    private final Pages.Host host;
    private final Selection selection;
    private final FolderPanel folderPanel;
    private final NowPlayingSession session;
    private final NowPlayingSession.Listener listener = this::onNowPlayingChanged;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** The newest programme of each app, from the last time the Continue row was read. */
    private final HashMap<String, ContentItem> programmes = new HashMap<>();

    private final ArrayList<WatchRail> rails = new ArrayList<>();
    private AppGrid grid;
    private AllApps stage;
    private ContentHero hero;
    private FrameLayout heroView;
    private TextView appsHeading;
    private WatchRail activeRail, displayRail;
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
            NowPlayingSession session) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.feedback = feedback;
        this.host = host;
        this.selection = selection;
        this.session = session;
        folderPanel = new FolderPanel(activity, ui, prefs, repo, feedback, host, overlays);
    }

    // ---- building ----

    @Override
    public void build(FrameLayout content) {
        below = prefs.appsBelow();
        heroExpanded = true;
        rails.clear();
        activeRail = displayRail = null;
        FrameLayout page = content;
        if (below) {
            stage =
                    new AllApps(
                            activity, ui, prefs, repo, feedback, host, host.light(), stageLevel);
            page = stage.attach(content);
        }
        hero = new ContentHero(activity, ui, prefs, repo, feedback, host.light(), session);
        heroView = hero.build();
        page.addView(hero.backdrop(), ui.pos(960, 540, 0, 0));
        page.addView(
                heroView,
                ui.pos(
                        ContentLayout.HERO_W,
                        ContentLayout.heroH(true),
                        Metrics.INSET - 2,
                        ContentLayout.heroY(below, true)));
        appsHeading = ContentHeading.make(ui, host.light(), "Your apps");
        page.addView(
                appsHeading,
                ui.pos(
                        300,
                        ContentLayout.LABEL_H,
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
                        new HomeGridSource(prefs, repo),
                        this);
        grid.build(page);
        String rows = prefs.homeRows();
        boolean hasRecent = HomeRows.hasRecent(rows);
        for (String row : HomeRows.railRows(rows)) {
            boolean cont = HomeRows.CONTINUE.equals(row);
            WatchRail rail =
                    new WatchRail(
                            activity,
                            ui,
                            prefs,
                            repo,
                            feedback,
                            host.light(),
                            session,
                            row,
                            cont && !hasRecent,
                            this);
            rails.add(rail);
            View view = rail.view();
            view.setVisibility(View.GONE);
            page.addView(
                    view,
                    ui.pos(960, ContentLayout.railH(), 0, ContentLayout.cardsLabelY(below, true)));
        }
        if (below) stage.finish(grid, selection.pkg());
        railFocused = false;
        autoFocusPending = true;
        refreshHero();
        session.addListener(listener);
        onNowPlayingChanged();
        for (WatchRail rail : rails) rail.load();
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
        rails.clear();
        activeRail = displayRail = null;
        hero = null;
        heroView = null;
        appsHeading = null;
        below = false;
        heroExpanded = true;
        railFocused = false;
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
        ArrayList<View> views = new ArrayList<>();
        for (WatchRail rail : rails) views.add(rail.view());
        if (!views.isEmpty()) Rise.play(ui, views, null);
        return true;
    }

    @Override
    public void entering(List<View> out) {
        if (grid != null) grid.entering(out);
        if (heroView != null) out.add(heroView);
        for (WatchRail rail : rails) out.add(rail.view());
    }

    // ---- focus and Back ----
    @Override
    public void focusFirst() {
        if (stage != null && stage.level() == 1) {
            stage.focus();
            return;
        }
        WatchRail featured = featuredRail();
        if (featured != null) {
            showRail(featured, 0, false);
            if (featured.focus(0)) {
                activeRail = featured;
                autoFocusPending = false;
                setHeroExpanded(true);
                return;
            }
        }
        if (grid != null) grid.focusSelected();
        setHeroExpanded(true);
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
        for (WatchRail rail : rails) rail.load();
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
        for (WatchRail rail : rails) rail.load();
    }

    // ---- now playing ----
    private void onNowPlayingChanged() {
        if (rails.isEmpty()) return;
        for (WatchRail rail : rails) rail.syncNowPlaying();
        WatchRail cont = continueRail();
        ContentItem np = cont == null ? null : cont.nowPlayingItem();
        if (railFocused && hero != null) {
            ContentItem current = hero.item();
            if (np != null && (current == null || current.kind == ContentItem.NOW_PLAYING))
                hero.show(np);
        }
        scheduleTick();
    }

    private boolean needsTick() {
        if (hero != null && hero.item() != null && hero.item().kind == ContentItem.NOW_PLAYING)
            return true;
        for (WatchRail rail : rails) if (rail.count() > 0) return true;
        return false;
    }

    private void syncProgress() {
        float progress = session.progress();
        if (displayRail != null) displayRail.updateNowPlayingProgress(progress);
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
        WatchRail cont = continueRail();
        ContentItem now = cont == null ? null : cont.nowPlayingItem();
        if (now != null && app.pkg.equals(now.pkg)) {
            hero.show(now);
            return;
        }
        ContentItem programme = programmes.get(app.pkg);
        hero.show(
                programme != null
                        ? programme
                        : ContentItem.app(
                                app.pkg,
                                AppOrder.label(prefs, app),
                                Recency.describe(
                                        System.currentTimeMillis(),
                                        Recency.lastOpened(prefs.recent(), app.pkg))));
    }

    /** Switches the hero and lays the rows out with {@link ContentLayout} (idempotent). */
    private void setHeroExpanded(boolean expanded) {
        if (heroExpanded == expanded) return;
        heroExpanded = expanded;
        if (hero != null) hero.setExpanded(expanded);
        if (heroView != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) heroView.getLayoutParams();
            lp.height = ui.px(ContentLayout.heroH(expanded));
            lp.topMargin = ui.px(ContentLayout.heroY(below, expanded));
            heroView.setLayoutParams(lp);
        }
        if (appsHeading != null) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) appsHeading.getLayoutParams();
            lp.topMargin = ui.px(ContentLayout.appsLabelY(below, expanded));
            appsHeading.setLayoutParams(lp);
        }
        if (grid != null) grid.placeWindow(ContentLayout.appsY(below, expanded));
        for (WatchRail rail : rails) {
            View view = rail.view();
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) view.getLayoutParams();
            lp.topMargin = ui.px(ContentLayout.cardsLabelY(below, expanded));
            view.setLayoutParams(lp);
        }
    }

    /** Up leaves for the tab bar, Down for the apps, Left/Right move between hero controls. */
    private boolean heroKey(View v, int code, KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        if (code == KeyEvent.KEYCODE_DPAD_UP) {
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
            int to = at + (code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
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
        if (hero != null) hero.show(ContentItem.folder(folder.id, folder.name, count));
    }

    @Override
    public boolean below(int column, float x) {
        autoFocusPending = false;
        WatchRail target =
                activeRail != null && activeRail.count() > 0 ? activeRail : firstNonEmptyRail();
        if (target != null) {
            showRail(target, 1, true);
            activeRail = target;
            setHeroExpanded(false);
            if (target.focusNearest(x)) return true;
        }
        return stage != null && stage.down(column);
    }

    @Override
    public void above(float x) {
        setHeroExpanded(true);
        if (hero != null) hero.button().requestFocus();
        else host.pageTab().requestFocus();
    }

    // ---- WatchRail.Host: focus moves among and between the card rows ----
    @Override
    public void focused(WatchRail rail, ContentItem item, int index) {
        railFocused = true;
        autoFocusPending = false;
        activeRail = rail;
        if (displayRail != rail) showRail(rail, 0, false);
        if (stage != null) stage.hint(false);
        if (hero == null) return;
        hero.show(item);
        if (item.kind == ContentItem.NOW_PLAYING && session.active() && session.has()) {
            rail.updateNowPlayingProgress(session.progress());
            hero.updateProgress(session.progress(), session.positionText());
        }
    }

    @Override
    public boolean up(WatchRail rail, float x) {
        int at = rails.indexOf(rail);
        WatchRail previous = null;
        for (int i = at - 1; i >= 0; i--)
            if (rails.get(i).count() > 0) {
                previous = rails.get(i);
                break;
            }
        if (previous != null) {
            showRail(previous, -1, true);
            activeRail = previous;
            return previous.focusNearest(x);
        }
        if (grid != null) {
            AppTile tile = grid.nearestTile(x);
            if (tile != null) {
                setHeroExpanded(true);
                tile.requestFocus();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean down(WatchRail rail, int index) {
        int at = rails.indexOf(rail);
        WatchRail next = null;
        for (int i = at + 1; i < rails.size(); i++)
            if (rails.get(i).count() > 0) {
                next = rails.get(i);
                break;
            }
        if (next != null) {
            showRail(next, 1, true);
            activeRail = next;
            setHeroExpanded(false);
            return next.focus(index);
        }
        return stage != null && stage.down(index);
    }

    @Override
    public void loaded(WatchRail rail, List<ContentItem> items) {
        if (rail.isContinueRow()) {
            programmes.clear();
            for (ContentItem item : items)
                if (item.kind == ContentItem.PROGRAMME) programmes.putIfAbsent(item.pkg, item);
        }
        if (autoFocusPending) {
            WatchRail featured = featuredRail();
            if (featured != null) {
                showRail(featured, 0, false);
                if (featured.focus(0)) {
                    activeRail = featured;
                    autoFocusPending = false;
                    setHeroExpanded(true);
                }
            } else if (allRailsLoaded()) {
                autoFocusPending = false;
            }
        }
        updateRailDisplay(false, 0);
        refreshHero(); // the app in focus may have something to resume now
    }

    @Override
    public void focusLost(WatchRail rail) {
        if (activeRail == rail) activeRail = null;
        railFocused = false;
        updateRailDisplay(false, 0);
        setHeroExpanded(true);
        if (grid != null) grid.focusSelected();
    }

    private WatchRail continueRail() {
        for (WatchRail rail : rails) if (rail.isContinueRow()) return rail;
        return null;
    }

    private WatchRail featuredRail() {
        for (WatchRail rail : rails) {
            ContentItem first = rail.first();
            if (first != null && first.featured()) return rail;
        }
        return null;
    }

    private WatchRail firstNonEmptyRail() {
        for (WatchRail rail : rails) if (rail.count() > 0) return rail;
        return null;
    }

    private WatchRail firstEmptyStateRail() {
        for (WatchRail rail : rails) if (rail.showsEmpty()) return rail;
        return null;
    }

    private boolean allRailsLoaded() {
        for (WatchRail rail : rails) if (!rail.loadDone()) return false;
        return true;
    }

    /** Shows the active or first non-empty row; falls back to the Continue empty state. */
    private void updateRailDisplay(boolean animate, int direction) {
        if (activeRail != null && activeRail.count() == 0) activeRail = null;
        WatchRail target = activeRail != null ? activeRail : firstNonEmptyRail();
        if (target == null) target = firstEmptyStateRail();
        showRail(target, direction, animate);
    }

    /** Shows one rail window (fade/slide with motion, instant otherwise); null hides all. */
    private void showRail(WatchRail target, int direction, boolean animate) {
        if (target == displayRail) {
            if (target != null && target.view().getVisibility() != View.VISIBLE)
                target.view().setVisibility(View.VISIBLE);
            return;
        }
        WatchRail old = displayRail;
        displayRail = target;
        if (old != null) {
            View view = old.view();
            view.animate().cancel();
            view.setVisibility(View.GONE);
            view.setAlpha(1f);
            view.setTranslationY(0);
        }
        if (target == null) return;
        View view = target.view();
        view.animate().cancel();
        view.setVisibility(View.VISIBLE);
        if (session != null && session.active() && session.has())
            target.updateNowPlayingProgress(session.progress());
        if (animate && feedback.motion()) {
            view.setAlpha(0f);
            view.setTranslationY(ui.px(direction < 0 ? -12 : 12));
            view.animate()
                    .alpha(1f)
                    .translationY(0)
                    .setDuration(220)
                    .setInterpolator(Motion.EASE)
                    .start();
        } else {
            view.setAlpha(1f);
            view.setTranslationY(0);
        }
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
