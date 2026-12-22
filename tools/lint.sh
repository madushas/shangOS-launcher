#!/bin/bash
# Repository checks that do not require a device or private developer tooling.
set -euo pipefail
cd "$(dirname "$0")/.."

command -v shellcheck >/dev/null || {
    echo "lint: shellcheck is required (install shellcheck)" >&2
    exit 1
}
command -v xmllint >/dev/null || {
    echo "lint: xmllint is required (install libxml2-utils)" >&2
    exit 1
}

# Every tracked shell script. Checked with shellcheck 0.9 (Ubuntu 24.04 apt) and 0.12.
SHELL_FILES=()
while IFS= read -r file; do SHELL_FILES+=("$file"); done < <(git ls-files '*.sh')
if [ "${#SHELL_FILES[@]}" -eq 0 ]; then SHELL_FILES=(build.sh shangos.sh test/run.sh docs/setup.sh tools/*.sh); fi
shellcheck -x "${SHELL_FILES[@]}"

# VERSION is the only version source; the manifest copy must agree (build.sh also asserts the packaged one).
. ./VERSION
if ! grep -qF "android:versionCode=\"$versionCode\"" AndroidManifest.xml ||
    ! grep -qF "android:versionName=\"$versionName\"" AndroidManifest.xml; then
    echo "lint: AndroidManifest.xml versionCode/versionName differ from VERSION ($versionName/$versionCode)" >&2
    exit 1
fi

# Size budget (docs/dev/REFACTOR.md). A ratchet: lower MAIN_MAX after every extraction, never raise it.
MAIN_MAX=399  # the composition root: under 400 (0.8.0); do not raise
OTHER_MAX=700 # any other class; Widget subclasses are exempt
SPLIT_MAX=499 # the classes AppPages was split into (0.8.0): under 500
SRC=src/dev/madusha/shangos
over=0
for f in "$SRC"/*.java; do
    n=$(wc -l <"$f")
    case "$(basename "$f")" in
        MainActivity.java) max=$MAIN_MAX ;;
        AppGrid.java | GridSpec.java | GrabController.java | HomePage.java | AppsPage.java | Pages.java | AllApps.java) max=$SPLIT_MAX ;;
        StringTable.java) continue ;; # generated from res/values/strings.xml by tools/strings-table.py
        *Widget.java) continue ;;
        *) max=$OTHER_MAX ;;
    esac
    if [ "$n" -gt "$max" ]; then
        echo "lint: $f has $n lines (budget $max)" >&2
        over=1
    fi
done
[ "$over" -eq 0 ] || exit 1

# Colours come from Theme (docs/dev/DESIGN.md): raw hex colours only in the palette, art and
# device-brand data classes.
bad_colours="$(grep -rnE '0x[0-9A-Fa-f]{6,8}' "$SRC"/*.java |
    grep -vE '/(Theme|Devices|Tint|Promo|Wallpaper|WallpaperArt)\.java:' |
    grep -vE '& (0x|Theme\.white\(0x00\))' || true)"
if [ -n "$bad_colours" ]; then
    echo "lint: raw colours outside Theme (add a token to Theme.java):" >&2
    echo "$bad_colours" >&2
    exit 1
fi

xmllint --noout AndroidManifest.xml res/values*/*.xml res/xml/*.xml
# The in-app What's new resource must match the changelog releases are cut from.
if ! cmp -s CHANGELOG.md res/raw/changelog; then
    echo "lint: res/raw/changelog differs from CHANGELOG.md (copy CHANGELOG.md to res/raw/changelog)" >&2
    exit 1
fi
git diff --check
echo "Lint checks passed."

# The wizard's TUI block must match tools/tui.sh.
python3 tools/inline-tui.py --check || exit 1
python3 tools/check-strings.py || exit 1
python3 tools/strings-table.py --check || exit 1
python3 tools/pseudo-strings.py --check || exit 1
python3 tools/check-translations.py || exit 1
python3 tools/check-ui-strings.py --strict || exit 1
./tools/verify-claims.sh || exit 1
python3 artwork/calm_wallpapers.py --check || exit 1
# Long-lived crash-handler lookups must not retain an Activity: Ui.words uses an application-safe
# configured Context, CrashGuard uses application storage, and MainActivity passes Ui.words(this).
if ! grep -qF 'appSafeContext(context)' "$SRC/Ui.java" ||
    ! grep -qF 'createConfigurationContext(context.getResources().getConfiguration())' "$SRC/Ui.java" ||
    ! grep -qF 'activity.getApplicationContext()' "$SRC/CrashGuard.java" ||
    ! grep -qF 'Prefs.of(app == null ? activity : app, words)' "$SRC/CrashGuard.java" ||
    ! grep -qF 'CrashGuard.begin(this, Ui.words(this))' "$SRC/MainActivity.java"; then
    echo "lint: crash-handler words/prefs must stay application-safe (no Activity leak)" >&2
    exit 1
fi
