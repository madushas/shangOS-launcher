# shangOS

A fast, private, modern home screen for Android TV. Plain Java, **no third-party libraries in the app** (the one jar in `libs/` is annotations for the compiler and is not packaged), no telemetry, no
accounts, no ads. Source: https://github.com/madushas/shangos-launcher. Forked from [Luma TV](https://github.com/0xProbabillity/luma-tv) (MIT); see `NOTICE.md`.

**Status: version 0.9.4 (see `CHANGELOG.md` for what each version changed). Unit-tested, linted and built off-device, and checked on a TV: results are in `docs/dev/TV-CHECKS-0.9.4.md` (run 2026-12-21 with the follow-up pass on 2026-12-22), including the items still deferred or covered only by unit tests.**

Website and setup guide: https://shangos.madusha.dev (source in `docs/`). Releases are signed; the fingerprint is on each release and in the app.

## What is in 0.9
- **Personal Home.** Folders on Home (create, rename, delete; apps return to Home), custom app names, private custom app tile pictures (16:9, 4 MB cap, no storage permission), configurable Content first rows (Continue watching / Recently opened / Apps), a compact hero while browsing cards, the All apps search overlay (Search pill and remote Search key), and a shared Now Playing session across Content first, the Now Playing widget and the top-bar Now Playing chip.
- **Keep and Shine.** Local backup and restore v1 through the system file picker (caps, atomic restore with rollback and startup recovery, PINs excluded, not encrypted), offline What's new read from the bundled changelog, the OLED / Midnight look (pure black, no wallpaper photo, dim glass, black screen saver), and tile shapes Soft / Standard / Squircle.
- **Quiet Control.** The Quick panel and session-only Movie night (static veil, hidden top bar, no new blur or animation), profiles and Kids mode with PIN locks (launcher-level only), per-kid time limits with a lock screen and a parent-PIN unlock, the bounded local network activity receipt in Settings, Privacy, and per-app locks for adult profiles.
- **Open and Accountable.** All user-visible copy in string resources with System default, English, Sinhala, Tamil, Spanish, German, French, Portuguese (Brazil), Indonesian and Italian language choices (eight translated catalogs, drafted and machine-checked; Sinhala and Tamil draw with bundled Noto fonts; native-speaker review is pending and recorded in `docs/dev/TRANSLATIONS.md`), plus debug-only Pseudo and Pseudo RTL; opt-in Check for updates against the fixed GitHub Releases latest-release path, tag-only, with no download, install or browser; `api.github.com` is the one added optional network host. No new permission or library.
- **Hardening.** Frozen backup v1 compatibility fixtures (0.9.1 and 0.9.4), seeded property and cap tests, the threat model in `docs/dev/SECURITY.md`, and `tools/verify-claims.sh` wired into lint.
- **Known limits.** Native-speaker review of the shipped translations is still pending; per-profile recent-apps isolation is planned for 1.0; Kids mode, PINs and time limits are launcher-level only; backups are not encrypted; icon packs (installed packs only, no storage permission) arrive in 1.0.

Target: Android 12+ (API 31), landscape, leanback. Developed on a 1.4 GB, 32-bit, 720p Android 14 stick: if it is smooth there, it is smooth anywhere.
A screen saver (your wallpaper drifting slowly under a large clock), tiles tinted from each app's own icon, and a hero line that is real information are shangOS's own.
A hardware check picks how much the wallpaper animates (Light, Balanced or Quality); Settings, Performance overrides it. On Light, the wallpaper stays still and Settings hides the switches for living wallpaper, room lighting and frosted glass, which Light turns off anyway.

## Unreleased (1.0)
- **Kids limits.** Settings, System, Kids limits sets a weekday and weekend allowance, a bedtime window and which days count as weekdays for each Kid profile. When the allowance is used up or bedtime starts, the launcher shows a full-screen lock (Home, tabs, quick panel, search and the profile button are unreachable and Back does nothing) and blocks app and programme launches; a parent can unlock with any adult profile's PIN for 15 more minutes. It counts the TV's foreground time today from the existing optional usage access (without that grant limits stay off), and it is honest launcher-level enforcement: it cannot close an app that is already open (press Home to return to the lock) and another launcher can bypass it.
- **Unified search.** One search field finds installed apps (with custom names), Continue watching programmes from Watch Next, and the launcher's Settings rows and quick actions such as Quick panel and Switch profile. Results are grouped and recycled; OK opens the app, resumes the programme through the same Kids/lock launch guard, or opens the Settings screen/action. Programmes appear only when the TV grants the Watch Next listings permission. Typed only: no microphone permission.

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
