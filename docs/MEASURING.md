# How to measure

Every performance claim must come from this TV, against upstream Luma, under the SAME conditions.
Raw reports (`docs/measure-*.txt`, `docs/measurements/`) are local artifacts and are not committed.

## Before you start (once)
1. `adb connect <TV_IP>:5555`. Install both: `baseline/upstream-luma-tv-2.4-8ce6838.apk` and your shangOS build. Open each once (shangOS shows
   its setup guide: finish or skip it).
2. Same wallpaper (Daybreak, the default) and same Wi-Fi on both. Reboot the TV, wait 2 minutes, close other apps.
3. Do not touch the remote during a run (about 5 minutes; `QUICK=1` shortens the waits).

## The runs
`SET_HOME=1` makes the launcher being measured the default home (the script refuses to run otherwise).
`COMPILE=speed` asks Android to compile the app; the report records what Android answered (`compile_output`) and the resulting state
(`compile`). **Both launchers must show the same state to be compared**; in the first reports shangOS stayed `verify` while upstream was
`speed-profile`, so first find out why (below).
```
SET_HOME=1 COMPILE=speed tools/baseline.sh -s <TV_IP>:5555 dev.luma.tv/.MainActivity upstream
SET_HOME=1 COMPILE=speed tools/baseline.sh -s <TV_IP>:5555 dev.madusha.shangos/.MainActivity shangos-auto
```
Then Settings -> Performance -> Light on the TV and:
```
SET_HOME=1 COMPILE=speed tools/baseline.sh -s <TV_IP>:5555 dev.madusha.shangos/.MainActivity shangos-light
python3 tools/compare.py docs/measure-upstream.txt docs/measure-shangos-auto.txt docs/measure-shangos-light.txt
```
When finished: `./shangos.sh -s <TV_IP>:5555 restore`.

## If shangOS stays at `status=verify`
```
adb -s <TV_IP>:5555 shell cmd package compile -m speed -f dev.madusha.shangos
adb -s <TV_IP>:5555 shell dumpsys package dev.madusha.shangos | grep -A8 "Dexopt state"
```
Send both outputs. (`shangos.sh install` also runs the compile step and hides its output.)

## What the numbers mean
- Launch after force-stop: first-frame time the system logs ("Displayed"). Not guaranteed to be a true cold start (the home app is restarted
  by Android), but the method is identical for both launchers. Fully drawn: until the apps are on screen (shangOS only).
- Memory PSS: what the launcher costs the TV. After 10 returns: whether memory grows with use (it did for upstream).
- CPU idle: the live wallpaper's price when nothing is touched. Frame time p90/p99 and janky %: smoothness while moving focus; 16 ms is one frame at 60 Hz.
- Differences under about 10% between runs of the same build are noise. Single samples are indications, not proof.

## Testing this script (no TV needed)
`python3 -m unittest tools/tests/bench_help_test.py` checks that `tools/bench.sh --help` works without a TV and that the
files the method refers to exist. A fake `adb` that reproduces the real `dumpsys` formats is a local developer setup, not part
of the repository; run it after any change to `tools/baseline.sh` or `tools/compare.py`.

## One command, one JSON file (shangOS, Luma TV and the TV's own launcher)
```
tools/bench.sh -s <TV_IP>:5555                      # every launcher that is installed; about 5 minutes each (QUICK=1 shortens it)
tools/bench.sh -s <TV_IP>:5555 --only shangos,stock # or choose
```
It runs `tools/baseline.sh` for each launcher with the same steps, then `tools/bench-json.py` merges the reports into `docs/data/bench.json`
(which TV, which versions, when, every number, and the few highlights the website shows). It refuses to merge reports from different TVs, and it gives
the TV's original Home back at the end (and switches the stock launcher off again if it was off).
- Install each launcher once and open it once first: shangOS (the wizard), Luma TV (the upstream APK described in `baseline/README.txt`). The TV's own launcher
  must exist; if `shangos.sh home` switched it off, `bench.sh` switches it on for its run only.
- Check a file: `python3 tools/bench-json.py --check docs/data/bench.json`. Show it on the site: `python3 tools/build-site.py` (then commit both).
- CI cannot measure a TV. `build.yml` checks that the committed file is valid and that the site matches it; `release.yml` publishes the file next to the APKs.
  To publish new numbers with a release: run `bench.sh` on the TV before tagging, commit the JSON and the rebuilt site. The site shows which version was measured and says so when it is older than the release.
