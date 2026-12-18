# Plan: 0.8.1 (a better first run)

## Status: built (F1 to F7), waiting for a TV and a terminal
F7 (added by the owner after the plan): **the look, in `Theme`/`Metrics`** (drafted twice, as violet "Halo" and flat "Lamplight", and dropped both: the app is tvOS-like glass), plus fixes after use on a TV: the crash that stopped the app opening, Back in the guide's menus, an opaque backdrop and no previews in the guide, and a QR for the make-default-Home page (`docs/dev/DESIGN.md`). Off-device checks pass (compile, 237 tests, lint, `tools/tests/qr_art_test.py`). Where it differs from the plan below: F2 restarts Home (`recreate`) instead of previewing the size live, because the grid is built from the size at start; F4 is a menu list with a tick, not a grid of tiles, and "Hide the others" is an option on the step; F5 reuses Settings' widget editor, Home layout and screen saver rows; the QR is an ASCII-encoded art block in each script, drawn from the app's own QR drawable. See `CHANGELOG.md` 0.8.1 for the checks that need hardware.

Base: 0.8.0 (versionCode 26), which has not yet run on a TV (`docs/dev/TV-CHECKS-0.8.0.md`). Read `AGENTS.md` and `docs/dev/ARCHITECTURE.md` first. No new permission, host or library.

## Goal
Someone who has just installed shangOS reaches a Home that looks and behaves the way they want in a few minutes, without opening Settings. Two parts:
1. The in-app first-run guide (`SetupGuide`) asks for the choices people change first.
2. The web install scripts (`docs/setup.sh`, `docs/setup.ps1`) point to the website's guide with a QR code.

## What exists (checked in the 0.8.0 tree)
- `SetupGuide` (439 lines): 7 steps: Welcome, Look, Performance, Privacy, Place, Permissions, Home. Progress is saved (`Prefs.setupStep`); Back goes one step; any step can be skipped; the last step shows a QR for `SetupGuide.SETUP_URL` (a bundled drawable, `qr_setup`) when shangOS is not yet the home screen.
- `docs/setup.sh` / `setup.ps1`: find the TV, check it, install, grant, set Home; the last screen is `finish_card` ("Done", Press Home, how to undo). No QR, no link to the guide.
- Settings already has rows for everything the new steps would set (`SettingsRows`: `HOME_LAYOUT`, `NAMES`, `ALL_APPS`, `WIDGETS`, `SCREEN_SAVER`), so the guide can use the same ids and the same preference setters.

## Decisions (from the owner)
| Question | Answer |
|---|---|
| New guide steps | All four: Layout size · Names on tiles + apps below Home · Pick your Home row · Widgets and screen saver |
| Web script | "A QR linking to the website guide page" |
| Timing | Plan now, build on 0.8.0; 0.8.0's TV checks run in parallel and any fix lands in 0.8.1 |

**Assumption to confirm:** the script prints a QR code in the terminal (finish card, and the "could not reach the TV" help) that opens the website's guide on a phone. It needs no `qrencode`: the URL is fixed, so the QR is pre-drawn as block characters in the script and a test checks it matches the URL. Nothing else in the script changes in 0.8.1.

## Work packages (in order; each is shippable alone)

### F1: Steps as data (the guide's order is a pure list)
- `SetupPlan` (pure): the ordered steps, their ids, and `steps(Context)` (which apply: for example Widgets is skipped when Home has no widgets, Home row is skipped when there are no apps yet). `SetupPlanTest`: order, skipping, "Step N of M" text, and what a saved step number means after the list changed (see Risks).
- `SetupGuide` keeps the frame (title, body, buttons, Back, resume); step bodies move to `SetupSteps` (`LOOK`, `PERFORMANCE`... as small builders) so no class passes 700 lines.

### F2: Layout size
- A step with the three sizes (Compact 6 per row, Comfortable 5, Cozy 4), each a row; moving focus applies it live behind the dimmed overlay (as the Look step does for wallpaper), so the choice is judged on the real grid. Uses `Prefs` layout setter and `Metrics.apply`.

### F3: Names on tiles + where All apps lives
- Two short choices on one step: names (on focus / always) and All apps (below Home / own tab). Same setters as Settings; `SettingsRows.visible` rules decide whether the second applies.

### F4: Pick your Home row
- A grid of installed apps; OK toggles a favourite, the order is the order picked; "Keep the suggested apps" is the first row. Writes through `AppOrder` (the pinned list), not a new store. Apps still loading: the step waits for `AppRepo` and offers Skip.
- Open: how many to allow (the Home row shows a limited number); decide from `HomePage`.

### F5: Widgets and the screen saver
- Which widgets show (the same list as Settings) and whether to turn on the Ambient screen saver (an offer, off by default). Light performance tier: widgets are shown as unavailable, as in Settings.

### F6: The QR in the web scripts
- `tools/qr-art.py` draws the block-character QR for `SetupGuide.SETUP_URL` from the bundled `qr_setup` drawable (or fails the build if they differ); `setup.sh` and `setup.ps1` print it in `finish_card` and in the unreachable-TV help, 2 lines of text beside it. `tools/tests/` checks the art decodes to the URL (if a decoder is available) or equals the checked-in copy.
- The website's guide page is generated by `tools/build-site.py`; regenerate `docs/`. Setup script version string (`SETUP_VERSION`) bumps.

### Release checklist
`VERSION` 0.8.1 / versionCode 27, manifest, `CHANGELOG.md`, `README.md` claims, `docs/dev/ARCHITECTURE.md` (`SetupPlan`, `SetupSteps`), `docs/TESTING.md` (first-run checklist), `tools/lint.sh` caps for the new classes, `test/run.sh` (`SetupPlanTest`), `tools/privacy-scan.sh`.

## Risks and rules
- **Mid-guide upgrade.** `Prefs.setupStep` is a number. New steps shift it. Store the step id (or map old numbers) so someone who left the guide at "Permissions" on 0.8.0 resumes there. Test it.
- **Nothing silent.** Every choice is shown with its current state, skippable, and changes only what its row says; the permissions step still asks one at a time.
- **No extra work on the main thread.** The Home row step reads `AppRepo`'s existing list; no disk or network.
- **Focus.** Each step is D-pad first: one focusable column, Back goes to the previous step, no focus trap (as the existing steps do).
- **Not run here.** The guide's views and the live layout preview can only be judged on a TV; the pure parts (`SetupPlan`, the QR art check) are tested here.
- **Out of scope:** pairing wizard for the TV, preset choices pushed from the computer, a doctor/verify command, translations. Those were offered and not chosen; they fit 0.8.2.
