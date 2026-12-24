#!/usr/bin/env python3
"""Generates the bundled Noto Sans Sinhala and Tamil subsets (OFL-1.1).

    python3 artwork/noto_script_fonts.py [--check] [--shape-check]

Writes res/font/noto_sinhala_{regular,medium,semibold}.ttf and
res/font/noto_tamil_{regular,medium,semibold}.ttf: static instances at wght
400/500/600 (wdth 100) of the upstream variable fonts, subset to the script
block plus ASCII, Latin-1, Latin Extended-A, general punctuation, the euro and
rupee signs and the dotted circle. Every OpenType layout feature and script of
the source is kept; glyphs the source does not contain (for example arrows and
check marks in either font, or the rupee sign in Sinhala) cannot be added by
subsetting and fall back to the system fonts at render time.

Sources (google/fonts, OFL-1.1; downloaded to the cache, never committed):
  NotoSansSinhala[wdth,wght].ttf  version 2.006
    https://github.com/google/fonts/raw/main/ofl/notosanssinhala/NotoSansSinhala%5Bwdth,wght%5D.ttf
    sha256 9bd93e407a278075be403324063bc94a7e306c44de4df81214e932330c22eecf
  NotoSansTamil[wdth,wght].ttf  version 2.004
    https://github.com/google/fonts/raw/main/ofl/notosanstamil/NotoSansTamil%5Bwdth,wght%5D.ttf
    sha256 aa3a9b321f4b0bb2c40203ffbde9af89713227866e0e13f76e5b9eeea727cf88

The cache is /tmp/opencode/fonts unless SHANGOS_FONT_CACHE names another
directory; put the two files there (or download them from the URLs above).
--check regenerates in memory and fails if a committed file differs.
--shape-check additionally compares HarfBuzz shaping (clusters, advances and
offsets) of every character, dotted-circle + character and character pair of
each script against the source; it needs the optional uharfbuzz package
(pip install uharfbuzz) and is skipped with a message when it is missing.

Everything is deterministic: fixed source files, fixed ranges, fixed weights.
Needs fontTools (with its subset and varLib modules). The committed files are
canonical for fontTools 4.69.1; another version may write different bytes and
--check will say so.
"""

import hashlib
import io
import os
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "res", "font")
CACHE = os.environ.get("SHANGOS_FONT_CACHE", "/tmp/opencode/fonts")

SOURCES = {
    "sinhala": {
        "file": "NotoSansSinhala-var.ttf",
        "url": "https://github.com/google/fonts/raw/main/ofl/notosanssinhala/NotoSansSinhala%5Bwdth,wght%5D.ttf",
        "sha256": "9bd93e407a278075be403324063bc94a7e306c44de4df81214e932330c22eecf",
        "block": (0x0D80, 0x0DFF),
        "version": "2.006",
    },
    "tamil": {
        "file": "NotoSansTamil-var.ttf",
        "url": "https://github.com/google/fonts/raw/main/ofl/notosanstamil/NotoSansTamil%5Bwdth,wght%5D.ttf",
        "sha256": "aa3a9b321f4b0bb2c40203ffbde9af89713227866e0e13f76e5b9eeea727cf88",
        "block": (0x0B80, 0x0BFF),
        "version": "2.004",
    },
}

WEIGHTS = [("regular", 400), ("medium", 500), ("semibold", 600)]

# ASCII, Latin-1, Latin Extended-A, general punctuation, euro, rupee, dotted circle.
RANGES = [
    (0x20, 0x7E),
    (0xA0, 0x17F),
    (0x2000, 0x206F),
    (0x20AC, 0x20AC),
    (0x20B9, 0x20B9),
    (0x25CC, 0x25CC),
]


def unicodes(block):
    found = set()
    for low, high in RANGES + [block]:
        found.update(range(low, high + 1))
    return found


def source_path(key):
    return os.path.join(CACHE, SOURCES[key]["file"])


def read_source(key):
    """The checked source bytes; stops with download instructions when missing or wrong."""
    info = SOURCES[key]
    path = source_path(key)
    if not os.path.exists(path):
        raise SystemExit(
            "missing %s: download it from %s into %s (or set SHANGOS_FONT_CACHE)"
            % (info["file"], info["url"], CACHE)
        )
    data = open(path, "rb").read()
    digest = hashlib.sha256(data).hexdigest()
    if digest != info["sha256"]:
        raise SystemExit(
            "%s has sha256 %s, expected %s (version %s from %s)"
            % (info["file"], digest, info["sha256"], info["version"], info["url"])
        )
    return path


def generate(key, weight):
    """One subset font as bytes: instance the variable font, then subset it."""
    source = TTFont(read_source(key))
    modified = source["head"].modified
    instance = instantiateVariableFont(source, {"wght": weight, "wdth": 100}, updateFontNames=True)
    # Instancing touches the timestamp; keep the source value so the bytes are reproducible.
    instance["head"].modified = modified
    temp = os.path.join(CACHE, ".noto-instance.ttf")
    instance.save(temp)
    options = subset.Options()
    # Keep every name, every layout feature and script, and the script's own glyphs.
    options.name_IDs = ["*"]
    options.name_legacy = True
    options.name_languages = ["*"]
    options.layout_features = ["*"]
    options.layout_scripts = ["*"]
    options.notdef_outline = True
    options.recommended_glyphs = True
    # The HarfBuzz OT-table repacker (used automatically when uharfbuzz is importable)
    # writes different bytes; force one serializer so the output does not depend on
    # what happens to be installed.
    options.harfbuzz_repacker = False
    font = subset.load_font(temp, options)
    subsetter = subset.Subsetter(options=options)
    subsetter.populate(unicodes=unicodes(SOURCES[key]["block"]))
    subsetter.subset(font)
    os.remove(temp)
    # Subsetting also touches the timestamp; pin it again so the bytes are reproducible.
    font["head"].modified = modified
    buffer = io.BytesIO()
    subset.save_font(font, buffer, options)
    return buffer.getvalue()


def shape_metrics(path, text, weight):
    """HarfBuzz clusters, advances and offsets, for --shape-check."""
    import uharfbuzz as hb

    face = hb.Face(hb.Blob.from_file_path(path))
    font = hb.Font(face)
    if weight != 400:
        font.set_variations({"wght": weight, "wdth": 100})
    buffer = hb.Buffer()
    buffer.add_str(text)
    buffer.guess_segment_properties()
    hb.shape(font, buffer)
    clusters = [info.cluster for info in buffer.glyph_infos]
    positions = [
        (pos.x_advance, pos.y_advance, pos.x_offset, pos.y_offset)
        for pos in buffer.glyph_positions
    ]
    return clusters, positions


def shape_check():
    """Compare HarfBuzz metrics of the subset with the source for the whole script block."""
    try:
        import uharfbuzz  # noqa: F401
    except ImportError:
        print("shape check skipped: uharfbuzz is not installed (pip install uharfbuzz)")
        return True
    ok = True
    for key in SOURCES:
        source = TTFont(read_source(key))
        block = range(SOURCES[key]["block"][0], SOURCES[key]["block"][1] + 1)
        chars = [c for c in block if c in source.getBestCmap()]
        texts = []
        for first in chars:
            texts.append(chr(first))
            texts.append("\u25CC" + chr(first))
            for second in chars:
                texts.append(chr(first) + chr(second))
        for name, weight in WEIGHTS:
            instance = instantiateVariableFont(
                TTFont(read_source(key)), {"wght": weight, "wdth": 100}, updateFontNames=True
            )
            temp = os.path.join(CACHE, ".noto-shape-%s.ttf" % key)
            instance.save(temp)
            path = os.path.join(OUT, "noto_%s_%s.ttf" % (key, name))
            bad = 0
            for text in texts:
                if shape_metrics(temp, text, weight) != shape_metrics(path, text, 400):
                    bad += 1
                    if bad <= 3:
                        print("shape differs: %s %s %r" % (key, name, text))
            os.remove(temp)
            print("shape %s %s: %d texts, %d differ" % (key, name, len(texts), bad))
            ok = ok and bad == 0
    return ok


def main(argv):
    check = "--check" in argv
    want_shape = "--shape-check" in argv
    drift = False
    for key in SOURCES:
        for name, weight in WEIGHTS:
            path = os.path.join(OUT, "noto_%s_%s.ttf" % (key, name))
            data = generate(key, weight)
            if check:
                current = open(path, "rb").read() if os.path.exists(path) else b""
                if current != data:
                    print("drift: %s (run the script without --check)" % os.path.relpath(path, ROOT))
                    drift = True
            else:
                with open(path, "wb") as out:
                    out.write(data)
                print("wrote %s (%d bytes)" % (os.path.relpath(path, ROOT), len(data)))
    if check and not drift:
        print("script fonts are up to date")
    shaped = shape_check() if want_shape else True
    return 1 if drift or not shaped else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
