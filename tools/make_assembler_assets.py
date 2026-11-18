"""Assembler: the water-powered machine that builds the decor blocks from parts.

Writes the textures, block models, blockstate, loot table and item model of the Assembler and the preview sheet
docs/preview/assembler/assembler.png (rendered offline, no game needed). The housing is drawn with the helpers of
make_phase37_assets.py so it matches the Press and the Rolling Mill.

    python tools/make_assembler_assets.py
    python tools/make_assembler_assets.py --no-preview
"""
import json
import os
import sys

from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, 'tools'))
import make_phase37_assets as w  # noqa: E402

ASSETS = w.ASSETS
BLOCK_TEX = w.BLOCK_TEX
PREVIEW_DIR = os.path.join(ROOT, "docs/preview/assembler")
MODES = ['riveted_plate', 'riveted_plate_slab', 'bolted_beam', 'studded_crate']

IRON, STEEL, GOLD, WOOD = w.IRON, w.STEEL, w.GOLD, w.WOOD


def assembly_top():
    """Belt deck with a wooden work plate in the middle, riveted at the corners."""
    img = w.make_belt_deck_top()
    for y in range(3, 13):
        for x in range(3, 13):
            edge = x in (3, 12) or y in (3, 12)
            img.putpixel((x, y), IRON[0] if edge else WOOD[(x // 2 + y) % 3])
    for x, y in [(4, 4), (11, 4), (4, 11), (11, 11)]:
        img.putpixel((x, y), STEEL[4])
    return img


def arm_texture():
    img = Image.new('RGBA', (16, 16), IRON[2])
    for y in range(16):
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                c = IRON[0]
            elif y in (3, 12):
                c = GOLD[1] if x % 2 == 0 else GOLD[0]
            elif y > 12:
                c = STEEL[2] if x % 2 == 0 else STEEL[1]
            else:
                c = IRON[3] if (x + 2 * y) % 5 == 0 else IRON[2]
            img.putpixel((x, y), c)
    return img


def make_textures():
    side = w.make_wood_and_iron_side(open_top_stanchion=False)
    for x in range(16):
        side.putpixel((x, 0), STEEL[1] if x % 2 == 0 else IRON[0])
        side.putpixel((x, 1), STEEL[3] if x % 3 != 0 else STEEL[2])
    front = w.make_end_housing(with_hub=False)
    for x in range(16):
        front.putpixel((x, 0), STEEL[1] if x % 2 == 0 else IRON[0])
        front.putpixel((x, 1), STEEL[3] if x % 3 != 0 else STEEL[2])
    # two gold studs on the housing ends tell it from the Press at a glance
    for sx in (4, 11):
        for sy in (6, 9):
            front.putpixel((sx, sy), GOLD[2])
    w.save(side, os.path.join(BLOCK_TEX, 'assembler_side.png'))
    w.save(assembly_top(), os.path.join(BLOCK_TEX, 'assembler_top.png'))
    w.save(front, os.path.join(BLOCK_TEX, 'assembler_front.png'))
    w.save(front.copy(), os.path.join(BLOCK_TEX, 'assembler_back.png'))
    w.save(w.make_iron_housing_base(), os.path.join(BLOCK_TEX, 'assembler_bottom.png'))
    w.save(w.frame_plate(), os.path.join(BLOCK_TEX, 'assembler_frame.png'))
    w.save(arm_texture(), os.path.join(BLOCK_TEX, 'assembler_arm.png'))


def arm_box(frm, to):
    x1, y1, z1 = frm
    x2, y2, z2 = to
    h = y2 - y1
    return w.box(frm, to, {
        "up": ("#arm", [x1, z1, x2, z2], None), "down": ("#arm", [x1, z1, x2, z2], None),
        "north": ("#arm", [x1, 0, x2, h], None), "south": ("#arm", [x1, 0, x2, h], None),
        "west": ("#arm", [z1, 0, z2, h], None), "east": ("#arm", [z1, 0, z2, h], None)})


def frame_elements():
    """Housing, four posts and a rail along each side. The arm runs between the rails."""
    els = w.machine_body()
    els.append(w.box([4, 16, 4], [12, 17, 12], w.all_faces("#top", [4, 16, 4], [12, 17, 12])))
    for x0 in (1, 13):
        for z0 in (2, 12):
            els.append(w.box([x0, 16, z0], [x0 + 2, 26, z0 + 2], w.all_faces("#frame", [x0, 16, z0], [x0 + 2, 26, z0 + 2])))
        els.append(w.box([x0, 26, 2], [x0 + 2, 28, 14], w.all_faces("#frame", [x0, 26, 2], [x0 + 2, 28, 14])))
    return els


def arm_elements():
    """A crossbar over the deck with a head and two clamp jaws hanging from it."""
    return [
        arm_box([3, 25, 6], [13, 27.5, 10]),
        arm_box([6, 22, 6.5], [10, 25, 9.5]),
        arm_box([5.5, 17.5, 7], [7, 22, 9]),
        arm_box([9, 17.5, 7], [10.5, 22, 9]),
    ]


def make_models():
    tex = w.machine_tex('assembler', ['arm'])
    frame = frame_elements()
    arm = arm_elements()
    w.write_json(os.path.join(ASSETS, 'models/block/assembler_arm.json'), {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout",
        "textures": {"particle": "holeydigsite:block/assembler_arm", "arm": "holeydigsite:block/assembler_arm"},
        "elements": arm})
    w.write_json(os.path.join(ASSETS, 'models/block/assembler_working.json'), {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": tex, "elements": frame})
    w.write_json(os.path.join(ASSETS, 'models/block/assembler.json'), {
        "parent": "minecraft:block/block", "render_type": "minecraft:cutout", "textures": tex, "elements": frame + arm})
    w.write_json(os.path.join(ASSETS, 'models/item/assembler.json'), {
        "parent": "holeydigsite:block/assembler", "display": w.ITEM_DISPLAY})
    w.write_json(os.path.join(ASSETS, 'blockstates/assembler.json'), w.blockstate('assembler', MODES))
    w.write_json(os.path.join(w.DATA, 'loot_table/blocks/assembler.json'), w.loot_table('assembler'))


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

    def part(m):
        return (m["elements"], {k: v.replace("/", "|") for k, v in m["textures"].items()}, 0, 0)

    belt = model('clump_belt')
    belt_tex = {k: v.replace("/", "|") for k, v in belt["textures"].items()}
    infeed = (belt["elements"], belt_tex, 0, 16)
    outfeed = (belt["elements"], belt_tex, 0, -16)
    cam_side = (2.2, 0.22, 0.001)
    cam_3q = (1.35, 0.75, -1.25)
    r_size = (560, 260)
    centre = (8, 16, 8)

    sheet = Image.new("RGB", (1580, 600), (28, 30, 34))
    draw = ImageDraw.Draw(sheet)
    draw.rectangle([(0, 0), (1580, 60)], fill=(20, 22, 26))
    draw.text((25, 14), "Holey Digsite - Assembler next to the Press", fill=(235, 238, 245))
    draw.text((25, 34), "Each between two Clump Belts: side view and 3/4 view. The arm is shown at rest.", fill=(160, 175, 195))
    rows = [
        ("Assembler", 'assembler', ["Parts in from the belt behind,", "decor block out onto the belt in front.",
                                    "The arm slides and the clamp dips.", "Sneak with an empty hand: next block.",
                                    "Same housing as the Press."], 70),
        ("Press (comparison)", 'press', ["Same belt height and housing.", "", "", "", ""], 340),
    ]
    for title, name, notes, row_y in rows:
        draw.rectangle([(20, row_y), (1560, row_y + 255)], fill=(34, 38, 44), outline=(55, 62, 72), width=1)
        draw.rectangle([(20, row_y), (350, row_y + 255)], fill=(28, 31, 36))
        draw.text((35, row_y + 12), title, fill=(240, 210, 110))
        for i, line in enumerate(notes):
            draw.text((35, row_y + 36 + i * 24), line, fill=(185, 195, 210))
        assembly = [outfeed, part(model(name)), infeed]
        r1 = mls.render(assembly, cam_side, scale=5.0, size=r_size, centre=centre)
        sheet.paste(r1, (370, row_y + 5), r1)
        draw.text((375, row_y + 238), "SIDE VIEW: belt in (right), machine, belt out (left)", fill=(140, 160, 180))
        r2 = mls.render(assembly, cam_3q, scale=4.2, size=r_size, centre=centre)
        sheet.paste(r2, (970, row_y + 5), r2)
        draw.text((975, row_y + 238), "3/4 VIEW", fill=(140, 160, 180))
    out = os.path.join(PREVIEW_DIR, 'assembler.png')
    sheet.save(out)
    print(f"Wrote {out} {sheet.size}")


def main():
    make_textures()
    make_models()
    if '--no-preview' not in sys.argv:
        make_preview_sheet()
    print("Assembler assets written")


if __name__ == '__main__':
    main()
