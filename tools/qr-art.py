#!/usr/bin/env python3
"""The website's setup-guide QR code as terminal art, for docs/setup.sh and docs/setup.ps1.

The QR code itself is the vector drawable the app shows (res/drawable/qr_setup.xml, generated for
SetupGuide.SETUP_URL). This turns the same modules into rows of text: two QR rows per line, drawn
with ASCII letters so neither script needs a non-ASCII byte:

    _  both light     T  top dark     B  bottom dark     F  both dark

The scripts swap the letters for space and the half and full block characters and print them black
on white, so the code reads on a dark or a light terminal.

    python3 tools/qr-art.py            print the art
    python3 tools/qr-art.py --write    put it into docs/setup.sh and docs/setup.ps1
    python3 tools/qr-art.py --check    fail if the scripts do not hold the current art (CI), and, if
                                       OpenCV is installed, decode the art and compare the address
"""
import io
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DRAWABLE = os.path.join(ROOT, "res", "drawable", "qr_setup.xml")
SETUP_GUIDE = os.path.join(ROOT, "src", "dev", "madusha", "shangos", "SetupGuide.java")
QUIET = 2  # light modules around the code; the scripts print on white, so two is enough for a phone


def url():
    with io.open(SETUP_GUIDE, encoding="utf-8") as f:
        src = f.read()
    m = re.search(r'SETUP_URL\s*=\s*"([^"]+)"', src)
    if not m:
        sys.exit("qr-art: SETUP_URL not found in SetupGuide.java")
    return m.group(1)


def matrix():
    """The modules of the drawable: a list of rows of booleans (True = dark)."""
    with io.open(DRAWABLE, encoding="utf-8") as f:
        xml = f.read()
    size = int(re.search(r'viewportWidth="(\d+)"', xml).group(1))
    path = re.search(r'pathData="([^"]+)"', xml).group(1)
    grid = [[False] * size for _ in range(size)]
    # Every dark run is "Mx,y hW v1 h-W z".
    for x, y, w in re.findall(r"M(\d+),(\d+)h(\d+)v1h-\d+z", path):
        for i in range(int(w)):
            grid[int(y)][int(x) + i] = True
    if sum(map(sum, grid)) == 0:
        sys.exit("qr-art: no modules found in " + DRAWABLE)
    return grid


def padded(grid):
    n = len(grid) + 2 * QUIET
    out = [[False] * n for _ in range(QUIET)]
    out += [[False] * QUIET + row + [False] * QUIET for row in grid]
    out += [[False] * n for _ in range(QUIET)]
    if len(out) % 2:
        out.append([False] * n)
    return out


def art(grid=None):
    g = padded(grid or matrix())
    lines = []
    for r in range(0, len(g), 2):
        line = ""
        for top, bottom in zip(g[r], g[r + 1]):
            line += "F" if top and bottom else "T" if top else "B" if bottom else "_"
        lines.append(line)
    return lines


def decode(lines):
    """The address the art encodes, read back from a rendered picture; None without OpenCV."""
    try:
        import cv2
        import numpy as np
    except ImportError:
        return None
    scale = 8
    rows = []
    for line in lines:
        top = [c in "TF" for c in line]
        bottom = [c in "BF" for c in line]
        rows.append(top)
        rows.append(bottom)
    img = np.full((len(rows) * scale, len(rows[0]) * scale), 255, dtype=np.uint8)
    for y, row in enumerate(rows):
        for x, dark in enumerate(row):
            if dark:
                img[y * scale:(y + 1) * scale, x * scale:(x + 1) * scale] = 0
    text, _, _ = cv2.QRCodeDetector().detectAndDecode(img)
    return text


SH_RE = re.compile(r"(<<'QR'\n)(.*?)(\nQR\n)", re.S)
PS_RE = re.compile(r"(\$script:QrArt = @'\n)(.*?)(\n'@\n)", re.S)


def targets():
    return [
        (os.path.join(ROOT, "docs", "setup.sh"), SH_RE),
        (os.path.join(ROOT, "docs", "setup.ps1"), PS_RE),
    ]


def main(argv):
    lines = art()
    body = "\n".join(lines)
    if "--write" in argv:
        for path, rx in targets():
            with io.open(path, encoding="utf-8", newline="") as f:
                text = f.read()
            if not rx.search(text):
                sys.exit("qr-art: no QR block in " + path)
            text = rx.sub(lambda m: m.group(1) + body + m.group(3), text, count=1)
            with io.open(path, "w", encoding="utf-8", newline="") as f:
                f.write(text)
            print("updated", os.path.relpath(path, ROOT))
        return 0
    if "--check" in argv:
        bad = False
        for path, rx in targets():
            with io.open(path, encoding="utf-8", newline="") as f:
                m = rx.search(f.read())
            if not m or m.group(2) != body:
                print("qr-art: " + os.path.relpath(path, ROOT) + " does not hold the current QR art; run tools/qr-art.py --write")
                bad = True
        text = decode(lines)
        if text is None:
            print("qr-art: OpenCV not installed; the art was not decoded")
            if os.environ.get("QR_STRICT") == "1":
                bad = True
        elif text != url():
            print("qr-art: the art decodes to %r, not %r" % (text, url()))
            bad = True
        else:
            print("qr-art: the art decodes to " + text)
        return 1 if bad else 0
    print(body)
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
