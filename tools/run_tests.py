"""
Run the GameTests and print only the result lines.

Usage: python tools/run_tests.py                 full suite
       python tools/run_tests.py Phase15Tests    only these classes (and the devtest classes they use)
       python tools/run_tests.py --live ...      also compile devtests/live

The tests are compiled straight from devtests/ (the devtest source set in build.gradle), nothing is copied.
Full output goes to build/gametest.log. Exit code 0 only when every required test passed.
"""

import argparse
import os
import re
import shutil
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RUN = os.path.join(ROOT, "run")
LOG = os.path.join(ROOT, "build", "gametest.log")
DEVTESTS = os.path.join(ROOT, "devtests")

RESULT = re.compile(r"required tests|failed at|tests? failed|optional tests|error:|FAILURE:|What went wrong|BUILD (FAILED|SUCCESSFUL)", re.I)
PASSED = re.compile(r"All (\d+) required tests passed")


def main():
    ap = argparse.ArgumentParser(description="Run the GameTests, print only the result lines.")
    ap.add_argument("classes", nargs="*", help="test classes to run, e.g. Phase15Tests (default: all)")
    ap.add_argument("--live", action="store_true", help="also compile devtests/live")
    args = ap.parse_args()

    classes = [c[:-5] if c.endswith(".java") else c for c in args.classes]
    for c in classes:
        if not os.path.isfile(os.path.join(DEVTESTS, c + ".java")):
            print(f"No such test class: devtests/{c}.java", file=sys.stderr)
            return 2

    mods = os.path.join(RUN, "mods")
    if os.path.isdir(mods) and os.listdir(mods):
        print(f"run/mods must be empty, found: {', '.join(sorted(os.listdir(mods)))}", file=sys.stderr)
        return 2
    world = os.path.join(RUN, "world")
    if os.path.isdir(world):
        shutil.rmtree(world)

    cmd = [os.path.join(ROOT, "gradlew.bat"), "runGameTestServer"]
    if classes:
        cmd.append("-PtestOnly=" + ",".join(classes))
    if args.live:
        cmd.append("-PliveTests=1")

    os.makedirs(os.path.dirname(LOG), exist_ok=True)
    passed = None
    with open(LOG, "w", encoding="utf-8", errors="replace") as log:
        proc = subprocess.Popen(cmd, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                                text=True, encoding="utf-8", errors="replace")
        for line in proc.stdout:
            log.write(line)
            if RESULT.search(line):
                print(line.rstrip())
            m = PASSED.search(line)
            if m:
                passed = int(m.group(1))
        code = proc.wait()

    if passed is not None and code == 0:
        print(f"PASS: {passed} tests ({', '.join(classes) if classes else 'full suite'})")
        return 0
    print(f"FAIL (gradle exit {code}), full log: build/gametest.log")
    return 1


if __name__ == "__main__":
    sys.exit(main())
