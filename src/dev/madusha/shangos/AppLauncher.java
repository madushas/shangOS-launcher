package dev.madusha.shangos;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Opening an app, and the menus behind a tile's Menu key or long press: apps can be opened, moved,
 * put first, moved into a folder, renamed, hidden, inspected or uninstalled; folder tiles can be
 * opened, moved, put first, renamed or deleted. {@code opened}: an app was opened from here (Home
 * keeps it selected for the way back); {@code changedKey}: the saved order or visibility changed
 * (rebuild the page focusing that app package or {@code f:id} folder key); {@code order}: the saved
 * order of every app.
 */
final class AppLauncher {
    /** How many recently opened apps are remembered. */
    private static final int RECENT = 12;

    /** Request code for the system image picker opened by Change tile picture. */
    static final int REQUEST_TILE_ART = 7824;

    private final Activity activity;
    private final Ui ui;
    private final Prefs prefs;
    private final AppRepo repo;
    private final Overlays overlays;
    private final Feedback feedback;
    private final Consumer<App> opened;
    private final Consumer<String> changedKey;
    private final Consumer<String> openFolder;
    private final Supplier<ArrayList<String>> order;
    private final ProfileLink profiles;
    private String pendingTileArtPkg;

    AppLauncher(
            Activity activity,
            Ui ui,
            Prefs prefs,
            AppRepo repo,
            Overlays overlays,
            Feedback feedback,
            Consumer<App> opened,
            Consumer<String> changedKey,
            Consumer<String> openFolder,
            Supplier<ArrayList<String>> order,
            ProfileLink profiles) {
        this.activity = activity;
        this.ui = ui;
        this.prefs = prefs;
        this.repo = repo;
        this.overlays = overlays;
        this.feedback = feedback;
        this.opened = opened;
        this.changedKey = changedKey;
        this.openFolder = openFolder;
        this.order = order;
        this.profiles = profiles;
        TileArtStore.warm(activity, HomeData.installed(repo));
    }

    void launch(App app) {
        launch(app, null);
    }

    /**
     * Opens {@code app}. From a tile ({@code origin}) its window grows out of the card; from
     * anywhere else, or with motion off, it simply appears.
     */
    void launch(App app, View origin) {
        if (app == null || app.pkg == null) return;
        Profiles.Profile current = prefs.currentProfile();
        boolean hasPin = PinHash.isValid(prefs.pinHash(current.id));
        ProfileRules.Launch decision =
                ProfileRules.launch(
                        current, app.pkg, prefs.kidAllowed(), prefs.lockedApps(), hasPin);
        switch (decision) {
            case ALLOW:
                launchNow(app, origin);
                return;
            case PIN_REQUIRED:
                profiles.verify(
                        current.id,
                        "Open " + AppOrder.label(prefs, app),
                        () -> launchNow(app, origin),
                        null);
                return;
            case PIN_NOT_SET:
                overlays.notice(
                        "Set a PIN first",
                        "This app is locked. Set a PIN for "
                                + current.name
                                + " in Settings \u2192 Profile first.");
                return;
            case BLOCKED:
            default:
                overlays.notice("Not available in Kids mode", "Not available in Kids mode.");
        }
    }

    /** The single launch path after the Kids allowlist and adult per-app lock have passed. */
    private void launchNow(App app, View origin) {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        try {
            Intent intent =
                    activity.getPackageManager().getLeanbackLaunchIntentForPackage(app.pkg);
            if (intent == null)
                intent = activity.getPackageManager().getLaunchIntentForPackage(app.pkg);
            if (intent == null) throw new ActivityNotFoundException();
            feedback.click();
            activity.startActivity(
                    intent,
                    origin != null && feedback.motion()
                            ? Motion.growFrom(origin)
                            : Motion.instant(activity));
            prefs.setRecent(
                    AppList.remember(prefs.recent(), app.pkg, System.currentTimeMillis(), RECENT));
            opened.accept(app);
        } catch (RuntimeException error) {
            Toast.makeText(
                            activity,
                            "Could not open this app. It may be updating.",
                            Toast.LENGTH_SHORT)
                    .show();
            repo.markDirty();
            repo.refreshIfNeeded();
        }
    }

    /**
     * The central guard for deep links, programme intents and widget/system intents. Kids are
     * bounded by {@link KidPolicy#canLaunchUri} and the owning package; adult per-app locks verify
     * the current profile's PIN. {@code pkgHint} names the owning app when the intent itself
     * doesn't (for example a Watch Next programme). Null/system intents for an adult are unchanged.
     */
    void launchIntent(Intent intent, String pkgHint) {
        if (intent == null || activity.isDestroyed() || activity.isFinishing()) return;
        Profiles.Profile current = prefs.currentProfile();
        String hint = Profiles.validPkg(pkgHint) ? pkgHint : intent.getPackage();
        if (hint == null && intent.getComponent() != null)
            hint = intent.getComponent().getPackageName();
        String data = intent.getData() == null ? null : intent.getData().toString();
        boolean hasPin = PinHash.isValid(prefs.pinHash(current.id));
        ProfileRules.Launch decision =
                ProfileRules.launchUri(
                        current,
                        hint,
                        data,
                        prefs.kidAllowed(),
                        prefs.lockedApps(),
                        hasPin);
        switch (decision) {
            case ALLOW:
                startIntentNow(intent);
                return;
            case PIN_REQUIRED:
                String lockedPkg =
                        ProfileRules.pendingPinPackage(
                                current, hint, data, prefs.lockedApps());
                if (lockedPkg == null) lockedPkg = hint;
                App target = lockedPkg == null ? null : repo.app(lockedPkg);
                String label = target != null ? AppOrder.label(prefs, target) : lockedPkg;
                profiles.verify(
                        current.id,
                        "Open " + (label == null ? "app" : label),
                        () -> startIntentNow(intent),
                        null);
                return;
            case PIN_NOT_SET:
                overlays.notice(
                        "Set a PIN first",
                        "This app is locked. Set a PIN for "
                                + current.name
                                + " in Settings \u2192 Profile first.");
                return;
            case BLOCKED:
            default:
                overlays.notice("Not available in Kids mode", "Not available in Kids mode.");
        }
    }

    private void startIntentNow(Intent intent) {
        if (activity.isDestroyed() || activity.isFinishing()) return;
        try {
            activity.startActivity(intent, Motion.instant(activity));
        } catch (RuntimeException e) {
            Toast.makeText(activity, "This can't be opened on this TV.", Toast.LENGTH_SHORT)
                    .show();
        }
    }

    /** The menu of an app or folder tile ({@code place}: Home, Apps or a folder panel). */
    void menuItem(GridItem item, Runnable move, String place, String folderId) {
        if (!KidPolicy.canOpenMenu(prefs.currentProfile())) {
            overlays.notice(
                    "Not available in Kids mode",
                    "Apps are chosen by an adult in the adult profile.");
            return;
        }
        feedback.click();
        if (item.isFolder()) folderMenu(item.folder, move);
        else appMenu(item.app, item.label, move, place, folderId);
    }

    private void appMenu(App app, String label, Runnable move, String place, String folderId) {
        boolean inFolder = GridSource.FOLDER.equals(place) && folderId != null;
        boolean onHome = GridSource.HOME.equals(place);
        boolean hidden = prefs.hidden().contains(app.pkg);
        String title = label == null ? AppOrder.label(prefs, app) : label;
        LinkedHashMap<String, Runnable> choices = new LinkedHashMap<>();
        choices.put("Open", () -> launch(app));
        if (!inFolder) {
            if (move != null) choices.put("Move", move);
            choices.put(
                    "Move to first position",
                    () -> {
                        if (onHome) moveFirstHome(app.pkg);
                        else reorder(app, AppList.moveFirst(order.get(), prefs.hidden(), app.pkg));
                    });
        }
        if (!hidden) choices.put("Move to folder", () -> chooseFolder(app, place));
        if (inFolder) choices.put("Remove from folder", () -> removeFromFolder(app));
        choices.put("Rename app", () -> renameApp(app, place, folderId));
        choices.put("Change tile picture", () -> changeTilePicture(app));
        if (TileArtStore.has(activity, app.pkg))
            choices.put("Reset tile picture", () -> resetTilePicture(app));
        choices.put(
                hidden ? "Show on Home" : "Hide from Home",
                () -> toggleHide(app, place, folderId));
        choices.put(
                "App info",
                () ->
                        activity.startActivity(
                                new Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:" + app.pkg))));
        if (removable(app.pkg)) choices.put("Uninstall", () -> uninstall(app));
        ArrayList<Runnable> actions = new ArrayList<>(choices.values());
        overlays.menu(
                title,
                choices.keySet().toArray(new String[0]),
                -1,
                index -> actions.get(index).run());
    }

    private void folderMenu(Folders.Folder folder, Runnable move) {
        LinkedHashMap<String, Runnable> choices = new LinkedHashMap<>();
        choices.put("Open", () -> openFolder.accept(folder.id));
        if (move != null) choices.put("Move", move);
        choices.put("Move to first position", () -> moveFirstHome(GridItem.folderKey(folder.id)));
        choices.put("Rename folder", () -> renameFolder(folder));
        choices.put("Delete folder", () -> confirmDeleteFolder(folder));
        ArrayList<Runnable> actions = new ArrayList<>(choices.values());
        overlays.menu(
                folder.name,
                choices.keySet().toArray(new String[0]),
                -1,
                index -> actions.get(index).run());
    }

    // ---- folders ----

    private void chooseFolder(App app, String place) {
        final ArrayList<Folders.Folder> folders = Folders.parse(prefs.folders());
        ArrayList<String> options = new ArrayList<>();
        for (Folders.Folder folder : folders) options.add(folder.name);
        options.add("New folder\u2026");
        overlays.menu(
                "Move to folder",
                options.toArray(new String[0]),
                -1,
                choice -> {
                    if (choice >= 0 && choice < folders.size())
                        applyMoveToFolder(app, folders.get(choice).id, null, place);
                    else newFolderPrompt(app, place);
                });
    }

    private void newFolderPrompt(App app, String place) {
        if (HomeEdits.nextFolderId(Folders.parse(prefs.folders())) == null) {
            folderLimit();
            return;
        }
        String label = AppOrder.label(prefs, app);
        new TextPrompt(activity, ui, overlays)
                .show(
                        "New folder",
                        "Name a folder for " + label + ".",
                        "Folder name",
                        "",
                        Folders.MAX_NAME,
                        "Create",
                        text ->
                                Folders.cleanName(text) == null
                                        ? "Enter a folder name of 1 to 24 characters."
                                        : null,
                        text -> applyMoveToFolder(app, null, text, place));
    }

    private void folderLimit() {
        overlays.notice(
                "Folder limit",
                "You can have up to " + Folders.MAX_FOLDERS + " folders. Delete one to make room.");
    }

    private void applyMoveToFolder(App app, String targetFolderId, String newName, String place) {
        HomeEdits.Result result =
                HomeEdits.moveToFolder(
                        Folders.parse(prefs.folders()),
                        HomeData.reconcile(prefs, repo),
                        app.pkg,
                        targetFolderId,
                        newName,
                        GridSource.HOME.equals(place));
        if (result.folderFull) {
            folderLimit();
            return;
        }
        if (result.invalidName) {
            overlays.notice("Folder name", "Enter a folder name of 1 to 24 characters.");
            return;
        }
        prefs.setFolders(Folders.serialize(result.folders));
        prefs.setHomeLayout(HomeLayout.serialize(result.items));
        boolean home = GridSource.HOME.equals(place) || GridSource.FOLDER.equals(place);
        changedKey.accept(home && result.focusKey != null ? result.focusKey : app.pkg);
    }

    private void removeFromFolder(App app) {
        HomeEdits.Result result =
                HomeEdits.removeFromFolder(
                        Folders.parse(prefs.folders()),
                        HomeData.reconcile(prefs, repo),
                        app.pkg);
        prefs.setFolders(Folders.serialize(result.folders));
        prefs.setHomeLayout(HomeLayout.serialize(result.items));
        changedKey.accept(app.pkg);
    }

    private void renameFolder(Folders.Folder folder) {
        new TextPrompt(activity, ui, overlays)
                .show(
                        "Rename folder",
                        "Choose a short name for this folder.",
                        "Folder name",
                        folder.name,
                        Folders.MAX_NAME,
                        "Save",
                        text ->
                                Folders.cleanName(text) == null
                                        ? "Enter a folder name of 1 to 24 characters."
                                        : null,
                        text -> {
                            ArrayList<Folders.Folder> next =
                                    Folders.rename(Folders.parse(prefs.folders()), folder.id, text);
                            prefs.setFolders(Folders.serialize(next));
                            changedKey.accept(GridItem.folderKey(folder.id));
                        });
    }

    private void confirmDeleteFolder(Folders.Folder folder) {
        Folders.Folder current = Folders.find(Folders.parse(prefs.folders()), folder.id);
        int count = current == null ? 0 : HomeData.visibleMembers(current, prefs, repo).size();
        String question =
                "Delete folder? "
                        + (count == 1
                                ? "1 app returns to Home"
                                : count + " apps return to Home");
        overlays.menu(
                question,
                new String[] {"Delete", "Cancel"},
                -1,
                choice -> {
                    if (choice != 0) return;
                    HomeEdits.Result result =
                            HomeEdits.deleteFolder(
                                    Folders.parse(prefs.folders()),
                                    HomeData.reconcile(prefs, repo),
                                    folder.id,
                                    prefs.hidden(),
                                    HomeData.installed(repo));
                    prefs.setFolders(Folders.serialize(result.folders));
                    prefs.setHomeLayout(HomeLayout.serialize(result.items));
                    changedKey.accept(result.focusKey);
                });
    }

    // ---- app edits ----

    private void changeTilePicture(App app) {
        pendingTileArtPkg = app.pkg;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            activity.startActivityForResult(intent, REQUEST_TILE_ART);
        } catch (RuntimeException e) {
            pendingTileArtPkg = null;
            Toast.makeText(activity, "This TV can't open a file picker.", Toast.LENGTH_SHORT)
                    .show();
        }
    }

    private void resetTilePicture(App app) {
        TileArtStore.remove(activity, app.pkg);
        changedKey.accept(app.pkg);
    }

    /** Result of the system image picker opened by Change tile picture. */
    void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_TILE_ART) return;
        String pkg = pendingTileArtPkg;
        pendingTileArtPkg = null;
        if (resultCode != Activity.RESULT_OK
                || data == null
                || data.getData() == null
                || pkg == null) return;
        if (repo.app(pkg) == null) return;
        TileArtStore.importUri(
                activity,
                pkg,
                data.getData(),
                ok -> {
                    if (activity.isDestroyed() || activity.isFinishing()) return;
                    if (ok) {
                        changedKey.accept(pkg);
                    } else {
                        Toast.makeText(
                                        activity,
                                        "Could not use that picture. Choose an image up to 4 MB.",
                                        Toast.LENGTH_SHORT)
                                .show();
                    }
                });
    }

    private void renameApp(App app, String place, String folderId) {
        String current = AppNames.label(prefs.appNames(), app.pkg, app.label);
        new TextPrompt(activity, ui, overlays)
                .show(
                        "Rename app",
                        "Leave it empty to use the app's own name.",
                        "App name",
                        current,
                        AppNames.MAX_NAME,
                        "Save",
                        text -> {
                            String trimmed = text.trim();
                            if (trimmed.isEmpty()) return null;
                            if (trimmed.codePointCount(0, trimmed.length()) > AppNames.MAX_NAME)
                                return "Enter up to 40 characters.";
                            for (int i = 0; i < trimmed.length(); ) {
                                int cp = trimmed.codePointAt(i);
                                if (Character.isISOControl(cp))
                                    return "App names cannot contain control characters.";
                                i += Character.charCount(cp);
                            }
                            return null;
                        },
                        text -> {
                            prefs.setAppNames(AppNames.set(prefs.appNames(), app.pkg, text));
                            String focus = app.pkg;
                            if (GridSource.FOLDER.equals(place) && folderId != null) {
                                String still =
                                        Folders.folderOf(Folders.parse(prefs.folders()), app.pkg);
                                if (still != null) focus = GridItem.folderKey(still);
                            }
                            changedKey.accept(focus);
                        });
    }

    private void toggleHide(App app, String place, String folderId) {
        ArrayList<HomeItem> items = HomeData.reconcile(prefs, repo);
        ArrayList<Folders.Folder> folders = Folders.parse(prefs.folders());
        AppList.Edit edit = AppList.toggleHidden(order.get(), prefs.hidden(), app.pkg);
        prefs.setOrderAndHidden(edit.orderCsv(), edit.hidden);
        boolean hiding = edit.hidden.contains(app.pkg);
        HomeEdits.Result result =
                hiding
                        ? HomeEdits.hideApp(folders, items, app.pkg)
                        : HomeEdits.showApp(folders, items, app.pkg);
        prefs.setFolders(Folders.serialize(result.folders));
        prefs.setHomeLayout(HomeLayout.serialize(result.items));
        HomeData.reconcile(prefs, repo);
        String focus = app.pkg;
        if (hiding
                && GridSource.FOLDER.equals(place)
                && folderId != null
                && Folders.find(result.folders, folderId) != null)
            focus = GridItem.folderKey(folderId);
        changedKey.accept(focus);
    }

    private void moveFirstHome(String key) {
        ArrayList<HomeItem> items = HomeEdits.moveFirst(HomeData.reconcile(prefs, repo), key);
        prefs.setHomeLayout(HomeLayout.serialize(items));
        changedKey.accept(key);
    }

    private void reorder(App app, AppList.Edit edit) {
        prefs.setOrderAndHidden(edit.orderCsv(), edit.hidden);
        changedKey.accept(app.pkg);
    }

    /** Apps the user installed can be removed; the system's own cannot. */
    private boolean removable(String pkg) {
        try {
            ApplicationInfo info = activity.getPackageManager().getApplicationInfo(pkg, 0);
            return (info.flags & ApplicationInfo.FLAG_SYSTEM) == 0;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Asks Android to remove the app: its own dialog asks the user to confirm. */
    private void uninstall(App app) {
        try {
            activity.startActivity(
                    new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg)));
        } catch (RuntimeException e) {
            Toast.makeText(
                            activity,
                            "This TV can't start the uninstall. Try App info.",
                            Toast.LENGTH_SHORT)
                    .show();
        }
    }
}
