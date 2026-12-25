package dev.madusha.shangos;

import android.app.Activity;
import android.os.SystemClock;
import android.widget.FrameLayout;

/**
 * What happens when the launcher comes to the front, goes behind an app, receives a key or is told
 * to give memory back: starting and stopping the clock, hero, calm mode and wallpaper, returning to
 * the tile an app was opened from, and the rule that ignores a Back press that was meant for a
 * system page. Also the clock the wallpaper and calm mode read ("how long since a key press?").
 *
 * <p>Like {@link Navigator} it is built first (hosts ask it whether the launcher is in front) and
 * given its parts once by {@link #wire}.
 */
final class Lifecycle {
    /**
     * How long after returning from another screen a Back press is ignored while a dialog is open.
     */
    private static final long BACK_GUARD_MS = 1000;

    /** How many apps get their pictures read before the first frame: Home's first row and a bit. */
    static final int PREFETCH = 6;

    private final Activity activity;
    private final FrameLayout root, content;
    private final Prefs prefs;
    private final NowPlayingSession session;
    private boolean started, fullyDrawn, pausedWithOverlay;
    private long backGuardUntil;
    private long lastInteraction = SystemClock.uptimeMillis();

    private Navigator navigator;
    private AppRepo repo;
    private Pages pages;
    private Chrome chrome;
    private Hero hero;
    private Calm calm;
    private Wallpaper wallpaper;
    private Overlays overlays;
    private PrivacyScreen privacy;
    private SetupGuide setup;
    private DaylightSync daylightSync;
    private WhatsNew whatsNew;
    private Net.Recorder receipt;
    private KidLock kidLock;

    Lifecycle(
            Activity activity,
            FrameLayout root,
            FrameLayout content,
            Prefs prefs,
            NowPlayingSession session) {
        this.activity = activity;
        this.root = root;
        this.content = content;
        this.prefs = prefs;
        this.session = session;
    }

    void wire(
            Navigator navigator,
            AppRepo repo,
            Pages pages,
            Chrome chrome,
            Hero hero,
            Calm calm,
            Wallpaper wallpaper,
            Overlays overlays,
            PrivacyScreen privacy,
            SetupGuide setup,
            DaylightSync daylightSync,
            WhatsNew whatsNew,
            KidLock kidLock) {
        this.navigator = navigator;
        this.repo = repo;
        this.pages = pages;
        this.chrome = chrome;
        this.hero = hero;
        this.calm = calm;
        this.wallpaper = wallpaper;
        this.overlays = overlays;
        this.privacy = privacy;
        this.setup = setup;
        this.daylightSync = daylightSync;
        this.whatsNew = whatsNew;
        this.kidLock = kidLock;
        receipt = prefs::recordNetReceipt;
        Net.setRecorder(receipt);
    }

    /** True from onResume to onPause: no other app is in front. */
    boolean started() {
        return started;
    }

    long sinceInteractionMillis() {
        return SystemClock.uptimeMillis() - lastInteraction;
    }

    /** A dialog's Back is ignored for a second after returning from a system page. */
    boolean backGuardActive() {
        return SystemClock.uptimeMillis() < backGuardUntil;
    }

    /** The list of apps was read: clean stale Home settings, then rebuild the page around it. */
    void appsLoaded() {
        if (activity.isDestroyed()) return;
        IconPackLoader.verify(activity);
        if (repo.authoritative()) {
            HomeData.cleanup(prefs, repo);
            TileArtStore.prune(activity, HomeData.installed(repo));
        } else if (repo.loaded()) {
            TileArtStore.warm(activity, HomeData.installed(repo));
        }
        repo.prefetch(pages.visibleApps(false), PREFETCH);
        navigator.showPage(navigator.page(), true);
        pages.refreshSearch();
        afterFirstLoad();
    }

    /**
     * The first list of apps is on screen: tell the system (measurable with `am start -W` and
     * logcat), and run the guide once. With a saved list the tiles are on screen already, and a
     * refresh that finds nothing new rightly stays silent: so "ready" is also reported from
     * onCreate.
     */
    void afterFirstLoad() {
        if (fullyDrawn) return;
        fullyDrawn = true;
        root.post(
                () -> {
                    try {
                        activity.reportFullyDrawn();
                    } catch (RuntimeException ignored) {
                    }
                    // Asked for after a language change, even when the guide was finished before.
                    boolean reopen =
                            activity.getIntent().getBooleanExtra(SetupGuide.REOPEN, false);
                    activity.getIntent().removeExtra(SetupGuide.REOPEN);
                    boolean setupShowing =
                            navigator.page().equals("home")
                                    && (reopen || setup.shouldAutoShow())
                                    && KidPolicy.isAdult(prefs.currentProfile());
                    // After a language change the guide continues at its second step, Welcome.
                    if (setupShowing) setup.show(reopen ? 1 : setup.resumeStep());
                    String current = AboutScreen.version(activity);
                    if (current.isEmpty()) return;
                    boolean onHome = navigator.page().equals("home");
                    int action =
                            ReleaseNotes.autoAction(
                                    prefs.lastSeenVersion(),
                                    current,
                                    prefs.hasPriorState(),
                                    setupShowing,
                                    onHome,
                                    overlays.isOpen());
                    if (action == ReleaseNotes.AUTO_RECORD) {
                        // Truly fresh install: remember this version silently.
                        prefs.setLastSeenVersion(current);
                    } else if (action == ReleaseNotes.AUTO_SHOW) {
                        whatsNew.showAfterUpdate(
                                current,
                                null,
                                () ->
                                        navigator.page().equals("home")
                                                && !setup.shouldAutoShow()
                                                && !overlays.isOpen());
                    }
                });
    }

    void onResume() {
        started = true;
        session.start();
        chrome.startClock();
        hero.start();
        calm.start();
        PhotoStore.onChanged = () -> activity.runOnUiThread(() -> wallpaper.update());
        boolean returning = navigator.takeReturning();
        if (repo.loaded() && navigator.page().equals("home")) {
            if (returning) {
                // Back from an app: the tile it was opened from, and the hero says when.
                root.post(
                        () -> {
                            hero.hold(false);
                            pages.focusFirst();
                            pages.refreshHero();
                        });
            } else if (activity.getCurrentFocus() == null) {
                // First start: the greeting, with the first app focused quietly.
                hero.showGreeting();
                root.post(
                        () -> {
                            hero.hold(true);
                            pages.focusFirst();
                        });
            }
        }
        repo.setActive(true);
        repo.refreshIfNeeded();
        lastInteraction = SystemClock.uptimeMillis();
        wallpaper.restore();
        privacy.refresh();
        setup.refresh(); // a system settings page may have changed a permission
        if (pausedWithOverlay) {
            // Coming back from a system page that was opened from a dialog: a Back press meant for
            // that page (they need one or two) can arrive a moment late and would close this
            // dialog.
            backGuardUntil = SystemClock.uptimeMillis() + BACK_GUARD_MS;
            pausedWithOverlay = false;
        }
        root.post(overlays::restoreFocus);
        // A sunrise or sunset that passed while an app was open switches a moment after Home
        // returns, once that app has given back its GPU memory: switching at once could fail to
        // allocate (EGL_BAD_ALLOC) on this stick.
        daylightSync.checkSoon(900);
        wallpaper.syncAmbient();
        pages.resume();
        if (kidLock != null) kidLock.onResume();
    }

    void onPause() {
        if (kidLock != null) kidLock.onPause();
        pausedWithOverlay = overlays.isOpen();
        repo.setActive(false);
        pages.pause();
        session.stop();
        started = false;
        calm.stop();
        PhotoStore.onChanged = null;
        chrome.stopClock();
        hero.stop();
        daylightSync.stop();
        content.animate().cancel();
        content.setAlpha(1);
        wallpaper.pauseAmbient();
        wallpaper.rest();
    }

    /**
     * Any key press: the wallpaper's light stops at once so it cannot compete with the focus
     * animations, and glides again after a quiet moment. Can arrive before the parts are wired.
     */
    void onInteraction() {
        lastInteraction = SystemClock.uptimeMillis();
        if (wallpaper != null) wallpaper.onInteraction();
        if (calm != null) calm.poke();
    }

    void onTrimMemory(int level) {
        repo.trim(level);
        TileArtImage.trim(level);
        IconPackLoader.trim(level);
        // In the background the process may be killed: give back the wallpaper's pictures too.
        if (level >= AppRepo.TRIM_BACKGROUND && wallpaper != null) wallpaper.release();
    }

    /** A permission answer: the widgets, the hero and the guide read it again. */
    void onPermissionResult() {
        pages.refreshWidgets();
        hero.reloadWatchNext();
        privacy.refresh();
        setup.refresh();
    }

    /** The Activity is going away: drop observers before stopping the shared media reader. */
    void onDestroy() {
        Net.clearRecorder(receipt);
        receipt = null;
        if (chrome != null) chrome.clear();
        if (pages != null) pages.clear();
        session.stop();
    }
}
