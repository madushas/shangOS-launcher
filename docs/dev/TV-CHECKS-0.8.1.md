# 0.8.1: what to look at on a TV and in a terminal

0.8.1 includes 0.8.0, so first run `docs/dev/TV-CHECKS-0.8.0.md` (the tile pool, the split Wallpaper, the numbers marked `[TO BE MEASURED ON TV]`). Then, for the new look (`docs/dev/DESIGN.md`) and the first run. None of this has been seen yet; the numbers and the picture are the ones the tokens say, not a screenshot.

## The crash that stopped the app opening
With the TV's own launcher installed, make a debug build crash twice within five minutes, then open shangOS: the TV's launcher opens and shangOS does not crash again; after five quiet minutes it opens normally. If it ever stops opening again, `adb logcat -b crash -d | tail -60` (without `grep`) shows what crashed first.

## The look
Take a photo or a screenshot (`adb exec-out screencap -p > shot.png`) of each, on a dark wallpaper and on Daybreak by day (the pale one): Home (a focused tile: tilt, highlight, white rim, shadow, name fades in), the tab bar and clock capsule, the widgets, the All apps header and "N of M" title, Settings (every section), a menu, the name dialog, the city picker, the widget editor, the wallpaper picker, About, Privacy, Licences. Look for a corner that clips text, text too dim on Daybreak, a focus state that is not the white block, and a menu you can read the wallpaper through (it should be nearly opaque). The three layout sizes.

## The first run (clear the app's data, open it)
1. Welcome shows "1 of 11", eleven flat segments with the first one full, the title, the text, the card, and Next as the brighter button; the focus starts on Next.
2. Step through all 11; on each, the text sits above the card without touching it, and the buttons are inside the bottom margin. Permissions (up to five rows) must fit the card.
3. Every step has the same flat backdrop; Home never shows through, and nothing is previewed. In every step with a menu (Look, Layout, Names, All apps, Home apps, Widgets, Screen saver, Performance, City, Privacy): open the menu, press Back: the menu closes and the step is shown again; press OK on an item: the same.
4. Layout size and All apps: change them; the guide does not restart; press Done: Home starts over once at the new size. Open the guide again from Settings, Setup guide, change the size, finish: no stray restart in the middle.
5. Home apps: choose three apps, Done; when the guide closes, Home starts with those three in that order. "Hide the others" On leaves only them; choosing none puts the order back.
6. Widgets: a list of names with a tick; choose one to switch it, Back or Done to return; Home shows the choice when the guide closes.
7. Leave with the Home key half-way and open again: the same step. Skip setup on any step.
8. On a Light-tier TV (Settings, Performance, Light): the guide's fade-in is smooth .

## The install scripts (a terminal)
- `bash setup.sh`, finish an install: the QR code is under "Done" and a phone opens the guide. With no TV connected it is shown above "no TV found". `NO_COLOR=1`, `LANG=C`, a pipe and `--yes` show no QR.
- `setup.ps1` in Windows Terminal: the same. It was not run at all when 0.8.1 was made.

## The Home step
On a TV where shangOS is not the Home screen: the white card with a QR code and `shangos.madusha.dev/make-default-home` under it, beside the two rows. A phone scans it; the page opens (publish the site first: `python3 tools/build-site.py`, then commit `docs/`). Where shangOS already is Home, the step says so and shows no code.

## The screen saver
Choose shangOS Ambient (Settings, Screen saver, or `./shangos.sh ambient`), then start it now from the TV's screen saver settings ("Start now") or wait for the delay.
1. The wallpaper fades in over about two seconds, dimmed, with darker corners; a large clock and the date sit in the bottom left.
2. The picture drifts and zooms very slowly (about 90 seconds one way, then back) with no stepping or stutter. If it stutters on an old TV, set Settings, Performance, Light: it should then be perfectly still.
3. After four minutes the clock fades out, appears in the top right (then bottom right, top left, bottom left), and never sits closer than the margin to an edge or overscan. The minute changes in place without a flash.
4. Daybreak by day (pale): the dimming is lighter, the clock stays readable. A very bright photo: the clock stays readable.
5. Any key ends it at once and returns to Home. With the TV's animations turned off (Developer options, Animator duration scale off) it is still.
6. Leave it running for an hour: no restart, no growing memory (`adb shell dumpsys meminfo dev.madusha.shangos`).
