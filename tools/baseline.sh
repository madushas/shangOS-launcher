#!/bin/bash
# Measures a launcher on the real TV; writes docs/measure-<label>.txt with human-readable text AND "METRIC key=value" lines
# that tools/compare.py turns into a side-by-side table.
#   tools/baseline.sh [-s DEVICE] <package/.Activity> <label>
# Examples:
#   SET_HOME=1 tools/baseline.sh -s 192.168.1.50:5555 dev.luma.tv/.MainActivity upstream
#   SET_HOME=1 COMPILE=speed tools/baseline.sh -s 192.168.1.50:5555 dev.madusha.shangos/.MainActivity shangos-auto
# FAIRNESS RULES (v1 broke these): measure each launcher as the default Home (SET_HOME=1 does that, reversibly); use the
# same COMPILE for both; same wallpaper; reboot the TV and wait 2 minutes first; do not touch the remote while it runs.
# Env: OUTDIR=dir where the report is written (default docs) | SET_HOME=1 make the candidate the default home first | COMPILE=speed|speed-profile|verify  compile it first
#      QUICK=1 shorter waits (about 4 minutes instead of 8) | FAST=1 no sleeps (only for testing this script with a fake adb)
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
DEV=""
if [ "${1:-}" = "-s" ]; then
    DEV="$2"
    shift 2
fi
COMP="${1:?usage: baseline.sh [-s DEVICE] <package/.Activity> <label>}"
LABEL="${2:?label}"
PKG="${COMP%%/*}"
ADB=(adb)
[ -n "$DEV" ] && ADB=(adb -s "$DEV")
sh() { "${ADB[@]}" shell "$@" | tr -d '\r'; }
nap() { [ "${FAST:-0}" = 1 ] || sleep "$@"; }
# Reliable Home and Settings primitives, validated on onn./Android 14.
# `input keyevent KEYCODE_HOME` is unreliable here (silent no-op), and
# `am start -a android.settings.SETTINGS` frequently fails to actually bring
# Settings to the front. Both replacements below use -W so we know the
# activity is visible before returning.
go_home() {
    sh am start -W -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1
    nap 3
}
go_settings() {
    sh am start -W -n com.android.tv.settings/.MainSettings >/dev/null 2>&1
    nap 3
}
OUTDIR="${OUTDIR:-docs}"
mkdir -p "$OUTDIR"
OUT="$OUTDIR/measure-$LABEL.txt"
: >"$OUT"
say() { echo "$*" | tee -a "$OUT"; }
metric() { say "METRIC $1=$2"; }
info() { say "INFO $1=$2"; }
median() { sort -n | awk '{a[NR]=$1} END{if(NR==0)print "n/a"; else print a[int((NR+1)/2)]}'; }
minimum() { sort -n | head -1; }
maximum() { sort -n | tail -1; }
num() { sed -E 's/[^0-9.]*([0-9.]+).*/\1/'; }       # first number in the line
value() { sed -E 's/.*: *([0-9.]+) *(ms)?.*/\1/'; } # the number after the colon (a "90th percentile: 34ms" line)
# The producer is read into a variable first: with `pipefail`, `dumpsys | grep -m1 | grep -q` reports FALSE on the real, large
# dumpsys output because grep exits early and dumpsys dies of SIGPIPE (status 141), even when the line matched.
top_line() {
    local t
    t=$(sh dumpsys activity activities)
    grep -m1 -E "topResumedActivity|mResumedActivity" <<<"$t" | sed "s/^ *//"
}
top_is_candidate() { [[ "$(top_line)" == *"$PKG"* ]]; }
pick() { grep -m1 -E "$1" <<<"$2"; } # first line of a captured text that matches (no pipe, so no SIGPIPE)
# "+613ms" or "+1s234ms" in a logcat line -> milliseconds (the first form has no seconds part).
log_ms() { sed -nE 's/.*: \+(([0-9]+)s)?([0-9]+)ms.*/\2 \3/p' | awk '{ if (NF == 1) print $1; else print $1 * 1000 + $2 }'; }
default_home() { sh cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1; }
start_time() { sh "$@" | sed -nE 's/.*TotalTime: *([0-9]+).*/\1/p' | head -1; } # prints nothing when the start did not happen

# ---------------- preflight: stop early instead of producing numbers that mean nothing ----------------
"${ADB[@]}" get-state >/dev/null 2>&1 || {
    echo "No TV connected: adb connect <IP>:5555"
    exit 1
}
PKG_LIST="$(sh pm list packages "$PKG")" || true
grep -qx "package:$PKG" <<<"$PKG_LIST" || {
    echo "$PKG is not installed on the TV"
    exit 1
}
HOME_NOW="$(default_home)" || true
if ! grep -q "^$PKG/" <<<"$HOME_NOW"; then
    if [ "${SET_HOME:-0}" = 1 ]; then
        sh cmd package set-home-activity "$COMP" >/dev/null
        nap 2
    else
        echo "ABORT: $PKG is not the default home screen, so the Home button would open another launcher and the frame, return and cold-start numbers would be wrong (that is what broke the first report). Run again with SET_HOME=1 (reversible with the project's restore script)."
        exit 1
    fi
fi
HOME_NOW="$(default_home)" || true
grep -q "^$PKG/" <<<"$HOME_NOW" || {
    echo "ABORT: could not make $PKG the default home"
    exit 1
}
COMPILE_OUT=""
if [ -n "${COMPILE:-}" ]; then COMPILE_OUT=$(sh cmd package compile -m "$COMPILE" -f "$PKG" 2>&1); fi

say "== $LABEL  $(date -u +%FT%TZ)"
info package "$PKG"
PKG_DUMP=$(sh dumpsys package "$PKG")
info version "$(pick versionName "$PKG_DUMP" | sed 's/^ *versionName=//')"
info device "$(sh getprop ro.product.manufacturer) $(sh getprop ro.product.model), Android $(sh getprop ro.build.version.release) (API $(sh getprop ro.build.version.sdk)), $(sh getprop ro.product.cpu.abi)"
info memory "$(sh grep MemTotal /proc/meminfo | tr -s ' ')"
info display "$(sh wm size | tail -1) $(sh wm density | tail -1)"
info default_home "$(default_home)"
info top_activity_initial "$(top_line)"
[ -n "$COMPILE_OUT" ] && info compile_output "$(tr '\n' ' ' <<<"$COMPILE_OUT")"
info compile "$(grep -A8 'Dexopt state' <<<"$PKG_DUMP" | grep -oE 'status=[a-z-]+' | head -1) compile_requested=${COMPILE:-none}"
APK_BYTES=$(sh ls -l "$(sh pm path "$PKG" | head -1 | sed 's/package://')" | awk '{print $5}')
metric apk_bytes "$APK_BYTES"

# ---------------- launch after force-stop ----------------
# The launcher is the default home, so `am kill` cannot kill it (Android relaunches it immediately) and `am force-stop` races
# with the OS restarting Home, which usually wins. So each run force-stops the app, waits for the process to go, starts Home and
# reads the first-frame time ("Displayed ...") that the system logs. The method is identical for both launchers, so the bias is
# fair; the numbers are reported as `launch_*`, not `cold_*`, because they are not guaranteed to be true cold starts.
say
say "-- launch after force-stop (8 runs; first frame ms; lower is better)"
go_home
nap 2
TT=()
FIRST=""
FDS=()
for i in 1 2 3 4 5 6 7 8; do
    go_settings
    sh logcat -c >/dev/null 2>&1
    sh am force-stop "$PKG" >/dev/null 2>&1
    j=0
    while [ -n "$(sh pidof "$PKG")" ] && [ $j -lt 30 ]; do
        sleep 0.1
        j=$((j + 1))
    done
    sh am start -a android.intent.action.MAIN -c android.intent.category.HOME >/dev/null 2>&1
    t=""
    j=0
    while [ $j -lt 40 ]; do
        LOG=$(sh logcat -d -s ActivityTaskManager:I)
        t=$(pick "Displayed $PKG/" "$LOG" | log_ms)
        [ -n "$t" ] && break
        sleep 0.5
        j=$((j + 1))
    done
    if [ -z "$t" ] || [ "$t" = 0 ]; then
        say "run $i: no Displayed log within 20s (not counted)"
        continue
    fi
    say "run $i: first frame ${t}ms"
    [ -z "$FIRST" ] && FIRST="$t"
    TT+=("$t")
    nap 3
    # "Fully drawn" is logged a little after "Displayed", only by builds that call reportFullyDrawn() (shangOS does).
    LOG=$(sh logcat -d -s ActivityTaskManager:I)
    fd=$(grep "Fully drawn $PKG" <<<"$LOG" | log_ms | head -1)
    [ -n "$fd" ] && FDS+=("$fd")
done
if [ ${#TT[@]} -gt 0 ]; then
    metric launch_runs "${#TT[@]}"
    metric launch_first_ms "$FIRST"
    metric launch_median_ms "$(printf '%s\n' "${TT[@]}" | median)"
    metric launch_min_ms "$(printf '%s\n' "${TT[@]}" | minimum)"
    metric launch_max_ms "$(printf '%s\n' "${TT[@]}" | maximum)"
else say "NO VALID LAUNCHES: do not trust this report's start-up numbers"; fi

if [ ${#FDS[@]} -gt 0 ]; then
    say "fully drawn (ms, once the apps are on screen): ${FDS[*]}"
    metric fully_drawn_median_ms "$(printf '%s\n' "${FDS[@]}" | median)"
fi

# ---------------- memory and idle CPU, Home on screen ----------------
WAIT=$([ "${QUICK:-0}" = 1 ] && echo 15 || echo 60)
say
say "-- memory after ${WAIT} s idle (kB)"
sh am start -W -n "$COMP" >/dev/null 2>&1
nap 3
if ! top_is_candidate; then
    say "INVALID: $PKG not in front; top is: $(top_line)"
else
    nap "$WAIT"
    MEM=$(sh dumpsys meminfo "$PKG")
    say "$(echo "$MEM" | sed -n '/App Summary/,/TOTAL PSS/p' | sed 's/^ *//')"
    field() { pick "^ *$1:" "$MEM" | sed -E "s/^ *$1: *([0-9]+).*/\1/"; }
    metric mem_pss_kb "$(pick 'TOTAL PSS:' "$MEM" | sed -E 's/.*TOTAL PSS: *([0-9]+).*/\1/')"
    metric mem_java_kb "$(field 'Java Heap')"
    metric mem_native_kb "$(field 'Native Heap')"
    metric mem_graphics_kb "$(field 'Graphics')"
    metric mem_code_kb "$(field 'Code')"
    metric mem_swap_kb "$(pick 'TOTAL SWAP PSS:' "$MEM" | sed -E 's/.*TOTAL SWAP PSS: *([0-9]+).*/\1/')"

    WINDOW=$([ "${QUICK:-0}" = 1 ] && echo 15 || echo 30)
    PID=$(sh pidof "$PKG" | awk '{print $1}')
    ticks() { sh cat "/proc/$PID/stat" | sed 's/.*) //' | awk '{print $12+$13}'; }
    say
    say "-- CPU used by the launcher over ${WINDOW} s of idle Home (percent of one core; the live wallpaper is the main cost)"
    T0=$(ticks)
    nap "$WINDOW"
    T1=$(ticks)
    if [ -n "$T0" ] && [ -n "$T1" ]; then
        CPU=$(awk -v a="$T0" -v b="$T1" -v t="$WINDOW" 'BEGIN{printf "%.2f", (b-a)/(t*100)*100}')
        say "cpu_idle: $CPU %"
        metric cpu_idle_pct "$CPU"
    else say "could not read /proc/$PID/stat"; fi
fi

# ---------------- frame timing while moving focus (same key loop as v1, so old upstream numbers stay comparable) ----------------
gfx() { # $1 = prefix for metrics
    local g frames
    g=$(sh dumpsys gfxinfo "$PKG")
    frames=$(pick 'Total frames rendered' "$g" | value)
    if [ -z "$frames" ] || [ "$frames" = 0 ]; then return 1; fi
    echo "$g" | grep -E 'Total frames|Janky frames|percentile|Number (Missed|Slow)' | sed 's/^ */  /'
    echo "frames=$frames"
    echo "jank=$(pick '^ *Janky frames:' "$g" | sed -E 's/.*\(([0-9.]+)%\).*/\1/')"
    for p in 50 90 95 99; do echo "p$p=$(pick "^ *${p}th percentile" "$g" | value)"; done
    echo "slow_ui=$(pick 'Number Slow UI thread' "$g" | value)"
}
say
say "-- frame timing while moving focus (3 rounds of 30 right + 30 left)"
J=()
P50=()
P90=()
P99=()
FR=()
SU=()
for r in 1 2 3; do
    sh am start -W -n "$COMP" >/dev/null 2>&1
    nap 3
    top_is_candidate || {
        say "round $r INVALID: $PKG not in front; top is: $(top_line)"
        continue
    }
    sh dumpsys gfxinfo "$PKG" reset >/dev/null
    sh 'for i in $(seq 1 30); do input keyevent KEYCODE_DPAD_RIGHT; done; for i in $(seq 1 30); do input keyevent KEYCODE_DPAD_LEFT; done'
    nap 1
    R=$(gfx) || {
        say "round $r INVALID: $PKG drew 0 frames (it was not on screen)"
        continue
    }
    say "round $r:"
    say "$(echo "$R" | grep -vE '^(frames|jank|p[0-9]+|slow_ui)=')"
    v() { echo "$R" | sed -n "s/^$1=//p"; }
    FR+=("$(v frames)")
    J+=("$(v jank)")
    P50+=("$(v p50)")
    P90+=("$(v p90)")
    P99+=("$(v p99)")
    SU+=("$(v slow_ui)")
done
if [ ${#J[@]} -gt 0 ]; then
    metric frames "$(printf '%s\n' "${FR[@]}" | median)"
    metric jank_pct "$(printf '%s\n' "${J[@]}" | median)"
    metric p50_ms "$(printf '%s\n' "${P50[@]}" | median)"
    metric p90_ms "$(printf '%s\n' "${P90[@]}" | median)"
    metric p99_ms "$(printf '%s\n' "${P99[@]}" | median)"
    metric slow_ui_frames "$(printf '%s\n' "${SU[@]}" | median)"
else say "NO VALID FRAME ROUNDS: do not trust this report's frame numbers"; fi

# ---------------- coming back to Home from another app, 10 times (what the app-list caching was for) ----------------
say
say "-- return to Home 10 times from Settings (warm start, ms) and memory afterwards"
sh dumpsys gfxinfo "$PKG" reset >/dev/null
RT=()
for i in 1 2 3 4 5 6 7 8 9 10; do
    go_settings
    t=$(start_time am start -W -a android.intent.action.MAIN -c android.intent.category.HOME)
    [ -n "$t" ] && RT+=("$t")
    nap 2
done
if [ ${#RT[@]} -gt 0 ]; then
    say "return times: ${RT[*]}"
    metric return_ms_median "$(printf '%s\n' "${RT[@]}" | median)"
    metric return_ms_max "$(printf '%s\n' "${RT[@]}" | maximum)"
fi
G=$(sh dumpsys gfxinfo "$PKG")
RF=$(pick 'Total frames rendered' "$G" | value)
if [ -n "$RF" ] && [ "$RF" != 0 ]; then metric return_jank_pct "$(pick '^ *Janky frames:' "$G" | sed -E 's/.*\(([0-9.]+)%\).*/\1/')"; fi
nap 5
MEM2=$(sh dumpsys meminfo "$PKG")
metric mem_after_returns_pss_kb "$(pick 'TOTAL PSS:' "$MEM2" | sed -E 's/.*TOTAL PSS: *([0-9]+).*/\1/')"
# The same breakdown as the idle memory: says WHICH kind of memory grew with use (pictures are graphics/native, objects are java).
after() { pick "^ *$1:" "$MEM2" | sed -E "s/^ *$1: *([0-9]+).*/\1/"; }
metric after_java_kb "$(after 'Java Heap')"
metric after_native_kb "$(after 'Native Heap')"
metric after_graphics_kb "$(after 'Graphics')"
metric after_code_kb "$(after 'Code')"
say "process still alive: $(sh pidof "$PKG" | awk '{print ($1==""?"NO":"yes")}')"

say
say "Saved to $OUT. Compare reports with: python3 tools/compare.py docs/measure-*.txt"
