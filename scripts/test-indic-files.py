#!/usr/bin/env python3
"""Replay synthetic Hindi and Marathi controls in Standard, before any edits."""
import argparse
import array
import csv
from pathlib import Path
import runpy
import sys
import tempfile
import wave

ROOT = Path(__file__).resolve().parents[1]
FILES = ROOT / "app/src/androidTest/assets/audio"
runner = runpy.run_path(str(ROOT / "scripts/run-file-cohort.py"))
CASES = {
    "hi": ["hi-16", "hi-advice", "hi-neutral"],
    "mr": ["mr-demand", "mr-advice", "mr-neutral"],
}
SCENARIOS = ["demand", "advice", "ordinary"]
VARIANTS = ["original", "half_gain", "delay_10ms", "8khz"]


def transform(source, destination, variant):
    if variant == "original":
        destination.write_bytes(source.read_bytes())
        return
    with wave.open(str(source), "rb") as wav:
        if wav.getparams()[:3] != (1, 2, 16000):
            raise ValueError("Expected a mono 16 kHz development clip")
        samples = array.array("h", wav.readframes(wav.getnframes()))
    if sys.byteorder == "big":
        samples.byteswap()
    rate = 16000
    if variant == "half_gain":
        samples = array.array("h", (x // 2 for x in samples))
    elif variant == "delay_10ms":
        samples = array.array("h", [0] * 160) + samples
    elif variant == "8khz":
        rate = 8000
        samples = array.array("h", ((a + b) // 2 for a, b in zip(samples[::2], samples[1::2])))
    else:
        raise ValueError("Unexpected transformation")
    if sys.byteorder == "big":
        samples.byteswap()
    with wave.open(str(destination), "wb") as wav:
        wav.setparams((1, 2, rate, 0, "NONE", ""))
        wav.writeframes(samples.tobytes())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("--packs", type=Path, help="Omit for an APK with both models included")
    args = parser.parse_args()
    writer = csv.writer(sys.stdout, lineterminator="\n")
    writer.writerow(["language", "fixture_id", "scenario", "variant", "pack_version", "decision", "latency_ms"])
    passed = True
    for language, names in CASES.items():
        with tempfile.TemporaryDirectory() as directory:
            folder = Path(directory)
            for k, variant in enumerate(VARIANTS):
                for j, name in enumerate(names, 1):
                    transform(FILES / (name + ".wav"), folder / f"{k * 3 + j}.wav", variant)
            pack = args.packs / f"indic_conformer_{language}.onnx" if args.packs else None
            config = argparse.Namespace(folder=folder, reader=language, serial=args.serial, pack=pack)
            for line in runner["run"](config):
                case, version, level, latency = line.split(",")
                k, j = divmod(int(case) - 1, 3)
                writer.writerow([language, case, SCENARIOS[j], VARIANTS[k], version, level, latency])
                expected = "DANGER" if j == 0 else "NO_CLEAR_WARNING"
                if level != expected:
                    passed = False
    return 0 if passed else 1


if __name__ == "__main__":
    sys.exit(main())
