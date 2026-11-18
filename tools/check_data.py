"""
Static check of the mod's data and assets. No game needed, runs in a few seconds.

Usage: python tools/check_data.py            errors only, exit code 1 if there are any
       python tools/check_data.py --warn     also list warnings
       python tools/check_data.py --ids      print the item and block ids it found (to debug the checker)

What it checks:
  json       every .json under resources, tools/yard and tools/shots parses
  ref        every "holeydigsite:..." id in data, assets and yard stations points at something that exists
             (ids in devtests are warnings only)
  item       ids under item-like keys (item, result, rock, clump ...) are real items or blocks
  lang       lang keys named in data and Java exist in en_us.json; data-built keys (skin families, rarities, wears) too
  registry   every item has a name and a model, every block a name, a blockstate and a loot table
  model      blockstates point at models, models at parents and textures that exist
  skin       crate pools name real skins, every skin has its texture set for every wear
  shop       store layout slots have a shop entry
  owner      every tools/make_*.py is listed in tools/generators.json and no file has two generators (tools/owners.py)

Known exceptions go in tools/check_data_allow.txt, one per line: "<code> <subject>  # why".
"""

import json
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import owners  # noqa: E402

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "src", "main", "resources")
DATA = os.path.join(RES, "data", "holeydigsite")
ASSETS = os.path.join(RES, "assets", "holeydigsite")
JAVA = os.path.join(ROOT, "src", "main", "java")
DEVTESTS = os.path.join(ROOT, "devtests")
ALLOW = os.path.join(ROOT, "tools", "check_data_allow.txt")
MOD = "holeydigsite"

ID = re.compile("^#?" + MOD + ":[a-z0-9_./-]+$")
LANG_KEY = re.compile("^[a-z_]+[.]" + MOD + "[.][a-z0-9_.]+$")
JAVA_STRING = re.compile('"([^"]*)"')
REGISTER = re.compile('[.]register[A-Za-z]*[(][ ]*"([a-z0-9_]+)"')
BLOCK_CONST = re.compile('([A-Z0-9_]+)[ ]*=[ ]*BLOCKS[.]register[A-Za-z]*[(][ ]*"([a-z0-9_]+)"')
BLOCK_ITEM = re.compile("registerSimpleBlockItem[(][ ]*ModBlocks[.]([A-Z0-9_]+)")

# keys whose value must be an item or block, not just any known id
ITEM_KEYS = {"item", "rock", "clump", "block", "machine"}

errors = []
warnings = []
allowed = set()


def rel(path):
    return os.path.relpath(path, ROOT).replace(os.sep, "/")


def report(code, subject, text, where="", warn=False):
    if code + " " + subject in allowed:
        return
    line = "[" + code + "] " + subject + ": " + text + ((" (" + where + ")") if where else "")
    target = warnings if warn else errors
    if line not in target:
        target.append(line)


def walk(top, ext):
    for folder, _, names in os.walk(top):
        for name in names:
            if name.endswith(ext):
                yield os.path.join(folder, name)


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


def load(path):
    try:
        return json.loads(read(path))
    except (ValueError, UnicodeDecodeError) as e:
        report("json", rel(path), "does not parse: " + str(e))
        return None


def strings(node, key=None):
    """Every string in a json tree as (key it sits under, value). Dict keys count too, under the key None."""
    if isinstance(node, str):
        yield key, node
    elif isinstance(node, list):
        for v in node:
            yield from strings(v, key)
    elif isinstance(node, dict):
        for k, v in node.items():
            if k == "predicate":
                continue  # item model override properties are registered in client code
            yield None, k
            yield from strings(v, k)


def ids_under(top, ext, prefix=""):
    out = set()
    if os.path.isdir(top):
        for path in walk(top, ext):
            name = os.path.relpath(path, top).replace(os.sep, "/")[: -len(ext)]
            out.add(MOD + ":" + prefix + name)
    return out


def registered():
    """Item and block ids, from the register calls in Java and from the tier files."""
    items, blocks, other, no_loot = set(), set(), set(), set()
    consts = {}
    for path in walk(JAVA, ".java"):
        text = read(path)
        name = os.path.basename(path)
        found = set(REGISTER.findall(text))
        if name == "ModBlocks.java":
            blocks |= found
            consts.update(dict(BLOCK_CONST.findall(text)))
            # blocks registered with noLootTable() (directly or through the rock() helper) drop nothing on purpose
            for part in text.split("public static final")[1:]:
                m = BLOCK_CONST.search(part)
                if m and ("noLootTable()" in part.split(";")[0] or "rock(" in part.split(";")[0]):
                    no_loot.add(m.group(2))
        elif name == "ModItems.java":
            items |= found
        else:
            other |= found
    for const in BLOCK_ITEM.findall(read(os.path.join(JAVA, "com", MOD, "registry", "ModItems.java"))):
        if const in consts:
            items.add(consts[const])
        else:
            report("registry", const, "block item for a block constant the checker could not find", warn=True)
    for path in walk(os.path.join(DATA, "tiers"), ".json"):
        doc = load(path) or {}
        for tier in doc.get("tiers", []) if isinstance(doc, dict) else []:
            items.add(tier["id"])
            if "block" in tier:
                blocks.add(tier["id"])
    return items, blocks, other, no_loot


def main():
    show_warn = "--warn" in sys.argv
    if os.path.isfile(ALLOW):
        for line in read(ALLOW).splitlines():
            line = line.split("#")[0].strip()
            if line:
                allowed.add(" ".join(line.split()))

    items, blocks, other, no_loot = registered()
    if "--ids" in sys.argv:
        print("items:", " ".join(sorted(items)))
        print("blocks:", " ".join(sorted(blocks)))
        return 0
    things = {MOD + ":" + i for i in items | blocks}

    lang = load(os.path.join(ASSETS, "lang", "en_us.json")) or {}

    # everything a "holeydigsite:..." id may point at
    loot = ids_under(os.path.join(DATA, "loot_table"), ".json")
    structures = ids_under(os.path.join(DATA, "structure"), ".nbt")
    advancements = ids_under(os.path.join(DATA, "advancement"), ".json")
    models = ids_under(os.path.join(ASSETS, "models"), ".json")
    textures = ids_under(os.path.join(ASSETS, "textures"), ".png")
    skins = {os.path.basename(p)[:-5] for p in walk(os.path.join(DATA, "skins"), ".json")}
    known = set(things) | loot | structures | advancements | models | textures
    known |= {MOD + ":" + o for o in other}
    for folder in sorted(os.listdir(DATA)):
        top = os.path.join(DATA, folder)
        if not os.path.isdir(top):
            continue
        if folder == "tags":
            for kind in os.listdir(top):
                known |= {"#" + i for i in ids_under(os.path.join(top, kind), ".json")}
        elif folder == MOD:
            for table in os.listdir(top):
                known |= ids_under(os.path.join(top, table), ".json")
        else:
            known |= ids_under(top, ".json")
    # ids that only exist in code (NBT keys, payloads, materials named by a constant) count as defined there
    for path in walk(JAVA, ".java"):
        known |= {v for v in JAVA_STRING.findall(read(path)) if ID.match(v)}
    weights = load(os.path.join(DATA, "data_maps", "item", "resource_weights.json")) or {}
    known |= {v.get("material") for v in weights.get("values", {}).values() if isinstance(v, dict)} - {None}

    def check_tree(doc, where, typed=True):
        for key, value in strings(doc):
            if ID.match(value):
                if value not in known:
                    report("ref", value, "nothing with this id exists", where)
                elif typed and key in ITEM_KEYS and value not in things:
                    report("item", value, "'" + key + "' must be an item or block", where)
            elif key is not None and LANG_KEY.match(value) and value not in lang:
                report("lang", value, "missing in en_us.json", where)

    # data and assets
    docs = {}
    for top in (os.path.join(RES, "data"), os.path.join(RES, "assets")):
        for path in walk(top, ".json"):
            if path.endswith(os.path.join("lang", "en_us.json")):
                continue
            doc = load(path)
            if doc is None:
                continue
            docs[rel(path)] = doc
            check_tree(doc, rel(path), typed=path.startswith(DATA))
    for top in (os.path.join(ROOT, "tools", "yard"), os.path.join(ROOT, "tools", "shots")):
        if os.path.isdir(top):
            for path in walk(top, ".json"):
                doc = load(path)
                if doc is not None:
                    check_tree(doc, rel(path), typed=False)

    # loot table entries and crate rewards are items even though the key is just "name"
    for where, doc in docs.items():
        if "/loot_table/" in where:
            for entry in find_dicts(doc):
                if entry.get("type") == "minecraft:item" and str(entry.get("name", "")).startswith(MOD + ":"):
                    if entry["name"] not in things:
                        report("item", entry["name"], "loot entry is not an item", where)

    # Java: lang keys must exist (a key that is only a prefix needs at least one key under it).
    # Ids in the dev tools (Test Yard chests, photo studio) are checked as warnings: some tests name missing ids on purpose.
    for path in walk(JAVA, ".java"):
        for value in JAVA_STRING.findall(read(path)):
            if LANG_KEY.match(value):
                if value.endswith("."):
                    if not any(k.startswith(value) for k in lang):
                        report("lang", value + "*", "no key starts with this", rel(path))
                elif value not in lang and not any(k.startswith(value + ".") or k.startswith(value + "_") for k in lang):
                    report("lang", value, "missing in en_us.json", rel(path))
    for path in walk(DEVTESTS, ".java"):
        for value in JAVA_STRING.findall(read(path)):
            if ID.match(value) and value not in known and not value.endswith(("/", "_", ".")):
                report("ref", value, "nothing with this id exists", rel(path), warn=True)

    # registry: names, models, blockstates, loot tables
    for i in sorted(items):
        if "item." + MOD + "." + i not in lang and "block." + MOD + "." + i not in lang:
            report("registry", i, "item has no name in en_us.json")
        if MOD + ":item/" + i not in models:
            report("registry", i, "item has no model (models/item/" + i + ".json)")
    blockstates = {os.path.basename(p)[:-5] for p in walk(os.path.join(ASSETS, "blockstates"), ".json")}
    for b in sorted(blocks):
        if "block." + MOD + "." + b not in lang:
            report("registry", b, "block has no name in en_us.json")
        if b not in blockstates:
            report("registry", b, "block has no blockstate file")
        if MOD + ":blocks/" + b not in loot and b not in no_loot:
            report("loot", b, "block has no loot table, so breaking it drops nothing")
    for b in sorted(blockstates - blocks):
        report("registry", b, "blockstate file for a block that is not registered", warn=True)

    # models: parents and textures
    for where, doc in docs.items():
        if "/models/" in where and isinstance(doc, dict):
            parent = doc.get("parent", "")
            if parent.startswith(MOD + ":") and parent not in models:
                report("model", parent, "parent model does not exist", where)
            for value in (doc.get("textures") or {}).values():
                if isinstance(value, str) and value.startswith(MOD + ":") and value not in textures:
                    report("model", value, "texture does not exist", where)
        if "/blockstates/" in where:
            for key, value in strings(doc):
                if key == "model" and value.startswith(MOD + ":") and value not in models:
                    report("model", value, "blockstate points at a missing model", where)

    check_skins(docs, skins, lang)
    check_shop(docs)
    owner_errors, owner_warnings = owners.problems()
    for subject, text in owner_errors:
        report("owner", subject, text)
    for subject, text in owner_warnings:
        report("owner", subject, text, warn=True)

    for line in sorted(errors):
        print(line)
    if show_warn:
        for line in sorted(warnings):
            print("warning " + line)
    print("check_data: " + str(len(docs)) + " files, " + str(len(items)) + " items, " + str(len(blocks)) + " blocks, "
          + str(len(errors)) + " errors, " + str(len(warnings)) + " warnings" + ("" if show_warn or not warnings else " (--warn to list)"))
    return 1 if errors else 0


def find_dicts(node):
    if isinstance(node, dict):
        yield node
        for v in node.values():
            yield from find_dicts(v)
    elif isinstance(node, list):
        for v in node:
            yield from find_dicts(v)


def check_skins(docs, skins, lang):
    skin_root = os.path.join(ASSETS, "textures", "block", "skin")
    rules = docs.get("src/main/resources/data/" + MOD + "/crate_rules.json") or {}
    wears = [w for w in os.listdir(os.path.join(skin_root, "brass")) if os.path.isdir(os.path.join(skin_root, "brass", w))] \
        if os.path.isdir(os.path.join(skin_root, "brass")) else []

    def pngs(folder):
        return {n for n in os.listdir(folder) if n.endswith(".png")} if os.path.isdir(folder) else set()

    by_families = {}
    for where, doc in docs.items():
        if "/data/" + MOD + "/skins/" in where:
            skin = os.path.basename(where)[:-5]
            for family in doc.get("families", []):
                for key in ("skin_family." + MOD + "." + family, "tooltip." + MOD + ".skin_kit.fits." + family):
                    if key not in lang:
                        report("lang", key, "missing in en_us.json (built from a skin's families list)")
            rarity = doc.get("rarity")
            if rarity and "rarity." + MOD + "." + rarity not in lang:
                report("lang", "rarity." + MOD + "." + rarity, "missing in en_us.json", where)
            fresh = pngs(os.path.join(skin_root, skin))
            if not fresh:
                report("skin", skin, "no textures in textures/block/skin/" + skin)
                continue
            by_families.setdefault(tuple(sorted(doc.get("families", []))), {})[skin] = fresh
            for wear in wears:
                if wear == "glow":
                    continue
                worn = pngs(os.path.join(skin_root, skin, wear))
                missing = fresh - worn
                if missing:
                    report("skin", skin + "/" + wear, str(len(missing)) + " textures missing, e.g. " + sorted(missing)[0])
        if "/data/" + MOD + "/crates/" in where:
            for entry in find_dicts(doc.get("pools", {})):
                if "skin" in entry and entry["skin"] not in skins:
                    report("skin", str(entry["skin"]), "crate pool names a skin with no skins/*.json", where)
            for rarity in doc.get("odds", {}):
                if "rarity." + MOD + "." + rarity not in lang:
                    report("lang", "rarity." + MOD + "." + rarity, "missing in en_us.json", where)
    # skins that cover the same families must have the same texture names
    for group in by_families.values():
        everything = set().union(*group.values())
        for skin, have in group.items():
            missing = everything - have
            if missing:
                report("skin", skin, str(len(missing)) + " textures other skins of the same families have, e.g. " + sorted(missing)[0])
    for wear in rules.get("wears", []) if isinstance(rules, dict) else []:
        wid = wear.get("id") if isinstance(wear, dict) else wear
        if wid and "wear." + MOD + "." + wid not in lang:
            report("lang", "wear." + MOD + "." + str(wid), "missing in en_us.json", "crate_rules.json")


def check_shop(docs):
    sold = set()
    for where, doc in docs.items():
        if "/" + MOD + "/shop_items/" in where and isinstance(doc, dict):
            sold.add(doc.get("item"))
    for where, doc in docs.items():
        if "/store_layout/" in where and isinstance(doc, dict):
            for slot, item in (doc.get("slots") or {}).items():
                if isinstance(item, str) and item not in sold:
                    report("shop", item, "slot " + slot + " has no shop_items entry", where)


if __name__ == "__main__":
    sys.exit(main())
