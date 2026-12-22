  The upstream "before" APK is a local artifact and is not committed (baseline/*.apk is git-ignored).
  It was the UNTOUCHED Luma TV 2.4 (upstream commit 8ce6838), package dev.luma.tv, built with this
  project's build.sh and a throwaway local key. Build or obtain it yourself, install it next to
  shangOS, measure it, then `adb uninstall dev.luma.tv`. It is NOT part of shangOS and has the
  problems listed in the change guide (cleartext enabled, House Control WebView, etc.). Do not make
  it your home screen.
    adb install baseline/upstream-luma-tv-2.4-8ce6838.apk
    tools/baseline.sh -s <TV_IP>:5555 dev.luma.tv/.MainActivity upstream
