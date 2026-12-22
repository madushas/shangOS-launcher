#!/usr/bin/env python3
"""Finds obvious user-visible string literals left in screen code.

    python3 tools/check-ui-strings.py
    python3 tools/check-ui-strings.py --strict   # accepted for scripts; both scan every source file

Every Java file under src/dev/madusha/shangos is scanned (no pending-file skip list). Literal
technical values are allowed explicitly below and only for narrow, documented reasons: font
families, MIME types, permissions, package: URIs, http(s) URLs, internal hero-card keys
("music:...", "tile:...") and stable resource-name identifiers already defined in
res/values/strings.xml, accepted ONLY when passed to Ui/Words stringName/pluralName. Resource-name
literals in any other call (setText, Toast, ui.string, Ui.string, ui.stringName text, arrays) are
rejected as copy. Single lowercase words such as "off" or "save" are deliberately NOT allowed.
The check runs from tools/lint.sh and tools/tests/check_ui_strings_test.py guards the allowlist.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "src" / "dev" / "madusha" / "shangos"
VALUES = ROOT / "res" / "values" / "strings.xml"

# Stable string/plural resource names used by pure logic through Ui/Words stringName/pluralName.
# Accepted only in RESOURCE_CALL_PATTERNS below; everywhere else they are treated as ordinary
# literals and must pass the technical rules (normally failing as user-visible copy).
RESOURCE_NAMES = set()
if VALUES.exists():
    RESOURCE_NAMES = set(re.findall(r'<(?:string|plurals)\s+name="([a-z0-9_]+)"', VALUES.read_text(encoding="utf-8")))

# Literal technical values that are never translated. Single lowercase words like "off" or
# "save" are deliberately NOT allowed: those are user-visible words that must be resources.
TECHNICAL = [
    re.compile(r"^(?:application|image|audio|text|video)/[\w.+*-]+$"),
    re.compile(r"^\*/\*$"),
    re.compile(r"^android\.permission\.[A-Z_]+$"),
    re.compile(r"^package:.*$"),
    re.compile(r"^https?://[^\s]+$"),
    re.compile(r"^(?:sans-serif|serif|monospace)(?:-[a-z]+)?$"),
    # Internal keys for hero cards and tiles (never displayed; the visible title/detail are resources).
    re.compile(r"^(?:music|tile):[a-z0-9_:.-]*$"),
]
TECHNICAL_TOKENS = {
    "sans-serif",
    "sans-serif-medium",
    "sans-serif-light",
    "sans-serif-semibold",
    "serif",
    "monospace",
}

STR = r'"(?:[^"\\]|\\.)*"'
# Calls whose literal argument is a stable resource name, not displayed copy.
RESOURCE_CALL_PATTERNS = [
    re.compile(r"\bUi\.(?:stringName|pluralName)\(\s*[^,]+,\s*(" + STR + ")"),
    re.compile(r"\bui\.(?:stringName|pluralName)\(\s*(" + STR + ")"),
    re.compile(r"\bwords\.(?:stringName|pluralName)\(\s*(" + STR + ")"),
]
# Calls whose literal argument is displayed copy or must otherwise be a technical value.
CALL_PATTERNS = [
    re.compile(r"\b(?:ui|Ui)\.(?:text|line)\(\s*(" + STR + ")"),
    re.compile(r"\bUi\.(?:string|plural)\(\s*[^,]+,\s*(" + STR + ")"),
    re.compile(r"\bui\.(?:string|plural)\(\s*(" + STR + ")"),
    re.compile(r"\.setText\(\s*(" + STR + ")"),
    re.compile(r"\.setContentDescription\(\s*(" + STR + ")"),
    re.compile(r"\.notice\(\s*(" + STR + ")"),
    re.compile(r"\.notice\(\s*[^,]+,\s*(" + STR + ")"),
    re.compile(r"\.menu\(\s*(" + STR + ")"),
    re.compile(r"\bToast\.makeText\(\s*[^,]+,\s*(" + STR + ")"),
    re.compile(r"\.button\(\s*[^,]+,\s*(" + STR + ")"),
    re.compile(r"\.row\(\s*[^,]+,\s*(" + STR + ")"),
    re.compile(r"\.row\(\s*[^,]+,\s*[^,]+,.*?,\s*(" + STR + ")"),
]
ARRAY_RE = re.compile(r"new\s+String\s*\[\s*\]\s*\{([^}]*)\}", re.S)
LIT_RE = re.compile(r'"((?:[^"\\]|\\.)*)"')


def strip_comments(text):
    """Removes // and /* */ comments while leaving string and char literals intact, so comments
    are not scanned and a URL like "https://..." does not truncate the rest of its line."""
    out = []
    i, n = 0, len(text)
    state = "code"
    while i < n:
        c = text[i]
        if state == "line":
            if c == "\n":
                out.append(c)
                state = "code"
            i += 1
        elif state == "block":
            if c == "*" and i + 1 < n and text[i + 1] == "/":
                state = "code"
                i += 2
            else:
                if c == "\n":
                    out.append(c)
                i += 1
        elif state == "string":
            out.append(c)
            if c == "\\" and i + 1 < n:
                out.append(text[i + 1])
                i += 2
                continue
            if c == '"':
                state = "code"
            i += 1
        elif state == "char":
            out.append(c)
            if c == "\\" and i + 1 < n:
                out.append(text[i + 1])
                i += 2
                continue
            if c == "'":
                state = "code"
            i += 1
        else:
            if c == '"':
                state = "string"
                out.append(c)
                i += 1
            elif c == "'":
                state = "char"
                out.append(c)
                i += 1
            elif c == "/" and i + 1 < n and text[i + 1] == "/":
                state = "line"
                i += 2
            elif c == "/" and i + 1 < n and text[i + 1] == "*":
                state = "block"
                i += 2
            else:
                out.append(c)
                i += 1
    return "".join(out)


def unescape(lit):
    """Undoes Java string escapes without touching the literal's own UTF-8 characters.

    bytes(...).decode("unicode_escape") would reinterpret non-ASCII text as Latin-1 (mojibake),
    so only the backslash escapes are decoded here.
    """
    if "\\" not in lit:
        return lit

    def repl(m):
        c = m.group(1)
        if c[0] == "u" and len(c) == 5:
            return chr(int(c[1:], 16))
        return {"n": "\n", "t": "\t", "r": "\r", "b": "\b", "f": "\f"}.get(c, c)

    return re.sub(r"\\(u[0-9a-fA-F]{4}|.)", repl, lit)


def is_technical(lit):
    if not re.search(r"[A-Za-z]", lit):
        return True
    if lit in TECHNICAL_TOKENS:
        return True
    return any(p.match(lit) for p in TECHNICAL)


def blank_literal_argument(match):
    """Replaces the matched literal argument with an empty string literal (same length/context)."""
    whole = match.group(0)
    start = match.start(1) - match.start(0)
    end = match.end(1) - match.start(0)
    return whole[:start] + '""' + whole[end:]


def scan_file(path):
    text = strip_comments(path.read_text(encoding="utf-8"))
    findings = []
    for pattern in RESOURCE_CALL_PATTERNS:
        for m in pattern.finditer(text):
            raw = m.group(1)[1:-1]
            lit = unescape(raw)
            if lit not in RESOURCE_NAMES and not is_technical(lit):
                line = text.count("\n", 0, m.start()) + 1
                findings.append((line, lit))
    for pattern in CALL_PATTERNS:
        for m in pattern.finditer(text):
            raw = m.group(1)[1:-1]
            lit = unescape(raw)
            if not is_technical(lit):
                line = text.count("\n", 0, m.start()) + 1
                findings.append((line, lit))
    for m in ARRAY_RE.finditer(text):
        body = m.group(1)
        # Ignore literals that are arguments of nested calls already checked by the call patterns
        # (for example words.stringName("common_done") inside a String[] element expression).
        for pattern in RESOURCE_CALL_PATTERNS + CALL_PATTERNS:
            body = pattern.sub(blank_literal_argument, body)
        # Only arrays that look like menu text choices, not type/mime lists.
        for lm in LIT_RE.finditer(body):
            lit = unescape(lm.group(1))
            if not is_technical(lit):
                line = text.count("\n", 0, m.start()) + 1
                findings.append((line, lit))
    return sorted(set(findings))


def main():
    # --strict is accepted for existing scripts; there is no pending-file skip list any more.
    args = [a for a in sys.argv[1:] if a != "--strict"]
    if args:
        print("usage: tools/check-ui-strings.py [--strict]", file=sys.stderr)
        return 2
    problems = []
    scanned = 0
    for path in sorted(SRC.glob("*.java")):
        scanned += 1
        for line, lit in scan_file(path):
            problems.append("%s:%d: user-visible literal %r" % (path.relative_to(ROOT), line, lit))
    if problems:
        print("\n".join(problems))
        return 1
    print("no obvious user-visible literals in %d scanned UI files" % scanned)
    return 0


if __name__ == "__main__":
    sys.exit(main())
