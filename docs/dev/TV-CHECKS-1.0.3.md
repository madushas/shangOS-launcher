# TV checks, 1.0.3

Device: `onntv.lan:5555`, onn. Full HD Streaming Device, Android 14, 1920x1080 display at 320 dpi.

- [x] Debug `--demo` mode (`--es shangos.demo promo --es shangos.inputs demo`) renders Widgets
  first with neutral sample content only: eight drawn sample app icons in the dock, four sample
  Up Next cards, a sample Now Playing track, Miami weather and the clock. No real app, city,
  history or media appears. All apps lists the 8 sample apps.
- [x] The neutral 1920x1080 capture replaced `docs/assets/home.webp`, `home-720.webp`,
  `screenshots/home.webp`, `og.jpg` and `og.png`; no personal Home image remains.
- [x] 1.0.2 layout/wizard pass: Compact, Comfortable and Cozy were compared on the TV and the
  first-run guide visual pickers (wallpaper, style, layout size, names, home apps, widgets,
  performance) were opened and checked; the Cozy changes in 1.0.3 follow the same capture run.
- [x] TV display override (1920x1080, 320 dpi) used for the 1080p capture and reset afterwards.
- [x] Full release benchmark at 1280x720 with the 1.0.3 release APK: `tools/bench.sh -s
  onntv.lan:5555 --out docs/data/bench.json` measured Google TV Home 1.0.1041211748, shangOS
  1.0.3 (launch median 559 ms, fully drawn 802 ms, idle PSS 44.7 MB, return 102 ms, after ten
  returns 53.0 MB, idle CPU 0.3 %, APK 6.7 MB) and Luma TV 2.8.1. The script restored the Home
  activity.

Not run in this pass: fresh install, the language-first guide step after choosing a new language,
TalkBack, and the 1.0.3 Cozy/Compact/Comfortable preset comparison after the respacing changes;
earlier device results stay in `TV-CHECKS-1.0.0.md` and `TV-CHECKS-1.0.2.md`. Native-speaker
review of translations remains pending.
