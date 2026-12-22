#!/bin/bash
# Static policy checks (guide 3.1.9 / 7.3 / 7.10). Run after ./build.sh debug release offline. Exit 1 on any failure.
# shellcheck disable=SC2016 # the chk expressions are eval'd: their $VARS must expand at check time, not when passed.
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
AAPT2="${AAPT2:-$(command -v aapt2 || find "${ANDROID_SDK_ROOT:-/nonexistent}/build-tools" -maxdepth 2 -name aapt2 2>/dev/null | sort | tail -1)}"
[ -x "$AAPT2" ] || {
    echo "aapt2 not found (set AAPT2)"
    exit 2
}
FAIL=0
ok() { echo "  ok    $1"; }
bad() {
    echo "  FAIL  $1"
    FAIL=1
}
chk() { if eval "$2"; then ok "$1"; else bad "$1"; fi; }
PKG="$(sed -n 's/.*package="\([^"]*\)".*/\1/p' AndroidManifest.xml | head -1)"
SRC="src/${PKG//.//}"
# Permissions this project is allowed to ask for (any other one fails the audit).
ALLOWED="android.permission.INTERNET android.permission.READ_TV_LISTINGS com.android.providers.tv.permission.READ_EPG_DATA android.permission.ACCESS_NETWORK_STATE android.permission.PACKAGE_USAGE_STATS android.permission.REQUEST_DELETE_PACKAGES"

for v in debug release offline; do
    APK="dist/shangos-$v.apk"
    [ -f "$APK" ] || {
        echo "== $v: $APK missing (run ./build.sh $v)"
        FAIL=1
        continue
    }
    echo "== $v"
    PERMS="$("$AAPT2" dump permissions "$APK" 2>/dev/null | sed -n "s/.*name='\([^']*\)'.*/\1/p" | grep -v "^$PKG.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION$")"
    for p in $PERMS; do case " $ALLOWED " in *" $p "*) ;; *) bad "unexpected permission $p" ;; esac done
    if [ "$v" = offline ]; then
        chk "no INTERNET permission" '! echo "$PERMS" | grep -q "android.permission.INTERNET"'
    else
        chk "INTERNET present (full build)" 'echo "$PERMS" | grep -q "android.permission.INTERNET"'
    fi
    XML="$("$AAPT2" dump xmltree "$APK" --file AndroidManifest.xml 2>/dev/null)"
    chk "no usesCleartextTraffic" '! echo "$XML" | grep -qi usesCleartextTraffic'
    chk "networkSecurityConfig set" 'echo "$XML" | grep -qi networkSecurityConfig'
    chk "allowBackup off" 'echo "$XML" | grep -i "allowBackup" | grep -q "=false\|=0x0"'
    if [ "$v" = debug ]; then
        chk "debuggable (debug only)" 'echo "$XML" | grep -qi "debuggable"'
    else chk "not debuggable" '! echo "$XML" | grep -qi "debuggable"'; fi
    # Exported components: only the launcher Activity and the notification-listener service.
    EXP="$(echo "$XML" | awk '/E: (activity|service|receiver|provider) /{c=$2} /exported/{if($0 ~ /=true|=0xffffffff|=\(type 0x12\)0xffffffff/) print c}' | sort | tr '\n' ' ')"
    chk "exported components are only the activity, the two system-bound services and the photo provider ($EXP)" '[ "$(echo "$EXP" | wc -w)" -le 4 ] && ! echo "$EXP" | grep -q "receiver" && [ "$(echo "$EXP" | grep -o provider | wc -l)" -le 1 ]'
    chk "the photo provider is protected by the DUMP permission (adb shell only)" 'echo "$XML" | awk "/E: provider /{p=1;next} /E: /{p=0} p" | grep -q "android.permission.DUMP"'
    chk "every exported service requires a system-only (BIND_) permission" '[ "$(echo "$XML" | grep -c "E: service")" = "$(echo "$XML" | grep -c "permission(.*)=\"android.permission.BIND_")" ]'
    chk "no housecontrol in manifest" '! echo "$XML" | grep -qi housecontrol'
done

echo "== source"
chk "sockets/URLs only in Net.java" '! grep -rnE "HttpURLConnection|HttpsURLConnection|java\.net\.Socket\b|new Socket|WebView|openConnection|new URL\(" '"$SRC"' | grep -v "/Net.java:" | grep -vE "^\S+:[0-9]+:\s*(//|\*|/\*)" | grep -q .'
chk "no http:// literal in code" '! grep -rn "http://" '"$SRC"' | grep -vE "^\S+:[0-9]+:\s*(//|\*|/\*)" | grep -q .'
chk "no android.util.Log outside Dbg" '! grep -rn "android\.util\.Log\|Log\.[dievw](" '"$SRC"' | grep -v "/Dbg.java:" | grep -q .'
chk "MediaListener has no overridden methods" '! grep -q "@Override" '"$SRC"'/MediaListener.java'
chk "no House Control remnants" '! grep -rniE "housecontrol|HouseWidgets" src res AndroidManifest.xml | grep -q .'
chk "no wallet addresses or QR assets" '! grep -rnE "\b(bc1[a-z0-9]{20,}|0x[0-9a-fA-F]{40}|T[1-9A-HJ-NP-Za-km-z]{33})\b" src res docs README.md 2>/dev/null | grep -q . && ! ls res/drawable-nodpi | grep -qi "^qr"'
# Whitespace-insensitive (the source is auto-formatted): flatten each file to one line before matching.
flat() { tr '\n' ' ' <"$1" | tr -s ' \t'; }
chk "CrashGuard static handler uses application storage and app-safe Words" 'flat '"$SRC"'/CrashGuard.java | grep -q "activity.getApplicationContext()" && flat '"$SRC"'/CrashGuard.java | grep -q "Prefs.of(app == null ? activity : app, words)" && flat '"$SRC"'/MainActivity.java | grep -q "CrashGuard.begin(this, Ui.words(this))"'
chk "Ui.words lookup retains no Activity context" 'flat '"$SRC"'/Ui.java | grep -q "appSafeContext(context)" && flat '"$SRC"'/Ui.java | grep -q "createConfigurationContext(context.getResources().getConfiguration())"'
chk "Net JSON hosts are only open-meteo and GitHub" 'flat "$SRC/Net.java" | grep -qF "JSON_HOSTS = {\"api.open-meteo.com\", \"api.github.com\"};"'
chk "JSON host paths are the fixed weather forecast and latest release paths" 'flat "$SRC/Net.java" | grep -qF "GITHUB_LATEST_PATH = \"/repos/madushas/shangos-launcher/releases/latest\"" && flat "$SRC/Net.java" | grep -qF "/v1/forecast" && flat "$SRC/UpdateCheck.java" | grep -qF "https://api.github.com/repos/madushas/shangos-launcher/releases/latest"'
chk "api.github.com is only named by Net and UpdateCheck" '! grep -rn "api\.github\.com" "$SRC" | grep -vE "/(Net|UpdateCheck)\.java:" | grep -vE "^\S+:[0-9]+:\s*(//|\*|/\*)" | grep -q .'
chk "update check has no browser, download or install flow" '! grep -nE "Intent|ACTION_VIEW|startActivity|DownloadManager|PackageInstaller|WebView" "$SRC/UpdateCheck.java" "$SRC/UpdateSettings.java" | grep -vE "^\S+:[0-9]+:\s*(//|\*|/\*)" | grep -q .'
chk "Promo only enabled through Flavor.DEBUG" 'flat '"$SRC"'/Promo.java | grep -Eq "if \(!Flavor\.DEBUG\) return; on = value" && [ "$(grep -rnE "Promo\.on *=" '"$SRC"' | wc -l)" = 0 ]'
chk "debug intent extras gated by Flavor.DEBUG" 'flat '"$SRC"'/MainActivity.java | grep -Eq "if \(Flavor\.DEBUG\) DebugHooks\.apply\(intent" && flat '"$SRC"'/DebugHooks.java | grep -Eq "String look = intent\.getStringExtra\(\"shangos\.daylight\"\)"'
chk "SharedPreferences only inside Prefs" '! grep -rln "getSharedPreferences\|SharedPreferences" '"$SRC"' | grep -v "/Prefs.java" | grep -q .'
chk "no raw preference keys outside Prefs" '! grep -rnE "\.(getBoolean|getInt|getLong|getStringSet|putBoolean|putInt|putLong)\(\"" '"$SRC"' | grep -v "/Prefs.java" | grep -q .'
chk "receivers registered only by AppRepo" '! grep -rn "registerReceiver" '"$SRC"' | grep -v "/AppRepo.java" | grep -q .'
chk "no overridePendingTransition / systemUiVisibility" '! grep -rnE "overridePendingTransition|setSystemUiVisibility|FLAG_FULLSCREEN" '"$SRC"' | grep -vE "^\S+:[0-9]+:\s*(//|\*|/\*)" | grep -q .'
for v in debug release offline; do
    [ -f build/$v/javac.log ] && chk "$v build: zero compiler warnings (deprecation, unchecked)" '! grep -qE "^src/.*warning:" build/'$v'/javac.log'
done
# The QR code is generated from a URL: if SETUP_URL changes and the drawable is not regenerated, the code would point to the old address.
chk "QR code matches SetupGuide.SETUP_URL" 'u=$(sed -n "s/.*SETUP_URL = \"\(https[^\"]*\)\".*/\1/p" '"$SRC"'/SetupGuide.java | head -1); [ -n "$u" ] && grep -q "for $u " res/drawable/qr_setup.xml'
echo "== strings compiled into release DEX (URLs)"
if [ -f dist/shangos-release.apk ]; then unzip -p dist/shangos-release.apk classes.dex | strings -n 8 | grep -E "https?://" | grep -vE "schemas.android.com|www.w3.org" | sed 's/^/  /' | sort -u; fi
if [ "$FAIL" = 0 ]; then
    echo "AUDIT PASSED"
else
    echo "AUDIT FAILED"
    exit 1
fi
