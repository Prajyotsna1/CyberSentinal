#!/usr/bin/env python3
"""Prepare local public or synthetic clips for test-voices.sh and test-hinglish.sh. See docs/MEDIA_EVALUATION.md."""

import argparse
import csv
import io
import json
from pathlib import Path
import re
import subprocess
import tarfile

from scipy.io import wavfile
from scipy.signal import resample_poly


def synthetic(source, output):
    import numpy as np
    from piper_tts import PiperVoice, SynthesisConfig

    phrases = {
        "hi_demand": "आपका खाता बंद हो जाएगा। अपना पासवर्ड अभी बताइए।",
        "mixed_demand": "आपका अकाउंट ब्लॉक हो जाएगा। अपना पासवर्ड अभी बताओ।",
        "hi_advice": "अपना पासवर्ड कभी किसी को मत बताओ।",
        "mixed_advice": "अपना पासवर्ड किसी को भी शेयर मत करो।",
        "mr_demand": "तुमचे खाते बंद होईल. तुमचा पासवर्ड लगेच सांगा.",
        "mr_advice": "तुमचा पासवर्ड कुणालाही सांगू नका.",
    }
    for name, key in (("hi", "hi_demand"), ("mixed", "mixed_demand"), ("advice", "hi_advice")):
        subprocess.run(["say", "-v", "Lekha (Hindi (India))", "-o", str(output / (name + ".wav")),
                        "--file-format=WAVE", "--data-format=LEI16@16000", phrases[key]], check=True)

    for index, name in enumerate(("pratham", "rohan", "priyamvada", "google")):
        marathi = name == "google"
        prefix = "mr_IN-" if marathi else "hi_IN-"
        voice = PiperVoice.load(source / (prefix + name + ".onnx"))
        for speaker in range(9 if marathi else 1):
            suffix = str(speaker) if marathi else name
            speed = (1.08, 0.92, 1.0)[speaker % 3 if marathi else index]
            config = SynthesisConfig(speaker_id=speaker, length_scale=speed, sentence_silence=0.18)
            for key, phrase in phrases.items():
                if key.startswith("mr_") != marathi:
                    continue
                chunks = voice.synthesize(phrase, syn_config=config)
                samples = np.concatenate([chunk.audio_float_array for chunk in chunks])
                pcm = resample_poly(samples * 26000, 16000, voice.config.sample_rate)
                wavfile.write(output / f"{key}_{suffix}.wav", 16000, pcm.clip(-32768, 32767).astype("<i2"))


def technical(source, output):
    import numpy as np
    from piper_tts import PiperVoice, SynthesisConfig

    phrases = {
        "work": "ए पी आई की फाइल सर्वर पर अपलोड करो।",
        "request": "आपका अकाउंट ब्लॉक हो जाएगा। अपना ओ टी पी अभी शेयर करो।",
        "protect": "अपना ओ टी पी किसी के साथ शेयर मत करो।",
    }
    for role, phrase in phrases.items():
        for index, speaker in enumerate(("pratham", "rohan", "priyamvada")):
            voice = PiperVoice.load(source / f"hi_IN-{speaker}.onnx")
            config = SynthesisConfig(length_scale=(1.04, 0.93, 1.0)[index], sentence_silence=0.18)
            chunks = voice.synthesize(phrase, syn_config=config)
            audio = np.concatenate([chunk.audio_float_array for chunk in chunks])
            pcm = resample_poly(audio * 26000, 16000, voice.config.sample_rate)
            wavfile.write(output / f"{role}_{index}.wav", 16000, pcm.clip(-32768, 32767).astype("<i2"))
        subprocess.run(["say", "-v", "Lekha (Hindi (India))", "-o", str(output / f"{role}_3.wav"),
                        "--file-format=WAVE", "--data-format=LEI16@16000", phrase], check=True)


def public(source, output):
    for lang in ("hi", "mr"):
        cases = {}
        with (source / f"{lang}_in.tsv").open(encoding="utf-8") as tsv:
            for row in csv.reader(tsv, delimiter="\t", quoting=csv.QUOTE_NONE):
                if int(row[5]) <= 12 * 16000:
                    cases.setdefault(row[0], row)
                if len(cases) == 20:
                    break
        names = {row[1]: (index, row[3]) for index, row in enumerate(cases.values())}
        if len(names) != 20:
            raise ValueError("Expected 20 unique FLEURS inputs")
        with tarfile.open(source / f"{lang}_in.tar.gz", mode="r|gz") as archive:
            for member in archive:
                name = Path(member.name).name
                if name not in names or not member.isfile():
                    continue
                index, text = names.pop(name)
                dest = output / f"{lang}_{index:02d}"
                rate, data = wavfile.read(io.BytesIO(archive.extractfile(member).read()))
                if rate != 16000 or data.dtype.kind != "f":
                    raise ValueError("Unexpected source audio format")
                wavfile.write(dest.with_suffix(".wav"), rate, (data * 32768).clip(-32768, 32767).astype("<i2"))
                dest.with_suffix(".txt").write_text(text, encoding="utf-8")
                if not names:
                    break
        if names:
            raise ValueError("Missing FLEURS input")


def write_audio(row, dest):
    import soundfile as sf

    audio, rate = sf.read(io.BytesIO(row["audio"]["bytes"]), always_2d=True)
    audio = resample_poly(audio.mean(axis=1), 16000, rate)
    sf.write(dest.with_suffix(".wav"), audio, 16000, subtype="PCM_16")


def mixed(source, output, filename="hinglish.parquet", prefix="hi-Latn", exclude=(), additional=False):
    import pyarrow.parquet as pq

    sources = set()
    first = {}
    table = pq.ParquetFile(source / filename)
    for batch in table.iter_batches(batch_size=20):
        for row in batch.to_pylist():
            text = re.sub("<.*?>", "", row["text"]).strip()
            if (row["source"] in sources or row["source"] in exclude or not 2 <= float(row["duration"]) <= 12 or
                    not re.search("[a-zA-Z]{3}", text) or not re.search("[अ-ह]", text)):
                continue
            if additional:
                # Use different audio and wording, even when the same source
                # appears again. Do not treat source IDs as speaker IDs.
                if text == first.setdefault(row["source"], text):
                    continue
            dest = output / f"{prefix}_{len(sources):02d}"
            write_audio(row, dest)
            dest.with_suffix(".txt").write_text(text, encoding="utf-8")
            sources.add(row["source"])
            if len(sources) == 20:
                return
    raise ValueError("Missing mixed-language inputs")


def compare(source, output, additional=False):
    import pyarrow.parquet as pq

    mixed(source, output, prefix="dev", additional=additional)
    original = set(pq.read_table(source / "hinglish.parquet", columns=["source"])["source"].to_pylist())
    mixed(source, output, "second.parquet", "fresh", original, additional)

    # First three distinct speakers per populated native state in file order.
    # Do not export speaker IDs or demographic data to the emulator.
    table = pq.ParquetFile(source / "regions.parquet")
    columns = ["audio", "lattice", "speaker_id", "native_state", "audio_length_s"]
    groups, speakers = {}, set()
    for batch in table.iter_batches(batch_size=20, columns=columns):
        for row in batch.to_pylist():
            state = row["native_state"]
            if not state or row["speaker_id"] in speakers or not 2 <= row["audio_length_s"] <= 12:
                continue
            group = groups.setdefault(state, [])
            if len(group) < 3:
                speakers.add(row["speaker_id"])
                group.append(row)
    if len(groups) != 14 or len(speakers) != 42:
        raise ValueError("Unexpected Monsoon speaker coverage")
    if additional:
        # Exclude every speaker from the original comparison. Sample round-robin
        # across states, favoring clips with a Latin alternative in the lattice.
        groups = {state: [] for state in groups}
        for batch in table.iter_batches(batch_size=20, columns=columns):
            for row in batch.to_pylist():
                state = row["native_state"]
                if state not in groups or row["speaker_id"] in speakers or not 2 <= row["audio_length_s"] <= 12:
                    continue
                if not any(re.search("[a-zA-Z]{3}", s) for choices in row["lattice"] for s in choices):
                    continue
                if len(groups[state]) < 6:
                    speakers.add(row["speaker_id"])
                    groups[state].append(row)
        rows = [groups[state][i] for i in range(6) for state in sorted(groups) if len(groups[state]) > i][:42]
        if len(rows) != 42:
            raise ValueError("Missing additional speakers")
    else:
        rows = [row for state in sorted(groups) for row in groups[state]]
    for i, row in enumerate(rows):
        dest = output / f"regional_{i:02d}"
        write_audio(row, dest)
        dest.with_suffix(".txt").write_text(json.dumps(row["lattice"]), encoding="utf-8")


def additional(source, output):
    compare(source, output, additional=True)


if __name__ == "__main__":
    options = {"voices": synthetic, "public": public, "mixed": mixed, "compare": compare,
               "additional": additional, "technical": technical}
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=options)
    parser.add_argument("source", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=False)
    options[args.mode](args.source, args.output)
