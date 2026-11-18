"""Workshop machines (Rolling Mill, Press) and their parts (plates, nails, bolts).

Writes the textures, block models, blockstates, loot tables and item models of both machines, the item textures and
models of the parts, and the preview sheet docs/preview/phase37/workshop.png (rendered offline, no game needed).
The housing textures are drawn the same way as the Sawmill's (copied from the Phase 36 script in tools/archive).

    python tools/make_phase37_assets.py
    python tools/make_phase37_assets.py --no-preview
"""
import json
import math
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, 'tools'))
RES = os.path.join(ROOT, "src/main/resources")
ASSETS = os.path.join(RES, "assets/holeydigsite")
DATA = os.path.join(RES, "data/holeydigsite")
BLOCK_TEX = os.path.join(ASSETS, "textures/block")
ITEM_TEX = os.path.join(ASSETS, "textures/item")
PREVIEW_DIR = os.path.join(ROOT, "docs/preview/phase37")

WOOD = [(85, 56, 30, 255), (108, 72, 38, 255), (132, 90, 48, 255), (154, 108, 60, 255)]
IRON = [(38, 38, 42, 255), (58, 59, 64, 255), (82, 83, 89, 255), (112, 113, 120, 255), (146, 147, 154, 255)]
STEEL = [(64, 66, 74, 255), (98, 101, 110, 255), (138, 142, 152, 255), (178, 182, 192, 255), (214, 217, 224, 255)]
GOLD = [(120, 84, 20, 255), (196, 150, 40, 255), (240, 204, 92, 255)]
PIPE = [(70, 72, 78, 255), (120, 122, 130, 255), (160, 162, 170, 255), (196, 198, 206, 255)]

METAL_SOLID = {
    'folkiron': [(78, 76, 80), (104, 102, 106), (132, 128, 130), (168, 162, 160)],
    'goldchro': [(150, 104, 16), (196, 146, 30), (232, 190, 60), (255, 230, 120)],
    'silvane': [(150, 156, 166), (186, 192, 202), (218, 224, 232), (246, 248, 252)],
    'orchremia': [(112, 50, 26), (150, 72, 34), (188, 104, 46), (222, 150, 80)],
}


def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def load_sluice_wood():
    p = os.path.join(BLOCK_TEX, 'sluice_wood.png')
    return Image.open(p).convert('RGBA')


def load_belt_top():
    p = os.path.join(BLOCK_TEX, 'clump_belt_top.png')
    return Image.open(p).convert('RGBA')


def make_iron_housing_base():
    """
    Brushed dark iron plate matching gem_cutter_housing.png with recessed inner panel, rivets,
    and the 6x6 steel-and-gold water inlet port in the center [5..10, 5..10] for the 3D side stubs.
    """
    img = Image.new('RGBA', (16, 16), IRON[1])
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                c = IRON[0]
            elif x in (1, 14) or y in (1, 14):
                c = IRON[2]
            else:
                c = IRON[1]
                if x % 4 == 0:
                    c = IRON[2]
                elif x % 4 == 2:
                    c = IRON[0]
            img.putpixel((x, y), c)
    for y in range(3, 13):
        for x in range(3, 13):
            if y in (3, 12) or x in (3, 12):
                img.putpixel((x, y), IRON[0])
            else:
                img.putpixel((x, y), IRON[1] if (x + y) % 3 != 0 else IRON[0])
    for rx, ry in [(2, 2), (13, 2), (2, 13), (13, 13), (5, 2), (10, 2), (5, 13), (10, 13)]:
        img.putpixel((rx, ry), IRON[3])
    # Center 6x6 water inlet flange at [5..10, 5..10] used by the 3D side inlet stubs
    for y in range(5, 11):
        for x in range(5, 11):
            if x in (5, 10) or y in (5, 10):
                img.putpixel((x, y), PIPE[1])
            elif x in (6, 9) or y in (6, 9):
                img.putpixel((x, y), PIPE[2] if (x + y) % 2 == 0 else PIPE[0])
            else:
                img.putpixel((x, y), (20, 24, 30, 255))
    for bx, by in [(5, 5), (10, 5), (5, 10), (10, 10)]:
        img.putpixel((bx, by), GOLD[1])
    return img


def make_wood_and_iron_side(open_top_stanchion=False):
    """
    Sluice wood plank panel framed by heavy dark iron rails, vertical iron columns, rivets, and gold trim.
    When open_top_stanchion=True (for machines whose upper frame rises from z=2..14), the vertical
    iron columns at x=2..3 and x=12..13 and the sluice_wood core at x=4..11 continue straight through
    y=0..2 without a horizontal dark bar cutting across the stanchion joint at y=16.
    """
    img = load_sluice_wood().copy()
    for y in (13, 14, 15):
        for x in range(16):
            c = IRON[0] if y == 15 else (IRON[2] if y == 14 else IRON[1])
            img.putpixel((x, y), c)

    for y in (0, 1, 2):
        for x in range(16):
            if open_top_stanchion and 2 <= x <= 13:
                continue
            c = IRON[0] if y == 0 else (IRON[2] if y == 1 else IRON[1])
            img.putpixel((x, y), c)

    if open_top_stanchion:
        for y in range(0, 13):
            for x in (0, 15):
                img.putpixel((x, y), IRON[0])
            for x in (1, 14):
                img.putpixel((x, y), IRON[1] if y % 3 != 0 else IRON[2])
            img.putpixel((2, y), IRON[0])
            img.putpixel((13, y), IRON[0])
            img.putpixel((3, y), GOLD[1] if y % 4 != 1 else GOLD[2])
            img.putpixel((12, y), GOLD[1] if y % 4 != 1 else GOLD[2])
        for ry in (1, 5, 9, 12):
            img.putpixel((2, ry), IRON[3])
            img.putpixel((13, ry), IRON[3])
    else:
        for y in range(2, 14):
            for x in (0, 1, 2, 13, 14, 15):
                if x in (0, 15):
                    c = IRON[0]
                elif x in (1, 14):
                    c = IRON[1] if y % 3 != 0 else IRON[2]
                else:
                    c = GOLD[1]
                img.putpixel((x, y), c)
            if y in (3, 8, 12):
                img.putpixel((2, y), GOLD[2])
                img.putpixel((13, y), GOLD[2])

    for rx in (1, 5, 10, 14):
        img.putpixel((rx, 14), IRON[3])
        if not open_top_stanchion or rx in (1, 14):
            img.putpixel((rx, 1), IRON[3])
    return img


def make_belt_deck_top():
    """Clump belt rubber running surface in the center (x=2..13) with dark iron and gold-trimmed side rails."""
    img = load_belt_top().copy()
    for y in range(16):
        img.putpixel((0, y), IRON[0])
        img.putpixel((15, y), IRON[0])
        img.putpixel((1, y), IRON[3] if y % 4 == 1 else IRON[2])
        img.putpixel((14, y), IRON[3] if y % 4 == 1 else IRON[2])
        img.putpixel((2, y), GOLD[1] if y % 2 == 0 else GOLD[0])
        img.putpixel((13, y), GOLD[1] if y % 2 == 0 else GOLD[0])
    return img


def make_end_housing(with_hub=False):
    """Front/back housing using sluice_wood planks, dark iron corner columns, gold trim, and steel belt roller lip."""
    img = make_wood_and_iron_side(open_top_stanchion=False)
    for x in range(3, 13):
        img.putpixel((x, 3), GOLD[1] if x % 2 == 0 else GOLD[2])
        img.putpixel((x, 12), GOLD[0] if x % 2 == 0 else GOLD[1])
    for y in range(0, 13):
        img.putpixel((0, y), IRON[0])
        img.putpixel((15, y), IRON[0])
        img.putpixel((1, y), IRON[1] if y % 3 != 0 else IRON[2])
        img.putpixel((14, y), IRON[1] if y % 3 != 0 else IRON[2])
        img.putpixel((2, y), GOLD[1] if y % 4 != 1 else GOLD[2])
        img.putpixel((13, y), GOLD[1] if y % 4 != 1 else GOLD[2])
    for x in range(3, 13):
        img.putpixel((x, 0), IRON[0])
        img.putpixel((x, 1), STEEL[2] if x % 2 == 0 else STEEL[1])
        img.putpixel((x, 2), IRON[0])
    if with_hub:
        for y in range(6, 10):
            for x in range(6, 10):
                if x in (6, 9) or y in (6, 9):
                    img.putpixel((x, y), IRON[0])
                else:
                    img.putpixel((x, y), STEEL[2] if (x + y) % 2 == 0 else IRON[2])
        for bx, by in [(6, 6), (9, 6), (6, 9), (9, 9)]:
            img.putpixel((bx, by), GOLD[1])
    return img


def px_rect(img, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            img.putpixel((x, y), c)


def frame_plate():
    """Dark iron plate with rivets, for the uprights and yoke."""
    img = Image.new('RGBA', (16, 16), IRON[2])
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                img.putpixel((x, y), IRON[1])
            elif x in (1, 14):
                img.putpixel((x, y), IRON[3])
            elif (x + 2 * y) % 7 == 0:
                img.putpixel((x, y), IRON[3])
    for y in (4, 11):
        for x in range(2, 14):
            img.putpixel((x, y), GOLD[1] if x % 2 == 0 else GOLD[0])
    for rx, ry in [(2, 2), (13, 2), (2, 13), (13, 13), (7, 2), (8, 13)]:
        img.putpixel((rx, ry), STEEL[4])
    return img


def press_top():
    """Belt deck with a steel anvil footprint in the middle."""
    img = make_belt_deck_top()
    for y in range(4, 12):
        for x in range(4, 12):
            edge = x in (4, 11) or y in (4, 11)
            img.putpixel((x, y), IRON[0] if edge else (STEEL[2] if (x + y) % 2 == 0 else STEEL[1]))
    return img


def roller_texture():
    img = Image.new('RGBA', (16, 16), STEEL[2])
    for y in range(16):
        for x in range(16):
            if y in (0, 15):
                c = IRON[0]
            elif x % 4 == 0:
                c = STEEL[1]
            elif x % 4 == 2:
                c = STEEL[3]
            else:
                c = STEEL[2]
            img.putpixel((x, y), c)
    for x in (0, 1, 14, 15):
        for y in range(16):
            img.putpixel((x, y), GOLD[1] if y % 2 == 0 else GOLD[2])
    return img


def hammer_texture():
    img = Image.new('RGBA', (16, 16), IRON[1])
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                c = IRON[0]
            elif y < 3:
                c = STEEL[3] if x % 2 == 0 else STEEL[2]
            elif y >= 12:
                c = STEEL[1]
            else:
                c = IRON[2] if (x + y) % 3 else IRON[1]
            img.putpixel((x, y), c)
    for x in range(1, 15):
        img.putpixel((x, 7), GOLD[1] if x % 2 == 0 else GOLD[0])
        img.putpixel((x, 8), GOLD[2] if x % 2 == 0 else GOLD[1])
    return img


def make_machine_textures():
    bottom = make_iron_housing_base()
    side = make_wood_and_iron_side(open_top_stanchion=False)
    for x in range(16):
        side.putpixel((x, 0), STEEL[1] if x % 2 == 0 else IRON[0])
        side.putpixel((x, 1), STEEL[3] if x % 3 != 0 else STEEL[2])
    front_hub = make_end_housing(with_hub=True)
    front_plain = make_end_housing(with_hub=False)
    for img in (front_hub, front_plain):
        for x in range(16):
            img.putpixel((x, 0), STEEL[1] if x % 2 == 0 else IRON[0])
            img.putpixel((x, 1), STEEL[3] if x % 3 != 0 else STEEL[2])

    # Rolling Mill
    save(side, os.path.join(BLOCK_TEX, 'rolling_mill_side.png'))
    save(make_belt_deck_top(), os.path.join(BLOCK_TEX, 'rolling_mill_top.png'))
    save(front_hub, os.path.join(BLOCK_TEX, 'rolling_mill_front.png'))
    save(front_hub.copy(), os.path.join(BLOCK_TEX, 'rolling_mill_back.png'))
    save(bottom, os.path.join(BLOCK_TEX, 'rolling_mill_bottom.png'))
    save(frame_plate(), os.path.join(BLOCK_TEX, 'rolling_mill_frame.png'))
    save(roller_texture(), os.path.join(BLOCK_TEX, 'rolling_mill_roller.png'))

    # Press
    save(side.copy(), os.path.join(BLOCK_TEX, 'press_side.png'))
    save(press_top(), os.path.join(BLOCK_TEX, 'press_top.png'))
    save(front_plain, os.path.join(BLOCK_TEX, 'press_front.png'))
    save(front_plain.copy(), os.path.join(BLOCK_TEX, 'press_back.png'))
    save(bottom.copy(), os.path.join(BLOCK_TEX, 'press_bottom.png'))
    save(frame_plate(), os.path.join(BLOCK_TEX, 'press_frame.png'))
    save(hammer_texture(), os.path.join(BLOCK_TEX, 'press_hammer.png'))


def make_item_textures():
    for metal, pal in METAL_SOLID.items():
        d, m, l, h = [c + (255,) for c in pal]
        outline = (int(pal[0][0] * 0.55), int(pal[0][1] * 0.55), int(pal[0][2] * 0.55), 255)
        # plate: two sheets, the front one with rivets
        img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
        px_rect(img, 4, 3, 14, 9, outline)
        px_rect(img, 5, 4, 13, 8, m)
        px_rect(img, 5, 4, 13, 4, l)
        px_rect(img, 2, 6, 12, 13, outline)
        px_rect(img, 3, 7, 11, 12, m)
        px_rect(img, 3, 7, 11, 7, h)
        px_rect(img, 3, 7, 3, 12, l)
        px_rect(img, 3, 12, 11, 12, d)
        px_rect(img, 11, 7, 11, 12, d)
        for rx, ry in [(4, 8), (10, 8), (4, 11), (10, 11)]:
            img.putpixel((rx, ry), d)
        save(img, os.path.join(ITEM_TEX, metal + '_plate.png'))
    d, m, l, h = [c + (255,) for c in METAL_SOLID['folkiron']]
    outline = (40, 38, 42, 255)
    # nails: three, on a slant
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for ox, oy in [(0, 0), (4, 2), (-3, 3)]:
        for i in range(8):
            x, y = 3 + ox + i, 12 + oy - i
            if 0 <= x < 16 and 0 <= y < 16:
                img.putpixel((x, y), m if i % 2 else l)
        hx, hy = 10 + ox, 5 + oy
        for dx, dy in [(0, 0), (1, 0), (0, -1), (1, -1), (-1, 1), (2, -2)]:
            if 0 <= hx + dx < 16 and 0 <= hy + dy < 16:
                img.putpixel((hx + dx, hy + dy), h if dy == -1 else m)
        if 0 <= 3 + ox < 16 and 0 <= 13 + oy < 16:
            img.putpixel((3 + ox, 13 + oy), outline)
    save(img, os.path.join(ITEM_TEX, 'folkiron_nail.png'))
    # bolts: two, hex head and a threaded shaft
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for ox in (0, 5):
        hx, hy = 3 + ox, 2
        px_rect(img, hx, hy, hx + 4, hy + 2, outline)
        px_rect(img, hx + 1, hy + 1, hx + 3, hy + 1, l)
        px_rect(img, hx, hy + 2, hx + 4, hy + 2, d)
        for y in range(5, 14):
            img.putpixel((hx + 1, y), outline)
            img.putpixel((hx + 2, y), l if y % 2 else m)
            img.putpixel((hx + 3, y), d)
    save(img, os.path.join(ITEM_TEX, 'folkiron_bolt.png'))


ITEM_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, -2, 0], "scale": [0.45, 0.45, 0.45]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, -2, 0], "scale": [0.45, 0.45, 0.45]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
}


def box(frm, to, faces):
    """faces: {face: (texture, uv or None, cullface or None)}"""
    out = {}
    for face, spec in faces.items():
        tex, uv, cull = spec
        e = {"texture": tex}
        if uv:
            e["uv"] = uv
        if cull:
            e["cullface"] = cull
        out[face] = e
    return {"from": frm, "to": to, "faces": out}


def all_faces(tex, frm, to):
    """Every face of a box mapped to the part of the texture that covers it."""
    x1, y1, z1 = frm
    x2, y2, z2 = to
    # parts above the block (y over 16) still need V inside 0..16, or the game samples past the texture and the face
    # shows through
    base = (y1 // 16) * 16
    top, bottom = 16 - (y2 - base), 16 - (y1 - base)
    if top < 0:
        top, bottom = 0, y2 - y1
    return {
        "up": (tex, [x1, z1, x2, z2], None),
        "down": (tex, [x1, z1, x2, z2], None),
        "north": (tex, [x1, top, x2, bottom], None),
        "south": (tex, [x1, top, x2, bottom], None),
        "west": (tex, [z1, top, z2, bottom], None),
        "east": (tex, [z1, top, z2, bottom], None),
    }


def machine_body():
    """Belt-height body, water inlet stubs and the deck, the same as the Sawmill's."""
    return [
        {"from": [0, 0, 0], "to": [16, 15, 16], "faces": {
            "down": {"uv": [0, 0, 16, 16], "texture": "#bottom", "cullface": "down"},
            "north": {"uv": [0, 1, 16, 16], "texture": "#front", "cullface": "north"},
            "south": {"uv": [0, 1, 16, 16], "texture": "#back", "cullface": "south"},
            "west": {"uv": [0, 1, 16, 16], "texture": "#side", "cullface": "west"},
            "east": {"uv": [0, 1, 16, 16], "texture": "#side", "cullface": "east"}}},
        {"from": [-1, 5, 5], "to": [0, 11, 11], "faces": {
            "west": {"uv": [5, 5, 11, 11], "texture": "#bottom"},
            "up": {"uv": [5, 0, 11, 1], "texture": "#bottom"},
            "down": {"uv": [5, 15, 11, 16], "texture": "#bottom"},
            "north": {"uv": [0, 5, 1, 11], "texture": "#bottom"},
            "south": {"uv": [15, 5, 16, 11], "texture": "#bottom"}}},
        {"from": [16, 5, 5], "to": [17, 11, 11], "faces": {
            "east": {"uv": [5, 5, 11, 11], "texture": "#bottom"},
            "up": {"uv": [5, 0, 11, 1], "texture": "#bottom"},
            "down": {"uv": [5, 15, 11, 16], "texture": "#bottom"},
            "north": {"uv": [0, 5, 1, 11], "texture": "#bottom"},
            "south": {"uv": [15, 5, 16, 11], "texture": "#bottom"}}},
        {"from": [0, 15, 0], "to": [16, 16, 16], "faces": {
            "up": {"uv": [0, 0, 16, 16], "texture": "#top"},
            "down": {"uv": [0, 0, 16, 16], "texture": "#bottom"},
            "north": {"uv": [0, 0, 16, 1], "texture": "#front"},
            "south": {"uv": [0, 0, 16, 1], "texture": "#back"},
            "west": {"uv": [0, 0, 16, 1], "texture": "#side"},
            "east": {"uv": [0, 0, 16, 1], "texture": "#side"}}},
    ]


def mill_frame():
    els = machine_body()
    # uprights either side of the belt, a yoke across the top
    for x0 in (0, 14):
        els.append(box([x0, 16, 4], [x0 + 2, 27, 12], all_faces("#frame", [x0, 16, 4], [x0 + 2, 27, 12])))
    els.append(box([0, 27, 4], [16, 29, 12], all_faces("#frame", [0, 27, 4], [16, 29, 12])))
    return els


ROLLER_Y = 17.0
ROLLER_GAP = 5.0


def roller_elements(dy=0.0):
    """A chamfered square roller from three overlapping boxes, axis along X, centre y = ROLLER_Y + dy, z = 8."""
    cy = ROLLER_Y + dy
    els = []
    for i, (hy, hz, inset) in enumerate([(2.2, 0.9, 0.0), (0.9, 2.2, 0.02), (1.6, 1.6, 0.04)]):
        frm = [2 + inset, cy - hy, 8 - hz]
        to = [14 - inset, cy + hy, 8 + hz]
        els.append(box(frm, to, {
            "up": ("#roller", [0, 0, 16, 4], None), "down": ("#roller", [0, 0, 16, 4], None),
            "north": ("#roller", [0, 0, 16, 4], None), "south": ("#roller", [0, 0, 16, 4], None),
            "west": ("#roller", [0, 4, 4, 8], None), "east": ("#roller", [0, 4, 4, 8], None)}))
    # axle through the uprights
    els.append(box([1, cy - 0.7, 8 - 0.7], [15, cy + 0.7, 8 + 0.7], {
        "up": ("#roller", [0, 12, 14, 13], None), "down": ("#roller", [0, 12, 14, 13], None),
        "north": ("#roller", [0, 12, 14, 13], None), "south": ("#roller", [0, 12, 14, 13], None),
        "west": ("#roller", [0, 12, 1, 13], None), "east": ("#roller", [0, 12, 1, 13], None)}))
    return els


def press_frame():
    els = machine_body()
    els.append(box([4, 16, 4], [12, 17, 12], all_faces("#top", [4, 16, 4], [12, 17, 12])))
    for x0 in (1, 13):
        els.append(box([x0, 16, 5], [x0 + 2, 26, 11], all_faces("#frame", [x0, 16, 5], [x0 + 2, 26, 11])))
    els.append(box([1, 26, 5], [15, 28, 11], all_faces("#frame", [1, 26, 5], [15, 28, 11])))
    return els


def hammer_elements():
    return [
        box([5, 20, 5], [11, 24, 11], {
            "up": ("#hammer", [5, 5, 11, 11], None), "down": ("#hammer", [5, 5, 11, 11], None),
            "north": ("#hammer", [5, 0, 11, 8], None), "south": ("#hammer", [5, 0, 11, 8], None),
            "west": ("#hammer", [5, 0, 11, 8], None), "east": ("#hammer", [5, 0, 11, 8], None)}),
        box([7, 24, 7], [9, 27.5, 9], {
            "up": ("#hammer", [7, 7, 9, 9], None),
            "north": ("#hammer", [7, 0, 9, 7], None), "south": ("#hammer", [7, 0, 9, 7], None),
            "west": ("#hammer", [7, 0, 9, 7], None), "east": ("#hammer", [7, 0, 9, 7], None)}),
    ]


def machine_tex(name, extra):
    tex = {
        "particle": f"holeydigsite:block/{name}_side",
        "side": f"holeydigsite:block/{name}_side",
        "top": f"holeydigsite:block/{name}_top",
        "front": f"holeydigsite:block/{name}_front",
        "back": f"holeydigsite:block/{name}_back",
        "bottom": f"holeydigsite:block/{name}_bottom",
        "frame": f"holeydigsite:block/{name}_frame",
    }
    for k in extra:
        tex[k] = f"holeydigsite:block/{name}_{k}"
    return tex


def blockstate(name, modes):
    variants = {}
    for facing, y in [("north", 0), ("east", 90), ("south", 180), ("west", 270)]:
        for mode in modes:
            for powered in ("false", "true"):
                for working in ("false", "true"):
                    entry = {"model": f"holeydigsite:block/{name}_working" if working == "true" else f"holeydigsite:block/{name}"}
                    if y:
                        entry["y"] = y
                    key = f"facing={facing},"
                    if mode:
                        key += f"mode={mode},"
                    variants[key + f"water_powered={powered},working={working}"] = entry
    return {"variants": variants}


def loot_table(name):
    return {
        "type": "minecraft:block",
        "pools": [{
            "rolls": 1, "bonus_rolls": 0,
            "entries": [{"type": "minecraft:item", "name": f"holeydigsite:{name}"}],
            "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        "random_sequence": f"holeydigsite:blocks/{name}"}


def write_machine(name, tex, frame, moving, moving_name, moving_tex):
    write_json(os.path.join(ASSETS, f'models/block/{moving_name}.json'), {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout",
        "textures": {"particle": moving_tex, moving_name.split('_')[-1]: moving_tex},
        "elements": moving})
    write_json(os.path.join(ASSETS, f'models/block/{name}_working.json'), {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": tex, "elements": frame})
    write_json(os.path.join(ASSETS, f'models/block/{name}.json'), {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": tex, "elements": frame + moving})
    write_json(os.path.join(ASSETS, f'models/item/{name}.json'), {
        "parent": f"holeydigsite:block/{name}", "display": ITEM_DISPLAY})
    write_json(os.path.join(DATA, f'loot_table/blocks/{name}.json'), loot_table(name))


def make_models():
    mill_tex = machine_tex('rolling_mill', ['roller'])
    # lower roller in the roller model, the renderer draws the second one with the same model
    write_machine('rolling_mill', mill_tex, mill_frame(), roller_elements(0.0) + roller_elements(ROLLER_GAP), 'rolling_mill_roller',
                  "holeydigsite:block/rolling_mill_roller")
    # rolling_mill_roller.json holds one roller only (the renderer places it twice); the idle block model shows both
    write_json(os.path.join(ASSETS, 'models/block/rolling_mill_roller.json'), {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout",
        "textures": {"particle": "holeydigsite:block/rolling_mill_roller", "roller": "holeydigsite:block/rolling_mill_roller"},
        "elements": roller_elements(0.0)})
    write_json(os.path.join(ASSETS, 'blockstates/rolling_mill.json'), blockstate('rolling_mill', [None]))

    press_tex = machine_tex('press', ['hammer'])
    write_machine('press', press_tex, press_frame(), hammer_elements(), 'press_hammer', "holeydigsite:block/press_hammer")
    write_json(os.path.join(ASSETS, 'blockstates/press.json'), blockstate('press', ['nails', 'bolts']))

    for item in ['folkiron_plate', 'goldchro_plate', 'silvane_plate', 'orchremia_plate', 'folkiron_nail', 'folkiron_bolt']:
        write_json(os.path.join(ASSETS, f'models/item/{item}.json'), {
            "parent": "minecraft:item/generated", "textures": {"layer0": f"holeydigsite:item/{item}"}})


def make_preview_sheet():
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    import make_long_sluice as mls

    def resolve_texture(ref):
        clean = ref.replace("holeydigsite:", "")
        p = os.path.join(ASSETS, "textures", clean + ".png")
        if os.path.exists(p):
            return Image.open(p).convert("RGBA")
        base = clean.split("/")[-1]
        for sub in ["block", "item"]:
            p2 = os.path.join(ASSETS, "textures", sub, base + ".png")
            if os.path.exists(p2):
                return Image.open(p2).convert("RGBA")
        raise FileNotFoundError(f"Cannot find texture for {ref}")

    mls.tex_image = lambda name, skin=None: resolve_texture(name.replace("|", "/"))

    def model(name):
        with open(os.path.join(ASSETS, f'models/block/{name}.json'), encoding='utf-8') as f:
            return json.load(f)

    def part(m, dz=0):
        return (m["elements"], {k: v.replace("/", "|") for k, v in m["textures"].items()}, 0, dz)

    belt = model('clump_belt')
    belt_tex = {k: v.replace("/", "|") for k, v in belt["textures"].items()}
    infeed = (belt["elements"], belt_tex, 0, 16)
    outfeed = (belt["elements"], belt_tex, 0, -16)
    cam_side = (2.2, 0.22, 0.001)
    cam_3q = (1.35, 0.75, -1.25)
    r_size = (560, 260)
    centre = (8, 16, 8)

    sheet = Image.new("RGB", (1580, 1030), (28, 30, 34))
    draw = ImageDraw.Draw(sheet)
    draw.rectangle([(0, 0), (1580, 60)], fill=(20, 22, 26))
    draw.text((25, 14), "Holey Digsite - Workshop machines (Rolling Mill, Press) next to the Sawmill", fill=(235, 238, 245))
    draw.text((25, 34), "Each between two Clump Belts: side view and 3/4 view. Moving parts shown at rest.", fill=(160, 175, 195))

    rows = [
        ("Rolling Mill", 'rolling_mill', ["Ingot in from the belt behind,", "plate out onto the belt in front.", "Two rollers turn against each other.",
                                          "Same housing, wood and gold trim", "as the Sawmill and Gem Cutter."], 70),
        ("Press", 'press', ["Hammer head drops and lifts.", "Sneak with an empty hand: Nails / Bolts.", "Steel anvil plate on the deck.",
                            "Same housing, wood and gold trim", "as the Sawmill and Gem Cutter."], 340),
        ("Sawmill (comparison)", 'sawmill', ["Phase 36 machine, same belt height", "and housing.", "", "", ""], 610),
    ]
    for title, name, notes, row_y in rows:
        draw.rectangle([(20, row_y), (1560, row_y + 270)], fill=(34, 38, 44), outline=(55, 62, 72), width=1)
        draw.rectangle([(20, row_y), (350, row_y + 270)], fill=(28, 31, 36))
        draw.text((35, row_y + 12), title, fill=(240, 210, 110))
        for i, line in enumerate(notes):
            draw.text((35, row_y + 36 + i * 24), line, fill=(185, 195, 210))
        assembly = [outfeed, part(model(name)), infeed]
        r1 = mls.render(assembly, cam_side, scale=5.0, size=r_size, centre=centre)
        sheet.paste(r1, (370, row_y + 5), r1)
        draw.text((375, row_y + 250), "SIDE VIEW: belt in (right) -> machine -> belt out (left)", fill=(140, 160, 180))
        r2 = mls.render(assembly, cam_3q, scale=4.2, size=r_size, centre=centre)
        sheet.paste(r2, (970, row_y + 5), r2)
        draw.text((975, row_y + 250), "3/4 VIEW", fill=(140, 160, 180))

    # the parts, enlarged
    row_y = 895
    draw.rectangle([(20, row_y), (1560, row_y + 115)], fill=(34, 38, 44), outline=(55, 62, 72), width=1)
    draw.text((35, row_y + 12), "Parts", fill=(240, 210, 110))
    x = 370
    for item in ['folkiron_plate', 'goldchro_plate', 'silvane_plate', 'orchremia_plate', 'folkiron_nail', 'folkiron_bolt']:
        img = Image.open(os.path.join(ITEM_TEX, item + '.png')).convert('RGBA').resize((80, 80), Image.NEAREST)
        sheet.paste(img, (x, row_y + 12), img)
        draw.text((x, row_y + 96), item, fill=(160, 175, 195))
        x += 190
    out = os.path.join(PREVIEW_DIR, 'workshop.png')
    sheet.save(out)
    print(f"Wrote {out} {sheet.size}")


def main():
    make_machine_textures()
    make_item_textures()
    make_models()
    if '--no-preview' not in sys.argv:
        make_preview_sheet()
    print("Workshop assets written")


if __name__ == '__main__':
    main()
