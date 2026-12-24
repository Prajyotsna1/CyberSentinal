#!/usr/bin/env python3
"""Check the original technical regressions against the two recorded baselines."""

import argparse
import csv
from pathlib import Path

BASELINE = Path(__file__).resolve().parents[1] / "docs/evidence/build-38-hinglish.csv"


def clips(rows):
    result = {}
    for row in rows:
        name = row["fixture_id"]
        if name in result:
            raise ValueError(f"Duplicate clip {name}")
        result[name] = row
    return result


def compare(reference, run):
    if reference.keys() != run.keys():
        raise ValueError("Provide the original comparison set from test-hinglish.sh")
    for name, before in reference.items():
        after = run[name]
        for field in ("english_terms", "reference_units"):
            if before[field] != after[field]:
                raise ValueError(f"Different reference for {name}")
        if (int(after["edits"]) < 0 or after["unreadable"] not in ("0", "1") or
                not 0 <= int(after["matched_terms"]) <= int(before["english_terms"])):
            raise ValueError(f"Invalid score for {name}")

    for prefix in ("dev_", "fresh_", "regional_"):
        group = [name for name in reference if name.startswith(prefix)]
        units = sum(int(reference[name]["reference_units"]) for name in group)
        edits = sum(int(run[name]["edits"]) for name in group)
        words = sum(int(run[name]["matched_terms"]) for name in group)
        print(f"{prefix[:-1]}   {edits}/{units} edits   {words} English matches")

    regressions = [name for name, row in reference.items() if not name.startswith("regional_")
                   and int(row["edits_38"]) > int(row["edits_37"])]
    failures = []
    print("clip            build 37    build 38    current")
    for name in regressions:
        base, current = reference[name], run[name]
        print(f"{name:<14}{base['edits_37']:>10}{base['edits_38']:>12}{current['edits']:>11}")
        if (int(current["edits"]) > int(base["edits_37"]) or current["unreadable"] == "1" or
                int(current["matched_terms"]) < int(base["matches_38"])):
            failures.append(name)
    return failures


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("comparison", type=Path)
    args = parser.parse_args()
    with BASELINE.open() as f, args.comparison.open() as g:
        failed = compare(clips(csv.DictReader(f)), clips(csv.DictReader(g)))
    if failed:
        raise SystemExit("Remaining regressions in " + ", ".join(failed))
