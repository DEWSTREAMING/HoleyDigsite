#!/usr/bin/env python3
"""Draws the Cinematic sprites: gold glint (four point star), ember (orange dot), and the round soft item shadow."""
import os
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "holeydigsite", "textures")


def glint():
    im = Image.new("RGBA", (7, 7), (0, 0, 0, 0))
    px = im.load()
    core = (255, 244, 170, 255)
    arm = (255, 208, 64, 255)
    edge = (230, 160, 30, 200)
    px[3, 3] = core
    for d in (1, 2):
        c = arm if d == 1 else edge
        for x, y in ((3 + d, 3), (3 - d, 3), (3, 3 + d), (3, 3 - d)):
            px[x, y] = c
    px[3, 0] = px[3, 6] = px[0, 3] = px[6, 3] = (255, 220, 100, 110)
    return im


def ember():
    im = Image.new("RGBA", (5, 5), (0, 0, 0, 0))
    px = im.load()
    px[2, 2] = (255, 214, 120, 255)
    for x, y in ((1, 2), (3, 2), (2, 1), (2, 3)):
        px[x, y] = (255, 130, 30, 255)
    for x, y in ((1, 1), (3, 1), (1, 3), (3, 3)):
        px[x, y] = (200, 60, 10, 130)
    return im


def shadow():
    n = 32
    im = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    px = im.load()
    c = (n - 1) / 2
    for y in range(n):
        for x in range(n):
            d = (((x - c) ** 2 + (y - c) ** 2) ** 0.5) / c
            if d < 1:
                px[x, y] = (0, 0, 0, int(255 * min(1, (1 - d) ** 1.3 * 1.4)))
    return im


if __name__ == "__main__":
    for folder in ("particle", "misc"):
        os.makedirs(os.path.join(ASSETS, folder), exist_ok=True)
    glint().save(os.path.join(ASSETS, "particle", "gold_glint.png"))
    ember().save(os.path.join(ASSETS, "particle", "ember.png"))
    shadow().save(os.path.join(ASSETS, "misc", "soft_shadow.png"))
    print("wrote 3 sprites")
