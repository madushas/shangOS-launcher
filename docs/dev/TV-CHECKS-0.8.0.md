# 0.8.0: what to run on a TV

0.8.0 was written and verified without a TV (a JDK against a stub `android.jar`: compile, unit tests, lint). Nothing below has been measured. Each number is a
placeholder, `[TO BE MEASURED ON TV]`, to be filled in from a real run. Do not copy a number into `CHANGELOG.md` or the website until it has one.

Set up once: a TV (or stick) with the 1.4 GB / 720p class of hardware that shangOS is tuned for, `adb connect <TV_IP>:5555`, shangOS installed and set as Home.
The jank scripts need a **debug** build (`./build.sh debug`). Take the "before" numbers with the 0.7.1 APK and the "after" with this one, same TV, same apps, same Performance tier.

## Test data: 150 apps
The grid recycles tiles, so its cost no longer depends on the number of apps, but the case worth proving is a long list: use a TV with about 150 launchable apps, or add apps until it has.
Write the count down with the results. Settings, Apps shows it ("All apps · N" on the panel's header), and `adb shell pm list packages -3 | wc -l` counts the apps you installed.

## W3: the tile pool

**1. Memory.** With the panel up and scrolled to the middle of the list, then again after holding Down to the end and back:

```
adb shell dumpsys meminfo dev.madusha.shangos | sed -n '1,25p'
adb shell dumpsys meminfo dev.madusha.shangos | grep -E 'TOTAL PSS|Java Heap|Native Heap|Graphics|Views|Activities'
```

| | 0.7.1 | 0.8.0 |
|---|---|---|
| TOTAL PSS, Home only | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |
| TOTAL PSS, panel up, 150 apps, after End and back | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |
| Views (the number of Views) | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |

Expected, from the code and not a measurement: `Views` falls by roughly the number of tiles not in the pool (a tile has a few views of its own); the grid holds 45 tiles on Comfortable instead of 150.

**2. Janky frames while scrolling the long list.**

```
adb shell dumpsys gfxinfo dev.madusha.shangos reset
# on the TV: open the panel (Down on Home's last row), hold Down until the last row, hold Up back to the top; twice
adb shell dumpsys gfxinfo dev.madusha.shangos | grep -E 'Total frames|Janky frames|50th|90th|95th|99th|Number (Missed|High input|Slow)'
```

| | 0.7.1 | 0.8.0 |
|---|---|---|
| Total frames rendered | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |
| Janky frames (%) | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |
| 90th / 95th / 99th percentile | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |

`tools/jank-ab.sh` and `tools/jank-layers.sh` (see W5) run a fixed D-pad loop and print the same fields. They refer to a `tools/baseline.sh` that was not in the source this release was made from.

**3. Time to build the panel** (the first Down from Home, which builds the grid's first rows):

```
adb logcat -c
adb shell am start -W dev.madusha.shangos/.MainActivity     # cold start, to Home
# press Down on Home's last row; then
adb logcat -d -s shangOS/frames | tail -20                   # debug build: late frames while the panel slides
adb shell dumpsys gfxinfo dev.madusha.shangos framestats | head -60
```

| | 0.7.1 | 0.8.0 |
|---|---|---|
| Frames over 16.7 ms while the panel slides up | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |
| Slowest frame (ms) | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |

**4. Correctness, by eye** (these decide whether the pool is right; numbers do not):
held Down and Up through all 150 apps; End then Page Up; type to jump to a letter far away; no blank row at either edge, no focus ring that jumps, the name under the focused tile is the
focused app's, icons are the right ones after a long scroll (the pool re-uses tiles, so a wrong icon would show a stale bind); Move across rows and drop with OK, then with Back, then restart
and check the order.

## W5: the Wallpaper split (the picture should look and animate the same)

```
./build.sh debug && adb install -r dist/shangos-debug.apk
tools/jank-layers.sh -s <TV_IP>:5555          # which layer makes frames late (ROUNDS=2 by default)
tools/jank-ab.sh -s <TV_IP>:5555              # normal against animations off (ROUNDS=3 by default)
```

Run each with the 0.7.1 debug build and the 0.8.0 debug build. Compare the lines with each other, not with a release build's numbers (the scripts say so too).

| | 0.7.1 | 0.8.0 |
|---|---|---|
| jank-layers: late frames, no layer switched off | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |
| jank-layers: late frames, `wallpaper` off | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |
| jank-ab: late frames, normal | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |
| jank-ab: late frames, animations off | [TO BE MEASURED ON TV] | [TO BE MEASURED ON TV] |

By eye: every look, the slow glide of light, StageLight colour changing with the focused app, parallax when moving across a row, Quality and Balanced tiers, the screen saver. If a number is worse
than 0.7.1's, revert W5 alone (`Wallpaper.java`, `WallpaperEffects.java`, `WallpaperParallax.java`).

## Checklist to paste into `docs/TESTING.md`
(`docs/TESTING.md` was not part of the source this release was made from, so it could not be edited.)

- [ ] Panel below Home: the title reads "N of M · app name" and follows the focus; it is gone with the panel; long names end in an ellipsis; check Compact, Comfortable and Cozy.
- [ ] Held Down and Up through a list of 100+ apps: no blank rows, no focus jump, icons and names correct; End and Page Down land on the right tile.
- [ ] Move in Home's row, the Apps tab and the panel: pick up, move across rows, OK drops, Back drops; order survives a restart; Move from the app menu still works.
- [ ] Back from every row of `BackPolicy` (`docs/dev/ARCHITECTURE.md`, "Back").
- [ ] Settings: every row appears in each Layout size, performance tier and with All apps below Home or on the Apps tab; each dialog returns to the row it was opened from.
- [ ] Wallpaper: every look; the light follows the focused app; no new late frames (`tools/jank-layers.sh`, `tools/jank-ab.sh`).
