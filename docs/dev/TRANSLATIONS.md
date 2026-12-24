# Translations

How the launcher's user-visible text is translated, checked and reviewed. English is the source;
every other language is a catalog next to it. This file records only review that actually
happened: a machine check is not a native review, and a draft is not a review.

## Shipped languages

| Language | Tag | Resource folder | Script font |
| --- | --- | --- | --- |
| System default | `""` | (follows the TV) | Inter, or Noto for Sinhala/Tamil TV languages |
| English | `en` | `values/` (source) | Inter |
| Sinhala | `si` | `values-si/` | Noto Sans Sinhala |
| Tamil | `ta` | `values-ta/` | Noto Sans Tamil |
| Spanish | `es` | `values-es/` | Inter |
| German | `de` | `values-de/` | Inter |
| French | `fr` | `values-fr/` | Inter |
| Portuguese (Brazil) | `pt-BR` | `values-pt-rBR/` | Inter |
| Indonesian | `id` | `values-in/` | Inter |
| Italian | `it` | `values-it/` | Inter |
| Pseudo (debug only) | `en-XA` | `values-en-rXA/` | Inter |
| Pseudo RTL (debug only) | `ar-XB` | (English fallback, mirrored) | Inter |

The list is in `LocaleChoice`; a saved tag is normalized there (case-insensitive, `_` accepted,
unknown tags fall back to System). The folder names are the Android qualifiers for those locales:

- `values-pt-rBR` is Portuguese with region Brazil (`Locale.forLanguageTag("pt-BR")`). A plain
  `values-pt` would also match a Portugal TV, so use the region when the translation is Brazilian.
- **Indonesian must be `values-in`, not `values-id` or `values-b+id`.** Java/Android canonicalizes
  Indonesian to the legacy code `in` at lookup time (`Locale` does the same for Hebrew `iw` and
  Yiddish `ji`), while aapt2 keeps whatever the folder says. `values-in` was verified to compile to
  the `in` configuration with aapt2 35.0.0; a `values-b+id` folder compiles to `id` and is not
  selected on Android 12 to 14 (this app targets 34). This is the same trap as Hebrew.
- **Revisit Indonesian if `targetSdk` moves to 35 or higher.** Android 15 changed language code
  handling, so a build targeting 35+ may resolve the modern `id` code instead. Check the folder on
  the new target (keep `values-in`, or switch to `values-b+id` or convert the folder) and update
  this file and `tools/check-translations.py` together.

## Source of truth

- `res/values/strings.xml` is the only source: `strings`, `plurals` and any string arrays. Never
  translate a Java literal, and never add a locale key that English does not have.
- Keep positional placeholders exactly (`%1$s`, `%2$d`, `%%`), the same plural quantities
  (`one`/`other`/...), and the same array length. Reorder them in the sentence if the grammar
  needs it, but do not rename or drop them.
- Escape an apostrophe as `\'` and a double quote as `\"` in every locale file (aapt rejects the
  bare forms). `tools/check-strings.py` checks every `res/values*/*.xml`.
- Brand and product names stay as they are: shangOS, Android TV, Google TV, Pexels, Open-Meteo,
  GitHub, GeoNames, IANA, Inter, Plex, Spotify, YouTube, Jellyfin, Netflix, Disney+, Prime Video,
  HDMI, Wi-Fi and the like. `tools/check-translations.py` has the narrow allowlist; do not widen it
  to hide a half-English catalog.
- Use the language's own script and punctuation, and prefer short, plain sentences: the text is
  read on a TV from across the room and has to fit the same boxes as English.

## Workflow

1. Change the English text in `res/values/strings.xml` (and the Java that uses it) first.
2. Add or update the locale catalog, for example `res/values-si/strings.xml`. Do not copy
   untranslated English into it to silence a check.
3. Regenerate the derived files and run the checks:

   ```sh
   python3 tools/strings-table.py --write     # StringTable.java
   python3 tools/pseudo-strings.py --write    # res/values-en-rXA
   python3 tools/check-translations.py
   python3 tools/check-strings.py
   python3 tools/check-ui-strings.py --strict
   ./build.sh debug                          # aapt2 compiles every locale folder
   ./test/run.sh
   tools/lint.sh
   ```

4. Check the layout in a debug build: Pseudo (test) for long strings, Pseudo RTL (test) for
   direction, then each real language on a TV (see below).

## Native review sign-off

Automated checks prove that keys, placeholders, plurals and arrays agree, and that no whole
English sentence is left untranslated. Short labels, cognates, brand/product/author names and
technical tokens may legitimately match English; they are left to the native-speaker pass. They cannot judge whether a sentence sounds natural or uses the right honorific.
A native speaker signs each language here after reading the whole UI, and the status stays
`Pending` until they do.

| Language | Draft | Automated checks | Native review | Signed by / date |
| --- | --- | --- | --- | --- |
| Sinhala | Done (AI-drafted, revised) | Passed 2026-12-24 | Pending | |
| Tamil | Done (AI-drafted) | Passed 2026-12-24 | Pending | |
| Spanish | Done (AI-drafted, revised) | Passed 2026-12-24 | Pending | |
| German | Done (AI-drafted, revised) | Passed 2026-12-24 | Pending | |
| French | Done (AI-drafted, revised) | Passed 2026-12-24 | Pending | |
| Portuguese (Brazil) | Done (AI-drafted, revised) | Passed 2026-12-24 | Pending | |
| Indonesian | Done (AI-drafted) | Passed 2026-12-24 | Pending | |
| Italian | Done (AI-drafted, revised) | Passed 2026-12-24 | Pending | |

"Draft: Done (AI-drafted)" means a model wrote the catalog (several were subsequently revised by hand); it is not a native review.
"Automated checks: Passed 2026-12-24" means the checks in the workflow below agreed (667 unit
tests, `check-translations.py` 9 locales and 0 problems, `check-strings.py`, the strict UI-string
scan, and the debug/release/offline builds). Native-speaker review is still pending for every
language, no language has been signed off, and the shipped UI says so. Update a row only with real
evidence: the date the checks ran and the name or handle of the person who reviewed the language.

## TV checklist for a language

- [ ] The language appears in Settings, Appearance, Language with its English source name, and
      the row and menu keep focus after choosing it.
- [ ] Every screen is in that language, with no English left except brand names: Home, Apps,
      Settings (all sections), menus, dialogs, first-run guide, Privacy, Licences, What's new,
      profiles/kids/PIN, widgets, search and the screen saver.
- [ ] Sinhala and Tamil text draws with the bundled Noto font (no boxes or missing vowel signs) at
      every text size, including Extra large; Latin names and numbers inside the sentence still
      draw.
- [ ] Long strings (German is the usual worst case) end in an ellipsis instead of overlapping a
      chevron or the next control; the Settings preview card and buttons wrap or ellipsize.
- [ ] Numbers, dates, times and plurals read correctly (the clock and date use the chosen locale).
- [ ] A right-to-left check with Pseudo RTL (debug) still mirrors: rows, chevron, switch and top
      bar. No shipped language is RTL yet.
- [ ] Switching back to System default restores the TV's language without a restart loop.

## Fonts

Sinhala and Tamil need a font with their script: Inter has only Latin. The app bundles subsets of
Noto Sans Sinhala and Noto Sans Tamil (OFL-1.1), as static Regular, Medium and SemiBold instances
made from the variable fonts by `artwork/noto_script_fonts.py` (`varLib.instancer` at `wght`
400/500/600 and `wdth` 100, then `pyftsubset` keeping every OpenType layout feature and script, the
script block, ASCII, Latin-1, Latin Extended-A, general punctuation, the euro sign, the rupee sign
where the source has it, and the dotted circle). Source URLs, versions, SHA-256 checksums and the
cache location are in that script's docstring; `--check` regenerates in memory and fails on drift,
and `--shape-check` (needs the optional `uharfbuzz`) compares HarfBuzz clusters, advances and
offsets for every character, dotted-circle + character and character pair of each script against
the source. The last check: 8,463 Sinhala texts and 5,328 Tamil texts per weight, 0 differences.
Committed sizes: Sinhala 220,000 / 220,060 / 219,984 bytes and Tamil 61,920 / 62,036 / 62,024 bytes
(Regular / Medium / SemiBold). Arrows, check marks and the rupee sign in Sinhala are not in the
source fonts' cmap, so subsetting cannot add them and those characters fall back to the system
fonts at render time. `Ui.face` chooses the script font when the active UI locale's language is
`si` or `ta`, and Inter otherwise; both Noto fonts include Latin so brand names still render. The
copyright notices are in `res/raw/license_ofl.txt`, and the credits are in `NOTICE.md`,
`Credits.java` and the website.
