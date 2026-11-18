#!/usr/bin/env python3
"""
FPS bench: runs the real client with devtests/FpsBench.java, which builds a big factory in a void world and times
frames for every graphics mode and camera view. Writes docs/perf/<mod version>.md (and .json).

Usage:
  python tools/fps_bench.py                     bench this checkout
  python tools/fps_bench.py --label master      name the run (file docs/perf/<label>.md)
  python tools/fps_bench.py --compare a.json    add a column comparing with an earlier run
  python tools/fps_bench.py --atlas-only        only time the block atlas animations (title screen, quick)
  python tools/fps_bench.py --jfr               also record a Flight Recorder profile to run-bench/bench.jfr

Opens a game window and uses the GPU. Only run it when asked to.
"""
import argparse
import json
import os
import subprocess
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RUN_DIR = os.path.join(ROOT, "run-bench")
OUT_DIR = os.path.join(ROOT, "docs", "perf")

OPTIONS = """version:3955
renderDistance:12
simulationDistance:12
enableVsync:false
maxFps:260
renderClouds:"false"
tutorialStep:"none"
onboardAccessibility:false
pauseOnLostFocus:false
narrator:0
soundCategory_master:0.0
"""


def client_pids():
    key = os.path.join(ROOT, "build", "moddev").replace("'", "''")
    cmd = ("Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | "
           "Where-Object { $_.CommandLine -like '*%s*' } | ForEach-Object { $_.ProcessId }" % key)
    out = subprocess.run(["powershell", "-NoProfile", "-Command", cmd], capture_output=True, text=True).stdout
    return {int(x) for x in out.split() if x.isdigit()}


def run_client(limit, jfr=False):
    before = client_pids()
    proc = subprocess.Popen([os.path.join(ROOT, "gradlew.bat"), "runClient", "-PfpsBench=1"] + (["-PbenchJfr=1"] if jfr else []), cwd=ROOT)
    deadline = time.time() + limit
    code = -1
    try:
        while time.time() < deadline:
            if proc.poll() is not None:
                code = proc.returncode
                break
            time.sleep(2)
        else:
            print("time limit of %d s reached, stopping the client" % limit, file=sys.stderr)
    finally:
        if proc.poll() is None:
            subprocess.run(["taskkill", "/F", "/T", "/PID", str(proc.pid)], capture_output=True)
        for pid in client_pids() - before:
            subprocess.run(["taskkill", "/F", "/T", "/PID", str(pid)], capture_output=True)
    return code


def table(data, compare=None):
    old = {}
    if compare:
        for r in compare["results"]:
            old[r["view"]] = r if r["mode"] in ("default", "NORMAL") else old.get(r["view"], r)
    lines = ["| Mode | View | Avg FPS | 1% low FPS | Avg ms | p99 ms | Client tick ms (max) | Server mspt | Potato pack |" + (" vs %s FPS |" % compare["label"] if compare else ""),
             "|---|---|---|---|---|---|---|---|---|" + ("---|" if compare else "")]
    for r in data["results"]:
        row = "| %s | %s | %s | %s | %s | %s | %s (%s) | %s | %s |" % (r["mode"], r["view"], r.get("avg_fps"), r.get("low1_fps"),
                                                       r.get("avg_ms"), r.get("p99_ms"), r.get("client_tick_ms"),
                                                       r.get("client_tick_max_ms"), r.get("server_mspt"),
                                                       "on" if r.get("potato_pack") else "-")
        if compare:
            o = old.get(r["view"])
            row += " %s |" % (o.get("avg_fps") if o else "-")
        lines.append(row)
    return "\n".join(lines)


def main():
    ap = argparse.ArgumentParser(description="FPS bench")
    ap.add_argument("--label", help="name for this run (default: the mod version)")
    ap.add_argument("--compare", help="earlier bench json to compare with")
    ap.add_argument("--timeout", type=int, default=900)
    ap.add_argument("--jfr", action="store_true", help="record a Flight Recorder profile to run-bench/bench.jfr")
    ap.add_argument("--atlas-only", action="store_true", help="only time the block atlas animations at the title screen")
    args = ap.parse_args()

    os.makedirs(RUN_DIR, exist_ok=True)
    os.makedirs(OUT_DIR, exist_ok=True)
    result = os.path.join(RUN_DIR, "bench_result.json")
    if os.path.isfile(result):
        os.remove(result)
    with open(os.path.join(RUN_DIR, "options.txt"), "w", encoding="utf-8", newline="\n") as f:
        f.write(OPTIONS)
    code = run_client(args.timeout, args.jfr)
    if not os.path.isfile(result):
        print("no bench_result.json, the run did not finish (exit code %d)" % code, file=sys.stderr)
        return 1
    with open(result, encoding="utf-8") as f:
        data = json.load(f)
    if args.atlas_only:
        print("block atlas animations: %s ms per client tick" % data.get("block_atlas_animation_ms_per_tick"))
        return 0
    label = args.label or data.get("version", "unknown")
    data["label"] = label
    compare = None
    if args.compare:
        with open(args.compare, encoding="utf-8") as f:
            compare = json.load(f)
    with open(os.path.join(OUT_DIR, label + ".json"), "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
    md = ["# FPS bench %s" % label, "",
          "GPU: %s  " % data.get("gpu"), "CPU: %s  " % data.get("cpu"),
          "Window %s, render distance 12, vsync off. Factory: %d belts in loops (always moving), %d belts backed up, "
          "12 drills, 12 sluices with full trays, 12 pads." % (data.get("window"), data.get("belts_in_loops", 0), data.get("belts_blocked", 0)),
          "Block atlas animations: %s ms per client tick." % data.get("block_atlas_animation_ms_per_tick"),
          "", table(data, compare), ""]
    if data.get("error"):
        md += ["Error: %s" % data["error"], ""]
    target = os.path.join(OUT_DIR, label + ".md")
    with open(target, "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(md))
    print("\n".join(md))
    print("wrote", target)
    return 1 if data.get("error") else 0


if __name__ == "__main__":
    sys.exit(main())
