#!/usr/bin/env python3
"""
Potato textures: the mod's built-in resource pack that the Potato graphics setting switches on.

It only holds .mcmeta files. Black Opal skin textures blend between their frames on the CPU every tick (interpolate);
in this pack the same animations step from frame to frame instead, which costs a fraction of that. A pack higher up
that has just the .mcmeta overrides the animation of the texture below it. Rerun after the skins change.

    python tools/make_potato_pack.py           write the pack
    python tools/make_potato_pack.py --check   fail if the pack is out of date
"""
import glob
import json
import os
import shutil
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX = os.path.join(ROOT, "src/main/resources/assets/holeydigsite/textures")
PACK = os.path.join(ROOT, "src/main/resources/resourcepacks/potato")
PACK_META = {"pack": {"pack_format": 34, "description": "Holey Digsite: lighter skin animations for the Potato setting"}}


def wanted():
    out = {}
    for meta in sorted(glob.glob(os.path.join(TEX, "**", "*.png.mcmeta"), recursive=True)):
        if meta.endswith("_s.png.mcmeta"):
            continue  # spec maps never reach the atlas
        with open(meta, encoding="utf-8") as f:
            data = json.load(f)
        anim = data.get("animation")
        if not anim or not anim.get("interpolate"):
            continue
        anim = dict(anim)
        anim.pop("interpolate")
        rel = os.path.relpath(meta, os.path.join(ROOT, "src/main/resources")).replace(os.sep, "/")
        out[rel] = json.dumps(dict(data, animation=anim), indent=2) + "\n"
    out["pack.mcmeta"] = json.dumps(PACK_META, indent=2) + "\n"
    return out


def current():
    out = {}
    for path in glob.glob(os.path.join(PACK, "**", "*"), recursive=True):
        if os.path.isfile(path):
            rel = os.path.relpath(path, PACK).replace(os.sep, "/")
            with open(path, encoding="utf-8") as f:
                out[rel] = f.read()
    return out


def main():
    files = wanted()
    if "--check" in sys.argv:
        if files != current():
            print("potato pack is out of date, run python tools/make_potato_pack.py")
            return 1
        print("potato pack up to date, %d animations" % (len(files) - 1))
        return 0
    if os.path.isdir(PACK):
        shutil.rmtree(PACK)
    for rel, text in files.items():
        path = os.path.join(PACK, rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            f.write(text)
    print("wrote %d animations to %s" % (len(files) - 1, os.path.relpath(PACK, ROOT)))
    return 0


if __name__ == "__main__":
    sys.exit(main())
