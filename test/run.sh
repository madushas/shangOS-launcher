#!/bin/bash
# Unit tests for pure logic. Needs JDK 17 and JUnit 4 + Hamcrest jars (apt: junit4; or Maven Central).
set -euo pipefail
cd "$(dirname "$0")/.."
J="${JUNIT_JAR:-/usr/share/java/junit4.jar}"
H="${HAMCREST_JAR:-/usr/share/java/hamcrest-core.jar}"
[ -f "$J" ] || {
    echo "junit jar not found: set JUNIT_JAR and HAMCREST_JAR"
    exit 1
}
ANDROID_JAR="${ANDROID_JAR:?set ANDROID_JAR (android.jar is needed to compile Net.java)}"
PKG="$(sed -n 's/.*package="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)"
OUT=build/test
rm -rf "$OUT"
mkdir -p "$OUT/gen"
printf 'package %s;\nfinal class Flavor { static final boolean DEBUG=false, NETWORK=true; private Flavor(){} }\n' "$PKG" >"$OUT/gen/Flavor.java"
SRC=src/${PKG//.//}
SOURCES=("$SRC/Words.java" "$SRC/Net.java" "$SRC/NetReceipt.java" "$SRC/ReleaseVersion.java" "$SRC/UpdateCheck.java" "$SRC/Dbg.java" "$SRC/Spring.java" "$SRC/Prefs.java" "$SRC/LocaleChoice.java" "$SRC/QuickActions.java" "$SRC/MovieNight.java" "$SRC/PrefsMigration.java" "$SRC/RestoreSettings.java" "$SRC/Profiles.java" "$SRC/ProfileKeys.java" "$SRC/PinHash.java" "$SRC/KidPolicy.java" "$SRC/KidLimits.java" "$SRC/KidLimitGate.java" "$SRC/KidOverrides.java" "$SRC/UsageAccess.java" "$SRC/PinRules.java" "$SRC/PinCreateFlow.java" "$SRC/PinThrottle.java" "$SRC/ProfileRules.java" "$SRC/NowPlayingCopy.java" "$SRC/OverlayFocus.java" "$SRC/Hardware.java" "$SRC/AppCache.java" "$SRC/Tint.java" "$SRC/Recency.java" "$SRC/AppList.java" "$SRC/Resume.java" "$SRC/Places.java" "$SRC/Cities.java" "$SRC/Frost.java" "$SRC/CrashGuard.java" "$SRC/SystemHome.java" "$SRC/Metrics.java" "$SRC/Direction.java" "$SRC/StageMath.java" "$SRC/Moon.java" "$SRC/CardFit.java" "$SRC/WidgetCatalog.java" "$SRC/BoardPacker.java" "$SRC/PageDock.java" "$SRC/Daylight.java" "$SRC/Devices.java" "$SRC/Pace.java" "$SRC/GridJump.java" "$SRC/Glide.java" "$SRC/FrameStats.java" "$SRC/BackPolicy.java" "$SRC/ReturnPolicy.java" "$SRC/App.java" "$SRC/GridItem.java" "$SRC/TextLimit.java" "$SRC/GrabController.java" "$SRC/TileSlots.java" "$SRC/SettingsRows.java" "$SRC/GridTitle.java" "$SRC/SetupPlan.java" "$SRC/Theme.java" "$SRC/LookPreset.java" "$SRC/TileShape.java" "$SRC/Playback.java" "$SRC/HomePick.java" "$SRC/HomeStyle.java" "$SRC/ChromeLayout.java" "$SRC/ContentLayout.java" "$SRC/ContentItem.java" "$SRC/ContentHeroState.java" "$SRC/ContentRows.java" "$SRC/HomeItem.java" "$SRC/Folders.java" "$SRC/HomeLayout.java" "$SRC/HomeEdits.java" "$SRC/HomeCleanup.java" "$SRC/AppNames.java" "$SRC/HomeRows.java" "$SRC/AppSearch.java" "$SRC/SearchIndex.java" "$SRC/SearchState.java" "$SRC/TileArtFiles.java" "$SRC/TileArtBackup.java" "$SRC/IconPackFilter.java" "$SRC/IconPackRules.java" "$SRC/Images.java" "$SRC/BackupArchive.java" "$SRC/BackupFormat.java" "$SRC/RestoreTxn.java" "$SRC/ReleaseNotes.java" "$SRC/NoticeGate.java" "$SRC/AssetGate.java" test/*.java)
LIBS=""
for jar in libs/*.jar; do [ -f "$jar" ] && LIBS="$LIBS:$jar"; done
javac -encoding UTF-8 -d "$OUT" -cp "$ANDROID_JAR:$J:$H$LIBS" "$OUT/gen/Flavor.java" "${SOURCES[@]}"
# Portable replacement for `mapfile -t` (macOS ships bash 3.2, which has no mapfile).
TESTS=()
while IFS= read -r file; do
    TESTS+=("$PKG.$(basename "$file" .java)")
done < <(find test -name '*Test.java' | sort)
java -cp "$OUT:$J:$H:$ANDROID_JAR" org.junit.runner.JUnitCore "${TESTS[@]}"
