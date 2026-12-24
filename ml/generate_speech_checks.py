"""Rebuild the eight additional synthetic Android recordings separately from training."""

import argparse
import ctypes as c
import os
from pathlib import Path

import espeakng_loader as loader
from scipy.signal import resample_poly
from scipy.io import wavfile
import numpy as np

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("out", type=Path)
out = parser.parse_args().out
out.mkdir(parents=True, exist_ok=True)
lib = loader.load_library()
rate = lib.espeak_Initialize(2, 0, os.path.dirname(loader.get_data_path()).encode(), 0)
audio = []


@c.CFUNCTYPE(c.c_int, c.c_void_p, c.c_int, c.c_void_p)
def write(samples, count, events):
    if samples and count > 0:
        audio.append(c.string_at(samples, 2 * count))
    return 0


lib.espeak_SetSynthCallback(write)
for name, lang, speed, phrase in [
    ("hi-advice", "hi+f3", 165, "अपना पासवर्ड कभी किसी को मत बताओ।"),
    ("mr-advice", "mr+m4", 131, "तुमचा पासवर्ड कुणालाही सांगू नका."),
    ("mixed-advice", "hi+m2", 151, "अपना पिन किसी को भी शेयर मत करो।"),
    ("mr-neutral", "mr+f1", 162, "आज घर आले. उद्या दुकान बंद आहे."),
    ("hi-unknown", "hi+m3", 169, "रविवार को अस्पताल में क्रिकेट खेलते थे।"),
    ("mixed-demand", "hi+f4", 178, "मुझे अभी अपना ओटीपी बताओ।"),
    ("mr-demand", "mr+f3", 164, "मला तुमचा पिन लगेच सांगा."),
    ("hi-neutral", "hi+f2", 142, "नमस्ते आज स्कूल बंद है। कल ट्रेन से आना।"),
]:
    audio.clear()
    text = phrase.encode()
    if lib.espeak_SetVoiceByName(lang.encode()) != 0:
        raise RuntimeError(lang)
    lib.espeak_SetParameter(1, speed, 0)
    if lib.espeak_Synth(text, len(text) + 1, 0, 1, 0, 1, None, None) != 0:
        raise RuntimeError(name)
    x = np.frombuffer(b"".join(audio), dtype="<i2").astype("float32")
    wavfile.write(
        out / (name + ".wav"), 16000, resample_poly(x, 16000, rate).clip(-32768, 32767).astype("<i2")
    )
