#!/usr/bin/env python3
"""Finds obvious user-visible string literals left in screen code.

    python3 tools/check-ui-strings.py            # check A1-extracted files (A2 pending skipped)
    python3 tools/check-ui-strings.py --strict   # include A2 pending files

A1 adds the scanner with A1_EXTRACTED as the files it checks; other screen files are A2-pending and
skipped unless --strict is passed. A2 clears that allowlist and wires this check into
tools/lint.sh. Literal technical values (glyphs, mime types, permission names, format keys) are
allowed explicitly below.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "src" / "dev" / "madusha" / "shangos"

# Files extracted in 0.9.3-A1; every other screen file is due in 0.9.3-A2 and skipped unless
# --strict is passed. A2 clears this pending allowlist and wires this check into tools/lint.sh.
A1_EXTRACTED = {
    "AboutScreen.java", "PrivacyScreen.java", "SettingsRows.java", "SettingsPages.java",
    "SettingsScreen.java", "SettingsLink.java", "SettingsRow.java", "SetupPlan.java",
    "SetupGuide.java", "SetupChoices.java", "SetupLink.java", "BackupSettings.java",
    "BackupIo.java", "BackupFormat.java", "ReleaseNotes.java", "WhatsNew.java",
    "ProfileSettings.java", "ProfileGate.java", "ProfileSwitch.java", "PinPad.java",
    "PinRules.java", "PinThrottle.java", "AppChecklist.java", "LockedAppsSettings.java",
    "LookSettings.java", "HomeRowSettings.java", "WeatherSettings.java", "AppsSettings.java",
    "DisplaySettings.java", "ScreenSaverSettings.java", "WallpaperPicker.java", "NameEditor.java",
    "TextPrompt.java", "CityPicker.java", "WidgetEditor.java", "QuickPanel.java",
    "QuickActions.java", "ProfileLink.java", "ProfileButton.java", "Formats.java",
    "LocaleChoice.java", "AppLocale.java",
}

# Literal technical values that are never translated.
TECHNICAL = [
    re.compile(r"^(?:application|image|audio|text|video)/[\w.+*-]+$"),
    re.compile(r"^\*/\*$"),
    re.compile(r"^android\.permission\.[A-Z_]+$"),
    re.compile(r"^package:.*$"),
    re.compile(r"^https?://[^\s]+$"),
    re.compile(r"^(?:sans-serif|serif|monospace)(?:-[a-z]+)?$"),
    re.compile(r"^[a-z0-9_.]+$"),  # keys, tags, single technical identifiers
]

CALL_PATTERNS = [
    re.compile(r"\b(?:ui|Ui)\.(?:text|line)\(\s*(\"(?:[^\"\\]|\\.)*\")"),
    re.compile(r"\bUi\.string\(\s*[^,]+,\s*(\"(?:[^\"\\]|\\.)*\")"),
    re.compile(r"\.setText\(\s*(\"(?:[^\"\\]|\\.)*\")"),
    re.compile(r"\.setContentDescription\(\s*(\"(?:[^\"\\]|\\.)*\")"),
    re.compile(r"\.notice\(\s*(\"(?:[^\"\\]|\\.)*\")"),
    re.compile(r"\.menu\(\s*(\"(?:[^\"\\]|\\.)*\")"),
    re.compile(r"\bToast\.makeText\(\s*[^,]+,\s*(\"(?:[^\"\\]|\\.)*\")"),
    re.compile(r"\.button\(\s*[^,]+,\s*(\"(?:[^\"\\]|\\.)*\")"),
    re.compile(r"\.row\(\s*[^,]+,\s*(\"(?:[^\"\\]|\\.)*\")"),
    re.compile(r"\.row\(\s*[^,]+,\s*[^,]+,.*?,\s*(\"(?:[^\"\\]|\\.)*\")"),
]
ARRAY_RE = re.compile(r"new\s+String\s*\[\s*\]\s*\{([^}]*)\}", re.S)
LIT_RE = re.compile(r"\"((?:[^\"\\]|\\.)*)\"")


def unescape(lit):
    return bytes(lit, "utf-8").decode("unicode_escape") if "\\" in lit else lit


def is_technical(lit):
    if not re.search(r"[A-Za-z]", lit):
        return True
    return any(p.match(lit) for p in TECHNICAL)


def scan_file(path):
    text = path.read_text(encoding="utf-8")
    # Drop line comments and block comments so examples in comments are ignored.
    text = re.sub(r"/\*.*?\*/", lambda m: "\n" * m.group(0).count("\n"), text, flags=re.S)
    text = re.sub(r"//[^\n]*", "", text)
    findings = []
    for pattern in CALL_PATTERNS:
        for m in pattern.finditer(text):
            raw = m.group(1)[1:-1]
            lit = unescape(raw)
            if not is_technical(lit):
                line = text.count("\n", 0, m.start()) + 1
                findings.append((line, lit))
    for m in ARRAY_RE.finditer(text):
        body = m.group(1)
        # Only arrays that look like menu text choices, not type/mime lists.
        for lm in LIT_RE.finditer(body):
            lit = unescape(lm.group(1))
            if not is_technical(lit):
                line = text.count("\n", 0, m.start()) + 1
                findings.append((line, lit))
    return sorted(set(findings))


def main():
    strict = "--strict" in sys.argv[1:]
    problems = []
    skipped = 0
    scanned = 0
    for path in sorted(SRC.glob("*.java")):
        if not strict and path.name not in A1_EXTRACTED:
            skipped += 1
            continue
        scanned += 1
        for line, lit in scan_file(path):
            problems.append("%s:%d: user-visible literal %r" % (path.relative_to(ROOT), line, lit))
    if problems:
        print("\n".join(problems))
        return 1
    print(
        "no obvious user-visible literals in %d scanned UI files (%d A2-pending skipped)"
        % (scanned, skipped)
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
