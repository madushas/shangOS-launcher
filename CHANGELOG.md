# Changelog

## 1.0.3: Distinct layout sizes, a language-first guide and neutral screenshots
- **Layout sizes are truly distinct.** Compact stays densest (6 app tiles of 120 units a row and
  7 dock tiles); Comfortable balances (5 app tiles of 140, 6 dock tiles of 118); Cozy now uses
  smaller 4 x 120 app tiles and 5 x 96 dock tiles with wide gaps (116 units between app tiles,
  88 between dock tiles) and more space under each row, so it reads as airy instead of packed.
  Side margins, gaps and padding follow the size (40 / 48 / 64; 8 / 16 / 24; 12 / 16 / 20), and
  the widget board uses the same layout: Compact 214 x 170 cells with 8-unit gaps, Comfortable
  204 x 156 with 16-unit gaps, and Cozy 190 x 152 with 24-unit gaps and a lower top edge.
  Content first's shelf (8 / 7 / 5 columns of 96 / 112 / 96 tiles) and card widths follow the
  same preset.
- **The first-run guide starts with language and shows choices visually.** Language comes first
  in a grid of every language in its own name; after choosing, the guide continues at Welcome in
  the chosen language. The remaining steps use visual cards: wallpaper thumbnails, Home style
  miniatures, layout-size tile rows at the real column counts and spacing (6, 5 and 4), names and
  All apps previews, an icon grid for Home's apps, widget cards with glyphs and On/Off state, and
  performance cards.
- **Neutral demo screenshots.** The debug build's `--demo` mode now supplies fictional sample
  apps with locally drawn icons, four sample Up Next cards, a sample Now Playing track and a
  sample city, replacing the personal Home image that had reached the README, website hero and
  Open Graph card. The new Home screenshot was captured at 1920 x 1080 from `--demo` mode.
- **Readability.** Up Next cards use a stronger bottom scrim under the title and caption so text
  stays legible over bright artwork. New strings are translated in all eight catalogs.
- **Benchmark on the onn TV (1280x720, release 1.0.3):** launch median 559 ms, fully drawn 802 ms,
  idle PSS 44.7 MB, return to Home 102 ms, PSS after ten returns 53.0 MB, idle CPU 0.3 %, APK
  6.7 MB. The same matrix measured Google TV Home 1.0.1041211748 (launch 1,067 ms, idle PSS
  138.2 MB, return 131 ms) and Luma TV 2.8.1 (launch 642 ms, idle PSS 64.2 MB, return 89 ms).
  Differences from 1.0.2 are within run-to-run noise; see `docs/data/bench.json`.

## 1.0.2: Softer spacing and a visual setup guide
- **Cozy is now the airy size it promises.** Fewer, smaller tiles with generous negative space: 4 app
  tiles a row (3-unit gaps) on Home and 5 smaller dock tiles with roughly 96-unit gaps, while
  Compact stays the densest (6 a row, 7 in the dock) and Comfortable stays balanced (5 and 6).
  Content first's shelf follows: 96 x 54 tiles with fast 10-unit gaps at Compact, 112 x 63 with
  12-unit gaps at Comfortable, and 96 x 54 with wide 95-unit gaps at Cozy; smaller tiles now leave
  room for the description at every size.
- **Widgets first, tidied.** Up Next shows four tall cards in a 2 x 2 grid; Clock now carries
  weather, sun arc and moon at once, and Control carries Wi-Fi/Ethernet with storage and memory,
  replacing the separate System and Sun and Moon cards. The widget board packs widgets into its
  4 x 2 pages with per-widget Small/Wide/Large sizes, the now-playing card is compact when idle,
  page dots are centred with clear spacing, and FitText grows text boxes so labels do not clip at
  large text sizes.
- **The first-run guide shows instead of telling.** Wallpapers are a thumbnail grid you can see,
  Home style is two miniature Home previews, Layout size is three visual tile rows with real
  spacing, Names and All apps are preview cards, Home's apps are an icon grid with check marks,
  Widgets are visual cards with their glyph and size, and Performance is three bar cards. The
  guide's card behind the choices now draws behind the choices at its intended width.
- **Widget board follows the layout size.** Compact packs 210 x 160 widget cells with 8-unit
  gaps, Comfortable keeps 204 x 156 with 16-unit gaps, and Cozy uses smaller 192 x 144 cards with
  generous 32-unit gaps and a lower starting edge, matching the airy dock; widget previews in the
  editor and setup guide use the same geometry.
- **Content first polish.** Cards keep the wider 204-unit art at Comfortable, use 160-unit cards
  at Compact and smaller 176-unit cards with a wider 28-unit gap at Cozy; the action button stays
  visible when the hero compacts, and backdrop bitmaps stay capped at 1920 px.
- **Benchmark on the onn TV (1280x720, release 1.0.2):** launch median 550 ms, fully drawn 711 ms,
  idle PSS 45.4 MB, return to Home 97 ms, PSS after ten returns 48.0 MB, idle CPU 0.3 %. The same
  matrix measured Google TV Home 1.0.1041211748 and Luma TV 2.8.1 (`docs/data/bench.json`).
- **Documentation and site** regenerated; the version is 1.0.2 (38).

## 1.0.1: BoardPacker and performance
- **Widget first Home now uses the 4 x 2 BoardPacker grid.** Widgets pack into 204 x 156 cells
  with 16-unit gaps, filling holes instead of centring, so the first launch no longer shows a
  single centred card.
- **Return to Home is 3x faster** (108 ms vs 342 ms) by reusing the built Home instead of
  re-inflating it.
- **Memory after returns nearly halved** (49 MB vs 93 MB) by building the all-apps grid lazily.
- **Per-widget sizes** can now be stored (widget_sizes pref, backup-whitelisted).
- **Launch time improved** (487 ms vs 549 ms) with the release build under speed compilation.

## 1.0.0: Home for everyone
Work toward the 1.0 release; this is not a released version yet.
- **Search, name and PIN fixes.** OK in a search with no results brings the keyboard back, the name
  editor is the shared prompt anchored above the keyboard, and the PIN pad's digits stay
  left-to-right in a right-to-left layout. Launching a link now checks the intent's own package
  and its component's package as well as the caller's hint, so an allowed hint cannot open a
  locked app.
- **A calmer screen saver.** The clock is larger and the date and the product's name are a details column you can turn on or off (off by default: Settings, System, Show details). Against burn-in the column drifts a few units every minute and swaps side, and top with bottom, every half hour; with reduced motion only the swap moves it. The OLED look stays pure black.
- **A page dock and a clearer card focus.** The widget board's page dots sit in a quiet glass dock, and their widths come from pure `PageDock` (tested), which also mirrors the row in right-to-left layouts. A widget card's title lines now follow the card's own focus state, and a card's pivot follows its real height so a shorter or taller card lifts from its centre.
- **A widget grid that packs itself.** `BoardPacker` (pure, tested) places Home widgets on
  4 x 2 pages of 204 x 156 cells with 16-unit gaps, in small, wide and large sizes, filling holes
  left by a large card and always starting at the first column instead of centring a group.
- **Settings, rebuilt around what you are changing.** The sections are pills across the top and
  the rows fill the page without a box around them. The right column previews the focused row live
  (its wallpaper picture, title and sentence) and falls back to the section's own summary. The list
  and the preview split by weight, so the layout holds at every screen size and text size.
- **Calm wallpapers and a cleaner programme backdrop.** Home offers five calm shangOS-made
  wallpapers (Hush, Slate, Dusk, Moss, Drift) beside the eleven photographs and your photo, and a
  new install starts on Hush. Programme artwork in the Content first hero (and the Widgets first
  resume strip) is drawn on one opaque surface that fades only at the far edges, instead of a
  second semi-transparent photograph over the wallpaper. Settings schema 5 moves a saved photo
  index from 11 to 16, and older backups restore their photo to the same picture.
- **Kids limits with a lock screen.** Settings, System, Kids limits sets a weekday and weekend
  allowance, a bedtime window (overnight included) and the days that count as weekdays for each Kid
  profile. When a kid runs out of time or bedtime starts, one full-screen lock covers Home (tabs,
  quick panel, search and the profile button are unreachable and Back is ignored) and every app or
  programme launch is blocked; a parent unlocks 15 more minutes with any adult profile's PIN. It
  uses the existing optional usage access to count the TV's foreground time today (without it
  limits stay off) and is launcher-level: it cannot close an app already open (press Home to return
  to the lock). Overrides are process memory only.
- **Downloads are checked against the release key.** The install scripts (`shangos.sh`, `docs/setup.sh`
  and `docs/setup.ps1`) compare a downloaded APK's signing certificate with the published release
  fingerprint (`KNOWN_CERT_SHA256`) and refuse and delete a file signed by another key.
  `SHANGOS_CERT_SHA256` overrides the expected value and `SHANGOS_ALLOW_ANY_CERT=1` skips the check
  for a development build you trust.
- **Coming back to Home is a focus change, not a rebuild.** Pressing Home from another app used to tear
  Home down and inflate it again (hero, widget board, both grids), which cost about a third of a
  second and left the memory of every discarded hierarchy behind. `ReturnPolicy` (pure, tested) now
  decides when the built page can simply be reused: only a return to a Home that was never torn down,
  never Home pressed on Home (that still parks the widgets and returns to the first app). The all
  apps panel's grid is also built the first time the panel is opened instead of with every Home, so a
  return that never opens it does not pay for dozens of tiles. Measured on the benchmark TV
  (`tools/bench.sh`, QUICK=1): return to Home 99 ms (was 342), memory after ten returns 59.4 MB (was
  93.2), idle memory 52.4 MB (was 72.0).
- **Tooling you can check.** `tools/audit.sh`, `tools/baseline.sh` and `docs/MEASURING.md` are now
  tracked (the docs and `build.sh` already pointed at them), the scripts no longer use GNU-only shell
  features (CI parses them with macOS's bash 3.2; it does not build there), and `tools/format.sh
  --check` passes (it checks shell style always and Java style only with the formatter version the
  tree was written for). The site's typeface is self-hosted (no third-party
  request, matching its privacy page), CI runs the tool tests, QR, formatting, privacy and built-APK
  audit steps, and `tools/check-translations.py` guards future locale folders.
- **Icon packs.** Settings, Appearance, Icon pack lists installed ADW/Go/Nova-style packs with
  None/Clear. A pack restyles app icons on Home, the Apps grid, folders, search and the panel
  handle; custom tile pictures still win, and uninstalling the pack returns the built-in icons. The
  pack's own `appfilter.xml` and pictures are read with strict size, entry and name caps, from
  `res/xml` (compiled XML), `res/raw` or `assets`; no code is loaded, no file is written and no
  storage or network permission is used. The choice is per profile and included in backups (a
  restore on a TV without the pack falls back safely).
- **Accessibility and display comfort (1.0).** Focusable controls across the launcher's screens now
  say what they do to TalkBack: tabs name themselves (the current one says "selected"), Settings
  rows read their value or switch state, app tiles read their name and what OK and hold OK do
  (folders read their count, and a picked-up tile says it is moving), and the transport buttons,
  wallpaper cells, widgets, dialogs, PIN pad and search rows are labelled while their pictures and
  backdrops are hidden as decoration. A page change is announced once: a focused tab already
  reads its own new label, so the page name is not repeated, and every other way in (Back,
  overlays, Settings reload) announces it. Opened panels, the Kids lock, Movie night and a changed
  search result count are announced once too, never as a live region, so ticking clocks and
  weather do not talk over you. While a dialog is open its focus trap now also stops accessibility
  focus from reaching the page behind it, and closing it returns focus where it was. Appearance
  adds **High contrast** (solid panels, brighter text and edges, while tracks, meters and
  dividers keep their own alpha) and **Text size** (Normal, Large, Extra large), both global
  display-comfort settings that are backed up with their defaults and change colours and type
  only, with no extra blur or per-frame work; every text size goes through the one type-scale
  helper and the boxes that hold it grow with it. Layouts are start/end based for
  right-to-left (chevrons, switches, margins, text alignment, the D-pad order of the top bar and
  of grids and rails mirror), and a debug-only "Pseudo RTL (test)" language lets you check it
  without shipping an Arabic translation.
- **Languages (1.0).** The Language picker lists the shipped set: System default, English,
  Sinhala, Tamil, Spanish, German, French, Portuguese (Brazil), Indonesian and Italian (debug builds keep
  Pseudo and Pseudo RTL). Eight translation catalogs ship beside English, with every English key,
  placeholder, plural and array validated by `tools/check-translations.py`; they are AI-drafted
  and machine-checked, not native-reviewed, and `docs/dev/TRANSLATIONS.md` records the honest
  status (native-speaker review is pending for every language). Sinhala and Tamil UI text draws
  with bundled Noto Sans Sinhala and Noto Sans Tamil (OFL), while every other language keeps
  Inter.
- **Unified search (1.0).** The search overlay (the Search pill on the Apps page and the All apps
  panel, or the remote's Search key) now searches in one place: installed apps with their custom
  names, Continue watching programmes from Watch Next, and the launcher's Settings rows plus quick
  actions such as Quick panel and Switch profile. Results are grouped, ranked, de-duplicated and
  recycled as you type; OK launches the app, resumes the programme through the same Kids/lock
  launch guard, or opens the Settings screen/action, Menu opens an app's menu, and Back returns
  focus where you were. Typed only: no microphone permission.
- **Tile pictures stay with their profile.** Custom app tile pictures are stored per profile, so a
  Kid profile sees the built-in icon for an app a parent decorated instead of the adult's picture,
  and the in-memory art cache is dropped when you switch. Existing shared pictures are moved into
  an adult profile once (the active one when it is an adult), safely. A backup still uses format v1's flat tile entries and carries
  the active profile's pictures (switch profile and back up again for another one); restoring
  applies them to the backup's active profile and leaves other profiles' pictures alone.

## 0.9.4: Personal Home, Keep & Shine, Quiet Control, Open & Accountable
0.9.4 closes the 0.9 series. No new permission or library was added; the opt-in update check in
0.9.3 adds `api.github.com` as one optional network host beside weather and remote posters, and all
three stay under the privacy controls in Settings, Privacy.
- **Personal Home: folders, names and tile pictures.** Home and the Apps page can hold up to 16
  folders, created with **Move to folder**, **New folder…**, renamed or deleted from the folder's
  menu (deleting returns its apps to Home), with names up to 24 characters. A folder tile shows a
  2×2 preview of up to four members; OK opens the folder panel, where Menu removes an app or opens
  its app menu, and grabbing moves apps and folders together. **Rename app** gives any app a custom
  label up to 40 characters, used on tiles, Home, Apps, search, widgets and menus while packages stay
  the internal key. **Change tile picture** picks an image through the system file picker; it is
  cropped to 16:9, re-encoded at most 640 pixels wide and stored only in the app's private storage
  (4 MB import cap, no storage permission, no provider, no network), and **Reset tile picture**
  removes it. Uninstalling prunes it. Custom tile pictures are shared across profiles in 0.9;
  per-profile art is planned for 1.0.
- **Personal Home: Content first rows, compact hero, shared Now Playing and search.** Content first's
  card rows are configurable in Settings, Home, Home rows: **Continue watching** and **Recently
  opened** can be shown, hidden or swapped (Apps always shows; default Continue + Apps). Continue
  watching holds live Now Playing, Watch Next programmes and the inline access card; when Recently
  opened is off, recent apps follow programmes within the Continue row, and with both on Up and Down
  page between the rows. The hero collapses to a compact title band (source, title and meta only;
  description, action, transports and progress hidden) while browsing the card rows and expands
  again on the top row, the app shelf or the hero. One shared `NowPlayingSession` (no new service or
  permission) now feeds the Content first live card and hero takeover (Previous / Play-Pause / Next
  and a ticking progress line), the Now Playing widget and the new top-bar **Now Playing chip**
  (Settings, Appearance, on by default; needs notification access; hides with no title or for a Kid
  when the playing app is not allowed). The **All apps search overlay** opens from the Search pill
  on the Apps page and the All apps panel, or the remote's Search key from those All apps surfaces;
  it filters live by app name, custom label or package (case and accents ignored, ranked
  starts-with/word/substring/package), reuses the grid pool, launches with OK, opens the app menu
  with Menu, and returns focus on Back.
- **Keep & Shine: local backup and restore v1.** Settings, System, Backup & restore saves your
  whitelisted settings (including profiles, Home layout, folders, app names, look, tile shape,
  language, Kid allowed apps and Locked apps), your photo and custom tile pictures for installed
  apps to one local ZIP file chosen through the system file picker, or restores one; no storage
  permission and no network. PINs, recent apps, weather and pinned-city caches, crash records,
  permission grants, What's new bookkeeping and the network activity receipt are excluded; signing
  keys are never stored. The UI says plainly that the file **is not encrypted**. Format v1 caps the
  archive at 10 MB and 50 entries (64 KB settings, 16 KB manifest, 24 MB photo, 4 MB tile art),
  parses canonical percent-encoded settings, and rejects traversal, symlinks, duplicates, zip bombs,
  mismatched assets, malformed/newer formats and newer schemas. Restore validates and stages before
  asking; applying uses a unique transaction marker, a complete rollback copy, one verified prefs
  commit, a single editor and startup recovery before any UI or asset read (under `AssetGate`).
  A failed restore leaves settings and pictures unchanged, or reports honestly that a restart is
  needed. Format v1 is frozen for 1.0.
- **Keep & Shine: offline What's new.** `res/raw/changelog` is a byte-for-byte copy of
  `CHANGELOG.md` (checked by lint). After an existing install is updated, **What's new** shows the
  installed version's section once from that bundled resource (Home visible, setup not auto-showing,
  no overlay), scrolls with Up and Down, closes with OK or Back and marks the version seen; a fresh
  install records it silently. Settings, About, What's new reopens the current notes any time. No
  network or new key outside the excluded bookkeeping marker.
- **Keep & Shine: OLED / Midnight and tile shapes.** Settings, Appearance, Look switches between
  **Original** (wallpaper and glass unchanged) and **OLED / Midnight**: a pure black background
  without reading the wallpaper photo, dimmer glass, cards and widgets, near-black panels/overlays,
  no full-screen hero backdrop and a pure black screen saver with a still clock. The saved wallpaper
  and private photo stay on disk and return when you switch back. Settings, Appearance, Tile shape
  sets app-tile corners to **Soft** (×1.25), **Standard** (×1, the default; exact prior geometry) or
  **Squircle** (×1.375), rounded and clamped to half the shorter side, applied through `GridSpec` to
  Home, Apps, folders, search and Up Next cards; Content first cards keep their own 12-unit corner.
- **Quiet Control: Quick panel and Movie night.** The Quick panel (top-bar sliders button or Menu
  key) is one full-screen dark overlay listing only actions that work on the TV: Inputs when HDMI
  inputs or a tuner are found (reusing the Inputs widget chooser), Screen saver settings or honest
  guidance, Movie night, Settings, and Switch profile when available; there are no fake power,
  volume or sleep controls, and Kids cannot open it. **Movie night** is session-only (not persisted;
  a new Activity starts off): a static 65% black veil over the launcher, the whole top bar hidden
  (tabs, chip, profile button, status, clock, quick button and power), ambient wallpaper motion,
  room lighting and parallax off, with no new animation or blur. Menu opens the Quick panel while
  the bar is hidden; toggling off restores the bar and effects at once.
- **Quiet Control: profiles, Kids mode, PINs and app locks.** Up to 8 profiles (Adult or Kid; the
  default is "Me"). Each profile keeps its own Home style, order, hidden apps, folders, layout,
  wallpaper, look, tile shape, app names, widgets, posters, Now Playing chip, All apps mode, apps
  sort, glass and glass strength, greeting and calm setting, plus its own Kid allowlist, Locked apps
  and PIN hash; setup, performance, motion, sound, clock, ambient/stage, privacy, language, weather
  caches, recent apps and update check stay TV-wide. Schema 4 migrates 0.8.4 data in place into the
  first Adult profile with existing settings preserved. The top-bar profile button appears when
  there is more than one profile or the current profile is a Kid; Switch profile is also in Profile
  settings and the Quick panel. Switching profile applies the required PIN rules, stops the shared
  media session and recreates the Activity so no old focus, overlay or Kid wall survives. PINs are
  4 to 8 digits through an on-screen D-pad pad (no keyboard), stored only as a salted
  PBKDF2WithHmacSHA256 hash (16-byte salt, 32-byte hash, 10,000 to 600,000 iterations, default
  100,000; constant-time compare; hashing and verification off the main thread; malformed fails
  closed). After 5 wrong tries the pad cools down for 30 seconds, each further 5 doubles the wait
  up to 5 minutes; the throttle is process-memory only and force-stop resets it. PINs are excluded
  from backups. Locked apps ask for the current profile's PIN before opening (adult profiles only;
  no PIN shows where to set one). Kids see only allowed, non-hidden apps and cannot open Settings,
  search, app menus, the Quick panel, change Home, use the power menu or switch profile without an
  adult PIN. **Kids mode and PINs are launcher-level limits only, not a system security boundary**:
  Android, other launchers, TV settings or ADB can bypass them; custom tile pictures are shared
  across profiles and recent apps are one TV-wide list filtered for visibility per profile in 0.9.
- **Quiet Control: network activity receipt.** Settings, Privacy, Network activity shows a bounded
  local receipt of at most 30 recent entries plus 64 aggregate counters: host only (at most 80
  characters), kind (`IMAGE`/`JSON`/`OTHER`), outcome (allowed, blocked, succeeded, failed) and
  time. It never stores URL paths, queries, bodies, tokens or credentials, is never uploaded, is
  excluded from backups, and **Clear** deletes it all. `Lifecycle` wires `Prefs.recordNetReceipt` as
  `Net`'s recorder and clears it on destroy; a broken recorder never breaks a request.
- **Open & Accountable: strings, language and localization readiness.** Every user-visible string
  now lives in `res/values/strings.xml` (876 strings and 14 plurals) with section comments, aapt
  escaping rules, positional formats and plurals; `StringTable.java` is generated by
  `tools/strings-table.py`, the debug-only pseudo locale `res/values-en-rXA` by
  `tools/pseudo-strings.py`, and `tools/check-ui-strings.py --strict` scans every source file for
  hard-coded UI copy in `tools/lint.sh`. Settings, Appearance, Language offers **System default**
  (follows the TV) and **English**; debug builds add **Pseudo (test)** (`en-XA`) to test layouts.
  Dates and the clock follow the chosen locale. No machine-translated language packs are shipped;
  broad language packs are planned for 1.0.
- **Open & Accountable: opt-in update check, check only.** Settings, System, Check for updates is
  **off by default** (the third optional network feature). Choosing **Check now** opts in and asks
  `api.github.com` at the single fixed path `/repos/madushas/shangos-launcher/releases/latest`
  (no query, fragment or other host) for the latest release tag only: 48 KB response cap, strict
  bounded JSON reader returning only a validated `tag_name`, SemVer comparison (`ReleaseVersion`)
  with this build, and an honest result notice (newer available, up to date, or unavailable because
  off, offline build, Offline mode, network failure or unusable response). It **never downloads,
  installs or opens a browser** and there is no WebView, Intent, download manager, package installer
  or automatic check; Off/Turn off invalidates stale results. JSON hosts and paths are locked in
  `Net` to the Open-Meteo forecast path and this one GitHub path; redirects are re-checked on the
  same host/path policy. The attempt is recorded in the network activity receipt.
- **Content first polish, shared Now Playing and top chrome (included in 0.9).** The 0.8.4
  follow-ups are part of this release: Content first's hero source badge, bold SemiBold title,
  narrow description column and solid primary action; bright sentence-case row headings; tighter
  16:9 shelf tiles and calmer cards; real backdrops composed at screen resolution off the main
  thread and cross-faded; live Now Playing with the shared `NowPlayingSession`; and the two compact
  top-chrome pills (tabs left; chip, profile button, status, tabular clock, quick button and power
  right) anchored to the screen edges and sized by `ChromeLayout` at every layout size and preview
  width. The bundled subset Inter SemiBold face is the only new bundled asset.
- **Hardening: frozen backups and deterministic tests.** Backup v1 compatibility is pinned by
  committed real ZIP fixtures `test/fixtures/backup-v1-0.9.1.zip` (schema 3 legacy settings) and
  `backup-v1-0.9.4.zip` (schema 4 profiles, photo and tile art), regenerated only by
  `tools/make-backup-fixtures.py` and exercised by `BackupFixtureTest`: canonical archive/settings
  checks, legacy base keys mapping into the profile namespace, exact restored values, and crafted
  mutations (schema 5/newer format, injected PIN/excluded/unknown keys, traversal entries, truncated
  archives) rejected untouched. New seeded property tests (`PropertyCodecsTest`, fixed seeds, 150
  iterations) cover `Folders`, `AppNames`, `HomeLayout`/`HomeRows`, `BackupFormat` settings and
  manifest, `BackupArchive` names, `ReleaseVersion` and `Net` URL rules; `PropertyCapsTest` pins the
  image bounds and every backup/archive/tile-art cap, including a lazy zip-bomb stream. The new
  `docs/dev/SECURITY.md` records assets, trust boundaries, the exact permission/component matrix,
  residual risks and 1.0 items.
- **Hardening: verify-claims gate.** New tracked `tools/verify-claims.sh` runs inside
  `tools/lint.sh` and fails on drift: exact six manifest permissions and five components (with
  multiplicity, no receivers/aliases), `SharedPreferences` only in `Prefs`, sockets/WebView/URL
  opening only in `Net`, `JSON_HOSTS` exactly Open-Meteo and GitHub, the single GitHub latest path,
  exact `jsonPathAllowed` body, `UpdateCheck.LATEST_URL`, allowed host owners, no
  Intent/download/install/browser tokens in the update-check classes, `BackupFormat`/`ProfileKeys`
  PIN/exclusion rules, and the privacy claims in `README.md`, `tools/build-site.py`, the generated
  privacy page and `res/values/strings.xml`; it ends by running `tools/privacy-scan.sh`.
- **TV pass and benchmark (2026-12-21).** Checked on the same onn. Full HD Streaming Device
  (Android 14, 1280x720) with the debug 0.9.4/35 build installed over the existing 0.8.4/30
  install and then the release 0.9.4/35 build: upgrade/prefs migration to schema 4 kept Content
  first, order, recent apps, weather and wallpaper; What's new showed the 0.9.4 notes once; the
  top chrome, Content first, Search overlay, Home rows/compact hero, Now Playing chip/hero/card
  with live Spotify playback, profiles/PIN/Kids restrictions and switching, Quick panel/Movie
  night, OLED/Midnight and tile shapes (restoring Original/Aurora), Language/pseudo and back,
  live Check for updates (one request to `api.github.com`; up to date against the published 0.8.3
  tag; receipt host-only), Privacy/Network activity, and SAF backup plus restore (PINs excluded
  from the ZIP and preserved after restore) were all exercised. A What's new text-overflow bug
  found on the TV (notes drew below the panel over the hint) was fixed in `WhatsNew` with scroll
  clipping and rechecked. Details in `docs/dev/TV-CHECKS-0.9.4.md`. Release benchmark
  (`tools/bench.sh -s onntv.lan:5555 --perf light --out docs/data/bench.json`, release build,
  Performance Light as set on the TV, saved Content first Home with hero/poster loading):
  shangOS 0.9.4 - 101.4 MB idle PSS, 129.7 MB after 10 returns, 0.2 % idle CPU, 515 ms median
  first frame, 227 ms median return; Google TV Home 1.0.1041211748 - 129.7/133.6 MB, 0.2 %,
  992 ms, 132 ms; Luma TV 2.5 - 79.3/136.4 MB, 4.4 %, 622 ms, 132 ms. The website table is
  generated from this run.
- **TV follow-up pass (2026-12-22) and fixes.** The remaining TV checklist items were exercised
  on the same onn. Full HD Streaming Device (1280x720) on the installed 0.9.4/35 build (debug, so
  the debug-only Preview size row was available); the release 0.9.4/35 build was installed and
  checked on Home at the end: folder creation/moving/rename/delete and
  Remove from folder, app rename and its restore, custom tile picker via MiXplorer (16:9 crop,
  folder preview, persistence after restart, Reset), per-app locks and PIN gates from a tile,
  folder panel, search, Up Next and Now Playing, no-PIN guide notice, PIN cooldown (5 wrong tries
  -> "Too many tries. Wait 29s.", disabled input, doubling to 59 s, reopening during cooldown kept
  the wait, force-stop reset it, and the right PIN after cooldown launched once), Quick panel
  Screen saver notice with no Inputs row, Movie night from Quick panel/Menu and focus restore,
  both Home styles at Compact/Comfortable/Cozy, and debug 1080p/4K preview sizes. Two bugs found on
  the TV were fixed: at 1080p/4K the preview laid out at the TV's dp width (`Screen.designWidth`)
  so it filled only part of the screen and shifted the top chrome; `Screen`, `Ui`, `MainActivity`
  and `AmbientDream` now lay out at pixel width / 960 and scale down. Opening Settings directly
  on a row via `reopen_settings_row` could snap back to Appearance and lose focus because a
  focus-change event switched sections, and a pending last row could stay focused off-screen
  before first layout; `SettingsScreen`/`Navigator` now switch sections only on explicit Up/Down
  or click, restore the pending row after layout and reveal it. Details in
  `docs/dev/TV-CHECKS-0.9.4.md`.
- **Accessibility and responsive notes.** Every control stays reachable with the D-pad and OK; all
  new overlays (folder panel, search, Quick panel, profile switch, PIN pad, app checklists) trap
  focus, keep Back/cancel safe and restore focus to a live target. Copy is in string resources
  ready for translation and content descriptions are translated where present. A TalkBack pass,
  right-to-left layouts, a system text-size setting and a high-contrast mode remain 1.0 work.
- **Known limitations.** Broad language packs (only System default/English, debug pseudo), icon
  packs (deferred from 0.9), per-profile custom tile art and per-profile recent-app isolation are
  planned for 1.0; custom tile pictures are shared across profiles and recent apps are one TV-wide
  list filtered by visibility; Kids mode and PINs are launcher-level only (ADB, another launcher,
  TV settings or another home screen can bypass them; the PIN throttle resets on force-stop);
  backups are local, unencrypted copies that exclude PINs and the listed transient data; the Quick
  panel offers only actions that work on the TV (no fake power/volume/sleep controls). The 0.9.4 TV
  results and checklist are in `docs/dev/TV-CHECKS-0.9.4.md`, which records what was and was not
  exercised on the TV.
- **Off-device verification.** `./test/run.sh` (546 tests), `tools/lint.sh` (including
  `tools/verify-claims.sh` and the strict UI string check), `./build.sh debug`, `./build.sh release`
  and `./build.sh offline` (zero source warnings), `tools/privacy-scan.sh`, `./tools/audit.sh`, `git diff --check`,
  `python3 tools/build-site.py --check`, `python3 tools/tests/settings_rows_test.py`,
  `python3 tools/tests/strings_tools_test.py`, `python3 tools/tests/check_ui_strings_test.py`,
  `cmp -s CHANGELOG.md res/raw/changelog`, `python3 tools/pseudo-strings.py --check`,
  `python3 tools/strings-table.py --check` and `python3 tools/check-ui-strings.py --strict` pass.

## 0.8.4: a second Home, Content first
Verified off-device: `test/run.sh` (271 tests), `tools/lint.sh`, `tools/audit.sh`,
`./build.sh debug release offline` (zero source warnings) and `python3 tools/build-site.py --check`.
Checked on an onn. Full HD Streaming Device (Android 14, 1280x720) with the debug and release
builds: an update in place keeps Widgets first; the fresh-data guide's third step is "How should
Home look?" and setting Content first builds it; Settings switches both ways and hides the widgets
rows; Content first fills the screen with the focused app or card, its three layout sizes and both
All apps places keep clear of the tab bar and safe margin, the Allow access card asks and fills in
without a restart, and empty recents show the one line. Watch Next had no programmes on that TV at
first, so a programme's picture/Resume card was not seen on a TV then (its words and geometry are
unit-tested); the follow-up bullet below records the Free TV Watch Next check.
Every available Widgets first card fits on all three layout sizes and focuses with its hero line;
Sun and Moon's arc, phase and lit percentage and System's readings are right. No new permission,
host or library.
- **Home style.** Home can now be arranged two ways, chosen in the first-run guide (a new third
  step, "How should Home look?") or in Settings, Appearance, Home style. **Widgets first** is the
  Home of 0.8.3, unchanged and still the default for everyone who already has shangOS. **Content
  first** puts what you were watching up front: the focused programme's picture fills the screen
  (faded out to the left and downwards so the wallpaper keeps the text and rows readable), with its
  title, the episode and time left, a short description and a Resume button; under it your apps in
  one row, and under those Continue watching as 16:9 cards with a progress bar. Focus on an app
  shows what it has to resume, or when it was last opened; focus on a card shows that programme.
  Down on the cards slides to all apps, as before. Pictures use the existing poster rules (`Net`,
  Settings, Privacy); without them the wallpaper and the room light stay.
- The widgets, "Home layout" and the greeting belong to Widgets first: Settings hides their rows
  while Content first is chosen, and the guide's widgets step shows only the screen saver.
- **Widgets: rendering fixes.** Every widget built its own `Ui` from the pixel size of a design
  unit where the design width belongs, so its layout came out hundreds of times too large; the
  screen saver's clock had the same mistake. Widgets now share the launcher's `Ui`
  (`WidgetBoard.Host.ui()`), the screen saver passes 960. The timers of Control, System, Sun and
  Moon, Weather and Inputs stopped for good when a widget was told to start twice in a row (Home
  coming back while already active); they now ignore a repeated start. The moon drew every
  crescent as a half moon (a see-through paint over an opaque one) and used a software layer; the
  lit shape is now computed once per phase and size and drawn with no allocation.
- **Widgets: polish.** One title style on every card (`Widget.header`), one focus for the cards
  that are a single control (`Widget.cardFocus`: a small lift, the highlight with its hairline, the
  hero line, the sound; Weather had 22 for the radius where every other card has 24). Sun and Moon
  gets its day drawn along the arc in the sun's colour, a glow on the sun, and the phase on two
  lines instead of one clipped one. System's bars glide to a new value and turn amber when 90 %
  full. System and Sun and Moon now also tell the hero what they show.
- **Performance.** System read the storage (a file system call) and memory (a binder call) on the
  main thread every 30 seconds and while Home was built: it reads on the widgets' thread now.
  Widgets drew a new glass `Panel` (registered with `Frost`) each time they lost focus; the rest
  and highlight backgrounds are built once per card. Content first makes its big picture off the
  main thread and keeps the last three.
- **The numbers now (release build, Auto -> Light on the benchmarked TV).** On the onn. Full HD
  Streaming Device (`tools/bench.sh`, `docs/data/bench.json`): first frame after a restart 882 ms
  median (Luma TV 610 ms, Google TV Home 971 ms); return to Home 299 ms (Luma 148 ms, Google TV
  141 ms); 0.2 % of one core while idle on Home (Google TV 0.0 %, Luma 4.3 %); memory 55.4 MB
  idle and 107.6 MB after ten trips back to Home (Luma 60.1 MB / 130.7 MB, Google TV 146.9 MB /
  159.9 MB). The website's table is generated from this run.
- **Settings: Up from the first section no longer crashes with All apps below Home (fixed).**
  The tab bar has only Home and Settings when All apps is below Home, but the Settings screen still
  asked for tab index 2 (Settings only when the Apps tab exists). It now asks for the current
  page's tab, so Up from Appearance (or the first row of any Settings section) focuses Settings.
- **Content first: Continue watching fills in recent apps after programmes (fixed).** With any
  Watch Next programme present, the row showed programmes only, hiding apps opened from another
  home screen (including apps that do not publish Watch Next, such as SmartTube beta, CNN, CBSN,
  TuneIn and Sparkle TV). `WatchRail` now shows each programme first, then the apps used most
  recently (usage access when granted, else the apps opened from shangOS), up to its existing
  card limit and without repeating an app already shown; the Up Next widget shares the same
  `RecentApps` list. Checked on the TV: the Jellyfin programme card followed by SmartTube beta,
  Free TV, Sparkle TV and Radioline, with the rest scrolling into view. With Free TV also
  publishing its live playback to Android TV's Watch Next list (the sandbox Free TV app), its
  programme card ("Sunday Holy Mass - Sinhala", "Verbum TV · New") appeared first with its
  description and Watch action; OK reopened Free TV on that channel.
- **Content first polish, closer to the launcher prototype.** The hero now carries a small source
  app badge beside the app name, a bold title, a narrow two-line description column (360 units) and
  the smaller type steps for meta, description and button; its primary action is solid white at rest
  (`Theme.primaryFill`/`primaryInk`), with focus adding lift and shadow. The row titles ("Your
  apps", "Continue watching") are bright, bold, sentence case (`ContentHeading`), aligned to the
  track and clear of the focused lift; the app shelf uses smaller, tighter 16:9 tiles
  (`GridSpec.content` tile style: 112 x 63 and 12-unit gaps at Comfortable, seven columns, eight at
  Compact, five at Cozy) and Continue watching cards share the 12-unit
  `Metrics.CONTENT_RADIUS`; the bottom stack uses the space above the all apps handle without
  covering it. Checked on the TV at Comfortable, Compact and Cozy and with All apps on the Apps
  tab: no heading under a focused tile or card, hero clear of the tab bar, cards clear of the safe
  margin and handle; Cozy omits the description. 262 unit tests (including new shelf/clearance and
  primary-action contrast checks), lint and audit pass. No new permission, host or library.
- Code: `HomeLayout` is what `Pages` needs of a Home page; `HomePage` and the new `ContentHomePage`
  implement it. New `ContentHero`, `ContentHeading`, `WatchRail`, `ContentItem`, `ContentLayout`
  (pure geometry, shelf sizes and words, unit tested), `HomeStyle`, `Backdrop.wide`,
  `GridSpec.content` with its own tile style. `WatchNext` also reads the programme's short
  description. A new setup step id (11, shown third) and the settings row id `home-style`; every
  earlier id is unchanged.

- **Content first: live Now Playing, real backdrops, calmer cards and a cleaner edge-to-edge shelf
  (0.8.4 follow-up).** A live media session is now the first Content first card and a hero
  takeover with Previous / Play-Pause / Next and a ticking progress line; it uses the same
  `NowPlayingSession` reader (and `Playback` arithmetic) as the Now Playing widget, with
  `NowPlayingWidget` refactored onto it and no new permission or service. `ContentHomePage` starts
  focused on Continue watching / Now playing instead of an app tile; Down on the app shelf lands on
  the nearest card; Down/Up between the All apps panel and the Content first shelf keeps its own
  column count; shelf parallax and tile depth use the shelf's columns. A focused app with no
  banner now gets a cross-faded banner/tint backdrop and collapses the empty description band; the
  hero backdrop is composed at screen resolution off the main thread and cross-faded instead of
  blanking and upscaling a small bitmap, and its primary action has a distinct light-wallpaper
  focus fill. The app shelf uses cover-fitted banners with an icon placeholder, calm icon tints,
  always-on names and flat focus (no tilt, sheen, accent glow or room light). Watch cards get
  non-overlapping title/caption/bar geometry, a stronger bottom shade, an art zoom on focus, lift
  on every performance tier and placeholder art for posterless programmes; the access prompt is
  inline. The bundled Inter SemiBold face replaces fake-bold headings and the hero title. The
  persistent top chrome is now two compact full-height pills anchored to the left (tabs) and right
  (status, tabular clock and power) edges, responsive at every screen size and preview width, with
  concentric pill radii (`ChromeLayout`). Off-device gates: `test/run.sh` (271 tests), `tools/lint.sh`,
  `tools/audit.sh` and `./build.sh debug release offline` (zero source warnings) pass; this
  follow-up has not yet been checked on a TV.
  No new permission, host or library; the only new bundled asset is the subset Inter SemiBold font.

## 0.8.3: an idle Home is idle
Measured on the TV the benchmark was measured on (an onn. Full HD Streaming Device: 1.4 GB, 32-bit,
1280x720), 0.8.3 built as the release variant; 241 tests, `tools/lint.sh`, `tools/audit.sh` and
`./build.sh debug release offline` pass off-device.
- **Idle on Home no longer costs half a core (fixed).** The benchmark row "processor use while idle on
  Home" (47.3% of one core, against Google TV Home's 0.1% and Luma TV's 4.4%) was real and
  reproducible: 56 to 75% of one core, with the launcher drawing about 61 frames a second while
  nothing at all was happening. The cause was one animation: the chevron on the all-apps handle
  "bobbed" forever. It asked only whether the user left motion on (`Feedback.motion()` was the user's
  preference alone), so it ran even on the Light performance tier, whose contract is that nothing
  moves. `Feedback.motion()` now also asks the performance tier (`Performance.tier().animates()`), in
  the one place every animation already asks, so the Light tier animates nothing without each
  animation needing to know tiers exist. The bob itself is now bounded (three bobs, then it rests)
  instead of forever.
- **The numbers now.** On the benchmarked TV, at rest on Home, after a 25 second settle, over 10
  seconds: Light (what Auto picks on this stick), 0 frames drawn and 1.0% of one core — the same as
  with motion switched off today. Quality, the tier with a moving wallpaper, is heavy on purpose: 61%
  with motion on, 4.5% with it off. Auto still picks Light on this TV (32-bit, under 1.5 GB).
- Verified on the TV with `adb`: the 0.8.3 debug build installs in place over 0.8.2 (versionCode 29,
  same key), Home, Settings and the widget editor open as before, and the idle figures above are
  measured, not estimated. No new permission, host or library. The website's benchmark numbers for
  0.8.1 are from before this fix; re-measuring is `tools/bench.sh -s <TV>`.

## 0.8.2: app updates, overlays and a smaller Theme surface
No new permission, host or library. Verified off-device: `test/run.sh` 241 tests, `tools/lint.sh`,
`./build.sh debug release offline` and `tools/audit.sh` pass, `tools/privacy-scan.sh` is clean
(`tools/format.sh --check` still reports the pre-existing diffs of the newer shfmt and
google-java-format, unrelated to this change). On a TV: the 0.8.2 build (versionCode 28, the same
key) installed in place over 0.8.1 and opened, and Home was checked on a screenshot; Settings and
the widget editor were not re-checked this time because the TV was in use, and 0.8.1's TV checks
(`docs/dev/TV-CHECKS-0.8.1.md`) still apply. This is the first release cut from a tag (see
`docs/dev/RELEASING.md`); earlier versions were commits without one.
- **An app update with the same name and package now refreshes its tile.** `AppRepo.publish` compared only package and
  label, so a replaced app whose launcher activity changed kept the old component (and could fail its icon load), and an
  updated icon with an unchanged label never repainted the tile. The comparison now includes the activity class
  (`AppCache.differs`, tested) and a package-change broadcast always notifies the listener after clearing that app's
  pictures. A refresh that finds the list unchanged no longer builds a new list or rewrites the cache.
- **No more focus-listener leak in overlays.** Each `Overlays.open()` added a window-wide
  `OnGlobalFocusChangeListener` and never removed it; it is now stored and removed in `close()`.
- **The saved app list is read off the main thread.** `AppRepo` loads its cache on its own executor and publishes it on
  the main thread (previously `Files.readAllBytes` ran in the constructor during `onCreate`). The real list is still
  read immediately behind it; a first frame before the cache lands shows the skeleton.
- **Wallpaper photo updates are picked up on return.** `Wallpaper.restore()` always asks `update()`, which is a no-op
  while the variant and photo timestamp are unchanged, so a photo replaced or removed while another app was in front
  appears when Home returns.
- **First-run guide no longer offers "Your photo" when there is none.** It uses `Wallpaper.names(prefs)` (the same count
  as the picker). The Performance row/website copy now names the choices that exist: Auto, Quality or Light (Auto picks
  Light, Balanced or Quality for the TV).
- **One widget list, not five switches.** `WidgetCatalog` (pure, `WidgetCatalogTest`) holds every widget's id, title,
  glyph, description, width, growable flag and Inputs/network requirements. `WidgetBoard`, `WidgetEditor` and
  `SettingsPages` read it; `WidgetCatalog` is compiled by `test/run.sh`.
- **Colours and switches in one place.** `Theme` gains `white(alpha)`/`black(alpha)` and semantic tokens for the deeper
  scrim, full-screen panels, Settings shade, widget card fill/line, page dots, icon-stack disc, warning and widget art;
  raw screen colours were replaced across the UI. `tools/lint.sh` now rejects raw hex colours outside
  `Theme`/palette/art data classes. `Switch` holds the shared track, knob and slide used by Settings and the widget
  editor; `Ui.focus` sets the shared focusable/silent properties; Settings' `"clock"` side effect moved out of the
  renderer into `SettingsPages`.
- **CI gates and `tools/format.sh` fixed.** `tools/format.sh --write` now adds shfmt `-w` and
  google-java-format `-i` (before, it only printed the formatted text to the terminal). `shangos.sh`'s
  `cmd | grep -q` checks use process substitution (shellcheck SC2337);
  `tools/audit.sh`'s debug-extras check follows `DebugHooks.apply`; the three source deprecation warnings are gone
  (`AppOpsManager.checkOpNoThrow` where available, the API 35+ default edge-to-edge guarded with the deprecated call
  suppressed below 35). The warning check only counts warnings from `src/`, ignoring the compile-only annotation jar's
  Kotlin enum notices. The website's Settings table was regenerated (`python3 tools/build-site.py`).
- Tests: 241 (was 237): `AppCacheTest` one more, `WidgetCatalogTest` (3).

## 0.8.1: A better first run, a crash fixed
No new permission, host or library. Verified off-device only (a JDK against a stub `android.jar`); neither the guide's views nor the fixes nor the scripts' output have been run on a TV or in a real terminal, see "Check on a TV and in a terminal" below. 0.8.1 contains everything in 0.8.0 (below).
- **The app stopped opening after a crash (fixed).** If shangOS crashed twice within five minutes it hands Home to the TV's own launcher for a while (`CrashGuard`); but `onCreate` then returned early with nothing set up, and the next key event reached `onUserInteraction`, which dereferenced that nothing and crashed again, counting as another crash, so the app could not start again until five quiet minutes passed. Every Activity callback (`onResume`, `onPause`, `onUserInteraction`, `onNewIntent`, `onRequestPermissionsResult`, `onBackPressed`) now does nothing when `onCreate` stood aside. The first crash that tripped the guard is not known; see "Check on a TV" for how to find it.
- **The look: tvOS-like glass, with its values in one place** (`docs/dev/DESIGN.md`). Frosted glass over the wallpaper, 24-unit corners on tiles and glass, a white block for focus, tile tilt and highlight, Inter. The colours and corners that were written out in about 25 places are now `Theme.*` / `Metrics.*`, so the look changes in one place; `ThemeTest` (11 tests) holds contrast, that panels are nearly opaque and that no surface leans blue. Two earlier drafts of 0.8.1 (a violet one and a flat amber one) were dropped; the tile gloss, the icon-coloured shadow and the sweeping highlight are as in 0.8.0.
- **The screen saver, redone in the manner of an Apple TV one** (`AmbientDream`). Your wallpaper fills the screen, dimmed, and drifts very slowly (a 12 to 20 percent zoom with a small pan over 90 seconds, back and forth), under a soft vignette; a large, light clock with the date above it sits in one corner and changes corner every four minutes (fading out, moving, fading in), so no pixel holds a bright shape for long. It was a small clock that jumped to a random place every minute over a flat dim picture. On the Light performance tier, or when the TV's animations are off, the picture and the clock stay still and nothing fades. No new permission, no network. Look at it on a TV: see "The screen saver" in `docs/dev/TV-CHECKS-0.8.1.md`.
- **First-run guide, fixed and simplified.**
  - Back in a menu opened from a step (Wallpaper, Performance, Layout size, Names, All apps, Apps on Home, Widgets, Screen saver, Home layout) closes that menu and shows the step again; it used to close the whole guide, because a menu replaced the guide's screen and nothing brought it back (`Overlays.cancelFallback`).
  - No step shows Home through any more and no step previews anything: every step, and every menu or dialog opened from one, sits on the guide's own flat backdrop; menus and dialogs are nearly opaque (about 94%, was 82% over the blurred picture). Choices are words: the wallpaper by name, the layout size by name, the widgets as a list of names with a tick.
  - A new layout size, or All apps moved, no longer restarts Home in the middle of the guide (that made the guide vanish when it was opened again from Settings); Home starts over once, when the guide closes.
  - Last step, while shangOS is not yet the Home screen: a QR code for `https://shangos.madusha.dev/make-default-home` (a new page on the website: on the TV, from a computer, by hand with adb, and how to undo). The code is generated by `tools/qr-drawable.py` into `res/drawable/qr_home.xml` and `tools/tests/qr_drawable_test.py` reads it back (OpenCV) and compares it with the address; the page is made by `tools/build-site.py` (`docs/make-default-home/index.html` is included; run `python3 tools/build-site.py` to regenerate the rest).
- **The first-run guide has four new steps** (11 instead of 7), in this order: Welcome, Look, **Layout size**, **Names and All apps**, **Home apps**, **Widgets and screen saver**, Performance, Privacy, City, Permissions, Home. Every step still has Back and Skip; nothing is set unless you choose it.
  - *Layout size:* Compact, Comfortable or Cozy. Home starts again so the grid behind the guide is the real one, and the guide comes back on the same step on a first run. (Opened again from Settings, Setup guide, it does not reopen by itself, because only a first run does; you land on Home and open it again.)
  - *Names on tiles and All apps:* the same two settings as in Settings, Appearance and Home (All apps below Home or on its own tab; that one also restarts Home).
  - *Home apps:* pick the apps you open most from an A to Z list (OK adds or removes one); they come first, in the order you chose them. "Hide the others" takes every other app off Home (they stay in all apps). Choosing nothing changes nothing, and un-choosing everything puts the old order back. Home is rebuilt when the guide closes. The step only appears once the list of apps is known.
  - *Widgets and screen saver:* the widget editor, the Home layout (not shown while All apps is below Home) and the screen saver row, as in Settings.
- **Steps are data.** `SetupPlan` (pure, `SetupPlanTest`) holds the steps and their order; the number saved for an unfinished guide is a step id that never changes, so a guide left half-way on 0.8.0 resumes on the same step, and a step that is left out is passed over, never replayed. `SetupChoices` builds the new steps from `DisplaySettings`, `ScreenSaverSettings` and `WidgetEditor`, the same objects Settings uses; `HomePick` (pure, `HomePickTest`) turns the chosen apps into the saved order and hidden set.
- **The install scripts show a QR code for the website's setup guide** (`setup.sh` and `setup.ps1` 2.2): after "Done", and when no TV is found, so it can be opened on a phone while the TV is being set up. It is drawn black on white with block characters, so it reads on dark and light terminals; it appears only in a colour UTF-8 terminal and never when the script runs on flags. No `qrencode` and no new download: `tools/qr-art.py` draws it from the same QR the app shows (`res/drawable/qr_setup.xml`) and `--check` fails if the scripts drift (the art decodes to `https://shangos.madusha.dev/setup`).
- `MainActivity` (325 lines): the app list (`AppRepo`) is now created before the guide, because the guide looks apps up in it. `Navigator.refresh()` rebuilds Home when the guide closes.
- Tests: 237 (was 206): `SetupPlanTest` (9), `HomePickTest` (11), `ThemeTest` (11). `tools/tests/qr_art_test.py` (5), `tools/tests/qr_drawable_test.py` (4). Same 11 stub-jar failures as before; same 42 compiler warnings; lint passes.
- **Check on a TV and in a terminal (not run):** (1) clear the app's data, open it: the guide starts at Welcome and shows "1 of 11". (2) Layout size: change it; Home restarts at the new size and the guide is back on the same step. (3) Home apps: choose three, Done: Next goes on and Back keeps them; when the guide closes, Home's row starts with those three in that order; "Hide the others" On leaves only them. Un-choose all: the old order is back. (4) Widgets and screen saver: open the widget editor, Back: this step again. (5) Quit half-way (Home key), open again: the same step. (6) Skip setup at each step. (7) `bash setup.sh`, finish an install: the QR shows under "Done" and a phone opens the guide; `NO_COLOR=1`, `LANG=C` and a piped run show no QR; PowerShell in Windows Terminal likewise (`setup.ps1` was not run here at all). (8) Compact and Cozy: the longer step text fits. (9) The crash: with the TV's own launcher also installed, make shangOS crash on purpose twice in five minutes (debug build), then open it: the TV's launcher opens, shangOS does not crash again, and after five quiet minutes it opens normally. To find what first crashed, right after it happens: `adb logcat -b crash -d | tail -60` (no `grep`: the lines that name the cause do not contain the package name). (10) The guide on every step: Back in every menu returns to the step; no Home behind any step or menu; the Permissions list fits the card and the buttons stay inside the bottom margin; Layout size and All apps changed, then Done: Home starts over once. (11) The Home step, when shangOS is not Home: the QR opens `shangos.madusha.dev/make-default-home` on a phone (the page must be published first). (12) The look: Home, the tab bar, Settings, a menu, the dialogs and the wallpaper picker on a dark wallpaper and on Daybreak by day. (13) The screen saver: start it from the TV's screen saver settings (or `adb shell am start -a android.settings.DREAM_SETTINGS`): the picture drifts slowly without stepping, the clock is large and readable, it moves corner after four minutes, and any key ends it; on Light tier it is still.

## 0.8.0: Structure, then speed
No new setting except where noted, no new permission, host or library. What was built and what was only checked in an off-device build is spelled out here.
- **Verified here (a JDK against a stub `android.jar`, no device):** compiles with the same 42 deprecation warnings as 0.7.1 (none added); `test/run.sh` runs 206 tests, of which the same 11
  fail as before this work (`CrashGuardTest` and `FrostTest` need the real Android classes, not the stub jar); `tools/lint.sh` passes; `tools/tests/settings_rows_test.py` passes.
  **Not run, because it needs a TV:** everything below under "Check on a TV", including the tile pool, the new scroll behaviour for far jumps, and the Wallpaper split.
- **A title for the grid below Home (W6).** While the panel is up, the left of its header shows where the focus is and which app it is on: "37 of 142 · YouTube", in the same small, spaced
  style as the "Favourites" title above Home's row. It fades in and out with the grid, does not clip long names (one line, ellipsis) and is rewritten only when the focused app changes.
  The words come from `GridTitle` (pure, `GridTitleTest`). Cozy: the title sits on the capsule's row, so look at it there.
- **The grid keeps a few rows of tiles, not one per app (W3).** `TileGrid` makes as many rows of tiles as can be on screen plus the rows a held key can reach before the scroll catches up
  (`TileSlots.poolRows`: the visible rows, one more, and four ahead), and re-uses them as you scroll: a tile that leaves one edge is bound to the app that enters at the other (`AppTile.bind`).
  Real Android focus is kept (the focused tile is a real view). With 150 apps the grid used to hold 150 tiles; it now holds 45 on Comfortable (9 rows of 5), 54 on Compact (9 of 6) and 32 on Cozy (8 of 4), however many apps there are. The "about 3 rows" in the
  plan could not hold: the panel shows 3.35 rows on Comfortable (3.7 on Compact), so three rows would leave a gap at the edge, and a held key needs rows ahead of the scroll.
  - **Behaviour that changed:** End, Page Down from the top and any other jump of more than four rows first snaps the scroll to just short of the target and then glides the last rows
    (the old scroll glided the whole way, through tiles that now do not exist). A held Up or Down, Page Up and Down by one screen, and type to jump a few rows away glide as before.
  - **Move (grab) no longer remakes the tiles.** Each step rotates the list and binds again only the tiles between the two places. The order is saved once, when the tile is put down (OK or
    Back), the panel is paused or cleared; before, every step saved. If the launcher is killed in the middle of a move, that move is lost; every put-down is kept.
- **`AppPages` is gone (W2).** It was one class acting as the Home row, the Apps tab and the grid below Home, with flags (`quiet`, `owner`, `stage`, `stageLevel`, `tilesY`, `viewportH`) to say
  which. Now: `AppGrid` (scroll, rows, tiles; takes what it needs as constructor parameters), `HomePage` (greeting, hero, widgets and Home's row), `AppsPage` (the Apps tab), `Pages` (the facade
  `MainActivity` talks to), `GrabController` (pick up, move, put down; pure and tested with a fake grid), `GridSpec`, `Selection`. `AllApps` composes the stage from a `HomePage` and a panel `AppGrid`.
- **`MainActivity` is 322 lines (was 790) (W1).** Page switching and Back moved to `Navigator`; creating, resuming and tearing down to `Lifecycle`; the `Host` adapters to small link classes
  (`OverlayLink`, `WallpaperLink`, `DaylightLink`, `SetupLink`, `PagesLink`, `PickerLink`, `SettingsLink`; `BoardLink` was the first), and debug hooks to `DebugHooks`.
  - **Back is a table, not a method.** `BackPolicy.decide` takes a snapshot and returns one action; `BackPolicyTest` has a test for every row (19 tests). First match wins:
    1 a tile is picked up: put it down where it is · 2 Settings with a row focused: to the sections · 3 a dialog is open: ignored for a second after a system page, else closed ·
    4 any page but Home: Home · 5 Home, widgets past the first page: back to the first page · 6 Home, panel up: its grid to the top, then the panel down · 7 Home, grid scrolled: to the top ·
    8 Home, nothing to rewind: the Home tab. The order is the one of 0.7.1's `handleBack`; nothing changed for the user.
  - **Fixed on the way:** the old `onDestroy` could throw if the crash guard finished the Activity before the app list existed; it is guarded.
- **Settings is data (W4).** `SettingsRows` lists every row once (id, section, kind, label, when it shows) and `SettingsScreen` has one renderer for them; `SettingsPages` only says what each row
  shows and does. Rows are found by a stable id (`"glass-strength"`), not by a number that moved when a row was hidden, so a dialog that returns to Settings lands on the same row.
  `SettingsRowsTest` holds the list as 0.7.1 showed it (and fails if a row moves); `tools/settings_rows.py` reads the catalogue so `tools/build-site.py` builds the website's Settings table from it:
  the table cannot drift. **The website's table is now in the app's order and says "eleven looks"** (it said eight; the app has 11 wallpapers and "Your photo"). Run `python3 tools/build-site.py`
  and commit `docs/`; it could not be run here (see below).
- **`Wallpaper` is three classes (W5):** the picture and crossfade (`Wallpaper`, 569 lines, was 696), the lights (`WallpaperEffects`: ambient glides, `StageLight`, tint) and the follow-parallax
  (`WallpaperParallax`). Callers are unchanged and `dump()` prints the same text; nothing was meant to look different. Pending on a TV: `tools/jank-layers.sh` and `tools/jank-ab.sh`, before
  and after (see `docs/dev/TV-CHECKS-0.8.0.md`). If a number is worse, revert W5 on its own: it touches only those three files.
- **Not regressed (read, not run):** BoardLink, CalmScroll, Move in the app menu (`AppLauncher.menu(app, move)`, `moveFromMenu`, `pickUp`), `Glide.reveal` look-ahead and the Cozy chevron are as in 0.7.1.
- Tests: 206 (was 122): `BackPolicyTest`, `GrabControllerTest`, `TileGridTest`, `SettingsRowsTest`, `GridTitleTest`. `tools/lint.sh`: `MainActivity` under 400 lines, the W2 classes under 500, the rest under 700.
- Docs: `docs/dev/ARCHITECTURE.md` (new classes, the pool, Back, GrabController, Settings as data), `docs/dev/TV-CHECKS-0.8.0.md` (what to measure on a TV, with the commands),
  `AGENTS.md` (the new caps). The website's Wallpapers paragraph listed eight looks (Ember, Tide, Orchid, Glacier, Daybreak, Milky Way, Calm Sea) that the app does not have; `tools/build-site.py` now names the eleven it does have (the list in `NOTICE.md`, checked against `Wallpaper.LOOKS`). Regenerate `docs/`.
- **Check on a TV (none of this has run on a device):** (1) A held Down through 150 apps and a held Up back: no blank rows at the edges, the focus ring never jumps, the name under the focused tile
  is right. (2) End, then Home-key, Page Down: lands on the right tile with no flash. (3) Move: pick up, hold Right across a row boundary and down several rows, drop with OK, then again with Back,
  then check the order after a restart. (4) Home → down to the panel and back: the title reads "N of M · name" and changes with each tile. (5) Settings: open every section; use each dialog
  (name, wallpaper, weather city, Privacy, Licences) and Back out: focus returns to the row you came from. (6) Back from every state in the table above. (7) Wallpaper: all looks, StageLight
  colour on focus, parallax. (8) Cozy and Compact layouts. Numbers to take before and after: `[TO BE MEASURED ON TV]` in `docs/dev/TV-CHECKS-0.8.0.md`.

## 0.7.1: Move from the menu, scrolling that glides
- **Move is in every app's menu** (Menu key, or Hold OK and let go without moving): *Move* picks the tile up where it is; the arrows move it, OK puts it down, Back puts it
  down where it is. It is not offered while All apps is sorted A to Z or by recent use, which cannot be rearranged by hand. A short hint says how, once.
- **Fixed: the smooth scroll of 0.7.0 rarely ran.** Android's own scroll view jumps to a child that takes focus, which won over `Glide`. The grids now use `CalmScroll`, which leaves
  the moving to the page; a held key now chases the focused row, and half of the next row shows, so you can see where the list goes on.
- **Cozy:** the All apps handle no longer sits on the tile names: on Home it is a small chevron, and it becomes the full capsule (icons, name and count) once the panel is up.
- Code: the widget board's host left `AppPages` for `BoardLink` (`AppPages` 632 lines, was 692). No new tests: the changes need a real device.
- Still open (0.8, `PLAN-0.8.0.md`): moving a tile still makes the tiles again on each step (W3), a position counter in the grid, the structural splits.
- **Check on a TV:** Move from the menu on Home and in the grid (the tile lifts, arrows move it, OK drops it, Back drops it), a held Down in a long grid glides without jumps and stops cleanly at the
  last row, the Cozy chevron, and that the app menu still opens with the Menu key.

## 0.7.0: Couch-first Home and Apps
- **All apps below Home, now the default** (Settings, Appearance, All apps: *Below Home* or *Apps tab*; an existing choice is kept). Home is two panels
  on one stage and the Apps tab is gone. Down on Home's last row slides the stage up (320 ms, Home fades out) to the grid of every app, in the column you
  were in. Up on the grid's first row, or Back (which scrolls the grid to its top first), slides it down. Everything from the Apps tab works in the grid: sort,
  grab to move, Menu key, page keys, type to jump. While one panel is up the other cannot take focus (`AllApps`). The grid has no greeting: use Names on tiles: Always.
  Changing the setting restarts the launcher to rebuild the tab bar. Home layout (two rows) is hidden in this mode, which keeps one row and the widgets.
- **Look of Home (tvOS and macOS cues).** A glass capsule sits at the bottom edge of Home as the handle to the panel below: four overlapping round icons from the grid
  (`IconStack`, the first on top), "All apps · 142" and a chevron that bobs (turns up on the grid). It uses the same glass as the bars. On a dark wallpaper a soft
  floor under it keeps it readable. A small "Favourites" title heads Home's row, the way a tvOS shelf is titled (not shown on Cozy, where there is no room), and one
  side margin (`Metrics.INSET`) is shared by the rows and the title. The Cozy layout's names end 9 units below the capsule's top edge, so check it there.
- **The grid below Home is a window.** Its rows end cleanly at the top (under the capsule) and bottom edges instead of drawing over them, every name is shown (there is no
  greeting to say which app is focused), and the first two rows rise into place as the panel arrives (skipped when motion is off).
- **Buttery motion.** The slide between Home and all apps has depth: the grid's panel travels the whole way (460 ms, a long soft landing: `Motion.SHEET`), Home drifts a
  third of that while it fades, and the grid trails its panel and settles after it. Fades of whole panels, the first appearance of Home, menus and the Settings page are drawn
  from one cached layer for the length of the animation (`withLayer`), not re-composited every frame. Scrolling between rows chases the focused row (`Glide`): a held key bends the
  course instead of restarting a fixed move (the old stutter), and Back to the top uses it too. The All apps capsule settles in after Home, brightens and grows 5% while focus is
  on Home's row, and dims when it leaves. Only transforms and opacity move; all of it is skipped when motion is off (the Light level).
- **Names on tiles** (Settings, Appearance): *On focus* (as before, the default) or *Always*. Always shows every app's name under its tile, softly
  (72% opacity), and the focused one in full, so apps whose icon does not say the name can be read from the couch (`Metrics.nameAlpha`).
- **Home layout** (Settings, Appearance): *Widgets and one row* (the usual Home, the default) or *Two rows of apps*. Two rows have no room for the
  widget board, so they show the greeting and ten apps (twelve on Compact, eight on Cozy), placed as low as the safe margin allows (`Metrics.homeTilesY`). The widgets are
  kept and come back when you choose the first option; the Apps tab has every app either way.
- **Nothing important sits in the bottom 5% of the screen.** On Home the first row gets 12 units above it instead of 16 (Comfortable), so a tile's name
  ends at 513 of 540 instead of 517; Cozy's taller tiles take 4 (the name ended at 537), and Compact is unchanged. The Apps tab's scrolling area ends at
  513 instead of 530, so focus scrolls clear of the margin (`Metrics.SAFE`, `homeRowPad`, `appsViewportH`). Cozy's name still ends 12 units inside the margin because the
  tile is taller; the widget board above is fixed.
- **Getting around the Apps tab.** Page Up and Page Down (and Channel Up and Down on remotes that have them) move a screenful of rows. Holding Up or Down
  now moves two rows per step after about 8 repeats and three after about 20 (`GridJump`, pure and unit tested), instead of one row at a speed that made 150 apps
  a long hold. Holding Up on the top row stays in the grid; one press still leaves it for the widgets or the tab bar.
- **Type to jump.** On a keyboard (or a remote with one), pressing a letter or digit moves to the next app whose name starts with it, wrapping around;
  press it again for the next one (`GridJump.nextWithInitial`). Home and End go to the first and last app. Remote buttons are not affected.
- **The Menu key opens the focused app's menu** (open, first position, hide, App info, Uninstall), the same one that Hold OK opens after a tile is put down
  unmoved. The Android TV convention, and the guide's old promise.
- Tests: 122 (fourteen new: `GridJumpTest` 6, `MetricsTest` 4, `PrefsTest` 1, `GlideTest` 3). Two small classes left `AppPages` to keep it under 700 lines: `AppSkeleton` (the shimmering placeholder row) and `Rise`. VERSION 0.7.0 (versionCode 24).
- **Not done, on purpose:** grabbing a tile still rebuilds the tiles on each move (changing it blind could break the one gesture that works; it needs an on-TV
  measurement first), and the widget captions keep their sizes. See `PLAN-0.7.0.md`.
- **Not checked on a TV.** This build was compiled and unit tested off-device only. Please check, on each layout size: Home with two rows (hero clear of the
  top, nothing cut at the bottom), Names Always on a pale wallpaper, Page Up and Down and a long hold in Apps, the Menu key on a tile in Home and Apps, and Cozy
  with widgets, and All apps: Below Home (the slide, the header at the edge, Back, grab to move in the grid, opening an app and coming back).

## 0.6.9: One look, readable on any screen
- **Text follows the screen.** Every size is still a share of the screen's width, but two things were missing. Text now never drops below
  14 px (`Metrics.MIN_TEXT_PX`; at 720p the smallest label is exactly 14, so a TV like the onn stick changes nothing, while a smaller picture, such as
  854 px wide, no longer shrinks captions below readable). And when the TV's own *Display size* is set larger, or a screen simply has fewer dp
  across than the 960 an Android TV draws (`Metrics.textScale`), text grows with it, up to 15%, and never shrinks below the design. It is 1.0
  on an ordinary TV. Fixed-size boxes (a widget, a tile name) are sized for the normal text, which is why the growth stops at 15%.
- **A tile's name follows the tile.** It was 13.5 on every layout size; it is now 11.5 on Compact, 13.5 on Comfortable (unchanged) and 15 on Cozy, in
  half units, so names on wide tiles are not small and names on narrow ones still fit (`Metrics.labelSize`).
- **A type scale.** `Metrics.DISPLAY`, `TITLE`, `HEADING`, `BODY`, `CAPTION` and `MICRO` (34, 22, 18, 15, 13, 11): new text uses these instead of a
  number of its own. The dialogs and notices use them already; older screens keep their numbers until they are touched.
- **Glass strength** (Settings, Motion and sound, under Frosted glass): Soft, Medium or Deep. It changes how strongly the veil covers the blurred
  wallpaper (70%, 100% and 160% of the veil, never more opaque than 94% so a menu still shows some wallpaper), at no cost per frame and with no blur to redo, and shows at once. Medium is exactly the look of
  earlier versions. On Light, where there is no frosted glass, the row is hidden with the others.
- **The wallpaper picker answers focus like everything else.** Its two copies of the focus code are one method (`lift`) and its shadow follows the
  tile shadows (so `shangos.layers=shadow` reaches it too). The look is unchanged: a picture grows and rises like a tile.
- **Fixed (debug builds): `shangos.layers` did nothing on a cold start.** The switches were read only when the app was already running, so
  `tools/jank-layers.sh` right after an install changed nothing and logged nothing. They are now also read when the app starts
  (a second after it, because the tiles rise in for 0.7 s).
- **Up Next cards now have the same corners as the app tiles.** Its cards (recent apps, and Watch Next programmes) were clipped and framed with a
  radius of 12 while Home's tiles use 24, and the picture on an app card drew its own radius of 16, so the corners did not match and a
  sliver of the dark card colour showed between the two curves. Cards, their focus ring and the picture all use `Metrics.RADIUS` now.
- **One corner scale.** `Metrics` has `RADIUS` (tiles and card pictures), `CARD` (a widget, the tab bar, a panel, a text card: it was 22 in
  some places, 24 in others and 26 in one) and `CONTROL` (a row or picker cell: 12 or 14). Widgets, the tab bar and capsule, dialogs, Settings, the name and city
  panels, Privacy and Licences, and the widget editor use them. Small things inside a card (album art, the hero poster, switches) keep their own radius on purpose.
- **`BATCH=1` for `tools/jank-ab.sh` and `tools/jank-layers.sh`.** The key loop starts one `input` process per key press, and 60 of them back to
  back can use enough of a weak TV's CPU to make the launcher's frames late by themselves. `BATCH=1` sends the keys in one call. The default is
  unchanged, so earlier numbers stay comparable.
- **The website's results table puts shangOS first and lights the best number in each row** (marked in words for screen readers too, not only by
  colour); the other launchers' numbers are in a quieter grey. The best is whoever is lowest, and anything within about 10% of it is lit too (the page
  already calls smaller differences noise), so a row shangOS does not win lights the other launcher, and a near tie lights both.
- **Less text under the website's results table.** The two sentences per launcher became one line (the memory saving, which is the headline;
  start-up is in the table), and the fine print lost the repeated method details (they are in MEASURING.md).
- **The website no longer shows "Janky frames while moving around".** That row came from the share of late frames in a key loop that drew about 20
  frames per run, too few for the share to mean anything. `bench-json.py` also stops publishing `jank_pct` if `baseline.sh` still writes it. The
  debug tools (`FrameProbe`, `tools/jank-layers.sh`, `tools/jank-ab.sh`) stay. `jank-layers.sh` and `jank-ab.sh` now walk Home at a human pace for
  hundreds of frames (`LOOP=old` brings the old loop back) and `jank-layers.sh` checks for a debug build with `run-as`.
- **Rows answer focus the same way.** `Overlays.row` (menus, pickers, buttons) and `valueRow` (Settings, Privacy, Setup) had different focus
  fills, durations and curves, and only `valueRow` gave the focused row a shadow that popped in with no animation. Both now go through one
  `lift` (a 2% grow, 300 ms, the tiles' curve), use the theme's focus colour, and have no shadow of their own. Their heights are named
  (`Overlays.CHOICE_STRIDE`, `VALUE_H`) and the menu and city picker use them instead of a literal 46. The right-hand text of a value row is
  70% white instead of 60%. A focused row's parents no longer clip its 2% grow in About and the notice.
- **A notice is as tall as its message.** It was a fixed 440 x 260 box with a 140-tall text area, which clipped a long message and left a short one
  floating. It is now a column (title, message at 15, Done on the right), 460 wide and as tall as it needs.
- **About** reads a size larger (14 and 13 instead of 13 and 12) and a little brighter.
- Tests: 108 (seven new: `MetricsTest` 4, `FrostTest` 2, `PrefsTest` 1). VERSION 0.6.9 (versionCode 23).

## 0.6.8: Smoother frames and honest Settings
- **Full-screen wallpaper effects skip their long animations while focus is moving in a row.** Each D-pad move started a one-second slide of the
  whole wallpaper picture and its light, and a 700 ms cross-fade of up to four full-screen layers (stage light, dim). Moves less than 450 ms apart
  (`Pace`) now jump the wallpaper the few pixels at once and fade the stage light in 180 ms. A single move looks the same as before. This
  reduces repaint work during fast navigation, but it did not change the `baseline.sh` frame test on a Light-tier onn TV (27.8% late before and
  after), and turning every animation off did not either (`tools/jank-ab.sh`): in that test the late frames are not caused by motion.
- **Settings no longer offers switches that do nothing.** On a Light-performance TV, Living wallpaper, Room lighting and Frosted glass are off whatever is
  chosen, yet their switches were shown. They now appear only on Balanced and Quality, and the Performance row says so. Fluid motion stays: Light does not turn
  tile motion off, so it is the user's main lever on a weak TV.
- **Frame probe (debug builds).** `FrameProbe` and `FrameStats` log once a second how many frames were late and whether the main thread or the GPU
  was the cause: `adb logcat -s shangOS/frames`. Use it to see what is left, and to compare Light, Balanced and Quality.
- **Finding which layer is late (debug builds).** `Layers` switches the wallpaper, the tiles, the tiles' shadows and their rounded clipping off one at
  a time (`adb shell am start -n dev.madusha.shangos/.MainActivity --es shangos.layers wallpaper,shadow`). `tools/jank-layers.sh` runs the
  `baseline.sh` key loop for each and prints the late share and GPU time side by side; `tools/jank-ab.sh` compares normal against all animation off.
- Tests: 100. VERSION 0.6.8 (versionCode 22).

## 0.6.7: Project cleanup and R8 builds
- **R8 shrinking for release and offline builds.** `build.sh` runs R8 with `proguard-rules.pro` (shrink and optimise, no renaming, so crash reports
  stay readable). The aapt2 link step supplies the keep rules for manifest components. Debug still uses d8; `SHRINK=0` skips R8; a build-tools
  without R8 falls back to d8 with a note. `mapping.txt` is written to the build folder.
- **`androidx.annotation` as a compile-only jar in `libs/`** (see `libs/README.md`). `@WorkerThread`, `@MainThread`, `@NonNull` and `@Nullable`
  mark the blocking and main-thread-only calls (`Cities.of`, `WatchNext.query`, `PhotoStore.importFrom`, `WallpaperArt.compose`, `Wallpaper.load`,
  `PageMotion`). Nothing is packaged in the APK.
- **Fixed: Settings → Home could crash when an app is hidden.** The Hidden apps row was given the app list before it was created. The list is now built first.
- **Fixed: the parallax and tile depth assumed six tiles per row.** The default layout has five (Comfortable) and Cozy has four, so the wallpaper
  and the tiles leaned to one side. Both follow the layout size now (`Metrics.rowPosition`).
- **Fixed: `test/run.sh` did not compile.** `Prefs` named `Wallpaper`, which the unit tests cannot include. The schema 2 migration now keeps its own
  constant (a migration must not follow a list that grows). Added a test for it.
- **Fixed: the Home widgets row listed only four widgets.** It now also names Sun and Moon and System.
- **Size budget met again:** `MainActivity` was 829 lines against 800 and `Wallpaper` 701 against 700. The page entrance is now `PageMotion`, the
  picture fitting is `WallpaperArt`, and the photo copy is `PhotoStore.importFrom` (a picture over the size limit is refused and its partial copy deleted). `MAIN_MAX` is 790.
- **Removed dead code:** `Theme.ON`, `WidgetBoard.pageCount`, `Tint.isLight` (and its test), four unused locals in `SettingsPages`, an unused local in
  `Wallpaper.load`, an orphan Javadoc, and the `dalvik-exchange` fallback in `build.sh` (d8 has shipped with build-tools since 28).
- **Tidied:** the manifest's checked-in version now matches `VERSION`, the Now Playing comment sits above its service, `SettingsPages` uses `Prefs`
  key constants, `AppRepo.TRIM_BACKGROUND` names the trim level that was a bare `40`, `Devices` now has a JUnit test in `test/` that CI runs
  (it was a stand-alone program in `tools/`).

## 0.6.6: Benchmarks state the performance choice they measured
- **`tools/bench.sh` needs no environment variables.** It makes each launcher the default Home and compiles it first (`SET_HOME=1`,
  `COMPILE=speed`, now the script's own defaults), and it puts the TV's Home back when it finishes.
- **`--perf auto|light|quality`** says which Performance you set in shangOS's Settings (Motion and sound, Performance) before the run. The
  script does not change it: a release build cannot be changed over adb. The script asks you to set it and waits for Enter. The report
  records the setting and the tier it gives on this TV.
- **Auto is predicted, not read.** On a TV with 1.4 GB of RAM and a 32-bit system, Auto gives the Light tier, where the living wallpaper and
  frosted glass are off. The script works out the tier from the TV's RAM, cores, bitness and low-RAM flag, with the rules the app uses.
- **Why this matters:** a run on Balanced or Quality measures the living effects, so it can show a higher idle CPU. Before this change the
  report did not say which setting ran.
- Tests: 93. VERSION 0.6.6 (versionCode 20).

## 0.6.5: An interactive wizard, and build checks that catch what slipped
- **The shangos.sh wizard is a real menu now.** Up and Down move, Enter chooses, number keys jump, and q goes to the last item (usually Quit).
  Yes/no questions toggle with Left and Right (or type y or n), and Enter confirms the highlighted answer. The cursor is restored when the
  wizard exits, however it exits. Without a terminal (a pipe, TERM=dumb, or SHANGOS_PLAIN=1) every question falls back to typed numbers and y/n.
- The shared TUI code lives in `tools/tui.sh` and is copied into `shangos.sh` by `tools/inline-tui.py`; lint fails if the copy drifts.
- `tools/tests/tui_test.py` drives the menus in a real pseudo-terminal with arrow keys: 12 checks.
- `tools/check-strings.py` applies the aapt rules to the string resources (escaped apostrophes and quotes, escaped ampersands). It would have
  caught the strings.xml error before a build. Lint runs it.
- `docs/setup.sh` already had arrow-key menus; its menu was checked in the same pseudo-terminal harness.
- VERSION 0.6.5 (versionCode 19).


## 0.6.4 (fourth build): the power button opens the TV's power dialog
- The power button opens the TV's own power dialog (restart, power off and whatever the TV offers), which asks for its own confirmation.
  shangOS does not restart or switch off the TV itself any more.
- That needs an optional accessibility service, **shangOS power button**, turned on in Settings, Accessibility. It is off until you turn it
  on. It has no access to the screen's content and handles no events; the privacy page lists it. Until it is on, the button explains how.
- `./shangos.sh restart` and `shutdown` are removed, for the same reason.
- Tests: 93. VERSION 0.6.4 (versionCode 18).

## 0.6.4 (third build): status bar, focus colour, power
- **Status bar is smaller than the tabs**: 36 units against the tabs' 40, with a 16-unit clock.
- **The new cards no longer turn into a white box on focus.** Sun and Moon and System now use the same translucent highlight as the Weather
  card, so their text stays readable.
- **Power button** at the right end of the status bar. OK opens Restart or Shut down, then asks again before it acts. Android does not let a
  normal app restart or power off a TV (the REBOOT permission is for system apps only), so on most TVs the launcher says so and points to the
  remote's power button and to `./shangos.sh restart` or `./shangos.sh shutdown`, which run over adb after a confirmation. On a TV where the
  launcher is a privileged system app the buttons act directly. Nothing is changed unless the TV accepts.
- Focus moves Settings tab, then Right to the power button; Left returns to the Settings tab.
- Tests: 93.

## 0.6.4 (second build): fixes from the first TV test
- **Status capsule** sizes to the icons and the time it holds, and sits on the right, clear of the tab bar. Before it was a fixed width and
  overlapped the tabs.
- **Pages fill the row.** Sun and Moon and System share any spare width (up to 560 each), and the group is centred. A card that is off (Weather
  when offline, say) no longer leaves a gap: the cards left take the space.
- **Focus moves across all pages.** Sun and Moon and System are focusable as whole cards, so a page with no buttons can still be left with
  Left or Right.
- Tests: 93 (fitting rule, unit tested as `CardFit`).

## 0.6.4: Website port, a bundled typeface, a status capsule, two new widgets
- **Website**: the new design (Astra) is ported into `tools/build-site.py`: one header with a menu, the theme choice, the Download button, the
  footer, a strict Content-Security-Policy (`docs/_headers`, with the hash of the one inline script), and the new home page. The version on
  the site comes from `VERSION`. The setup, guide, privacy and licence pages keep their content and now use the new look.
- **Typeface**: Inter (Regular and Medium, Latin, about 83 KB each) is bundled, so every TV draws the same letters. It is credited in Settings,
  Licences and `NOTICE.md`. If the font cannot be read, the system face is used.
- **Status capsule**: the clock and its status icons (network, VPN, muted) share one frosted panel at the top right, the height of the tab
  bar. Calm mode fades the panel as a whole.
- **Sun and Moon** widget: where the sun is between today's sunrise and sunset (the chosen city, else the time zone's), the two times, and
  the moon's phase with its lit part. Computed on the TV; no permission, no network.
- **System** widget: the network (Wi-Fi with its bars, Ethernet, or offline), free storage and free memory. Reads the system's own numbers, no
  new permission; refreshes every 30 seconds while Home is shown.
- Both new widgets are on by default and can be turned off in the widget editor.
- Under the hood: `Moon` (the phase, unit tested), `SunMoonWidget`, `GlanceWidget`. Tests: 89.
- **Benchmark names the launcher it measured.** The TV's own launcher is now labelled by what it is (Google TV Home, Android TV Home, or the
  TV's own home) instead of a generic "stock". The site flags any shangOS or Luma TV measurement that is behind the latest release. Luma TV's
  latest known release is 2.5; the page's current numbers are Luma 2.4, so they need re-measuring on a TV.
- Not in this release: the Clock pack, the weather refinement, and the Large and Extra-large size classes for bigger TVs (planned for 0.6.5).

## 0.6.3: Roomier layout, a bigger preview, and status icons
- **Layout size** (Settings, Appearance): Compact (6 apps a row), Comfortable (5, the default) or Cozy (4, larger tiles with more space).
  Every size keeps the same 50-unit side margins, so the row never runs off a bigger screen.
- **Bigger corners and spacing**: tiles have a 24-unit radius (was 16), gaps grow with the size, and the tab bar and Settings text are larger.
- **Settings** has more air: 18-unit row titles, a 56-unit row height with 8 units between rows (no hairlines), larger section titles, and
  a slim scroll bar beside the rows that shows where you are in a long list. A part of the next row is visible at the bottom, so the list
  does not look cut off.
- **Status icons** beside the clock: Wi-Fi with its bars (or Ethernet), an amber crossed Wi-Fi when there is no network, a lock while a VPN
  is on, and a crossed speaker while the sound is muted. Settings, Status icons: "Always" or "Only problems".
- **Debug builds only**: Settings, Preview size shows the launcher laid out at 1080p or 4K and scaled to your 720p TV, to check how a bigger
  screen looks. Release builds have no such row.
- The hero backdrop is shorter and fades more gently into the wallpaper.
- Under the hood: `Metrics` holds the tile sizes (one place, unit tested), `Screen` the screen size the layout is built for, and
  `DisplaySettings` the new Appearance rows. Tests: 85.

## 0.6.2: A roomier Settings, and a bar that switches at once
- **Settings redesigned** in the usual settings layout: the five sections down the left, and on the right one panel with the section's title,
  a sentence about it and its rows, with the help for the row in focus underneath (and a picture for the wallpaper rows). Rows are one panel
  with hairlines between them instead of a card each, with 8-unit spacing throughout. Down the sections shows each at once; Right enters the
  rows, Left or Back returns to the sections. This replaces the first page of 0.6.0, which wasted the screen.
- **Fixed**: Up on the second Settings row jumped to the tab bar instead of the first row. Up now moves to the previous row, and only the
  first row goes to the bar.
- **The tab bar behaves like tabs**: Left and Right show the neighbouring page at once (150 ms) while the focus stays on the bar; Down goes
  into the page (into the sections list on Settings). OK still opens a page and moves into it.

## 0.6.1: Safety (from checking couch-tv)
- **The setup scripts no longer switch off the TV's own home or setup apps.** couch-tv found that switching off Google TV's home and setup
  apps can leave some TVs unable to restart (a blank screen and a loop); our scripts did the same. Now `shangos.sh home`, `setup.sh` and
  `setup.ps1` choose shangOS as the home screen and leave the TV's own home on. If the TV still opens its own home, open shangOS from the app
  row. `--disable-stock` (`-DisableStock`) remains for experts: it asks first, warns about the loop, and never touches the setup app.
- Running them again **switches back on** anything an older version switched off, and `status` warns if something is still off.
- **Crash guard**: if shangOS crashes twice within five minutes, it hands Home to the TV's own home and tries again later, so a broken
  build cannot hold a TV in a restart loop. The crash times are a few numbers kept on the TV.
- The setup page has a new section, "If your TV loops after a restart", with the recovery steps.
- `AGENTS.md` (rules for AI agents and new contributors) and `tools/privacy-scan.sh` (no private addresses, MACs, e-mails or keys in the repo).
- `PLAN.md` has what we learned from couch-tv and Couchy. Tests: 82.

## 0.6.0: Settings in pages
- **Settings is now a short first page** (Appearance, Motion and sound, Home, Privacy, System). Each group is a page of its own and Back
  returns to the first page, with the group you left selected. Dialogs (wallpaper, name, city, performance, widgets) return to the page
  they were opened from.
- **Home, Apps order**: the Apps tab can be Manual (your own order, as before), A to Z, or Recently used. Home keeps your own order. On a
  sorted Apps tab, holding OK opens the app's menu instead of lifting the tile.
- **Home, Hidden apps**: lists the apps hidden from Home; choose one to show it again.
- **Your city also sets the sunrise and sunset** that switch Daybreak between its light and dark pictures (and the screen saver's), not just
  the weather. Without a chosen city it is still the time zone's main city.
- Under the hood: `SettingsScreen` keeps the pages, the list and the preview card; `SettingsPages` builds the rows of each group;
  `AppsSettings` has the order and hidden-apps rows. Tests: 77.


## 0.5.0: Polish
- **Frosted glass**: the tab bar, cards, menus and the Settings preview show a blurred copy of your wallpaper behind them. The wallpaper is
  blurred once into a tiny picture when it loads and each panel draws its part of it, so it costs next to nothing and lines up exactly.
  Settings, Frosted glass turns it off; it is also off on the Light performance setting.
- **Hero backdrop**: when an app has something to resume, its artwork fades softly into the wallpaper behind the greeting.
- **Calm mode**: after 20 quiet seconds the tab bar and clock fade back so the wallpaper has the room; any key brings them back. Settings,
  Calm mode turns it off.
- **Shimmer** placeholders instead of "Finding your apps..." while the list is read; **rise-in**: the greeting, widgets and tiles rise into
  place one after another when the launcher starts.
- The shadow under the focused card takes the colour of the app's icon.
- **Status icons** beside the clock only when they matter: a lock while a VPN is on, an amber crossed Wi-Fi when offline.
- No Lottie library: it needs AppCompat and adds up to 1 MB. Native animation is used instead (see `docs/dev/PLAN.md`).
- Under the hood: `Frost`, `Backdrop`, `Shimmer`, `StatusIcons`, `Calm`, `ScreenSaverSettings`; `MainActivity` lost its motion/sound wrappers.
  The project plan for 0.6 to 1.0 is in `docs/dev/PLAN.md`. Tests: 76.

## 0.4.6: Your city, from a list inside the app
- **Settings, City** and a new setup step, **Where is this TV?**: choose your city for the weather from a list built into the app (about
  23,000 towns and cities of 15,000 people or more). Type a name (accents and case don't matter, a later word matches too, "portland, us"
  narrows by country); results show the biggest first. No location service, no permission, no lookup of the TV's address and no network:
  choosing a city sends nothing anywhere. Skip it, or choose Automatic, to keep the main city of the TV's time zone.
- The list is not hand-written. `tools/cities.js` generates `res/raw/cities.txt` from GeoNames (CC BY 4.0, credited in Settings, About,
  Licences) as packaged by the community all-the-cities package; run it again to pick up newer data.
- Automatic Celsius/Fahrenheit follows the country of the chosen city. The window no longer pans under the keyboard (from Luma 2.5).
- From Luma 2.5 we did not take the automatic city from the TV's internet address, nor its online city search. See `NOTICE.md`.
- `SettingsScreen` shrinks again: the City and Temperature rows moved to `WeatherSettings`. Tests: 72.

## 0.4.5: Grab to move, Uninstall, and your own photo
- **Grab to move**: hold OK on a tile and it lifts; move it with the d-pad and press OK to put it down (Back puts it down where it is). It
  works on Home and on the Apps page, and hidden or uninstalled apps in between never make a move a no-op. Put down without moving it,
  the tile's menu opens as before.
- **Uninstall** in the menu of an app you installed (not for the TV's own apps); Android shows its own confirmation. The freed menu space is
  from dropping "Move left" and "Move right". This needs the normal `REQUEST_DELETE_PACKAGES` permission, listed on the privacy page and in
  the audit.
- **Your photo** as wallpaper: `./shangos.sh wallpaper ~/photo.jpg` hands a picture to the app's private storage over adb. No media
  permission, no account, no network. It becomes the look "Your photo", and the screen saver shows it dimmed. `--remove` deletes it. The
  receiving provider is exported but protected by the DUMP permission, which only the adb shell holds, and the audit checks that.
- Docs: the guide no longer mentions a Menu key that did nothing.

## 0.4.4: Launch as a departure
- Opening an app from a tile now grows its window out of the card (the system draws it, nothing runs in shangOS meanwhile). With Fluid motion
  off it simply appears, as before.

## 0.4.3: The hero knows what you were doing, and the room follows your focus
- **Resume hero**: focus an app that has something to continue and the line under its name reads "Continue: Stranger Things · S4 E3 ·
  18 min left", with the programme's picture at the right. Apps with nothing to resume still say when you last opened them. It uses the
  Continue watching list you already allowed for Up Next (and the same remote-poster setting for pictures); nothing new is requested.
- **Room lighting**: the light behind your apps takes the colour of the app you are on (Netflix warms to red, Spotify to green) and the
  wallpaper dims a little while focus is on the apps. Two cross-fading gradients, nothing per frame. Settings, Room lighting turns it off;
  it is also off on the Light performance setting.
- Under the hood: `AppLauncher` (opening apps and the long-press menu), `WatchNext`/`Resume`/`Posters` (Up Next now shares them),
  `StageLight`. Tests: 60.

## 0.4.2: Return where you were, and tell the truth
- **Return where you were**: open an app and come back (Home or Back) and focus is on that app's tile, not on YouTube. The hero reads
  "Opened just now". Pressing Home while on Home still returns to the first app and the greeting.
- **The hero stays true**: "Opened 2 minutes ago" counts up while you sit on the tile (checked at the start of every minute), and the
  greeting's date follows midnight.
- **Clock and date follow the TV**: the Home clock uses the TV's 12/24-hour setting; the date uses the TV's language. The screen saver
  shares the same code, so all three agree.
- Copy: Settings said "Silver" and "silver silk to the Milky Way"; the default wallpaper is Daybreak and the list runs from Daybreak to
  Calm Sea. README status updated.

## 0.4.1: MainActivity split (no behaviour change)
- `MainActivity` went from 2,334 to under 800 lines. Each job now has its own class: `AppList` (order, hiding and recents, unit tested),
  `AppPages`, `AppTile`, `Hero`, `Chrome` (tabs and clock), `SettingsScreen`, `WallpaperPicker`, `NameEditor`, `HomeScreen`, `Feedback`,
  `Performance` and `DaylightSync`, each with one narrow `Host` interface instead of the whole Activity.
- `tools/lint.sh` now fails if `MainActivity` grows past 800 lines or any other non-widget class past 700.
- Tests: 54 (adds `AppList`).
- Removed code that was written but never read.

## 0.4.0: Home that is shangOS's own
- **Adaptive tiles**: every app gets the same glass card tinted from its own icon (dominant colour, weighted by saturation), with its banner or its icon on a
  soft light. The hand-drawn art for six named apps and the per-app colour and tagline tables inherited from Luma are gone.
- **Honest hero**: the line under the focused app is real information ("Opened 2 hours ago", from the times shangOS recorded), not marketing copy.
- **shangOS Ambient screen saver**: a large clock and date over a dimmed copy of your wallpaper, moving to a new place every minute (no pixel stays lit).
  No network, no permission. Settings has a Screen saver row; `shangos.sh ambient on|off|preview` sets it on TVs that hide the choice, and removing
  shangOS puts the previous screen saver back first.
- **Setup guide**: new "Pick a look" step (6 steps now); the wallpaper shows through while you choose.
- Audit rule: every exported service must require a system-only (`BIND_`) permission.
- Tests: 45 (colour extraction, relative time). Fixed a thread-ordering slip in the new accent code before release.

## 0.3.0
- **New package id `dev.madusha.shangos`** (matches shangos.madusha.dev). An install of an earlier id is a different app: remove it and install this one;
  settings do not carry over.
- **Wallpaper engine replaced.** One picture in a plain hardware view instead of continuously redrawn surface layers; movement is render-thread
  animation that stops the moment a key is pressed. The picture's memory is graphics-only. Fjord, Dusk and Graphite scenes and the water mesh are gone.
- **New wallpapers**: Daybreak (light by day, dark after sunset), Aurora, Ember, Tide, Orchid, Glacier, made for this project, plus two CC0 photos.
  Stored as 4:4:4 JPEG (WebP was measured to band visibly on dark gradients). All upstream artwork is gone.
- **Hardware check**: Settings, Performance Auto picks Light, Balanced or Quality from memory, bitness and cores; the choice and the reasons are shown.
- **Faster to appear**: the last list of apps is kept on disk, so tiles show at once on launch and refresh behind.
- **New icon and TV banner** (adaptive icon with a monochrome layer for themed icons).
- **Open-source licences** screen (Settings, About, Licences) with full texts and SPDX identifiers; About moved to its own class.
- **Setup guide**: new Performance step and a QR code to the website's default-launcher guide on the last step.
- **`shangos.sh wizard`**: lists TVs, accepts any `host:port` (remembered if you choose), picks edition, installs a local or checksum-verified release APK,
  sets the home screen, grants permissions, and a clean-up menu. Removing shangOS first gives Home back to the TV's own launcher.
- **Releases**: a `v*` tag builds, checks, signs (key only in a protected environment), verifies the certificate and reproducibility, and publishes with
  checksums and a provenance attestation. Actions are pinned to commit SHAs; CI uses the SDK already on the runner.
- **Website** draft in `docs/` (static, no third-party requests) with a brief for its builder; developer docs moved to `docs/dev/`.
- APK 4.3 MB to 2.4 MB. Tests: 35.

## 0.2.2: setup guide fixes, editor extraction, formatting
- **Setup guide**: Back now goes to the previous step instead of ending the whole guide (Back on the first step leaves it).
  Progress is saved, so leaving for a system settings page, or by mistake, resumes where it stopped; Settings shows "Step N of 4".
  A Back press that arrives just after returning from a system page is ignored, focus returns to the row you left, and when the
  system will no longer show the permission dialog the app's permission page opens instead of a dead button.
- **Overlays**: a cancel action that opens the next overlay no longer has its focus trap undone right afterwards.
- **Code**: `WidgetEditor`, `AppArt` and `Shine` moved out of `MainActivity` (2,752 to 2,238 lines after formatting); one `ScreenHost`
  interface shared by the Privacy screen and the editor instead of two copies.
- **Formatting**: all Java formatted with google-java-format (`--aosp`) and shell with shfmt, in a separate commit with no behaviour
  change (the compiled output is byte-identical). `tools/format.sh` now passes `--aosp` to match `.editorconfig`. Shellcheck findings in
  `build.sh`, `shangos.sh` and `test/run.sh` fixed, so `tools/lint.sh` passes.
- Tests: 23.

## 0.2.1: setup guide
- **Setup guide** (first run, and Settings -> Setup guide): welcome, privacy choices, optional permissions one at a time with live state,
  home-screen check. Skippable; Back counts as skip. `Overlays.valueRow` is now shared by it and the Privacy screen.
- `reportFullyDrawn()` once the first list of apps is on screen.

## 0.2.0 — Phase 2: speed, memory and structure (not yet tested on a device)
Renamed to shangOS (`com.madushas.shangos`).
**Performance** (each item names the cost it removes; validate on a real device)
- App list is read only when a package changes (receiver, debounced), not on every return to Home. Before, every return
  re-queried all apps and decoded every icon and banner, then discarded them if nothing had changed.
- Icons and banners decode on first draw, off the main thread, into byte-bounded LRU caches (2 MB / 3 MB, half on
  low-RAM TVs) that shrink on memory pressure. A failed icon load is remembered so it cannot loop.
- Wallpaper: replaced pictures are recycled once faded out (they waited for GC); the Fjord source images are freed after
  composing (about 12 MB); stale picker previews are skipped instead of decoded; the draw thread reads each bitmap once
  (fixes a race with the UI thread); everything is released at the system's background trim level and restored on return.
- Ambient wallpaper pauses after 10 minutes without a key press (30 on Quality) and resumes on the next one.
- New Settings row: Performance (Auto / Quality / Light). Light keeps the wallpaper still; Auto chooses by the TV's RAM.
- Fjord PNGs converted to lossless WebP (pixel-identical, measured): APK 5.0 MB to 4.3 MB.
- Art no longer allocates Paths while drawing.
**Code**
- Split MainActivity (1,388 to 965 lines): Motion, Spring, Theme, Ui, Prefs, App, AppMeta, AppRepo, Wallpaper, Overlays,
  PrivacyScreen. One spring implementation instead of three, one set of view helpers instead of two.
- Prefs is the only class that knows preference keys; it has a schema version and migrations.
- Modern APIs, zero compiler deprecation warnings: WindowInsetsController, OnBackInvokedCallback (API 33+) with the legacy
  path on 31-32, ActivityOptions instead of overridePendingTransition, unsafeCheckOpNoThrow, Activity.getDisplay.
- Fixed: a user-visible string damaged by my own rename ("Clouds Motion.DRIFT"), caught before release.
- Tests: 21 (Net, Spring against the original formula, Prefs including migration). Audit gained structure rules.

## 0.1.0 — Phase 1: security and privacy core (not yet tested on a device)
Forked from Luma TV 2.4.
- Renamed to shangOS (`dev.madusha.shangos`); `minSdk` 31 (Android 12), `targetSdk` 34.
- **New `Net`**: the only class that opens connections. https only, port 443, no credentials in URLs, every
  resolved address must be public (checked again on each redirect, max 2), content-type and size caps, one
  generic User-Agent. Weather JSON is locked to `api.open-meteo.com`. 11 unit tests plus a live check.
- Up Next posters and Now Playing art now go through `Net`; `file:` and `http:` links are refused; pictures are
  decoded sampled and refused above 16 megapixels.
- Cleartext traffic disabled (network security config, no exceptions).
- **Removed House Control**: Binder client, WebView, localhost server, scene logic (about 400 lines).
- **Weather is opt-in** (off by default) and its disclosure is shown where you turn it on.
- Remote posters setting: Off / Wi-Fi and Ethernet only (default) / Always. **Offline mode** switch.
- **Privacy screen**: network switch, opt-ins, live permission states, signing-certificate fingerprint.
- Demo/QA intent extras work only in the debug build (the activity is exported).
- Dropped `ACCESS_WIFI_STATE` (signal strength now comes from the connection itself).
- Build variants: `debug`, `release`, `offline` (no INTERNET permission at all).
- Removed the author's donation content, unused 1.9 MB image, House Control `<queries>` entry.
- Added local policy and device-measurement tooling, plus `test/` (JUnit).
