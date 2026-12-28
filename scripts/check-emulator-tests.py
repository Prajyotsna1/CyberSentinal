#!/usr/bin/env python3
"""Verify a complete M7 AndroidJUnitRunner -w -r run against the suite sources."""
import argparse
from collections import Counter
import json
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
MINIMUM = {"standard": 84, "connected": 89, "lab": 90}


def suite(track):
    expected = set()
    for suffix in ("", track.title()):
        folder = ROOT / f"app/src/androidTest{suffix}/java"
        for path in folder.rglob("*Test.kt"):
            text = path.read_text()
            # All three suites use one class per file with Kotlin @Test fun declarations.
            package = re.search(r"^package ([\w.]+)$", text, re.M)
            methods = re.findall(r"@Test\s+fun (\w+)\(", text)
            if not package or not methods or len(methods) != len(re.findall(r"@Test\b", text)):
                raise ValueError(f"Unrecognized tests in {path.name}")
            for method in methods:
                expected.add((package[1] + "." + path.stem, method))
    if len(expected) < MINIMUM[track]:
        raise ValueError(f"Missing {track} test sources")
    return expected


def results(raw, expected):
    completed = set()
    current = None
    record = {}
    count = len(expected)
    lines = raw.splitlines()
    for line in lines:
        match = re.fullmatch(r"INSTRUMENTATION_STATUS: (class|test|numtests|current)=(.*)", line)
        if match:
            if match[1] in record:
                raise ValueError("Repeated instrumentation field")
            record[match[1]] = match[2]
        elif line.startswith("INSTRUMENTATION_STATUS_CODE:"):
            case = record.get("class"), record.get("test")
            if (case not in expected or case in completed or record.get("numtests") != str(count)
                    or record.get("current") != str(len(completed) + 1)):
                raise ValueError("Unexpected, missing or repeated test")
            if line == "INSTRUMENTATION_STATUS_CODE: 1" and current is None:
                current = case
            elif line == "INSTRUMENTATION_STATUS_CODE: 0" and current == case:
                completed.add(case)
                current = None
            else:
                raise ValueError(f"Failed, skipped or interrupted test: {case}")
            record = {}
    terminal = [s for s in lines if s.startswith("INSTRUMENTATION_CODE:")]
    if (record or current or completed != expected or terminal != ["INSTRUMENTATION_CODE: -1"]
            or lines.count(f"OK ({count} test{'s' if count != 1 else ''})") != 1 or lines[-1] != terminal[0]):
        raise ValueError("Missing or incomplete instrumentation result")
    return dict(sorted(Counter(name for name, _ in completed).items()))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("track", choices=MINIMUM)
    parser.add_argument("log", type=Path)
    args = parser.parse_args()
    try:
        counts = results(args.log.read_text(), suite(args.track))
        print(json.dumps({"track": args.track, "kind": "emulator", "passed": sum(counts.values()),
                          "by_class": counts}, indent=2))
    except (OSError, ValueError) as error:
        parser.exit(1, f"Invalid Android test run: {error}\n")
