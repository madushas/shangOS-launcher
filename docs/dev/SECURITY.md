# Security and privacy threat model (1.0)

This document describes what shangOS stores, the trust boundaries it crosses and the controls that
exist in the code today. It is written from the source, tests and tools in this repository, and is
checked where practical by `tools/verify-claims.sh`, `tools/audit.sh`, `tools/privacy-scan.sh` and
the unit tests. It covers the 1.0 release line through 1.0.3: 0.9.4 hardening, Kids time-limit enforcement,
per-profile tile art, per-profile icon packs, translations and the visual setup guide. Any later
change to permissions, storage, assets or network behaviour must update this file in the same
change.

## Assets and privacy-sensitive data

| Asset | Where it lives / bounds | Protections and honesty notes |
|---|---|---|
| Settings, profiles, per-profile personalisation | One private `SharedPreferences` file `shangos`, owned **only** by `Prefs` (`SharedPreferences` appears nowhere else in `src/`). Schema 4 namespaces personalisation under `p.<id>.*` and schema 5 moves a saved photo index from 11 to 16 (the calm looks were inserted before it); globals stay at base keys; the 1.0 kid time-limit string `p.<id>.kid_limits` is ordinary per-profile personalisation (included in backups, removed with its profile). | `Prefs` validates profile ids/names/packages and canonical registries; `allowBackup="false"`; no cloud backup or account. `Prefs` is the only preference-key owner. |
| PIN hashes | `p.<id>.pin_hash`, only set when the user creates a PIN; not included in backups (`BackupFormat`/`ProfileKeys.isBackupBase` reject/reserve it). | Salted PBKDF2WithHmacSHA256 (`PinHash`, 16-byte salt, 32-byte hash, 10k..600k iterations, numeric PINs, constant-time `MessageDigest.isEqual`, malformed fails closed, no plaintext/hash logging). Entry is 4..8 digits (`PinRules`); the stored-hash verifier accepts 4..12 digits so a PIN created by an older build still verifies, but new PINs are never longer than 8. Derived/verified off the main thread (`WidgetBoard.IO`). PIN throttle is process-memory only (`PinThrottle`, 5 failed tries -> 30 s, exponential to 5 min; a force-stop resets it). The PIN is a launcher-level convenience, not encryption or a system boundary: ADB, another launcher or TV settings can bypass it. |
| Wallpaper photo | Private `filesDir/photo.jpg` (plus temporary `photo.part`), at most 24 MB, pixel cap `Images.MAX_PIXELS` (16,000,000) before decode. No media/storage permission. | `PhotoProvider` is exported only behind `android.permission.DUMP` (held by adb shell, not normal apps): `openFile` is write-only (rejects read modes) and `delete` removes the stored photo/resets the photo marker (both under `DUMP`; query/insert/update remain no-ops). Import via the system image picker runs off-main, enforces the byte/pixel caps, and keeps the old photo on failure. `AssetGate` epochs reject pre-restore pushes/imports/removes. |
| Custom tile art | Private `filesDir/tile_art/<profileId>/<sha256(package)>.img` (plus same-directory `.tmp`); 4 MB import cap, `TileArtFiles.MAX_SIDE` 32,768, `MAX_PIXELS` 16,000,000, sampled decode cap 4,000,000 px, re-encoded JPEG at most 640 px wide, 16:9; 16 MB bitmap LRU cache keyed by profile and package. | Profile id validation (`Profiles.validId`) plus package validation and `getCanonicalPath` containment checks (`TileArtFiles`); atomic temp write and move; stale/superseded imports cannot overwrite a newer state; a profile switch drops the whole cache and bumps every in-flight generation; pruning removes uninstalled apps in every profile directory; no provider/network/storage permission. 0.9.x shared files migrate once into an adult profile (the active profile when it is an adult, else the default/first adult; atomic move, a profile's existing file wins, a failed move leaves the legacy file). Backup v1 stays flat: export carries the active profile's art and restore applies it to the backup's active profile while merging every other live profile's art into the staged tree (directories of deleted profiles are dropped). Deleting a profile also removes its art directory, so a reused id starts clean. |
| Local backups | One SAF `ACTION_CREATE_DOCUMENT` ZIP chosen by the user; v1 caps are 10 MB archive, 50 entries, 64 KB settings, 16 KB manifest, 24 MB photo cap (bounded by 10 MB archive), 4 MB tile-art entry. | Explicit whitelist in `BackupFormat`; excludes PIN hashes (`pin_hash`, `p.*.pin*`), `restore_txn`, network receipt (`net_receipt`), recent apps, weather/pinned-city caches, crash records, `asked_listings`/permission grants, `last_seen_version`, `fresh_install`, schema/legacy keys and unknown/malformed profile keys. `RestoreSettings` rejects crafted/mistyped/mixed/non-canonical settings before any edit. Archive parser rejects traversal, backslashes, absolute/directory entries, duplicates, symlinks/non-regular modes, encrypted/zip64/multi-disk archives, manifest/asset/photo mismatches and streamed-size overruns (declared sizes are not trusted); restore is staged and atomic (`RestoreTxn` marker/rollback/recovery, `AssetGate`). **The backup file is not encrypted**; the UI tells the user to keep it private. No storage permission. |
| Network activity receipt | Global `net_receipt` string in private prefs: at most 30 newest entries + 64 aggregate counters, host-only max 80 chars, kind `IMAGE`/`JSON`/`OTHER`, outcome `ALLOWED`/`BLOCKED`/`SUCCESS`/`FAILURE`, clamped time; canonical codec capped at 16 KB; malformed stored input falls back to empty. | Recorded by `Net`'s injectable recorder and persisted by `Lifecycle` (`Prefs.recordNetReceipt`); hosts are extracted host-only (no path/query/body/token/credentials), stored and shown locally only, never uploaded, excluded from backups, cleared by Clear in Privacy → Network activity or `clearNetReceipt`. A broken recorder never breaks a request. |
| Recent/usage data | `RecentApps` reads optional `PACKAGE_USAGE_STATS` (user-granted via system settings) for the last 14 days of aggregate usage stats, plus shangOS's own `recent` pref. `UsageAccess` uses the same optional grant only to sum foreground time in the bounded window from local midnight to now for Kid time limits; it keeps no per-app list, starts no service and does not poll, and when the grant is absent the limits are off. `WatchNext` reads TV listings via `READ_TV_LISTINGS`/`READ_EPG_DATA`; `NowPlayingSession` uses media sessions through the notification-listener service. | All reads are local, off the main thread, and not uploaded. **Known 1.0 limit:** recent apps are one TV-wide list filtered only for visibility per profile (kid-opened apps can appear in adult recents); they are not isolated per profile. `MediaListener` overrides nothing and never reads notifications. `WatchNext` is read-only; system grants cannot be restored from a backup. |
| Debug logs | `Dbg.d` compiles to nothing in release/offline builds (`Flavor.DEBUG=false`); debug logs avoid titles/URLs/names/personal data. | No analytics, crash reporting, accounts or third-party trackers; `tools/privacy-scan.sh` scans tracked files for private addresses, MAC/e-mail values, keys/tokens and secret-like files before commit. |

## Trust boundaries and mitigations

### Untrusted app metadata and remote content

- **Poster URLs from other apps** (`Net.image`): only `https` (or local `content:`/`android.resource:`
  URIs), port 443, no credentials, every resolved address must be public (explicit IPv4/IPv6 range
  checks, all answers must pass; NAT64 handled), redirects re-checked on every hop, image content
  type required, 3 MB streamed cap, fixed timeouts, generic User-Agent, no cookies. Decoded pictures
  go through `Images.decode` bounds (16 MP cap) off the main thread. `http:`, `file:` and other
  schemes are blocked. Remote posters are opt-in by mode (default Wi-Fi/Ethernet unmetered only;
  Off/Always available) and absent in the offline build.
- **Watch Next programme intents** (from the TV provider, parsed with `Intent.parseUri`): every
  launch goes through `AppLauncher.launchIntent` -> `ProfileRules.launchUri` / `KidPolicy`.
  `Profiles.validPkg`/`TileArtFiles.validPackage` validate package names strictly; `KidPolicy.packageOf`
  accepts a plain package, a `package:` URI, or an `android-app://` URI (whose package is the
  authority before the first `/`, `?` or `#`, so `android-app://com.a/watch?x=1` strips to `com.a`);
  it rejects whitespace/control characters, trailing path/query/fragment on plain and `package:`
  forms (`package://`, `package:com.a/play`, `package:com.a?x=1`), and arbitrary schemes. Kids
  launches require an allowed, non-hidden package. Adult per-app locks gate on PIN. No raw
  `startActivity` of a remote intent bypasses this guard.
- **Weather JSON** (`WeatherWidget` -> `Net.json`): fixed host `api.open-meteo.com` and fixed path
  `/v1/forecast` (optional query), 200 KB cap, JSON content type, public addresses only; latitude and
  longitude are rounded to two decimals from the chosen built-in city (no GPS/location permission).
  Response text is parsed into fields and never rendered as HTML (no `WebView` anywhere in the app).
- **Icon packs** (`IconPackLoader`/`IconPackFilter`): only installed packages matched by the
  manifest's theme-intent `<queries>` are discovered (a package query, not a permission). The
  selected pack's `appfilter.xml` is read from the pack's own resources with a 256 KB cap and parsed
  by pure bounded code (at most 5,000 entries, length- and character-checked names and components,
  DOCTYPE/ENTITY refused, no external entities); its pictures are decoded with the same side/pixel
  bounds as other images into an 8 MB byte-bounded cache. There is no class loader, reflection, code
  loading, file write or network. A missing, broken or uninstalled pack falls back to the bundled
  icon. The chosen pack is a per-profile package name in `Prefs` (backup-whitelisted); restoring it
  on a TV without that pack is safe.
- **Update check JSON** (`UpdateCheck`/`UpdateSettings`): fixed host `api.github.com`, exact path
  `/repos/madushas/shangos-launcher/releases/latest`, no query/fragment; strict bounded JSON reader
  extracts only a validated `tag_name`, 48 KB cap, rejects malformed/duplicate/oversized/deep input;
  nothing but a version comparison notice is shown. It never downloads a file, installs anything or
  opens a browser (verified by `tools/audit.sh` and `tools/verify-claims.sh`). Off by default; opt-in
  only by choosing Check now; Off/opt-out invalidates in-flight results.

### SAF pickers, backups and images

- Pickers are `ACTION_OPEN_DOCUMENT` / `ACTION_CREATE_DOCUMENT` (backup, wallpaper, tile art); no
  storage/media permission is requested.
- Backup restore (`BackupIo` -> `BackupFormat`/`BackupArchive`) copies the chosen file to a unique
  private temp file with the 10 MB streaming cap, fully validates forms/schema/settings/image
  bounds, stages in a unique private directory, and applies only after confirmation. `RestoreTxn`
  records a marker and complete old-asset rollback copy before any live swap; prefs commit in one
  editor (`Prefs.commitRestore`), failed commits roll back, crashes are recovered idempotently at
  next startup before UI/asset consumers run, and `AssetGate` epochs reject stale photo/tile-art
  operations. Malformed/truncated/over-cap/newer backups leave existing settings and assets
  untouched (covered by `BackupFormatTest`, `BackupFixtureTest`, `RestoreTxnTest`, `AssetGateTest`).
- Fixture compatibility is pinned for backup v1 by committed ZIPs in `test/fixtures/` and
  `tools/make-backup-fixtures.py`; see `docs/dev/ARCHITECTURE.md`.

### Network boundary

- `Net` is the sole class that opens sockets/connections; `java.net`/`Http(s)URLConnection`/
  `openConnection`/`new URL`/`WebView` outside `Net` fail the static policy checks. Its rules are:
  HTTPS only, port 443 only, no credentials in URLs, public addresses only, typed content, streamed
  byte caps, fixed timeouts, at most 2 redirects, JSON redirects must stay on the original host
  (`redirectHostAllowed`), JSON hosts and paths are locked (`JSON_HOSTS`, `jsonPathAllowed`).
- **Known DNS-rebinding limit:** DNS is resolved once for the public-address check and again by the
  HTTP stack when connecting, so a hostile DNS server could return a different answer the second
  time. Impact is bounded: only image bytes, weather JSON or a validated release-tag string are
  fetched, all through the same URL/type/size rules; no cookies/credentials are sent; responses are
  bounds-checked and update-check JSON is reduced to one validated tag. No local server is used
  (`network_security_config` refuses cleartext traffic everywhere).
- **Offline build:** `./build.sh offline` removes `INTERNET` from the manifest and compiles
  `Flavor.NETWORK=false`; `Net` refuses every call with `Disabled` before touching a socket.
  Runtime **Offline mode** (Settings → Privacy) and each opt-in feature default (weather off,
  update check off, posters Wi-Fi/Ethernet only) are enforced in `Net` policy methods.
- **Local receipt:** as described above; no request bodies, paths, tokens or credentials are
  stored; the receipt is visible in Privacy and clearable.

### External intents, exported components and services

`AndroidManifest.xml` has exactly one `<uses-permission>` list (below) and these components (checked
by `tools/verify-claims.sh`):

- `.MainActivity` — exported because it must be a home/launcher entry point. It handles
  `MAIN`/`LAUNCHER`/`LEANBACK_LAUNCHER` and `MAIN`/`HOME` intents; `onNewIntent` only handles
  `CATEGORY_HOME` and debug-only extras (`Flavor.DEBUG` compile-time gate; `DebugHooks` extras are
  absent from release/offline behavior). No arbitrary external intent data chooses a package or
  bypasses `AppLauncher`/`ProfileRules`. `reopen_settings_row` is read once from the launch Intent,
  removed, and accepted only when `SettingsRows.of` knows the row; `Navigator.reload` then opens
  Settings only if `KidPolicy.canOpenSettings(currentProfile())` allows it (adult profiles only;
  Kids are blocked). `SettingsPages.pickLanguage` sets that extra for its own Activity recreation
  after a language change. An external launch carrying the extra can therefore only request a
  known Settings row for an adult profile (no privilege bypass, Kids blocked, no package launch or
  profile change).
- `.PhotoProvider` — exported, authority `dev.madusha.shangos.photo`, protected by
  `android.permission.DUMP`, `grantUriPermissions="false"`. `openFile` is write-only (mode must
  contain `w` and not `r`; it opens/truncates private `photo.part` under an `AssetGate` epoch and
  accepts it off-main when the file descriptor closes). `delete` removes the stored photo and
  clears the photo marker/default photo wallpaper through `PhotoStore.remove`, returning 1 when a
  context is present (0 without context); `shangos.sh wallpaper --remove` uses this. `query` and
  `insert` return null, `getType` returns null and `update` returns 0. The URI path is not
  inspected; every URI under this authority targets the same private photo. Both write and delete
  require `DUMP` (held by adb shell, not normal apps). Intended only for `shangos.sh wallpaper`
  over adb.
- `.MediaListener` — exported service protected by `BIND_NOTIFICATION_LISTENER_SERVICE`; an empty
  subclass of `NotificationListenerService` (no overrides) that exists solely so Android permits
  media-session observation for Now Playing. It reads no notifications.
- `.AmbientDream` — exported DreamService protected by `BIND_DREAM_SERVICE`; only the system binds
  it for the screen saver. No network or permission; reads prefs/wallpaper only.
- `.PowerService` — `exported="false"`, also protected by `BIND_ACCESSIBILITY_SERVICE` and
  `res/xml/power_service.xml` (`canRetrieveWindowContent="false"`, `canPerformGestures="false"`,
  default flags); it ignores every `AccessibilityEvent` and only calls
  `performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)` when the user enables it in Accessibility.
- No `receiver` components are declared. `AppRepo` registers package-change/locale receivers
  dynamically with `RECEIVER_NOT_EXPORTED` (API 33+) and unregisters on stop; no other class calls
  `registerReceiver`.

### Launcher privilege limits (PIN, Kids and uninstall)

shangOS is a normal Android TV launcher app with no privileged permissions:

- It cannot disable the TV's own home/launcher/setup app (no such permission; the install scripts
  leave them on and `--disable-stock` is an expert opt-in that never touches the setup app).
- It cannot install packages, use device admin, draw overlays, read storage/media or change system
  settings. `REQUEST_DELETE_PACKAGES` only opens Android's own uninstall confirmation via
  `ACTION_DELETE` for non-system apps; nothing is removed without the user confirming there.
- **PIN and Kids mode are launcher-level only.** The PIN does not encrypt apps or files; ADB,
  another launcher or TV settings can bypass it. Kids mode filters what shangOS shows/opens (Home,
  folders, search, widgets, recents, Watch Next, Now Playing, quick panel, app menu, settings,
  profile switch) and fails closed on unknown/missing profile kind or empty allowlist, but it is not
  a system restriction: another launcher or the TV's own controls remain outside it. Kids time
  limits (`KidLimits`, `KidLimitGate`, `KidLock`) are launcher-level too: while a Kid profile is
  over its daily allowance or inside bedtime, the launcher blocks launches and shows a lock screen,
  and an adult PIN can grant a short override. They use the same optional `PACKAGE_USAGE_STATS`
  grant to count today's foreground time; without that grant the limits stay off and nothing is
  blocked. The launcher cannot close an app that is already in front (pressing Home returns to the
  lock), the override is process memory only (force-stop or reboot drops it), and Android, other
  launchers, TV settings or ADB can bypass the whole lock. Custom tile art belongs to each
  profile; recents are TV-wide and visibility-filtered (see limits above).
- Uninstall UI hides `FLAG_SYSTEM` apps (`removable()`), and all launches go through
  `AppLauncher.launch`/`launchIntent` with `ProfileRules`/`KidPolicy`.
- `CrashGuard` hands Home back to the TV's own home after two crashes in five minutes; it does not
  disable or modify system packages.

### Supply chain and build

- App code is plain Java 8 with **no app libraries/third-party dependencies**; the only jar in
  `libs/` is `androidx.annotation`, compile-only (annotations are not packaged in the APK; see
  `libs/README.md` and `NOTICE.md`). No WebView, analytics or ad SDK.
- Release/offline builds go through the shared `./build.sh` (aapt2, javac with deprecation/unchecked
  warnings checked, d8/R8 configured not to rename, zipalign, apksigner). The release signing key is
  never in the repository: CI stores it in a protected GitHub environment, requires reviewer
  approval, refuses an unexpected certificate fingerprint, publishes SHA256SUMS and a
  build-provenance attestation, and rebuilds to check reproducibility (`docs/dev/RELEASING.md`).
- `tools/privacy-scan.sh` checks tracked files for private addresses, MAC/e-mail values, keys,
  tokens and secret-looking files before commit. `tools/audit.sh` checks built APK permissions,
  no cleartext, `allowBackup=false`, exported-component policy, source allowlists and zero compiler
  warnings. `tools/verify-claims.sh` checks manifest/component lists, network hosts/paths, update
  check side-effect absence, backup exclusions, `Prefs`/sockets ownership, privacy/README markers
  and invokes the privacy scan; `tools/lint.sh` runs it.

## Permission and component matrix

Matches `AndroidManifest.xml` and the `ALLOWED` list in `tools/audit.sh` (no permissions added in
0.9; the 1.0 plan allows only explicitly reviewed additions):

| Permission | Kind / when | Used by / notes |
|---|---|---|
| `android.permission.INTERNET` | Normal; **full (release) build only**; removed from `AndroidManifest.xml` in `offline` build by `build.sh` | Weather (opt-in), remote posters (per mode), opt-in update check through `Net`. Offline build has no INTERNET permission. |
| `android.permission.READ_TV_LISTINGS` | Normal-ish TV permission; read-only, requested only for Up Next/Continue watching | `WatchNext` / Up Next access card |
| `com.android.providers.tv.permission.READ_EPG_DATA` | TV provider companion permission | Required with the above by the TV provider for Continue watching |
| `android.permission.ACCESS_NETWORK_STATE` | Normal | `Net.postersEnabled` unmetered check; status icons |
| `android.permission.PACKAGE_USAGE_STATS` | AppOps special access; optional, user-granted in system settings; off unless granted | `RecentApps` ordering; not a runtime prompt |
| `android.permission.REQUEST_DELETE_PACKAGES` | Normal, no prompt | `AppLauncher.uninstall` opens Android's own delete confirmation |

No storage, media, install-packages, boot, overlay, device-admin, location or microphone permission
is requested. Component-bound protections (not app requests): `BIND_NOTIFICATION_LISTENER_SERVICE`
on `MediaListener`, `BIND_DREAM_SERVICE` on `AmbientDream`, `BIND_ACCESSIBILITY_SERVICE` on
`PowerService`, and `android.permission.DUMP` protecting `PhotoProvider`. `allowBackup="false"`;
`networkSecurityConfig` disallows cleartext; `<queries>` are limited to the TV provider/launchers,
TV input services, Home/launcher intents and the theme intents installed icon packs declare
(`IconPackLoader.THEME_ACTIONS` plus Go's MAIN category; checked by `tools/verify-claims.sh`).

## Known residual risks and planned 1.0 work

1. **A v1 backup carries one profile's tile art.** Flat `tile_art/<hash>.img` entries are the
   active profile's pictures on export, and restore applies them to the backup's active profile
   (other profiles are preserved). Back up each profile separately for all of them; legacy shared
   files are attributed to an adult profile on migration. Backup v1 compatibility is unchanged.
2. **Recent apps are global, visibility-filtered only**; kid-opened apps can appear in adult
   recents. This is a known 1.0 limit: per-profile recents are not implemented, and the
   documentation states the global, visibility-filtered behaviour.
3. **PIN/Kids are launcher-level conveniences only**, not a system security boundary; ADB, another
   launcher or TV settings can bypass them, and the throttle is process-memory only (reset by
   force-stop). Kids time limits are launcher-level and depend on the optional usage-access grant;
   they cannot close an already-open app and their parent override is process memory only.
4. **Backups are unencrypted local files** chosen through SAF; anyone with access to the file can
   read non-PIN settings and pictures. PIN hashes, permission grants, caches, recent apps, crash
   records and the network receipt are excluded, but settings/profile names/tile art/photo are not.
   Downgrades are not supported: a backup from a later build with a new personalisation key is
   rejected by an older build as invalid (unknown key), not as a newer version.
5. **DNS rebinding** can make the second DNS answer differ from the checked public answer; impact
   is bounded by host/path locks, content-type/size caps and tag-only update parsing (see above).
6. **Update check reads only the latest release tag**; it does not verify a release signature or
   download anything; the user must visit GitHub themselves to update, and the notice never opens a
   browser.
7. **Icon packs are installed-only and read-only** (1.0): a pack's `appfilter.xml` and pictures are
   untrusted input from another app, bounded by the parser caps, image bounds and the cache, with no
   code loading or file writes. Installed theme packages are discovered through package queries;
   a pack that lies about its theme intent simply yields no usable icons. Device behaviour of real
   packs (and of an uninstall while selected) is covered by TV checks, not by unit tests.
8. **TV verification** is recorded per release in `docs/dev/TV-CHECKS-*.md` (1.0.3 in
   `TV-CHECKS-1.0.3.md`); code tests still cannot prove every TV brand's firmware behavior.

## Where these controls are tested and checked

- `test/BackupFixtureTest.java` (committed v1 0.9.1/0.9.4 fixtures, schema/newer/crafted mutations,
  0.8.4 prefs migration), `test/BackupFormatTest.java`, `test/RestoreTxnTest.java`,
  `test/AssetGateTest.java`, `test/PropertyCodecsTest.java`, `test/PropertyCapsTest.java`,
  `test/NetTest.java`, `test/NetReceiptTest.java`, `test/UpdateCheckTest.java`,
  `test/ReleaseVersionTest.java`, `test/PinHashTest.java`, `test/PinThrottleTest.java`,
  `test/ProfileRulesTest.java`, `test/KidPolicyTest.java`, `test/ProfilesTest.java`,
  `test/PrefsTest.java`, `test/TileArtFilesTest.java`, `test/IconPackFilterTest.java`,
  `test/PhotoStore`-adjacent checks in `RestoreTxnTest`/`TileArtFilesTest`.
- `tools/verify-claims.sh` (manifest/component lists, network hosts/paths and side effects, backup
  exclusions, `Prefs`/socket ownership, privacy/README claims, privacy-scan invocation; wired into
  `tools/lint.sh`), `tools/audit.sh`, `tools/privacy-scan.sh`, `tools/lint.sh`,
  `docs/dev/RELEASING.md`.
