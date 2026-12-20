# Design: Glass (0.8.1)

The look of the app, in one page. Every colour is a token in `Theme`, every corner in `Metrics`, every surface comes from `Ui`; a screen that needs a colour or a radius takes it from there. Nothing here has been seen on a TV by the author: `docs/dev/TV-CHECKS-0.8.1.md` lists what to look at.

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
- **Corners:** tiles and glass surfaces 24, rows and Content first tiles/cards 12, the tab marker 18, buttons and switches fully round.
- **Typeface:** Inter, bundled (res/font), Regular and Medium.
- **Plain words:** sentence case, short.

## Tokens
| Token | Value | Use |
|---|---|---|
| `Theme.INK` / `WHITE` | `#1D1D1F` / `#FFFFFF` | text on a pale wallpaper / text on dark and the focus fill |
| `Theme.glass`, `veil`, `line` | white 12% (pale: 55%); white 19% (pale: 44%); white 12% hairline | glass: the plain fill, over frost, its edge |
| `Theme.focusFill` / `focusInk` / `restFill` | white 96% / ink / white 14% (pale: white 90%) | a focused control, its text, a resting one |
| `Theme.primaryFill` / `primaryInk` | white 95% / ink (pale: ink / white) | the Content first hero's solid primary action at rest |
| `Theme.PANEL`, `PANEL_VEIL`, `PANEL_LINE` | `#1C1C1E` at 96% / 94%; white 14% | dialogs, menus, the widget editor |
| `Theme.BACKDROP`, `SURFACE` | `#111113`, `#1C1C1E` (opaque) | the first-run guide's backdrop and card |
| `Theme.PANEL_FOCUS`, `PANEL_ROW`, `PANEL_FOCUS_INK` | white 98%, white 8%, ink | rows in a panel |
| `Theme.DETAIL`, `DETAIL_ON_FOCUS` | white 70%, `#5E5E63` | second lines of text |
| `Theme.BUTTON_MAIN` | white 24% | the main button of a step (the others are `PANEL_ROW`) |
| `Theme.ON`, `OFF`, `OFF_ON_FOCUS`, `KNOB`, `BLUE` | `#34C759`, white 20%, ink 18%, white, `#0A84FF` | switches, and an input widget's toggle |
| `Theme.white(a)` / `black(a)` | white / black at alpha `a` | text and washes on always-dark panels; no raw hex in screens (`tools/lint.sh`) |
| `Theme.SCRIM`, `SCRIM_DEEP`, `FULL_PANEL`, `SHADE`, `SHADE_LIGHT` | black 65% / 70% / `#0B0B0D` 95% / black 50% / `#F2F2F5` 45% | menus, dialogs, Privacy/Licences, the Settings shade |
| `Theme.DOT_ON` / `DOT_OFF` (and `_LIGHT`) | white 90% / 28% (ink 85% / 25%) | the widget board's page dots |
| `Theme.widgetFill(light)` / `widgetLine(light)` | white 95% / 22% (and ink 20% line) | widget card fill and hairline |
| `Theme.CHIP`, `WARNING`, `SUN`, `MOON` | `#2C2C2E`, `#FFB84D`, `#FFC857`, `#F2EEDD` | icon stack back, offline warning, widget art |
| `Metrics.RADIUS` = `CARD` / `CONTROL` / `CONTENT_RADIUS` / `MARKER` | 24 / 12 / 12 / 18 units | tiles and glass / rows / Content first tiles and cards / the tab marker |
| Type scale | `DISPLAY` 34 to `MICRO` 11 | `Metrics` |

## Components
- **Tile** (`AppTile`, `AppArt`, `TileMotion`, `Shine`): the app's icon on a card tinted from its colour with a soft sheen; on focus it lifts, tilts, takes a thin white rim and a shadow in the icon's colour, a highlight crosses it, and the name fades in.
- **Tab bar and clock capsule** (`Chrome`): glass; the current tab is a rounded marker that glides between tabs.
- **Content first Home** (`ContentHomePage`, `ContentHero`, `ContentHeading`, `WatchRail`): the second way to arrange Home. It follows the glass rules above and adds none: the programme's picture is a bitmap faded in the one place it is made (`Backdrop.wide`: clear to the left for the text, clear downwards for the rows); the hero's source row carries a small app badge and the app's name, the title is bold and the meta, two-line description (360-unit column) and progress use the smaller type steps; its primary button is the one solid white rest state (`Theme.primaryFill`/`primaryInk`), so the only bright anchor sits beside the picture. Bright bold sentence-case row titles (`ContentHeading`) sit well clear of the focused lift. The app shelf uses `GridSpec.content`'s smaller 16:9 tiles and tighter gaps (112 x 63 and 12-unit gaps at Comfortable: 7 columns, 8 at Compact, 5 at Cozy), and Continue watching cards use the same 12-unit corner (`Metrics.CONTENT_RADIUS`) with the shared rim, lift and shadow. No accent colour: the only colour is the picture. Heights are laid out from the bottom up (`ContentLayout`), so the cards keep clear of the safe margin and the all apps handle and the hero keeps clear of the tab bar at every layout size; Cozy leaves the description out rather than reach further up.
- **Rows** (`Overlays.row`, `valueRow`, `SettingsScreen`, `WidgetEditor`): name on the left, value on the right; the focused row is the white block; switches are the shared `Switch` (a track and a knob) and all focusable rows are made by `Ui.focus`.
- **Button** (`Overlays.button`): a pill; the main one is brighter glass, the others faint; focus makes either white.
- **Screen saver** (`AmbientDream`): the wallpaper full screen, dimmed, a slow drift and zoom (Ken Burns), a radial vignette, one large light clock with the date above it. It changes corner every four minutes with a fade, which also keeps any bright shape from burning in. No glass, no card, no accent: the picture is the design. Still on the Light tier or with animations off.
- **First-run guide** (`SetupGuide`): the name and "3 of 11", one segment per step, a large title, short text, the choices on a card, and Back / main / Skip at the bottom, all on one flat backdrop. The Home step shows a QR code for the "make shangOS your Home screen" page (`HOME_URL`, `res/drawable/qr_home.xml`, made by `tools/qr-drawable.py`).

## Rules for code
- A new colour is added to `Theme` with a name and a use; a new corner is `RADIUS`/`CARD`, `CONTROL`, `CONTENT_RADIUS` or `MARKER`.
- Text on a fill must pass `ThemeTest`'s contrast checks (4.5 to 1 for body text, 7 to 1 on dark panels).
- Nothing is drawn per frame that was not already: no new blur, no new hardware layer, no allocation in `onDraw`, `onKey` or scroll callbacks. Panel fades are the only `withLayer()`.
- The Light performance tier gets the same colours and corners; only frost and gliding light are off there.
