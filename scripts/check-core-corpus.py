#!/usr/bin/env python3
"""Prepare the JVM-only development exclusions and check for exact message overlap."""
import argparse
import csv
from hashlib import sha256
import json
from pathlib import Path
import unicodedata

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / "ml/data"
CASES = ROOT / "app/src/test/resources/build53"


def fingerprint(text):
    clean = "".join(ch if unicodedata.category(ch)[0] in "LM" else " " for ch in text.lower())
    return sha256(" ".join(clean.split()).encode()).hexdigest()


def prepare():
    known = set()
    probes = []
    for path in sorted(DATA.glob("*.csv")):
        with path.open(encoding="utf-8-sig", newline="") as stream:
            for row in csv.DictReader(stream):
                known.add(fingerprint(row["text"]))
                # Only fixed, synthetic team examples go into the local test fixture.
                if path.name in ("fp_probe.csv", "team_test_seed.csv"):
                    probes.append([row["label"], row["text"]])
    pairs = set()
    for language in ("en", "hi", "mr", "hinglish"):
        rows = (CASES / "messages" / (language + ".txt")).read_text().splitlines()
        if len(rows) != 50:
            raise ValueError(f"Expected 50 pairs for {language}")
        for i, row in enumerate(rows, 1):
            scam, ordinary = row.split("|")
            for value in (scam, ordinary):
                key = fingerprint(value)
                if not value.strip() or key in known or key in pairs:
                    raise ValueError(f"Empty, repeated or existing case at {language} {i}")
                pairs.add(key)
    if len(probes) != 45:
        raise ValueError("Review changes to the 45 development probes")
    print(f"{len(known)} known message fingerprints, {len(pairs)} distinct contrasts, {len(probes)} probes")
    return json.dumps({"known": sorted(known), "probes": probes}, ensure_ascii=False, indent=2) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true", help="Refresh the reviewed test-only file")
    target = CASES / "corpus.json"
    data = prepare()
    if parser.parse_args().write:
        target.write_text(data)
    elif not target.exists() or target.read_text() != data:
        parser.error("Stale corpus file. Review the inputs before using --write.")
