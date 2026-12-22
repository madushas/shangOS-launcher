#!/usr/bin/env python3
"""Generates the calm wallpaper family (original shangOS art, MIT).

    python3 artwork/calm_wallpapers.py [--check]

Writes res/drawable-nodpi/wp_calm_<name>.jpg at 1920x1080 and the matching
res/drawable-nodpi/thumb_<index>.jpg at 320x180. The four looks sit at indices 11-14
of Wallpaper.LOOKS (before "Your photo"), so their thumbnails are thumb_11..thumb_14.

Everything is deterministic: fixed grids, fixed maths and one seeded generator for the
grain, so a rerun reproduces the committed files. --check compares the written bytes with
what is committed and fails on drift. Needs Pillow and numpy.

The committed files are canonical for Pillow 13.0.0 and its bundled libjpeg-turbo. A
different encoder may re-encode the same picture to different bytes; --check then compares
the decoded pixels with a small tolerance and says so instead of failing on a cosmetic
difference. A missing committed file is always an error.
"""

import io
import os
import sys

import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "res", "drawable-nodpi")
W, H = 1920, 1080
TW, TH = 320, 180
QUALITY, THUMB_QUALITY = 80, 78
SEED = 20261222


def grid(width=W, height=H):
    """Pixel centres in 0..1, x across, y down."""
    x = (np.arange(width, dtype=np.float64) + 0.5) / width
    y = (np.arange(height, dtype=np.float64) + 0.5) / height
    return np.meshgrid(x, y)


def radial(x, y, cx, cy, radius):
    """A soft round glow, 1 at its centre and 0 at its radius."""
    d = np.sqrt((x - cx) ** 2 + ((y - cy) * 0.82) ** 2) / radius
    return np.clip(1.0 - d, 0.0, 1.0) ** 2


def rgb(hex_value):
    value = hex_value.lstrip("#")
    return np.array([int(value[i : i + 2], 16) for i in (0, 2, 4)], dtype=np.float64) / 255.0


def grain(rng, shape, sigma):
    """Fine, low-amplitude grain so the smooth gradients never band."""
    return rng.normal(0.0, sigma, shape)


def vignette(x, y, strength):
    dx, dy = x - 0.5, (y - 0.5) * 0.72
    return 1.0 - strength * np.clip(np.sqrt(dx * dx + dy * dy) * 1.7, 0.0, 1.0) ** 2


def finish(field, rng, sigma):
    """Adds grain, clamps and returns an 8-bit RGB image."""
    field = field + grain(rng, field.shape[:2], sigma)[..., None]
    return Image.fromarray(np.clip(field * 255.0 + 0.5, 0, 255).astype(np.uint8), "RGB")


def hush(x, y, rng):
    base = rgb("#090B0E")
    field = np.zeros((H, W, 3)) + base
    field += radial(x, y, 0.74, 0.34, 0.78)[..., None] * rgb("#2D3E49") * 1.7
    field += radial(x, y, 0.24, 0.78, 0.60)[..., None] * rgb("#182026") * 1.3
    field *= vignette(x, y, 0.30)[..., None]
    return finish(field, rng, 0.0016)


def slate(x, y, rng):
    base = rgb("#101114")
    ramp = (x * 0.55 + y * 0.45)[..., None]
    field = base + ramp * (rgb("#202226") - base)
    field += radial(x, y, 0.62, 0.58, 0.85)[..., None] * rgb("#1B1E22") * 1.4
    # A quiet matte tooth: a low-frequency field plus a fine dither.
    tooth = (
        np.sin(x * 21.0 + y * 13.0)
        + np.sin(x * 47.0 - y * 31.0 + 1.7)
        + np.sin(y * 66.0 + x * 9.0 + 0.4)
    ) / 3.0
    field += tooth[..., None] * 0.006
    field *= vignette(x, y, 0.34)[..., None]
    return finish(field, rng, 0.0022)


def dusk(x, y, rng):
    top = rgb("#1B151E")
    bottom = rgb("#0D0B11")
    field = top + (bottom - top) * np.clip(y * 1.15, 0.0, 1.0)[..., None]
    field += radial(x, y, 0.30, 0.22, 0.82)[..., None] * rgb("#332538") * 1.5
    field += radial(x, y, 0.82, 0.82, 0.66)[..., None] * rgb("#221D28") * 1.2
    field *= vignette(x, y, 0.26)[..., None]
    return finish(field, rng, 0.0016)


def moss(x, y, rng):
    base = rgb("#0B100C")
    field = np.zeros((H, W, 3)) + base
    field += radial(x, y, 0.78, 0.70, 0.84)[..., None] * rgb("#213024") * 1.7
    field += radial(x, y, 0.18, 0.30, 0.66)[..., None] * rgb("#16211A") * 1.3
    soft = (np.sin(x * 3.0 + y * 1.6) + np.sin(y * 2.2 - x * 1.1 + 0.8)) * 0.5
    field += soft[..., None] * 0.0028
    field *= vignette(x, y, 0.32)[..., None]
    return finish(field, rng, 0.0018)


def drift(x, y, rng):
    """The lighter duotone of the family: warm sand above, cool slate below."""
    top = rgb("#2A2622")
    bottom = rgb("#161A1F")
    field = top + (bottom - top) * np.clip(y, 0.0, 1.0)[..., None]
    field += radial(x, y, 0.55, 0.28, 0.95)[..., None] * rgb("#3B3831") * 1.25
    field += radial(x, y, 0.84, 0.80, 0.55)[..., None] * rgb("#212730") * 0.9
    field *= vignette(x, y, 0.20)[..., None]
    return finish(field, rng, 0.002)


# (look name, thumbnail index, generator)
LOOKS = [
    ("hush", 11, hush),
    ("slate", 12, slate),
    ("dusk", 13, dusk),
    ("moss", 14, moss),
    ("drift", 15, drift),
]


def encode(image, quality):
    out = io.BytesIO()
    image.save(out, "JPEG", quality=quality, optimize=True, progressive=False, subsampling=2)
    return out.getvalue()


def render():
    files = []
    for name, thumb, make in LOOKS:
        x, y = grid()
        image = make(x, y, np.random.default_rng(SEED + thumb))
        files.append(("wp_calm_%s.jpg" % name, encode(image, QUALITY)))
        small = image.resize((TW, TH), Image.LANCZOS)
        files.append(("thumb_%d.jpg" % thumb, encode(small, THUMB_QUALITY)))
    return files


def same_picture(committed, generated):
    """True when two JPEGs decode to the same pixels within encoder noise."""
    a = np.asarray(Image.open(io.BytesIO(committed)).convert("RGB"), dtype=np.int16)
    b = np.asarray(Image.open(io.BytesIO(generated)).convert("RGB"), dtype=np.int16)
    if a.shape != b.shape:
        return False
    diff = np.abs(a - b)
    return diff.mean() <= 0.75 and diff.max() <= 8


def main():
    check = "--check" in sys.argv[1:]
    drift = []
    soft = []
    total = 0
    for name, data in render():
        path = os.path.join(OUT, name)
        total += len(data)
        if check:
            if not os.path.exists(path):
                drift.append(name + " (missing)")
                continue
            with open(path, "rb") as f:
                committed = f.read()
            if committed != data:
                if same_picture(committed, data):
                    soft.append(name)
                else:
                    drift.append(name)
        else:
            with open(path, "wb") as f:
                f.write(data)
            print("%-22s %7d bytes" % (name, len(data)))
    if check:
        if drift:
            print(
                "calm wallpapers differ: "
                + ", ".join(drift)
                + " (run python3 artwork/calm_wallpapers.py)",
                file=sys.stderr,
            )
            return 1
        if soft:
            print(
                "calm wallpapers match visually but were re-encoded by this JPEG encoder: "
                + ", ".join(soft)
            )
        print("calm wallpapers are up to date")
        return 0
    print("%-22s %7d bytes" % ("total", total))
    return 0


if __name__ == "__main__":
    sys.exit(main())
