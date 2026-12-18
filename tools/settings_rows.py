"""Reads the catalogue of Settings rows (SettingsRows.java) so the website's Settings table is made
from the same list the app draws. Not a Java parser: it understands the one shape that file uses
(see its class comment): `row(Section.X, ID, "Title", Kind.X, Rule.X, label, text);` calls, string
constants, and the Section enum. A change to that shape fails loudly here, in build-site.py and in
tools/tests/settings_rows_test.py.
"""
import pathlib
import re

JAVA = pathlib.Path(__file__).resolve().parent.parent / "src/dev/madusha/shangos/SettingsRows.java"


def _strings(text):
    """Yields the string literals of `text` as Python strings (escapes undone)."""
    for m in re.finditer(r'"((?:[^"\\]|\\.)*)"', text):
        yield re.sub(r"\\(u[0-9a-fA-F]{4}|.)", _unescape, m.group(1))


def _unescape(m):
    c = m.group(1)
    if c[0] == "u" and len(c) == 5:
        return chr(int(c[1:], 16))
    return {"n": "\n", "t": "\t"}.get(c, c)


def _split(args):
    """Splits a call's arguments at the commas outside strings and brackets."""
    out, depth, cur, in_str, i = [], 0, [], False, 0
    while i < len(args):
        c = args[i]
        if in_str:
            cur.append(c)
            if c == "\\":
                i += 1
                cur.append(args[i])
            elif c == '"':
                in_str = False
        elif c == '"':
            in_str = True
            cur.append(c)
        elif c in "([":
            depth += 1
            cur.append(c)
        elif c in ")]":
            depth -= 1
            cur.append(c)
        elif c == "," and depth == 0:
            out.append("".join(cur).strip())
            cur = []
        else:
            cur.append(c)
        i += 1
    out.append("".join(cur).strip())
    return out


def _calls(source):
    """The argument text of each `row(` call in the static block."""
    start = source.index("static {")
    pos = start
    while True:
        at = source.find("row(", pos)
        if at < 0:
            return
        i, depth, in_str = at + 4, 1, False
        while depth:
            c = source[i]
            if in_str:
                if c == "\\":
                    i += 1
                elif c == '"':
                    in_str = False
            elif c == '"':
                in_str = True
            elif c == "(":
                depth += 1
            elif c == ")":
                depth -= 1
            i += 1
        yield source[at + 4 : i - 1]
        pos = i


def load(path=JAVA):
    """Returns (sections, rows): section name -> (title, about), and the rows in order, each a dict
    with section, id, title, kind, rule, label (None or the website's name) and text (None if the
    website does not list the row)."""
    source = pathlib.Path(path).read_text(encoding="utf-8")
    consts = dict(re.findall(r'static final String ([A-Z_]+) = "([^"]*)";', source))
    sections = {}
    enum = source[source.index("enum Section {") : source.index("enum Kind {")]
    for name, args in re.findall(r"([A-Z]+)\(((?:\"(?:[^\"\\]|\\.)*\"|\s|,)+)\)[,;]", enum):
        title, about = list(_strings(args))
        sections[name] = (title, about)

    def value(arg):
        if arg == "null":
            return None
        if arg.startswith('"'):
            return "".join(_strings(arg))
        if "." in arg:
            return arg.split(".")[1]
        if arg in consts:
            return consts[arg]
        raise ValueError("SettingsRows.java: cannot read argument %r" % arg)

    rows = []
    for call in _calls(source):
        a = [value(x) for x in _split(call)]
        if len(a) != 7:
            raise ValueError("SettingsRows.java: row() takes 7 arguments, got %d: %r" % (len(a), a[:3]))
        rows.append(dict(zip(["section", "id", "title", "kind", "rule", "label", "text"], a)))
    if not rows or any(r["section"] not in sections for r in rows):
        raise ValueError("SettingsRows.java: no rows, or a row in an unknown section")
    return sections, rows


def site_label(row, sections):
    """The name the website gives a row: the catalogue's label, else "Section: Title"."""
    return row["label"] or "%s: %s" % (sections[row["section"]][0], row["title"])


def site_rows(path=JAVA):
    """[[name, text], ...] for the rows the website lists, in the order of Settings."""
    sections, rows = load(path)
    return [[site_label(r, sections), r["text"]] for r in rows if r["text"]]
