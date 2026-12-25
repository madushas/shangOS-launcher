# Roadmap

> **Status (1.0.3):** this is a historical planning document kept for the rationale behind 0.x decisions. The released feature set and every user-facing change are in `CHANGELOG.md`; current developer documentation is in `docs/dev/ARCHITECTURE.md`, `DESIGN.md`, `SECURITY.md` and `TV-CHECKS-1.0.3.md`. Items below written as future plans (0.6–1.0) have largely shipped or been superseded.

The working plan, with research, rules and every phase, is in [`PLAN.md`](PLAN.md). In short:

- **0.4 (done)**: Home made shangOS (adaptive tiles, honest hero, Ambient screen saver), the `MainActivity` split, return-to-place,
  resume hero, room lighting, launch from the tile, grab to move, your photo, your city.
- **0.5 (done in this build)**: Polish: frosted glass, hero backdrop, calm mode, skeleton shimmer, rise-in, tinted shadows, status icons.
- **0.6** (started): Settings in pages, Apps order and hidden apps, city for sunrise are done; rows you choose, folders and the Menu-key edit mode are next.
- **0.8.0 (built, waiting for a TV run)**: structure, then speed: `MainActivity` under 400 lines (`Navigator`, `BackPolicy`, `Lifecycle`), `AppPages` split (`AppGrid`, `HomePage`, `GrabController`), a recycling tile grid, Settings as data, `Wallpaper` in three parts, a position title on the grid below Home. Checks: `TV-CHECKS-0.8.0.md`.
- **0.7.1 (done)**: Move in the app menu, a scroll that really glides, the Cozy handle. Next: 0.8 (`PLAN-0.8.0.md`).
- **0.7.0 (done)**: couch-first Home and Apps: Names on tiles, a two-row Home, the bottom safe margin, page keys and faster holding in Apps, the Menu key for an app's menu. The widgets pack below is still to do.
- **0.6.9 (done)**: one corner scale, text that follows the screen, glass strength, one focus motion.
- **0.6.1 (done)**: safety: scripts leave the TV's own home on, a crash guard, loop recovery docs.
- **0.7**: Widgets pack, Home-button redirect, translations. **0.8**: Ambient (live sky, slideshow). **0.9**: Control and trust (quick panel, profiles, privacy receipt).
- **1.0 bar**: translations and accessibility, baselines, two weeks of daily use on three TVs, verifiable releases.

## Principles
1. Calm: nothing moves, speaks or sells unless the user asked.
2. Honest: every line on screen is real information.
3. Yours: look, layout and behaviour are the user's to change, from the TV, with a remote.
4. Fast on the worst hardware we support (1.4 GB, 32-bit, 720p); richer on better.
5. Private and verifiable. Never: ads, accounts, analytics, cloud.

## Not planned
Ads or sponsored rows, accounts, analytics or crash reporting, cloud sync, a store, content recommendations from a server.
