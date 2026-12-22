#!/usr/bin/env python3
"""tools/bench.sh --help works without a TV, and the files its method refers to exist."""
import os
import pathlib
import subprocess
import unittest

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


class BenchHelpTest(unittest.TestCase):
    def test_help_exits_zero_and_documents_the_command(self):
        run = subprocess.run(["bash", "tools/bench.sh", "--help"], cwd=ROOT,
                             capture_output=True, text=True, timeout=30)
        self.assertEqual(run.returncode, 0, run.stderr)
        self.assertIn("tools/bench.sh", run.stdout)
        self.assertIn("--only", run.stdout)
        self.assertIn("--out", run.stdout)

    def test_the_method_files_bench_refers_to_exist(self):
        for rel in ("tools/baseline.sh", "tools/compare.py", "tools/bench-json.py", "docs/MEASURING.md", "docs/data/bench.json"):
            self.assertTrue(os.path.isfile(os.path.join(ROOT, rel)), rel)
        bench = (pathlib.Path(ROOT) / "tools/bench.sh").read_text(encoding="utf-8")
        for rel in ("tools/baseline.sh", "docs/MEASURING.md"):
            self.assertIn(rel, bench, "%s is named by tools/bench.sh" % rel)

    def test_the_setup_app_is_never_managed(self):
        bench = (pathlib.Path(ROOT) / "tools/bench.sh").read_text(encoding="utf-8")
        self.assertNotIn("setupwraith", bench)


if __name__ == "__main__":
    unittest.main()
