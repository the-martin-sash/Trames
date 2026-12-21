#!/usr/bin/env python3
"""Generate the Trames launcher, notification and widget icons and the logo.

Design "3e+3f": a hand-drawn letter t whose tail turns into a trail of three
boot prints ("trames" is Latin for paths, by-ways), on a white ground. The t
has a teal-to-blue gradient, the prints are blue.

The shapes live in a 160x160 box (the approved mockup). Boot prints are the
same path placed three times with translate/rotate/mirror, flattened here into
plain path data so Android vector drawables need no groups.

Run from the repository root:  python3 tools/icon/generate_icon.py
Needs Pillow (with WebP support) and rsvg-convert for the bitmaps.
"""
import math
import os
import re
import subprocess
import tempfile

from PIL import Image

RES = os.path.join("app", "src", "main", "res")
HERE = os.path.dirname(os.path.abspath(__file__))

GROUND = "#FFFFFF"
BORDER = "#CFE3EE"          # hairline round the white tile (bitmaps, logo)
GRAD_FROM = "#14B8A6"       # teal
GRAD_TO = "#2563EB"         # blue
PRINTS = "#2563EB"
STROKE = 18.0               # the letter's stroke width in the 160 box

# The letter t: stem with a tail to the right, and the crossbar.
STEM = "M54 32 L54 112 C 54 130 66 136 84 132"
BAR = "M32 60 L80 60"

# One boot print, pointing up, centred on (0, 0): sole with tread, then heel.
BOOT = [
    "M-5.5 -4 C -6.5 -11 -3 -15 0.5 -15 C 4.5 -15 6.5 -11 6 -5 C 5.6 -1 4 1 3.6 3 L -3.8 3 C -4.4 1 -5.2 -1 -5.5 -4 Z",
    "M-3.8 6.5 C -3.8 5 3.6 5 3.6 6.5 L 3.4 12 C 3.2 14.5 -3.6 14.5 -3.8 12 Z",
]
BOOT_SCALE = (1.25, 1.2)    # the mockup draws the 16x30 print at 20x36
# (x, y, rotation in degrees, left foot?) - the prints walk up and away
STEPS = [(110, 130, 55, False), (128, 96, 30, True), (128, 56, 8, False)]


def _num(v):
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def transform_path(d, fn):
    """Apply fn(x, y) -> (x, y) to every coordinate pair of an absolute path."""
    out = []
    for cmd, args in re.findall(r"([MLCZ])([^MLCZ]*)", d):
        nums = [float(n) for n in re.findall(r"-?\d+(?:\.\d+)?", args)]
        pts = []
        for i in range(0, len(nums), 2):
            x, y = fn(nums[i], nums[i + 1])
            pts.append(f"{_num(x)},{_num(y)}")
        out.append(cmd + " ".join(pts))
    return "".join(out)


def step_paths():
    data = []
    for tx, ty, deg, mirror in STEPS:
        a = math.radians(deg)
        ca, sa = math.cos(a), math.sin(a)

        def fn(u, v, tx=tx, ty=ty, ca=ca, sa=sa, mirror=mirror):
            x, y = u * BOOT_SCALE[0], v * BOOT_SCALE[1]
            if mirror:
                x = -x
            return tx + x * ca - y * sa, ty + x * sa + y * ca
        data.extend(transform_path(p, fn) for p in BOOT)
    return "".join(data)


def place(d, scale, dx, dy):
    return transform_path(d, lambda x, y: (x * scale + dx, y * scale + dy))


# Content box of the glyph in the 160 box, strokes included (measured once).
CONTENT = (23.0, 23.0, 142.0, 145.0)


def fit(box_size, content_size):
    """Scale and offset that centre the glyph in a box_size square."""
    x0, y0, x1, y1 = CONTENT
    s = content_size / max(x1 - x0, y1 - y0)
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    return s, box_size / 2 - cx * s, box_size / 2 - cy * s


def glyph_svg(scale, dx, dy, mono=None):
    stem, bar, steps = place(STEM, scale, dx, dy), place(BAR, scale, dx, dy), place(step_paths(), scale, dx, dy)
    sw = _num(STROKE * scale)
    if mono:
        paint, prints = mono, mono
        defs = ""
    else:
        gx0, gy0 = dx, dy
        gx1, gy1 = 160 * scale + dx, 160 * scale + dy
        defs = (f'<defs><linearGradient id="g" gradientUnits="userSpaceOnUse" x1="{_num(gx0)}" y1="{_num(gy0)}" '
                f'x2="{_num(gx1)}" y2="{_num(gy1)}"><stop offset="0" stop-color="{GRAD_FROM}"/>'
                f'<stop offset="1" stop-color="{GRAD_TO}"/></linearGradient></defs>')
        paint, prints = "url(#g)", PRINTS
    return (defs +
            f'<path d="{stem}" fill="none" stroke="{paint}" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round"/>'
            f'<path d="{bar}" fill="none" stroke="{paint}" stroke-width="{sw}" stroke-linecap="round"/>'
            f'<path d="{steps}" fill="{prints}"/>')


def tile_svg(px, shape="square", border=True):
    """The whole icon as SVG: white tile (rounded square or circle) and glyph."""
    k = px / 160.0
    if shape == "circle":
        ground = f'<circle cx="{px / 2}" cy="{px / 2}" r="{px / 2 - 0.75 * k}" fill="{GROUND}"'
        content = 104
    else:
        ground = (f'<rect x="{0.75 * k}" y="{0.75 * k}" width="{px - 1.5 * k}" height="{px - 1.5 * k}" '
                  f'rx="{36 * k}" fill="{GROUND}"')
        content = 116
    ground += f' stroke="{BORDER}" stroke-width="{1.5 * k}"/>' if border else "/>"
    s, dx, dy = fit(px, content * k)
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{px}" height="{px}" viewBox="0 0 {px} {px}">'
            + ground + glyph_svg(s, dx, dy) + "</svg>\n")


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        f.write(text)
    print("wrote", path)


def vector(size_dp, viewport, body, comment):
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            f"<!-- {comment}\n     Generated by tools/icon/generate_icon.py; edit the script, not this file. -->\n"
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    xmlns:aapt="http://schemas.android.com/aapt"\n'
            f'    android:width="{size_dp}dp"\n    android:height="{size_dp}dp"\n'
            f'    android:viewportWidth="{viewport}"\n    android:viewportHeight="{viewport}">\n'
            + body + "</vector>\n")


def vector_glyph(viewport, content, mono=None):
    s, dx, dy = fit(viewport, content)
    stem, bar, steps = place(STEM, s, dx, dy), place(BAR, s, dx, dy), place(step_paths(), s, dx, dy)
    sw = _num(STROKE * s)
    if mono:
        stroke_attr = f'        android:strokeColor="{mono}"\n'
        stroke_grad = ""
        fill = mono
    else:
        g0 = (_num(dx), _num(dy))
        g1 = (_num(160 * s + dx), _num(160 * s + dy))
        stroke_attr = ""
        stroke_grad = ('        <aapt:attr name="android:strokeColor">\n'
                       f'            <gradient android:type="linear" android:startX="{g0[0]}" android:startY="{g0[1]}"\n'
                       f'                android:endX="{g1[0]}" android:endY="{g1[1]}"\n'
                       f'                android:startColor="{GRAD_FROM}" android:endColor="{GRAD_TO}"/>\n'
                       '        </aapt:attr>\n')
        fill = PRINTS

    def stroked(d):
        return ("    <path\n"
                f'        android:pathData="{d}"\n'
                f"{stroke_attr}"
                f'        android:strokeWidth="{sw}"\n'
                '        android:strokeLineCap="round"\n'
                '        android:strokeLineJoin="round"\n'
                '        android:fillColor="#00000000">\n'
                f"{stroke_grad}"
                "    </path>\n")
    return (stroked(stem) + stroked(bar) +
            f'    <path\n        android:fillColor="{fill}"\n        android:pathData="{steps}" />\n')


def adaptive_layers():
    # Adaptive icons: 108dp canvas, everything inside the 66dp safe circle.
    write(os.path.join(RES, "drawable", "ic_launcher_foreground_trames.xml"),
          vector(108, 108, vector_glyph(108, 62), "Trames launcher icon, foreground layer (3e+3f: t and boot prints)"))
    write(os.path.join(RES, "drawable", "ic_launcher_monochrome_trames.xml"),
          vector(108, 108, vector_glyph(108, 62, mono="#FFFFFFFF"), "Trames themed (monochrome) icon for Android 13+"))
    write(os.path.join(RES, "values", "ic_launcher_background.xml"),
          '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
          f'    <color name="ic_launcher_background">{GROUND}</color>\n</resources>\n')


def glyph():
    # Small white glyph for the notification bar and the widget badge (tinted there).
    write(os.path.join(RES, "drawable", "ic_trames_glyph.xml"),
          vector(24, 24, vector_glyph(24, 22, mono="@android:color/white"), "Trames glyph for notifications and widgets"))


def rasterize(svg, px, out_png):
    with tempfile.NamedTemporaryFile("w", suffix=".svg", delete=False) as f:
        f.write(svg)
        src = f.name
    try:
        subprocess.run(["rsvg-convert", "-w", str(px), "-h", str(px), "-o", out_png, src], check=True)
    finally:
        os.unlink(src)


def legacy_bitmaps():
    # Bitmap icons for Android 7.x, which has no adaptive icons.
    sizes = {"ldpi": 36, "mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for density, px in sizes.items():
        for name, shape in (("ic_launcher.webp", "square"), ("ic_launcher_round.webp", "circle")):
            with tempfile.TemporaryDirectory() as tmp:
                png = os.path.join(tmp, "i.png")
                # Draw large, then shrink: thin borders stay crisp.
                rasterize(tile_svg(px * 4, shape), px * 4, png)
                img = Image.open(png).convert("RGBA").resize((px, px), Image.LANCZOS)
                path = os.path.join(RES, f"mipmap-{density}", name)
                img.save(path, "WEBP", lossless=True)
                print("wrote", path)


def logo():
    svg = tile_svg(512)
    write(os.path.join(HERE, "trames-logo.svg"), svg)
    os.makedirs("imgs", exist_ok=True)
    rasterize(svg, 512, os.path.join("imgs", "trames-logo.png"))
    print("wrote imgs/trames-logo.png")
    rasterize(svg, 512, os.path.join(HERE, "preview.png"))
    # The store / web images next to the manifest (not packed into the APK)
    main = os.path.dirname(RES.rstrip("/"))
    rasterize(svg, 512, os.path.join(main, "ic_launcher-web.png"))
    img = Image.open(os.path.join(main, "ic_launcher-web.png")).convert("RGBA")
    flat = Image.new("RGBA", img.size, "#FFFFFF")
    flat.alpha_composite(img)
    flat.convert("RGB").save(os.path.join(main, "ic_launcher-playstore.png"))


if __name__ == "__main__":
    adaptive_layers()
    glyph()
    legacy_bitmaps()
    logo()
