# Content first Home: what to look at on a TV

Checked on an onn. Full HD Streaming Device (Android 14, 1280x720) on 2026-12-20 with the 0.8.4 debug and release builds. 0.8.3's checks still apply; these are the new ones. Results and limits are at the end.

## Choosing the style
1. Clear the app's data and open it: the guide's third step is "How should Home look?" with one row, Home style. Choosing Content first and finishing the guide builds Home in the new style; Widgets first leaves Home as it was.
2. Settings, Appearance, Home style switches in either direction. With Content first the rows Home layout and (in Home) Home widgets are gone; with Widgets first they are back.
3. An existing install (update in place) still opens on Widgets first.

## Content first, on a TV with Watch Next (YouTube or Netflix with something half-watched)
- The hero shows the focused app's programme: its picture at the right and top, fading into the wallpaper at the left and bottom, its title, `S4 E3 · name · 18 min left`, a description (not on Cozy), the Resume button and a progress bar.
- Left and Right on the apps change the hero with the same short cross-fade as the other Home; holding a key does not load a picture for every app it passes.
- Down from the apps lands on the card nearest in position; Left and Right scroll the cards; Up returns to the apps; Down on a card slides to all apps (when All apps is below Home). OK on a card resumes the programme; on the hero button the same.
- Up from the apps lands on the Resume button, Up again on the tab bar, Down from the button on the apps.
- Back from the cards or the button goes where it does on the other Home.

## The edges
- Without the TV listings permission the row shows the Allow access card; OK asks, and the cards fill in when the answer comes (without a restart).
- Granted and a programme exists: the programme cards come first, then the apps used most recently (no repeat of an app that already has a programme), and the row scrolls to them.
- Granted but nothing watched: the apps opened most recently; with none, the one line "Shows and videos you start will appear here."
- Offline build, or posters set to off: no pictures, the card shows the app tile; the hero keeps the wallpaper.
- The three layout sizes, All apps below Home and on a tab, a dark wallpaper and Daybreak by day: no text under the tab bar, no card under the all apps handle, text readable on the picture.
- Light tier: no animation, nothing blurred; the picture still appears.
- Take screenshots (`adb exec-out screencap -p > shot.png`) of Home in both styles and of a focused card.

## Content first polish (prototype look)
- The hero carries a small source app badge beside the app name for a programme, a bold title, smaller meta/description/button type and a two-line description column (360 units); its primary action is solid white at rest and lifts with a shadow on focus.
- "Your apps" and "Continue watching" are bright, bold sentence-case titles aligned to the track; neither is covered by a focused tile or card.
- The app shelf uses smaller 16:9 tiles with tight gaps and the same 12-unit corner as the cards: seven columns at Comfortable, eight at Compact, five at Cozy. Continue watching cards keep the same corner, rim, lift and progress bar.
- Comfortable, Compact and Cozy, with All apps below Home and on the Apps tab: the stack clears the tab bar, the safe margin and the all apps handle; Cozy leaves the description out.

## The widgets (Widgets first)
- Every widget is its normal size: text and glyphs fit their cards on all three layout sizes, and the cards no longer have content running far outside them. The screen saver's clock is its usual size.
- Weather, System and Sun and Moon lift a little when focused and show the translucent highlight; the hero line says what they show. The corner radius does not change when focus arrives.
- Sun and Moon: the sun's path is lit up to where it is; the moon shows the right shape for a crescent, a half and a gibbous moon (compare with another moon app); the phase and the percentage are on two lines.
- System: the bars glide to a new value; one with 90 % or more is amber. Nothing stutters when Home appears (the readings are off the main thread).
- Leave Home to an app and come back: Control, System, Sun and Moon, Weather and Inputs keep updating (watch Wi-Fi in Control change after a minute).

## Results on the TV (2026-12-20)
Checked on an onn. Full HD Streaming Device (Android 14, 1280x720) with the 0.8.4 debug and release builds:
- Updating an installed 0.8.3 in place kept Widgets first and its settings. Fresh data opened the 12-step guide; step 3 is "How should Home look?" with one Home style row. Choosing Content first and closing with Skip setup built Content first.
- Settings, Appearance, Home style switched both ways. With Content first, Home widgets and the Appearance Home layout row are hidden; Widgets first brings them back.
- **Crash found and fixed:** with All apps below Home, Up from the first Appearance section (or the first row of a Settings section) asked for tab index 2 although the tab bar has only Home and Settings. `SettingsLink` now focuses the current page's Settings tab; rechecked with no crash.
- Content first with no Watch Next programmes: the cards are the recently opened apps (app tile, title, opened line). With no recent apps either, the one line "Shows and videos you start will appear here." shows.
- Follow-up, same day: with Jellyfin's Watch Next programme present, Content first showed its card first and then the recently used apps (SmartTube beta, Free TV, Sparkle TV, Radioline), skipping duplicates; the rest scroll into view.
- Follow-up with Free TV publishing Watch Next: its live programme card ("Sunday Holy Mass - Sinhala", "Verbum TV · New") appeared above Outlander with its description and Watch action; focusing it filled the hero with Free TV's title and description, and OK reopened Free TV on that channel through the deep link.
- Polish pass: verified at Comfortable (7 shelf tiles), Compact (8), Cozy (5) and with All apps on the Apps tab. A programme's hero showed the small source badge, bold title, narrow two-line description and solid white primary pill; an app's hero showed the bold app title, meta and solid Open pill. Bright bold row titles stayed clear of the focused tile/card lift at every size; shelf tiles and cards used the tighter 12-unit corners; cards stayed clear of the safe margin and the all apps handle; Cozy omitted the description.
- Revoking the TV listings permission showed the Allow access card. OK opened the system dialog; after Allow, the card disappeared and the row returned without a restart.
- Content first focus: Down from the apps lands on the nearest card; Up from a card returns to the nearest app; Up from the apps reaches the Open button, Up again the tab bar, Down from the button the apps; Back from the button or a card focuses the Home tab; Down from a card slides to All apps; OK on a card launched the app.
- Compact, Comfortable and Cozy, with All apps below Home and on a tab, all kept the hero, labels, cards and tiles clear of the tab bar and the bottom safe margin.
- Widgets first: all widgets offered by this TV (Inputs is unavailable on it) fit their cards at Compact, Comfortable and Cozy. The pages are Up Next + Weather, Control + Now Playing, Sun and Moon + System; Sun and Moon shows the sun's lit path, "Waxing gibbous" and "84% lit" on two lines; System and Sun and Moon show their hero lines and focus highlight.
- Not exercised on this TV: a programme's poster picture, progress bar and catch-up Resume card, and multiple-card scrolling beyond the first row, were not seen on a TV (their words and geometry are unit-tested); the 90% amber bar and the timers after leaving Home were not watched this run.
- Benchmark: `tools/bench.sh -s onntv.lan:5555` completed on the same TV for Google TV Home 1.0.1041211748, shangOS 0.8.4 and Luma TV 2.5; `docs/data/bench.json` and the website were regenerated from it. The TV's screen-off timeout, accessibility service and Home were restored afterwards.

## Content first: Now Playing, backdrops, cards and the top chrome (follow-up to check on a TV)

1. Copy the APK installed on the TV in place; no setting resets.
2. Top chrome on Home, Apps and Settings: a compact pill of tabs at the top left and a matching
   pill of status icons, time and power at the top right. Both sit the same distance from the top
   and the side margins, neither overlaps the other at 720p, 1080p or 4K (debug Preview size), and
   the selected-tab pill slides inside the bar without clipping its rounded ends. In Settings the
   time shows tabular digits and the power button has a round focus state; Up from the first
   Settings row focuses the Settings tab; Down from the Home tab reaches Home content.
3. Content first with no media and no Watch Next programmes: Home starts focused on the recently
   opened row / access card (not an app tile). Focus on an app tile shows its banner or calm tint
   behind the hero, hides the empty description line, and the hero's action button is readable on
   both a dark and a pale wallpaper; focus on it lifts and scales without changing contrast badly.
4. Play music in Spotify (or any media app) and return to Content first: a Now playing card is
   first in the row and focusing it fills the hero with the track, artist and artwork; Previous /
   Play-Pause / Next work if the app offers them; the progress bar and "m:ss / m:ss" advance once
   per second while playing and stop when paused; with no duration the bar is hidden. Widgets
   first's Now Playing widget shows the same track and controls.
5. With Watch Next programmes: Down from an app tile focuses the nearest card under the tile; Up
   from a card returns to the app above its centre; cards scroll fully into view between the side
   margins; a posterless programme shows the neutral placeholder, not the owning app's banner.
6. With All apps below Home: Down from the card row slides to All apps, Up returns to the same
   column in Content first's shelf (not the 5-column Widgets-first grid), and the all-apps handle
   stays clear of the cards.
7. Card overlays at Compact, Comfortable and Cozy: title, caption and progress bar never overlap
   or clip; focused cards lift and zoom their art without leaving the screen edges; the last card
   stays clear of the right margin.
8. Light performance tier: cards and tiles still lift/scale on focus (no tilt, sheen or glow there);
   idle Home at rest still draws 0 frames after a 25 s settle.
