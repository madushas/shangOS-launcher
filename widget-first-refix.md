# shangOS: widget-first redesign spec (Home, Settings, screensaver)

For an implementing UI agent. Follow it literally. Where something is not specified, stop and ask; do not invent.

## 0. Ground rules

1. All coordinates are launcher design units on a **960 × 540** stage (`ui.pos(w, h, x, y)`). Never use raw pixels.
2. Widget-first Home (`HomeStyle.WIDGETS`, the default) is the main target. Do not replace it with content-first Home. Do not change `ContentHomePage` / `ContentLayout`.
3. Colours come only from `Theme`. No accent colour. White (ink on pale wallpaper) means focus, green means a switch is on.
4. Font: Inter via `Ui.face`. Text sizes allowed: `DISPLAY 34, TITLE 22, HEADING 18, BODY 15, CAPTION 13`. The only exceptions are clock numerals (64 on Home, 144 on the screensaver). Do not use sizes below 13.
5. Text box height = `ceil(size × Metrics.screenTextScale() × 1.25)` per line. Never a literal such as 16 or 17.
6. Safe area: x 48–912, y 27–513. No text or focusable view outside it (focus scale may spill up to 8 units).
7. Every change must work with: light and dark wallpaper, OLED look, high contrast, text Normal/Large/XL, RTL, reduced motion, Frosted glass off, Kids profile.
8. No new permissions, network calls or third-party libraries.
9. One phase per commit (section 6). Run the tests after each.

## 1. What exists today (verified in code)

| Area | Geometry | Source |
|---|---|---|
| Top bar and status capsule | y 18–58 | `ChromeLayout` |
| Greeting (42) and date (16) | x 48, y 96, width 392; poster 128×72 at x 784 | `Hero.build`, `Metrics.homeHeroY` |
| Widget row | x 48, y 190, 864 × 186, gap 16, one row, horizontal pages | `WidgetBoard` |
| Page dots | y 380 | `WidgetBoard.DOTS_Y` |
| App row | viewport y 388; tiles 140×79; labels end about y 513 | `GridSpec.home`, `Metrics` |
| Widget widths | Up Next 560, Weather 288, Inputs / Control / Music 424, Sun & moon / Glance 300 (growable to 560) | `WidgetCatalog` |

## 2. Issues

### 2.1 Widget Home (layout)

| ID | Issue | Why it matters | Fix |
|---|---|---|---|
| H1 | Only one row of cards is visible. The rest sit on hidden pages, signalled by 6-unit dots. | A widget-first screen that hides most widgets. | Two-row grid (3.1). |
| H2 | Pages are packed greedily by width. With Weather off (the default), Up Next (560) does not fit beside Inputs (424), so page 1 is one centred card starting at x 200. | First launch looks unfinished and breaks the x 48 edge. | Fixed cell sizes and hole filling (3.2). |
| H3 | A greeting takes y 96–178 while the cards are squeezed into 186. | The largest text carries the least information. | Move time and date into a card. |
| H4 | Dots (380–388) touch the app viewport (388). | No breathing room. | New vertical rhythm. |
| H5 | Widget text runs from 10.5 to 13.5. | Hard to read from a sofa. | 13 minimum. |
| H6 | Cards use fixed inner boxes (`Widget.header` is 16 high, `Tile` name is 17). | Text clips at Large and XL. | Rule 0.5 plus content tiers (3.4). |

The earlier audit's count of 48 clipping boxes did not include these widget internals, so the real number is higher.

### 2.2 Settings

| ID | Issue | Fix |
|---|---|---|
| S1 | Row name box (x 24–344) overlaps value box (x 312–552) in `SettingsScreen.render`. | Horizontal layout with weights. |
| S2 | Fixed 392-high panel; at XL fewer than three rows are visible. | Full-height list (4). |
| S3 | A change is described in words at the bottom; its effect on Home is not shown. | Preview column. |
| S4 | Side rail plus boxed panel leaves a cramped double container. | Category pills and an unboxed list. |

### 2.3 Screensaver

| ID | Issue | Fix |
|---|---|---|
| A1 | Shows only date and time. | Optional information column (5). |
| A2 | The clock fades and jumps between four corners every 4 minutes. | Small frequent drift plus an occasional side swap. |

### 2.4 Bugs to fix regardless of the redesign

| ID | Bug | Fix |
|---|---|---|
| B1 | `SearchPanel.wireField` consumes OK, so a dismissed keyboard cannot be reopened when there are no results. | On OK with zero results, call `showKeyboard()`. |
| B2 | `NameEditor` and `TextPrompt` are centred; the TV keyboard probably covers their buttons (confirm on device). | Make `NameEditor` use `TextPrompt`; anchor at top margin 28 like `CityPicker`. |
| B3 | `PinPad` digit grid mirrors in RTL. | `grid.setLayoutDirection(View.LAYOUT_DIRECTION_LTR)`. |
| B4 | `ProfileRules.launchUri` checks the posting app's package ahead of the intent's real target. | Check the hint, `intent.getPackage()` and component package; all must pass. Add tests. |

## 3. Home: the board is the screen

```
y 18  [Home  Apps  Settings]                         [status  profile  power]
y 76  ┌───────────────────────┐ ┌───────────────────────┐
      │                       │ │ 21:04       4° Clear  │
      │  Up Next   (L)        │ │ Thu 24 December       │
      │  artwork fills card   │ └───────────────────────┘
      │                       │ ┌──────────┐ ┌──────────┐
      │  Title    ▬▬▬▬──      │ │ Inputs   │ │ Control  │
y 404 └───────────────────────┘ └──────────┘ └──────────┘
y 420 [app]   [app]   [app]   [app]   [app]   [app]
y 497              name of focused app only
      x48                                              x912
```

### 3.1 Grid

- 4 columns × 2 rows. Cell 204 × 156, gap 16.
- Column x: 48, 268, 488, 708. Row y: 76, 248.
- Sizes: **S** 1×1 = 204×156. **W** 2×1 = 424×156. **L** 2×2 = 424×328.
- No greeting hero and no backdrop image on widget Home. `ContentHeroState` is untouched.
- The clock in the top capsule is hidden while the Clock card is on the visible page.

### 3.2 Sizes and packing

| Widget | Allowed | Default |
|---|---|---|
| Clock (new; date, time, weather if enabled) | S, W | W |
| Up Next | W, L | L |
| Now Playing | S, W, L | W |
| Inputs | S, W | S |
| Control | S, W | S |
| Weather | S, W | off (Clock shows it) |
| Sun & moon, Glance | S, W | S |

Default order: Up Next L, Clock W, Inputs S, Control S, then Now Playing, Sun & moon, Glance on page 2.

Algorithm (pure class `BoardPacker`, unit tested, replaces `CardFit` use in `WidgetBoard`):
1. Take enabled, available widgets in the user's order.
2. Place each in the first free position, scanning row by row then column by column, at its chosen size.
3. If it does not fit on this page, try its smaller allowed sizes, largest first. If none fit, start a new page.
4. When a page is finished, fill holes: walk cards in order and give each the next larger allowed size if the added cells are all free.
5. Cells still empty stay empty and the group stays anchored at x 48. Never centre.

Required tests: default set; Weather on and off; no inputs; Kids (no Inputs or Control); one widget; all widgets off (then use the current no-widget layout).

Persist a size per widget id in `Prefs` (include it in backup and restore, with a migration default). In `WidgetEditor`, OK on a card opens a menu: Move, Size, Turn off.

### 3.3 App dock

- 6 tiles, 134 × 75, gap 12, x 48–912, y 420–495, radius 12.
- Name shows under the focused tile only: CAPTION, y 497–513.
- "Layout size" setting maps to 7 / 6 / 5 tiles: compact 112 wide gap 13.3; comfortable as above; cozy 160 wide gap 16. Height = width × 9/16, bottom-aligned to y 495.
- "Two rows of apps" keeps today's behaviour (no widgets).

### 3.4 Card anatomy

- Radius 24, `Ui.glass` at rest, padding 16.
- Header: CAPTION medium, alpha 0xCC, top left.
- One primary value per card (DISPLAY on S, clock numerals 64 on Clock W). At most two supporting lines in BODY or CAPTION.
- Content tiers replace shrinking: Normal shows all; Large drops the third line; XL also drops the header where the icon already identifies the card. Cards never change size with text size.
- S Inputs and S Control: one summary ("HDMI 1", "Wi-Fi connected"); OK opens the full controls in an overlay. W shows the individual `Tile` buttons.
- Up Next L: artwork fills the card, bottom scrim `Theme.black(0x99)`, title HEADING, progress bar 3 high. Behaviour on OK is unchanged.

### 3.5 States

| State | Behaviour |
|---|---|
| Focus | Scale 1.03, white 2-unit ring (ink on pale wallpaper), elevation 10. Card fill does not turn white. |
| Loading | Card keeps its size with two static placeholder bars. |
| Empty Up Next | "Nothing to resume" and one line saying what fills it. |
| Permission needed | One sentence and an "Allow" pill. |
| Error | One sentence saying what to do. Card keeps its size. |

### 3.6 Focus map (LTR; mirror left and right in RTL)

- Left/Right/Up/Down go to the nearest card in that direction by overlap, then by distance.
- Up from row 1: the current page's top tab.
- Down from the lowest card in a column: dock tile nearest horizontally. Up from the dock returns to the last focused card.
- Right from the last column: next page, focusing its leftmost card at the same height. No next page: nudge.
- Back on page 2+: return to page 1. Keep `BackPolicy` behaviour otherwise.
- Initial focus stays on the last used app.
- Page indicator: dots right-aligned at x 912, y 408, only when there are 2+ pages.

### 3.7 Motion

Focus 200 ms with `Motion.EASE`. Page change: keep `WidgetBoard.show`. Reduced motion or LIGHT performance tier: apply end states instantly.

## 4. Settings: list with a live preview

```
y 76   [Appearance] [Motion] [Home] [Privacy] [System]
y 136  ┌ Wallpaper        Daybreak › ┐    ┌──────────────────┐
       └─────────────────────────────┘    │  preview 392×220 │
         Layout size   Comfortable ›      └──────────────────┘
         Text size          Normal ›       Choose the picture
         Frosted glass         (on)        behind Home.
y 505    High contrast        (off)
```

- Category pills: x 48, y 76, height 40, gap 8. Selected but unfocused: `Theme.white(0x29)`.
- List: x 48–488, y 136–513, scrolls. Row height `rowHeight(52)`, gap 8, radius 12, no surrounding panel.
- Row: horizontal layout, padding 20, name (BODY, weight 1, ellipsized), 16 gap, value or switch (wraps content, max 180).
- Preview: x 520–912, y 136–356. Below it the focused row's description: BODY, up to 4 lines, y 372–470.
- Preview is a lightweight custom view, not a second Home: wallpaper thumbnail plus rectangles for cards and tiles, reflecting wallpaper, layout size, tile shape, glass and contrast. Text size shows a sample word. Rows with no visual effect show the existing thumbnail or nothing.
- Keys: Left/Right on pills switches category immediately. Down enters the list at the last row used. Up from row 1 returns to the selected pill. Back in the list goes to the pill, Back on a pill goes Home. Left/Right in the list do nothing.
- Keep `SettingsRows` ids, actions and search deep links. `focusRow` and `showSectionOf` must still work.

## 5. Screensaver

```
                                                  4°  Clear
Thursday 24 December                              Now playing
21:04                                             [track, artist]
```

- Date: HEADING 22 medium, x 64, y 262. Time: 144, `sans-serif` regular, tabular numerals, x 64, box y 296–470.
- Information column: x 600–896, bottom at y 470, BODY, right aligned, no cards, at most two entries: weather, then now playing.
- New setting "Show details on screen saver", **off** by default, since others in the room can read it. Never show programme titles for a locked app or in a Kids profile.
- Weather: use cached data only. Do not add a fetch from the dream.
- Burn-in: every 60 s move the whole block to a new offset within ±24 units, fading over 700 ms; every 30 minutes swap the two columns' sides. Keep the pan, vignette and dimming.
- OLED look: black background, time alpha 0xB3.
- Reduced motion: no pan or fade; position still changes.

## 6. Order of work and acceptance

| Phase | Content | Done when |
|---|---|---|
| 1 | B1–B4 | Each has a test or a written device check. |
| 2 | S1, then section 4 | No overlap at XL with pseudo-locale; at least 5 rows visible at XL. |
| 3 | `BoardPacker` and tests | All cases in 3.2 pass; no card outside x 48–912. |
| 4 | Cards and dock (3.3–3.7) | No clipped text at XL; every card reachable by D-pad and returns. |
| 5 | Screensaver | 1 hour run: no static position longer than 60 s. |

After each phase: `./build.sh debug`, unit tests, `tools/check-ui-strings.py`, `tools/check-translations.py`. All new strings go in `strings.xml`. Expect to update `MetricsTest`, `CardFitTest` and `tools/verify-claims.sh` checks deliberately, never by deleting assertions. Screenshot each screen at 720p and 1080p, Normal and XL, dark and pale wallpaper.

## 7. Not verified

Nothing here has been run on a device. Geometry comes from source. The insides of Glance, Sun & moon, Inputs, Control, the widget editor and backup code were not reviewed in full: read them before phases 3 and 4. The 156-high card is the main risk; prototype Up Next, Inputs and Control at XL first. If they do not fit, raise this before changing the grid.

## 8. Sizes per screen resolution

| Element | Units | 720p px (×1.333) | 1080p px (×2) | 4K px (×4) |
|---|---|---|---|---|
| Stage | 960 × 540 | 1280 × 720 | 1920 × 1080 | 3840 × 2160 |
| Card S | 204 × 156 | 272 × 208 | 408 × 312 | 816 × 624 |
| Card W | 424 × 156 | 565 × 208 | 848 × 312 | 1696 × 624 |
| Card L | 424 × 328 | 565 × 437 | 848 × 656 | 1696 × 1312 |
| Card gap | 16 | 21 | 32 | 64 |
| Dock tile | 134 × 75 | 179 × 100 | 268 × 150 | 536 × 300 |
| Settings row (Normal) | 440 × 52 | 587 × 69 | 880 × 104 | 1760 × 208 |
| Settings preview | 392 × 220 | 523 × 293 | 784 × 440 | 1568 × 880 |
| CAPTION text | 13 | 17 | 26 | 52 |
| BODY text | 15 | 20 | 30 | 60 |
| HEADING text | 18 | 24 | 36 | 72 |
| Screensaver clock text | 144 | 192 | 288 | 576 |
The stage is 960 × 540 units. 8K is ×8. Many 4K TVs render apps at 1080p and upscale, so check the reported display size. Text pixels also grow with the text-size settings.

Decode Up Next artwork to the card's pixel width, with a lower cap on low-RAM devices.