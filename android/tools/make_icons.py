#!/usr/bin/env python3
"""Original MyCut launcher icon: dark rounded square, teal-violet gradient,
white play triangle + cut line. Generated at mipmap densities."""
import pathlib
from PIL import Image, ImageDraw

root = pathlib.Path(__file__).resolve().parent.parent
sizes = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def make(size, round_icon=False):
    S = size * 4  # supersample
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    grad = Image.new("RGB", (S, S))
    gd = ImageDraw.Draw(grad)
    teal, violet = (0, 224, 184), (124, 92, 255)
    for y in range(S):
        gd.line([(0, y), (S, y)], fill=lerp(teal, violet, y / S))
    mask = Image.new("L", (S, S), 0)
    md = ImageDraw.Draw(mask)
    if round_icon:
        md.ellipse([0, 0, S, S], fill=255)
    else:
        md.rounded_rectangle([0, 0, S, S], radius=int(S * 0.22), fill=255)
    img.paste(grad, (0, 0), mask)
    d = ImageDraw.Draw(img)
    # play triangle
    cx, cy, r = S * 0.52, S * 0.50, S * 0.20
    d.polygon([(cx - r * 0.75, cy - r), (cx - r * 0.75, cy + r), (cx + r, cy)],
              fill=(255, 255, 255, 255))
    # dashed cut line across lower third
    y = S * 0.80
    dash, gap, x = S * 0.07, S * 0.045, S * 0.14
    while x < S * 0.86:
        d.line([(x, y), (min(x + dash, S * 0.86), y)],
               fill=(255, 255, 255, 220), width=max(2, int(S * 0.018)))
        x += dash + gap
    return img.resize((size, size), Image.LANCZOS)


for density, size in sizes.items():
    folder = root / f"app/src/main/res/mipmap-{density}"
    folder.mkdir(parents=True, exist_ok=True)
    make(size).save(folder / "ic_launcher.png")
    make(size, round_icon=True).save(folder / "ic_launcher_round.png")
    print(density, size)
