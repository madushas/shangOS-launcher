#!/usr/bin/env python3
"""Run: python3 tools/tests/settings_rows_test.py

The website's Settings table must come from SettingsRows.java (the rows the app draws): this reads
that file the way build-site.py does and checks the shape the generator relies on, and that no
row is written out by hand in the generator again."""
import pathlib
import re
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
sys.path.insert(0, str(ROOT / "tools"))
import settings_rows  # noqa: E402


class SettingsRowsTest(unittest.TestCase):
    def setUp(self):
        self.sections, self.rows = settings_rows.load()

    def test_every_row_is_read(self):
        java = settings_rows.JAVA.read_text(encoding="utf-8")
        self.assertEqual(len(self.rows), java.count("                Section."))
        self.assertEqual(len(self.rows), len(re.findall(r"static final String [A-Z_]+ = ", java)))

    def test_ids_and_titles_are_unique(self):
        for key in ("id", "title"):
            values = [r[key] for r in self.rows]
            self.assertEqual(len(values), len(set(values)), key)

    def test_sections_are_the_five_the_app_shows(self):
        self.assertEqual(
            [v[0] for v in self.sections.values()],
            ["Appearance", "Motion and sound", "Home", "Privacy", "System"],
        )

    def test_rows_come_in_section_order(self):
        order = list(self.sections)
        seen = [order.index(r["section"]) for r in self.rows]
        self.assertEqual(seen, sorted(seen))

    def test_site_names_follow_the_rule(self):
        names = dict(settings_rows.site_rows())
        self.assertIn("Appearance: Names on tiles", names)
        self.assertIn("Privacy", names)  # a label the catalogue sets
        self.assertIn("System: About", names)
        self.assertNotIn("Motion and sound: Navigation sounds", names)  # not on the site

    def test_site_text_is_html_for_the_page_and_never_empty(self):
        for name, text in settings_rows.site_rows():
            self.assertTrue(text.strip(), name)
            self.assertNotIn("\n", text)

    def test_the_generator_has_no_settings_row_of_its_own(self):
        source = (ROOT / "tools/build-site.py").read_text(encoding="utf-8")
        self.assertIn("*site_rows()", source)
        self.assertEqual(re.findall(r'\["(?:Appearance|Motion and sound|Home|System): ', source), [])

    def test_every_row_is_bound_in_the_app(self):
        pages = (ROOT / "src/dev/madusha/shangos/SettingsPages.java").read_text(encoding="utf-8")
        consts = re.findall(r"static final String ([A-Z_]+) = ", settings_rows.JAVA.read_text(encoding="utf-8"))
        for const in consts:
            self.assertRegex(pages, r"\b(?:SettingsRow\.(?:value|toggle)\(\s*%s\b)" % const, const)


if __name__ == "__main__":
    unittest.main()
