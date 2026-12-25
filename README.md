# shangOS

A fast, private, modern home screen for Android TV. Plain Java, **no third-party libraries in the app** (the one jar in `libs/` is annotations for the compiler and is not packaged), no telemetry, no
accounts, no ads. Source: https://github.com/madushas/shangos-launcher. Forked from [Luma TV](https://github.com/0xProbabillity/luma-tv) (MIT); see `NOTICE.md`.

**Status: version 1.0.3 (see `CHANGELOG.md` for what each version changed). Unit-tested, linted and built off-device, with TV checks recorded in `docs/dev/` (`TV-CHECKS-0.9.4.md`, `TV-CHECKS-1.0.0.md`, `TV-CHECKS-1.0.2.md`, `TV-CHECKS-1.0.3.md`); the native-speaker review of translations and the remaining device checklist items are noted there.**

![shangOS Home on a TV: Up Next and Now Playing and Clock widgets over a dark calm wallpaper, with a row of app tiles below (a neutral capture from the debug build's --demo mode with fictional sample apps and programmes)](docs/assets/home.webp)

Website and setup guide: https://shangos.madusha.dev (source in `docs/`). Releases are signed; the fingerprint is on each release and in the app.

## What is in 1.0
- **Home, two ways.** Widgets first (the greeting, a packed 4 x 2 widget board: Up Next 2 x 2 cards, Clock with weather, sun and moon, Control with network/storage/memory, Now Playing, per-widget Small/Wide/Large sizes, a compact app dock and centred page dots) and Content first (a programme hero with a sculpted dark backdrop, 160-unit cards at Compact, 204 at Comfortable and 176 at Cozy, Continue watching / Recently opened rows, Now Playing takeover, and the All apps handle). **Layout size (1.0.3):** Compact is densest (6 app tiles a row, 7 in the dock), Comfortable balanced (5 and 6), and Cozy uses smaller 4 x 120 app tiles and 5 x 96 dock tiles with wide negative space; app rows, the dock, the widget board and Content first cards all follow the preset.
- **Visual first-run guide (1.0.3).** Picking a language comes first in a grid of every language in its own name; the rest of the walkthrough shows choices as pictures: a wallpaper thumbnail grid, Home style mini previews, layout-size tile rows at the real spacing, names and All apps previews, an icon grid for Home's apps, widget cards with On/Off state and performance bar cards.
- **Personal Home.** Folders on Home (create, rename, delete), custom app names, private per-profile custom tile pictures (16:9, 4 MB cap, no storage permission), icon packs (installed packs only, no storage or network permission), configurable Content first rows, a compact hero while browsing cards, the All apps search overlay (Search pill and remote Search key) and unified search across apps, Watch Next programmes and Settings/actions, plus a shared Now Playing session across Content first, the Now Playing widget and the top-bar chip.
- **Keep and Shine.** Local backup and restore v1 through the system file picker (caps, atomic restore with rollback and startup recovery, PINs excluded, not encrypted), offline What's new read from the bundled changelog, the OLED / Midnight look (pure black, no wallpaper photo, dim glass, black screen saver), tile shapes Soft / Standard / Squircle, high contrast, large text sizes and mirroring.
- **Quiet Control and families.** The Quick panel and session-only Movie night, profiles and Kids mode with PIN locks (launcher-level only), per-kid time limits with a lock screen and a parent-PIN unlock, the bounded local network activity receipt, and per-app locks for adult profiles.
- **Languages and accountability.** System default, English, Sinhala, Tamil, Spanish, German, French, Portuguese (Brazil), Indonesian and Italian (AI-drafted and machine-checked; Sinhala and Tamil draw with bundled Noto fonts; native-speaker review is pending and recorded in `docs/dev/TRANSLATIONS.md`), plus debug-only Pseudo and Pseudo RTL; opt-in Check for updates against the fixed GitHub Releases latest-release path, tag-only, with no download, install or browser; `api.github.com` is the one added optional network host. No new permission or library.
- **Performance.** Home is reused on return (about 102 ms median on the onn TV, 1.0.3 benchmark), the all-apps grid builds lazily, and a TV hardware check picks Light, Balanced or Quality animation tiers.
- **Hardening.** Frozen backup v1 compatibility fixtures, seeded property and cap tests, the threat model in `docs/dev/SECURITY.md`, and `tools/verify-claims.sh` wired into lint.
- **Known limits.** Native-speaker review of the shipped translations is still pending; Kids mode, PINs and time limits are launcher-level only; backups are not encrypted; recent apps are one TV-wide list filtered by visibility; the custom app-icon catalog is limited to installed icon packs.

Target: Android 12+ (API 31), landscape, leanback. Developed on a 1.4 GB, 32-bit, 720p Android 14 stick: if it is smooth there, it is smooth anywhere.
A screen saver (your wallpaper drifting slowly under a large clock), tiles tinted from each app's own icon, and a hero line that is real information are shangOS's own.
A hardware check picks how much the wallpaper animates (Light, Balanced or Quality); Settings, Performance overrides it. On Light, the wallpaper stays still and Settings hides the switches for living wallpaper, room lighting and frosted glass, which Light turns off anyway.

## Privacy, in one table
| | Full build (`release`) | `offline` build |
|---|---|---|
| INTERNET permission | yes | **none**: Android blocks every connection |
| Weather | **off** until you turn it on; contacts `api.open-meteo.com`. Your city comes from a list built into the app: no location lookup | not available |
| Remote Up Next posters | Wi-Fi/Ethernet only by default; https only, never to local addresses | not available |
| Icon packs | installed packs only: Android package queries find theme packages; the chosen pack's own filter and pictures are read, with no storage or network permission. Your custom tile pictures still win | same |
| Update check | **off** until you choose Check now; contacts `api.github.com` for the latest release tag only; never downloads, installs or opens a browser | not available |
| Network activity receipt | local only: host, kind, time and outcome of each attempt/result (e.g. allowed then succeeded or failed); no URLs, paths, bodies or tokens; Clear in Settings → Privacy; excluded from backups | same |
| Profiles, Kids mode and PIN | launcher-level only: limits what this launcher shows and opens; the PIN is a salted PBKDF2 hash and a convenience, not a system security boundary — Android, other launchers, TV settings or ADB can bypass it. Kids time limits use the same optional usage access to count screen time and cannot close an open app. Custom tile pictures belong to each profile and recent apps are one TV-wide list filtered by visibility | same |
| Local backup & restore | one local ZIP file you choose through the system file picker (no storage permission); **not encrypted**, so keep it private. Excludes PINs, recent apps, caches, crash records, permission grants, What's new bookkeeping and the network activity receipt | same |
| Analytics, crash reports, accounts | none | none |
| Cleartext http | refused (platform config and code) | refused |

Settings → Privacy shows the live state of everything above, each permission, and this build's signing
fingerprint. `Offline mode` there switches all network use off at runtime. Network activity opens the
bounded local receipt of recent attempts and outcomes (at most 30 recent entries) and its Clear
action; it is never uploaded and never stores URLs, paths, bodies or tokens. The update check is the
third optional network feature: off by default, enabled only by choosing Check now in Settings → System,
and limited to the fixed GitHub Releases latest-release path.

## Build
Needs JDK 17+, the Android SDK (`build-tools`, `platforms;android-34`), python3, zip. Linux is what CI builds and tests. The scripts avoid GNU-only shell features, so macOS's bash 3.2 and BSD tools parse them (CI checks that, but does not build there); Windows works via WSL2.
The sources use `androidx.annotation` for documentation only: fetch the jar named in `libs/README.md` once. Release and offline builds run R8 (`proguard-rules.pro`); `SHRINK=0 ./build.sh release` skips it.
```
export ANDROID_SDK_ROOT=$HOME/android-sdk
./build.sh release        # or: offline | debug        -> dist/shangos-<variant>.apk
./test/run.sh             # unit tests (needs JUnit 4: apt install junit4)
```
For repository checks, install `shellcheck`, `shfmt`, `xmllint`, and
`google-java-format`, then run:
```
./tools/lint.sh               # includes tools/verify-claims.sh and the string/UI checks
python3 tools/check-ui-strings.py --strict
python3 tools/build-site.py --check
./tools/format.sh --check     # shell style always; Java style only with the formatter the tree was written for
./tools/format.sh --write
```
`tools/verify-claims.sh` checks the manifest permissions and components, the single network and preferences owners, the fixed API host paths, backup PIN exclusions and the privacy claims in this README, the website sources and the app strings. The threat model and known limits are in `docs/dev/SECURITY.md`. Backup format v1 is frozen for 1.0 and pinned by committed fixtures in `test/fixtures/` (`test/BackupFixtureTest.java`).

Version comes from `VERSION`. Without `SHANGOS_KEYSTORE` the build is signed with a local dev key
(`.signing/`, git-ignored, random password). For a release key:
```
keytool -genkeypair -keystore ~/keys/shangos-release.jks -alias shangos -keyalg RSA -keysize 4096 -validity 36500
SHANGOS_KEYSTORE=~/keys/shangos-release.jks ./build.sh release     # prompts for the password, or set SHANGOS_KS_PASS
```
Back the key up: Android refuses updates signed with a different key.

## Install on the TV
Enable USB debugging on the TV, then:
```
adb connect <TV_IP>:5555
./shangos.sh -s <TV_IP>:5555 install [release|offline]   # also compiles ahead of time
./shangos.sh -s <TV_IP>:5555 widgets                     # grants Up Next / Now Playing / usage access
./shangos.sh -s <TV_IP>:5555 home                        # becomes the home screen (reversible)
./shangos.sh -s <TV_IP>:5555 restore                     # undo everything
```
Or use the guided wizard (Mac/Linux `curl -fsSL https://shangos.madusha.dev/setup.sh | bash`, Windows `setup.ps1`), which can also, if you ask, turn on
ad and tracker blocking for the whole TV (Android Private DNS; `--dns off` undoes it).

Measure your own TV against Luma TV and the stock launcher: `tools/bench.sh -s <TV_IP>:5555` (writes `docs/data/bench.json`, see `docs/MEASURING.md`).

## Layout
`src/dev/madusha/shangos` code · `res` assets · `test` JUnit · `build.sh` / `shangos.sh` scripts · `docs/` the website (static) and `docs/dev/` developer docs.

## If your TV loops after a restart
Older versions of the setup scripts switched off the TV's own home and setup apps, which some Google TVs cannot start without. Switch them back on from a computer (repeat until the TV answers):

```
adb shell pm enable com.google.android.apps.tv.launcherx
adb shell pm enable com.google.android.tungsten.setupwraith
adb shell pm enable com.google.android.tvlauncher
```

Full steps: https://shangos.madusha.dev/setup/#loop. The current scripts leave them on.
