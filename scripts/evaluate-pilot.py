#!/usr/bin/env python3
"""Score the PRD's paired Core pilot from de-identified participant totals."""
import argparse
import csv
import json
import sys
from collections import Counter
from pathlib import Path

HEADER = ("case,language,first,older,new_upi,talkback,generic_verified,guided_verified,"
          "generic_completed,guided_completed,help_unaided_ms").split(",")
LANGUAGES = ("en", "hi", "mr", "hinglish")


def passes(generic_verified, guided_verified, generic_completed, guided_completed, help_unaided):
    # Compare exact counts. Display rounding must never determine a pass.
    return (100 * guided_verified >= 80 * 64 and 100 * (guided_verified - generic_verified) >= 10 * 64
            and 100 * (guided_completed - generic_completed) >= -5 * 64 and help_unaided >= 28)


def score(rows, *, aggregate=None):
    if next(rows, None) != HEADER:
        raise ValueError
    seen, counts = set(), Counter()
    verified, completed = Counter(), Counter()
    for row in rows:
        case, lang, first, older, new, reader, before, after, ordinary, guided, help_ms = row
        if case not in {str(n) for n in range(1, 33)} or case in seen:
            raise ValueError
        if lang not in LANGUAGES or first not in ("generic", "guided"):
            raise ValueError
        if not {older, new, reader} <= {"0", "1"}:
            raise ValueError
        if not {before, after, ordinary, guided} <= {"0", "1", "2"}:
            raise ValueError
        if help_ms and (not help_ms.isascii() or not help_ms.isdigit() or len(help_ms) > 9):
            raise ValueError
        seen.add(case)
        counts[lang, first] += 1
        counts["older"] += int(older)
        counts["new"] += int(new)
        counts["reader"] += int(reader)
        counts["help"] += int(bool(help_ms) and int(help_ms) <= 20_000)
        counts["verified"] += int(after)
        counts["completed"] += int(guided)
        verified[int(after) - int(before)] += 1
        completed[int(guided) - int(ordinary)] += 1
    if len(seen) != 32 or any(counts[lang, "generic"] + counts[lang, "guided"] != 8 for lang in LANGUAGES):
        raise ValueError
    generic_first = sum(counts[lang, "generic"] for lang in LANGUAGES)
    if generic_first != 16:
        raise ValueError
    if counts["older"] < 8 or counts["new"] < 6 or not counts["reader"]:
        raise ValueError
    changes = {}
    for name, distribution in (("verified", verified), ("completed", completed)):
        diff = sum(delta * n for delta, n in distribution.items())
        changes[name] = diff
        total = counts[name]
        print(f"{name} generic {total - diff}/64, guided {total}/64, change {100 * diff / 64:+.2f} pp")
        print("Paired task differences " + ", ".join(f"{i:+d} ({distribution[i]})" for i in range(-2, 3)))
    print(f"Unaided help within 20 s {counts['help']}/32")
    tasks = dict(generic_verified=counts["verified"] - changes["verified"], guided_verified=counts["verified"],
                 generic_completed=counts["completed"] - changes["completed"], guided_completed=counts["completed"])
    if aggregate is not None:
        participants = {("hi-Latn" if lang == "hinglish" else lang):
                        counts[lang, "generic"] + counts[lang, "guided"] for lang in LANGUAGES}
        aggregate["pilot"] = dict(participants=participants, older=counts["older"], new_upi=counts["new"],
                                  talkback=counts["reader"], generic_first=generic_first,
                                  help_unaided_20s=counts["help"], **tasks)
    return passes(**tasks, help_unaided=counts["help"])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("worksheet", type=Path, help="de-identified pilot totals CSV")
    parser.add_argument("--m7-out", type=Path, help="new JSON file for aggregate pilot totals, including misses")
    args = parser.parse_args()
    try:
        aggregate = {} if args.m7_out else None
        with args.worksheet.open(encoding="utf-8", newline="") as source:
            passed = score(csv.reader(source, strict=True), aggregate=aggregate)
        if args.m7_out:
            with args.m7_out.open("x", encoding="utf-8") as out:
                print(json.dumps(aggregate, indent=2), file=out)
        sys.exit(0 if passed else 1)
    except FileExistsError:
        parser.exit(2, "Choose a new aggregate output file.\n")
    except (OSError, csv.Error, ValueError):
        print("Invalid pilot data. Check the schema, paired counts, order and cohort totals.", file=sys.stderr)
        sys.exit(2)
