#!/usr/bin/env python3
"""Sprite sheet for the fx particle renderer: 4x4 cells of 256 px, white premultiplied shapes, so
the particle colour comes entirely from the vertex colour and additive blending works.

Cell order (see FxSprite.java): soft, spark, star, streak | ring, smoke, snowflake, shard |
ember, glint, hex, mote | bubble, petal, bolt, blob.
Usage: python3 tools/generate_fx_sheet.py
"""
import math, os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src', 'main', 'resources', 'assets', 'skysdomains', 'textures', 'fx')
CELL = 256
rng = np.random.default_rng(3)


def coords():
    y, x = np.mgrid[0:CELL, 0:CELL].astype(np.float32)
    x = (x + 0.5) / CELL * 2 - 1
    y = (y + 0.5) / CELL * 2 - 1
    return x, y, np.sqrt(x * x + y * y), np.arctan2(y, x)


def soft(power=2.2, radius=0.95):
    _, _, r, _ = coords()
    a = np.clip(1 - r / radius, 0, 1) ** power
    return a


def spark():
    _, _, r, _ = coords()
    core = np.clip(1 - r / 0.35, 0, 1) ** 0.8
    halo = np.clip(1 - r / 0.95, 0, 1) ** 4 * 0.35
    return np.clip(core + halo, 0, 1)


def star(points=4, sharp=6.0):
    x, y, r, t = coords()
    spikes = np.abs(np.cos(t * points / 2)) ** sharp
    a = np.clip(1 - r / (0.25 + 0.72 * spikes), 0, 1) ** 1.5
    a = np.maximum(a, np.clip(1 - r / 0.22, 0, 1))
    return a


def streak():
    x, y, r, _ = coords()
    a = np.clip(1 - np.abs(y) / 0.22, 0, 1) ** 1.6 * np.clip(1 - np.abs(x) / 0.98, 0, 1) ** 1.2
    a *= 0.6 + 0.4 * np.clip(1 - np.abs(x) / 0.5, 0, 1)
    return a


def ring():
    _, _, r, _ = coords()
    a = np.exp(-((r - 0.72) / 0.09) ** 2) + 0.25 * np.exp(-((r - 0.72) / 0.22) ** 2)
    return np.clip(a, 0, 1)


def smoke():
    _, _, r, _ = coords()
    noise = np.zeros((CELL, CELL), np.float32)
    for o, cells in enumerate([4, 8, 16, 32]):
        g = rng.random((cells, cells), dtype=np.float32)
        im = Image.fromarray((g * 255).astype(np.uint8), 'L').resize((CELL, CELL), Image.BICUBIC)
        noise += np.asarray(im, dtype=np.float32) / 255.0 / (2 ** o)
    noise /= 1.875
    a = np.clip(1 - r / 0.95, 0, 1) ** 1.3 * (0.45 + 0.75 * noise)
    return np.clip(a, 0, 1)


def snowflake():
    img = Image.new('L', (CELL, CELL), 0)
    d = ImageDraw.Draw(img)
    c = CELL / 2
    for k in range(6):
        ang = k * math.pi / 3
        ex, ey = c + math.cos(ang) * 110, c + math.sin(ang) * 110
        d.line([(c, c), (ex, ey)], fill=255, width=9)
        for f in (0.45, 0.7):
            px, py = c + math.cos(ang) * 110 * f, c + math.sin(ang) * 110 * f
            for s in (-1, 1):
                a2 = ang + s * math.pi / 3
                d.line([(px, py), (px + math.cos(a2) * 30, py + math.sin(a2) * 30)], fill=255, width=7)
    img = img.filter(ImageFilter.GaussianBlur(1.2))
    return np.asarray(img, dtype=np.float32) / 255.0


def shard():
    img = Image.new('L', (CELL, CELL), 0)
    d = ImageDraw.Draw(img)
    d.polygon([(128, 10), (175, 120), (140, 246), (95, 150), (80, 60)], fill=235)
    d.polygon([(128, 10), (140, 246), (118, 150), (104, 60)], fill=255)
    img = img.filter(ImageFilter.GaussianBlur(0.8))
    return np.asarray(img, dtype=np.float32) / 255.0


def ember():
    x, y, r, _ = coords()
    yy = y + 0.25
    body = np.clip(1 - np.sqrt(x * x * 2.2 + yy * yy) / 0.75, 0, 1) ** 1.4
    tip = np.clip(1 - np.sqrt(x * x * 6 + (y + 0.75) ** 2 * 1.2) / 0.65, 0, 1) ** 2
    return np.clip(body + tip * 0.8, 0, 1)


def glint():
    x, y, r, _ = coords()
    h = np.clip(1 - np.abs(y) / 0.05, 0, 1) * np.clip(1 - np.abs(x) / 0.98, 0, 1) ** 2.2
    v = np.clip(1 - np.abs(x) / 0.05, 0, 1) * np.clip(1 - np.abs(y) / 0.98, 0, 1) ** 2.2
    core = np.clip(1 - r / 0.18, 0, 1)
    return np.clip(h + v + core, 0, 1)


def hexagon():
    img = Image.new('L', (CELL, CELL), 0)
    d = ImageDraw.Draw(img)
    pts = [(128 + math.cos(k * math.pi / 3) * 112, 128 + math.sin(k * math.pi / 3) * 112) for k in range(6)]
    d.polygon(pts, outline=255, fill=70)
    d.line(pts + [pts[0]], fill=255, width=10)
    img = img.filter(ImageFilter.GaussianBlur(1.0))
    return np.asarray(img, dtype=np.float32) / 255.0


def mote():
    _, _, r, _ = coords()
    return np.clip(1 - r / 0.5, 0, 1) ** 1.2 + np.clip(1 - r / 0.98, 0, 1) ** 6 * 0.2


def bubble():
    _, _, r, t = coords()
    rim = np.exp(-((r - 0.82) / 0.05) ** 2)
    body = np.clip(1 - r / 0.86, 0, 1) * 0.15
    x, y, _, _ = coords()
    highlight = np.exp(-(((x + 0.35) ** 2 + (y + 0.4) ** 2) / 0.02))
    return np.clip(rim + body + highlight, 0, 1)


def petal():
    x, y, _, _ = coords()
    yy = y * 1.1
    a = np.clip(1 - np.sqrt((x * 1.9) ** 2 + yy * yy) / 0.95, 0, 1) ** 0.9
    a *= np.clip(1 - np.abs(x) * 0.5 + yy * 0.2, 0, 1)
    vein = np.clip(1 - np.abs(x) / 0.03, 0, 1) * 0.35
    return np.clip(a - vein * a, 0, 1)


def bolt():
    img = Image.new('L', (CELL, CELL), 0)
    d = ImageDraw.Draw(img)
    pts = [(60, 20), (120, 90), (95, 110), (160, 180), (135, 190), (200, 240)]
    d.line(pts, fill=255, width=9)
    d.line(pts, fill=160, width=22)
    img = img.filter(ImageFilter.GaussianBlur(1.5))
    return np.clip(np.asarray(img, dtype=np.float32) / 255.0 * 1.4, 0, 1)


def blob():
    x, y, r, t = coords()
    wobble = 0.8 + 0.12 * np.sin(t * 3 + 0.5) + 0.07 * np.sin(t * 5)
    return np.clip(1 - r / wobble, 0, 1) ** 1.6


def main():
    cells = [soft(), spark(), star(), streak(), ring(), smoke(), snowflake(), shard(),
             ember(), glint(), hexagon(), mote(), bubble(), petal(), bolt(), blob()]
    sheet = np.zeros((CELL * 4, CELL * 4, 4), np.uint8)
    for i, a in enumerate(cells):
        cx, cy = (i % 4) * CELL, (i // 4) * CELL
        alpha = (np.clip(a, 0, 1) * 255).astype(np.uint8)
        # Premultiplied: the shape lives in RGB too, so additive blending (which ignores alpha) works.
        sheet[cy:cy + CELL, cx:cx + CELL, 0:3] = alpha[..., None]
        sheet[cy:cy + CELL, cx:cx + CELL, 3] = alpha
    os.makedirs(ROOT, exist_ok=True)
    Image.fromarray(sheet, 'RGBA').save(os.path.join(ROOT, 'sheet.png'), optimize=True)
    print('wrote fx/sheet.png', sheet.shape)


if __name__ == '__main__':
    main()
