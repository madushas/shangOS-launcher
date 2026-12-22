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

    def test_rows_off_the_site_are_the_allowlist(self):
        unlisted = {r["id"] for r in self.rows if not r["text"]}
        self.assertEqual(unlisted, settings_rows.NOT_ON_SITE)

    def test_nested_markup_keeps_all_its_text(self):
        import tempfile

        with tempfile.NamedTemporaryFile("w", suffix=".xml", delete=False, encoding="utf-8") as f:
            f.write('<resources><string name="s">before <b>bold</b> after</string></resources>')
            path = f.name
        try:
            self.assertEqual(settings_rows.read_strings(path), {"s": "before bold after"})
        finally:
            import os

            os.unlink(path)

    def test_the_generator_has_no_settings_row_of_its_own(self):
        source = (ROOT / "tools/build-site.py").read_text(encoding="utf-8")
        self.assertIn("*site_rows()", source)
        self.assertEqual(re.findall(r'\["(?:Appearance|Motion and sound|Home|System): ', source), [])


    def test_language_row_is_present_listed_and_after_your_name(self):
        ids = [r["id"] for r in self.rows]
        self.assertIn("language", ids)
        self.assertEqual(ids.index("language"), ids.index("name") + 1)
        row = next(r for r in self.rows if r["id"] == "language")
        self.assertEqual(row["title"], "Language")
        self.assertEqual(row["kind"], "VALUE")
        self.assertEqual(row["rule"], "ALWAYS")
        self.assertIsNotNone(row["text"])
        self.assertIn("Appearance: Language", dict(settings_rows.site_rows()))

    def test_english_sections_and_appearance_titles_are_preserved(self):
        self.assertEqual(
            [v[0] for v in self.sections.values()],
            ["Appearance", "Motion and sound", "Home", "Privacy", "System"],
        )
        appearance = [r["title"] for r in self.rows if r["section"] == "APPEARANCE"]
        self.assertEqual(
            appearance[:7],
            [
                "Wallpaper", "Look", "Your name", "Language", "Clock",
                "Now Playing chip", "Home style",
            ],
        )
        privacy = [r["title"] for r in self.rows if r["section"] == "PRIVACY"]
        self.assertEqual(privacy, ["Privacy and permissions"])


    def test_update_check_row_is_present_listed_and_in_system(self):
        ids = [r["id"] for r in self.rows]
        self.assertIn("update-check", ids)
        row = next(r for r in self.rows if r["id"] == "update-check")
        self.assertEqual(row["title"], "Check for updates")
        self.assertEqual(row["section"], "SYSTEM")
        self.assertEqual(row["kind"], "VALUE")
        self.assertEqual(row["rule"], "ALWAYS")
        self.assertIsNotNone(row["text"])
        self.assertIn("System: Check for updates", dict(settings_rows.site_rows()))

    def test_site_table_has_the_same_32_rows(self):
        names = dict(settings_rows.site_rows())
        self.assertEqual(len(names), 33)
        # aapt escapes are decoded for the website, like the app's own text
        self.assertIn("pack's", names["Appearance: Icon pack"])
        self.assertNotIn("\\", names["Appearance: Icon pack"])
        for name in (
            "Appearance: Look",
            "Appearance: Language",
            "Appearance: Now Playing chip",
            "Appearance: Tile shape",
            "Appearance: Icon pack",
            "Home: Home rows",
            "System: Profile",
            "System: Locked apps",
            "System: Backup & restore",
            "System: Check for updates",
        ):
            self.assertIn(name, names)
        # Deliberately kept off the website Settings table (they stay in the app's own help):
        # Preview size is debug-only; Fluid motion, Living wallpaper and Navigation sounds are
        # per-effect switches; Home screen, Screen saver and Device settings are device/system
        # rows rather than launcher settings. Every 0.9 user-facing row is listed above.
        for name in (
            "Appearance: Preview size (debug)",
            "Motion and sound: Fluid motion",
            "Motion and sound: Living wallpaper",
            "Motion and sound: Navigation sounds",
            "Home: Home screen",
            "System: Screen saver",
            "System: Device settings",
        ):
            self.assertNotIn(name, names)

    def test_missing_resource_fails_loudly(self):
        source = settings_rows.JAVA.read_text(encoding="utf-8").replace(
            '"settings_row_language_title"', '"settings_row_does_not_exist"', 1
        )
        import tempfile
        with tempfile.TemporaryDirectory() as tmp:
            path = pathlib.Path(tmp) / "SettingsRows.java"
            path.write_text(source, encoding="utf-8")
            with self.assertRaises(ValueError):
                settings_rows.load(path=path)

    def test_every_row_bound_in_the_app(self):
        pages = (ROOT / "src/dev/madusha/shangos/SettingsPages.java").read_text(encoding="utf-8")
        consts = re.findall(r"static final String ([A-Z_]+) = ", settings_rows.JAVA.read_text(encoding="utf-8"))
        for const in consts:
            self.assertRegex(pages, r"\b(?:SettingsRow\.(?:value|toggle)\(\s*%s\b)" % const, const)



if __name__ == "__main__":
    unittest.main()
