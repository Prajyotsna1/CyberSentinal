#!/usr/bin/env python3
"""Prepare a fresh Hold draft for the next M7 stage from a verified, monitored Go."""
import argparse
import csv
from datetime import date
import json
from pathlib import Path
import runpy
import shutil
import subprocess
import tarfile
import tempfile
from zipfile import BadZipFile

POLICY = runpy.run_path(str(Path(__file__).with_name("check-release.py")))
STAGES = POLICY["STAGES"]
SIGNATURES = tuple(f"{role}.sig" for role in POLICY["ROLES"])


def advance(folder, output, trust):
    folder, output, trust = folder.resolve(), output.resolve(), trust.resolve()
    POLICY["verify_directory"](folder, trust)
    POLICY["verify_directory"](output, trust)
    if output.exists() or output.is_relative_to(folder):
        raise ValueError("Use a new output directory outside the review")
    review = json.loads(POLICY["packet_path"](folder, "review.json").read_bytes(), object_pairs_hook=POLICY["unique"])
    stage = review["stage_percent"]
    if review["decision"] != "Go" or type(stage) is not int or stage not in STAGES[:-1]:
        raise ValueError("Only a Go below 100% can be advanced")
    next_stage = STAGES[STAGES.index(stage) + 1]
    facts = json.loads(POLICY["packet_path"](folder, "build.json").read_bytes(), object_pairs_hook=POLICY["unique"])
    track = facts["track"]
    # Copy only review inputs. Never collect unrelated private files or carry forward unreviewed future data.
    paths = [folder / name for name in (*POLICY["FILES"], "build.json", "release.apk", "review.json", *SIGNATURES)]
    for gate in POLICY["gates"](track, stage) + (f"stage-{stage}",):
        path = POLICY["evidence_path"](folder, gate)
        paths.append(path)
        if gate.startswith("approval-"):
            paths.extend(path.parent / name for name in SIGNATURES)
        if gate == "rollback" or gate.startswith("stage-"):
            paths.append(path.with_suffix(".md"))
    with tempfile.TemporaryDirectory(dir=output.parent, prefix=".m7-") as tmp:
        work = Path(tmp)
        for path in paths:
            if path.resolve() != path or not path.is_file():
                raise ValueError(f"Missing or linked input {path.relative_to(folder)}")
            dest = work / path.relative_to(folder)
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, dest)
        # Check the exact copy before moving any signatures. An incident or a missing observation blocks progress.
        frozen = json.loads((work / "review.json").read_bytes(), object_pairs_hook=POLICY["unique"])
        if frozen != review or POLICY["check"](work, trust, monitor=True) != 0:
            raise ValueError("Current rollout has no verified, monitored Go")
        prior = work / "prior" / str(stage)
        prior.mkdir(parents=True)
        for name in ("review.json", *SIGNATURES):
            (work / name).rename(prior / name)
        review.update(decision="Hold", stage_percent=next_stage, date=date.today().isoformat(),
                      matrix=POLICY["draft"](facts, review["build_sha256"])["matrix"],
                      evidence_sha256=POLICY["evidence_hashes"](work, track, next_stage))
        (work / "review.json").write_text(json.dumps(review, indent=2, ensure_ascii=False) + "\n")
        templates = work / "templates"
        templates.mkdir()
        for n in STAGES:
            if n >= next_stage:
                template = POLICY["operations_template"](track, f"stage-{n}")
                (templates / f"stage-{n}.json").write_text(json.dumps(template, indent=2) + "\n")
        output.mkdir(mode=0o700)
        for path in work.iterdir():
            path.rename(output / path.name)
    print(f"Prepared unsigned {next_stage}% Hold draft in {output}. No expansion authorized.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--trust", required=True, type=Path)
    args = parser.parse_args()
    try:
        advance(args.folder, args.output, args.trust)
    except (ValueError, TypeError, AttributeError, KeyError, OSError, csv.Error, BadZipFile, EOFError,
            tarfile.TarError, subprocess.CalledProcessError) as error:
        parser.exit(2, f"Cannot advance release review: {error}\n")
