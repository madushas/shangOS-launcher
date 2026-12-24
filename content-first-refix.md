# shangOS: content-first Home redesign spec

For an implementing UI agent. Follow it literally; if something is not specified, ask. Covers only `HomeStyle.CONTENT` (`ContentHomePage`, `ContentLayout`, `ContentHero`, `ContentRails`, `WatchRail`). The widget Home, Settings and screensaver are in `shangos-widget-first-ui-spec.md`; its ground rules (section 0) apply here too, and its bugs B1–B4 are not repeated.

## 1. Today (computed from `ContentLayout`, "comfortable", Normal text, All apps below off)

| Element | x | y | Size |
|---|---|---|---|
| Hero block | 48 | 87 | 480 × 143 |
| "Your apps" heading | 50 | 250 | 18 high |
| App row, 7 tiles of 112 × 63, gap 12 | 50–906 | from 272 | names always shown |
| "Continue watching" heading | 50 | 387 | 18 high |
| Cards 168 × 95, gap 12 | 50 | 418–513 | title 12.5, caption 10.5 |
| Backdrop | full screen | | decoded at most 1600 px wide |

The structure is sound: one hero that follows focus, then apps, then content. It needs fixing and enlarging, not replacing.

## 2. Issues

| ID | Issue | Evidence | Fix |
|---|---|---|---|
| C1 | **The Resume button disappears at larger text.** The hero collapses, hiding the button, progress bar, description and playback controls. | Comfortable tiles at 1.44 (XL plus a large system size); cozy tiles already at XL (1.25). `applyChrome` | Never hide the button. Drop text lines instead (3.3). |
| C2 | Card text is 12.5 and 10.5; headings and meta are small. | `ContentLayout`, `ContentHero` | 15 and 13 minimum. |
| C3 | Home shows only as many favourites as fit in one row (7 at comfortable), with no sign that there are more. | `GridSpec.content`, `maxRows = 1` | "All apps" tile (3.2). |
| C4 | The app row is as prominent as the content, in a "content-first" view. | 112 × 63 tiles above 168 × 95 cards | Larger cards, four across. |
| C5 | Backdrop is capped at 1600 px, so it is upscaled about 2.4× at 4K. | `ContentHero.backdropWidth` | Cap at 1920, keep 1600 or lower on low-RAM. |

## 3. Target

```
y 18  [Home  Apps  Settings]                              [status]
y 70  source                              backdrop fills the screen
      Title (34)                          with a left and bottom scrim
      meta
      description
      [Resume]  ▬▬▬──  24 min left
      Your apps
      [app][app][app][app][app][app][All apps]
      Continue watching
y 398 [ card ] [ card ] [ card ] [ card ] [ca…
y 513
      x48                                                   x912
```

The order (hero, apps, content) is kept, so focus behaviour and muscle memory stay.

### 3.1 Cards
- 204 × 115, gap 16, four fully visible from x 48 to 912, fifth peeking. Compact: five of 160 × 90.
- y 398–513 (388–503 with All apps below).
- Title BODY 15, caption CAPTION 13, padding 10, progress bar 3.
- Focus: scale 1.03 and white 2-unit ring (ink on pale wallpaper).

### 3.2 App row
| Layout size | Tiles | Tile | Gap |
|---|---|---|---|
| Compact | 8 | 96 × 54 | 13.7 |
| Comfortable | 7 | 112 × 63 | 13.3 |
| Cozy | 5 | 141 × 79 | 39.75 |

- Spans x 48–912. Name under the focused tile only.
- If there are more favourites than slots, the last slot is "All apps" and opens the Apps tab (or the lower grid when All apps below is on). Not shown while moving a tile.

### 3.3 Vertical layout (replaces the fixed positions)
Let `s` = text scale. `L = ceil(15 × s × 1.25)`, `N = ceil(13 × s × 1.25)`, `T` = app tile height, `B` = 513 (503 with All apps below).

1. `cardsY = B − card height` (115, or 90 for compact)
2. `railLabelY = cardsY − 8 − L`
3. `nameY = railLabelY − 4 − N`
4. `appsY = nameY − 4 − T`
5. `appsLabelY = appsY − 8 − L`
6. Hero runs from y 70 to `appsLabelY − 12`.

Hero lines, top to bottom: source `N`; title `ceil(34 × s × 1.25)`; 4; meta `N`; 4; description two lines `2N`; 8; button `ceil(32 × s)`. Width 480, description 360.

If they do not fit, remove in this order and stop as soon as they do: second description line, whole description, source, meta. **Title and button are never removed.** The hero keeps this height while focus is on the cards, so rows do not move.

Check: comfortable, Normal gives hero 70–244, app tiles y 283, cards y 398.

### 3.4 States
- Nothing to resume: show recently opened; if empty, one sentence saying what fills the row.
- Permission needed: keep the existing Allow card at the new size.
- Loading: static placeholders at final size, so nothing jumps.
- OLED: no backdrop, black background.
- RTL: mirror horizontally. Reduced motion: no crossfade.

### 3.5 Focus
Unchanged from today: Up from apps to the button; Down from apps to the nearest card; Up from cards to the nearest app; Up from the button to the current tab. "All apps" is a normal stop at the end of the row.

## 4. Sizes per screen resolution

| Element | Units | 720p px (×1.333) | 1080p px (×2) | 4K px (×4) |
|---|---|---|---|---|
| Stage | 960 × 540 | 1280 × 720 | 1920 × 1080 | 3840 × 2160 |
| Hero width | 480 | 640 | 960 | 1920 |
| App tile (comfortable) | 112 × 63 | 149 × 84 | 224 × 126 | 448 × 252 |
| Content card | 204 × 115 | 272 × 153 | 408 × 230 | 816 × 460 |
| Card gap | 16 | 21 | 32 | 64 |
| Title text | 34 | 45 | 68 | 136 |
| Card title text | 15 | 20 | 30 | 60 |
| Caption text | 13 | 17 | 26 | 52 |
| Button (Normal) | 112 × 32 | 149 × 43 | 224 × 64 | 448 × 128 |
| Side margin | 48 | 64 | 96 | 192 |
The stage is 960 × 540 units. 8K is ×8. Many 4K TVs render apps at 1080p and upscale, so check the reported display size. Text pixels also grow with the text-size settings.

## 5. Order of work

| Phase | Content | Done when |
|---|---|---|
| 1 | C1 (3.3) | Button visible at every layout size and text scale, with All apps below on and off. Unit test in `ContentLayoutTest`. |
| 2 | Cards and type (C2, C4) | No clipped or overlapping text; nothing outside y 27–513. |
| 3 | All apps tile (C3) | Reachable, correct with fewer, equal and more favourites than slots. |
| 4 | Backdrop (C5) | Sharp on 4K; no memory errors on a low-RAM device. |

Update `ContentLayoutTest` and `ContentHeroStateTest` deliberately; do not delete assertions.

## 6. Not verified

Positions come from the code's own layout functions; new positions are calculated, not rendered. Nothing was run on a device. Read `WatchRail` in full before phase 2. Check the hero title against long names and pseudo-locale.