# shangOS

A fast, private, modern home screen for Android TV. Plain Java, **no third-party libraries in the app** (the one jar in `libs/` is annotations for the compiler and is not packaged), no telemetry, no
accounts, no ads. Source: https://github.com/madushas/shangos-launcher. Forked from [Luma TV](https://github.com/0xProbabillity/luma-tv) (MIT); see `NOTICE.md`.

**Status: version 0.8.4 (see `CHANGELOG.md` for what each version changed). Unit-tested and linted; checked on an onn. Full HD Streaming Device (Android 14, 1280x720) with the release build: `docs/dev/TV-CHECKS-0.8.4.md`.**

Website and setup guide: https://shangos.madusha.dev (source in `docs/`). Releases are signed; the fingerprint is on each release and in the app.

Target: Android 12+ (API 31), landscape, leanback. Developed on a 1.4 GB, 32-bit, 720p Android 14 stick: if it is smooth there, it is smooth anywhere.
A screen saver (your wallpaper drifting slowly under a large clock), tiles tinted from each app's own icon, and a hero line that is real information are shangOS's own.
A hardware check picks how much the wallpaper animates (Light, Balanced or Quality); Settings, Performance overrides it. On Light, the wallpaper stays still and Settings hides the switches for living wallpaper, room lighting and frosted glass, which Light turns off anyway.

## Privacy, in one table
| | Full build (`release`) | `offline` build |
|---|---|---|
| INTERNET permission | yes | **none**: Android blocks every connection |
| Weather | **off** until you turn it on; contacts `api.open-meteo.com`. Your city comes from a list built into the app: no location lookup | not available |
| Remote Up Next posters | Wi-Fi/Ethernet only by default; https only, never to local addresses | not available |
| Update check | **off** until you choose Check now; contacts `api.github.com` for the latest release tag only; never downloads, installs or opens a browser | not available |
| Network activity receipt | local only: host, kind, time and outcome of each attempt/result (e.g. allowed then succeeded or failed); no URLs, paths, bodies or tokens; Clear in Settings → Privacy; excluded from backups | same |
| Profiles, Kids mode and PIN | launcher-level only: limits what this launcher shows and opens; the PIN is a salted PBKDF2 hash and a convenience, not a system security boundary — Android, other launchers, TV settings or ADB can bypass it. Custom tile pictures are shared across profiles and recent apps are one TV-wide list filtered by visibility in 0.9 | same |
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
Needs JDK 17+, the Android SDK (`build-tools`, `platforms;android-34`), python3, zip. Linux, macOS, or Windows via WSL2.
The sources use `androidx.annotation` for documentation only: fetch the jar named in `libs/README.md` once. Release and offline builds run R8 (`proguard-rules.pro`); `SHRINK=0 ./build.sh release` skips it.
```
export ANDROID_SDK_ROOT=$HOME/android-sdk
./build.sh release        # or: offline | debug        -> dist/shangos-<variant>.apk
./test/run.sh             # unit tests (needs JUnit 4: apt install junit4)
```
For repository checks, install `shellcheck`, `shfmt`, `xmllint`, and
`google-java-format`, then run:
```
./tools/lint.sh
./tools/format.sh --check
./tools/format.sh --write
```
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
