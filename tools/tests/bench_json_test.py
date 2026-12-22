#!/usr/bin/env python3
"""tools/bench-json.py builds valid JSON from baseline reports and rejects weak ones."""
import importlib.util
import json
import os
import tempfile
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("bench_json", os.path.join(HERE, "..", "bench-json.py"))
bj = importlib.util.module_from_spec(spec)
spec.loader.exec_module(bj)

REPORT = """== {label} 2026-12-21T12:44:24Z
INFO package=dev.madusha.shangos
INFO version=0.9.4
INFO device=onn. Full HD Streaming Device, Android 14 (API 34), armeabi-v7a
INFO memory=MemTotal: 1483088 kB
INFO display=1280x720 213
INFO compile=status=speed compile_requested=speed
METRIC launch_median_ms=600
METRIC mem_pss_kb=102400
METRIC mem_after_returns_pss_kb=204800
METRIC return_ms_median=120
METRIC cpu_idle_pct=12.5
METRIC apk_bytes=5242880
METRIC jank_pct=4.4
"""


def report(label):
    with tempfile.NamedTemporaryFile("w", suffix=".txt", delete=False, encoding="utf-8") as f:
        f.write(REPORT.format(label=label))
        return f.name


class BenchJsonTest(unittest.TestCase):
    def setUp(self):
        self.paths = [report("shangos"), report("googletv")]
        self.data = bj.build(self.paths)

    def tearDown(self):
        for path in self.paths:
            os.unlink(path)

    def write(self, data):
        with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as f:
            json.dump(data, f)
            return f.name

    def check(self, data):
        path = self.write(data)
        try:
            return bj.check(path)
        finally:
            os.unlink(path)

    def test_a_good_file_passes(self):
        self.assertEqual(self.check(self.data), [])

    def test_highlights_are_recomputed_from_metrics(self):
        bad = json.loads(json.dumps(self.data))
        bad["results"][0]["highlights"]["first_frame_ms"] = 1
        self.assertTrue(any("highlights do not match" in p for p in self.check(bad)))

    def test_duplicate_ids_are_rejected(self):
        bad = json.loads(json.dumps(self.data))
        bad["results"][1]["id"] = bad["results"][0]["id"]
        self.assertTrue(any("duplicate result ids" in p for p in self.check(bad)))

    def test_bad_generated_timestamp_is_rejected(self):
        bad = json.loads(json.dumps(self.data))
        bad["generated"] = "yesterday"
        self.assertTrue(any("generated is not" in p for p in self.check(bad)))

    def test_missing_device_memory_is_rejected(self):
        bad = json.loads(json.dumps(self.data))
        bad["device"]["memory_kb"] = None
        self.assertTrue(any("memory_kb" in p for p in self.check(bad)))

    def test_two_reports_with_one_id_do_not_build(self):
        with self.assertRaises(SystemExit):
            bj.build([self.paths[0], self.paths[0]])


if __name__ == "__main__":
    unittest.main()
