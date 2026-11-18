"""
Which generator owns which generated file. The declarations are in tools/generators.json.

Usage: python tools/owners.py               every generator and how many files it owns, then the problems
       python tools/owners.py <file> ...    who owns or edits these files (paths from the project folder)
       python tools/owners.py --run [name]  start the generators in a throwaway copy of the project (build/owner_run) and
                                            compare what they write with what they declare. About a minute, needs Pillow.
                                            The real files are never touched.

tools/check_data.py runs the first check on every call (code 'owner'): a file two generators claim, a file one owns and
another edits, a make_*.py that is not listed, a listed script that is gone.
"""

import hashlib
import json
import os
import re
import shutil
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TOOLS = os.path.join(ROOT, "tools")
REGISTRY = os.path.join(TOOLS, "generators.json")
SANDBOX = os.path.join(ROOT, "build", "owner_run")
VARS = {"{assets}": "src/main/resources/assets/holeydigsite", "{data}": "src/main/resources/data/holeydigsite"}
# folders the generators write into; only these are searched and copied
TOPS = ("src/main/resources", "docs/preview", "docs/test-yard", "tools/world_snbt", "tools/skin_previews", "build/logos")


def tier_ids():
    ids = []
    top = os.path.join(ROOT, VARS["{data}"], "tiers")
    for name in sorted(os.listdir(top)) if os.path.isdir(top) else []:
        if name.endswith(".json"):
            try:
                with open(os.path.join(top, name), encoding="utf-8") as f:
                    ids += [t["id"] for t in json.load(f).get("tiers", [])]
            except (ValueError, KeyError, AttributeError):
                pass  # check_data reports the broken file
    return ids


def to_regex(pattern):
    out = ""
    i = 0
    while i < len(pattern):
        if pattern.startswith("**/", i):
            out += "(?:.*/)?"
            i += 3
        elif pattern.startswith("**", i):
            out += ".*"
            i += 2
        elif pattern[i] == "*":
            out += "[^/]*"
            i += 1
        elif pattern[i] == "?":
            out += "[^/]"
            i += 1
        else:
            out += re.escape(pattern[i])
            i += 1
    return out


class Generator:
    def __init__(self, name, spec, tiers):
        self.name = name
        self.spec = spec
        self.patterns = {key: self.expand(spec.get(key, []), tiers) for key in ("outputs", "edits", "exclude")}
        self.regex = {key: re.compile("^(?:" + "|".join(to_regex(p) for p in pats) + ")$") if pats else None
                      for key, pats in self.patterns.items()}

    @staticmethod
    def expand(patterns, tiers):
        out = []
        for p in patterns:
            for var, value in VARS.items():
                p = p.replace(var, value)
            out += [p.replace("{tier}", t) for t in tiers] if "{tier}" in p else [p]
        return out

    def owns(self, path):
        return bool(self.regex["outputs"] and self.regex["outputs"].match(path)
                    and not (self.regex["exclude"] and self.regex["exclude"].match(path)))

    def edits(self, path):
        return bool(self.regex["edits"] and self.regex["edits"].match(path))


def load():
    with open(REGISTRY, encoding="utf-8") as f:
        doc = json.load(f)
    tiers = tier_ids()
    return [Generator(name, spec, tiers) for name, spec in doc["generators"].items()]


def files_under(root):
    out = []
    for top in TOPS:
        for folder, _, names in os.walk(os.path.join(root, top)):
            for name in names:
                out.append(os.path.relpath(os.path.join(folder, name), root).replace(os.sep, "/"))
    return sorted(out)


def problems(gens=None, files=None):
    """(errors, warnings) as lists of (subject, text). Static, reads no generator code."""
    errors, warnings = [], []
    try:
        gens = gens if gens is not None else load()
    except (OSError, ValueError, KeyError, AttributeError, re.error) as e:
        return [("tools/generators.json", "cannot be read: " + str(e))], []
    files = files if files is not None else files_under(ROOT)
    listed = {g.name for g in gens}

    on_disk = {n for n in os.listdir(TOOLS) if n.startswith("make_") and n.endswith(".py")}
    for name in sorted(on_disk - listed):
        errors.append((name, "not listed in tools/generators.json: declare the files it writes, or move it to tools/archive"))
    for name in sorted(listed - on_disk):
        where = "it is in tools/archive, archived scripts are not listed" \
            if os.path.isfile(os.path.join(TOOLS, "archive", name)) else "there is no such script in tools"
        errors.append((name, "listed in tools/generators.json but " + where))

    # the same pattern in two generators is a clash even while no file matches it yet
    seen = {}
    for g in gens:
        for p in g.patterns["outputs"]:
            if p in seen and seen[p] != g.name:
                errors.append((seen[p] + " + " + g.name, "both declare the output " + p))
            seen.setdefault(p, g.name)

    clashes, edited = {}, {}
    matched = {(g.name, key): 0 for g in gens for key in ("outputs", "edits")}
    for path in files:
        owners = [g.name for g in gens if g.owns(path)]
        editors = [g.name for g in gens if g.edits(path)]
        for name in owners:
            matched[(name, "outputs")] += 1
        for name in editors:
            matched[(name, "edits")] += 1
        for i, a in enumerate(owners):
            for b in owners[i + 1:]:
                clashes.setdefault((a, b), []).append(path)
        for a in owners:
            for b in editors:
                if a != b:
                    edited.setdefault((a, b), []).append(path)
    for (a, b), paths in sorted(clashes.items()):
        errors.append((a + " + " + b, "both own " + str(len(paths)) + " file(s), e.g. " + paths[0]
                       + ". Give each file one owner in tools/generators.json"))
    for (a, b), paths in sorted(edited.items()):
        errors.append((a + " + " + b, a + " owns " + str(len(paths)) + " file(s) that " + b + " edits, e.g. " + paths[0]))
    for g in gens:
        if g.patterns["outputs"] and not matched[(g.name, "outputs")] and not g.spec.get("optional")                 and g.spec.get("run", True):
            warnings.append((g.name, "its declared outputs match no file"))
    return errors, warnings


def who(path, gens):
    path = os.path.relpath(os.path.abspath(path), ROOT).replace(os.sep, "/")
    owners = [g.name for g in gens if g.owns(path)]
    editors = [g.name for g in gens if g.edits(path)]
    if not owners and not editors:
        return path + ": no generator (hand-made, or written by an archived script)"
    return path + ": " + ", ".join(["owned by " + n for n in owners] + ["edited by " + n for n in editors])


def digest(path):
    with open(path, "rb") as f:
        data = f.read()
    if not path.endswith((".png", ".nbt")):
        data = data.replace(b"\r\n", b"\n")  # git may check text files out with either line ending
    return hashlib.md5(data).hexdigest()


def stamps(root):
    out = {}
    for path in files_under(root):
        st = os.stat(os.path.join(root, path))
        out[path] = (st.st_mtime_ns, st.st_size)
    extra = os.path.join(root, "tools", "tiers_manifest.json")
    if os.path.isfile(extra):
        out["tools/tiers_manifest.json"] = (os.stat(extra).st_mtime_ns, 0)
    return out


def run_generators(only):
    """Starts each generator in a copy of the project and compares what it writes with its declaration."""
    gens = [g for g in load() if g.spec.get("run", True) and (not only or g.name in only)]
    if os.path.isdir(SANDBOX):
        shutil.rmtree(SANDBOX)
    box = os.path.join(SANDBOX, "mod")
    for top in TOPS[:-1]:
        if os.path.isdir(os.path.join(ROOT, top)):
            shutil.copytree(os.path.join(ROOT, top), os.path.join(box, top))
    for name in os.listdir(TOOLS):
        src = os.path.join(TOOLS, name)
        if os.path.isfile(src):
            shutil.copyfile(src, os.path.join(box, "tools", name))
    os.makedirs(os.path.join(SANDBOX, "pack", "_source", "island"))

    bad = 0
    for g in gens:
        before = stamps(box)
        args = [a.replace("{sandbox}", SANDBOX) for a in g.spec.get("args", [])]
        try:
            proc = subprocess.run([sys.executable, os.path.join("tools", g.name)] + args, cwd=box, stdout=subprocess.PIPE,
                                  stderr=subprocess.STDOUT, text=True, errors="replace", timeout=900)
            code, output = proc.returncode, proc.stdout
        except subprocess.TimeoutExpired:
            code, output = -1, "timed out"
        after = stamps(box)
        written = sorted(p for p in after if after[p] != before.get(p)) + sorted(p for p in before if p not in after)
        undeclared = [p for p in written if not g.owns(p) and not g.edits(p)]
        differs = [p for p in written if p in after
                   and (not os.path.isfile(os.path.join(ROOT, p)) or digest(os.path.join(ROOT, p)) != digest(os.path.join(box, p)))]
        ok = code == 0 and not undeclared
        bad += 0 if ok else 1
        print(("ok    " if ok else "FAIL  ") + g.name.ljust(28) + str(len(written)).rjust(6) + " written, "
              + str(len(undeclared)) + " not declared, " + str(len(differs)) + " differ from the project's files")
        if code != 0:
            print("        exit code " + str(code) + ": " + " ".join(output.strip().splitlines()[-2:])[-300:])
        for p in undeclared[:10]:
            print("        not declared: " + p)
        for p in differs[:10]:
            print("        would change: " + p)
        # put the copy back so the next generator starts from the project's files
        for p in written:
            src, dst = os.path.join(ROOT, p), os.path.join(box, p)
            if os.path.isfile(src):
                os.makedirs(os.path.dirname(dst), exist_ok=True)
                shutil.copyfile(src, dst)
            elif os.path.isfile(dst):
                os.remove(dst)
    print("owners --run: " + str(len(gens)) + " generators started in build/owner_run, " + str(bad) + " failed")
    return 1 if bad else 0


def main():
    args = sys.argv[1:]
    if args and args[0] == "--run":
        return run_generators(args[1:])
    gens = load()
    if args:
        for path in args:
            print(who(path, gens))
        return 0
    files = files_under(ROOT)
    for g in gens:
        print(g.name.ljust(28) + str(sum(g.owns(p) for p in files)).rjust(6) + " owned" + str(sum(g.edits(p) for p in files)).rjust(5)
              + " edited   " + g.spec.get("makes", ""))
    errors, warnings = problems(gens, files)
    for subject, text in warnings:
        print("warning [owner] " + subject + ": " + text)
    for subject, text in errors:
        print("[owner] " + subject + ": " + text)
    print("owners: " + str(len(gens)) + " generators, " + str(len(errors)) + " errors, " + str(len(warnings)) + " warnings")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
