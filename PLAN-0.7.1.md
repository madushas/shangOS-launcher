# Plan: 0.7.1 (finish 0.7)

Base 0.7.0 (versionCode 24). Target 0.7.1 (versionCode 25). Small: only what 0.7 planned and did not finish, plus a bug found while reviewing.

| Item | Status |
|---|---|
| Move in the options menu (`AppLauncher.menu(app, move)`, `AppPages.moveFromMenu`) | done |
| Menu key and Hold OK both show it | done (same menu) |
| Move without rebuilding tiles (0.7 item E) | **moved to 0.8 W3**: needs recycled tiles; the in-place swap on today's tiles was judged riskier than useful |
| Cozy capsule over the names | done (chevron only on Home) |
| Smooth scroll that did not run | fixed: `CalmScroll`, `Glide.reveal` with a look-ahead of 0.45 row |
| `AppPages` size | 632 lines: `BoardLink` extracted |
| Position counter, hero per panel | 0.8 W6 |

## Work log
- Found: `ScrollView.requestChildFocus` scrolls at once to a focused child; `AppTile` no longer asks for it, but the view still did it, so `Glide.reveal` usually saw the tile already visible and did nothing. `CalmScroll` returns 0 from `computeScrollDeltaToGetChildRectOnScreen`.
- `Move` runs after the menu closes (`View.post`) so the focus is back on the tile; `pickUp(tile, false)` because no OK press is pending (`true` would swallow the first release and need two presses to drop).
- Compile: zero warnings; tests 122 run, 111 pass, the same 11 fail only on this sandbox's `android.jar`. `shellcheck`, `xmllint` ok.
