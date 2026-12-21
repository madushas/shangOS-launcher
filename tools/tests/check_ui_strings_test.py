#!/usr/bin/env python3
"""Seeded tests for tools/check-ui-strings.py (stdlib only).

Run: python3 tools/tests/check_ui_strings_test.py
"""
import importlib.util
import pathlib
import sys
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parent.parent.parent


def load_tool():
    spec = importlib.util.spec_from_file_location(
        "check_ui_strings_tool", ROOT / "tools" / "check-ui-strings.py"
    )
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


tool = load_tool()


class CheckUiStringsTest(unittest.TestCase):
    def scan(self, source):
        with tempfile.TemporaryDirectory() as tmp:
            path = pathlib.Path(tmp) / "Sample.java"
            path.write_text(source, encoding="utf-8")
            return [lit for _, lit in tool.scan_file(path)]

    def test_detects_instance_and_static_call_literals(self):
        source = """
        class Sample {
            void build() {
                ui.text("Save", 12, 0, "sans-serif");
                Ui.text("Cancel", 12, 0, "sans-serif");
                view.setText("off");
                view.setContentDescription("Profile");
                overlays.notice("Title", "Body");
                overlays.menu("Menu", new String[] {"Add"});
                Toast.makeText(activity, "Error", Toast.LENGTH_SHORT).show();
                overlays.button(buttons, "Back", false, () -> {});
                overlays.row(left, "Done", false, () -> {});
                ui.string("language_system");
                ui.stringName("backup_saved_title");
                Ui.string(context, "literal");
                Ui.plural(context, "literal plural", 2);
                new String[] {"Add", "Remove"};
            }
        }
        """
        found = set(self.scan(source))
        for expected in [
            "Save",
            "Cancel",
            "off",
            "Profile",
            "Title",
            "Body",
            "Menu",
            "Error",
            "Back",
            "Done",
            "literal",
            "literal plural",
            "Add",
            "Remove",
        ]:
            self.assertIn(expected, found)
        # Stable resource names passed to stringName/pluralName are identifiers, not copy.
        self.assertNotIn("language_system", found)
        self.assertNotIn("backup_saved_title", found)

    def test_lowercase_single_tokens_are_not_blanket_allowlisted(self):
        self.assertFalse(tool.is_technical("off"))
        self.assertFalse(tool.is_technical("save"))
        self.assertFalse(tool.is_technical("cancel"))
        self.assertTrue(tool.is_technical("sans-serif"))
        self.assertTrue(tool.is_technical("application/zip"))
        self.assertTrue(tool.is_technical("image/*"))
        self.assertTrue(tool.is_technical("*/*"))
        self.assertTrue(tool.is_technical("android.permission.READ_TV_LISTINGS"))
        self.assertTrue(tool.is_technical("package:com.example"))
        self.assertTrue(tool.is_technical("https://example.com/a//b"))
        self.assertTrue(tool.is_technical("✓"))  # glyph, no letters
        self.assertTrue(tool.is_technical("language_system"))  # defined resource name
        self.assertTrue(tool.is_technical("music:blocked"))  # internal hero key
        self.assertTrue(tool.is_technical("tile:"))  # internal widget key
        self.assertFalse(tool.is_technical("music"))
        self.assertFalse(tool.is_technical("tile"))
        self.assertFalse(tool.is_technical("not_a_resource"))

    def test_comments_are_ignored_without_truncating_urls_or_comment_text_in_strings(self):
        source = """
        class Sample {
            void build() {
                // ui.text("Commented line", 12, 0, "sans-serif");
                /* overlays.menu("Commented block", new String[] {"No"}); */
                ui.text("https://example.com//x", 12, 0, "sans-serif"); ui.text("AfterUrl", 12, 0, "sans-serif");
                view.setText("a // b"); // view.setText("Trailing comment");
                char slash = '/'; view.setText("AfterChar");
            }
        }
        """
        found = set(self.scan(source))
        self.assertEqual(found, {"AfterUrl", "a // b", "AfterChar"})

    def test_technical_values_and_empty_strings_are_ignored(self):
        source = """
        class Sample {
            void build() {
                view.setText("");
                view.setText("application/zip");
                view.setText("image/*");
                view.setText("*/*");
                view.setText("package:dev.madusha.shangos");
                view.setText("https://shangos.madusha.dev/setup");
                view.setText("sans-serif");
            }
        }
        """
        self.assertEqual(self.scan(source), [])

    def test_resource_names_and_hero_keys_are_allowed_but_unknown_words_are_flagged(self):
        source = """
        class Sample {
            String build(Words words) {
                ui.stringName("language_system");
                words.stringName("common_done");
                words.stringName("Not a resource");
                ui.stringName("Off");
                view.setText("save");
                return "music:blocked" + "tile:";
            }
        }
        """
        found = set(self.scan(source))
        self.assertEqual(found, {"Not a resource", "Off", "save"})
        self.assertFalse(hasattr(tool, "A1_EXTRACTED"))

    def test_every_source_file_is_scanned(self):
        import subprocess

        command = [sys.executable, str(ROOT / "tools" / "check-ui-strings.py"), "--strict"]
        result = subprocess.run(command, cwd=ROOT, capture_output=True, text=True)
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)
        self.assertIn("no obvious user-visible literals", result.stdout)
        self.assertNotIn("skipped", result.stdout)


if __name__ == "__main__":
    unittest.main()
