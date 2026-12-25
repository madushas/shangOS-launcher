#!/usr/bin/env bash
# Verifies security/privacy claims against the manifest, source, fixtures and docs/site sources.
# Portable bash + python3, no network, safe from any cwd. Wired into tools/lint.sh.
#
# Checked here (not duplicated from lint/audit): AndroidManifest uses-permission list and every
# activity/activity-alias/service/provider/receiver component (exact list including multiplicity,
# no duplicates) + protection permission; Net JSON hosts/paths and hard-coded host literals; update
# check has no browser/download/install flow; BackupFormat whitelist excludes PIN/restore/cache/
# receipt keys and ProfileKeys.isBackupBase keeps PINs out; SharedPreferences only in Prefs and
# sockets only in Net (comment- and string-aware Java comment stripping before scans);
# README/website privacy source/generated claims (no accounts/ads, offline no INTERNET, three
# optional network features + hosts, poster defaults, update check no download/browser, PIN/Kids
# launcher-level limits, backup unencrypted/PIN exclusion) and app strings; then runs
# tools/privacy-scan.sh. Layout/size/colour/string checks stay in tools/lint.sh.
set -euo pipefail
cd "$(dirname "$0")/.."

FAIL=0
ok() { printf '  ok    %s\n' "$1"; }
fail() {
    printf '  FAIL  %s\n' "$1" >&2
    if [ "$#" -gt 1 ] && [ -n "${2:-}" ]; then
        printf '        %s\n' "$2" >&2
    fi
    FAIL=1
}

py_status=0
report_file="$(mktemp "${TMPDIR:-/tmp}/shangos-verify.XXXXXX")"
trap 'rm -f "$report_file"' EXIT
python3 - >"$report_file" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

root = Path.cwd()
results = []


def ok(desc):
    results.append(("ok", desc, ""))


def fail(desc, detail=""):
    detail = str(detail).replace("\n", "; ").replace("\t", " ")
    results.append(("FAIL", desc, detail[:600]))


def check(cond, desc, detail=""):
    if cond:
        ok(desc)
    else:
        fail(desc, detail)


def read(rel):
    return (root / rel).read_text(encoding="utf-8")


def norm(text):
    return re.sub(r"\s+", " ", text).lower()


def strip_java_comments(text):
    """Replaces // and /* */ comments with spaces, keeping string/char literals intact."""
    out = []
    i = 0
    n = len(text)
    state = "code"
    while i < n:
        c = text[i]
        if state == "code":
            if c == "/" and i + 1 < n and text[i + 1] == "/":
                state = "line"
                out.append("  ")
                i += 2
            elif c == "/" and i + 1 < n and text[i + 1] == "*":
                state = "block"
                out.append("  ")
                i += 2
            elif c == '"':
                state = "string"
                out.append(c)
                i += 1
            elif c == "'":
                state = "char"
                out.append(c)
                i += 1
            else:
                out.append(c)
                i += 1
        elif state == "line":
            if c == "\n":
                state = "code"
                out.append("\n")
            else:
                out.append(" ")
            i += 1
        elif state == "block":
            if c == "*" and i + 1 < n and text[i + 1] == "/":
                state = "code"
                out.append("  ")
                i += 2
            else:
                out.append("\n" if c == "\n" else " ")
                i += 1
        else:
            out.append(c)
            i += 1
            if c == "\\" and i < n:
                out.append(text[i])
                i += 1
            elif (state == "string" and c == '"') or (state == "char" and c == "'"):
                state = "code"
    return "".join(out)


# ---- manifest: exact permission and component lists ----
AND = "{http://schemas.android.com/apk/res/android}"
expected_perms = sorted(
    [
        "android.permission.INTERNET",
        "android.permission.READ_TV_LISTINGS",
        "com.android.providers.tv.permission.READ_EPG_DATA",
        "android.permission.ACCESS_NETWORK_STATE",
        "android.permission.PACKAGE_USAGE_STATS",
        "android.permission.REQUEST_DELETE_PACKAGES",
    ]
)
expected_components = [
    "activity .MainActivity exported=true permission=-",
    "provider .PhotoProvider exported=true permission=android.permission.DUMP",
    "service .MediaListener exported=true permission=android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
    "service .AmbientDream exported=true permission=android.permission.BIND_DREAM_SERVICE",
    "service .PowerService exported=false permission=android.permission.BIND_ACCESSIBILITY_SERVICE",
]
query_actions = set()
try:
    mroot = ET.parse(root / "AndroidManifest.xml").getroot()
    perms = sorted(e.get(AND + "name", "") for e in mroot.findall("uses-permission"))
    check(perms == expected_perms, "manifest uses-permission list is the expected six",
          "expected=%s got=%s" % (expected_perms, perms))
    perm_tags = sorted({e.tag.split("}")[-1] for e in mroot.iter()
                        if e.tag.split("}")[-1].startswith("uses-permission")})
    check(perm_tags == ["uses-permission"],
          "manifest has no uses-permission-sdk/other permission tags", str(perm_tags))
    components = []
    for e in mroot.iter():
        tag = e.tag.split("}")[-1]
        if tag in ("activity", "activity-alias", "service", "provider", "receiver"):
            name = e.get(AND + "name", "")
            exported = e.get(AND + "exported")
            permission = e.get(AND + "permission") or "-"
            components.append(
                "%s %s exported=%s permission=%s"
                % (tag, name, "absent" if exported is None else exported, permission)
            )
    expected_sorted = sorted(expected_components)
    components_sorted = sorted(components)
    missing = sorted(set(expected_sorted) - set(components_sorted))
    unexpected = sorted(set(components_sorted) - set(expected_sorted))
    duplicates = sorted({item for item in components_sorted if components_sorted.count(item) > 1})
    check(components_sorted == expected_sorted,
          "manifest components match the expected activity/provider/services/no receiver/alias (no duplicates)",
          "missing=%s unexpected=%s duplicates=%s" % (missing, unexpected, duplicates))
    # Package visibility: only the known TV/launcher packages and intents, including icon packs.
    # Lists, not sets: a duplicated <queries> entry must fail too.
    query_packages, query_intents = [], []
    for queries in mroot.findall("queries"):
        for child in queries:
            tag = child.tag.split("}")[-1]
            if tag == "package":
                query_packages.append(child.get(AND + "name", ""))
            elif tag == "intent":
                action = category = None
                for part in child:
                    ptag = part.tag.split("}")[-1]
                    if ptag == "action":
                        action = part.get(AND + "name")
                    elif ptag == "category":
                        category = part.get(AND + "name")
                query_intents.append((action, category))
    expected_query_packages = [
        "com.android.providers.tv", "com.google.android.tvlauncher",
        "com.google.android.apps.tv.launcherx", "com.google.android.leanbacklauncher",
    ]
    theme_actions = [
        "org.adw.launcher.THEME", "com.gau.go.launcherex.theme", "com.novalauncher.THEME",
        "com.teslacoilsw.launcher.THEME", "com.anddoes.launcher.THEME",
        "org.zeam.intent.action.THEME", "ch.deletescape.lawnchair.ICONPACK",
    ]
    expected_query_intents = [
        ("android.intent.action.MAIN", "android.intent.category.HOME"),
        ("android.media.tv.TvInputService", None),
        ("android.intent.action.VIEW", None),
        ("android.intent.action.MAIN", "android.intent.category.LEANBACK_LAUNCHER"),
        ("android.intent.action.MAIN", "android.intent.category.LAUNCHER"),
        *[(action, None) for action in theme_actions],
        ("android.intent.action.MAIN", "com.gau.go.launcherex.theme"),
    ]
    check(sorted(query_packages) == sorted(expected_query_packages),
          "manifest queries name only the known TV provider/launcher packages (each once)",
          "expected=%s got=%s" % (sorted(expected_query_packages), sorted(query_packages)))
    check(sorted(query_intents) == sorted(expected_query_intents),
          "manifest queries declare only the known TV and icon-pack intents (each once)",
          "expected=%s got=%s" % (sorted(expected_query_intents), sorted(query_intents)))
    query_actions = {action for action, _ in query_intents if action}
except Exception as exc:
    fail("AndroidManifest.xml parses", exc)

src_dir = root / "src" / "dev" / "madusha" / "shangos"
src_files = sorted(src_dir.glob("*.java"))
if len(src_files) < 10:
    fail("source tree found", "missing %s" % src_dir)
    for status, desc, detail in results:
        print("%s\t%s\t%s" % (status, desc, detail))
    sys.exit(0)

# ---- ownership: SharedPreferences only in Prefs, sockets only in Net (comment-aware) ----
src_code = {p.name: strip_java_comments(p.read_text(encoding="utf-8")) for p in src_files}

# The icon-pack filter paths: compiled res/xml is AXML and must go through XmlPullParser, never the
# text parser; raw and assets stay capped text sources.
loader = src_code.get("IconPackLoader.java", "")
check("res.getXml(" in loader and "XmlPullParser" in loader,
      "icon pack reads compiled res/xml with XmlPullParser (not as text)")
check('"appfilter", "xml"' in loader and '"appfilter", "raw"' in loader and "assets.open(" in loader,
      "icon pack filter sources are res/xml, res/raw and assets")
check("IconPackFilter.read(" in loader and "Entries" in src_code.get("IconPackFilter.java", ""),
      "compiled and text icon-pack XML share IconPackFilter's bounded entry sink")

# The icon-pack query actions in the manifest and the loader's list must be the same set.
loader = src_code.get("IconPackLoader.java", "")
constants = dict(re.findall(r'static final String ([A-Z_]+) = "([^"]+)";', loader))
theme_actions = re.search(r"THEME_ACTIONS\s*=\s*\{(.*?)\};", loader, re.S)
declared_theme = {
    constants.get(token.strip())
    for token in (theme_actions.group(1).split(",") if theme_actions else [])
}
declared_theme.discard(None)
manifest_theme = query_actions - {
    "android.intent.action.MAIN", "android.media.tv.TvInputService", "android.intent.action.VIEW",
}
check(declared_theme and declared_theme == manifest_theme,
      "IconPackLoader.THEME_ACTIONS mirrors the manifest icon-pack queries",
      "declared=%s manifest=%s" % (sorted(declared_theme), sorted(manifest_theme)))
bad = [name for name in sorted(src_code)
       if name != "Prefs.java"
       and re.search(r"SharedPreferences|getSharedPreferences", src_code[name])]
check(not bad, "SharedPreferences is used only in Prefs.java", ", ".join(bad))

socket_pattern = (r"HttpURLConnection|HttpsURLConnection|java\.net\.Socket\b|new Socket|"
                  r"WebView|openConnection|new URL\(")
bad = [name for name in sorted(src_code)
       if name != "Net.java" and re.search(socket_pattern, src_code[name])]
check(not bad, "sockets/connections/WebView/URL opening only in Net.java", ", ".join(bad))

net = src_code["Net.java"]
net_flat = re.sub(r"\s+", " ", net)
check(
    re.search(r'static final String\[\] JSON_HOSTS\s*=\s*\{\s*"api\.open-meteo\.com"\s*,\s*"api\.github\.com"\s*\};', net) is not None,
    "Net.JSON_HOSTS lists only api.open-meteo.com and api.github.com",
    "JSON_HOSTS declaration drifted",
)
check(
    'GITHUB_LATEST_PATH = "/repos/madushas/shangos-launcher/releases/latest";' in net_flat,
    "Net.GITHUB_LATEST_PATH is the single latest-release path",
)
m = re.search(r"static boolean jsonPathAllowed\([^)]*\)\s*\{(.*?)\n\s*\}", net, re.S)
if not m:
    fail("Net.jsonPathAllowed method found")
else:
    body = re.sub(r"/\*.*?\*/", " ", m.group(1), flags=re.S)
    body = re.sub(r"//[^\n]*", " ", body)
    body = re.sub(r"\s+", " ", body).strip()
    expected_body = ('if (host == null || path == null) return false; '
                     'if ("api.github.com".equalsIgnoreCase(host)) return GITHUB_LATEST_PATH.equals(path); '
                     'if ("api.open-meteo.com".equalsIgnoreCase(host)) return "/v1/forecast".equals(path); '
                     'return false;')
    check(body == expected_body,
          "Net.jsonPathAllowed allows only /repos/madushas/shangos-launcher/releases/latest and /v1/forecast",
          "got: %r" % body)

update_check = src_code["UpdateCheck.java"]
check(
    'static final String LATEST_URL = "https://api.github.com/repos/madushas/shangos-launcher/releases/latest";'
    in re.sub(r"\s+", " ", update_check),
    "UpdateCheck.LATEST_URL is the fixed GitHub latest-release URL",
)

# Hard-coded https hosts outside JSON_HOSTS are limited to the expected feature/display constants.
allowed_hosts = {
    "WeatherWidget.java": {"api.open-meteo.com"},
    "UpdateCheck.java": {"api.github.com"},
    "SetupGuide.java": {"shangos.madusha.dev"},
    "Credits.java": {"github.com", "www.pexels.com", "open-meteo.com", "www.geonames.org", "www.iana.org"},
}
unexpected_hosts = []
for name in sorted(src_code):
    for match in re.finditer(r"https?://([A-Za-z0-9.-]+)", src_code[name]):
        host = match.group(1)
        if host not in allowed_hosts.get(name, set()):
            unexpected_hosts.append("%s:%s" % (name, host))
check(not unexpected_hosts,
      "hard-coded network hosts are limited to Net, weather, update-check and display/QR constants",
      ", ".join(unexpected_hosts))

owners_github = sorted(name for name in src_code if "api.github.com" in src_code[name])
check(owners_github == ["Net.java", "UpdateCheck.java"],
      "api.github.com is named only by Net.java and UpdateCheck.java", ", ".join(owners_github))
owners_openmeteo = sorted(name for name in src_code if "api.open-meteo.com" in src_code[name])
check(owners_openmeteo == ["Net.java", "WeatherWidget.java"],
      "api.open-meteo.com is named only by Net.java and WeatherWidget.java", ", ".join(owners_openmeteo))

for name in ("UpdateCheck.java", "UpdateSettings.java"):
    text = src_code[name]
    side_effects = re.findall(
        r"\b(Intent|ACTION_VIEW|ACTION_INSTALL_PACKAGE|startActivity|startActivityForResult|"
        r"DownloadManager|PackageInstaller|WebView)\b", text)
    check(not side_effects,
          "update check has no Intent/download/install/browser/WebView side effect (%s)" % name,
          ", ".join(sorted(set(side_effects))))

# ---- backup exclusions: frozen whitelist and PIN exclusion ----
bf = src_code["BackupFormat.java"]
allowed = set(re.findall(r'ALLOWED\.put\("([^"]+)"', bf))
forbidden = {
    "pin_hash", "restore_txn", "net_receipt", "crashes", "recent", "weather_json",
    "weather_key", "weather_at", "place_pinned", "asked_listings", "last_seen_version",
    "fresh_install", "v", "silver_default", "scene_app_packages",
}
bad_keys = sorted(allowed & forbidden)
pin_keys = sorted(k for k in allowed if "pin" in k.lower())
check(bool(allowed) and not bad_keys and not pin_keys,
      "BackupFormat whitelist excludes PIN/restore/cache/receipt/transient keys",
      "forbidden=%s pin=%s" % (bad_keys, pin_keys))

pk = src_code["ProfileKeys.java"]
m = re.search(r"static boolean isBackupBase\(String base\)\s*\{(.*?)\}", pk, re.S)
if not m:
    fail("ProfileKeys.isBackupBase found")
else:
    body = re.sub(r"/\*.*?\*/", " ", m.group(1), flags=re.S)
    body = re.sub(r"//[^\n]*", " ", body)
    body = re.sub(r"\s+", " ", body).strip()
    expected_body = "return isPersonalKey(base) || KID_ALLOWED.equals(base) || LOCKED.equals(base);"
    check(body == expected_body and "PIN" not in body,
          "ProfileKeys.isBackupBase allows personalisation/kid_allowed/locked but never PIN keys",
          "got: %r" % body)
check("if (base == null || !ProfileKeys.isBackupBase(base)) return null;"
      in re.sub(r"\s+", " ", bf),
      "BackupFormat.kindOf routes dynamic keys through ProfileKeys.isBackupBase")

# ---- README/website/app privacy claims ----
# The privacy page's permission table is generated from the manifest: every exact name must be there.
try:
    mroot = ET.parse(root / "AndroidManifest.xml").getroot()
    names = [node.get(AND + "name") for node in mroot.findall("uses-permission")]
    names += [node.get(AND + "permission") for tag in ("activity", "service", "provider", "receiver")
              for node in mroot.iter(tag) if node.get(AND + "permission")]
    privacy = read("docs/privacy/index.html")
    missing = [name for name in names if name not in privacy]
    check(not missing, "the privacy page names every manifest permission exactly", ", ".join(missing))
except Exception as exc:
    fail("privacy permissions match the manifest", exc)

# Self-hosted typeface: no site source or generated page may point at a third-party font host.
font_hosts = ("fonts.googleapis.com", "fonts.gstatic.com")
offenders = []
for rel in ["tools/build-site.py", "docs/_headers", "docs/assets/astra.css",
            "docs/index.html", "docs/privacy/index.html", "docs/licenses/index.html"]:
    text = read(rel)
    offenders += [f"{rel}:{host}" for host in font_hosts if host in text]
check(not offenders, "the site loads no typeface or style from another origin", ", ".join(offenders))
css = read("docs/assets/astra.css")
local_fonts = re.findall(r"url\('(/assets/[^']+)'\)", css)
check(bool(local_fonts) and all((root / "docs" / f.lstrip("/")).is_file() for f in local_fonts),
      "every @font-face points at a committed local font", ", ".join(local_fonts))

# The CSP allows styles only from this origin: the generated pages must not use inline styles.
headers = read("docs/_headers")
check("style-src 'self'" in headers and "unsafe-inline" not in headers,
      "the site CSP allows only same-origin styles (no unsafe-inline)", headers.splitlines()[1][:200])
inline = [str(path.relative_to(root)) for path in sorted((root / "docs").rglob("*.html"))
          if re.search(r'\sstyle="', path.read_text(encoding="utf-8")) or "<style" in path.read_text(encoding="utf-8")]
check(not inline, "the generated site has no inline styles", ", ".join(inline))

# The wallpaper licence page covers every Pexels wallpaper the app strings name, and no retired one.
strings = read("res/values/strings.xml")
labels = {k: v for k, v in re.findall(r'<string name="wallpaper_([a-z0-9_]+)">([^<]*)</string>', strings)
          if not k.endswith("_credit")}
credits = dict(re.findall(r'<string name="wallpaper_([a-z0-9_]+)_credit">([^<]*)</string>', strings))
pexels_names = [labels[k] for k in labels if k in credits and "Pexels" in credits[k]]
licences = read("docs/licenses/index.html")
missing = [name for name in pexels_names if name not in licences]
check(bool(pexels_names) and not missing, "the licences page credits every bundled wallpaper", ", ".join(missing))
retired = [name for name in ("Poly Haven", "Milky Way", "Calm Sea") if name in licences]
check(not retired, "the licences page no longer credits retired assets", ", ".join(retired))

def markers(desc, rel, *required):
    try:
        text = norm(read(rel))
    except Exception as exc:
        fail(desc, "%s unreadable: %s" % (rel, exc))
        return
    missing = [item for item in required if norm(item) not in text]
    check(not missing, desc, "%s missing %s" % (rel, missing))

markers(
    "README privacy/offline/network/update/PIN-Kids/backup claims",
    "README.md",
    "no accounts",
    "no ads",
    "**none**: Android blocks every connection",
    "api.open-meteo.com",
    "api.github.com",
    "Wi-Fi/Ethernet only by default",
    "never downloads, installs or opens a browser",
    "not a system security boundary",
    "launcher-level only",
    "ADB can bypass it",
    "not encrypted",
    "Excludes PINs",
    "excluded from backups",
)
markers(
    "website privacy source markers (build-site.py)",
    "tools/build-site.py",
    "no accounts, no ads",
    "no accounts, no analytics",
    "Offline build</strong> is compiled without the <code>INTERNET</code> permission",
    "no internet permission at all",
    "Three features in the Standard build can open a network connection",
    "api.open-meteo.com",
    "api.github.com",
    "remote posters default to Wi-Fi and Ethernet only",
    "never downloads, installs or opens a browser",
    "Nothing is downloaded, installed or opened in a browser",
    "never downloads a file or opens a browser",
    "excluded from backups",
    "No URLs, paths, bodies or tokens are stored",
    "All network code is in one file, <code>Net.java</code>",
)
markers(
    "generated docs/privacy/index.html privacy claims",
    "docs/privacy/index.html",
    "no accounts",
    "no ads",
    "compiled without the <code>INTERNET</code> permission",
    "Not present in the Offline build",
    "Three features in the Standard build can open a network connection",
    "api.open-meteo.com",
    "api.github.com",
    "remote posters default to Wi-Fi and Ethernet only",
    "Nothing is downloaded, installed or opened in a browser",
    "excluded from backups",
    "It never stores a URL path, query, request body, token or credential",
)
markers(
    "app-privacy/PIN/backup/update string claims",
    "res/values/strings.xml",
    "Only three optional features use the network",
    "api.open-meteo.com",
    "api.github.com",
    "Remote posters default to Wi-Fi and Ethernet only",
    "not a system security boundary",
    "launcher-level convenience",
    "ADB, another launcher, or TV settings can bypass it",
    "Not included: PINs",
    "it is not encrypted",
    "never downloads an update and never opens a browser",
    "never downloads or installs an update and never opens a browser",
    "No URLs, paths, bodies or tokens are stored",
)

for status, desc, detail in results:
    print("%s\t%s\t%s" % (status, desc, detail))
PY
py_status=$?
report="$(cat "$report_file")"
if [ "$py_status" -ne 0 ] || [ -z "$report" ]; then
    fail "claim checks in Python" "python3 check failed (exit $py_status)"
else
    while IFS=$'\t' read -r status desc detail; do
        [ -n "$status" ] || continue
        if [ "$status" = "ok" ]; then
            ok "$desc"
        else
            fail "$desc" "$detail"
        fi
    done <<<"$report"
fi

scan_status=0
scan_out="$(bash tools/privacy-scan.sh 2>&1)" || scan_status=$?
if [ "$scan_status" -eq 0 ]; then
    ok "privacy scan clean (tools/privacy-scan.sh)"
else
    fail "privacy scan reported findings (tools/privacy-scan.sh)" "$scan_out"
fi

if [ "$FAIL" -ne 0 ]; then
    echo "verify-claims: FAILED" >&2
    exit 1
fi
echo "verify-claims: all claims consistent"
