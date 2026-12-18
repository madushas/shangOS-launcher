# Plan: 0.8.0 (structure, then speed)

## Status (0.8.0 built; waiting for a TV run)
W1 to W6 are done and verified off-device (compile, 206 unit tests, lint); see `CHANGELOG.md` 0.8.0. Where the build departs from this plan:
- **W3 pool size.** The plan said "about 3 rows". The panel shows 3.35 rows (Comfortable) to 3.7 (Compact), so the pool is the visible rows, one more, and `FOCUS_LEAD` (4) rows of lead: 9 rows, 45 tiles, on Comfortable. Far jumps first snap the scroll to a runway, then glide.
- **W3 persistence.** Grab-and-move saves once on drop (OK, Back, pause, clear), not per step.
- **W4 site table.** Generated from `SettingsRows` by `tools/settings_rows.py`; the table is now in the app's order.
- **W5.** Done as a pure split; its `jank-layers.sh` / `jank-ab.sh` before/after runs are pending (`docs/dev/TV-CHECKS-0.8.0.md`).
- **Not done / not possible here:** any measurement on a TV; `tools/build-site.py` could not be run (the repository copy lacked `tools/site/home.html`, the generated `docs/` pages and `docs/TESTING.md`).

For the agent that starts 0.8 while 0.7.1 is finished elsewhere. Base: 0.7.1 (versionCode 25). 0.7.1 is merged: it added `BoardLink` and `CalmScroll`, put Move in the app menu, and cut `AppPages` to 632 lines (see `PLAN-0.7.1.md`).
Read `AGENTS.md`, `docs/dev/ARCHITECTURE.md` and `PLAN-0.7.0.md` (work log) first. This file does not repeat their rules.

## Goal
- Remove the structural limits that made 0.7 awkward: two classes at their line cap, flags that cross-wire pages, a view per app tile.
- Then use the freed structure for speed and design: recycled tiles, cheaper focus, a data-driven Settings.
- Behaviour users see stays the same unless a work package says otherwise. Every package is shippable alone.

## Facts from 0.7.0 (check before relying on them)
| File | Lines | Problem |
|---|---|---|
| `MainActivity` | 790 / cap 790 | Lifecycle, page switching (`showPage`), Back (`handleBack`), intents, permissions, settings reload and wallpaper wiring in one class. Every 0.7 feature had to avoid adding a line. |
| `AppPages` | 632 / cap 700 (after 0.7.1) | Home page, Apps page, grab-to-move, focus helpers, the tile `Host`. Flags `quiet`, `owner`, `stage`, `stageLevel`, `tilesY`, `viewportH` exist only to let one class be Home, the Apps page and the grid below Home. |
| `Wallpaper` | 696 / cap 700 | Layers, effects (`StageLight`, ambient), follow and parallax together. |
| `AppTile` + `TileMotion` + `AppArt` | 303 + ~110 + ~150 | About five views per app (`face`, `art`, `label`, `shine`, ...), all built eagerly: one per app, 150 apps = 750 views. `index` is final and feeds navigation and parallax. |
| `SettingsScreen`, `SettingsPages` | 522, 476 | Rows are built by hand; row indexes are passed to `reload(row)` as arithmetic (`sizeRow + 3`) and break when a row is added or hidden. |
| `Hero` | 338 | One instance, one view; the grid below Home needs "no hero" via `quiet`. |

Leave alone: `Glide`, `GridJump`, `AppOrder`, `Prefs`, `AppRepo`, `Metrics`, `Motion`, `Feedback`, the widgets, `Net`, `CrashGuard`.

## Constraints that bit in 0.7 (do not relearn)
- No AndroidX, no new permission or host, Java 8 source level, zero compiler warnings, other classes at most 700 lines.
- Hardware layers: `withLayer()` is used for panel fades. `DaylightSync` and the tab transition deliberately have none: an `EGL_BAD_ALLOC` happened on the target stick when a page was rebuilt during an app start. Do not add full-screen layers there.
- Frosted glass (`Ui.glass`, `Frost`) samples the wallpaper by view position: do not cache a glass view in a layer that moves, or the frost lags.
- Focus: `AllApps` gates focus with `FOCUS_BLOCK_DESCENDANTS` on the panel that is off screen. Set it before calling `requestFocus()`.
- Held keys: a key repeat arrives about every 33 ms; `AppTile.onKey` drops every second repeat. Scroll with `Glide`, never `smoothScrollTo`.
- Nothing allocates per key or per frame in `onDraw`, `onKey`, or a scroll callback.
- The sandbox has no `aapt2`, `d8` or R8: it can compile every file against `android.jar` (a stub `R` is generated) and run the pure unit tests. 11 tests (`CrashGuardTest`, `FrostTest`) fail there only because that jar has no method bodies. The APK build and TV checks are the owner's.

## Work packages (order matters: W1, W2, W3, then W4 to W6)

### W1. Split `MainActivity`
Target: `MainActivity` under 400 lines.
- New `Navigator`: owns `page`, `showPage`, `animatePage`, Back (`handleBack`), the tab state and the Home-on-Home reset. Pure decisions go in a small pure class `BackPolicy` (inputs: page, overlay open, grab active, stage level, widget page, grid scroll; output: an action enum) with a JUnit test for every row of the Back table in the changelog.
- New `Lifecycle` (or keep in the Activity): onResume/onPause/onStop wiring, the `backGuardUntil` rule, `setup.refresh()`.
- Keep the narrow `Host` interfaces (`chromeHost`, `pagesHost`, ...) but move each next to the class it serves where it does not need the Activity's fields.
- Acceptance: behaviour identical; `MAIN_MAX` in `tools/lint.sh` lowered to the new size; a test list of the Back table passes.

### W2. Split `AppPages` into three
- `AppGrid`: tiles, rows, scroll, `Glide`, focus (`focusIndex`, `focusedIndex`, `find`, page keys), `reveal`. One class used three ways: Home's row, the Apps tab, the grid below Home. Parameters (viewport, rows, names, hero or not) are constructor arguments, not flags.
- `HomePage`: greeting, widget board, shelf title, the Home row (an `AppGrid` of one row). Owns what `AppPages` does for Home today.
- `GrabController`: pick up, move, drop, cancel; talks to an `AppGrid` through a small interface. Move the `moved`, `ignoreRelease`, `grabbed` state here.
- `AllApps` composes `HomePage` and an `AppGrid`; the `quiet`/`owner` pair disappears.
- Acceptance: no field named `quiet` or `owner` remains; `AppPages` is deleted (list it in `DELETE.txt`); every class under 500 lines.

### W3. One `TileGrid` view instead of a view per app (the performance package)
- A single custom `View` (or one `ViewGroup` with a small pool of tile views) that lays out `n` apps in rows, draws only the visible rows, and recycles. Target: at most ~3 rows of tile views alive, whatever the app count.
- Focus: either the pool's views keep real focus (simplest, keeps TalkBack/accessibility), or the grid draws its own focus state. Prefer real focus on pooled views.
- `index` becomes mutable (bind/unbind), so moving a grabbed tile swaps two slots and rebinds two views: no `fillTiles()`, no pref write per step (write once on drop). This is the deferred item E of 0.7.
- Keep: focus scale and tilt, label behaviour (`Metrics.nameAlpha`), tint from the icon, parallax `follow(index)`, `Names on tiles`.
- Measure before and after on a TV with 150 apps: heap (`dumpsys meminfo`), `gfxinfo` janky frames, time to build the Apps panel. Put numbers in the changelog.
- Acceptance: scrolling 150 apps with a held key shows no more janky frames than 0.7.0; memory with 150 apps is lower; grab-and-move works exactly as before (including Back and release without moving, which opens the menu).

### W4. Data-driven Settings
- A `Row` description (title, value supplier, action, optional preview, optional visibility) and one renderer in `SettingsScreen`. `SettingsPages` becomes lists of rows per section.
- `reload(row)` takes a row **id**, not an index. Hidden rows (Home layout while apps are below Home) are a `visible` predicate.
- The site's Settings table in `tools/build-site.py` is generated from the same lists (a small export in the debug build, or a test that fails when they differ), so the two cannot drift.
- Acceptance: adding a setting is one entry; the current rows, order and texts are unchanged (golden-list test).

### W5. `Wallpaper` split (only after the jank measurement)
- Run `tools/jank-layers.sh` and `tools/jank-ab.sh` on the TV first and record the result in the changelog. The 0.6.9 baseline reported 27.8% late frames on a Light-tier TV with animations off; the cause is still unknown. Suspects: full-screen layers, per-focus tint and shadow, the frosted capsule and cards.
- Then separate drawing layers, effects and follow/parallax into three classes; do not change a visual without the numbers.

### W6. Hero per panel
- `Hero` builds a view per call already; make the grid below Home own a small title (position counter "37 of 142" and the focused app's name) instead of "no hero". Optional: the same title style as the Home shelf.

## Tests to add
- `BackPolicyTest` (W1), `GrabControllerTest` with a fake grid (W2), `TileGridTest` for the pure binding math: which rows are alive for a scroll offset, slot swap on move (W3), `SettingsRowsTest` golden list (W4).
- Keep every existing test green; `test/run.sh` source list is fixed: add new pure classes to it.

## Release checklist (0.8.0)
`VERSION` (0.8.0, versionCode 26 if 0.7.1 is 25), `AndroidManifest.xml`, `README.md`, `CHANGELOG.md` (`## 0.8.0`), `docs/dev/ARCHITECTURE.md` (every new and deleted class), `ROADMAP.md`, `PLAN.md`, `tools/lint.sh` caps, `test/run.sh`, `tools/build-site.py`. Deliver a zip of changed files, `COMMIT_MESSAGE.txt` and `DELETE.txt`, as in 0.7.

## Non-goals
Leanback, Compose for TV, Hilt, Room, Media3, WorkManager (see `PLAN-0.7.0.md`: they do not fit this app). Folders, new widgets (the older "widgets pack" stays in `docs/dev/PLAN.md`), a redesign of the tile look.

## Risks
- W3 is the largest and the only one that can regress scrolling or focus: land W1 and W2 first, behind identical behaviour, and keep W3 on a branch until the TV numbers are in.
- Focus handoff between Home and the grid (`AllApps`) depends on the gating order described above; re-test it after W2.
- Do not edit `README.md` claims without checking them; the project's rule is that every statement is true.

## What 0.7.1 already did (do not redo)
Move in the app menu (`AppLauncher.menu(app, move)`, `AppPages.moveFromMenu`, `pickUp`), `CalmScroll` (the page, not Android, decides scrolling on focus), `Glide.reveal` look-ahead, the Cozy chevron handle, `BoardLink`. When splitting `AppPages` (W2), keep `showMenu`, `canMove`, `pickUp` together in `GrabController`.
