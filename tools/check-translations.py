#!/usr/bin/env python3
"""Checks every translation against the English source (res/values/strings.xml).

    python3 tools/check-translations.py            check all res/values-*/strings.xml
    python3 tools/check-translations.py --allow-untranslated   only report untranslated strings

For each locale it reports:
- a key that is missing from the locale, or that the English source does not have;
- a different set of printf placeholders (%1$s, %s, %d, ...; %% is a literal percent); positional
  placeholders may be reordered, as the source strings.xml comment permits;
- a different set of plural quantities (one/other/...);
- a different number of items in a string-array;
- a whole English sentence left untranslated. Short labels, cognates, brand/product/author names
  and technical tokens may legitimately match English (see is_translatable); the native-speaker
  review of every catalog is tracked separately in docs/dev/TRANSLATIONS.md.

Exit status 1 when anything is reported (so it can gate CI); it is wired into tools/lint.sh. Adding
a language only needs a res/values-<code>/ folder: there is nothing to register here.
"""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BASE = os.path.join(ROOT, "res", "values", "strings.xml")

# Words that are the same in every language (brand and product names), so an identical translation
# is expected. Matched case-sensitively against the whole string or as a word inside it.
BRANDS = [
    "shangOS", "Pexels", "Open-Meteo", "GitHub", "GeoNames", "IANA", "Inter", "Noto Sans Sinhala",
    "Noto Sans Tamil", "Atkinson Hyperlegible Next", "Roboto", "Android TV", "Google TV", "Google",
    "Android", "HDMI", "Wi-Fi",
    "Ethernet", "Plex", "Spotify", "YouTube", "Jellyfin", "Netflix", "Disney+", "Prime Video", "CEC",
    "HDR", "OLED", "SHA-256", "PBKDF2", "OFL-1.1",
]

# Folder names that look like a translation but never match at runtime. Android canonicalizes
# Indonesian to the legacy code "in" before resource lookup, so values-id / values-b+id compile
# but are never selected (values-in is the working folder; see docs/dev/TRANSLATIONS.md).
FOLDER_HINTS = {
    "values-id": "Indonesian must be values-in (Android canonicalizes id to the legacy code in)",
    "values-b+id": "Indonesian must be values-in (Android canonicalizes id to the legacy code in)",
}


def folder_problem(folder):
    """A hint for a locale folder that will not resolve at runtime, or None."""
    return FOLDER_HINTS.get(folder)
PLACEHOLDER = re.compile(r"%(?:\d+\$)?[sdfx]|%%")


def load(path):
    """{name: element} for strings, plurals and string-arrays in one XML file."""
    items = {}
    for element in ET.parse(path).getroot():
        name = element.get("name")
        if name:
            items[name] = element
    return items


def text_of(element):
    return "".join(element.itertext())


def problems(name, english, other):
    """The differences between one English element and its translation."""
    out = []
    if english.tag != other.tag:
        return [f"{name}: is <{other.tag}>, the source is <{english.tag}>"]
    if english.tag == "plurals":
        quantities = {item.get("quantity") for item in english}
        translated = {item.get("quantity") for item in other}
        if quantities != translated:
            out.append(f"{name}: plural quantities {sorted(translated)} differ from {sorted(quantities)}")
        for item in english:
            match = other.find("item[@quantity='%s']" % item.get("quantity"))
            if match is not None:
                out += placeholders(name + "[" + item.get("quantity") + "]", text_of(item), text_of(match))
    elif english.tag == "string-array":
        if len(english) != len(other):
            out.append(f"{name}: {len(other)} items, the source has {len(english)}")
        for index, (a, b) in enumerate(zip(english, other)):
            out += placeholders(f"{name}[{index}]", text_of(a), text_of(b))
    else:
        out += placeholders(name, text_of(english), text_of(other))
    return out


POSITIONAL = re.compile(r"%\d+\$[sdfx]")
NON_POSITIONAL = re.compile(r"(?<!\d)%%|(?<![\d$])%[sdfx]")


def placeholders(name, english, other):
    # Explicit positional specifiers (%1$s, %2$d, ...) may be reordered by a translation, as
    # res/values/strings.xml documents; the same specifiers must still be present. Unnumbered
    # specifiers (%s, %d, %%) are matched in order because their binding order is positional.
    a_pos, b_pos = sorted(POSITIONAL.findall(english)), sorted(POSITIONAL.findall(other))
    a_plain, b_plain = NON_POSITIONAL.findall(english), NON_POSITIONAL.findall(other)
    if a_pos != b_pos or a_plain != b_plain:
        return [f"{name}: placeholders {PLACEHOLDER.findall(other)} differ from {PLACEHOLDER.findall(english)}"]
    return []


def is_translatable(text, name=""):
    """True only for a whole translatable sentence that was left verbatim in English.

    Short labels, cognates, brand/product/author/credit names and technical tokens often match
    the English source in a good translation; they are left to native-speaker review rather than
    flagged as untranslated. A sentence of four or more words with more than twelve Latin letters
    outside known brand names is a real sign of a catalog shipped half-English.
    """
    if name.startswith(("credit_", "device_", "promo_")):
        return False
    stripped = PLACEHOLDER.sub(" ", text)
    stripped = re.sub(r"[^A-Za-z\s]", " ", stripped)
    for brand in sorted(BRANDS, key=len, reverse=True):
        stripped = stripped.replace(brand, " ")
    words = [w for w in stripped.split() if w]
    letters = len(re.findall(r"[A-Za-z]", stripped))
    return len(words) >= 4 and letters > 12


def check(base, other, file):
    """Every problem for one locale catalog (base and other are {name: element})."""
    out = []
    for name in sorted(set(base) - set(other)):
        out.append(f"{file}: {name} is missing")
    for name in sorted(set(other) - set(base)):
        out.append(f"{file}: {name} is not in the English source")
    for name in sorted(set(base) & set(other)):
        out += [f"{file}: {line}" for line in problems(name, base[name], other[name])]
        if base[name].tag == "string" and other[name].tag == "string":
            english, translated = text_of(base[name]), text_of(other[name])
            if english == translated and is_translatable(english, name):
                out.append(f"{file}: {name} is still English: {english!r}")
    return out


def main(argv):
    only_untranslated = "--allow-untranslated" in argv
    base = load(BASE)
    found = []
    locales = sorted(glob.glob(os.path.join(ROOT, "res", "values-*", "strings.xml")))
    for path in locales:
        rel = os.path.relpath(path, ROOT)
        hint = folder_problem(os.path.basename(os.path.dirname(path)))
        if hint:
            found.append(f"{rel}: {hint}")
        for line in check(base, load(path), rel):
            if only_untranslated and "is still English" not in line and "is missing" not in line:
                continue
            found.append(line)
    for line in found:
        print(line)
    print(f"check-translations: {len(locales)} locale(s), {len(found)} problem(s)")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
