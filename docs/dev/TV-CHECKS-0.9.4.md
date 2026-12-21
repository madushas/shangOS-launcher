# shangOS 0.9.4: what to check on a TV

Release checks for the 0.9.4 TV run. Release version **0.9.4 (versionCode 35)**. Device: the same
onn. Full HD Streaming Device (Android 14, 1280x720) used for 0.8.4; results and date are below. Earlier checklists still apply: `docs/dev/TV-CHECKS-0.8.4.md` (Content first
basics, Now Playing, top chrome and cards) and `docs/dev/TV-CHECKS-0.8.1.md` and earlier.

The TV run was performed on 2026-12-21 on the onn. Full HD Streaming Device; the results and the
items not exercised on the TV are recorded under "Results on the TV" at the end of this file. The
individual checklist boxes below are kept as the full checklist (key items are repeated as verified
in the results section).

## Release and off-device gates
- [x] `./test/run.sh` (546 tests, including `BackupFixtureTest`, `PropertyCodecsTest` and `PropertyCapsTest`)
- [x] `tools/lint.sh` (line budgets, raw colours, XML/string rules, TUI, generated StringTable and pseudo locale, strict UI string check, `tools/verify-claims.sh`)
- [x] `./build.sh debug`, `./build.sh release` and `./build.sh offline` (zero source warnings)
- [x] `tools/privacy-scan.sh` and `./tools/audit.sh`
- [x] `python3 tools/build-site.py --check`, `python3 tools/tests/settings_rows_test.py`, `python3 tools/tests/strings_tools_test.py`, `python3 tools/tests/check_ui_strings_test.py`
- [x] `cmp -s CHANGELOG.md res/raw/changelog`, `python3 tools/pseudo-strings.py --check`, `python3 tools/strings-table.py --check`, `python3 tools/check-ui-strings.py --strict`
- [x] `git diff --check`
- [x] TV run (below) and `docs/dev/TV-CHECKS-0.9.4.md` results filled
- [x] Benchmark (`tools/bench.sh -s onntv.lan:5555 --perf light --out docs/data/bench.json`) and `docs/data/bench.json` + site updated

## Upgrade from 0.8.4 (in place)
1. Install the 0.9.4 build over an existing 0.8.4 install with the same signing key; no settings are reset and the app opens.
2. Prefs migrate to schema 4 in place: Home style (Widgets first or Content first), app order, folders, custom app names, folders in `home_layout`, greeting (`name`), wallpaper, recent apps and weather preferences are preserved; a single Adult profile named "Me" is created and owns the existing personalisation.
3. Photos and custom tile pictures, if any, stay; the Wallpaper picker and the theme colours match the pre-upgrade state.
4. **What's new** shows the 0.9.4 notes once after the update (Home visible, setup not auto-showing, no overlay open); scrolling reaches the end, OK or Back closes it, and closing marks 0.9.4 seen. Reopening the app does not show it again. A fresh install does not show it on first launch; Settings, About, What's new shows the current notes on demand and without a network connection.
5. Old custom app names and folder names still show after the migration, and the apps inside folders open normally.

## Top chrome, tabs, clock, Quick panel and profile button
- [ ] On Home, Apps and Settings the top chrome is still two compact pills (tabs left; chip, profile button, status, tabular clock, quick-panel button and power right), clear of each other at 720p, 1080p and 4K debug preview size.
- [ ] In Settings, Up from the first row focuses the Settings tab; Down from the Home tab enters Home content; the selected-tab marker does not clip.
- [ ] The Quick panel button (sliders) and the Menu key open the Quick panel when no overlay/guide/grab is active; with an overlay, guide or grab open they do not replace it.
- [ ] The Quick panel stops at Back and returns focus to the opener or Home's first tile; while Movie night has hidden the bar, focus never lands on a hidden control.
- [ ] The profile button is hidden with one Adult profile, shown with multiple profiles or a Kid profile, has the content description "Profile: <name>. Switch profile.", and its pill does not collide with the Now Playing chip.

## Content first: rows, compact hero, Now Playing chip and hero
- [ ] Settings, Home, Home rows appears only with Content first; Widgets first hides it and shows Home widgets instead. The default says "Continue + Apps"; toggles for Continue watching and Recently opened, the order swap when both are on, and Reset to default work and keep focus on the row.
- [ ] With Default (Continue + Apps) Content first looks like 0.8.4: live Now Playing first, Watch Next programmes next, recent apps mixed after programmes when Recently is off, access card last.
- [ ] Turn Recently opened on: it becomes a separate "Recently opened" row showing recent app cards only (no Now Playing, programmes or access card); with both rows on, Down/Up page between Continue watching and Recently opened and the heading changes; empty rows are skipped without an empty heading.
- [ ] Turn both rows off: no card row or heading shows; the app shelf and hero still work; Down from the shelf reaches All apps (when below Home) or stops safely.
- [ ] Compact hero: on launch with a featured card, the hero starts expanded. Down from the app shelf into a rail row collapses the hero to the source/title/meta band (no description, primary action, transports or progress, and none are focusable); Up back to the top row or the app shelf expands it again; Left/Right along a rail keeps the expanded/compact state.
- [ ] Now Playing: start music/video in an app that publishes a media session, press Home. The live card is first in Continue watching, focusing it fills the hero with title, artist/app and artwork, Previous / Play-Pause / Next work when the app offers them, and "m:ss / m:ss" with the progress line advance once a second while playing and stop while paused. With no duration the bar is hidden. With no media and no programmes, the empty state reads "Shows and videos you start will appear here." (or recent apps when present).
- [ ] Settings, Appearance, Now Playing chip toggles the top-bar chip immediately: with media playing it shows the title and play/pause (and Previous/Next where available), hides when there is no title or the setting is off, moves focus safely if it hides while focused, and shows the same track as the widget and Content first (one shared session; no double row of notifications or new service).
- [ ] In a Kid profile, media from an app not in the Kid allowlist is hidden in the chip, Content first hero/rail and Now Playing widget (neutral "Not available in Kids mode" copy, no title/artist/app leak).

## Folders, names, custom tile pictures and Home
- [ ] On Home and on the Apps tab, hold OK on an app: the menu shows Open, Move to first position (where reorderable), Move to folder…, Rename app…, Change tile picture…, Hide from Home, App info and Uninstall (for removable apps).
- [ ] Move to folder → New folder… creates a folder at the app's position; the folder tile shows up to four member icons in a 2×2 preview with a folder content description; OK opens the folder panel, first member focused; OK on a member launches it; Menu offers Remove from folder and the normal app menu; Back closes the panel and focus returns to the same folder tile.
- [ ] Move another app into the existing folder; grab-to-move moves both app and folder tiles and saves the mixed order; a folder's own menu renames it and deletes it only after the confirmation, returning its apps to Home.
- [ ] Rename app: the prompt accepts up to 40 characters, rejects over-limit/invalid names without losing the old name, and the custom name appears on Home, Apps, folder panel, search, Up Next, Widgets, hero and app menus; clearing restores the app's own label; package-based launching/order/hiding still work. Folder names accept 1 to 24 characters and show their validation state inline.
- [ ] Change tile picture: the TV's system image picker opens (no storage permission is requested); choosing an image shows it cropped to 16:9 on the tile and folder preview, and it stays after a restart. Reset tile picture restores the app's icon/banner. A corrupt/too-large image fails honestly without changing the old tile. Uninstalling the app removes its custom picture.
- [ ] Custom tile pictures are shared across profiles in 0.9 (verified either way: an Adult's picture can appear in a Kid profile for an allowed app, as documented); the menu says Reset only when a picture exists after the app list is ready.
- [ ] Permissions stay at the expected set (no storage/media permission, no new host or component); offline build shows no network use.

## All apps search overlay
- [ ] With All apps below Home, open the panel: the Search pill appears top right only while the panel is up; Up from the top grid row focuses it; OK opens Search apps; Back closes and returns focus to the opener/pill/tile.
- [ ] On the Apps tab the Search pill sits below the chrome and above the grid; Up from the top grid row reaches it; with zero apps or while loading focusing the tab/page still reaches the pill; pressing the remote's Search key on the Apps tab opens the same overlay.
- [ ] On Home with All apps below Home the Search key opens search whether the panel is up or down; with All apps on the Apps tab the Search key does nothing on Home. While any overlay or active tile grab is open, Search does not stack another overlay.
- [ ] Typing filters live: status says Loading apps… then "N apps"/"1 app"; matches app name, custom label, package and accent-folded text; ranking puts label starts-with, word start, substring, then package matches; no match shows `No apps match "<query>"` with long queries bounded safely; Down/Up moves between field and results, OK launches, Menu opens the app menu, and Back closes without launching.
- [ ] If the installed app list changes while search is open, results refresh in place; if the focused app disappears focus lands safely on the field; typing a new query resets the grid scroll to the top.

## Backup and restore (SAF)
- [ ] Settings, System, Backup & restore opens the menu: Back up settings, Restore from file, What is included?. The included notice says what is saved and lists the exclusions (PINs, recent apps, weather and pinned-city caches, crash records, permission grants, What's new bookkeeping, network activity receipt) and that the file is not encrypted; no storage permission is requested.
- [ ] Set a PIN and some settings/folders/custom tile picture, then Back up settings: the system file picker opens with `shangos-backup.zip`; saving shows "Backup saved" with the unencrypted warning; the file exists where chosen and no network request is made (receipt unchanged).
- [ ] Change settings/sidebar/photo/tile picture, then Restore from file: choose the backup, the confirmation overlay appears with Cancel focused safely; Cancel/Back leaves everything unchanged and discards the staged restore. Confirm: settings, Home layout/folders/names/look/tile shapes/language/profiles/photo/tile pictures are restored, the Activity recreates, and the PINs that were set before restore are untouched (PINs were never written to the backup).
- [ ] A corrupt, truncated, wrong-file, over-cap or newer-version backup shows the honest error notice and leaves settings and pictures unchanged; a newer schema/manifest format is rejected as a newer version; no partial change is visible.
- [ ] While a backup/restore is running, leaving Settings or restarting mid-restore is handled: startup recovery finishes before Home/assets show, and a failed rollback/commit either leaves old data or reports that a restart is needed (never claims unchanged when it is not). Temp/stage files are cleaned.
- [ ] Legacy 0.9.1-shaped schema-3 backup restores into the default/active Adult profile namespace with expected values (schema 3 mapping, excluding PINs); current schema-4 backup round-trips multiple profiles, Kid allowed apps and Locked apps without PINs.
- [ ] Test what is practical on the TV; the exact caps (10 MB archive, 50 entries, 64 KB settings, 16 KB manifest, 24 MB photo, 4 MB tile art), crafted mutations, traversal/symlink/duplicate/zip-bomb archives and fixtures are pinned by unit tests off-device.

## OLED / Midnight look and tile shapes
- [ ] Settings, Appearance, Look: choose OLED / Midnight. Home, Apps, Settings, widgets, dialogs/overlays, the first-run guide backdrop and the screen saver switch to the near-black/pure-black look; the wallpaper photo is not decoded/shown (Home background stays pure black with no hero backdrop, room light or glides), glass/cards are dimmer and text remains readable in both light and dark rooms.
- [ ] AmbientDream under OLED is pure black with a still clock that still changes corner every four minutes; no picture, vignette, drift, fade or zoom. On Light tier the clock stays still as before.
- [ ] Switch Look back to Original: the saved wallpaper (or your photo) returns unchanged, Daybreak pale/day behaviour returns, and no stale black flash or stuck dark text remains. The Look row keeps focus and the wallpaper repaints immediately.
- [ ] Settings, Appearance, Tile shape: Soft, Standard and Squircle each update the corner radius on Home, Apps, folders, search and Up Next cards; Standard matches the old geometry exactly; no tile becomes a pill; Content first cards keep their own corner; the choice survives a restart and a profile switch (per-profile).
- [ ] All three layout sizes (Compact, Comfortable, Cozy), both Home styles and All apps below Home/on a tab: no clipped corner, no tile/grid overlap, focus lift stays inside safe margins.

## Quick panel and Movie night
- [ ] Quick panel opens from its top-right button and from Menu; its list shows only available actions: Inputs when inputs are discovered (opens the input chooser and switches/opens the TV input), Screen saver (opens the TV screen saver settings or an honest guidance notice), Movie night, Settings, and Switch profile when available. No fake power/volume/sleep rows appear; Back closes to the opener.
- [ ] Choose Movie night: a static dim veil covers the launcher, the whole top bar is hidden, ambient glides/room light/parallax stop and no new animation or blur appears. The Quick panel remains readable/focusable; Menu opens it; ending Movie night restores the top bar and effects at once; Back from the panel returns focus to a visible tile/control (never a hidden bar control). A new launch/Activity starts with Movie night off.
- [ ] In a Kid profile the Quick panel button/key and Menu are blocked with the honest Kids notice; a parent can still use the profile button/Profile switch path if allowed.

## Profiles, switching, PIN, Kids restrictions and locked apps
- [ ] Settings, System, Profile: shows the current profile; menu has Switch profile, Enter/Leave Kids mode, Manage profiles (Add adult/kid, Rename, Delete with last-adult and current rules, Set PIN/Change PIN/Remove PIN for the current profile) and Kids allowed apps; help states that Kids mode is launcher-level only and that custom tile art is shared/recent apps are TV-wide filtered.
- [ ] Add an Adult and a Kid profile (up to 8; 9th is refused with the limit notice); rename a profile; delete choices are guarded (last Adult cannot be deleted; deleting the active profile falls back safely). Existing personalisation is preserved on rename, and switching profiles gives each one its own Home style/order/folders/names/wallpaper/look/tile shape/widgets/posters/chip/glass/calm/greeting.
- [ ] Switch profile from the top-bar profile button, Profile settings and Quick panel. Adult → Kid requires the current Adult PIN (no PIN shows the guide to set one and never enters unpinned Kids mode); Kid → Adult requires that Adult's PIN; Adult → Adult with a PIN requires the target's PIN, without a PIN switches directly; Kid → Kid and Kids → no-PIN Adult are blocked honestly. On switch the old overlay/grab/focus/media session is gone and the new profile's walls apply; no old Kid-disallowed content flashes.
- [ ] Set a 4-digit and an 8-digit PIN through the on-screen pad (digits, Delete, Clear, OK/Next, Cancel; optional hardware digits work): confirm mismatch shows the inline error, wrong PIN shows the status, dots never reveal digits, and Cancel/Back cancels the action. No plaintext PIN appears in logs or UI. Remove PIN requires the current PIN when set.
- [ ] PIN cooldown: enter the wrong PIN repeatedly; after 5 failures the pad shows "Too many tries. Wait Ns." and disables input, doubling after each further 5 up to 5 minutes; a correct PIN resets it; a force-stop resets it; reopening the app during cooldown keeps the wait (process-memory throttle).
- [ ] Locked apps (adult profile): choose apps in Settings, System, Locked apps (kid gets the honest "for adult profiles" notice). Opening a locked app asks for the current profile's PIN; Cancel does nothing, a wrong PIN counts toward cooldown, a correct PIN launches exactly once. With no PIN set the guide notice appears and nothing launches. Unlocking works from tiles, folder panel, search, Up Next and Now Playing.
- [ ] Kids restrictions: in a Kid profile only allowed, non-hidden apps appear on Home, Apps, folders, All apps, search, Up Next, recent apps, Now Playing widget/chip and hero; hidden allowed apps stay hidden. Settings, search, app menus (tile/hold-OK), grab/reorder, Quick panel, power menu and switching away without an Adult PIN are blocked with honest notices; deep links/Watch Next intents to non-allowed or hidden packages are blocked; the Kid profile cannot become an Adult via any path. Default allowed list is empty and the checklist omits hidden apps.
- [ ] The TV-wide recents and shared tile art limitation is understood: a Kid-opened app can appear in an Adult's recent list (filtered only for visibility) and an Adult's custom tile picture can appear for an allowed app in a Kid profile in 0.9; per-profile isolation is 1.0 work.
- [ ] A TalkBack pass, RTL layouts, system text-size and high-contrast mode are not part of 0.9.4 and are checked later; the D-pad/focus checks in the next section are the 0.9.4 requirement.

## Network activity receipt and Privacy
- [ ] Settings, Privacy shows live state of weather, remote posters and the opt-in update check, Offline mode, Network activity and This build's SHA-256 fingerprint; every row opens the right screen and returns focus safely.
- [ ] Turn Weather on briefly, fetch a poster/update check, then open Privacy, Network activity: entries show time, host (no paths/query), kind (Picture/JSON) and outcome (Allowed/Blocked/Succeeded/Failed); allowed followed by succeeded/failed appears as documented; no URL path, query, body, token or credential is shown; the list is bounded (30 entries) and the intro explains the outcomes. Clear empties the list and counts, stays local, and the receipt is excluded from backups.
- [ ] Offline mode blocks Weather, remote posters and Check now at once and the receipt shows the blocked result with no request; the Offline build shows "None in this build" and never touches the network.
- [ ] The receipt is not written to backups (export, inspect/restore: old receipt remains untouched/absent as designed); a broken recorder does not break requests.

## Language picker and pseudo locale
- [ ] Settings, Appearance, Language offers System default and English in the release build, plus Pseudo (test) only in debug builds. Choosing English changes UI copy and date/clock formatting; returning to System default follows the TV language/time format without a stale cached value; the Activity recreates and returns focus to the Language row.
- [ ] In a debug build, Pseudo displays bracketed accented text across screens, menus, dialogs, widgets and setup; placeholders stay ordered/valid and long pseudo copy does not clip badly in rows, buttons, tiles, PIN pad or overlays; release build hides Pseudo and an old stored pseudo setting falls back to System default.
- [ ] No machine-translated language packs are present (broad language packs are 1.0 work); date/time formatting matches the chosen locale and survives app restart.

## Update check (live GitHub check, check only)
- [ ] Settings, System, Check for updates shows Off by default. No request happens on boot, on opening Settings, or while Off. The menu has Off/Check now when off; choosing Check now opts in and shows the result notice after the request on the background thread (UI stays responsive).
- [ ] With the network reachable and Offline mode off: one request to the fixed `api.github.com` latest-release path returns the latest tag; notice says either a newer version is available (with tag and "never downloads or installs an update and never opens a browser", telling you to visit GitHub on another device) or "You are up to date" with the latest tag and "nothing was downloaded". No download/install/permission prompt/browser opens; package list is unchanged.
- [ ] While enabled the menu offers Check again and Turn off; Turn off persists false and a stale in-flight result after opt-out does not show as a result; Check again uses one request. Offline mode or the Offline build shows the honest unavailable notice and sends nothing (offline build value shows Unavailable); network failure/bad response shows the honest unavailable/response notice without rendering remote HTML/body. A successful/failed attempt appears in Network activity as host `api.github.com`, JSON, with no path leaked.
- [ ] The fixed host/path, 48 KB cap, strict JSON tag_name parsing, SemVer comparison and no-browser/download/install rules are unit-tested off-device; the live TV test only confirms the real request/notice/focus path.

## Privacy and What's new
- [ ] Settings, Privacy matches the website privacy page: three optional network features, defaults (Weather/update check off, remote posters Wi-Fi/Ethernet default), Offline mode, receipt, permissions list, signing fingerprint. No analytics, accounts, crash reporting, ads; no extra permission or host appears anywhere.
- [ ] `res/raw/changelog` What's new displays the 0.9.4 notes offline, with readable bullets and no HTML comments or placeholder markers; long notes scroll with Up/Down and stay readable on a 720p TV and all layout sizes/preview widths; missing/unreadable notes shows the honest fallback and still closes.
- [ ] Settings, About shows version 0.9.4 (and build variant), credits and licences; What's new opens the notes and Back returns to the About row; Privacy opens and returns focus to `about`.

## D-pad, Back and focus safety
- [ ] Every new overlay (folder panel, Search, Quick panel, ProfileSwitch, ProfileSettings menus/prompts, PinPad, AppChecklist, Backup menus/notices/Restore confirmation, Privacy Network activity, WhatsNew) traps focus on its controls, handles Up/Down/Left/Right without leaving the overlay, and Back closes/cancels to a live focus target (opener, same row, folder tile or Home's first tile fallback) without double-closing or leaving focus on a detached view.
- [ ] Menus opened from a folder panel return to the folder tile on Back as documented for the single-overlay lifecycle; opening search/menus during an active grab never stacks overlays; hiding the top bar (Movie night) never makes Up/Back target a hidden control.
- [ ] Light performance tier: no new animation/blur/per-frame work in new overlays, PIN pad, profile switch, search, backup notices or quick panel; idle Home at rest still draws 0 frames after a 25 s settle (as 0.8.3/0.8.4). Check focus lift/scale still works on Light where designed.
- [ ] Take screenshots (`adb exec-out screencap -p > shot.png`) of: Home (both styles, compact/expanded hero), folder panel, Search results, OLED / Midnight Home + screen saver, Quick panel + Movie night, Profile switch/PIN pad, Backup menu/notice, Privacy Network activity, Language menu (debug pseudo) and update-check result.

## Benchmark plan
Run from the repository root on the same TV and record device state first (`docs/MEASURING.md` has the method):
```
tools/bench.sh -s onntv.lan:5555 --out docs/data/bench.json
```
- [ ] Run with the release build installed, default Home/accessibility states recorded, and screen-off timeout noted; do not touch the remote while it runs. The script measures shangOS, Luma TV and the stock launcher, restores the original Home at the end, and writes the JSON only when the JSON check passes.
- [ ] Check `python3 tools/bench-json.py --check docs/data/bench.json`, then regenerate the site with `python3 tools/build-site.py` so the home page table names the measured versions and says which are stale; the site hero APK size stays as published until the release is published.
- [ ] Record the benchmark paragraph in `CHANGELOG.md` / `docs/dev/TV-CHECKS-0.9.4.md` (and copy `CHANGELOG.md` to `res/raw/changelog`, `cmp -s` clean) after the run; this scaffold contains no benchmark numbers.

## Restore TV state
Before the run, record: original default Home component, screen-off timeout
(`adb shell settings get system screen_off_timeout`), whether the accessibility service
"shangOS power button" was enabled, and which test build/version was installed. After the run:
- [ ] Restore the TV's original Home screen (setup wizard `--uninstall` or the bench script's exit restore) and leave the TV's own home and setup apps enabled; check `./shangos.sh -s onntv.lan:5555 status`.
- [ ] Turn off the shangOS power-button accessibility service if it was off before, and restore the original screen-off timeout; undo any test Private DNS change if one was made.
- [ ] Remove test-only backups/APKs/photos from the TV if they were added, keep or remove the installed release as intended, and confirm `adb logcat -b crash -d` has no shangOS crash from the run.

## Results on the TV (to be filled by the lead after the run)
Device, date, build variants and exact results go here; do not paste results until the run has actually
been done.


## Results on the TV (run 2026-12-21)

Device: onn. Full HD Streaming Device (Android 14, 1280x720, API 34), connected as
`onntv.lan:5555`. Installed first as the debug 0.9.4/35 build over the existing 0.8.4/30 install
(same local dev signing key, no data reset), then the release 0.9.4/35 build over the debug build.
The TV's stock Home and setup apps stayed enabled; the test PIN, test Kid profile, test backup and
test Spotify/Free TV sessions were removed/closed, and Look returned to Original, Tile shape to
Standard, Home rows to Continue + Apps and Check for updates to Off afterwards.

What was checked on the TV:
- **Upgrade in place from 0.8.4:** prefs migrated to schema 4 with a seeded Adult profile `me`
  ("Me") owning the existing personalisation; Content first, app order, recent apps, weather cache
  and wallpaper/theme data stayed; What's new opened after the update. With the 0.9.4 CHANGELOG
  bundled, What's new showed the 0.9.4 notes (scrollable, closes with Back and records the version
  seen). A visual bug where the notes text drew below the panel and collided with the scroll hint
  was found on the TV and fixed in `WhatsNew` (`setClipChildren(true)`/`setClipToOutline(true)`);
  rechecked on the TV with the fixed build.
- **Content first, top chrome, Search, Home rows and compact hero:** Content first Home rendered
  with the two top pills (tabs left; clock/status/quick/power right), no overlap at 1280x720. The
  Search key opened the Search overlay on Home with All apps below (44 apps); typing `spot`
  filtered live to 1 app (Spotify), with the IME and Back returning to Home. Tapping the Home tab
  returned to the all-apps panel; the panel showed its Search pill and the `1 of 44 · SmartTube
  beta` counter with Squircle/Soft/Standard tile corners visibly changing. Settings, Home, Home
  rows changed from "Continue + Apps" to "Continue + Recently + Apps"; Down from a Continue card
  paged to the separate "Recently opened" row with the compact hero band, and Reset restored the
  default.
- **Now Playing and top-bar chip:** started Spotify playback ("Homebody", Rob49). On returning to
  Content first, the top-bar Now Playing chip showed Previous/Play-Pause/Next + "Homebody"; the
  hero switched to the source/title/artist, Pause/Previous/Next, progress bar and `0:12 / 2:01`;
  Continue watching's first card was the live Now Playing artwork with a progress bar. Paused from
  the media key and confirmed the paused state; the widget/hero used the shared session (no
  duplicate service or new permission).
- **Profiles, PIN and Kids mode:** set a 4-digit PIN through the D-pad PinPad (dots, Next, repeat,
  "PIN set"; only a salted PBKDF2 hash was stored in prefs, no plaintext); added a Kid profile with
  one allowed app (ABC News Live); switched Me -> Kid with the Adult PIN (Activity recreated) and
  confirmed Kid Home showed only that allowed app, a profile `K` button, and blocked Settings,
  Search, Menu/Quick panel and menus with the "Not available in Kids mode" notices; switched
  Kid -> Me with the PIN and confirmed the Adult profile restored. Removed the PIN and deleted the
  test Kid profile afterwards. (Edge observation: pressing the hardware Search key while a noticed
  overlay was already open let Google TV's system search open; the app itself never stacked its
  own search overlay.)
- **Quick panel and Movie night:** the Quick panel opened from the Menu key and listed only
  Screen saver, Movie night, Settings and Switch profile (inputs absent on this TV); choosing Movie
  night hid the whole top bar and dimmed Home with no bar controls focusable; Menu opened the
  panel with "End movie night", and ending it restored the bar and focus to the focused tile.
- **OLED / Midnight and tile shapes:** switching Look to OLED / Midnight made Settings/Home pure
  black with dimmed glass/cards and no wallpaper hero backdrop; switching back to Original restored
  the Aurora wallpaper and normal wallpaper rendering (wallpaper photo kept). Tile shape changed
  visibly between Standard, Squircle and Soft and persisted in the active profile; restored to
  Standard.
- **Language / pseudo:** the Language menu showed System default, English and (debug build only)
  Pseudo (test). Pseudo bracketed/accented the Settings labels, tabs and buttons across the screen
  with placeholders intact; returning to System default restored English and the TV locale. The
  clock in the debug pseudo locale rendered its AM/PM suffix with a visible pseudo artifact; not
  present in English/System default (debug-only pseudo path).
- **Check for updates (live):** Settings, System, Check for updates showed Off by default; choosing
  Check now persisted `update_check=true`, made one background request to `api.github.com`, and
  showed "You are up to date. The latest release tag on api.github.com is 0.8.3; nothing was
  downloaded." (the local 0.9.4 build is newer than the published tag); no browser, install prompt
  or download opened. Privacy then showed "Weather + Posters + Update check" and Network activity
  listed `api.github.com · JSON · Allowed/Succeeded` with host only (no path); choosing Turn off
  later persisted `update_check=false`.
- **Privacy and network receipt:** Privacy showed Network Allowed, Weather On, Remote posters
  Wi-Fi and Ethernet, Network activity (entries), Up Next/Usage/Notification access, and This
  build 0.9.4; Network activity listed host/kind/outcome entries for api.github.com and
  api.open-meteo.com and CloudFront images with no paths or queries, and Clear was focused.
- **Backup and restore (SAF):** Settings, System, Backup & restore -> Back up settings opened
  Android's resolver (selected MiXplorer with Just once, since this TV has no DocumentsUI) and
  saved `shangos-backup.zip` (1,492 bytes) in Download with the "Backup saved ... not encrypted"
  notice. The ZIP contained format 1 / schema 4 settings with profiles, Home rows, look/tile
  shape and no PIN hash, receipt or restore keys. After changing Look to OLED and Tile shape to
  Soft, Restore from file picked the same ZIP through MiXplorer, showed "Restore settings? This
  replaces your current shangOS settings and pictures." with Cancel focused, and confirming
  recreated the Activity with Tile shape back to Squircle / Look Original while the existing
  PIN hash was preserved (PINs are excluded from backups). Test backup removed afterwards.
- **Benchmark (release 0.9.4/35 installed, Performance Light as set on the TV, saved Content
  first Home, `tools/bench.sh -s onntv.lan:5555 --perf light --out docs/data/bench.json`):**
  shangOS 0.9.4 - 101.4 MB idle PSS, 129.7 MB after 10 returns, 0.2 % idle CPU, 515 ms median
  first frame, 227 ms median return; Google TV Home 1.0.1041211748 - 129.7/133.6 MB, 0.2 %,
  992 ms, 132 ms; Luma TV 2.5 - 79.3/136.4 MB, 4.4 %, 622 ms, 132 ms. `tools/bench-json.py
  --check` passed and the site was regenerated from `docs/data/bench.json`; the script restored
  the TV's original Home (`com.google.android.apps.tv.launcherx/.home.HomeActivity`).

Not exercised on the TV in this run (covered by unit tests/build gates or deferred): creating/renaming
folders, app rename and custom tile-picture picking/import/reset through the picker; locking an app
and unlocking it with the PIN from every surface; the PIN cooldown countdown; Inputs/Screen saver
actions in the Quick panel; right-to-left/TalkBack/high-contrast checks (1.0 work); offline build on
a TV; 1080p/4K preview sizes (debug preview sizes remain off-device). The local `tools/audit.sh`
and `docs/TESTING.md` are excluded developer artifacts and stay uncommitted.

TV state restoration at the end of the run: TV's original Home component restored by the bench
script, stock launchers/setup app re-enabled, accessibility services restored to the original
`dev.vodik7.tvquickactions.free/...KeyAccessibilityService` state, screen-off timeout 600000,
Bluetooth re-enabled (it had been turned off temporarily because the Onn remote was emitting
repeated POWER/CHANNEL_DOWN key events during the test), and the 0.9.4 release build left installed.
