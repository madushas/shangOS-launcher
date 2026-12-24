# shangOS 1.0.0: what to check on a TV

Release checks for the 1.0.0 TV run. The version is now **1.0.0/36** (1.0 in progress)
(`VERSION` is the only version source). Device for the run: `onntv.lan:5555` only (never a phone
emulator). The boxes below are the accessibility and display-comfort pass (task 1.0-E1) and are
**not ticked yet**: they wait for a real TV run. Earlier checklists still apply:
`docs/dev/TV-CHECKS-0.9.4.md`, `TV-CHECKS-0.8.4.md`, `TV-CHECKS-0.8.1.md`.

## Off-device gates (this branch)

- [x] `./test/run.sh` (671 tests)
- [x] `tools/lint.sh` (budgets, raw colours, XML/strings, TUI, StringTable, pseudo locale, strict UI
      strings, `verify-claims.sh`, `check-translations.py`)
- [x] `./build.sh debug`, `./build.sh release`, `./build.sh offline` (zero source warnings)
- [x] `tools/audit.sh` after the builds and `tools/privacy-scan.sh`
- [x] `git diff --check`
- [x] `python3 tools/build-site.py --check`, `python3 tools/bench-json.py --check docs/data/bench.json`
- [x] `python3 tools/strings-table.py --check`, `python3 tools/pseudo-strings.py --check`
- [x] `tools/format.sh --check` (shell checked; Java style skipped for the formatter version)
- [x] Every `tools/tests/*.py`
- [ ] TV run (below) and the results filled in at the end of this file

## TalkBack and focus

- [ ] Turn TalkBack on (Android TV, Accessibility). On Home, the focused tile reads its app name and
      what OK and hold OK do; a folder says its name, that it is a folder and how many apps it has.
- [ ] The top bar reads sensibly: each tab says its name and the current one says "selected"; the
      power, quick-panel, profile and Now Playing controls each say what they do, and the clock is
      read once, not every fifteen seconds.
- [ ] Moving between tabs announces the new page once (Home, Apps, Settings) and does not repeat
      the same announcement from two sources.
- [ ] Settings: every row reads its name and its value or On/Off; the section list says which
      section is current; Left/Right/Up/Down still work with TalkBack on.
- [ ] Open a menu, a notice and a full-screen panel (Search, Quick panel, Privacy, Licences, What's
      new, PIN pad, profile switch, folder, Kids lock): the title is announced once, accessibility
      focus stays inside the panel, and Back returns focus to the row or tile that opened it.
- [ ] While a dialog is open, swiping (accessibility focus) cannot reach the tabs, the top capsule
      or Home tiles behind it.
- [ ] Decorative pictures (wallpaper, tile art, folder preview, widget glyphs, separators) are not
      separate stops; widgets read one concise label each.
- [ ] Movie night on/off announces once; the Kids lock announces its reason; a search that changes
      the number of results announces the new count once.
- [ ] With TalkBack off, every control is still reachable by D-pad/OK/Menu/Back, unchanged.

## High contrast

- [ ] Appearance, High contrast: High contrast. Panels are solid, edges and secondary text are
      clearly brighter, and nothing low-opacity is left on a panel. Check Home, Apps, Settings, a
      menu, the Quick panel, a widget, the PIN pad, a search result, a folder and the Kids lock.
- [ ] It survives a restart, and restores from a backup (Settings, Backup & restore).
- [ ] OLED / Midnight with High contrast: the black look stays black.
- [ ] On the Light performance tier it changes colours only: no new blur, no stutter.

## Text size

- [ ] Appearance, Text size: Large, then Extra large. Every screen still fits: Settings section
      list and rows, dialog titles and buttons, menu rows, PIN pad, tabs, clock, app labels, folder
      names, widget text, hero title/description, search rows.
- [ ] Long values end in an ellipsis instead of overlapping the chevron or the next control.
- [ ] Combine Extra large with Layout size Compact, Comfortable and Cozy, and with the debug
      preview sizes 21:9 and 4:3: no row is cut off and the bottom safe margin is clear.
- [ ] It survives a restart and restores from a backup.

## Languages and fonts

- [ ] Settings, Appearance, Language lists System default, English, Sinhala, Tamil, Spanish,
      German, French, Portuguese (Brazil), Indonesian and Italian (debug builds add Pseudo and Pseudo RTL);
      the row keeps focus after a choice.
- [ ] Sinhala: the whole UI (Home, Apps, Settings, a menu, a dialog, the guide, Privacy, Licences,
      PIN pad, widgets) draws in Sinhala with the bundled Noto Sans Sinhala; no boxes, no missing
      vowel signs, and Latin brand names and numbers still draw. Check Normal and Extra large.
- [ ] Tamil: the same with Noto Sans Tamil.
- [ ] Spanish, German, French, Portuguese (Brazil), Indonesian and Italian: each screen is in that
      language, accents and special letters draw, and no English is left except brand names.
- [ ] German (the longest) at Extra large + Cozy: titles, rows, buttons, menus and the preview card
      ellipsize or wrap without overlapping the chevron or the next control.
- [ ] Dates, times, numbers and plurals read correctly in each language, and the clock is still
      tabular and aligned.
- [ ] Switching back to System default restores the TV language, and a restart keeps the choice.
- [ ] Native-speaker review status is read from `docs/dev/TRANSLATIONS.md` (draft and automated
      checks are not a native review); every language is still Pending there and the UI does not
      claim otherwise.
- [ ] Settings, About, Licences lists Atkinson Hyperlegible Next beside Inter and Noto Sans
      Sinhala/Tamil, and opening it shows the SIL Open Font License text.

## Right to left (debug build only)

- [ ] Appearance, Language: "Pseudo RTL (test)". Walk Home, Apps, Settings, a menu, a dialog and the
      PIN pad: text aligns to the right, rows mirror, the chevron points the other way, the switch
      rests on the right and the top-bar D-pad order follows the mirrored capsule.
- [ ] Switch back to English: the layout returns exactly to the 16:9 pixel layout.
- [ ] A release build lists the shipped languages but no Pseudo or Pseudo RTL check and no Arabic.

## Returning to Home and the all apps panel

- [ ] Open an app from Home, then press Home: the same Home comes back (same widget page, same
      focus on the app's tile) and nothing flashes or reloads.
- [ ] Press Home while already on Home: it goes back to the first app and the first widget page.
- [ ] With All apps below Home, press Down on the last row: the panel slides up with the grid and the
      Search pill; Back (or Up from the Search pill) closes it and Home is interactive again.
- [ ] Open the panel, press Home from another app while it is up: the panel is still up and its grid
      still has focus.
- [ ] Repeat Home -> app -> Home ten times: `dumpsys meminfo dev.madusha.shangos` after the last
      return is close to the idle figure (it was about 20 MB more before 1.0).

## Results on the TV

Not run yet on this branch. Fill in the date, device and every item above after the run.
