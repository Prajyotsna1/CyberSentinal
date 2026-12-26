#!/usr/bin/env python3
"""Collect aggregate scorer exports into a new M7 worksheet without recording an approval."""
import argparse
import json
from pathlib import Path
import runpy
import subprocess
import tarfile

POLICY = runpy.run_path(str(Path(__file__).with_name("check-release.py")))
QUALIFICATION = POLICY["QUALIFICATION"]


def read(path):
    if path.is_symlink() or not path.is_file():
        raise ValueError(f"Missing or linked input {path.name}")
    return json.loads(path.read_bytes(), object_pairs_hook=POLICY["unique"])


def measurements(data, expected, section):
    """Allow only the exact aggregate counters. No reviewer labels, free text or records."""
    if isinstance(expected, dict):
        if not isinstance(data, dict) or data.keys() != expected.keys():
            raise ValueError(f"Wrong fields in {section}")
        for key in expected:
            measurements(data[key], expected[key], f"{section}/{key}")
    elif section.endswith("/external_actions"):
        if data is not None:
            raise ValueError("External actions require separate device observations")
    elif type(data) is not int or data < 0:
        raise ValueError(f"Expected a nonnegative count in {section}")


def collect(exports, facts, apk):
    summary = QUALIFICATION["template"](facts, POLICY["written_reports"](facts["track"]))
    summary["apk_sha256"] = apk
    for filename, sections in (("core.json", ("text", "upi")), ("pilot.json", ("pilot",))):
        data = read(exports / filename)
        measurements(data, {name: summary[name] for name in sections}, filename)
        summary.update(data)
    for tier, rows in summary["unedited_files"].items():
        folder = exports / tier
        if folder.is_symlink() or not folder.is_dir():
            raise ValueError(f"Missing or linked tier {tier}")
        missing = set(rows)
        for path in sorted(folder.glob("*.json")):
            data = read(path)
            if not isinstance(data, dict) or len(data) != 1:
                raise ValueError(f"Expected one reader in {tier}/{path.name}")
            name, = data
            if name not in missing:
                raise ValueError(f"Unknown or duplicate reader in {tier}/{path.name}")
            measurements(data[name], rows[name], f"{tier}/{name}")
            rows[name] = data[name]
            missing.remove(name)
        if missing:
            raise ValueError(f"Missing readers in {tier}: {', '.join(sorted(missing))}")
    return summary


def prepare(folder, exports, output):
    review = read(folder / "review.json")
    facts = POLICY["check_build"](folder, review)
    if (type(review["schema"]) is not int or review["schema"] != 2 or review["decision"] != "Hold"
            or type(review["stage_percent"]) is not int or review["stage_percent"] != 1
            or review["scope"] != POLICY["scope"](facts["track"])):
        raise ValueError("Use an initial schema 2 Hold packet")
    apk = review["release_apk_sha256"]
    release = POLICY["packet_path"](folder, "release.apk")
    if (apk is None and release.exists()) or (apk is not None and POLICY["digest"](release) != apk):
        raise ValueError("Release APK differs from the review")
    if output.resolve().is_relative_to(folder.resolve()):
        raise ValueError("Keep the draft worksheet outside the review packet")
    summary = collect(exports, facts, apk)
    with output.open("x", encoding="utf-8") as out:
        print(json.dumps(summary, indent=2), file=out)
    print(f"Created {facts['track']} worksheet. No results approved. Review all counts and complete the null fields.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path, help="full initial Hold packet")
    parser.add_argument("exports", type=Path, help="core.json, pilot.json and one folder per RAM tier")
    parser.add_argument("output", type=Path, help="new draft JSON outside the packet")
    args = parser.parse_args()
    try:
        prepare(args.folder, args.exports, args.output)
    except (OSError, ValueError, TypeError, AttributeError, KeyError, EOFError,
            tarfile.TarError, subprocess.CalledProcessError) as error:
        parser.exit(2, f"Cannot collect qualification measurements: {error}\n")
