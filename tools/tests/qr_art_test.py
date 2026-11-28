#!/usr/bin/env python3
"""The QR art in the setup scripts is the website guide's address, and is current."""
import importlib.util
import os
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("qr_art", os.path.join(HERE, "..", "qr-art.py"))
qr = importlib.util.module_from_spec(spec)
spec.loader.exec_module(qr)


class QrArtTest(unittest.TestCase):
    def test_the_art_is_ascii_and_rectangular(self):
        lines = qr.art()
        self.assertEqual(len({len(l) for l in lines}), 1)
        for line in lines:
            line.encode("ascii")
            self.assertEqual(set(line) - set("_TBF"), set())

    def test_the_code_is_surrounded_by_light_modules(self):
        lines = qr.art()
        self.assertEqual(set(lines[0]), {"_"})
        for line in lines:
            self.assertEqual(line[:qr.QUIET], "_" * qr.QUIET)
            self.assertEqual(line[-qr.QUIET:], "_" * qr.QUIET)

    def test_the_drawable_is_a_square_code(self):
        grid = qr.matrix()
        self.assertEqual(len(grid), len(grid[0]))
        # A QR code has a finder pattern in three corners: a dark 7 x 7 ring.
        for row, col in ((0, 0), (0, len(grid) - 7), (len(grid) - 7, 0)):
            for i in range(7):
                self.assertTrue(grid[row][col + i] and grid[row + 6][col + i])
                self.assertTrue(grid[row + i][col] and grid[row + i][col + 6])

    def test_the_scripts_hold_the_current_art(self):
        body = "\n".join(qr.art())
        for path, rx in qr.targets():
            with open(path, encoding="utf-8", newline="") as f:
                m = rx.search(f.read())
            self.assertIsNotNone(m, path)
            self.assertEqual(m.group(2), body, path + " is stale: run tools/qr-art.py --write")

    def test_the_art_reads_back_as_the_guide_address(self):
        text = qr.decode(qr.art())
        if text is None:
            self.skipTest("OpenCV is not installed")
        self.assertEqual(text, qr.url())


if __name__ == "__main__":
    unittest.main()
