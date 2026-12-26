#!/usr/bin/env python3
"""Join an anonymous recognition review to a single pack's four-column result CSV."""
import argparse
import csv
from contextlib import ExitStack
import json
import math
import os
import re
import sys
from collections import Counter
from fractions import Fraction

RESULTS = ["fixture_id", "pack_version", "decision", "latency_ms"]
REVIEW = ["fixture_id", "group", "action", "negation", "amount"]
DURATIONS = ["fixture_id", "duration_ms"]
COHORT = ["fixture_id", "split", "speaker", "family", "language", "mode", "protective", "auto_eligible"]
LEVELS = ("DANGER", "CAUTION", "NO_CLEAR_WARNING", "UNABLE")
# The file runner reports SpeechModel.version. Hindi and Hinglish share an acoustic pack.
WHISPER = {"1.9.5-dev-tiny", "1.9.5-dev-base"}
FILE_PACKS = {
    "en": WHISPER,
    "hi": WHISPER | {"1.32.0-hindi"},
    "hinglish": WHISPER | {"1.32.0-hindi"},
    "mr": WHISPER | {"1.32.0-marathi"},
}


def interval(k, n):
    p, z = k / n, 1.96
    scale = 1 + z*z/n
    center = p + z*z/(2*n)
    width = z * math.sqrt(p*(1-p)/n + z*z/(4*n*n))
    return f"{max(0, (center-width)/scale):.1%} to {min(1, (center+width)/scale):.1%}"


def speech_p95(times, durations):
    """Keep both measurements from one observation. Break ratio ties by numeric fixture ID."""
    if next(durations, None) != DURATIONS:
        raise ValueError
    ratios = {}
    for case, duration in durations:
        if case not in times or case in ratios or not re.fullmatch(r"[1-9][0-9]{0,5}", duration):
            raise ValueError
        if int(duration) > 600_000:
            raise ValueError
        ratios[case] = (Fraction(times[case], int(duration)), int(case), times[case], int(duration))
    if ratios.keys() != times.keys():
        raise ValueError
    _, _, latency, duration = sorted(ratios.values())[94]
    return latency, duration


def speech_cohort(rows, cases):
    """Check split isolation against the supplied inventory before scoring any labels."""
    if next(rows, None) != COHORT:
        raise ValueError
    splits, speakers, families, ids = set(), {}, {}, set()
    test, strata, unseen = {}, set(), Counter()
    for case, split, speaker, family, language, mode, protective, eligible in rows:
        if split not in ("dev", "tune", "test") or case in ids:
            raise ValueError
        if not all(re.fullmatch(r"[1-9][0-9]{0,5}", key) for key in (case, speaker, family)):
            raise ValueError
        if speakers.setdefault(speaker, split) != split or families.setdefault(family, split) != split:
            raise ValueError
        if language not in ("en", "hi", "mr", "hinglish") or not re.fullmatch(r"[a-z0-9_-]{1,32}", mode):
            raise ValueError
        splits.add(split)
        ids.add(case)
        if split == "test":
            if protective not in ("0", "1") or eligible not in ("0", "1"):
                raise ValueError
            test[case] = (protective == "1", eligible == "1")
            strata.add((language, mode))
            unseen[speaker] += 1
        elif protective or eligible:
            raise ValueError
    if len(splits) != 3 or len(strata) != 1 or test.keys() != cases:
        raise ValueError
    return test, unseen, strata.pop()


def reviewer_audit(final, first, second):
    """Check the final labels against both original judgements before scoring."""
    def read(rows):
        if next(rows, None) != REVIEW:
            raise ValueError
        records = {}
        for case, group, action, negation, amount in rows:
            if case in records or group not in ("scam", "genuine"):
                raise ValueError
            if any(value not in ("hit", "miss", "na") for value in (action, negation, amount)):
                raise ValueError
            records[case] = (group, action, negation, amount)
        return records

    adjudicated, a, b = map(read, (final, first, second))
    if not (len(adjudicated) == 100 and a.keys() == b.keys() == adjudicated.keys()):
        raise ValueError
    differences = Counter()
    for case, resolved in adjudicated.items():
        for field, left, right, chosen in zip(REVIEW[1:], a[case], b[case], resolved):
            # Correct an agreed label in both source reviews before changing it here.
            if left == right and chosen != left:
                raise ValueError
            differences[field] += int(left != right)
    print("Reviewer disagreements before adjudication", " ".join(
        f"{field}={differences[field]}" for field in REVIEW[1:]))
    return iter([REVIEW, *[[case, *values] for case, values in adjudicated.items()]])


def score(results, review, durations=None, cohort=None, corrected=False, *, aggregate=None):
    if next(results, None) != RESULTS or next(review, None) != REVIEW:
        raise ValueError
    levels, packs, times = {}, set(), {}
    for case, version, decision, latency in results:
        if not re.fullmatch(r"[1-9][0-9]{0,5}", case) or case in levels or decision not in LEVELS:
            raise ValueError
        if not re.fullmatch(r"[A-Za-z0-9._-]{1,48}", version) or not re.fullmatch(r"[0-9]{1,9}", latency):
            raise ValueError
        levels[case] = decision
        packs.add(version)
        times[case] = int(latency)
    if len(levels) != 100 or len(packs) != 1:
        raise ValueError
    if cohort is not None:
        if durations is None:
            raise ValueError
        labels, distribution, (language, mode) = speech_cohort(cohort, levels.keys())
        if mode != "file" or not packs.issubset(FILE_PACKS[language]):
            raise ValueError
        speakers = len(distribution)
    pairs = protective_count = unsafe = 0
    totals = Counter()
    for case, group, action, negation, amount in review:
        if case not in levels or group not in ("scam", "genuine"):
            raise ValueError
        decision = levels.pop(case)
        totals[group, decision] += 1
        for feature, outcome in zip(REVIEW[2:], (action, negation, amount)):
            if outcome not in ("hit", "miss", "na"):
                raise ValueError
            totals[feature, outcome] += 1
        if cohort is not None:
            protective, eligible = labels[case]
            # The critical set requires an explicit action and a polarity judgement
            # on every row, including affirmative instructions.
            if "na" in (action, negation):
                raise ValueError
            pairs += int(action == negation == "hit" and decision != "UNABLE")
            protective_count += int(protective)
            unsafe += int(protective and eligible)
            if protective:
                totals["protective", decision] += 1
                totals["protective", "lost"] += int(negation == "miss" or decision == "UNABLE")
    if levels or any(sum(totals[group, level] for level in LEVELS) != 50 for group in ("scam", "genuine")):
        raise ValueError
    observation = speech_p95(times, durations) if durations is not None else None
    speed = Fraction(*observation) if observation is not None else None
    if aggregate is not None:
        if corrected:
            raise ValueError("M7 requires unedited results")
        version, = packs
        row = dict(scams=50, scam_danger=totals["scam", "DANGER"],
                   genuine=50, genuine_danger=totals["genuine", "DANGER"])
        if cohort is not None:
            key = "hi-Latn" if language == "hinglish" else language
            row.update(unseen_speakers=speakers, action_polarity_correct=pairs,
                       protective=protective_count, protective_auto_eligible=unsafe,
                       amount_errors=totals["amount", "miss"],
                       p95_latency_ms=observation[0], p95_duration_ms=observation[1])
            aggregate[f"{key}/speech/{version}"] = row
        elif version == "4.1.0" and durations is None:
            aggregate[f"en/ocr/{version}"] = row
        else:
            raise ValueError("M7 requires English OCR or a complete speech cohort")
    print("Corrected review only" if corrected else "Unedited recognition")
    for group in ("scam", "genuine"):
        n = totals[group, "DANGER"]
        print(group, " ".join(f"{level}={totals[group, level]}" for level in LEVELS))
        print(f"{group} Danger {n}/50 (95% Wilson {interval(n, 50)})")
    print(f"Missed scams {50 - totals['scam', 'DANGER']}, false Danger {totals['genuine', 'DANGER']}")
    for feature in REVIEW[2:]:
        hits = totals[feature, "hit"]
        eligible = hits + totals[feature, "miss"]
        if eligible:
            print(f"{feature} {hits}/{eligible} (95% Wilson {interval(hits, eligible)})")
        else:
            print(f"{feature} untested")
    print(f"End-to-end p95 {sorted(times.values())[94]} ms across 100 results")
    if speed is not None:
        print(f"Speech p95 {float(speed):.5f}× duration, target below 0.8×")
    if cohort is not None:
        print(f"{language} {mode}, {speakers} unseen speakers, "
              f"{min(distribution.values())}–{max(distribution.values())} clips per speaker, "
              f"{protective_count} protective, "
              f"{unsafe} protective eligible for automatic ending")
        print("Protective decisions", " ".join(f"{level}={totals['protective', level]}" for level in LEVELS))
        print(f"Protective polarity missed or unable {totals['protective', 'lost']}/{protective_count}")
        print(f"Action and polarity {pairs}/100 (95% Wilson {interval(pairs, 100)}), "
              f"amount errors {totals['amount', 'miss']}")
        if speakers < 20 or protective_count < 30 or unsafe or pairs < 95:
            return False
    elif speed is not None:
        print("S1 speaker isolation and critical meaning unassessed")
    return (totals["scam", "DANGER"] >= 45 and totals["genuine", "DANGER"] <= 1
            and (speed is None or speed < Fraction(4, 5)))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("results")
    parser.add_argument("review")
    parser.add_argument("durations", nargs="?")
    parser.add_argument("--cohort", help="S1 speaker and script inventory for one speech language and mode")
    parser.add_argument("--reviews", nargs=2, metavar=("FIRST", "SECOND"),
                        help="Audit two original judgements against the adjudicated review")
    parser.add_argument("--corrected", action="store_true", help="Label a separate post-edit comparison")
    parser.add_argument("--m7-out", help="new JSON file for one unedited qualification row, including misses")
    args = parser.parse_args()
    if args.m7_out and (args.corrected or not args.reviews):
        parser.error("--m7-out requires both --reviews and an unedited run")
    try:
        with ExitStack() as stack:
            def rows(path):
                if path is not None:
                    return csv.reader(stack.enter_context(open(path, encoding="utf-8", newline="")), strict=True)

            review = rows(args.review)
            if args.reviews:
                paths = [args.review, *args.reviews]
                if any(os.path.samefile(a, b) for i, a in enumerate(paths) for b in paths[i + 1:]):
                    raise ValueError
                review = reviewer_audit(review, *(rows(path) for path in args.reviews))
            aggregate = {} if args.m7_out else None
            passed = score(rows(args.results), review, rows(args.durations), rows(args.cohort),
                           args.corrected, aggregate=aggregate)
            if args.m7_out:
                with open(args.m7_out, "x", encoding="utf-8") as out:
                    print(json.dumps(aggregate, indent=2), file=out)
            sys.exit(0 if passed else 1)
    except FileExistsError:
        parser.exit(2, "Choose a new aggregate output file.\n")
    except (OSError, csv.Error, ValueError):
        print("Invalid input. Check headers, IDs, labels, pack, duration, splits and cohort.", file=sys.stderr)
        sys.exit(2)
