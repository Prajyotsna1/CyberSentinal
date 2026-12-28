#!/usr/bin/env python3
"""Build one compact M7 review candidate from a fresh copy of the working inputs."""
import argparse
import hashlib
import json
from pathlib import Path
import runpy
import shutil
import subprocess
import tarfile
import tempfile
import xml.etree.ElementTree as ET
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
SOURCE = runpy.run_path(str(ROOT / "scripts/release-source.py"))
ANDROID = "{http://schemas.android.com/apk/res/android}"


def test_counts(reports):
    counts = dict(tests=0, failures=0, errors=0, skipped=0)
    for report in reports.glob("TEST-*.xml"):
        suite = ET.parse(report).getroot()
        for key in counts:
            counts[key] += int(suite.attrib[key])
    if not counts["tests"] or counts["failures"] or counts["errors"] or counts["skipped"]:
        raise ValueError(f"Incomplete JVM run: {counts}")
    return counts["tests"]


def native_alignment(data):
    # ZIP offsets and the ELF program headers inside the library are separate checks.
    result = subprocess.check_output(["llvm-readelf", "-lW", "-"], input=data)
    alignments = [int(line.split()[-1], 16) for line in result.splitlines()
                  if line.lstrip().startswith(b"LOAD ")]
    if not alignments or min(alignments) < 16384:
        raise ValueError("Missing or insufficient ELF LOAD alignment")
    return min(alignments)


def reproduce(work, track, hashes, digest):
    """Repeat assembly in an untouched copy with an independent Gradle project directory."""
    variant = track.title() + "Release"
    subprocess.run(["./gradlew", "--offline", "--max-workers=2", "--no-build-cache",
                    ":app:assemble" + variant, ":app:bundle" + variant], cwd=work, check=True)
    output = work / "app/build/outputs"
    for name, path in {
        "unsigned.apk": output / "apk" / track / "release" / f"app-{track}-release-unsigned.apk",
        "unsigned.aab": output / "bundle" / f"{track}Release" / f"app-{track}-release.aab",
    }.items():
        if digest(path) != hashes[name]:
            raise ValueError(f"Clean rebuild differs for {name}")


def inventory(apk, bundle, work):
    with ZipFile(apk) as android, ZipFile(bundle) as base:
        root = work / "app/src/main/assets"
        # Preserve subdirectories such as licenses/ when comparing APK and bundle entries.
        assets = {p.relative_to(root).as_posix(): p for p in root.rglob("*") if p.is_file()}
        packaged = {n[7:] for n in android.namelist() if n.startswith("assets/")
                    and not n.startswith("assets/dexopt/")}
        bundled = {n[12:] for n in base.namelist() if n.startswith("base/assets/")}
        if not packaged == bundled == assets.keys() or "scam_model.json" not in assets:
            raise ValueError("Expected the compact model and asset set")
        digests = {}
        for name, path in sorted(assets.items()):
            data = android.read("assets/" + name)
            if not data == base.read("base/assets/" + name) == path.read_bytes():
                raise ValueError(f"Asset differs from source or bundle: {name}")
            digests[name] = hashlib.sha256(data).hexdigest()
        alignments = {}
        for name in sorted(n for n in android.namelist() if n.endswith(".so")):
            data = android.read(name)
            if str(work.resolve()).encode() in data:
                raise ValueError(f"Local checkout path in {name}")
            if data != base.read("base/" + name):
                raise ValueError(f"Native library differs from bundle: {name}")
            alignments[Path(name).name] = native_alignment(data)
        return {"assets_sha256": digests, "elf_load_alignment": alignments}


def prepare(track, output, require_clean=False):
    review = runpy.run_path(str(ROOT / "scripts/check-release.py"))
    if output.exists():
        raise FileExistsError(f"Review already exists: {output}")
    with tempfile.TemporaryDirectory(prefix="cs-m7-") as tmp:
        work = Path(tmp) / "first"
        work.mkdir()
        repeat = Path(tmp) / "repeat"
        source = SOURCE["snapshot"](ROOT, work, output, require_clean)
        if source["modified_inputs"]:
            print("Working inputs differ from Git. This review is limited to Hold.", flush=True)
        else:
            SOURCE["verify"](ROOT, output, source["revision"])
            shutil.copytree(work, repeat)
        packages = runpy.run_path(str(work / "scripts/check-packages.py"))
        variant = track.title() + "Release"
        tasks = [":app:test" + variant + "UnitTest", ":app:lint" + variant, "--no-build-cache"]
        apk, bundle, root, deps = packages["audit"](track, False, extra_tasks=tasks)
        if track == "standard":
            original = review["digest"](apk)
            subprocess.run(["./scripts/check-standard.sh", "release"], cwd=work, check=True)
            if review["digest"](apk) != original:
                raise ValueError("Standard APK changed during B02")
        build = work / "app/build"
        tests = test_counts(build / "test-results" / f"test{variant}UnitTest")
        lint = ET.parse(build / "reports" / f"lint-results-{track}Release.xml")
        if lint.findall("issue"):
            raise ValueError("Review release lint findings before preparing the candidate")
        shutil.copyfile(apk, output / "unsigned.apk")
        shutil.copyfile(bundle, output / "unsigned.aab")
        (output / "dependencies.txt").write_text(deps)
        sdk = root.find("uses-sdk")
        facts = dict(source, track=track, package=root.attrib["package"],
                     version_code=int(root.attrib[ANDROID + "versionCode"]),
                     version_name=root.attrib[ANDROID + "versionName"],
                     min_sdk=int(sdk.attrib[ANDROID + "minSdkVersion"]),
                     target_sdk=int(sdk.attrib[ANDROID + "targetSdkVersion"]),
                     release_jvm_passed=tests, release_lint_issues=0, apk_zipalign_kb=16,
                     **inventory(apk, bundle, work))
        facts["sha256"] = {name: review["digest"](output / name) for name in review["FILES"]}
        review["verify_models"](output / "unsigned.apk", facts)
        facts["reproduced"] = False
        if not source["modified_inputs"]:
            reproduce(repeat, track, facts["sha256"], review["digest"])
            facts["reproduced"] = True
        (output / "build.json").write_text(json.dumps(facts, indent=2) + "\n")
        (output / "evidence").mkdir()
        fields = review["DEVICE_FIELDS"] + (review["CALL_FIELDS"] if track == "connected" else [])
        (output / "evidence/devices.csv").write_text(",".join(fields) + "\n")
        templates = output / "templates"
        templates.mkdir()
        summary = review["QUALIFICATION"]["template"](facts, review["written_reports"](track))
        (templates / "qualification.json").write_text(json.dumps(summary, indent=2) + "\n")
        for gate in ["rollback"] + [f"stage-{stage}" for stage in review["STAGES"]]:
            template = review["operations_template"](track, gate)
            (templates / (gate + ".json")).write_text(json.dumps(template, indent=2) + "\n")
        record = review["draft"](facts, review["digest"](output / "build.json"))
        (output / "review.json").write_text(json.dumps(record, indent=2, ensure_ascii=False) + "\n")
        print(f"{track}: {tests} release JVM tests passed. Hold draft in {output}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("track", choices=("standard", "connected"))
    parser.add_argument("output", type=Path, help="new private directory, e.g. out/m7/standard")
    parser.add_argument("--require-clean", action="store_true",
                        help="stop before Gradle if any release input differs from Git")
    args = parser.parse_args()
    try:
        prepare(args.track, args.output.resolve(), args.require_clean)
    except (OSError, ValueError, EOFError, tarfile.TarError, subprocess.CalledProcessError) as error:
        parser.exit(2, f"Cannot prepare release review: {error}\n")
