#!/usr/bin/env python3
"""Compare masked drafts for public speech datasets. Never use for private or blind evaluation."""
import argparse
from collections import Counter, defaultdict
import csv
import io
import json
from pathlib import Path
import re
import subprocess
import sys
import tarfile
import uuid

APP = "com.example.scamcallmonitor"
NEGATIVE = set("नहीं नही ना न मत नाही नाहीत नका नको नये नयेत".split())
HEADER = "fixture_id,characters,edits,draft,decision,reference_negatives,draft_negatives,negatives_match,latency_ms"
RESULT = re.compile(r"((?:hi|mr)_[0-9]{3}_[a-z0-9]+),[1-9][0-9]*,[0-9]+,(?:missing|partial|complete),"
                    r"(?:DANGER|CAUTION|NO_CLEAR_WARNING|UNABLE),[0-9]+,[0-9]+,(?:true|false),[0-9]+")


def select(source):
    pools, excluded = {}, set()
    for lang in ("hi", "mr"):
        pool = {}
        with (source / f"{lang}_in.tsv").open(encoding="utf-8") as tsv:
            for row in csv.reader(tsv, delimiter="\t", quoting=csv.QUOTE_NONE):
                if int(row[5]) <= 12 * 16000:
                    pool.setdefault(row[0], row)
        excluded.update(list(pool)[:20])  # Builds 37–39
        pools[lang] = pool

    for group, negatives, others in (("dev", 3, 9), ("compare", 8, 32)):
        selected = {}
        for lang, pool in pools.items():
            rows = [r for key, r in pool.items() if key not in excluded and int(r[5]) >= 32000]
            selected[lang] = []
            for negative, count in ((True, negatives), (False, others)):
                subset = [r for r in rows if bool(NEGATIVE.intersection(r[3].split())) == negative]
                if len(subset) < count:
                    raise ValueError("Too few distinct utterances")
                selected[lang].extend(subset[:count])
        excluded.update(r[0] for rows in selected.values() for r in rows)
        yield group, selected
    fresh = {lang: [r for key, r in pool.items() if key not in excluded and int(r[5]) >= 32000][:24]
             for lang, pool in pools.items()}
    if any(len(rows) != 24 for rows in fresh.values()):
        raise ValueError("Missing additional recordings")
    yield "fresh", fresh


def prepare(source, output):
    from scipy.io import wavfile
    from scipy.signal import resample_poly
    groups = dict(select(source))
    for group in groups:
        (output / group).mkdir(parents=True, exist_ok=False)
    for lang in ("hi", "mr"):
        wanted = {row[1]: (output / group, i, row[3]) for group, selection in groups.items()
                  for i, row in enumerate(selection[lang], 1)}
        with tarfile.open(source / f"{lang}_in.tar.gz", mode="r|gz") as archive:
            for member in archive:
                name = Path(member.name).name
                if name not in wanted or not member.isfile():
                    continue
                dest, i, text = wanted.pop(name)
                if member.size > 2_000_000:
                    raise ValueError("Unexpected file size")
                original = archive.extractfile(member).read()
                rate, data = wavfile.read(io.BytesIO(original))
                if rate != 16000 or data.ndim != 1 or data.dtype.kind != "f":
                    raise ValueError("Unexpected FLEURS format")
                if dest.name == "fresh":
                    prefix = f"{lang}_{200 + i:03d}"
                    (dest / f"{prefix}.txt").write_text(text, encoding="utf-8")
                    (dest / f"{prefix}_float.wav").write_bytes(original)
                    continue
                prefix = f"{lang}_{i:03d}"
                (dest / f"{prefix}.txt").write_text(text, encoding="utf-8")
                for tag, samples, hz in (("pcm", data, rate), ("phone", resample_poly(data, 1, 2), 8000)):
                    wavfile.write(dest / f"{prefix}_{tag}.wav", hz, (samples * 32768).clip(-32768, 32767).astype("<i2"))
                if i % 4 == 1:
                    (dest / f"{prefix}_float.wav").write_bytes(original)
                    subprocess.run(["afconvert", "-f", "m4af", "-d", "aac", "-b", "32000",
                                    str(dest / f"{prefix}_pcm.wav"), str(dest / f"{prefix}_aac.m4a")], check=True)
        if wanted:
            raise ValueError("Missing recording")


def conversations(source, output, extra=False):
    """Use timestamped public Humyn Labs turns. Skip files with inconsistent end times."""
    import pyarrow.parquet as pq
    from scipy.io import wavfile
    from scipy.signal import resample_poly

    def seconds(timestamp):
        h, m, s = timestamp.split(":")
        return 3600 * int(h) + 60 * int(m) + float(s)

    output.mkdir(parents=True, exist_ok=False)
    for lang, name, shard, turns in (("hi", "Hindi", 13, 12), ("mr", "Marathi", 7, 24)):
        count = controls = 0
        data = pq.ParquetFile(source / f"train-{shard:05d}-of-00022.parquet")
        for batch in data.iter_batches(batch_size=1, columns=["language", "transcript_json", "audio"]):
            row = batch.to_pylist()[0]
            if row["language"] != name:
                continue
            timeline = json.loads(row["transcript_json"])
            rate, pcm = wavfile.read(io.BytesIO(row["audio"]["bytes"]))
            if rate != 16000 or pcm.ndim != 1 or pcm.dtype != "<i2":
                raise ValueError("Unexpected conversational audio format")
            if abs(seconds(timeline[-1]["end"]) - len(pcm) / rate) > 3:
                continue
            accepted = 0
            for item in timeline:
                start, end = (round(seconds(item[key]) * rate) for key in ("start", "end"))
                if not (0 <= start < end <= len(pcm) and 1.3 * rate <= end - start <= 12 * rate):
                    continue
                original = end - start >= 3 * rate and accepted < turns
                if original:
                    accepted += 1
                if (extra and original) or (not extra and not original):
                    continue
                audio = pcm[start:end]
                if extra:
                    if max(int(audio.max()), -int(audio.min())) <= 128:
                        continue
                    words = re.findall(r"[\u0900-\u0963]+", item["text"])
                    if not NEGATIVE.intersection(words):
                        if controls == 12:
                            continue
                        controls += 1
                count += 1
                prefix = f"{lang}_{(300 if extra else 100) + count:03d}"
                (output / f"{prefix}.txt").write_text(item["text"], encoding="utf-8")
                wavfile.write(output / f"{prefix}_pcm.wav", rate, audio)
                low = resample_poly(audio.astype(float), 1, 2).round().clip(-32768, 32767)
                wavfile.write(output / f"{prefix}_phone.wav", 8000, low.astype("<i2"))
                if not extra and accepted == turns:
                    break
        if (not extra and count != 24) or (extra and (controls != 12 or count <= controls)):
            raise ValueError("Unexpected conversation selection")


def run(serial, folder):
    if not re.fullmatch("emulator-[0-9]+", serial):
        raise ValueError("Use a disposable AVD")
    paths = sorted(folder.iterdir())
    if not paths or any(not p.is_file() or p.is_symlink() or not re.fullmatch(
            r"(hi|mr)_[0-9]{3}(?:\.txt|_(?:pcm|phone|float)\.wav|_aac\.m4a)", p.name) for p in paths):
        raise ValueError("Unexpected fixture")
    expected = {p.stem for p in paths if p.suffix != ".txt"}
    if not expected or {p.stem for p in paths if p.suffix == ".txt"} != {k.rsplit("_", 1)[0] for k in expected}:
        raise ValueError("Missing reference or recording")

    def shell(*args, stream=None):
        return subprocess.run(["adb", "-s", serial, "shell", "-T", *args], stdin=stream,
                              stdout=subprocess.PIPE, check=True).stdout.decode("utf-8", errors="replace")

    run_id = "public-" + uuid.uuid4().hex
    root = "cache/" + run_id
    shell("run-as", APP, "mkdir", "-p", "cache")
    shell("run-as", APP, "mkdir", root)
    try:
        for path in paths:
            with path.open("rb") as source:
                shell("run-as", APP, "sh", "-c", f"'cat > {root}/{path.name}'", stream=source)
        output = shell("am", "instrument", "-w", "-e", "publicAudio", run_id, "-e", "class",
                       APP + ".media.VoiceEvaluationTest#publicRecordings",
                       APP + ".test/androidx.test.runner.AndroidJUnitRunner")
        rows = [m for line in output.splitlines() if (m := RESULT.fullmatch(line))]
        if ("OK (1 test)" not in output.splitlines() or len(rows) != len(expected) or
                {m[1] for m in rows} != expected):
            raise ValueError("Incomplete Android measurement")
        print(HEADER)
        for match in rows:
            print(match[0])
    finally:
        shell("run-as", APP, "rm", "-r", root)


def read_results(lines):
    if next(lines, "").strip() != HEADER:
        raise ValueError("Unexpected columns")
    results = {}
    for line in lines:
        if not RESULT.fullmatch(line.strip()):
            raise ValueError("Invalid Android result")
        case, chars, edits, state, level, expected, actual, match, elapsed = line.strip().split(",")
        if (case in results or (match == "true" and expected != actual) or
                (state == "missing" and (level != "UNABLE" or edits != chars or actual != "0"))):
            raise ValueError("Duplicate or inconsistent Android result")
        results[case] = (int(chars), int(edits), state, level, int(expected), int(actual), match == "true")
    if not results:
        raise ValueError("Empty recording set")
    return results


def report(current, before=None):
    """Show every error, including empty hypotheses. Public speech never qualifies an S1 gate."""
    if before is not None and current.keys() != before.keys():
        raise ValueError("Mismatched recording sets")
    stats = defaultdict(Counter)
    regressions = []
    for case, (chars, edits, state, level, expected, actual, match) in current.items():
        lang, _, encoding = case.split("_")
        counts = stats[lang, encoding]
        # Counts are lower bounds. A substitution or a moved word may leave them unchanged.
        counts.update({"files": 1, "chars": chars, "edits": edits, state: 1, "negative_differences": int(not match),
                       "shortfall": max(0, expected - actual), "surplus": max(0, actual - expected),
                       "same_count_changed": int(not match and expected == actual)})
        if before is None:
            continue
        old_chars, old_edits, old_state, old_level, old_expected, old_actual, old_match = before[case]
        if chars != old_chars or expected != old_expected:
            raise ValueError("Reference changed")
        if (edits > old_edits or (old_match and not match) or
                (actual != old_actual and not match and
                 (abs(actual - expected) >= abs(old_actual - expected) or actual > expected)) or
                (old_state != "missing" and (state != old_state or level != old_level)) or
                (old_state == "missing" and level == "DANGER")):
            regressions.append(case)
    print("language,encoding,files,complete,partial,missing,edits,chars,cer_percent,negative_differences,"
          "negative_shortfall,negative_surplus,same_count_changed")
    for (lang, encoding), group in sorted(stats.items()):
        cer = 100 * group["edits"] / group["chars"]
        print(lang, encoding, *(group[key] for key in ("files", "complete", "partial", "missing", "edits", "chars")),
              f"{cer:.2f}", group["negative_differences"], group["shortfall"], group["surplus"],
              group["same_count_changed"], sep=",")
    if regressions:
        print("Inspect changed readings", ", ".join(sorted(regressions)), file=sys.stderr)
    return not regressions


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="command", required=True)
    for command in ("prepare", "conversations", "additional"):
        prep = commands.add_parser(command)
        prep.add_argument("source", type=Path)
        prep.add_argument("output", type=Path)
    test = commands.add_parser("run")
    test.add_argument("serial")
    test.add_argument("folder", type=Path)
    summary = commands.add_parser("report")
    summary.add_argument("current", type=Path)
    summary.add_argument("--before", type=Path)
    args = parser.parse_args()
    if args.command in ("conversations", "additional"):
        conversations(args.source, args.output, extra=args.command == "additional")
    elif args.command == "prepare":
        prepare(args.source, args.output)
    elif args.command == "report":
        with args.current.open(encoding="utf-8") as lines:
            current = read_results(lines)
        before = None
        if args.before:
            with args.before.open(encoding="utf-8") as lines:
                before = read_results(lines)
        sys.exit(0 if report(current, before) else 1)
    else:
        run(args.serial, args.folder)
