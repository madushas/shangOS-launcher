#!/usr/bin/env python3
"""tools/check-translations.py catches key, placeholder, plural and untranslated-string drift."""
import importlib.util
import os
import unittest
import xml.etree.ElementTree as ET

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("check_translations", os.path.join(HERE, "..", "check-translations.py"))
tr = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tr)


def catalog(xml):
    return {e.get("name"): e for e in ET.fromstring("<resources>%s</resources>" % xml)}


EN = catalog("""
<string name="hello">Hello %1$s, you have %2$d new items</string>
<string name="brand">shangOS</string>
<plurals name="count"><item quantity="one">%d item</item><item quantity="other">%d items</item></plurals>
<string-array name="days"><item>Mon</item><item>Tue</item></string-array>
""")


class CheckTranslationsTest(unittest.TestCase):
    def test_a_faithful_translation_is_clean(self):
        other = catalog("""
<string name="hello">Bonjour %1$s, vous avez %2$d nouveautés</string>
<string name="brand">shangOS</string>
<plurals name="count"><item quantity="one">%d article</item><item quantity="other">%d articles</item></plurals>
<string-array name="days"><item>Lun</item><item>Mar</item></string-array>
""")
        self.assertEqual(tr.check(EN, other, "fr"), [])

    def test_a_brand_name_may_stay_identical(self):
        other = catalog('<string name="brand">shangOS</string>')
        self.assertEqual(tr.check({"brand": EN["brand"]}, other, "fr"), [])
        noto = catalog('<string name="font">Noto Sans Sinhala</string>')
        self.assertEqual(
            tr.check(
                {"font": ET.fromstring('<string name="font">Noto Sans Sinhala</string>')},
                noto,
                "si",
            ),
            [],
        )

    def test_indonesian_folder_must_use_the_legacy_code(self):
        self.assertTrue(tr.folder_problem("values-id"))
        self.assertTrue(tr.folder_problem("values-b+id"))
        self.assertIsNone(tr.folder_problem("values-in"))
        self.assertIsNone(tr.folder_problem("values-pt-rBR"))

    def test_a_missing_key_is_reported(self):
        self.assertTrue(any("hello is missing" in line for line in tr.check(EN, catalog(""), "de")))

    def test_positional_placeholders_may_be_reordered_but_not_changed(self):
        other = catalog("""
<string name="hello">Hallo %2$d, %1$s</string>
<string name="brand">shangOS</string>
<plurals name="count"><item quantity="one">%d Ding</item><item quantity="other">%d Dinge</item></plurals>
<string-array name="days"><item>Mo</item><item>Di</item></string-array>
""")
        self.assertEqual([], tr.check(EN, other, "de"))
        broken = catalog("""
<string name="hello">Hallo %3$d, %1$s</string>
<string name="brand">shangOS</string>
<plurals name="count"><item quantity="one">%d Ding</item><item quantity="other">%d Dinge</item></plurals>
<string-array name="days"><item>Mo</item><item>Di</item></string-array>
""")
        self.assertTrue(any("placeholders" in line for line in tr.check(EN, broken, "de")))

    def test_short_identical_labels_and_credit_names_are_allowed(self):
        base = catalog("""
<string name="power">Pause</string>
<string name="version">Version %1$s</string>
<string name="credit_pexels_author">Ada Lovelace, Grace Hopper</string>
<string name="device_apple_tv">Apple TV</string>
""")
        self.assertEqual([], tr.check(base, base, "de"))

    def test_a_missing_plural_quantity_is_reported(self):
        other = catalog("""
<string name="hello">Hallo %1$s, %2$d</string>
<string name="brand">shangOS</string>
<plurals name="count"><item quantity="other">%d Dinge</item></plurals>
<string-array name="days"><item>Mo</item><item>Di</item></string-array>
""")
        self.assertTrue(any("plural quantities" in line for line in tr.check(EN, other, "de")))

    def test_english_left_in_place_is_reported(self):
        other = catalog("""
<string name="hello">Hello %1$s, you have %2$d new items</string>
<string name="brand">shangOS</string>
<plurals name="count"><item quantity="one">%d item</item><item quantity="other">%d items</item></plurals>
<string-array name="days"><item>Mon</item><item>Tue</item></string-array>
""")
        self.assertTrue(any("is still English" in line for line in tr.check(EN, other, "de")))


if __name__ == "__main__":
    unittest.main()
