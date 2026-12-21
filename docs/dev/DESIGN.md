# Design: Glass (0.8.1)

The look of the app, in one page. Every colour is a token in `Theme`, every corner in `Metrics`, every surface comes from `Ui`; a screen that needs a colour or a radius takes it from there. Earlier TV checks are in `docs/dev/TV-CHECKS-0.8.1.md` and `docs/dev/TV-CHECKS-0.8.4.md`; the 0.8.4 Now Playing, Chrome and Content first polish pass is covered by unit tests and build gates, not a TV run.

**Theme statement:** clean, simple, modern, like tvOS: frosted glass over a wallpaper, big rounded corners, a white block for what has focus, and motion that is smooth because it is the same few curves everywhere.

## History, so it is not redone
- 0.8.0 and before: this look, with its colours and corners written out in each screen.
- 0.8.1 first draft ("Halo"): a violet accent, a blue-black with a violet glow, 28-unit corners. Dropped: it read as a generated interface.
- 0.8.1 second draft ("Lamplight"): flat, amber, small corners, a different typeface, no gloss. Dropped: it was not the glass look the app is meant to have.
- 0.8.1 now: the glass look above, with its values moved into `Theme` and `Metrics` so it is one place to change, and a calmer first-run guide.

## Rules
- **Glass, not decoration.** A surface over the wallpaper is frosted (the blurred picture, a light veil, one even hairline); it is never tinted a colour and never glows. On a pale wallpaper (Daybreak by day) the glass is white and the text dark.
- **No accent colour.** Neutral grey-black, white and the picture. The only colour is green on a switch that is on, the blue of an input widget's toggle and a widget tile's glyph disc when it is on. No violet, indigo or blue-black anywhere; `ThemeTest` fails if a surface leans blue.
- **White means "here".** The focused tile, row, tab or button is a white block with dark text (a dark block with white text on a pale wallpaper) and lifts a little; the tile also tilts and a highlight crosses it, the same few curves (`Motion`) on every screen. It is also the highest-contrast state, which is what a viewer across a room needs.
- **Dialogs and menus are dark and nearly opaque** (about 94%), whatever the wallpaper, so text never depends on the picture. In the first-run guide they sit on the guide's own flat backdrop: no step shows Home through, and no step has a live preview (choices are words).
- **Corners:** tiles use the saved `TileShape` preset over their base radius (Standard keeps 24; Soft 30 and Squircle 33 for a 24-unit base; Content first shelf tiles start from 12), never more than half the shorter side, glass surfaces 24, rows and Content first cards 12, the tab marker 18, buttons and switches fully round.
- **Typeface:** Inter, bundled (res/font), Regular, Medium and SemiBold (SemiBold for the Content first hero title and row headings).
- **Plain words:** sentence case, short.

## Tokens
| Token | Value | Use |
|---|---|---|
| `Theme.INK` / `WHITE` | `#1D1D1F` / `#FFFFFF` | text on a pale wallpaper / text on dark and the focus fill |
| `Theme.glass`, `veil`, `line` | white 12% (pale: 55%); white 19% (pale: 44%); white 12% hairline | glass: the plain fill, over frost, its edge |
| `Theme.focusFill` / `focusInk` / `restFill` | white 96% / ink / white 14% (pale: white 90%) | a focused control, its text, a resting one |
| `Theme.primaryFill` / `primaryInk` | white 95% / ink (pale: white 90% / ink) | the Content first hero's solid primary action at rest |
| `Theme.PANEL`, `PANEL_VEIL`, `PANEL_LINE` | `#1C1C1E` at 96% / 94%; white 14% | dialogs, menus, the widget editor |
| `Theme.BACKDROP`, `SURFACE` | `#111113`, `#1C1C1E` (opaque) | the first-run guide's backdrop and card |
| `Theme.PANEL_FOCUS`, `PANEL_ROW`, `PANEL_FOCUS_INK` | white 98%, white 8%, ink | rows in a panel |
| `Theme.DETAIL`, `DETAIL_ON_FOCUS` | white 70%, `#5E5E63` | second lines of text |
| `Theme.BUTTON_MAIN` | white 24% | the main button of a step (the others are `PANEL_ROW`) |
| `Theme.ON`, `OFF`, `OFF_ON_FOCUS`, `KNOB`, `BLUE` | `#34C759`, white 20%, ink 18%, white, `#0A84FF` | switches, and an input widget's toggle |
| `Theme.white(a)` / `black(a)` | white / black at alpha `a` | text and washes on always-dark panels; no raw hex in screens (`tools/lint.sh`) |
| `Theme.SCRIM`, `SCRIM_DEEP`, `FULL_PANEL`, `SHADE`, `SHADE_LIGHT`, `MOVIE_VEIL` | black 65% / 70% / `#0B0B0D` 95% / black 50% / `#F2F2F5` 45% / black 65% | menus, dialogs, Privacy/Licences, the Settings shade; Movie night's static veil over the launcher |
| `Theme.DOT_ON` / `DOT_OFF` (and `_LIGHT`) | white 90% / 28% (ink 85% / 25%) | the widget board's page dots |
| `Theme.widgetFill(light)` / `widgetLine(light)` | white 95% / 22% (and ink 20% line) | widget card fill and hairline |
| `Theme.CHIP`, `WARNING`, `SUN`, `MOON` | `#2C2C2E`, `#FFB84D`, `#FFC857`, `#F2EEDD` | icon stack back, offline warning, widget art |
| `Theme.BLACK` | `#000000` | pure black wallpaper and screen saver in the OLED / Midnight look |
| `Theme.glass/veil/line(light, oled)`, `panel*(oled)`, `widgetFill/Line(light, oled)`, `backdrop/surface/fullPanel(oled)` | OLED / Midnight dims glass (white 7%), veil (10%), line (8%), widgets (12%) and uses near-opaque black panels/overlays (`#000000` 98%), a pure black guide backdrop and near-black card surface (`#0C0C0C`); Original keeps the tokens above byte-for-byte | glass, cards, dialogs and overlays on the OLED / Midnight look |
| `LookPreset` (`Prefs.look`) | `original` / `oled`, labels Original / OLED / Midnight | the saved look; OLED / Midnight draws pure black without reading a photo, dims glass, stops wallpaper light and makes Ambient black |
| `TileShape` (`Prefs.tile_shape`) | `Soft` ×1.25, `Standard` ×1 (default), `Squircle` ×1.375, rounded and clamped to half the shorter side | the corner radius of app tiles from `GridSpec.radius` into `AppTile`, `AppArt`, `FolderTile` and Up Next cards; Content first cards keep `CONTENT_RADIUS` |
| `Metrics.RADIUS` = `CARD` / `CONTROL` / `CONTENT_RADIUS` / `MARKER` | 24 / 12 / 12 / 18 units | tile base radius and glass / rows / Content first tiles and cards / the tab marker |
| Type scale | `DISPLAY` 34 to `MICRO` 11 | `Metrics` |

## Components
- **Tile** (`AppTile`, `AppArt`, `FolderTile`, `TileMotion`, `Shine`, `TileShape`): the app's icon, folder preview or custom art on a card tinted from its colour with a soft sheen, clipped to the selected `TileShape` preset (Soft, Standard or Squircle); on focus it lifts, tilts, takes a thin white rim and a shadow in the icon's colour, a highlight crosses it, and the name fades in.
- **Tab bar and clock capsule** (`Chrome`, `ChromeLayout`): compact full-height pills anchored to the left (tabs) and right (status, tabular clock, quick-panel button and power) edges, so they stay responsive at every screen size; the current tab is a pill that glides between tabs. Both share the same height and glow-free glass fill. The quick-panel button uses the shared sliders glyph and the same white focus pill; it sits between the clock and power and keeps the existing tab, chip and power focus order.
- **Quick panel and Movie night** (`QuickPanel`, `QuickActions`, `MovieNight`): the Quick panel is one full-screen dark overlay (`Theme.fullPanel(ui.oled())`) with a left list of focusable value rows using the normal white focused pill and an info card on the right; only actions that work on the TV are listed. Movie night is a static 65% black veil over the launcher (`Theme.MOVIE_VEIL`) with the whole top bar hidden (tabs, chip, status, clock, quick panel and power), ambient glides, room light and parallax off, and no new animation or blur. Quick panel stays fully readable and focusable while movie night is on, and Menu or the button opens it; toggling movie night off restores the top bar and effects at once.
- **Privacy network activity** (`PrivacyScreen`, `NetReceipt`): the Network activity screen uses the same full-screen dark panel (`Theme.fullPanel(ui.oled())`) with a two-column list of compact read-only entry lines and a single focused Clear pill; plain-language intro explains allowed, blocked, succeeded and failed.
- **Content first Home** (`ContentHomePage`, `ContentHero`, `ContentHeading`, `WatchRail`, `ContentItem`, `NowPlayingSession`, `Playback`): the second way to arrange Home. It follows the glass rules above and adds none: backdrop pictures are composed off the main thread at screen resolution from the poster, the focused app's banner or a calm tint, and cross-faded from old to new without blanking (`Backdrop.wide`, `Backdrop.tint`); on the OLED / Midnight look no full-screen backdrop is composed, added or shown (nor the Widgets-first hero backdrop), so Home's background stays pure black, while small content cards and posters remain. The hero's source row carries a small app badge and the app's name, the title uses bundled Inter SemiBold and the meta, two-line description (360-unit column) and progress use the smaller type steps; its primary button is solid at rest (`Theme.primaryFill`/`primaryInk`) and lifts on focus, with distinct light-wallpaper focus fill. A live media session (Now Playing) takes the first card and a hero takeover with Play/Pause, Previous/Next and a ticking progress line with no new permission or service; it starts focused when nothing else is, and an app tile with no picture uses its banner cover-fitted or a calm tint. Row titles are bright sentence-case SemiBold (`ContentHeading`), clear of the focused lift. The app shelf uses `GridSpec.content`'s smaller 16:9 tiles, tighter gaps (112 x 63 and 12-unit gaps at Comfortable: 7 columns, 8 at Compact, 5 at Cozy), cover-fitted banners, calm icon tints, always-on names and flat focus (no tilt, sheen, accent glow or room light). Continue watching cards are 16:9 with the same 12-unit corner (`Metrics.CONTENT_RADIUS`), the shared rim, lift and shadow on every tier, a stronger bottom shade, non-overlapping title/caption/bar geometry, an art zoom on focus and placeholder art for posterless programmes; recent apps are distinct cards and the access prompt is inline. Heights are laid out from the bottom up (`ContentLayout`), so cards keep clear of the safe margin and the all apps handle and the hero keeps clear of the chrome at every layout size; Cozy omits the description and a compact hero collapses the empty description band.
- **Rows** (`Overlays.row`, `valueRow`, `SettingsScreen`, `WidgetEditor`): name on the left, value on the right; the focused row is the white block; switches are the shared `Switch` (a track and a knob) and all focusable rows are made by `Ui.focus`.
- **Button** (`Overlays.button`): a pill; the main one is brighter glass, the others faint; focus makes either white.
- **Screen saver** (`AmbientDream`): the wallpaper full screen, dimmed, a slow drift and zoom (Ken Burns), a radial vignette, one large light clock with the date above it. It changes corner every four minutes with a fade, which also keeps any bright shape from burning in. On the OLED / Midnight look the background is pure `Theme.BLACK` with no picture, vignette, drift, fade or zoom, and the clock still changes corner every four minutes. No glass, no card, no accent: the picture is the design. Still on the Light tier or with animations off.
- **First-run guide** (`SetupGuide`): the name and "3 of 11", one segment per step, a large title, short text, the choices on a card, and Back / main / Skip at the bottom, all on one flat backdrop. The Home step shows a QR code for the "make shangOS your Home screen" page (`HOME_URL`, `res/drawable/qr_home.xml`, made by `tools/qr-drawable.py`).

## Rules for code
- A new colour is added to `Theme` with a name and a use; a new corner is `RADIUS`/`CARD`, `CONTROL`, `CONTENT_RADIUS` or `MARKER`; a tile corner comes from `TileShape` over its base radius, never a raw number in a screen. The OLED / Midnight look uses `Theme`'s `oled` token overloads, never a raw black in a screen.
- Text on a fill must pass `ThemeTest`'s contrast checks (4.5 to 1 for body text, 7 to 1 on dark panels).
- Nothing is drawn per frame that was not already: no new blur, no new hardware layer, no allocation in `onDraw`, `onKey` or scroll callbacks. Panel fades are the only `withLayer()`.
- The Light performance tier gets the same colours and corners; only frost and gliding light are off there.
