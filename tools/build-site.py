#!/usr/bin/env python3
"""Builds docs/**/*.html (the public website) from the content below.

    python3 tools/build-site.py

The output is plain HTML and is committed; nothing at runtime depends on this script. The shared
header, footer and head live in shell(); each page is a function. Keep claims in step with the
app: privacy page = Settings, Privacy; licenses page = Credits.java and NOTICE.md.
"""
import base64
import hashlib
import html
import json
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from settings_rows import site_rows  # noqa: E402

DOCS = pathlib.Path(__file__).resolve().parent.parent / "docs"
SITE = "https://shangos.madusha.dev"
REPO = "https://github.com/madushas/shangos-launcher"
LATEST = REPO + "/releases/latest"

CMD_SH = "curl -fsSL https://shangos.madusha.dev/setup.sh | bash"
CMD_PS = ("[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; "
          "iex ((New-Object Net.WebClient).DownloadString('https://shangos.madusha.dev/setup.ps1'))")
PS_FETCH = "(New-Object Net.WebClient).DownloadString('https://shangos.madusha.dev/setup.ps1')"
CMD_PS_ARGS = "& ([scriptblock]::Create(" + PS_FETCH + "))"

e = html.escape

ROOT = DOCS.parent
RELEASED = re.search(r"versionName=(\S+)", (ROOT / "VERSION").read_text()).group(1)  # the latest release (VERSION)
LUMA_LATEST = "2.5"  # the newest Luma TV release we know of; older measurements say so on the page


def _vt(v):
    return tuple(int(x) for x in re.findall(r"\d+", v)[:3])


def nx(v):
    """A small tag for something that is in the source but not in the latest release yet. It disappears once VERSION reaches v."""
    return f' <span class="tag" title="Added in {v}; the latest release is {RELEASED}">In {v}</span>' if _vt(v) > _vt(RELEASED) else ""


AND = "{http://schemas.android.com/apk/res/android}"

# One description per permission or protected component the manifest declares. A new entry in the
# manifest without a description here stops the build: the privacy page cannot silently go stale.
PERMISSION_TEXT = {
    "android.permission.INTERNET": ("Weather, poster pictures and the opt-in update check. Not present in the Offline build.", "Standard build only"),
    "android.permission.READ_TV_LISTINGS": ("Lets Up Next show Continue watching items that streaming apps share. Read only.", "Optional"),
    "com.android.providers.tv.permission.READ_EPG_DATA": ("Goes with the permission above: the system&rsquo;s TV provider asks for both before it shares Continue watching items.", "Optional"),
    "android.permission.ACCESS_NETWORK_STATE": ("Tells whether you are on Wi-Fi or Ethernet before fetching posters.", "System"),
    "android.permission.PACKAGE_USAGE_STATS": ("Orders recent apps by when you last opened them.", "Optional"),
    "android.permission.REQUEST_DELETE_PACKAGES": ("Lets shangOS ask Android to show its uninstall confirmation. Nothing is removed unless you confirm there.", "When you choose Uninstall" + nx("0.4.5")),
}
COMPONENT_TEXT = {
    "service .MediaListener": ("Lets Now Playing see media sessions. It reads media playback only, not your notifications, and it overrides nothing.", "Optional"),
    "service .AmbientDream": ("The screen saver. Only the system can start it.", "Optional"),
    "service .PowerService": ("Optional and off until you turn it on in Accessibility. Its only job is to open the TV&rsquo;s own power dialog when you press the power button. It is declared with no access to the screen&rsquo;s content and ignores every event.", "Only if you turn it on" + nx("0.6.4")),
    "provider .PhotoProvider": ("The &ldquo;your photo&rdquo; wallpaper, written only from a computer over adb. Protected by a permission the adb shell holds and apps cannot get.", "Only with <code>shangos.sh wallpaper</code>"),
}


def manifest():
    return ET.parse(ROOT / "AndroidManifest.xml").getroot()


def permissions_html():
    """The permission table, generated from the manifest (exact names) and separated from the components Android protects."""
    root = manifest()
    rows = []
    for node in root.findall("uses-permission"):
        name = node.get(AND + "name")
        if name not in PERMISSION_TEXT:
            raise SystemExit(f"build-site.py: no privacy text for manifest permission {name}: add it to PERMISSION_TEXT")
        why, when = PERMISSION_TEXT[name]
        rows.append([f"<code>{e(name)}</code>", why, when])
    comps = []
    for tag in ("activity", "service", "provider", "receiver"):
        for node in root.iter(tag):
            permission = node.get(AND + "permission")
            if not permission:
                continue
            name = node.get(AND + "name")
            key = f"{tag} {name}"
            if key not in COMPONENT_TEXT:
                raise SystemExit(f"build-site.py: no privacy text for manifest component {key}: add it to COMPONENT_TEXT")
            why, when = COMPONENT_TEXT[key]
            comps.append([f"<code>{e(name.lstrip('.'))}</code>", f"<code>{e(permission)}</code>", why, when])
    return (table(["Permission", "Why", "When"], rows) +
            "<p>These are components, not permissions the app asks for: Android can only bind or open them when the caller already holds the system permission named, so no ordinary app can reach them.</p>" +
            table(["Component", "Protected by", "Why", "When"], comps) + """
<p>Icon packs need no permission. shangOS asks Android which installed packages declare a theme or icon-pack intent (a package query), reads the chosen pack&rsquo;s own app filter and pictures, and keeps only the pack&rsquo;s package name. It never downloads anything, writes into the pack or asks for storage access; a pack that is uninstalled simply falls back to the built-in icons.</p>""")


def pexels_wallpapers():
    """(name, photographer credit) for each bundled Pexels wallpaper, read from the app's own strings."""
    text = (ROOT / "res/values/strings.xml").read_text(encoding="utf-8")
    labels = dict(re.findall(r'<string name="wallpaper_([a-z0-9_]+)">([^<]*)</string>', text))
    credits = dict(re.findall(r'<string name="wallpaper_([a-z0-9_]+)_credit">([^<]*)</string>', text))
    return [(labels[key], html.unescape(credits[key])) for key in labels if key in credits and "Pexels" in credits[key]]


def load_bench():
    f = DOCS / "data" / "bench.json"
    return json.loads(f.read_text(encoding="utf-8")) if f.exists() else None


BENCH_ROWS = [  # (highlight key, label, unit); lower is better in every row
    ("memory_idle_mb", "Memory in use, idle on Home", "MB"), ("memory_after_returns_mb", "Memory after 10 trips back to Home", "MB"),
    ("first_frame_ms", "Time to first frame after a restart (median of 8)", "ms"), ("return_to_home_ms", "Trip back to Home", "ms"),
    ("cpu_idle_percent_of_core", "Processor use while idle on Home", "% of one core"),
]


def bench_cell(value, best, unit):
    """One number of the table. The best in its row is lit, and so is anything level with it (within the 10% the page itself calls noise,
    or 0.15 of the unit, which is rounding for a figure like 0.1 %); the others sit back. The mark is in words too, not only in colour."""
    if value is None:
        return '<span class="bench-other">not measured</span>'
    text = f"{value:,} {unit}"
    if value == best:
        return f'<strong class="bench-best">{text}<span class="sr-only"> (best)</span></strong>'
    if value - best < max(best * 0.10, 0.15):
        return f'<strong class="bench-best">{text}<span class="sr-only"> (level with the best)</span></strong>'
    return f'<span class="bench-other">{text}</span>'


def bench_section():
    """The measured summary, built from docs/data/bench.json (written by tools/bench.sh; the release build checks and publishes it)."""
    b = load_bench()
    if not b or not b.get("results"):
        return ""
    res = sorted(b["results"], key=lambda r: r["name"] != "shangOS")  # shangOS first; the others keep their order
    cols = [f'{r["name"]} {r["version"]}' + (f' ({r["variant"]})' if r.get("variant") else "") for r in res]
    rows = []
    for k, label, unit in BENCH_ROWS:
        if not any(k in r["highlights"] for r in res):
            continue
        best = min(r["highlights"][k] for r in res if k in r["highlights"])  # lower is better in every row
        rows.append([label] + [bench_cell(r["highlights"].get(k), best, unit) for r in res])
    mine = next((r for r in res if r["name"] == "shangOS"), None)
    note = "Numbers from one small TV stick."
    if mine:
        a = mine["highlights"].get("memory_after_returns_mb")
        lines = []
        for o in (r for r in res if r is not mine):
            c = o["highlights"].get("memory_after_returns_mb")
            if a and c and a < c:
                lines.append(f'{round((c - a) / c * 100)}% less than {o["name"]} ({c:g}&nbsp;MB)')
        if a and lines:
            note = f'After ten trips back to Home, {mine["name"]} holds {a:g}&nbsp;MB: ' + " and ".join(lines) + "."
    stale = [f'{r["name"]} {r["version"]}' for r in res if r["name"] == "shangOS" and r["version"] != RELEASED]
    stale += [f'Luma TV {r["version"]}' for r in res if r["name"] == "Luma TV" and r["version"] != LUMA_LATEST]
    day = (b.get("generated") or "")[:10]
    dev = b["device"]
    ram = f'{dev["memory_kb"] / 1048576:.1f}&nbsp;GB RAM, ' if dev.get("memory_kb") else ""
    fine = (f'Measured {e(day)} on one TV: {e(dev["description"])} ({ram}{e(dev.get("display", ""))}). Differences under about 10% are noise; memory is Android\'s PSS figure. '
            + (f'{e(" and ".join(stale))} {"was" if len(stale) == 1 else "were"} measured; newer releases have not been. ' if stale else "")
            + f'<a href="{REPO}/blob/main/docs/MEASURING.md" rel="noopener">Method</a> &middot; <a href="/data/bench.json">raw numbers</a> &middot; <code>tools/bench.sh</code> measures your own TV.')
    return f"""
<section class="section section--sunk" aria-labelledby="num-h">
  <div class="wrap">
    <div class="section__head"><span class="kicker">Measured</span><h2 id="num-h">How light is it?</h2><p>{note}</p></div>
    {table(["Measure"] + [e(c) for c in cols], rows, caption="Lower is better in every row. The best in each row is highlighted, with anything within about 10% of it")}
    <p class="fine">{fine}</p>
  </div>
</section>"""

ICONS = {
    "sun": '<path d="M12 3v2M12 19v2M5 12H3M21 12h-2M6.3 6.3 4.9 4.9M19.1 19.1l-1.4-1.4M6.3 17.7l-1.4 1.4M19.1 4.9l-1.4 1.4"/><circle cx="12" cy="12" r="4"/>',
    "moon": '<path d="M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"/>',
    "menu": '<path d="M4 7h16M4 12h16M4 17h16"/>',
    "home": '<path d="M4 11 12 4l8 7v8a1 1 0 0 1-1 1h-4v-6H9v6H5a1 1 0 0 1-1-1z"/>',
    "grid": '<rect x="4" y="4" width="7" height="7" rx="1.5"/><rect x="13" y="4" width="7" height="7" rx="1.5"/><rect x="4" y="13" width="7" height="7" rx="1.5"/><rect x="13" y="13" width="7" height="7" rx="1.5"/>',
    "image": '<rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="9" cy="10" r="1.6"/><path d="m4 18 5-5 4 4 3-3 4 4"/>',
    "shield": '<path d="M12 3 5 6v5c0 4.5 3 8 7 10 4-2 7-5.5 7-10V6z"/><path d="m9 12 2 2 4-4"/>',
    "undo": '<path d="M9 7H5v4"/><path d="M5 11a8 8 0 1 1 2 6"/>',
    "lock": '<rect x="5" y="11" width="14" height="9" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/>',
    "gauge": '<path d="M4 16a8 8 0 1 1 16 0"/><path d="m12 16 4-5"/>',
}


def icon(name, cls=""):
    return f'<svg viewBox="0 0 24 24" aria-hidden="true"{(" class=" + chr(34) + cls + chr(34)) if cls else ""}>{ICONS[name]}</svg>'


def term(lines, label="Terminal", copy=True):
    """lines: list of (kind, text). kind: p = command (copied), c = comment, o = output, '' = continuation."""
    out = []
    for kind, text in lines:
        if kind == "p":
            out.append(f'<span class="p">$ </span>{e(text)}')
        elif kind == "w":
            out.append(f'<span class="p">PS&gt; </span>{e(text)}')
        elif kind == "c":
            out.append(f'<span class="c">{e(text)}</span>')
        elif kind == "o":
            out.append(f'<span class="o">{e(text)}</span>')
        else:
            out.append(e(text))
    btn = '<button class="copy" type="button">Copy</button>' if copy else ""
    return (f'<div class="term"><div class="term__bar"><span>{e(label)}</span>{btn}</div>'
            f'<pre tabindex="0"><code>{chr(10).join(out)}</code></pre></div>')


def tabs(group, panels):
    """panels: list of (os_key, tab_label, inner_html). Without JavaScript every panel is shown."""
    tablist = "".join(
        f'<button class="tabs__tab" role="tab" id="{group}-tab-{k}" data-os="{k}" aria-controls="{group}-panel-{k}" '
        f'aria-selected="false" tabindex="-1">{e(lbl)}</button>' for k, lbl, _ in panels)
    body = "".join(
        f'<div class="tabs__panel" role="tabpanel" id="{group}-panel-{k}" aria-labelledby="{group}-tab-{k}">'
        f'<p class="tabs__panel-title">{e(lbl)}</p>{inner}</div>' for k, lbl, inner in panels)
    return f'<div data-tabs><div class="tabs__list" role="tablist" aria-label="Your computer">{tablist}</div>{body}</div>'


def install_tabs(group):
    return tabs(group, [
        ("mac", "macOS", term([("p", CMD_SH)], "Terminal")),
        ("linux", "Linux", term([("p", CMD_SH)], "Terminal")),
        ("windows", "Windows", term([("w", CMD_PS)], "PowerShell")),
    ])


CMD_SH_ARGS = "curl -fsSL https://shangos.madusha.dev/setup.sh | bash -s --"


def dns_tabs(group):
    def pair(kind, on, off, label):
        return term([(kind, on)], label + ": turn it on") + term([(kind, off)], label + ": turn it off again")
    return tabs(group + "-dns", [
        ("mac", "macOS", pair("p", CMD_SH_ARGS + " --dns adguard", CMD_SH_ARGS + " --dns off", "Terminal")),
        ("linux", "Linux", pair("p", CMD_SH_ARGS + " --dns adguard", CMD_SH_ARGS + " --dns off", "Terminal")),
        ("windows", "Windows", pair("w", CMD_PS_ARGS + " -Dns adguard", CMD_PS_ARGS + " -Dns off", "PowerShell")),
    ])


NAV = [("/", "Home"), ("/setup/", "Set up"), ("/guide/", "Guide"), ("/privacy/", "Privacy")]
APK = f"{REPO}/releases/latest/download/shangos-release.apk"
VERSION = re.search(r"versionName=(\S+)", (ROOT / "VERSION").read_text()).group(1)

# Runs before first paint: apply a saved theme, mark JS as available. Its hash goes into _headers (the CSP allows it).
BOOT = ("try{var m=document.querySelector('meta[name=\"color-scheme\"]'),t=localStorage.getItem('shangos-theme');"
        "if(t==='light'||t==='dark')m.content=t}catch(e){}document.documentElement.classList.add('js')")



def _boot_hash():
    return "sha256-" + base64.b64encode(hashlib.sha256(BOOT.encode()).digest()).decode()


def shell(path, title, desc, body, *, nav_key=None, og_title=None, jsonld="", noindex=False):
    canon = SITE + path
    items = "".join(
        f'<li><a href="{h}"{" aria-current=" + chr(34) + "page" + chr(34) if h == nav_key else ""}>{t}</a></li>'
        for h, t in NAV)
    items += f'<li><a href="{REPO}" rel="noopener">GitHub<span class="vh"> (opens in a new tab)</span></a></li>'
    robots = '<meta name="robots" content="noindex">\n' if noindex else ""
    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>{e(title)}</title>
<meta name="description" content="{e(desc)}">
{robots}<link rel="canonical" href="{canon}">
<meta name="color-scheme" content="light dark">
<script>{BOOT}</script>
<meta name="theme-color" content="#F6F8FB" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#0B0F14" media="(prefers-color-scheme: dark)">
<meta property="og:type" content="website"><meta property="og:site_name" content="shangOS">
<meta property="og:title" content="{e(og_title or title)}"><meta property="og:description" content="{e(desc)}"><meta property="og:url" content="{canon}">
<meta property="og:image" content="{SITE}/assets/og.jpg"><meta property="og:image:width" content="1200"><meta property="og:image:height" content="630"><meta name="twitter:card" content="summary_large_image">
<link rel="icon" href="/assets/favicon.svg" type="image/svg+xml"><link rel="apple-touch-icon" href="/assets/apple-touch-icon.png">
<link rel="stylesheet" href="/assets/astra.css">
{jsonld}</head>
<body>
<a class="skip" href="#main">Skip to content</a>
<header class="site-header" id="hdr">
  <div class="wrap header-inner">
    <a class="brand" href="/" aria-label="shangOS, home"><i aria-hidden="true"></i>shangOS</a>
    <nav class="site-nav" aria-label="Main">
      <button class="menu-button" type="button" popovertarget="site-menu" aria-controls="site-menu"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M4 7h16M4 12h16M4 17h16"/></svg><span>Menu</span></button>
      <ul id="site-menu" class="site-menu" popover>{items}</ul>
    </nav>
    <div class="header-actions">
      <button class="icon-btn" id="theme" type="button" aria-label="Switch colour theme"><svg class="i-moon" viewBox="0 0 24 24" aria-hidden="true"><path d="M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z"/></svg><svg class="i-sun" viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg></button>
      <a class="btn btn--fill" href="{APK}" download>Download APK</a>
    </div>
  </div>
</header>
<main id="main">
{body}
</main>
<footer class="site-footer">
  <div class="wrap">
    <div class="footer-top">
      <div><a class="brand" href="/"><i aria-hidden="true"></i>shangOS</a><p class="small footer-note">A free home screen for Android TV and Google TV. Open source, no accounts, no ads, no trackers. This website sets no cookies.</p></div>
      <nav aria-label="Use it"><h2>Use it</h2><ul><li><a href="/setup/">Set up on your TV</a></li><li><a href="/guide/">User guide</a></li><li><a href="{REPO}/releases/latest" rel="noopener">Latest release</a></li></ul></nav>
      <nav aria-label="Trust it"><h2>Trust it</h2><ul><li><a href="/privacy/">Privacy</a></li><li><a href="/licenses/">Licences and credits</a></li><li><a href="/setup/#verify">Verify a download</a></li></ul></nav>
      <nav aria-label="Source"><h2>Source</h2><ul><li><a href="{REPO}" rel="noopener">GitHub</a></li><li><a href="{REPO}/issues" rel="noopener">Report a problem</a></li><li><a href="{REPO}/blob/main/CHANGELOG.md" rel="noopener">Changelog</a></li></ul></nav>
    </div>
    <div class="footer-bottom small"><span>&copy; shangOS contributors. MIT licence. Not affiliated with Google, Sony or any TV maker.</span><span>Its typeface is self-hosted: this site makes no third-party requests.</span></div>
  </div>
</footer>
<script src="/assets/astra.js" defer></script>
</body>
</html>
"""


def doc_page(path, key, title, desc, kicker, h1, lead, sections, extra_head=""):
    """sections: list of (id, heading, html). Builds the page header, the contents list and the sections."""
    toc = "".join(f'<li><a href="#{i}">{e(h)}</a></li>' for i, h, _ in sections)
    secs = "".join(f'<section id="{i}" aria-labelledby="{i}-h"><h2 id="{i}-h">{e(h)}</h2>{b}</section>' for i, h, b in sections)
    body = f"""<div class="wrap">
  <header class="page-head">
    <span class="kicker">{e(kicker)}</span>
    <h1 class="page-title">{h1}</h1>
    <p class="lead">{lead}</p>
    <nav class="subnav" aria-label="Documentation">
      <a href="/setup/"{' aria-current="page"' if key == "/setup/" else ""}>Set up</a>
      <a href="/guide/"{' aria-current="page"' if key == "/guide/" else ""}>Guide</a>
      <a href="/privacy/"{' aria-current="page"' if key == "/privacy/" else ""}>Privacy</a>
      <a href="/licenses/"{' aria-current="page"' if key == "/licenses/" else ""}>Licences</a>
    </nav>
  </header>
  <div class="doc">
    <div class="doc__body">{secs}</div>
    <details class="toc" open><summary>On this page</summary><nav aria-label="On this page"><h2 class="vh">On this page</h2><ol>{toc}</ol></nav></details>
  </div>
</div>"""
    return shell(path, title, desc, body, nav_key=key if key in dict(NAV) else "/setup/" if key == "/make-default-home/" else "/guide/" if key in ("/licenses/",) else key)


def table(head, rows, stack=True, caption=""):
    th = "".join(f"<th scope=\"col\">{h}</th>" for h in head)
    trs = "".join("<tr>" + "".join(f'<td data-label="{e(head[i])}">{c}</td>' for i, c in enumerate(r)) + "</tr>" for r in rows)
    cap = f"<caption>{caption}</caption>" if caption else ""
    return f'<div class="table-wrap{" table-wrap--stack" if stack else ""}"><table>{cap}<thead><tr>{th}</tr></thead><tbody>{trs}</tbody></table></div>'


# ------------------------------------------------------------------------------------------ pages
def page_home():
    body = (ROOT / "tools" / "site" / "home.html").read_text(encoding="utf-8")
    body = re.sub(r'(data-rel="version">)[^<]*', lambda m: m.group(1) + VERSION, body)
    body += "\n" + bench_section()
    preload = ('<link rel="preload" as="image" href="/assets/home-720.webp" type="image/webp" '
               'imagesrcset="/assets/home-720.webp 720w, /assets/home.webp 1280w" imagesizes="(min-width:1000px) 58vw, 100vw">\n')
    jsonld = ('<script type="application/ld+json">{"@context":"https://schema.org","@type":"SoftwareApplication","name":"shangOS",'
              '"applicationCategory":"MultimediaApplication","operatingSystem":"Android TV, Google TV (Android 12+)",'
              f'"offers":{{"@type":"Offer","price":"0","priceCurrency":"USD"}},"license":"https://opensource.org/license/mit","url":"{SITE}/"}}</script>\n')
    return shell("/", "shangOS: a home screen for Google TV that isn’t a storefront",
                 "shangOS is a free, open-source home screen for Android TV and Google TV. Your apps, widgets and wallpaper first. No ads, no recommendations, no trackers.",
                 body, nav_key="/", jsonld=preload + jsonld)

def brand_table():
    return table(["Your device", "Turn on Developer options", "Then open"], [
        ["Google TV Streamer, Chromecast with Google TV, onn., TCL, Hisense, Sony BRAVIA (Google TV)", "Settings, System, About, press <strong>Android TV OS build</strong> 7 times", "Settings, System, Developer options"],
        ["Sony BRAVIA (older Android TV), Philips, Sharp", "Settings, Device Preferences, About, press <strong>Build</strong> 7 times", "Settings, Device Preferences, Developer options"],
        ["Xiaomi Mi Box S, Mi TV Stick, Xiaomi TV", "Settings, Device Preferences, About, press <strong>Build</strong> 7 times", "Settings, Device Preferences, Developer options"],
        ["NVIDIA Shield TV", "Settings, Device Preferences, About, press <strong>Build</strong> 7 times", "Settings, Device Preferences, Developer options"],
    ], caption="Menu names change between firmware versions. If yours differ, search Settings for &ldquo;Build&rdquo; and &ldquo;Developer options&rdquo;.")


def page_setup():
    s = []
    s.append(("before", "Before you start", f"""
<p>You need an Android TV or Google TV on <strong>Android 12 or newer</strong>, a computer on the same Wi-Fi or network cable, and the TV remote. It takes about five minutes. It needs no root and replaces no firmware.</p>
<div class="callout" id="what-changes"><h3>What changes on your TV</h3><p>One app is installed, and it is set as the home screen. The TV&rsquo;s own home and setup apps are left switched on (on some Google TVs the TV cannot start without them). If you choose them, three optional permissions are granted (Up Next, Now Playing, recent apps) and the shangOS screen saver is selected. Nothing else is touched. HDMI, Chromecast, picture settings and Bluetooth remotes keep working.</p></div>
<p class="muted">Not for phones and tablets. Not tested on Fire TV.</p>"""))
    s.append(("debugging", "1. Turn on debugging on the TV", f"""
<ol class="steps">
<li><div><h3>Become a developer</h3><p>Find the build entry for your TV in the table below, and press OK on it seven times until a message says <em>You are now a developer</em>.</p>{brand_table()}</div></li>
<li><div><h3>Switch debugging on</h3><p>In Developer options, turn on <strong>USB debugging</strong>. Some TVs call it <strong>Network debugging</strong>. On Android 11 and newer you may see <strong>Wireless debugging</strong> instead; see <a href="#pairing">pairing</a> below.</p></div></li>
<li><div><h3>Allow your computer</h3><p>The first time the computer connects, the TV asks <em>Allow USB debugging?</em>. Choose <strong>Always allow from this computer</strong> and press OK. Look at the TV screen, not the computer.</p></div></li>
<li><div><h3>Find the TV&rsquo;s address (optional)</h3><p>The wizard usually finds the TV by itself. If it cannot, note the IP address under Settings, Network &amp; Internet, then your connection (for example <code>192.168.1.50</code>).</p></div></li>
</ol>"""))
    s.append(("wizard", "2. Run the setup wizard", f"""
<p>Open a terminal (macOS, Linux) or PowerShell (Windows), and run the line for your computer. No administrator rights are needed.</p>
{install_tabs("setup")}
<p>The wizard is five short steps. Move with the arrow keys (or <kbd>j</kbd>/<kbd>k</kbd>), choose with <kbd>Enter</kbd>, switch options with <kbd>Space</kbd>, go back with <kbd>Esc</kbd>, quit with <kbd>q</kbd>.</p>
<ol class="steps">
<li><div><h3>TV</h3><p>Lists TVs adb already knows, TVs announcing Wireless debugging on your network, and addresses you saved. Or type an address, or pair with a code. It checks the TV runs Android 12 or newer.</p></div></li>
<li><div><h3>Build</h3><p><strong>Standard</strong>, or <strong>Offline</strong> which has no internet permission at all (no weather, no remote posters, no update check).</p></div></li>
<li><div><h3>Options</h3><p>Optional permissions, making it the home screen, a faster compile, the screen saver, and <a href="#block-ads">ad and tracker blocking</a> (off unless you tick it).</p></div></li>
<li><div><h3>Review</h3><p>Shows the exact commands, then asks once.</p></div></li>
<li><div><h3>Install</h3><p>Downloads the release from GitHub, checks its SHA-256 against the published <code>SHA256SUMS</code>, installs it, and applies your options. Every command that changes the TV is printed first, on a line starting with <code>+</code>.</p></div></li>
</ol>
<h3>Without a menu</h3>
<p>For scripts and unattended installs, pass options. <code>--yes</code> (<code>-Yes</code> on Windows) takes every default and asks nothing.</p>
{tabs("flags", [
    ("mac", "macOS", term([("p", "curl -fsSL https://shangos.madusha.dev/setup.sh | bash -s -- --tv 192.168.1.50:5555 --variant offline --yes")], "Terminal")),
    ("linux", "Linux", term([("p", "curl -fsSL https://shangos.madusha.dev/setup.sh | bash -s -- --tv 192.168.1.50:5555 --variant offline --yes")], "Terminal")),
    ("windows", "Windows", term([("w", CMD_PS_ARGS + " -Tv 192.168.1.50:5555 -Variant offline -Yes")], "PowerShell")),
])}
{table(["Option", "Windows", "What it does"], [
    ["<code>--tv ADDRESS</code>", "<code>-Tv</code>", "The TV&rsquo;s address, with or without <code>:5555</code>."],
    ["<code>--variant release|offline</code>", "<code>-Variant</code>", "Standard (default) or Offline."],
    ["<code>--release v0.4.0</code>", "<code>-Release</code>", "A specific release instead of the latest."],
    ["<code>--apk FILE</code>", "<code>-Apk</code>", "Install an APK you already have."],
    ["<code>--no-home</code>, <code>--no-widgets</code>, <code>--no-aot</code>", "<code>-NoHome</code>, <code>-NoWidgets</code>, <code>-NoAot</code>", "Skip one step."],
    ["<code>--saver</code>", "<code>-Saver</code>", "Also use the shangOS screen saver."],
    ["<code>--block-ads</code>", "<code>-BlockAds</code>", "Also turn on ad and tracker blocking for the whole TV (<a href=\"#block-ads\">read the limits</a>)."],
    ["<code>--dns adguard|HOSTNAME|off</code>", "<code>-Dns</code>", "Only change the TV&rsquo;s Private DNS; no install."],
    ["<code>--status</code>", "<code>-Status</code>", "Show what is installed and what Home opens."],
    ["<code>--uninstall</code>", "<code>-Uninstall</code>", "Undo everything."],
    ["<code>--pair HOST:PORT --code 123456</code>", "<code>-Pair</code>, <code>-Code</code>", "Pair with a TV that shows a code."],
    ["<code>--plain</code>, <code>--no-color</code>", "<code>-Plain</code>, <code>-NoColor</code>", "No menus, or no colours."],
])}
<div class="callout" id="read-first"><h3>Read it before you run it</h3><p>It is a plain text script. The wizard only talks to GitHub (to download the release) and to your TV; the one exception is your own package manager, if you let it install adb.</p></div>
{tabs("read", [
    ("mac", "macOS", term([("p", "curl -fsSL -o setup.sh https://shangos.madusha.dev/setup.sh"), ("p", "less setup.sh"), ("p", "bash setup.sh")], "Terminal")),
    ("linux", "Linux", term([("p", "curl -fsSL -o setup.sh https://shangos.madusha.dev/setup.sh"), ("p", "less setup.sh"), ("p", "bash setup.sh")], "Terminal")),
    ("windows", "Windows", term([("w", PS_FETCH + " | Set-Content setup.ps1"), ("w", "notepad setup.ps1"), ("w", "powershell -ExecutionPolicy Bypass -File .\\setup.ps1")], "PowerShell")),
])}
<p><strong>No adb on your computer?</strong> The wizard offers to install it with your package manager (Homebrew, apt, dnf, pacman, zypper, or on Windows winget, Scoop or Chocolatey) and shows the command first. Or get <a href="https://developer.android.com/tools/releases/platform-tools" rel="noopener">platform-tools</a> from Google.</p>"""))
    s.append(("block-ads", "Optional: block ads and trackers on the whole TV", f"""
<p>shangOS itself shows no ads, but your other apps can. This optional step sets the TV&rsquo;s <strong>Private DNS</strong> (an Android setting since Android 9) to a server that refuses known ad and tracker domains. It applies to every app that uses the TV&rsquo;s normal DNS, and it does not touch shangOS.</p>
{dns_tabs("setup")}
<p>Or tick <em>Block ads and trackers</em> in the wizard&rsquo;s options, or pass <code>--block-ads</code> (<code>-BlockAds</code>) when installing. Choose <em>Use my own DNS hostname</em> in the wizard&rsquo;s menu for a NextDNS profile, your own AdGuard Home or a Pi-hole that speaks DNS-over-TLS. The wizard checks that the TV can still look up names afterwards, and puts the old setting back if it cannot.</p>
<h3>By hand</h3>
{term([("p", "adb shell settings put global private_dns_specifier dns.adguard-dns.com"), ("p", "adb shell settings put global private_dns_mode hostname")], "Turn it on")}
{term([("p", "adb shell settings put global private_dns_mode opportunistic")], "Turn it off again (back to the TV's default, called Automatic)")}
<h3>What to know first</h3>
{table(["Topic", "Details"], [
    ["Who sees what", "The DNS provider sees the names your TV looks up (for example <code>example.com</code>), though not the pages. Pick one you trust and read its privacy policy. The default here is AdGuard DNS (<code>dns.adguard-dns.com</code>), which blocks ads, trackers and known malicious domains."],
    ["It is system-wide", "Free streaming apps may show fewer ads, load slowly, or refuse to start when their ad servers do not answer. If that happens, turn it off."],
    ["Apps can skip it", "Apps that bring their own DNS, or a fixed one, ignore the TV&rsquo;s setting. Nothing on the TV can stop that without root."],
    ["Needs", "Android 9 or newer. The wizard checks that names still resolve after the change and undoes it if not; if the TV was offline when you set it, it cannot check."],
    ["Undo", "<code>--dns off</code> (<code>-Dns off</code>) puts back whatever the TV had before, or Automatic. Removing shangOS leaves it as it is, and offers to undo it."],
], stack=True)}
<div class="callout"><h3>For apps that skip the filter (advanced)</h3><p>The place to catch them is your router, not the TV. Run a filter on your own network (Pi-hole or AdGuard Home), send all DNS requests on port 53 to it, and block outgoing port 853 (DNS-over-TLS) so apps cannot use another server. DNS-over-HTTPS looks like ordinary web traffic, so it can only be stopped with a domain list of known servers. <strong>Do one or the other:</strong> blocking port 853 also blocks the Private DNS setting above, unless its server is on your own network.</p></div>"""))
    s.append(("pairing", "TVs that show a pairing code", f"""
<p>Newer Google TV builds can use <strong>Wireless debugging</strong>, which asks for a one-time pairing first.</p>
<ol class="steps">
<li><div><h3>Open the pairing box</h3><p>Developer options, Wireless debugging, <strong>Pair device with pairing code</strong>. The TV shows an address with a port, and a six-digit code. Keep that box open.</p></div></li>
<li><div><h3>Pair</h3><p>In the wizard choose <em>Pair with a code</em>, or run it yourself:</p>{tabs("pair", [
    ("mac", "macOS", term([("p", "adb pair 192.168.1.50:37123")], "Terminal")),
    ("linux", "Linux", term([("p", "adb pair 192.168.1.50:37123")], "Terminal")),
    ("windows", "Windows", term([("w", "adb pair 192.168.1.50:37123")], "PowerShell"))])}<p>Type the six-digit code when asked.</p></div></li>
<li><div><h3>Connect</h3><p>Close the box. The main Wireless debugging screen shows a <em>different</em> port. Use that one: <code>adb connect 192.168.1.50:41234</code>, or pick the TV in the wizard (it appears under &ldquo;Found on your network&rdquo;).</p></div></li>
</ol>"""))
    s.append(("manual", "Do it by hand with adb", f"""
<p>The wizard runs exactly these. Replace the address and the file name with yours.</p>
{term([("c", "# 1. connect, and accept the prompt on the TV"), ("p", "adb connect 192.168.1.50:5555"), ("c", "# 2. install the signed release"), ("p", "adb install -r shangos-v0.4.0-release.apk"), ("c", "# 3. make it the home screen"), ("p", "adb shell cmd package set-home-activity --user 0 dev.madusha.shangos/.MainActivity")], "adb")}
<p>Press Home on the remote. If the TV still opens its own launcher, that is normal on some Google TVs. Open shangOS from the app row, or choose &ldquo;Always&rdquo; if the TV asks which home to use. Do not switch the TV&rsquo;s own home or setup app off unless you have read <a href="#loop">the warning below</a>: on some Google TVs the TV then cannot start.</p>
<p>Optional permissions for Up Next, Now Playing and recent apps:</p>
{term([("p", "adb shell pm grant dev.madusha.shangos android.permission.READ_TV_LISTINGS"), ("p", "adb shell cmd notification allow_listener dev.madusha.shangos/dev.madusha.shangos.MediaListener"), ("p", "adb shell appops set dev.madusha.shangos GET_USAGE_STATS allow")], "adb")}"""))
    s.append(("undo", "Undo everything", f"""
<p>Run the wizard and choose <em>Remove shangOS</em>, or pass the uninstall option:</p>
{tabs("undo", [
    ("mac", "macOS", term([("p", "curl -fsSL https://shangos.madusha.dev/setup.sh | bash -s -- --uninstall")], "Terminal")),
    ("linux", "Linux", term([("p", "curl -fsSL https://shangos.madusha.dev/setup.sh | bash -s -- --uninstall")], "Terminal")),
    ("windows", "Windows", term([("w", CMD_PS_ARGS + " -Uninstall")], "PowerShell"))])}
<p>By hand, switch your TV&rsquo;s launcher back on <em>before</em> removing shangOS, so the TV always has a home screen:</p>
{term([("p", "adb shell pm enable --user 0 com.google.android.tvlauncher"), ("c", "# or com.google.android.apps.tv.launcherx on newer Google TV builds"), ("p", "adb uninstall dev.madusha.shangos")], "adb")}
<div class="callout callout--warn"><h3>Order matters</h3><p>Removing shangOS while the TV&rsquo;s own launcher is still switched off can leave the TV with no home screen. If that happens, run <code>adb shell pm enable --user 0 com.google.android.tvlauncher</code> from your computer.</p></div>"""))
    s.append(("loop", "If your TV loops after a restart", f"""
<div class="callout callout--warn"><h3>Some Google TVs cannot start without their own home or setup app</h3><p>Older versions of this wizard switched those off to make shangOS the home screen. On some Google TVs (a Sony Bravia, for one) that leaves the TV unable to start: a blank screen, a restart, and round again. Since 0.6 the wizard never switches the setup app off, leaves the TV&rsquo;s own home on unless you pass <code>--disable-stock</code>, and switches anything an older version turned off back on.</p></div>
<p><strong>If your TV is looping now:</strong></p>
<ol class="steps">
<li><div><h3>Switch the TV off at the wall</h3><p>Leave it off for 10 to 15 minutes, then switch it on again. Have your computer ready.</p></div></li>
<li><div><h3>Switch them back on as soon as the TV answers</h3><p>Each loop gives a short window. Keep trying until the commands go through:</p>
{term([("p", "adb connect 192.168.1.50:5555"), ("p", "adb shell pm enable com.google.android.apps.tv.launcherx"), ("p", "adb shell pm enable com.google.android.tungsten.setupwraith"), ("p", "adb shell pm enable com.google.android.tvlauncher")], "adb")}
<p>Some of these are not on your TV; the error for those is harmless.</p></div></li>
<li><div><h3>Then run the wizard again</h3><p>The current version leaves them on. If you set shangOS up with an older version and the TV is not looping, run the wizard once before the next restart: it switches them back on by itself.</p></div></li>
</ol>
<p>If shangOS itself crashes twice within five minutes, it stands aside and lets the TV&rsquo;s own home open, and tries again a few minutes later, so a broken build cannot hold the TV in a loop either.</p>"""))
    s.append(("verify", "Verify a download", f"""
<p>If you download the APK yourself, check it before installing. Put the APK and <code>SHA256SUMS</code> from the same release in one folder.</p>
{tabs("verify", [
    ("mac", "macOS", term([("p", "shasum -a 256 -c SHA256SUMS --ignore-missing"), ("p", "apksigner verify --print-certs shangos-v0.4.0-release.apk")], "Terminal")),
    ("linux", "Linux", term([("p", "sha256sum -c SHA256SUMS --ignore-missing"), ("p", "apksigner verify --print-certs shangos-v0.4.0-release.apk")], "Terminal")),
    ("windows", "Windows", term([("w", "(Get-FileHash .\\shangos-v0.4.0-release.apk -Algorithm SHA256).Hash"), ("c", "# compare with the line in SHA256SUMS"), ("w", "apksigner verify --print-certs shangos-v0.4.0-release.apk")], "PowerShell"))])}
<p><code>apksigner</code> is part of Android&rsquo;s build-tools. The certificate SHA-256 it prints must match the release notes on GitHub, and the one shown on the TV under Settings, Privacy, This build.</p>
<p>The release certificate SHA-256 is <code>e3016f29f53bc0f2dc90ab43a9096d8e47af1303398ca98615e69f2598baa1b7</code>. The install scripts check it themselves: a downloaded APK signed by another key is refused and deleted. <code>SHANGOS_ALLOW_ANY_CERT=1</code> skips that check for a development build you trust; <code>SHANGOS_CERT_SHA256</code> overrides the expected value.</p>"""))
    s.append(("troubleshooting", "If something goes wrong", table(["What you see", "What to do"], [
        ["<code>failed to connect</code>, or the TV is not listed", "The TV and computer must be on the same network, and debugging must be on. Wake the TV first. Try the address with <code>:5555</code>. On newer builds use Wireless debugging and <a href=\"#pairing\">pair</a>."],
        ["<code>unauthorized</code>", "Look at the TV. An <em>Allow USB debugging?</em> box is waiting: choose Always allow from this computer, then OK."],
        ["Home still opens the old launcher", "Some TVs insist on their own. shangOS leaves it on, because on some Google TVs the TV cannot start without it. Open shangOS from the app row. At your own risk, <code>--disable-stock</code> (<code>-DisableStock</code> on Windows) switches the launcher off after asking; read <a href=\"#loop\">the warning</a> first."],
        ["<code>INSTALL_FAILED_UPDATE_INCOMPATIBLE</code>", "The TV has shangOS signed with another key, for example a build you made yourself. Android will not update it in place. The wizard offers to remove the old one first; that clears shangOS&rsquo;s own settings only."],
        ["<code>INSTALL_FAILED_VERSION_DOWNGRADE</code>", "The TV has a newer version than the one you are installing. The wizard offers to downgrade."],
        ["No TV found by the wizard", "Some routers block the announcements that discovery uses. Give the address yourself: <code>--tv 192.168.1.50:5555</code>."],
        ["GitHub is rate-limiting", "Wait a few minutes, or download the APK from the <a href=\"" + LATEST + "\" rel=\"noopener\">release page</a> and pass it with <code>--apk</code>."],
        ["Windows: &ldquo;running scripts is disabled&rdquo;", "That applies to saved files only. The one-line command is not affected. For a saved copy, use <code>powershell -ExecutionPolicy Bypass -File .\\setup.ps1</code>."],
        ["Apps stopped loading after I turned on ad blocking", "Turn it off with <code>--dns off</code> (<code>-Dns off</code>). Some apps depend on the ad servers answering."],
        ["Colours or boxes look broken", "Use a modern terminal (Terminal, iTerm2, GNOME Terminal, Windows Terminal), or add <code>--plain</code> (<code>-Plain</code>) for plain text."],
    ])))
    return doc_page("/setup/", "/setup/", "Set up shangOS on your TV | shangOS",
                    "Put shangOS on Google TV or Android TV from a Mac, Linux or Windows computer: turn on debugging, run one command, follow the wizard. Reversible.",
                    "Set up", "Put shangOS on your TV",
                    "Turn on debugging, run one command on your computer, follow the wizard. About five minutes, and you can undo all of it.", s)


def page_default_home():
    """The page the first-run guide's QR code opens (SetupGuide.HOME_URL): make shangOS the Home screen."""
    s = []
    s.append(("tv", "On the TV", """
<p>Press the Home button after installing. Some TVs then ask which home app to use: choose <strong>shangOS</strong>, then <strong>Always</strong> if it offers that.</p>
<p>If it does not ask, open the TV&rsquo;s own settings and look for the home app. The name and place depend on the TV; common ones are <em>Settings, Apps, Default apps, Home app</em> and <em>Settings, Device Preferences, Home screen</em>. The row <strong>Home screen</strong> in shangOS&rsquo;s first-run guide, and in Settings, Setup guide, opens that screen when the TV has one.</p>
<p class="muted">Some Google TVs have no such choice. For those, use a computer, below.</p>"""))
    s.append(("computer", "From a computer", f"""
<p>The setup wizard makes shangOS the Home screen unless you untick that option (<code>--no-home</code> skips it). Run it again at any time; it keeps what is already installed. Turn on debugging on the TV first: <a href="/setup/#debugging">steps here</a>.</p>
{install_tabs("home")}
<h3>By hand, with adb</h3>
{term([("p", "adb shell cmd package set-home-activity --user 0 dev.madusha.shangos/.MainActivity")], "Make shangOS the Home screen")}
<p>Press Home on the remote to see it.</p>"""))
    s.append(("undo", "Undo it", """
<p>Nothing here is permanent. <code>setup.sh --uninstall</code> (<code>-Uninstall</code> on Windows) gives Home back to the TV&rsquo;s own launcher first, then removes shangOS. The TV&rsquo;s own home and setup apps are never switched off by default: on some Google TVs the TV cannot start without them.</p>"""))
    return doc_page("/make-default-home/", "/make-default-home/", "Make shangOS your Home screen",
                    "How to make shangOS the app the Home button opens on an Android TV or Google TV, and how to undo it.",
                    "Set up", "Make shangOS your <em>Home screen</em>",
                    "Three ways: on the TV, from a computer, or by hand with adb. Each is reversible.", s)


def page_guide():
    nx_042, nx_043, nx_045 = nx("0.4.2"), nx("0.4.3"), nx("0.4.5")
    nx_046, nx_050, nx_060 = nx("0.4.6"), nx("0.5.0"), nx("0.6.0")
    s = []
    s.append(("home", "The Home page", f"""
<p>Home opens with a greeting (set your name in Settings), the date, and your wallpaper. The row of app tiles sits below. The focused tile glows, the wallpaper tilts slightly as you move, and pressing OK opens the app out of its tile. The light behind the row takes the colour of the focused app (Settings, Room lighting turns it off).{nx_043}</p>
<p>The line under each app&rsquo;s name says when you last opened it. With Continue watching allowed in Privacy, it can say what you were in the middle of instead (&ldquo;Continue: &hellip; &middot; 18 min left&rdquo;), with the programme&rsquo;s artwork faded in behind the greeting.{nx_043}{nx_050} When you open an app and come back, focus is on that app&rsquo;s tile again.{nx_042}</p>
<p><strong>Two ways to arrange Home.</strong> Settings, Appearance, Home style (also in the first-run guide) chooses <strong>Widgets first</strong> (the greeting, your widgets and one row of apps) or <strong>Content first</strong> (what you were watching up front). Widgets first uses a 4 x 2 widget board with per-widget Small, Wide and Large sizes, plus the small app dock and page dots under it. In Content first the hero fills the screen with the focused programme, app or live media session, with Previous / Play-Pause / Next when the app offers them; it collapses to a compact title band while you browse the card rows and expands again at the top. Settings, Home, Home rows picks the <strong>Continue watching</strong> and <strong>Recently opened</strong> rows and their order; Apps always shows. With Recently opened off, recent apps follow programmes in Continue watching; with both on, Up and Down page between the rows. Settings, Appearance, Layout size chooses <strong>Compact</strong> (6 app tiles a row, 7 in the dock, packed widgets), <strong>Comfortable</strong> (5 and 6, balanced) or <strong>Cozy</strong> (4 and 5, smaller tiles with wide gaps and an airier widget board); app rows, the dock, the widget board and Content first cards all follow the same preset. The first-run guide starts with a language grid shown in each language&rsquo;s own name, then visual pickers for wallpaper, Home style, layout size, names, Home&rsquo;s apps, widgets and performance. Now Playing is one shared session across the Content first card and hero, the Now Playing widget and the top-bar Now Playing chip (Settings, Appearance; needs notification access).{nx_060}</p>
<p>The page switcher at the top moves between Home, Apps and Settings. The clock can be hidden. A small lock appears beside it while a VPN is on, and an amber crossed Wi-Fi when the TV is offline.{nx_050}</p>
<p>Bars, cards and menus are frosted glass: they show a blurred copy of your wallpaper behind them (Settings, Motion and sound, Frosted glass).{nx_050} After 20 quiet seconds the tab bar and clock fade back so the wallpaper has the room, and any key brings them back (Settings, Calm mode).{nx_050}</p>"""))
    s.append(("apps", "The Apps page", f"""
<p>Every installed app, including the ones the TV hides from its own list. The order is shared with the Home row. Hold OK on a tile to open its menu:</p>
<ul><li><strong>Open</strong> and <strong>Move to first position</strong>.</li><li><strong>Move to folder</strong>: pick an existing folder or <strong>New folder&hellip;</strong>. A folder tile shows a preview of up to four member apps; OK opens the folder panel, where Menu removes an app from the folder or opens its app menu. A folder&rsquo;s own menu renames it or deletes it, returning its apps to Home.</li><li><strong>Rename app</strong> sets a custom name (up to 40 characters) used everywhere in shangOS.</li><li><strong>Change tile picture</strong> picks a private custom picture for the app (16:9 crop, stored on the TV with no storage permission); <strong>Reset tile picture</strong> removes it. Custom pictures belong to each profile.</li><li><strong>Hide from Home</strong> keeps the app in Apps and takes it off the Home row.</li><li><strong>App info</strong> opens Android&rsquo;s page for the app.</li><li><strong>Uninstall</strong> asks Android to remove an app you installed; Android asks you to confirm. It is not offered for the TV&rsquo;s own apps.{nx_045}</li></ul>
<p><strong>Grab to move.</strong> Hold OK on a tile and it lifts. Move it with the d-pad and press OK to put it down; Back puts it down where it is. Put down without moving it, and the menu opens.{nx_045} Before 0.4.5 the menu has Move left and Move right instead.</p>
<p><strong>Search.</strong> The <strong>Search</strong> pill at the top right of the Apps page, and of the All apps panel below Home, opens the search overlay. The remote&rsquo;s Search key opens it from both All apps surfaces (the Apps tab, or Home when All apps is below Home). One field searches installed apps by name, custom name or package, Continue watching programmes from Watch Next (only when the TV grants the Watch Next listings permission), and the launcher&rsquo;s own Settings rows and quick actions such as Quick panel and Switch profile, ignoring case and accents. Results are grouped and ranked as you type; OK opens the app, resumes the programme, or opens the Settings screen or action, Menu opens an app&rsquo;s menu, and Back closes search and returns focus where you were.</p>"""))
    s.append(("folders", "Folders, names and tile pictures", """
<p>Hold OK on an app on Home or the Apps page and choose <strong>Move to folder</strong> to put it in an existing folder or a new one. A folder tile shows a preview of up to four member apps; OK opens the folder panel, where Menu removes an app from the folder or opens its app menu. A folder&rsquo;s own menu renames it or deletes it; deleting a folder returns its apps to Home. The Home layout holds up to 16 folders with names up to 24 characters, and grabbing a tile moves apps and folders together.</p>
<p><strong>Rename app</strong> gives any app a custom label (up to 40 characters) used on tiles, Home, the Apps page, search and widgets; package names stay as the internal key. <strong>Change tile picture</strong> opens the system picture picker: the chosen image is cropped to 16:9, re-encoded at most 640 pixels wide and stored only in the app&rsquo;s private storage (4 MB import cap, no storage permission, no network). <strong>Reset tile picture</strong> removes it, and uninstalling an app prunes its custom picture. Custom tile pictures belong to each profile; a backup saves the active profile's pictures.</p>"""))
    s.append(("widgets", "Widgets", """
<p>Widgets sit below the app row on Home. Press up and down to cycle them. Settings, Home widgets opens an editor where you can reorder and switch them off, with a live preview.</p>""" + table(["Widget", "Shows", "Needs"], [
        ["Up Next", "Items from your streaming apps&rsquo; Continue watching rows, and recently used apps. OK jumps into the programme.", "Optional: permission to read TV listings, and usage access for recent apps and Kids time limits."],
        ["Now Playing", "What is playing in Spotify, YouTube Music, Plex and similar apps: cover, progress and remote keys.", "Optional: notification access. Android needs it to see media sessions; no notification is read."],
        ["Control", "Tiles for Wi-Fi, picture mode, sound and Bluetooth remotes. Each opens the matching system screen.", "Nothing."],
        ["Inputs", "Your HDMI inputs and tuner, with the names your connected devices report.", "Nothing."],
        ["Weather", "Hourly and seven-day forecast for your chosen city, or the main city of your TV&rsquo;s time zone. Cached on the TV.", "Off until you turn it on. Uses the internet; see <a href=\"/privacy/\">Privacy</a>."],
    ])))
    s.append(("settings", "Settings", """
<p>Settings opens over a soft scrim so you see wallpaper changes as you make them. The sections (Appearance, Motion and sound, Home, Privacy, System) are listed down the left and each shows its rows on the right with help underneath; Down moves between sections, Right enters the rows, Left and Back return.{nx_060} On the bar at the top, Left and Right show the neighbouring page at once while the focus stays on the bar, and Down goes into the page.{nx_060}</p>""" + table(["Section", "What it does"], [
        *site_rows(),  # the Settings table is SettingsRows.java (the rows the app draws)
    ])))
    s.append(("wallpapers", "Wallpapers and your own photo", """
<p>Sixteen looks are included: Aurora, Veil, Horizon, Prism, Doha, Mountain Lake, Xinjiang, Iceland, Blue Sky Sea, Namibia and Swiss Alps are photographs from Pexels, used under the Pexels License (the photographers are credited in Settings, About, Licences, and in <code>NOTICE.md</code>). Hush, Slate, Dusk, Moss and Drift are calm fields made by shangOS (low contrast, no text), and a new install starts on Hush.</p>
<p><strong>Your own photo</strong> (from 0.4.5)<strong>:</strong> from a computer on the same network, with a copy of the repository, run <code>./shangos.sh wallpaper ~/photo.jpg</code>. The picture goes straight into shangOS&rsquo;s private storage over adb: no media permission, no Photos or cloud account, no network. It appears in Settings, Wallpaper as &ldquo;Your photo&rdquo;, and the screen saver shows it dimmed. <code>./shangos.sh wallpaper --remove</code> deletes it.</p>
<p>The screen saver (optional, in the setup wizard) shows your wallpaper, dimmed and drifting slowly, with a large clock that changes corner every few minutes, after your TV&rsquo;s own screen-saver delay. It stays still on the Light performance setting.</p>"""))
    s.append(("look", "Look and tile shapes", """
<p>Settings, Appearance, Look switches between <strong>Original</strong> (your wallpaper and glass) and <strong>OLED / Midnight</strong>: a pure black background with no wallpaper photo, dimmer glass and cards, near-black panels and a black screen saver with a still clock. Your saved wallpaper and photo are kept, so switching back restores them. Settings, Appearance, Tile shape sets the corners of app tiles: <strong>Soft</strong>, <strong>Standard</strong> (the default) or <strong>Squircle</strong>; it applies to Home, Apps, folders, search and Up Next cards, while Content first cards keep their own corner.</p>"""))
    s.append(("quick", "Quick panel and Movie night", """
<p>Press Menu on the remote or choose the sliders button at the top right to open the <strong>Quick panel</strong>. It lists only actions that work on this TV: Inputs (when HDMI inputs or a tuner are found), Screen saver settings, Movie night, Settings and Switch profile (when more than one profile exists or the current one is a Kid). There are no fake power, volume or sleep controls.</p>
<p><strong>Movie night</strong> is a session-only switch: it lays a static dim veil over the launcher, hides the whole top bar (tabs, Now Playing chip, profile button, status, clock, quick button and power) and turns off ambient wallpaper motion, room lighting and parallax, with no new animation or blur. Press Menu to open the Quick panel and end it; the top bar and effects return. A new launch starts with Movie night off.</p>"""))
    s.append(("backup", "Backup and restore", """
<p>Settings, System, Backup &amp; restore saves your settings, profiles, photo and custom tile pictures to one local ZIP file you choose through the system file picker, or restores one. No storage permission and no account or network is used. Backups contain whitelisted settings, the photo and custom tile pictures for installed apps; <strong>PINs, recent apps, weather and pinned-city caches, crash records, permission grants, What&rsquo;s new bookkeeping and the network activity receipt are excluded</strong>.</p>
<p>The backup file is a local ZIP you choose; it is <strong>not encrypted</strong>, so keep it private. To restore, choose a backup and confirm in the dialog; shangOS validates the file before changing anything. Format v1 caps the archive at 10 MB and 50 entries (64 KB settings, 16 KB manifest, 24 MB photo, 4 MB tile art), rejects unsafe or mismatched entries and newer-version backups, and restores atomically with a rollback copy and startup recovery. A failed restore leaves your settings and pictures unchanged, or asks for a restart when recovery is still needed. Backup format v1 is frozen for 1.0, so backups made by 0.9.1 and later keep restoring.</p>"""))
    s.append(("whats-new", "What's new after an update", """
<p>After shangOS is updated on an existing install, <strong>What&rsquo;s new</strong> shows this release&rsquo;s notes once, read from the changelog bundled in the APK (no network). Up and Down scroll; OK or Back closes and marks that version as seen. Fresh installs do not show it, and you can open the current notes any time from Settings, About, What&rsquo;s new.</p>"""))
    s.append(("performance", "Performance levels", """
<p>On first run shangOS looks at the TV&rsquo;s memory, processor and core count, and picks a level. Settings shows why, and you can change it.</p>""" + table(["Level", "What it means"], [
        ["Auto", "The level shangOS picked for this TV. The default."],
        ["Light", "Static wallpapers and no background drawing. For sticks with about 1 to 1.5 GB of RAM."],
        ["Balanced", "Gentle wallpaper motion and parallax."],
        ["Quality", "All lighting and motion effects, for TVs with plenty of headroom."],
    ])))
    s.append(("profiles", "Profiles, Kids mode and PINs", """
<p>Settings, System, Profile manages up to 8 adult and kid profiles. Each profile keeps its own Home style, order, hidden apps, folders, wallpaper, look, tile shape, app names, widgets, posters, Now Playing chip, All apps mode, sort, glass, greeting and calm setting; setup, performance, motion, sound, clock, privacy, language, recent apps and update check stay TV-wide. A profile button appears in the top bar when there is more than one profile or the current profile is a Kid, and Switch profile is also in the Quick panel and Profile settings.</p>
<p>Adults can add, rename and delete profiles, set or change a PIN for the current profile, choose a kid profile&rsquo;s allowed apps and choose <strong>Locked apps</strong> that ask for the current profile PIN before opening. PINs are 4 to 8 digits, stored only as a salted PBKDF2 hash, excluded from backups, and verified off the main thread with a cooldown after repeated wrong tries (5 tries lock for 30 seconds, doubling each further 5 up to 5 minutes; a force-stop resets it). Locked apps apply to adult profiles; kids are limited to their allowed apps. <strong>Kids limits</strong> (Settings, System, Kids limits) add a per-kid weekday and weekend allowance, a bedtime window and which days count as weekdays; when a kid runs out of time or bedtime starts, a lock screen blocks apps and a parent can unlock 15 more minutes with any adult profile&rsquo;s PIN. Limits count the TV&rsquo;s foreground time today from the same optional usage access (without it they stay off), and they cannot close an app that is already open.</p>
<p><strong>Kids mode is a launcher-level limit, not a system security boundary.</strong> Kids see only their allowed, non-hidden apps and can&rsquo;t open Settings, search, app menus, the Quick panel, change Home, use the power menu or switch profile without an adult PIN. Android, other launchers, TV settings or ADB can bypass it. Custom tile pictures belong to each profile, and recently opened apps are one TV-wide list filtered for each profile.</p>"""))
    s.append(("language", "Language", """
<p>Settings, Appearance, Language chooses <strong>System default</strong> (follows the TV&rsquo;s language), <strong>English</strong>, <strong>Sinhala</strong>, <strong>Tamil</strong>, <strong>Spanish</strong>, <strong>German</strong>, <strong>French</strong>, <strong>Portuguese (Brazil)</strong>, <strong>Indonesian</strong> or <strong>Italian</strong>. Sinhala and Tamil use bundled Noto Sans fonts; other languages use the bundled Inter. Debug builds also offer <strong>Pseudo (test)</strong>, an accented bracketed text layout test, and <strong>Pseudo RTL (test)</strong>, which mirrors the layout; release builds do not.</p>
<p>Eight translation catalogs are included (Sinhala, Tamil, Spanish, German, French, Portuguese (Brazil), Indonesian and Italian), AI-drafted and checked by automation against the English source (keys, placeholders, plurals, arrays and pseudo-locale layout). Native-speaker review is <strong>pending</strong> for every language and is not claimed; the status is recorded honestly in <code>docs/dev/TRANSLATIONS.md</code> in the source repository.</p>"""))
    s.append(("privacy", "Privacy controls", """
<p>One Settings screen shows the live state of everything that can touch the network.</p>
<ul><li><strong>Weather</strong> is off until you turn it on, and tells you what it will send before the first request.</li><li><strong>Remote posters</strong>: Off, Wi-Fi and Ethernet only, or Always.</li><li><strong>Check for updates</strong> is off by default; choosing Check now in Settings asks <code>api.github.com</code> for the latest release tag only and never downloads, installs or opens a browser.</li><li><strong>Offline mode</strong> stops the app&rsquo;s own network use at once, without reinstalling.</li><li><strong>Network activity</strong> shows a local receipt of recent attempts and outcomes: time, host, kind and outcome. No URLs, paths, bodies or tokens are stored; it is never uploaded, and Clear removes it.</li><li><strong>This build</strong> shows the SHA-256 fingerprint of the installed APK to compare with the release notes.</li></ul>
<p>For the full list see <a href="/privacy/">Privacy</a>.</p>"""))
    s.append(("updates", "Updates and removal", """
<p>shangOS does not update or install itself. Settings, Check for updates is off by default; if you choose Check now, it reads the latest release tag from <code>api.github.com</code> and says whether a newer version exists. It never downloads a file or opens a browser. New releases are signed with the same key, so you install them over the old one (run the setup wizard again, or <code>adb install -r</code>) and keep your order, name and wallpaper. To go back to your TV&rsquo;s launcher, see <a href="/setup/#undo">Undo</a>.</p>"""))
    s.append(("benchmarks", "Measure your own TV", f"""
<p>The numbers on the home page come from one TV. To measure yours, install shangOS (and, if you like, Luma TV) on it and run the benchmark from a copy of the <a href="{REPO}" rel="noopener">repository</a>. It runs each launcher in turn, with the same steps and the same wallpaper, and gives the TV&rsquo;s original Home back at the end.</p>
{term([("p", "tools/bench.sh -s 192.168.1.50:5555"), ("c", "# writes docs/data/bench.json: which TV, which versions, when, and every number")], "Repository folder")}
<p>The file is checked by <code>python3 tools/bench-json.py --check docs/data/bench.json</code>, and the release build publishes it next to the APKs. The method and what each number means are in <a href="{REPO}/blob/main/docs/MEASURING.md" rel="noopener">MEASURING.md</a>.</p>"""))
    s.append(("developers", "For developers", f"""
<p>shangOS is plain Java with no third-party libraries, one process and one activity. The architecture notes, the release process and the build and test scripts are in the repository.</p>
<ul><li><a href="{REPO}/blob/main/docs/dev/ARCHITECTURE.md" rel="noopener">Architecture</a></li><li><a href="{REPO}/blob/main/docs/dev/RELEASING.md" rel="noopener">Releasing</a></li><li><a href="{REPO}/blob/main/docs/TESTING.md" rel="noopener">Building and testing</a></li><li><a href="{REPO}/blob/main/docs/dev/SECURITY.md" rel="noopener">Security and threat model</a></li></ul>
<p>The repository&rsquo;s <code>tools/verify-claims.sh</code> (run by <code>tools/lint.sh</code>) checks the manifest permissions and components, the single network and preferences owners, the fixed API host paths, backup PIN exclusions and the privacy wording on this site and in the app. Backup v1 compatibility fixtures live in <code>test/fixtures/</code> and are pinned by <code>BackupFixtureTest</code>.</p>"""))
    return doc_page("/guide/", "/guide/", "User guide | shangOS",
                    "How to use shangOS with a TV remote: Home, Apps, widgets, Settings, wallpapers, performance levels and privacy controls.",
                    "User guide", "Using shangOS",
                    "Everything is reachable with the d-pad and OK. This is a tour of what is where.", s)


def page_privacy():
    s = []
    s.append(("network", "What can use the network", """
<p>Three features in the Standard build can open a network connection. All are under your control. Weather and the update check are off by default; remote posters default to Wi-Fi and Ethernet only and can be set to Off or Always. The Offline build has none.</p>""" + table(["Feature", "When", "What is sent, and to whom"], [
        ["Weather", "Only if you turn it on. Off by default.", "An HTTPS request to <code>api.open-meteo.com</code> with a coarse location (two decimals, about 1&nbsp;km) of the city you chose in setup or Settings (picked from a list built into the app, so choosing it sends nothing), or else the main city of your TV&rsquo;s time zone. It is never taken from GPS or looked up from your internet address. Open-Meteo sees the request and your internet address, as any website would."],
        ["Poster pictures", "Wi-Fi and Ethernet only, by default. You can set it to Off or Always.", "Streaming apps publish a poster address for their Continue watching items. shangOS fetches that picture from the address the app gave. It does not fetch from addresses on your home network."],
        ["Update check", "Only when you choose Check now in Settings. Off by default.", "An HTTPS request to <code>api.github.com</code> at one fixed path for this repository&rsquo;s latest release, reading only the release tag (such as <code>v1.2.3</code>) for version comparison. Nothing is downloaded, installed or opened in a browser, and no account, identifier or report is sent."],
    ]) + """
<div class="callout"><h3>Offline, two ways</h3><p><strong>Offline mode</strong> in Settings, Privacy stops the app&rsquo;s own network use immediately. The <strong>Offline build</strong> is compiled without the <code>INTERNET</code> permission, so Android itself refuses it any network access.</p></div>"""))
    s.append(("receipt", "Network activity receipt", """
<p>Settings, Privacy, Network activity lists recent attempts the app tried: the host, the kind of request, the time and the outcome (allowed, blocked, succeeded or failed; an allowed check and its later success or failure can be separate entries, and failed means no usable response arrived). It is a bounded local record of at most 30 recent entries and aggregate counts, kept only in the app&rsquo;s private storage on the TV. It never stores a URL path, query, request body, token or credential, is never uploaded, and is excluded from backups. <strong>Clear</strong> on that screen deletes all of it.</p>"""))
    s.append(("permissions", "Permissions it asks for", permissions_html()))
    s.append(("dns", "Ad blocking is separate", f"""
<p>The optional ad and tracker filter is a setting of your TV, not a feature of the app. shangOS does not look up or send any names itself. If you switch it on, the DNS provider you chose sees the domain names your TV looks up, for every app. See <a href="/setup/#block-ads">the setup page</a> for what to weigh first.</p>"""))
    s.append(("storage", "What is stored", """
<p>Your settings, profiles, app order, name, custom app names, folders, custom tile pictures, photo, cached pictures, the bounded network activity receipt and the last version seen in What&rsquo;s new live in the app&rsquo;s private storage on the TV. Cloud backup is switched off in the app&rsquo;s manifest (<code>allowBackup=false</code>). Uninstalling removes all of it.</p>
<p>There are no accounts, no analytics, no crash reporting and no identifiers. This website sets no cookies and loads nothing from other sites; the only thing it remembers, in your browser, is your theme choice.</p>"""))
    s.append(("profiles", "Profiles, Kids mode and PINs", """
<p>Profiles, Kids mode and PINs are managed in Settings, System, Profile and are <strong>launcher-level only</strong>: they limit what this launcher shows and opens, and are not a system security boundary. Android, other launchers, TV settings or ADB can bypass them. PINs are 4 to 8 digits stored as a salted PBKDF2 hash and are excluded from backups; the failed-attempt cooldown is kept only in process memory and resets on a force-stop.</p>
<p>Kids time limits (Settings, System, Kids limits) are per Kid profile: weekday and weekend allowance, bedtime with overnight windows, and a weekday mask. A full-screen lock blocks apps when the time is up or bedtime starts, and an adult PIN grants a short override. They need the optional usage access to count the TV&rsquo;s foreground time today; without it they stay off. They are launcher-level: an already-open app is not closed, and the override lives only in memory.</p>
<p>Each profile keeps its own Home style, order, hidden apps, folders, wallpaper, look, tile shape, icon pack, app names, widgets, posters, Now Playing chip, All apps mode, sort, glass, greeting, calm setting, Kid allowed apps, Locked apps and PIN hash. Custom tile pictures belong to each profile, and recently opened apps are one TV-wide list filtered for each profile (a Kid-opened app can appear in an adult&rsquo;s recent list; it is filtered for visibility per profile).</p>"""))
    s.append(("backup", "Backup and restore", """
<p>Settings, System, Backup &amp; restore can save your settings, profiles, photo and custom tile pictures to a local ZIP file you choose through the system file picker (no storage permission, no network). The file is <strong>not encrypted</strong>, so keep it private. PINs, recent apps, weather and pinned-city caches, crash records, permission grants, What&rsquo;s new bookkeeping and the network activity receipt are excluded from backups.</p>
<p>Restore validates the file, asks for confirmation and replaces settings and pictures atomically, with a rollback copy and startup recovery. Format v1 caps the archive at 10 MB and 50 entries (64 KB settings, 16 KB manifest, 24 MB photo, 4 MB tile art), rejects unsafe, mismatched or newer-version entries, and is frozen for 1.0; committed 0.9.1 and 0.9.4 fixtures check compatibility.</p>"""))
    s.append(("audit", "Check it yourself", f"""
<p>All network code is in one file, <code>Net.java</code>, and the repository&rsquo;s audit script fails if sockets or web views appear anywhere else. JSON is locked to the weather forecast on <code>api.open-meteo.com</code> and the single latest-release path on <code>api.github.com</code>. Settings holds all preferences in <code>Prefs.java</code>. The repository&rsquo;s <code>tools/verify-claims.sh</code> (part of <code>tools/lint.sh</code>) checks these claims, the exact permission and component lists, the fixed API host paths, backup PIN exclusions and the website and app privacy wording; <code>docs/dev/SECURITY.md</code> records the threat model and known limits.</p>
<p>To confirm you are running the build you think you are, open Settings, Privacy, This build on the TV and compare the SHA-256 fingerprint with the one in the release notes on <a href="{LATEST}" rel="noopener">GitHub</a>. This page mirrors the Privacy screen in the app.</p>"""))
    return doc_page("/privacy/", "/privacy/", "Privacy | shangOS",
                    "Exactly what shangOS sends over the network and when, which permissions it asks for, and what it stores. No accounts, analytics or trackers.",
                    "Privacy", "What shangOS sends, and when",
                    "No accounts, no analytics, no crash reports, no identifiers. Three optional features can use the internet, and the Offline build has none.", s)


def page_licenses():
    s = []
    s.append(("components", "What is in it", table(["Component", "From", "Licence", "Used for"], [
        ["shangOS", "madushas and contributors", "MIT", "The launcher itself."],
        ["Luma TV", "0xProbabillity", "MIT", "The project shangOS began as a fork of. Its licence notice is kept."],
        ["Pexels photographs", "Pexels photographers", "Pexels License", "The wallpapers (listed below)."],
        ["Open-Meteo", "Open-Meteo.com", "CC BY 4.0", "Weather forecasts, only if you turn Weather on."],
        ["IANA time zone database", "IANA", "Public domain", "Linking a time zone to a city for weather and sunrise when no city is chosen."],
        ["Inter", "The Inter Project Authors", "OFL-1.1", "The typeface of the launcher, bundled (Regular, Medium and SemiBold, subset to Latin). From 0.6.4; SemiBold from 0.8.4."],
        ["Atkinson Hyperlegible Next", "The Atkinson Hyperlegible Next Project Authors", "OFL-1.1", "The high-legibility alternative typeface, bundled (Regular and Medium)."],
        ["Noto Sans Sinhala", "The Noto Project Authors", "OFL-1.1", "The typeface for Sinhala, bundled (Regular, Medium and SemiBold, subset to Sinhala and Latin)."],
        ["Noto Sans Tamil", "The Noto Project Authors", "OFL-1.1", "The typeface for Tamil, bundled (Regular, Medium and SemiBold, subset to Tamil and Latin)."],
        ["GeoNames", "GeoNames contributors, via the all-the-cities package (MIT)", "CC BY 4.0", "The built-in list of about 23,000 cities for Settings, City. Nothing is looked up online."],
        ["Roboto", "Google", "Apache 2.0", "Letters in the TV banner image."],
    ]) + """
<p>shangOS contains no third-party Java libraries. The full texts are bundled in the app (Settings, About, Licences) and kept as <code>LICENSE</code> and <code>NOTICE.md</code> in the repository. The website uses the same Inter fonts; their OFL text is served at <a href="/assets/fonts/OFL.txt">/assets/fonts/OFL.txt</a>.</p>"""))
    s.append(("wallpapers", "Wallpapers", """
<p>Hush, Slate, Dusk, Moss and Drift were generated in code for this project by <code>artwork/calm_wallpapers.py</code> and are published under the MIT licence.</p>
<p>%d wallpaper photographs are from <a href="https://www.pexels.com" rel="noopener">Pexels</a>, used under the Pexels License (free for personal and commercial use):</p>""" % len(pexels_wallpapers()) + table(["Wallpaper", "Credit"], [[name, credit] for name, credit in pexels_wallpapers()]) + """
<p>&ldquo;Your photo&rdquo; is your own picture, stored only on the TV. The launcher icon and the TV banner were made for this project and are under the MIT licence.</p>"""))
    s.append(("trademarks", "Names, icons and screenshots", """
<p>The screenshots on this site are pictures of the shangOS interface on a real device, taken to show what the product looks like; the Home hero and tour capture use the debug build&rsquo;s neutral <code>--demo</code> mode with fictional sample apps, shows, city and music rather than a real install. Any product names, app names, icons or other artwork that appear belong to their owners and are shown under nominative fair use only: an app tile in a screenshot describes the shangOS screen, not the app, and is not an endorsement of it. shangOS is not affiliated with, sponsored by or endorsed by Google, Sony, or any TV, streaming or app maker. The wallpaper photographs visible in the screenshots are credited on this page and in the app (Settings, About, Licences).</p>"""))
    return doc_page("/licenses/", "/licenses/", "Licences and credits | shangOS",
                    "The licences and credits for shangOS: its MIT licence, the Luma TV project it began from, and the wallpapers and data it uses.",
                    "Credits", "Licences and credits",
                    "What is bundled or used, who made it, and under which licence. This mirrors Settings, About, Licences in the app.", s)


def page_404():
    body = """<div class="wrap lost"><div>
  <p class="code" aria-hidden="true">404</p>
  <h1 class="h2">That page is not here</h1>
  <p class="lead">The link may be old or mistyped. These are the places most people are looking for.</p>
  <div class="acts"><a class="btn btn--fill" href="/setup/">Set up your TV</a><a class="btn btn--line" href="/">Home</a><a class="btn btn--line" href="/guide/">User guide</a></div>
</div></div>"""
    return shell("/404.html", "Page not found | shangOS", "This page is not here. Try the setup guide or the home page.", body, noindex=True)

def outputs():
    pages = {"index.html": page_home(), "setup/index.html": page_setup(), "guide/index.html": page_guide(),
             "privacy/index.html": page_privacy(), "licenses/index.html": page_licenses(), "404.html": page_404(),
             "make-default-home/index.html": page_default_home()}
    pages["sitemap.xml"] = ('<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">\n'
                            + "".join(f"  <url><loc>{SITE}{u}</loc></url>\n" for u in ["/", "/setup/", "/guide/", "/privacy/", "/licenses/", "/make-default-home/"])
                            + "</urlset>\n")
    pages["robots.txt"] = f"User-agent: *\nAllow: /\nSitemap: {SITE}/sitemap.xml\n"
    pages["_headers"] = f"""/*
  Content-Security-Policy: default-src 'self'; script-src 'self' '{_boot_hash()}'; style-src 'self'; font-src 'self'; img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'
  X-Content-Type-Options: nosniff
  Referrer-Policy: strict-origin-when-cross-origin
  Permissions-Policy: camera=(), microphone=(), geolocation=(), interest-cohort=()
/assets/*
  Cache-Control: public, max-age=86400
"""
    return pages


def main():
    pages = outputs()
    if "--check" in sys.argv:  # CI: the committed pages must be what the generator makes from the committed data
        stale = [rel for rel, content in pages.items() if not (DOCS / rel).exists() or (DOCS / rel).read_text(encoding="utf-8") != content]
        if stale:
            sys.exit("out of date (run python3 tools/build-site.py and commit): " + ", ".join(stale))
        print("site is up to date")
        return
    for rel, content in pages.items():
        p = DOCS / rel
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(content, encoding="utf-8", newline="\n")
        print("wrote", rel, len(content.encode()) // 1024, "KB")


if __name__ == "__main__":
    main()
