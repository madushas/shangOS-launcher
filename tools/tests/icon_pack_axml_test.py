#!/usr/bin/env python3
"""Run: python3 tools/tests/icon_pack_axml_test.py

An icon pack's res/xml/appfilter.xml is compiled by aapt2 into binary AXML, not text. This
compiles a tiny fixture and checks the bytes really are AXML (and contain the drawable string),
so the loader must read it with XmlPullParser; the text parser is for res/raw and assets only.
Skipped when aapt2 or android.jar is not available.
"""
import glob
import os
import shutil
import subprocess
import tempfile
import unittest
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent


def _aapt2():
    found = shutil.which("aapt2")
    if found:
        return found
    roots = [
        os.environ.get("ANDROID_SDK_ROOT", ""),
        os.environ.get("ANDROID_HOME", ""),
        str(Path.home() / "Android/Sdk"),
        str(Path.home() / "tools/android-sdk"),
    ]
    for root in roots:
        if root:
            found = sorted(glob.glob(os.path.join(root, "build-tools", "*", "aapt2")))
            if found:
                return found[-1]
    return None


def _android_jar():
    given = os.environ.get("ANDROID_JAR")
    if given and Path(given).is_file():
        return given
    root = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
    roots = [root] if root else []
    roots += [str(Path.home() / "Android/Sdk"), str(Path.home() / "tools/android-sdk")]
    for base in roots:
        found = sorted(glob.glob(os.path.join(base, "platforms", "*", "android.jar")))
        if found:
            return found[-1]
    return None


class IconPackAxmlTest(unittest.TestCase):
    def test_aapt2_compiles_appfilter_to_binary_axml(self):
        aapt2, android_jar = _aapt2(), _android_jar()
        if not aapt2 or not android_jar:
            self.skipTest("aapt2 or android.jar not installed")
        with tempfile.TemporaryDirectory() as tmp:
            work = Path(tmp)
            xml = work / "res/xml/appfilter.xml"
            xml.parent.mkdir(parents=True)
            xml.write_text(
                '<resources><item package="com.example.app" drawable="ic_test"/></resources>',
                encoding="utf-8",
            )
            manifest = work / "AndroidManifest.xml"
            manifest.write_text(
                '<manifest xmlns:android="http://schemas.android.com/apk/res/android"'
                ' package="dev.test.pack"/>',
                encoding="utf-8",
            )
            compiled = work / "compiled.zip"
            apk = work / "out.apk"
            subprocess.run(
                [aapt2, "compile", "--dir", str(work / "res"), "-o", str(compiled)],
                check=True,
                capture_output=True,
            )
            subprocess.run(
                [
                    aapt2,
                    "link",
                    "-o",
                    str(apk),
                    "-I",
                    android_jar,
                    "--manifest",
                    str(manifest),
                    str(compiled),
                ],
                check=True,
                capture_output=True,
            )
            with zipfile.ZipFile(apk) as archive:
                data = archive.read("res/xml/appfilter.xml")
        # ResChunk_header: RES_XML_TYPE (0x0003), header size 8.
        self.assertEqual(data[:4], b"\x03\x00\x08\x00")
        self.assertNotIn(b"<resources", data)  # binary AXML, not text
        self.assertIn(b"ic_test", data)  # the string pool keeps the drawable name


if __name__ == "__main__":
    unittest.main()
