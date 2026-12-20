# Architecture

Plain Java, no libraries in the app, one process, one Activity. Package `dev.madusha.shangos`, folder `src/dev/madusha/shangos`.
Layout is in "design units" (1/960 of the screen width) so one design fits any TV.

| Class | Responsibility | May depend on |
|---|---|---|
| `MainActivity` | The composition root: builds the parts in a fixed order, wires them (`Navigator.wire`, `Lifecycle.wire`) and forwards the Activity's callbacks. 341 lines; budget under 400 (`tools/lint.sh`) | everything below |
| `Navigator`, `BackPolicy` | Showing a page, `Chrome.Host`, and the Back key. `Navigator` fills a `BackPolicy.State`, asks `BackPolicy.decide` (pure: one `Action`, first matching row wins) and carries it out | `Pages`, `Chrome`, `Overlays`, `SettingsScreen`, `BackPolicy` |
| `Lifecycle` | Creating, resuming, pausing, trimming and tearing down: the prefetch window (`PREFETCH`), pause of wallpaper and grids, the crash-guard early exit | the parts `MainActivity` hands it in `wire` |
| `OverlayLink`, `WallpaperLink`, `DaylightLink`, `SetupLink`, `PagesLink`, `PickerLink`, `SettingsLink`, `DebugHooks` | The small `Host` adapters, one narrow interface each (they were inner classes of `MainActivity`): each answers exactly what its collaborator asks, with the launcher's parts | the interface they implement, and the parts they forward to |
| `Pages`, `HomePage`, `AppsPage` | `Pages` is the facade `MainActivity` and the links talk to (`Pages.Host`, which extends `AppGrid.Host`); it builds whichever `HomePageView` the Home style asks for. `HomePage`: greeting, hero, widget board and Home's row (one row, or two rows without widgets). `AppsPage`: the Apps tab's grid. Neither knows about the other or about the panel below Home | `AppGrid`, `Hero`, `WidgetBoard`, `AppOrder`, `Selection`, `Feedback` |
| `AppGrid`, `GridSpec`, `Selection` | One scrolling grid of apps (Home's row, the Apps tab or the panel): owns the scroll (`CalmScroll`, `Glide`), the `TileGrid`, the tile `Host` and the selected app. Everything that differs between the three is a constructor parameter (`GridSpec.home/apps/panel`, a `Page` callback, a `Selection`): there are no mode flags. `GridSpec` also carries the tile style (columns, width, height, gap, radius, label size) because Content first (`GridSpec.content`) uses smaller shelf tiles without changing the other grids | `TileGrid`, `GrabController`, `AppOrder`, `Feedback`, `AppRepo` |
| `GrabController` | Pick up a tile, move it, put it down (Menu key, OK-hold, or Move in the app menu). Pure, over three interfaces (`Grid`, `Host`, `Order`): moves are made in place on the grid and the order is saved once, when the tile is put down (or on `reset()`). `GrabControllerTest` runs it with a fake grid | none (Java only) |
| `TileGrid`, `TileSlots` | The recycling grid of tiles (below) and its arithmetic (pure, `TileGridTest`: pool size, which slot a row uses, which rows are alive for a scroll position, where to snap before a far jump) | `AppTile` (`TileSlots`: none) |
| `GridTitle` | The words of the panel's title, "37 of 142 · name" (pure, `GridTitleTest`); the view is in `AllApps` | none |
| `AppTile`, `TileMotion` | One app tile: card, label (on focus, or always when Names on tiles says so), focus motion, the d-pad, Page and Menu keys between and on tiles. A tile is made once and **bound** to an app and an index (`bind(App, int)`): it is re-used as the grid scrolls. Its size, radius and column count come from its `GridSpec`, not the global layout size | `GridSpec`, `Host` interface (`select`, `launch`, `menu`, `follow`, ...), `AppArt`, `Ui`, `Theme` |
| `HomePageView`, `ContentHomePage`, `ContentHero`, `ContentHeading`, `WatchRail`, `ContentItem`, `ContentLayout`, `HomeStyle`, `NowPlayingSession`, `Playback` | The second Home (Settings, Appearance, Home style = Content first). `HomePageView` is what `Pages` needs of a Home page; `HomePage` (Widgets first) and `ContentHomePage` implement it and `Pages` picks one each time Home is built. `ContentHomePage` composes `ContentHero` (the focused thing, large: source app badge and name, SemiBold title, line, optional description, primary action and, for a live session, Previous/Play-Pause/Next with a progress line; cross-faded high-resolution backdrop), Home's one row of apps (the same `AppGrid`, `GridSpec.content` flat-focus shelf tiles scaled by layout size), SemiBold `ContentHeading` row titles, and `WatchRail` (live Now Playing first, then Watch Next programmes, then recently opened apps without repeats, plus an inline access prompt). `NowPlayingSession` is the one reader of Android media sessions shared by `NowPlayingWidget` and Content first (artwork, toggle/previous/next); `Playback` holds pure position/format arithmetic (`PlaybackTest`). `ContentItem` (pure: the words of a programme, app, live session or access card, `ContentItemTest`), `ContentLayout` (pure: where everything sits for every layout size, card overlay metrics, nearest-card focus, shelf sizes/columns and scrolling, `ContentLayoutTest`), `HomeStyle` (pure, `HomeStyleTest`) | `AppGrid`, `AllApps`, `Posters`, `Backdrop`, `WatchNext`, `RecentApps`, `Resume`, `AppRepo`, `Feedback`, `Metrics`, `Theme`, `Ui`, `ChromeLayout` |
| `Hero` | The title and line above the tiles: greeting and date, the focused app and when it was last opened, or a widget's line; cross-fades | `Prefs`, `Recency`, `Ui`, `Host` interface |
| `Chrome`, `ChromeLayout` | What stays while pages change: the left-anchored pill of tabs with its sliding marker, the right-anchored capsule with status icons, tabular clock and power, and the shade behind Settings; `ChromeLayout` holds their responsive metrics and pill radii (pure, unit tested) | `Ui`, `Theme`, `Host` interface |
| `SettingsRows`, `SettingsRow`, `SettingsScreen`, `SettingsPages` | Settings as data (below). `SettingsRows`: the catalogue, pure (`SettingsRowsTest`). `SettingsRow`: a catalogue row with its runtime value or switch. `SettingsScreen`: the sections list, the scrolling rows, the preview card and the one renderer. `SettingsPages`: binds each catalogue id to what it shows and does | `Overlays`, `ScreenHost`, `Prefs`, `PrivacyScreen`, `SetupGuide`, `AboutScreen`, `WallpaperPicker`, `NameEditor`, `HomeScreen`, `WeatherSettings`, `ScreenSaverSettings`, `AppsSettings`, `Host` interface |
| `WallpaperPicker`, `NameEditor`, `HomeScreen` | Dialogs opened from Settings: live wallpaper picker, the name field, making shangOS the TV's home screen and the way back | `Overlays`, `ScreenHost`, `Prefs`, small `Host` interfaces |
| `AppLauncher` | Opening an app (its window grows out of the tile) and remembering it, and the menu: first position, hide, App info, Uninstall | `AppList`, `Prefs`, `Overlays`, `Host` interface |
| `StageLight` | The room light: the focused app's colour behind the tiles and a slight dim, two cross-faded gradient views (nothing per frame) | Android only; driven by `Wallpaper` |
| `WatchNext`, `RecentApps`, `Resume`, `Posters` | Android TV's Continue watching list (read off the main thread, newest programme per app), the apps used most recently (usage access when granted, else shangOS's saved recent list; shared by Up Next and Continue watching), the words for a programme ("Continue: ... · 18 min left", pure and unit tested), and programme pictures through `Net` | `Net`, `Images`, `Prefs` |
| `AllApps` | Home as two panels on one stage (all apps below Home, optional): the slide, the header capsule, the grid's title, which panel may take focus. Owns a `HomePage` and the panel's `AppGrid` | `HomePage`, `AppGrid`, `Feedback`, `Motion`, `GridTitle` |
| `BoardLink` | What the widget board asks of the launcher (`WidgetBoard.Host`), answered with the launcher's parts | `Pages.Host`, `Feedback`, `Hero` |
| `CalmScroll` | A scroll view that does not jump to the focused child, so `Glide` decides the movement | none |
| `Glide` | Chases a scroll target a share per frame, so a held key bends the course; `step` is pure and tested | `Choreographer` |
| `AppOrder` | Which apps to show and in what order: saved order, hidden apps, sort. Pure but for the repo and prefs reads | `AppList`, `AppRepo`, `Prefs` |
| `IconStack` | A few app icons in overlapping circles (the handle of the panel below Home) | `AppRepo` |
| `AppSkeleton`, `Rise` | The shimmering placeholder row while apps load; the first appearance of Home | `Ui`, `Shimmer`, `Motion` |
| `GridJump` | Where a move lands among the tiles: one row, two or three while a key is held, a page, the next app starting with a typed letter; keeps the column and stops at the last tile. Pure, unit tested | none |
| `Pace` | Tells a quick repeat of a move from a single one, so full-screen effects can skip their long animation while the D-pad is held | Pure Java |
| `FrameStats`, `FrameProbe` | Debug only: logs late frames and whether the main thread or the GPU caused them (`adb logcat -s shangOS/frames`) | Pure Java / `FrameMetrics` |
| `Layers` | Debug only: switches the wallpaper, tiles, tile shadows and tile clipping off one at a time (`--es shangos.layers`, read on a cold start by `Screen.show` and by `onNewIntent`), to find which layer makes frames late | `Wallpaper`, `AppTile` |
| `PageMotion` | The entrance of a page: its parts fade in while sliding a little from the side the tab bar moved towards | `Ui`, `Motion` |
| `WallpaperArt` | Fits a wallpaper picture to the screen and draws the legibility veil over it (called by `Wallpaper` off the main thread) | Android graphics only |
| `PhotoStore`, `PhotoProvider` | "Your photo": the picture kept in private storage, and the write-only door for it, protected by DUMP so only adb can use it (`shangos.sh wallpaper`); `PhotoStore.importFrom` also takes a picture chosen in the system picker | `Wallpaper`, `Prefs`, `Images` |
| `Cities`, `CityPicker`, `Places`, `WeatherSettings` | Where the weather is for: the built-in list of cities (`res/raw/cities.txt`, generated by `tools/cities.js` from GeoNames; parsed and searched on the TV, pure and unit tested), the picker shared by setup and Settings, the chosen or time-zone city, and the City and Temperature rows | `Prefs`, `Daylight`, `Overlays`, `ScreenHost` |
| `Frost`, `Backdrop`, `Shimmer`, `StatusIcons`, `Calm` | The 0.5 polish: blurred-wallpaper glass (pure box blur and the veil strength, unit tested), the hero's faded artwork, placeholders, VPN and offline icons, calm mode | Android only; `Ui` hands out glass |
| `ScreenSaverSettings`, `AppsSettings` | Settings rows with their own logic: whether Ambient is the screen saver, the Apps order and the hidden apps | `Overlays`, `PrivacyScreen`, `AppList`, `AppRepo` |
| `CrashGuard`, `SystemHome` | Two crashes in five minutes hand Home to the TV's own home (pure window logic unit tested); finding that home | `Prefs`, `HomeScreen` shares `SystemHome` |
| `Metrics`, `Screen` | Tile sizes and the layout size (one place for the tile count, unit tested), the corner radii (`RADIUS`, `CARD`, `CONTROL`, `CONTENT_RADIUS`) and the type scale (`DISPLAY` to `MICRO`): use these, not a number; how text grows with the screen (`textScale`, `textPx`, `labelSize`); the bottom safe margin and where Home (one or two rows) and Apps start (`SAFE`, `homeTilesY`, `appsViewportH`); when a name is shown (`nameAlpha`); the screen size the layout is built for, and the debug-only preview that lays out at 1080p or 4K and scales it down | `Prefs`, `AppTile`, `AppGrid`, `Ui` |
| `DisplaySettings` | Settings, Appearance rows: layout size, status icons, and the debug preview | `Overlays`, `Prefs`, `Metrics` |
| `Moon` | The moon's phase and lit fraction from the date (pure, unit tested) | none |
| `SunMoonWidget`, `GlanceWidget` | Home widgets: Sun and Moon (the arc and moon disc), and System (network, storage, memory) | `Widget` (shares the launcher's `Ui` through `WidgetBoard.Host.ui()`, and holds the cards' shared header and focus), `Daylight`, `Formats`, `Metrics` (bars) |
| `PowerMenu`, `PowerService` | The power button opens the TV's own power dialog through an optional accessibility service that has no access to screen content; until it is on, the button explains how | `Overlays`, Android accessibility |
| `Formats` | The time and date in the TV's language and 12/24-hour setting; shared by the clock, the greeting and the screen saver | Android only |
| `Feedback`, `Performance`, `DaylightSync` | How moving feels (motion policy: the user's choice **and** the performance tier, so Light animates nothing; navigation sounds; last d-pad direction); the performance tier; sunrise and sunset switching the page colours | `Prefs`, `SonicFeedback`, `Performance`, `Hardware`, `Daylight` |
| `AppList` | Pure: which apps Home shows and in what order (saved order, pinned first, hidden), move first/left/right, hide, the recently-opened list. Unit tested | none |
| `HomeItem`, `Folders`, `HomeLayout`, `AppNames`, `HomeRows`, `AppSearch` | The 0.9.0 Personal Home pure models: top-level Home items (app or folder), folders and their safe codec/limits, saved layout migration/reconciliation/moves, custom app names, Content first row ids, and app search ranking. Unit tested | none |
| `Prefs` | Every saved setting: typed accessors, defaults, schema version, migrations. **Only** class with key names | Android prefs |
| `Net` | **Only** class that opens connections. Rules: https, port 443, public addresses, size/type caps, host-locked JSON | `Prefs`, `Flavor` |
| `AppRepo`, `App`, `AppMeta`, `AppCache` | Installed apps: change-driven discovery, last list kept on disk so Home appears at once, lazy pictures, byte-bounded caches, memory trim. **Only** class that registers receivers | `Dbg` |
| `Wallpaper`, `WallpaperEffects`, `WallpaperParallax` | `Wallpaper`: one picture in a plain hardware view (GPU-only bitmap), crossfade, release on trim; the look table. `WallpaperEffects`: slow glides of light on the render thread (stop on any key, pause when idle), `StageLight`, the tint. `WallpaperParallax`: the follow-parallax of the picture. `WallpaperEffects` asks the picture layer through a small `Scene` interface (is a picture shown, is the window focused, is it pale, its size); `WallpaperParallax` is given the picture's view | `Host` interface, `Hardware`, `Motion`, `Ui` |
| `Hardware` | Pure hardware classification (memory, bitness, cores) into Light / Balanced / Quality; `detect` only gathers the facts | Android only |
| `Overlays` | Menus, notices, full-screen panels, focus trapping and restoring | `Host` interface, `Ui`, `Theme` |
| `ScreenHost` | The five callbacks full-screen panels and Settings share (motion, sounds, post, back to Settings) | Android only |
| `PrivacyScreen` | The Privacy screen | `Overlays`, `ScreenHost`, `Prefs`, `Net` |
| `AboutScreen`, `LicensesScreen`, `Credits` | About, and the open-source licences with full texts (data in `Credits`, kept in step with `NOTICE.md`) | `Overlays`, `ScreenHost` |
| `SetupGuide`, `SetupPlan`, `SetupChoices`, `HomePick` | First-run guide (12 steps, all skippable): the frame (title, text, Back / Skip / Next, resume), `SetupPlan` (pure: the steps, their order, which apply, where to resume; the saved number is a stable step id), `SetupChoices` (layout size, names and All apps, Home's apps, widgets, screen saver: built from `DisplaySettings`, `ScreenSaverSettings`, `WidgetEditor`), `HomePick` (pure: chosen apps to saved order and hidden set). The last step shows a QR code to the website | `Overlays`, `PrivacyScreen`, `CityPicker`, `DisplaySettings`, `ScreenSaverSettings`, `WidgetEditor`, `AppRepo`, `AppOrder`, `AppList`, `Prefs`, `Host` interface |
| `Theme`, `Ui` | The design tokens (`docs/dev/DESIGN.md`): `Theme` colours (ink, white, glass, panel, scrim, white/black helpers; pure, `ThemeTest`); `Ui` makes shapes, glass and text from them and from `Metrics` (sizes, corners, type scale), and `Ui.focus` makes a silent focusable row or cell | `Metrics`, `Frost` |
| `Switch` | The settings switch: track, knob and its slide, shared by Settings and the widget editor | `Ui`, `Theme`, `Motion` |
| `WidgetEditor` | Settings, Home widgets: toggle, reorder, live miniature pages | `Overlays`, `ScreenHost`, `Prefs`, `WidgetBoard`, `Switch` |
| `AppArt`, `Shine` | A tile's picture (glass card tinted from the icon, banner or icon on a soft light) and its focus highlight | `AppRepo`, `Tint`, `Ui` |
| `Tint`, `Recency` | Pure: an icon's dominant colour and tile gradient; "Opened 2 hours ago". Unit tested | none |
| `AmbientDream` | The screen saver (a DreamService): the dimmed wallpaper drifting slowly (Ken Burns style) under a vignette, with a large clock and date that change corner every 4 minutes; still on the Light tier or with animations off | `Wallpaper`, `Prefs`, `Daylight` |
| `Widget`, `WidgetBoard`, `WidgetCatalog`, `*Widget` | Home widgets and their pages; `WidgetCatalog` is the one pure list of every widget's id, words, glyph, width and requirements (`WidgetCatalogTest`), and `WidgetBoard` builds the views | `Prefs`, `Net`, `Ui`, `Motion` |
| `Motion`, `Spring`, `Theme`, `Ui` | Curves, colour tokens, view helpers | Android only |
| `Images`, `Dbg`, `Flavor` (generated) | Safe decoding, debug-only logging, build flags | Android only |

The local policy checks enforce: sockets only in `Net`; preferences only in `Prefs`; receivers only in `AppRepo`; no
deprecated API; no debug hooks outside `Flavor.DEBUG`; per-variant permission lists; and `tools/lint.sh` keeps raw
colours inside `Theme` (only the palette/art data classes may hold their own).

Why not `LauncherApps` for the app list: it only lists CATEGORY_LAUNCHER activities, and many TV apps declare only
CATEGORY_LEANBACK_LAUNCHER. Why not AndroidX: no feature here needs it, and every library is code to audit and ship. The one exception is `androidx.annotation` in `libs/`, compile-only: `@NonNull`, `@Nullable`, `@MainThread` and `@WorkerThread` document nullability and threading for Android Studio, and nothing of it reaches the APK. Release and offline builds go through R8 (`proguard-rules.pro`): it shrinks and optimises but does not rename, so crash reports stay readable; debug uses plain d8; `SHRINK=0 ./build.sh release` skips it.

## Wallpaper design in one paragraph
A wallpaper that moves by about one pixel per second must not be redrawn ten times a second. The picture is a texture in an ordinary view; all
movement is a property animation the render thread runs without the UI thread. Glides come in bursts with pauses, never run while the user is
pressing keys, and are off entirely on the Light tier. The previous engine (separate surface layers redrawn continuously) cost 4% of a core
while idle and slowed focus animations on a small stick.

## Back
`BackPolicy.decide(State)` returns one `Action`; the first row that matches wins (`BackPolicyTest` has a test per row, and for the order between them):

| # | State | Action |
|---|---|---|
| 1 | a tile is picked up | put it down where it is |
| 2 | Settings, no dialog, a row has focus | focus goes to the list of sections |
| 3 | a dialog is open | ignored for a second after returning from a system page, else the dialog closes |
| 4 | any page but Home | show Home |
| 5 | Home, panel down, widgets past their first page | widgets to the first page, Home tab takes focus |
| 6 | Home, panel up | its grid scrolls to the top; when it is there, the panel slides down |
| 7 | Home, a grid is scrolled | to the top |
| 8 | Home, nothing to rewind | the Home tab takes focus |

## The tile pool
A grid of N apps has N / columns rows, but `TileGrid` makes only `TileSlots.poolRows(viewportH, rowH)` rows of tiles: the rows that fit (rounded up), one more for the partly visible edge, and `FOCUS_LEAD` (4)
rows for a held key that runs ahead of the scroll. Row `r` always uses slot `r mod pool`, so which tile shows an app needs no lookup. Tiles are bound (`AppTile.bind`) from the scroll callback, before the
frame draws; a bind cancels the tile's animations and motion and, if the tile still holds Android focus, announces the new app. Real Android focus stays on real views, so D-pad navigation is the platform's.
The focused row's slot is never taken by another row; a jump of more than `FOCUS_LEAD` rows beyond what is alive first snaps the scroll to just short of the target (`TileSlots.runway`) and `Glide` finishes it.
Sizes: 9 rows (45 tiles) on Comfortable, 9 (54) on Compact, 8 (32) on Cozy, for any number of apps. Moving a tile rotates the list (`TileSlots.rotate`) and binds only the tiles between the two places.

## Settings as data
`SettingsRows` lists every row once: a stable string id, its section, its kind (value or switch), its label and when it shows (`Rule`: always, only with All apps on its own tab, only when the tier animates, only in a
debug build). `SettingsPages` binds each id to a `SettingsRow` (current value, what a click does); it throws at start-up if a catalogue id is unbound. `SettingsScreen` has one renderer. Dialogs that return to
Settings pass the id, not a position. `tools/settings_rows.py` reads the catalogue's Java so `tools/build-site.py` builds the website's Settings table from it; `SettingsRowsTest` holds the list as 0.7.1 showed
it. Adding a row: add it to the catalogue, bind it in `SettingsPages`, and update the golden list in the test.

## Known structural debt
- `MainActivity` was 2,334 lines in 0.4.0 and 790 in 0.7.1; it is 341 now (`REFACTOR.md` has the slices). Largest classes now: `ContentHero` (598), `Wallpaper` (575), `WatchRail` (554), `SetupGuide` (553), `WidgetBoard` (497), `AppRepo` (487), `AppGrid` (458). `Prefs` and the other classes the unit tests compile must not name UI classes: `test/run.sh` compiles a fixed list. `AppRepo` reads its cached app list on its own background thread now, not in the constructor on the main thread.
- The wiring order in `MainActivity.onCreate` is load-bearing (parts are made before the parts that call them, then wired in two steps). It is tested only on a device.
- The website in `docs/` mirrors the Privacy and Licences screens by hand; they must be kept in step. The Settings table is generated from `SettingsRows`.
- Code style is enforced by `tools/format.sh` (google-java-format `--aosp`, shfmt) and `tools/lint.sh`.
- Strings are literals in code; they move to resources with the translations work.
- Android-dependent classes (`AppRepo`, `Wallpaper`, `TileGrid`, the Activity wiring) have no automated tests; only logic that runs off-device does.
