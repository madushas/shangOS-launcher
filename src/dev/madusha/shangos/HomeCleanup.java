package dev.madusha.shangos;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/**
 * Pure cleanup when the installed app list changes: drops uninstalled packages from custom app
 * names, folder memberships (deleting folders that become empty) and saved Home layout, and keeps
 * the layout reconciled. Callers must only run this once a real package query produced a non-empty
 * app list; an empty installed collection is treated as non-authoritative and changes nothing.
 */
final class HomeCleanup {
    private HomeCleanup() {}

    static final class Result {
        final String appNames, folders, homeLayout;

        Result(String appNames, String folders, String homeLayout) {
            this.appNames = appNames;
            this.folders = folders;
            this.homeLayout = homeLayout;
        }
    }

    /**
     * {@code installed == null} or an empty/all-null collection leaves everything unchanged; a
     * non-empty installed collection removes stale data and reconciles the layout.
     */
    static Result clean(
            String appNames,
            String folders,
            String homeLayout,
            List<String> order,
            Set<String> hidden,
            Collection<String> installed) {
        if (installed == null) return new Result(appNames, folders, homeLayout);
        Set<String> installedSet = new HashSet<>();
        for (String pkg : installed) if (pkg != null) installedSet.add(pkg);
        if (installedSet.isEmpty()) return new Result(appNames, folders, homeLayout);

        LinkedHashMap<String, String> names = AppNames.parse(appNames);
        for (String pkg : new ArrayList<>(names.keySet()))
            if (!installedSet.contains(pkg)) names.remove(pkg);
        String cleanNames = AppNames.serialize(names);

        ArrayList<Folders.Folder> kept = new ArrayList<>();
        for (Folders.Folder folder : Folders.parse(folders)) {
            ArrayList<String> pkgs = new ArrayList<>();
            for (String pkg : folder.pkgs)
                if (installedSet.contains(pkg) && !pkgs.contains(pkg)) pkgs.add(pkg);
            if (!pkgs.isEmpty()) kept.add(folder.withPkgs(pkgs));
        }
        String cleanFolders = Folders.serialize(kept);

        ArrayList<HomeItem> items = HomeLayout.parse(homeLayout);
        ArrayList<HomeItem> clean = HomeLayout.reconcile(items, order, hidden, kept, installedSet);
        return new Result(cleanNames, cleanFolders, HomeLayout.serialize(clean));
    }
}
