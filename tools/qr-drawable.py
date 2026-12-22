#!/usr/bin/env python3
"""The QR codes the app shows, as vector drawables, made from the addresses in SetupGuide.java.

    HOME_URL   res/drawable/qr_home.xml    the "make shangOS your default Home" page (first-run guide)
    SETUP_URL  res/drawable/qr_setup.xml   the website's setup guide (the install scripts' QR art)

    python3 tools/qr-drawable.py           check: each drawable is a square code and, if OpenCV is
                                           installed, reads back as its address
    python3 tools/qr-drawable.py --write   (re)make qr_home.xml; needs `pip install segno`

qr_setup.xml is only checked here: tools/qr-art.py draws the scripts' art from it, so it is left as
it is. The code is version-by-length, error correction M, with no quiet zone of its own (the guide
draws it on a white card).
"""
import io
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
GUIDE = os.path.join(ROOT, "src", "dev", "madusha", "shangos", "SetupGuide.java")
DRAWABLES = [("HOME_URL", "qr_home", True), ("SETUP_URL", "qr_setup", False)]


def url(name):
    with io.open(GUIDE, encoding="utf-8") as f:
        src = f.read()
    m = re.search(name + r'\s*=\s*"([^"]+)"', src)
    if not m:
        sys.exit("qr-drawable: %s not found in SetupGuide.java" % name)
    return m.group(1)


def path_of(stem):
    return os.path.join(ROOT, "res", "drawable", stem + ".xml")


def read(stem):
    with io.open(path_of(stem), encoding="utf-8") as f:
        xml = f.read()
    size = int(re.search(r'viewportWidth="(\d+)"', xml).group(1))
    grid = [[False] * size for _ in range(size)]
    for x, y, w in re.findall(r"M(\d+),(\d+)h(\d+)v1h-\d+z", re.search(r'pathData="([^"]+)"', xml).group(1)):
        for i in range(int(w)):
            grid[int(y)][int(x) + i] = True
    return grid


def decode(grid, quiet=4, scale=8):
    try:
        import cv2
        import numpy as np
    except ImportError:
        return None
    n = len(grid) + 2 * quiet
    img = np.full((n * scale, n * scale), 255, dtype=np.uint8)
    for y, row in enumerate(grid):
        for x, dark in enumerate(row):
            if dark:
                img[(y + quiet) * scale:(y + quiet + 1) * scale, (x + quiet) * scale:(x + quiet + 1) * scale] = 0
    text, _, _ = cv2.QRCodeDetector().detectAndDecode(img)
    return text or ""


def make(text):
    import segno

    code = segno.make(text, error="m", micro=False, boost_error=False)
    return [[bool(c) for c in row] for row in code.matrix]


def write(stem, text, grid):
    size = len(grid)
    runs = []
    for y, row in enumerate(grid):
        x = 0
        while x < size:
            if row[x]:
                w = 1
                while x + w < size and row[x + w]:
                    w += 1
                runs.append("M%d,%dh%dv1h-%dz" % (x, y, w, w))
                x += w
            else:
                x += 1
    xml = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<!-- Generated file (do not edit by hand) by tools/qr-drawable.py for %s (version %d, error correction M). Do not edit. -->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="%ddp" android:height="%ddp" android:viewportWidth="%d" android:viewportHeight="%d">\n'
        '    <path android:fillColor="#000000" android:pathData="%s"/>\n'
        "</vector>\n"
    ) % (text, (size - 17) // 4, size, size, size, size, "".join(runs))
    with io.open(path_of(stem), "w", encoding="utf-8", newline="\n") as f:
        f.write(xml)


def main():
    writing = "--write" in sys.argv
    bad = 0
    for name, stem, owned in DRAWABLES:
        text = url(name)
        if writing and owned:
            write(stem, text, make(text))
            print("wrote res/drawable/%s.xml for %s" % (stem, text))
        grid = read(stem)
        if len(grid) != len(grid[0]):
            print("%s: not square" % stem)
            bad += 1
        got = decode(grid)
        if got is None:
            print("%s: OpenCV is not installed, so the code was not read back" % stem)
            if os.environ.get("QR_STRICT") == "1":
                bad += 1
        elif got != text:
            print("%s: reads back as %r, expected %r" % (stem, got, text))
            bad += 1
        else:
            print("%s: reads back as %s" % (stem, got))
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
