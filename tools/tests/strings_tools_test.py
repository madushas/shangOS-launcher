#!/usr/bin/env python3
"""Tests for tools/strings-table.py and tools/pseudo-strings.py (stdlib only).

Run: python3 tools/tests/strings_tools_test.py
"""
import importlib.util
import pathlib
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parent.parent.parent


def load_tool(filename, name):
    spec = importlib.util.spec_from_file_location(name, ROOT / "tools" / filename)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


pseudo = load_tool("pseudo-strings.py", "pseudo_strings_tool")
table = load_tool("strings-table.py", "strings_table_tool")


class StringsToolsTest(unittest.TestCase):
    def test_pseudo_preserves_placeholders_escapes_entities_and_wraps_text(self):
        self.assertEqual("[Stép %1$d öf %2$d]", pseudo.pseudo_text("Step %1$d of %2$d"))
        self.assertEqual("[Héllö 50%]", pseudo.pseudo_text("Hello 50%"))
        self.assertEqual("[Ît\\'s Á]", pseudo.pseudo_text("It\\'s A"))
        self.assertEqual("[TV&amp;rsquo;s]", pseudo.pseudo_text("TV&amp;rsquo;s"))
        self.assertEqual("", pseudo.pseudo_text(""))

    def test_pseudo_generator_ignores_pseudo_tags_inside_comments(self):
        import importlib.util, pathlib, tempfile
        spec = importlib.util.spec_from_file_location("pseudo_mod", ROOT / "tools" / "pseudo-strings.py")
        mod = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(mod)
        with tempfile.TemporaryDirectory() as tmp:
            path = pathlib.Path(tmp) / "strings.xml"
            path.write_text(
                "<resources><!-- has <plurals> and <string> in a comment -->"
                '<string name="greeting">Hello</string></resources>',
                encoding="utf-8",
            )
            out = mod.generate(path)
        self.assertIn("[Héllö]", out)
        self.assertIn("<!-- has <plurals> and <string> in a comment -->", out)

    def test_pseudo_locale_check_passes_and_generation_is_stable(self):
        self.assertEqual(0, pseudo.check())
        self.assertEqual(pseudo.PSEUDO.read_text(encoding="utf-8"), pseudo.generate())

    def test_pseudo_generator_rejects_missing_string_file_key_drift(self):
        # The checked-in pseudo file has exactly the same key set as English.
        en_strings, en_plurals = pseudo._decoded(pseudo.VALUES)
        xa_strings, xa_plurals = pseudo._decoded(pseudo.PSEUDO)
        self.assertEqual(set(en_strings), set(xa_strings))
        self.assertEqual(set(en_plurals), set(xa_plurals))

    def test_strings_table_is_current_and_maps_every_key(self):
        generated = table.generate()
        self.assertEqual(table.TABLE.read_text(encoding="utf-8"), generated)
        self.assertIn('case "app_name":', generated)
        self.assertIn('case "setup_progress":', generated)
        self.assertIn("R.string.app_name", generated)
        self.assertIn("R.plurals.common_app_count", generated)

    def test_duplicate_or_bad_resource_names_are_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = pathlib.Path(tmp) / "strings.xml"
            path.write_text(
                '<resources><string name="dupe">a</string><string name="dupe">b</string></resources>',
                encoding="utf-8",
            )
            with self.assertRaises(ValueError):
                table.read_resources(path)
            path.write_text(
                '<resources><string name="BadName">a</string></resources>', encoding="utf-8"
            )
            with self.assertRaises(ValueError):
                table.read_resources(path)


if __name__ == "__main__":
    unittest.main()
