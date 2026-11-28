#!/usr/bin/env python3
"""The QR codes the app shows are real codes for the addresses in SetupGuide.java."""
import importlib.util
import os
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("qr_drawable", os.path.join(HERE, "..", "qr-drawable.py"))
qr = importlib.util.module_from_spec(spec)
spec.loader.exec_module(qr)


class QrDrawableTest(unittest.TestCase):
    def test_each_drawable_is_a_square_code_with_three_finder_patterns(self):
        for name, stem, _ in qr.DRAWABLES:
            grid = qr.read(stem)
            n = len(grid)
            self.assertEqual(n, len(grid[0]), stem)
            for row, col in ((0, 0), (0, n - 7), (n - 7, 0)):
                for i in range(7):
                    self.assertTrue(grid[row][col + i] and grid[row + 6][col + i], stem)
                    self.assertTrue(grid[row + i][col] and grid[row + i][col + 6], stem)

    def test_each_drawable_reads_back_as_its_address(self):
        for name, stem, _ in qr.DRAWABLES:
            got = qr.decode(qr.read(stem))
            if got is None:
                self.skipTest("OpenCV is not installed")
            self.assertEqual(got, qr.url(name), stem)

    def test_the_default_home_address_is_on_the_website(self):
        self.assertEqual(qr.url("HOME_URL"), "https://shangos.madusha.dev/make-default-home")

    def test_the_drawable_is_what_the_tool_makes(self):
        try:
            import segno  # noqa: F401
        except ImportError:
            self.skipTest("segno is not installed")
        self.assertEqual(qr.make(qr.url("HOME_URL")), qr.read("qr_home"))


if __name__ == "__main__":
    unittest.main()
