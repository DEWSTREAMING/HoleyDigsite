"""Folkiron decor blocks: Riveted Plate (and slab), Bolted Beam, Studded Crate.

Writes the textures, models, blockstates, loot tables and the preview sheet
docs/preview/polish/decor.png (rendered offline). Names and the creative tab are edited by hand.

    python tools/make_decor_assets.py
    python tools/make_decor_assets.py --no-preview
"""
import json
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, 'tools'))
RES = os.path.join(ROOT, "src/main/resources")
ASSETS = os.path.join(RES, "assets/holeydigsite")
DATA = os.path.join(RES, "data/holeydigsite")
BLOCK_TEX = os.path.join(ASSETS, "textures/block")
PREVIEW_DIR = os.path.join(ROOT, "docs/preview/polish")

IRON = [(38, 38, 42, 255), (58, 59, 64, 255), (82, 83, 89, 255), (112, 113, 120, 255), (146, 147, 154, 255)]
STEEL4 = (214, 217, 224, 255)
GOLD = [(120, 84, 20, 255), (196, 150, 40, 255), (240, 204, 92, 255)]
WOOD = [(70, 46, 26, 255), (92, 62, 34, 255), (114, 78, 42, 255), (134, 94, 52, 255)]


def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(obj, f, indent=2)
        f.write('\n')


def rect(img, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            img.putpixel((x, y), c)


def rivet(img, x, y):
    img.putpixel((x, y), STEEL4)
    img.putpixel((x + 1, y), IRON[3])
    img.putpixel((x, y + 1), IRON[3])
    img.putpixel((x + 1, y + 1), IRON[0])


def plate_tex():
    img = Image.new('RGBA', (16, 16), IRON[2])
    for ox in (0, 8):
        for oy in (0, 8):
            rect(img, ox, oy, ox + 7, oy, IRON[3])
            rect(img, ox, oy, ox, oy + 7, IRON[3])
            rect(img, ox, oy + 7, ox + 7, oy + 7, IRON[0])
            rect(img, ox + 7, oy, ox + 7, oy + 7, IRON[0])
            rivet(img, ox + 1, oy + 1)
            rivet(img, ox + 5, oy + 1)
            rivet(img, ox + 1, oy + 5)
            rivet(img, ox + 5, oy + 5)
            for i in range(3, 5):
                img.putpixel((ox + i, oy + 3), IRON[1])
    return img


def beam_side():
    img = Image.new('RGBA', (16, 16), IRON[2])
    rect(img, 0, 0, 0, 15, IRON[1])
    rect(img, 15, 0, 15, 15, IRON[1])
    rect(img, 1, 0, 1, 15, IRON[3])
    rect(img, 14, 0, 14, 15, IRON[1])
    for y in (0, 1, 14, 15):
        rect(img, 0, y, 15, y, GOLD[1] if y in (0, 15) else GOLD[0])
    for y in (4, 10):
        rect(img, 2, y, 13, y + 1, IRON[1])
        rect(img, 2, y, 13, y, IRON[0])
    for y in (4, 10):
        rivet(img, 3, y)
        rivet(img, 11, y)
    for y in range(2, 14):
        img.putpixel((7, y), IRON[3])
    return img


def beam_end():
    img = Image.new('RGBA', (16, 16), IRON[1])
    rect(img, 0, 0, 15, 0, GOLD[1])
    rect(img, 0, 15, 15, 15, GOLD[0])
    rect(img, 0, 0, 0, 15, GOLD[1])
    rect(img, 15, 0, 15, 15, GOLD[0])
    rect(img, 2, 2, 13, 13, IRON[2])
    rect(img, 3, 3, 12, 12, IRON[1])
    rect(img, 7, 3, 8, 12, IRON[3])
    rect(img, 3, 7, 12, 8, IRON[3])
    for x, y in [(1, 1), (13, 1), (1, 13), (13, 13)]:
        rivet(img, x, y)
    return img


def crate_side():
    img = Image.new('RGBA', (16, 16), WOOD[2])
    for y in range(16):
        shade = WOOD[1] if y % 5 == 0 else (WOOD[3] if y % 5 == 2 else WOOD[2])
        rect(img, 0, y, 15, y, shade)
    for x, y in [(3, 3), (12, 7), (5, 12), (10, 2)]:
        img.putpixel((x, y), WOOD[0])
    rect(img, 0, 0, 15, 2, IRON[2])
    rect(img, 0, 13, 15, 15, IRON[2])
    rect(img, 0, 2, 15, 2, IRON[0])
    rect(img, 0, 13, 15, 13, IRON[3])
    rect(img, 0, 0, 2, 15, IRON[2])
    rect(img, 13, 0, 15, 15, IRON[2])
    rect(img, 0, 0, 15, 0, GOLD[1])
    rect(img, 0, 15, 15, 15, GOLD[0])
    rect(img, 2, 3, 2, 12, IRON[0])
    rect(img, 13, 3, 13, 12, IRON[3])
    for x in (4, 7, 10):
        img.putpixel((x, 1), STEEL4)
        img.putpixel((x, 14), STEEL4)
    for y in (4, 7, 10):
        img.putpixel((1, y), STEEL4)
        img.putpixel((14, y), STEEL4)
    for x, y in [(7, 6), (8, 9)]:
        img.putpixel((x, y), IRON[4])
    return img


def crate_top():
    img = Image.new('RGBA', (16, 16), WOOD[2])
    for x in range(16):
        rect(img, x, 0, x, 15, WOOD[1] if x % 5 == 0 else (WOOD[3] if x % 5 == 2 else WOOD[2]))
    rect(img, 0, 0, 15, 2, IRON[2])
    rect(img, 0, 13, 15, 15, IRON[2])
    rect(img, 0, 0, 2, 15, IRON[2])
    rect(img, 13, 0, 15, 15, IRON[2])
    rect(img, 0, 0, 15, 0, GOLD[1])
    rect(img, 0, 15, 15, 15, GOLD[0])
    rect(img, 0, 0, 0, 15, GOLD[1])
    rect(img, 15, 0, 15, 15, GOLD[0])
    rect(img, 3, 3, 12, 3, IRON[0])
    rect(img, 3, 12, 12, 12, IRON[3])
    for x, y in [(1, 1), (14, 1), (1, 14), (14, 14), (7, 1), (7, 14), (1, 7), (14, 7)]:
        img.putpixel((x, y), STEEL4)
    return img


def cube_elements(top, side, bottom, y1=16):
    v0 = 16 - y1
    return [{"from": [0, 0, 0], "to": [16, y1, 16], "faces": {
        "down": {"texture": "#" + bottom, "uv": [0, 0, 16, 16]},
        "up": {"texture": "#" + top, "uv": [0, 0, 16, 16]},
        "north": {"texture": "#" + side, "uv": [0, v0, 16, 16]},
        "south": {"texture": "#" + side, "uv": [0, v0, 16, 16]},
        "west": {"texture": "#" + side, "uv": [0, v0, 16, 16]},
        "east": {"texture": "#" + side, "uv": [0, v0, 16, 16]}}}]


def drop_self(name, double_gives_two=False):
    entry = {"type": "minecraft:item", "name": "holeydigsite:" + name}
    pool = {"rolls": 1, "bonus_rolls": 0, "entries": [entry]}
    if double_gives_two:
        entry["functions"] = [
            {"function": "minecraft:set_count", "count": 2, "add": False,
             "conditions": [{"condition": "minecraft:block_state_property", "block": "holeydigsite:" + name,
                             "properties": {"type": "double"}}]},
            {"function": "minecraft:explosion_decay"}]
    else:
        pool["conditions"] = [{"condition": "minecraft:survives_explosion"}]
    return {"type": "minecraft:block", "pools": [pool], "random_sequence": "holeydigsite:blocks/" + name}


def write_all():
    def save(img, n):
        img.save(os.path.join(BLOCK_TEX, n + '.png'))

    save(plate_tex(), 'riveted_plate')
    save(beam_side(), 'bolted_beam_side')
    save(beam_end(), 'bolted_beam_end')
    save(crate_side(), 'studded_crate_side')
    save(crate_top(), 'studded_crate_top')

    def bm(n):
        return os.path.join(ASSETS, "models", "block", n + ".json")

    def im(n):
        return os.path.join(ASSETS, "models", "item", n + ".json")

    p = "holeydigsite:block/"
    slab_tex = {"bottom": p + "riveted_plate", "top": p + "riveted_plate", "side": p + "riveted_plate"}
    beam_tex = {"end": p + "bolted_beam_end", "side": p + "bolted_beam_side"}
    write_json(bm('riveted_plate'), {"parent": "minecraft:block/cube_all", "textures": {"all": p + "riveted_plate"}})
    write_json(bm('riveted_plate_slab'), {"parent": "minecraft:block/slab", "textures": slab_tex})
    write_json(bm('riveted_plate_slab_top'), {"parent": "minecraft:block/slab_top", "textures": slab_tex})
    write_json(bm('bolted_beam'), {"parent": "minecraft:block/cube_column", "textures": beam_tex})
    write_json(bm('bolted_beam_horizontal'), {"parent": "minecraft:block/cube_column_horizontal", "textures": beam_tex})
    write_json(bm('studded_crate'), {"parent": "minecraft:block/cube_column", "textures": {
        "end": p + "studded_crate_top", "side": p + "studded_crate_side"}})
    for n in ('riveted_plate', 'riveted_plate_slab', 'bolted_beam', 'studded_crate'):
        write_json(im(n), {"parent": p + n})

    def bs(n):
        return os.path.join(ASSETS, "blockstates", n + ".json")

    write_json(bs('riveted_plate'), {"variants": {"": {"model": p + "riveted_plate"}}})
    write_json(bs('riveted_plate_slab'), {"variants": {
        "type=bottom": {"model": p + "riveted_plate_slab"},
        "type=top": {"model": p + "riveted_plate_slab_top"},
        "type=double": {"model": p + "riveted_plate"}}})
    write_json(bs('bolted_beam'), {"variants": {
        "axis=y": {"model": p + "bolted_beam"},
        "axis=z": {"model": p + "bolted_beam_horizontal", "x": 90},
        "axis=x": {"model": p + "bolted_beam_horizontal", "x": 90, "y": 90}}})
    write_json(bs('studded_crate'), {"variants": {"": {"model": p + "studded_crate"}}})

    def lt(n):
        return os.path.join(DATA, "loot_table", "blocks", n + ".json")

    for n in ('riveted_plate', 'bolted_beam', 'studded_crate'):
        write_json(lt(n), drop_self(n))
    write_json(lt('riveted_plate_slab'), drop_self('riveted_plate_slab', True))


def make_preview():
    import make_long_sluice as mls
    os.makedirs(PREVIEW_DIR, exist_ok=True)
    mls.tex_image = lambda name, skin=None: Image.open(os.path.join(BLOCK_TEX, name.split("|")[-1] + ".png")).convert("RGBA")

    def cube(top, side, bottom=None, y1=16):
        return (cube_elements("t", "s", "b", y1), {"t": "block|" + top, "s": "block|" + side, "b": "block|" + (bottom or top)}, 0, 0)

    items = [
        ("Riveted Plate", [cube("riveted_plate", "riveted_plate")]),
        ("Riveted Plate Slab", [cube("riveted_plate", "riveted_plate", None, 8)]),
        ("Bolted Beam", [cube("bolted_beam_end", "bolted_beam_side")]),
        ("Studded Crate", [cube("studded_crate_top", "studded_crate_side")]),
        ("Sandstone Lamp (existing)", [cube("sandstone_lamp", "sandstone_lamp")]),
        ("River Stone Lamp (existing)", [cube("river_stone_lamp", "river_stone_lamp")]),
    ]
    sheet = Image.new("RGB", (1260, 640), (28, 30, 34))
    draw = ImageDraw.Draw(sheet)
    draw.rectangle([(0, 0), (1260, 50)], fill=(20, 22, 26))
    draw.text((25, 16), "Holey Digsite - Folkiron decor blocks next to existing decor", fill=(235, 238, 245))
    for i, (title, parts) in enumerate(items):
        col, row = i % 3, i // 3
        x, y = 20 + col * 410, 70 + row * 280
        draw.rectangle([(x, y), (x + 395, y + 265)], fill=(34, 38, 44), outline=(55, 62, 72))
        img = mls.render(parts, (1.35, 0.75, -1.25), scale=9.0, size=(380, 220), centre=(8, 6, 8))
        sheet.paste(img, (x + 8, y + 5), img)
        draw.text((x + 12, y + 242), title, fill=(240, 210, 110))
    out = os.path.join(PREVIEW_DIR, 'decor.png')
    sheet.save(out)
    print("Wrote", out)


if __name__ == '__main__':
    write_all()
    if '--no-preview' not in sys.argv:
        make_preview()
    print("Decor assets written")
