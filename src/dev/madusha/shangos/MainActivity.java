package dev.madusha.shangos;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.window.OnBackInvokedDispatcher;

import java.io.File;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.*;
import java.util.concurrent.*;

/**
 * An offline, remote-first home screen. No network, analytics, or accessibility service. The
 * activity creates the parts and hands them to each other; what the launcher does lives in them:
 * {@link Navigator} (pages and Back), {@link Lifecycle} (front and behind), the pages, Settings,
 * the wallpaper. Each part asks for what it needs through its own narrow Host, answered by a
 * {@code *Link} class (docs/dev/ARCHITECTURE.md).
 */
public final class MainActivity extends Activity {
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private SonicFeedback sonic;
    private AppRepo repo;
    private DaylightSync daylightSync;
    private FrameLayout root, content;
    private Wallpaper wallpaper;
    private Pages pages;
    private SettingsScreen settings;
    private Navigator navigator;
    private Lifecycle lifecycle;
    private AppLauncher launcher;
    private BackupSettings backup;
    private boolean destroyed, uiBuilt, activityResumed;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLocale.wrap(base));
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (CrashGuard.begin(this, Ui.words(this))) { // crashed twice just now: the TV's own home takes over
            finish();
            return;
        }
        Prefs prefs = Prefs.of(this, Ui.words(this));
        // Build nothing that reads assets until interrupted-restore recovery is done off-main;
        // the callback runs on the main thread exactly once per process.
        BackupIo.recover(
                this,
                prefs,
                () -> {
                    if (destroyed || uiBuilt || isDestroyed() || isFinishing()) return;
                    startUi(prefs);
                });
    }

    private void startUi(Prefs prefs) {
        if (destroyed || uiBuilt) return;
        uiBuilt = true;
        Screen.preview = Flavor.DEBUG ? prefs.previewWidth() : 0;
        Metrics.apply(prefs.layoutSize());
        Metrics.applyTextSize(prefs.textSize());
        Theme.contrast(prefs.flag(Prefs.HIGH_CONTRAST, false));
        TileShape.apply(prefs.tileShape());
        TileArtStore.activate(
                prefs.activeProfile(), Profiles.legacyArtOwner(prefs.profiles(), prefs.activeProfile()));
        IconPackLoader.configure(this, prefs.iconPack());
        Ui ui =
                new Ui(
                        this,
                        Screen.stage(this),
                        new Frost(prefs::glassStrength),
                        LookPreset.from(prefs.look()));
        sonic = new SonicFeedback(this);
        Performance performance = new Performance(this, prefs);
        Feedback feedback = new Feedback(prefs, sonic, performance);
        root = new FrameLayout(this); content = new FrameLayout(this);
        // Navigator and Lifecycle come first because the hosts below point back at them; they get
        // their parts in createShell (see their class comments).
        navigator = new Navigator(prefs, ui, feedback, performance, root, content);
        NowPlayingSession session = new NowPlayingSession(this);
        lifecycle = new Lifecycle(this, root, content, prefs, session);
        Chrome chrome =
                new Chrome(this, ui, handler, navigator, prefs.appsBelow(), prefs, session);
        OverlayLink overlayLink = new OverlayLink(root, content, chrome, feedback, this, navigator);
        Overlays overlays = new Overlays(overlayLink, ui);
        daylightSync =
                new DaylightSync(
                        this,
                        new Daylight(this, prefs),
                        prefs,
                        handler,
                        new DaylightLink(lifecycle, overlays, navigator, feedback, content));
        WatchNext watchNext = new WatchNext(this, WidgetBoard.IO);
        Hero hero =
                new Hero(this, ui, prefs, handler, watchNext, feedback::motion, navigator::light);
        PowerMenu powerMenu = new PowerMenu(this, overlays);
        Calm calm =
                new Calm(
                        handler,
                        chrome,
                        () -> prefs.calm() && !navigator.page().equals("settings") && !overlays.isOpen(),
                        lifecycle::sinceInteractionMillis);
        HomeScreen homeScreen = new HomeScreen(this, overlays);
        CityPicker cityPicker = new CityPicker(this, ui, prefs, overlays, overlayLink);
        NameEditor nameEditor =
                new NameEditor(this, ui, prefs, overlays, overlayLink, navigator::reload);
        WallpaperPicker wallpaperPicker =
                new WallpaperPicker(
                        this,
                        ui,
                        prefs,
                        overlays,
                        overlayLink,
                        new PickerLink(content, chrome, navigator, this));
        PrivacyScreen privacy =
                new PrivacyScreen(
                        this, ui, prefs, overlays, overlayLink, SettingsRows.PRIVACY);
        LicensesScreen licences =
                new LicensesScreen(this, ui, overlays, overlayLink, SettingsRows.ABOUT);
        WhatsNew whatsNew = new WhatsNew(this, ui, overlays, prefs, overlayLink);
        AboutScreen about =
                new AboutScreen(this, ui, overlays, overlayLink, privacy, licences, whatsNew);
        // The repository comes before the setup guide and the Settings rows: both look apps up in it.
        HashSet<String> stock = new HashSet<>(Arrays.asList(HomeScreen.STOCK_HOMES));
        stock.add(getPackageName());
        boolean lowRam = ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).isLowRamDevice();
        repo =
                new AppRepo(
                        this,
                        stock,
                        lowRam,
                        new File(getCacheDir(), "apps.cache"),
                        lifecycle::appsLoaded);
        ScreenSaverSettings screenSaver = new ScreenSaverSettings(this, overlays, privacy);
        navigator.bindQuickPanel(new QuickPanel(this, ui, overlays, screenSaver, navigator));
        KidLimitSettings kidLimits =
                new KidLimitSettings(
                        this, ui, prefs, overlays, () -> navigator.reload(SettingsRows.KIDS_LIMITS));
        ProfileLink profileLink =
                new ProfileLink(this, ui, prefs, overlays, repo, navigator, session, kidLimits);
        navigator.bindProfiles(profileLink);
        KidLock kidLock = new KidLock(this, ui, prefs, overlays, profileLink);
        navigator.bindKidLock(kidLock);
        backup = new BackupSettings(this, ui, prefs, overlays, repo);
        SetupGuide setup =
                new SetupGuide(
                        this,
                        ui,
                        prefs,
                        overlays,
                        privacy,
                        cityPicker,
                        new SetupChoices(
                                this, prefs, repo, overlays, screenSaver, root::post),
                        new SetupLink(this, root, prefs, performance, privacy, daylightSync, navigator));
        WeatherSettings weather =
                new WeatherSettings(this, prefs, overlays, cityPicker, navigator::reload);
        SettingsLink settingsLink =
                new SettingsLink(content, chrome, navigator, ui, prefs, performance);
        SettingsPages settingsPages =
                new SettingsPages(
                        this,
                        ui,
                        prefs,
                        overlays,
                        overlayLink,
                        settingsLink,
                        setup,
                        about,
                        privacy,
                        wallpaperPicker,
                        nameEditor,
                        homeScreen,
                        weather,
                        screenSaver,
                        backup,
                        new AppsSettings(
                                this,
                                prefs,
                                repo,
                                overlays,
                                () -> AppOrder.order(repo, prefs),
                                navigator::reload),
                        new DisplaySettings(this, prefs, overlays, navigator::reload),
                        profileLink,
                        kidLimits);
        settings = new SettingsScreen(this, ui, prefs, overlayLink, settingsLink, settingsPages);
        Screen.edgeToEdge(this);
        launcher =
                new AppLauncher(
                        this,
                        ui,
                        prefs,
                        repo,
                        overlays,
                        feedback,
                        navigator::opened,
                        navigator::changedKey,
                        navigator::openFolder,
                        () -> AppOrder.order(repo, prefs),
                        profileLink,
                        kidLock);
        pages =
                new Pages(
                        this,
                        ui,
                        prefs,
                        repo,
                        performance,
                        hero,
                        feedback,
                        overlays,
                        new PagesLink(navigator, lifecycle, chrome, launcher),
                        session);
        // The previous launch's apps are already known: warm their pictures before the first frame.
        if (repo.loaded()) repo.prefetch(pages.visibleApps(false), Lifecycle.PREFETCH);
        createShell(prefs, ui, feedback, performance, chrome, overlays, hero, powerMenu, calm);
        lifecycle.wire(
                navigator, repo, pages, chrome, hero, calm, wallpaper, overlays, privacy, setup,
                daylightSync, whatsNew, kidLock);
        navigator.showPage("home", false);
        String reopen = getIntent().getStringExtra("reopen_settings_row");
        getIntent().removeExtra("reopen_settings_row");
        if (reopen != null && SettingsRows.of(reopen) != null) navigator.reload(reopen);
        Screen.hideSystemBars(this);
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(
                            OnBackInvokedDispatcher.PRIORITY_DEFAULT, navigator::back);
        repo.start();
        repo.refreshIfNeeded();
        if (repo.loaded()) lifecycle.afterFirstLoad();
        if (activityResumed) lifecycle.onResume();
    }

    /** The wallpaper, the dimming shade, the page area and the tab bar, in that order. */
    private void createShell(
            Prefs prefs,
            Ui ui,
            Feedback feedback,
            Performance performance,
            Chrome chrome,
            Overlays overlays,
            Hero hero,
            PowerMenu powerMenu,
            Calm calm) {
        root.setClipChildren(false);
        root.setClipToPadding(false);
        wallpaper =
                new Wallpaper(
                        this,
                        new WallpaperLink(
                                this,
                                prefs,
                                feedback,
                                performance,
                                daylightSync,
                                lifecycle,
                                navigator),
                        loader,
                        ui);
        root.addView(wallpaper, new FrameLayout.LayoutParams(-1, -1));
        root.addView(chrome.shade(), new FrameLayout.LayoutParams(-1, -1));
        content.setClipChildren(false);
        navigator.wire(
                wallpaper,
                chrome,
                hero,
                pages,
                settings,
                overlays,
                daylightSync,
                repo,
                powerMenu,
                lifecycle);
        root.addView(content, ui.stageParams());
        chrome.addTo(root);
        chrome.paint();
        Screen.show(this, root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        activityResumed = true;
        if (lifecycle != null) lifecycle.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        activityResumed = false;
        if (lifecycle != null) lifecycle.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) Screen.hideSystemBars(this); // a system bar that was swiped in goes away again
        if (wallpaper != null) wallpaper.syncAmbient();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (lifecycle != null) lifecycle.onTrimMemory(level);
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        // onCreate returns early when the crash guard hands Home to the TV's own launcher; key
        // events still reach this Activity until it has finished, so nothing here may assume setup.
        if (lifecycle != null) lifecycle.onInteraction();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (backup != null) backup.onDestroy();
        if (lifecycle != null) lifecycle.onDestroy();
        if (repo != null) repo.stop();
        if (wallpaper != null) wallpaper.shutdown();
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        loader.shutdownNow();
        if (sonic != null) sonic.release();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (lifecycle == null) return; // stood aside (see onUserInteraction)
        if (Flavor.DEBUG) DebugHooks.apply(intent, root, daylightSync, lifecycle, pages, navigator);
        if (intent.hasCategory(Intent.CATEGORY_HOME)) navigator.homePressed(lifecycle.started());
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (lifecycle != null) lifecycle.onPermissionResult();
    }

    @Override
    public void dump(String prefix, FileDescriptor fd, PrintWriter writer, String[] args) {
        super.dump(prefix, fd, writer, args);
        if (wallpaper != null) wallpaper.dump(writer, prefix, navigator.page());
        if (daylightSync != null) daylightSync.dump(writer, prefix, navigator.light());
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (LauncherKeys.movieNightMenu(navigator, event)) return true;
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (LauncherKeys.onKeyDown(navigator, keyCode, event)) return true;
        return super.onKeyDown(keyCode, event);
    }

    /**
     * Android 13+ delivers Back to the callback registered in onCreate; Android 12 still calls this
     * method.
     */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (navigator == null) {
            finish();
            return;
        }
        navigator.back();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == WallpaperPicker.REQUEST_BROWSE_PHOTO
                && resultCode == RESULT_OK
                && data != null
                && data.getData() != null) {
            final Uri uri = data.getData();
            WidgetBoard.IO.execute(() -> PhotoStore.importFrom(getApplicationContext(), uri));
        }
        if (backup != null) backup.onActivityResult(requestCode, resultCode, data);
        if (launcher != null) launcher.onActivityResult(requestCode, resultCode, data);
    }
}
