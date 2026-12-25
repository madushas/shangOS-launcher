# TV checks, 1.0.2

Device: `onntv.lan:5555`, onn. Full HD Streaming Device, Android 14, 1920x1080 display at 320 dpi.
Build checked: 1.0.2 (38), release and debug.

- [x] Release build installs over the previous build, launches on the restored prefs and renders
  Widgets first at Cozy with the new widget grid and compact dock.
- [x] Widgets first: Compact shows 7 dock tiles and 210 x 160 widget cells with 8-unit gaps (dense);
  Comfortable shows 6 dock tiles and 204 x 156 cells with 16-unit gaps; Cozy shows 5 dock tiles
  and smaller 192 x 144 cells with 32-unit gaps and a lower board edge (airy). Up Next, Now
  Playing and Clock stay readable at all three.
- [x] Content first: Compact shows 8 app tiles and 160-wide cards (10-unit gaps); Comfortable shows
  7 app tiles and 204-wide cards (12-unit gaps); Cozy shows 5 smaller app tiles with wide gaps and
  176-wide cards with 28-unit gaps. Hero, rows and the All apps handle clear the safe margin.
- [x] First-run guide visual steps: wallpaper grid shows all 16 looks with the chosen ring and a
  thumbnail selection; Home style shows two miniature Home cards; Layout size shows three wide
  tile-row previews (6, 5 and 4 tiles with visibly different spacing); Names shows On focus /
  Always previews and All apps shows Below Home / Apps tab previews; Home's apps is a 5-column
  icon grid with check marks, scroll and Done; Widgets shows glyph cards with On/Off rings; the
  Performance step shows Auto, Quality and Light bar cards.
- [x] On a version bump, the What's new overlay shows the 1.0.2 notes and Back closes it.
- [x] Full benchmark matrix at 1280x720 with the release APK installed: `tools/bench.sh -s
  onntv.lan:5555 --out docs/data/bench.json` measured Google TV Home 1.0.1041211748,
  shangOS 1.0.2 (launch 550 ms, fully drawn 711 ms, idle PSS 45.4 MB, return 97 ms, after ten
  returns 48.0 MB, idle CPU 0.3 %) and Luma TV 2.8.1; the script restored the Home activity.
- [x] TV restored to the previous prefs (setup done, Cozy, Widgets first) with the release APK
  installed. Debug APK was used only to inject prefs for the pass.

Not run in this pass: the full 1.0.0 matrix on other display sizes (720p, 4K, 21:9, 4:3), fresh
install and every Setup step on a new TV; earlier results stay in `TV-CHECKS-0.9.4.md` and
`TV-CHECKS-1.0.0.md`. Native-speaker review of translations remains pending.
