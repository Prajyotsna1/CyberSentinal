#!/usr/bin/env python3
"""Measure synthetic Tiny reads in the installed Guard test APK. No calls or microphone."""
import argparse
import csv
import json
import math
from pathlib import Path
import statistics
import subprocess

BASE = "com.example.scamcallmonitor"
DEADLINE_MS = 2000


def summarize(raw, count, mode):
    lines = raw.splitlines()
    if lines.count("OK (1 test)") != 1:
        raise ValueError("Android benchmark failed or did not finish")
    rows = list(csv.DictReader(line for line in lines if line.startswith("speech,")))

    def group(path, indices=(0,)):
        found = [r for r in rows if r["path"] == path]
        if [int(r["index"]) for r in found] != list(indices):
            raise ValueError(f"Missing or duplicated {path} sample")
        return found

    def p95(values):
        return sorted(values)[math.ceil(len(values) * .95) - 1]

    result = {"mode": mode, "reads_per_path": count}
    if mode == "paired":
        for label in ("verify", "load"):
            result[label + "_ms"] = int(group(label)[0]["wallMs"])
        result["long_ms"] = {r["index"]: int(r["wallMs"]) for r in group("long", (8, 12, 20))}
        result["long_deadline_misses"] = sum(t >= DEADLINE_MS for t in result["long_ms"].values())
    if mode != "file":
        result["prepare_ms"] = int(group("prepare")[0]["wallMs"])
    for label in (("file", "call") if mode == "paired" else (mode,)):
        samples = group(label, range(count))
        times = [int(r["wallMs"]) for r in samples]
        cpu = [int(r["cpuMs"]) for r in samples]
        result[label] = {
            "p50_ms": statistics.median(times), "p95_ms": p95(times), "max_ms": max(times),
            "deadline_misses": sum(t >= DEADLINE_MS for t in times),
            "mean_cpu_ms": round(statistics.mean(cpu), 2),
            "p95_post_read_pss_kib": p95([int(r["pssKiB"]) for r in samples]),
            "max_thermal_status": max(int(r["thermal"]) for r in samples),
        }
    start, finish = group("start")[0], group("finish")[0]
    result["pss_kib"] = {label: int(group(label)[0]["pssKiB"]) for label in ("start", "finish", "release")}
    charge = [int(r["chargeUAh"]) for r in (start, finish)]
    # Only single-path, unplugged runs with a supported counter can compare charge.
    result["charge_used_uah"] = None
    if mode != "paired" and min(charge) > 0 and all(r["charging"] == "false" for r in rows):
        result["charge_used_uah"] = charge[0] - charge[1]
    return result


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("--count", type=int, choices=range(2, 201), metavar="2..200", default=20)
    parser.add_argument("--path", choices=("paired", "file", "call"), default="paired")
    parser.add_argument("--log", type=Path, help="Write raw synthetic timing rows and Android test status")
    args = parser.parse_args()
    output = subprocess.check_output([
        "adb", "-s", args.serial, "shell", "am", "instrument", "-w",
        "-e", "liveBenchmark", str(args.count), "-e", "speechPath", args.path,
        "-e", "class", BASE + ".LiveSpeechTest#benchmark",
        BASE + ".guard.test/androidx.test.runner.AndroidJUnitRunner"
    ], text=True, timeout=60 + 6 * args.count)
    if args.log:
        args.log.write_text(output)
    result = summarize(output, args.count, args.path)
    print(json.dumps(result, indent=2))
    if result.get("call", {}).get("deadline_misses") or result.get("long_deadline_misses"):
        raise SystemExit("Live speech missed the two-second deadline")
