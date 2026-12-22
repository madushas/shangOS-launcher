"""Reads the catalogue of Settings rows (SettingsRows.java) and its English text
(res/values/strings.xml) so the website's Settings table is made from the same catalogue the app
draws. Not a Java parser: it understands the one shape SettingsRows.java uses (see its class
comment): `row(Section.X, ID, "resource_name", Kind.X, Rule.X, label_name_or_null,
text_name_or_null);` calls, string constants, and the Section enum whose two arguments are resource
names. A missing resource name, an unknown argument or a shape change fails loudly here, in
build-site.py and in tools/tests/settings_rows_test.py.
"""
import pathlib
import re
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parent.parent
JAVA = ROOT / "src/dev/madusha/shangos/SettingsRows.java"
VALUES = ROOT / "res/values/strings.xml"
# Rows the website deliberately does not list (their explanation lives on the page already, or they
# are device-specific). A new row without site text must be added here on purpose, never silently.
NOT_ON_SITE = {"preview-size", "motion", "living", "sound", "home-screen", "screensaver", "device"}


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


_AAPT_ESCAPE = re.compile(r"\\(u[0-9a-fA-F]{4}|.)")


def _android_text(raw):
    """Undoes the aapt escapes used in string resources (\\', \\", \\n, \\uXXXX)."""

    def repl(m):
        c = m.group(1)
        if c[0] == "u" and len(c) == 5:
            return chr(int(c[1:], 16))
        return {"n": "\n", "t": "\t"}.get(c, c)

    return _AAPT_ESCAPE.sub(repl, raw)


def read_strings(path=VALUES):
    """The resource name -> English text map from res/values/strings.xml."""
    root = ET.parse(path).getroot()
    out, seen = {}, set()
    for child in root:
        if child.tag != "string":
            continue
        name = child.attrib.get("name", "")
        if name in seen:
            raise ValueError("%s: duplicate string resource %s" % (path, name))
        seen.add(name)
        out[name] = _android_text("".join(child.itertext()))
    return out


def load(path=JAVA, values=VALUES):
    """Returns (sections, rows): section name -> (title, about), and the rows in order, each a dict
    with section, id, title, kind, rule, label (None or the website's name) and text (None if the
    website does not list the row). English text is resolved from res/values/strings.xml; every
    title/label/text argument must be a resource name that exists there."""
    source = pathlib.Path(path).read_text(encoding="utf-8")
    strings = read_strings(values)
    consts = dict(re.findall(r'static final String ([A-Z_]+) = "([^"]*)";', source))

    def resource(arg, where):
        if not arg.startswith('"'):
            raise ValueError("SettingsRows.java: %s must be a string resource name, got %r" % (where, arg))
        name = "".join(_strings(arg))
        if not re.match(r"^[a-z][a-z0-9_]*$", name):
            raise ValueError("SettingsRows.java: %s is not a resource name: %r" % (where, name))
        if name not in strings:
            raise ValueError("SettingsRows.java: %s names missing string resource %r" % (where, name))
        return name, strings[name]

    sections = {}
    enum = source[source.index("enum Section {") : source.index("enum Kind {")]
    for name, args in re.findall(r"([A-Z]+)\(((?:\"(?:[^\"\\]|\\.)*\"|\s|,)+)\)[,;]", enum):
        raw = list(_strings(args))
        if len(raw) != 2:
            raise ValueError("SettingsRows.java: Section.%s takes 2 resource names" % name)
        title = resource('"%s"' % raw[0], "Section.%s title" % name)[1]
        about = resource('"%s"' % raw[1], "Section.%s about" % name)[1]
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
        raw = _split(call)
        if len(raw) != 7:
            raise ValueError("SettingsRows.java: row() takes 7 arguments, got %d: %r" % (len(raw), raw[:3]))
        a = [value(x) for x in raw]
        title = resource(raw[2], "row %s title" % a[1])[1]
        label = None
        if raw[5] != "null":
            label = resource(raw[5], "row %s site label" % a[1])[1]
        text = None
        if raw[6] != "null":
            text = resource(raw[6], "row %s site text" % a[1])[1]
        rows.append(
            dict(
                section=a[0],
                id=a[1],
                title=title,
                kind=a[3],
                rule=a[4],
                label=label,
                text=text,
            )
        )
    if not rows or any(r["section"] not in sections for r in rows):
        raise ValueError("SettingsRows.java: no rows, or a row in an unknown section")
    unlisted = [r["id"] for r in rows if r["text"] is None and r["id"] not in NOT_ON_SITE]
    if unlisted:
        raise ValueError("SettingsRows.java: rows without website text, not in NOT_ON_SITE: %s" % unlisted)
    return sections, rows


def site_label(row, sections):
    """The name the website gives a row: the catalogue's label, else "Section: Title"."""
    return row["label"] or "%s: %s" % (sections[row["section"]][0], row["title"])


def site_rows(path=JAVA, values=VALUES):
    """[[name, text], ...] for the rows the website lists, in the order of Settings."""
    sections, rows = load(path, values)
    return [[site_label(r, sections), r["text"]] for r in rows if r["text"]]
