#!/usr/bin/env python3
"""Side-by-side table of tools/baseline.sh reports: python3 tools/compare.py docs/measure-a.txt docs/measure-b.txt ...
The first file is the reference; every other column shows the change against it (negative is better for all rows here)."""
import os
import re
import sys

ROWS = [  # (metric, label, unit)
    ("apk_bytes", "APK size", "bytes"),
    ("launch_median_ms", "Launch after force-stop, median", "ms"), ("launch_min_ms", "Launch after force-stop, best", "ms"),
    ("launch_first_ms", "Launch after force-stop, 1st run", "ms"),
    # older reports (script v2 before the launch_* rename) used cold_*; same meaning
    ("cold_median_ms", "Cold start (old name), median", "ms"), ("cold_min_ms", "Cold start (old name), best", "ms"),
    ("fully_drawn_median_ms", "Fully drawn (apps on screen)", "ms"),
    ("return_ms_median", "Return to Home, median", "ms"), ("return_ms_max", "Return to Home, worst", "ms"), ("return_jank_pct", "Jank during returns", "%"),
    ("mem_pss_kb", "Memory, total PSS (idle)", "kB"), ("mem_native_kb", "  native heap", "kB"), ("mem_graphics_kb", "  graphics", "kB"),
    ("mem_java_kb", "  java heap", "kB"), ("mem_code_kb", "  code", "kB"), ("mem_swap_kb", "  swapped out", "kB"),
    ("mem_after_returns_pss_kb", "Memory after 10 returns", "kB"),
    ("after_native_kb", "  native heap after returns", "kB"), ("after_graphics_kb", "  graphics after returns", "kB"),
    ("after_java_kb", "  java heap after returns", "kB"), ("cpu_idle_pct", "CPU while idle on Home", "% core"),
    ("frames", "Frames drawn in focus test", "frames"), ("jank_pct", "Janky frames", "%"), ("slow_ui_frames", "Slow UI thread frames", "frames"),
    ("p50_ms", "Frame time p50", "ms"), ("p90_ms", "Frame time p90", "ms"), ("p99_ms", "Frame time p99", "ms"),
]

def read(path):
    label, metrics, info = path, {}, {}
    with open(path, encoding="utf-8", errors="replace") as f:
        lines = f.read().splitlines()
    for line in lines:
        m = re.match(r"== (\S+)", line)
        if m and label == path: label = m.group(1)
        m = re.match(r"METRIC (\w+)=(.*)$", line)
        if m:
            try: metrics[m.group(1)] = float(m.group(2))
            except ValueError: pass
        m = re.match(r"INFO (\w+)=(.*)$", line)
        if m: info[m.group(1)] = m.group(2)
    return label, metrics, info

def fmt(v, unit):
    if v is None: return "-"
    return f"{v:,.0f}" if unit not in ("%", "% core") else f"{v:.2f}"

def main(paths):
    reports = [read(p) for p in paths]
    width = max(len(r[0]) for r in reports) + 2
    print(f"{'':32s}" + "".join(f"{r[0]:>{max(width,14)}s}" for r in reports) + "   change vs first")
    for key, name, unit in ROWS:
        vals = [r[1].get(key) for r in reports]
        if all(v is None for v in vals): continue
        cells = "".join(f"{fmt(v, unit):>{max(width,14)}s}" for v in vals)
        deltas = []
        base = vals[0]
        for v in vals[1:]:
            deltas.append("-" if v is None or base in (None, 0) else f"{(v - base) / base * 100:+.0f}%")
        print(f"{name + ' (' + unit + ')':32s}{cells}   {' '.join(deltas)}")
    print()
    for key in ("version", "device", "default_home", "compile"):
        for label, _, info in reports:
            if key in info: print(f"{label:>14s} {key}: {info[key]}")
    print("\nA '-' means that part was not measured or was marked INVALID in the report. Compare only reports that share the same")
    print("device, wallpaper and compile state (see the INFO lines above), and treat differences under about 10% as noise.")

if __name__ == "__main__":
    if len(sys.argv) < 3: sys.exit(__doc__)
    for path in sys.argv[1:]:
        if not os.path.isfile(path): sys.exit("compare: no such report: " + path)
    main(sys.argv[1:])
