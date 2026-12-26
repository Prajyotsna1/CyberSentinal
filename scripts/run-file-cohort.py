#!/usr/bin/env python3
"""Run unedited consumer file checks on an isolated AVD. Output anonymous results only."""
import argparse
from pathlib import Path
import re
import subprocess
import sys
import uuid

APP = "com.example.scamcallmonitor"
ROW = re.compile(r"([1-9][0-9]{0,5}),([A-Za-z0-9._-]{1,48}),(DANGER|CAUTION|NO_CLEAR_WARNING|UNABLE),[0-9]{1,9}")


def cases(folder, reader):
    suffix = r"(?:png|jpg|jpeg)" if reader == "ocr" else r"(?:wav|m4a)"
    result = {}
    for file in folder.iterdir():
        if not re.fullmatch(r"[1-9][0-9]{0,5}\." + suffix, file.name) or file.stem in result:
            raise ValueError
        if file.is_symlink() or not file.is_file():
            raise ValueError
        result[file.stem] = file
    if not result:
        raise ValueError
    return result


def extract(output, expected):
    rows, versions = {}, set()
    for line in output.splitlines():
        match = ROW.fullmatch(line)
        if match:
            case, version, _ = match.groups()
            if case in rows:
                raise ValueError
            versions.add(version)
            rows[case] = line
    if set(rows) != set(expected) or len(versions) != 1 or "OK (1 test)" not in output.splitlines():
        raise ValueError
    return [rows[key] for key in sorted(rows, key=int)]


def run(config):
    if not re.fullmatch("emulator-[0-9]+", config.serial):
        raise ValueError
    files = cases(config.folder, config.reader)
    package = APP if config.track == "standard" else APP + ".connected"
    reader = "hi-Latn" if config.reader == "hinglish" else config.reader
    if config.pack:
        files_to_stage = {"pack": config.pack, **files}
    elif reader in ("en", "ocr"):
        raise ValueError
    else:
        files_to_stage = files

    def shell(*args, stream=None):
        return subprocess.run(["adb", "-s", config.serial, "shell", "-T", *args], stdin=stream,
                              stdout=subprocess.PIPE, check=True).stdout.decode("utf-8", errors="replace")

    # Create a fresh private directory. Transfer numeric IDs only and never stage review labels.
    run_id = "cohort-" + uuid.uuid4().hex
    root = "cache/" + run_id
    shell("run-as", package, "mkdir", "-p", "cache")
    shell("run-as", package, "mkdir", root)
    try:
        for name, path in files_to_stage.items():
            with path.open("rb") as source:
                shell("run-as", package, "sh", "-c", f"'cat > {root}/{name}'", stream=source)
        output = shell("am", "instrument", "-w", "-e", "fileCohort", run_id, "-e", "reader", reader,
                       "-e", "class", APP + ".media.FileCohortTest",
                       package + ".test/androidx.test.runner.AndroidJUnitRunner")
        return extract(output, files)
    finally:
        shell("run-as", package, "rm", "-r", root)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("reader", choices=("ocr", "en", "hi", "mr", "hinglish"))
    parser.add_argument("folder", type=Path, help="Only numeric input files such as 1.wav or 42.png")
    parser.add_argument("--track", choices=("standard", "connected"), default="standard")
    parser.add_argument("--pack", type=Path, help="Required unless the selected model is bundled")
    try:
        results = run(parser.parse_args())
    except (ValueError, OSError, subprocess.CalledProcessError):
        sys.exit("Incomplete run. Check the AVD, signed pack, numeric fixture names and test installation.")
    print("fixture_id,pack_version,decision,latency_ms")
    print(*results, sep="\n")
