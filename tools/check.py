"""
The gate: every check a branch must pass, in one command. Stops at the first step that fails.

Usage: python tools/check.py                 everything: static checks, full GameTest suite, release build
       python tools/check.py --quick         static checks only (a few seconds, no Gradle); use this while working
       python tools/check.py --tests A,B     only these test classes instead of the full suite
       python tools/check.py --headless      also run the headless pack check at the end (about 10 more minutes)

Steps, in order:
  data      tools/check_data.py           ids, lang keys, models, textures, skins, crate pools, shop slots, generator owners
  tiers     tools/make_tiers.py --check   generated tier files match the tier data
  models    tools/check_models.py         model elements the game would refuse
  style     tools/check_style.py          writing rules: tool names, symbols, player text, new comments, commit messages
  economy   java tools/EconomySim.java    every balance target, read from the data files
  tests     tools/run_tests.py            GameTests (run/mods must be empty)
  build     gradlew.bat build             release jar (fails by itself if a test class or empty*.nbt is in it)
  handoff   tools/check_handoff.py --static   files and tests named in docs/HANDOFF.md exist (full run only)
  headless  tools/run_headless.py         only with --headless

One line per step, then "GATE: PASS" or "GATE: FAIL (<step>)". A --quick or --tests run that passes says so on the last
line, because it is not the full gate. Exit code 0 only on pass. Each step's full output is kept in build/gate/<step>.log
(the GameTest log is build/gametest.log as always). The result of the last run is kept in build/gate/last.json;
tools/check_handoff.py reads it.
"""

import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TOOLS = os.path.join(ROOT, "tools")
LOGS = os.path.join(ROOT, "build", "gate")
RUN_MODS = os.path.join(ROOT, "run", "mods")
last_output = [""]


def last_match(pattern, text, default="done"):
    found = re.findall(pattern, text)
    return found[-1] if found else default


def last_line(text):
    lines = [line.strip() for line in text.splitlines() if line.strip()]
    return lines[-1] if lines else "no output"


def run(step, cmd):
    """Runs one step, keeps its output in build/gate/<step>.log, returns (exit code, output)."""
    os.makedirs(LOGS, exist_ok=True)
    proc = subprocess.run(cmd, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                          text=True, encoding="utf-8", errors="replace")
    with open(os.path.join(LOGS, step + ".log"), "w", encoding="utf-8") as log:
        log.write(proc.stdout)
    last_output[0] = proc.stdout
    return proc.returncode, proc.stdout


def py(script, *args):
    return [sys.executable, os.path.join(TOOLS, script)] + list(args)


def mods_in_run():
    return sorted(os.listdir(RUN_MODS)) if os.path.isdir(RUN_MODS) else []


def step_data():
    code, out = run("data", py("check_data.py"))
    ok, text = code == 0, last_match(r"(\d+ errors, \d+ warnings)", out, last_line(out))
    # the Potato and Cinematic texture packs copy animation settings, so they go stale when textures change
    pcode, pout = run("potato_pack", py("make_potato_pack.py", "--check"))
    if pcode != 0:
        return False, text + ", " + last_line(pout)
    ccode, cout = run("cinematic_pack", py("make_cinematic_pack.py", "--check"))
    if ccode != 0:
        return False, text + ", " + last_line(cout)
    return ok, text


def step_tiers():
    code, out = run("tiers", py("make_tiers.py", "--check"))
    return code == 0, last_line(out).replace("make_tiers: ", "")


def step_models():
    code, out = run("models", py("check_models.py"))
    return code == 0, last_line(out)


def step_style():
    code, out = run("style", py("check_style.py"))
    return code == 0, last_line(out).replace("check_style: ", "")


def step_economy():
    if not os.path.isfile(os.path.join(TOOLS, "world_snbt", "report.json")):
        return False, ("tools/world_snbt/report.json is missing: copy tools/world_snbt from the main folder "
                       "or run python tools/make_world.py")
    code, out = run("economy", ["java", os.path.join(TOOLS, "EconomySim.java")])
    tags = re.findall(r"\[([A-Z][A-Z ]+)\]", out)
    missed = [t for t in tags if t != "OK"]
    if not tags:
        return False, "the sim did not run"
    if code != 0 or missed:
        return False, str(len(missed)) + " of " + str(len(tags)) + " targets missed"
    return True, str(len(tags)) + " targets met"


def step_handoff():
    code, out = run("handoff", py("check_handoff.py", "--static"))
    return code == 0, last_line(out).replace("check_handoff: ", "")


def git(*args):
    return subprocess.run(["git"] + list(args), cwd=ROOT, stdout=subprocess.PIPE).stdout.decode("utf-8", "replace")


def fingerprint():
    """One hash for everything in the project except docs, committed or not."""
    scope = ["--", ".", ":!docs", ":!*.md"]
    digest = hashlib.sha1((git("ls-files", "-s", *scope) + git("diff", "HEAD", *scope)).encode("utf-8"))
    for path in sorted(git("ls-files", "--others", "--exclude-standard", *scope).splitlines()):
        digest.update(path.encode("utf-8"))
        with open(os.path.join(ROOT, path), "rb") as f:
            digest.update(f.read())
    return digest.hexdigest()


def keep_record(result, mode, failed, facts):
    if mode != "full":
        return
    record = {"result": result, "mode": mode, "failed": failed, "time": time.strftime("%Y-%m-%d %H:%M"),
              "commit": git("rev-parse", "HEAD").strip(), "branch": git("branch", "--show-current").strip(),
              "files": fingerprint()}
    record.update(facts)
    os.makedirs(LOGS, exist_ok=True)
    with open(os.path.join(LOGS, "last.json"), "w", encoding="utf-8") as f:
        json.dump(record, f, indent=1)


def step_tests(classes):
    found = mods_in_run()
    if found:
        return False, "run/mods must be empty, found: " + ", ".join(found) + " (nothing was deleted)"
    code, out = run("tests", py("run_tests.py", *classes))
    passed = re.search(r"PASS: (\d+) tests", out)
    if code == 0 and passed:
        return True, passed.group(1) + " tests passed" + (" (" + ", ".join(classes) + " only)" if classes else "")
    failed = last_match(r"(\d+ required tests failed|\d+ tests? failed)", out, last_line(out))
    return False, failed + ", see build/gametest.log"


def step_build():
    started = time.time()
    code, out = run("build", [os.path.join(ROOT, "gradlew.bat"), "build"])
    if code != 0:
        return False, last_match(r"(What went wrong:\s*\n.*)", out, "gradle exit " + str(code)).replace("\n", " ")
    with open(os.path.join(ROOT, "gradle.properties"), encoding="utf-8") as f:
        version = re.search(r"^mod_version\s*=\s*(\S+)", f.read(), re.M).group(1)
    jar = os.path.join(ROOT, "build", "libs", "holeydigsite-" + version + ".jar")
    if not os.path.isfile(jar):
        return False, "build finished but build/libs/" + os.path.basename(jar) + " is missing"
    fresh = "" if os.path.getmtime(jar) >= started else ", unchanged since the last build"
    return True, os.path.basename(jar) + ", " + format(os.path.getsize(jar), ",") + " bytes" + fresh


def step_headless():
    found = mods_in_run()
    if found:
        return False, "run/mods must be empty, found: " + ", ".join(found) + " (nothing was deleted)"
    code, out = run("headless", py("run_headless.py"))
    done = re.findall(r"HOLEYTEST DONE pass=(\d+) fail=(\d+)", out)
    left = mods_in_run()
    if left:
        return False, "the run left jars in run/mods: " + ", ".join(left)
    if code != 0 or len(done) < 2:
        return False, "expected two finished passes, got " + str(len(done)) + ", see run/headless_pass1.log and 2"
    text = " + ".join(p + "/" + str(int(p) + int(f)) for p, f in done)
    return all(f == "0" for _, f in done), text + " checks passed"


def main():
    ap = argparse.ArgumentParser(description="Run every check a branch must pass. Stops at the first failure.")
    ap.add_argument("--quick", action="store_true", help="static checks only, no Gradle")
    ap.add_argument("--tests", default="", help="comma separated test classes to run instead of the full suite")
    ap.add_argument("--headless", action="store_true", help="also run the headless pack check")
    args = ap.parse_args()
    classes = [c for c in args.tests.split(",") if c]
    if args.quick and (classes or args.headless):
        ap.error("--quick runs the static checks only, it cannot be combined with --tests or --headless")

    steps = [("data", step_data), ("tiers", step_tiers), ("models", step_models), ("style", step_style),
             ("economy", step_economy)]
    if not args.quick:
        steps += [("tests", lambda: step_tests(classes)), ("build", step_build)]
    if not args.quick and not classes:
        steps.append(("handoff", step_handoff))
    mode = "quick" if args.quick else "partial" if classes else "full"
    facts = {}
    if args.headless:
        steps.append(("headless", step_headless))

    for name, step in steps:
        started = time.time()
        last_output[0] = ""
        ok, text = step()
        print(("PASS" if ok else "FAIL") + "  " + name.ljust(9) + text + "  [" + str(round(time.time() - started)) + "s]",
              flush=True)
        counted = re.match(r"(\d+) tests passed", text)
        if counted:
            facts["tests"] = int(counted.group(1))
        if not ok:
            keep_record("FAIL", mode, name, facts)
            for line in [x for x in last_output[0].splitlines() if x.strip()][-12:]:
                print("    " + line.rstrip()[:240])
            print("  full output: build/gate/" + name + ".log")
            print("GATE: FAIL (" + name + ")")
            return 1
    keep_record("PASS", mode, "", facts)
    if args.quick:
        print("GATE: PASS (quick: static checks only, tests and build not run)")
    elif classes:
        print("GATE: PASS (partial: only " + ", ".join(classes) + " of the tests)")
    else:
        print("GATE: PASS")
    return 0


if __name__ == "__main__":
    sys.exit(main())
