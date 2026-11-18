#!/usr/bin/env python3
"""
Cinematic textures: the mod's built-in resource pack that the Cinematic graphics setting switches on.

The mirror of make_potato_pack.py. It only holds .mcmeta files that turn interpolate on for animations that step from
frame to frame today and look better blended (water, glow). Belts and drills are left alone: their frames are motion,
not colour, and blending them smears the picture. A pack higher up with just the .mcmeta overrides the animation of the
texture below it. Rerun after textures change.

    python tools/make_cinematic_pack.py           write the pack
    python tools/make_cinematic_pack.py --check   fail if the pack is out of date
"""
import glob
import json
import os
import shutil
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TEX = os.path.join(ROOT, "src/main/resources/assets/holeydigsite/textures")
PACK = os.path.join(ROOT, "src/main/resources/resourcepacks/cinematic")
PACK_META = {"pack": {"pack_format": 34, "description": "Holey Digsite: blended animations for the Cinematic setting"}}
MOTION = ("belt", "drill")


def wanted():
    out = {}
    for meta in sorted(glob.glob(os.path.join(TEX, "**", "*.png.mcmeta"), recursive=True)):
        name = os.path.basename(meta)
        if name.endswith("_s.png.mcmeta") or any(k in name for k in MOTION):
            continue
        with open(meta, encoding="utf-8") as f:
            data = json.load(f)
        anim = data.get("animation")
        if not anim or anim.get("interpolate"):
            continue
        rel = os.path.relpath(meta, os.path.join(ROOT, "src/main/resources")).replace(os.sep, "/")
        out[rel] = json.dumps(dict(data, animation=dict(anim, interpolate=True)), indent=2) + "\n"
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
            print("cinematic pack is out of date, run python tools/make_cinematic_pack.py")
            return 1
        print("cinematic pack up to date, %d animations" % (len(files) - 1))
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
