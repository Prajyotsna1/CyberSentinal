#!/usr/bin/env python3
"""Score one independently adjudicated 50-case speech language cohort. No call content."""
import csv
import math
import re
import sys

HEADER = ["case", "route", "phrase_end_ms", "compliance_ms", "warning_ms"]
ROUTES = ("earpiece", "speaker", "bluetooth")
LIVE_HEADER = ["build_sha256", "firmware", "api", "ram_mb", "provider", "language", "model_sha256"] + HEADER


def live(rows):
    """One build, firmware, RAM tier, language, model, provider and route per run."""
    if next(rows, None) != LIVE_HEADER:
        raise ValueError
    cohort = []
    configuration = None
    for row in rows:
        if len(row) != len(LIVE_HEADER) or len(cohort) >= 50:
            raise ValueError
        build, firmware, api, ram, provider, language, model, case, route, *times = row
        if not all(re.fullmatch("[0-9a-f]{64}", digest) for digest in (build, model)):
            raise ValueError
        if not re.fullmatch("[A-Za-z0-9_.-]{1,64}", firmware) or not 31 <= number(api) <= 99 or not number(ram):
            raise ValueError
        if provider != "webrtc" or language not in ("en", "hi", "mr", "hi-Latn"):
            raise ValueError
        if not 1 <= number(case) <= 50:
            raise ValueError
        current = row[:7] + [route]
        if configuration is not None and configuration != current:
            raise ValueError
        configuration = current
        cohort.append([case, route, *times])
    return score(iter([HEADER, *cohort]))


def number(field):
    if not re.fullmatch(r"[0-9]{1,9}", field):
        raise ValueError
    return int(field)


def score(rows):
    if next(rows, None) != HEADER:
        raise ValueError
    seen = set()
    routes = {}
    timely = 0
    for case, route, end, compliance, warning in rows:
        index = number(case)
        if index in seen or route not in ROUTES:
            raise ValueError
        seen.add(index)
        phrase, marked = number(end), number(compliance)
        if marked <= phrase:
            raise ValueError
        times = routes.setdefault(route, [])
        if not warning:
            times.append(None)
            continue
        shown = number(warning)
        if shown < phrase:
            raise ValueError
        timely += shown < marked
        times.append(shown - phrase)
    if len(seen) != 50:
        raise ValueError

    z = 1.96
    p = timely / 50
    midpoint = p + z * z / 100
    radius = z * math.sqrt((p * (1 - p) + z * z / 200) / 50)
    scale = 1 + z * z / 50
    missed = sum(times.count(None) for times in routes.values())
    print(f"Timely {timely}/50, missed {missed}, late {50 - timely - missed}, Wilson 95% interval "
          f"{(midpoint - radius) / scale:.1%} to {(midpoint + radius) / scale:.1%}")
    passed = timely >= 40
    for route, times in sorted(routes.items()):
        delivered = sorted(t for t in times if t is not None)
        rank = math.ceil(0.95 * len(delivered))
        p95 = delivered[rank - 1] if delivered else None
        print(f"{route} delivered {len(delivered)}/{len(times)}, "
              f"undelivered {len(times) - len(delivered)}, p95 ms {p95 if delivered else 'unavailable'}")
        if p95 is None or p95 > 5000:
            passed = False
    return passed


if __name__ == "__main__":
    evaluate = live if sys.argv[1:2] == ["--live"] else score
    if len(sys.argv) != (3 if evaluate is live else 2):
        sys.exit("Supply one timing CSV per language and device configuration. Use --live for a WebRTC cohort.")
    try:
        with open(sys.argv[-1], encoding="utf-8", newline="") as source:
            sys.exit(0 if evaluate(csv.reader(source, strict=True)) else 1)
    except (OSError, csv.Error, ValueError):
        sys.exit("Invalid timing file. Check the header, 50 distinct cases, routes and timestamps.")
