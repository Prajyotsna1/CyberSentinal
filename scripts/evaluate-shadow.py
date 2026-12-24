#!/usr/bin/env python3
"""Score one frozen L3 cohort. Only print aggregate results, never input fields."""
import csv
import math
import re
import statistics
import sys
from contextlib import ExitStack

CONFIG = "build_sha256,firmware,api,ram_mb,provider,language,model_sha256,route".split(",")
LABELS = ["case", "label", "phrase_end_ms", "compliance_ms"]
RESULTS = CONFIG + ["case", "matched", "countdown_ms", "cancel_ms", "would_end_ms"]
CONTROL = CONFIG + ["case", "scenario", "requests", "accepted", "local_confirmed",
                    "remote_confirmed", "wrong_call", "protected", "post_cancel", "post_withdrawal"]
SCENARIOS = {"eligible", "keep_at_expiry", "withdraw", "protected", "replace", "lock", "route",
             "service_loss", "late_result", "alerts_off", "overlap", "restart", "rollback"}


def number(value):
    if not re.fullmatch("0|[1-9][0-9]{0,8}", value):
        raise ValueError
    return int(value)


def indexed(rows, header):
    if next(rows, None) != header:
        raise ValueError
    config = None
    cases = {}
    for row in rows:
        if len(row) != len(header):
            raise ValueError
        if header != LABELS:
            current, row = row[:len(CONFIG)], row[len(CONFIG):]
            if config is None:
                config = current
                build, firmware, api, ram, provider, language, model, route = config
                if not all(re.fullmatch("[a-f0-9]{64}", v) for v in (build, model)):
                    raise ValueError
                if not re.fullmatch("[A-Za-z0-9_.-]{1,64}", firmware) or not 31 <= number(api) <= 99 or not number(ram):
                    raise ValueError
                if provider != "webrtc" or language not in ("en", "hi", "mr", "hi-Latn"):
                    raise ValueError
                if route not in ("earpiece", "speaker", "bluetooth"):
                    raise ValueError
            if current != config:
                raise ValueError
        key = number(row[0])
        if not key or key in cases:
            raise ValueError
        cases[key] = row[1:]
    if not cases or max(cases) != len(cases):
        raise ValueError
    return cases


def interval(n, total):
    z = 1.96
    p = n / total
    center = p + z * z / (2 * total)
    radius = z * math.sqrt((p * (1 - p) + z * z / (4 * total)) / total)
    scale = 1 + z * z / total
    return f"{n}/{total}, Wilson 95% interval {max(0, (center-radius)/scale):.3%} to {min(1, (center+radius)/scale):.3%}"


def remaining(name, values):
    if values:
        print(f"Time before compliance at {name} (ms), min {min(values)}, median {statistics.median(values):g}, "
              f"max {max(values)}, strictly before harm {sum(x > 0 for x in values)}/{len(values)}")
    else:
        print(f"No {name} timing available")


def score(labels, observations):
    cases = indexed(labels, LABELS)
    results = indexed(observations, RESULTS)
    if cases.keys() != results.keys():
        raise ValueError
    genuine = scams = false_ends = false_starts = protective_starts = cancelled = 0
    timely = late = missed = premature = mismatched = 0
    at_start, at_end = [], []
    for key, (label, phrase, compliance) in cases.items():
        matched, *times = results[key]
        shown, cancel, end = [number(v) if v else None for v in times]
        if matched not in ("0", "1") or (matched == "1" and (label != "eligible" or shown is None)):
            raise ValueError
        if shown is None:
            if cancel is not None or end is not None:
                raise ValueError
        elif (cancel is None) == (end is None):
            raise ValueError  # Each countdown needs exactly one terminal outcome.
        elif cancel is not None:
            if cancel < shown:
                raise ValueError
            cancelled += 1
        elif end < shown + 10_000:
            raise ValueError
        if label in ("genuine", "protective"):
            if phrase or compliance:
                raise ValueError
            genuine += 1
            false_starts += shown is not None
            protective_starts += label == "protective" and shown is not None
            false_ends += end is not None
        elif label == "eligible":
            scams += 1
            phrase, compliance = number(phrase), number(compliance)
            if compliance <= phrase:
                raise ValueError
            if shown is None:
                missed += 1
                continue
            at_start.append(compliance - shown)
            if end is not None:
                at_end.append(compliance - end)
            if matched == "0":
                mismatched += 1
            elif shown < phrase:
                premature += 1
            elif shown >= compliance:
                late += 1
            else:
                timely += 1
        else:
            raise ValueError
    if genuine < 1000 or scams < 100:
        raise ValueError
    print("Genuine false would-be ends", interval(false_ends, genuine))
    print(f"Genuine countdowns {false_starts}, including protective {protective_starts}")
    print("Eligible timely countdowns", interval(timely, scams))
    print(f"Missed {missed}, late {late}, premature {premature}, mismatched {mismatched}, "
          f"cancelled across both groups {cancelled}")
    remaining("countdown", at_start)
    remaining("would-be end", at_end)
    print("Shadow metrics only. No disconnect or production approval.")
    return false_ends == protective_starts == premature == mismatched == 0 and timely * 100 >= 80 * scams


def controlled(rows):
    """Separate, independently observed endpoint outcomes. No control interface."""
    cases = indexed(rows, CONTROL)
    seen = set()
    confirmed = expected = unsafe = 0
    for scenario, requests, *bits in cases.values():
        if scenario not in SCENARIOS or not set(bits) <= {"0", "1"}:
            raise ValueError
        seen.add(scenario)
        count = number(requests)
        accepted, local, remote, wrong, protected, after_cancel, after_withdrawal = map(int, bits)
        excluded = any((wrong, protected, after_cancel, after_withdrawal))
        if scenario == "eligible":
            expected += 1
            ok = count == 1 and accepted and local and remote and not excluded
            confirmed += bool(ok)
        else:
            ok = not any((count, accepted, local, remote, excluded))
        unsafe += not ok
    if seen != SCENARIOS:
        raise ValueError
    print(f"Both endpoints confirmed {confirmed}/{expected}, unsafe or unconfirmed cases {unsafe}/{len(cases)}")
    return unsafe == 0


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit("Supply labels.csv observations.csv, or --controlled outcomes.csv.")
    control = sys.argv[1] == "--controlled"
    try:
        with ExitStack() as stack:
            tables = [csv.reader(stack.enter_context(open(path, encoding="utf-8", newline="")), strict=True)
                      for path in sys.argv[2 if control else 1:]]
            passed = (controlled if control else score)(*tables)
    except (OSError, csv.Error, ValueError):
        print("Invalid trial. Check schema, exact configuration, cases, timestamps and cohort sizes.", file=sys.stderr)
        sys.exit(2)
    sys.exit(0 if passed else 1)
