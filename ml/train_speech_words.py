"""Build the optional short-clip word recognizer from randomized, offline synthetic speech."""

import argparse
import ctypes as c
import multiprocessing as mp
import os
import random
from pathlib import Path

import numpy as np
from scipy import signal

COMMON = """बैंक मोबाइल फोन कॉल स्क्रीन शेयर मैसेज पासवर्ड ओटीपी कोड पिन अकाउंट ब्लॉक
लॉक अपडेट पेमेंट ट्रांसफर आधार एटीएम कार्ड डेबिट क्रेडिट कैश पुलिस लोन ऑनलाइन
पैसे पैसा केवाईसी रिफंड क्यूआर यूपीआई नंबर ऐप लिंक कैमरा फॉर्म चेक मेल बैलेंस
पासबुक घर दुकान काम समय ऑफिस स्कूल कल आज ट्रेन पानी खाना ठीक नमस्ते मदद
सुरक्षा गलत बंद चालू सरकारी डॉक्टर टिकट दोस्त परिवार टीवी गाड़ी पता ग्राहक
पास बाहर बाजार फोटो संदेश बैंकिंग वीडियो रिचार्ज राशन डाउनलोड तुरंत जल्दी""".split()
HI = """कभी नहीं मत ना किसी कोई को भी किसीको कभीभी किसीसे किसीका अपना अपनी आपका आपके आपकी
मुझे मैं हम तुम आप ये यह वह और में से है हैं पर का की के लिए बिना अभी तुरंत
बताइए बताओ बताएं बताना बता बोलो बोलिए भेजें भेजो दर्ज डालें डालो दबाएं करें करो
दें दो देना दीजिए लेना पैसे भुगतान मिलेगा मिलेंगे वापस लीजिए चाहिए अपना खाता खाते
होगा हो होगा जाएगा जाएगी दिया रही रहा कर करिए रखो सुनिए पूछेंगे पूछता पूछना
सावधान धोखा गिरफ्तार गिरफ्तारी अधिकारी गुप्त ज़रूरी किसीभी देर मिनट समझाओ पढ़ो पढ़िए""".split()
MR = """खाते खाता खातं तुमचे तुमचा तुमची तुमच्या आपले आपला आपली आमचे माझे माझा
होईल हो आहे आहे मी मला आम्ही तुम्ही कोणाला कोणालाही कुणाला कुणालाही त्यांना आणि एक
नका नाही नको कधी कधीही नये आज उद्या लगेच ताबडतोब तातडीने सांगा सांगू सांगायचा सांगावा
बोला पाठवा पाठवू टाका द्या देऊ देणे करा करू करावा शेअर बँक उघडा मिळेल मिळतील
मिळवण्यासाठी परतावा अटक पोलीस रुपये पैसे थांबा तपासा बरोबर पाणी जेवण नंतर कुठे आले
आता झाले लागेल कळवा सुरक्षित फसवणूक गरज विचारत मागत दाखवा दहा वाचा वाचून""".split()
# Unknown words keep the classifier from mapping every sound to one of its known terms.
OTHER = """संगीत समझ रंग बिल कागज अंधेरा पहाड़ नदी रस्ता दरवाजा किचन सोफा चाबी पतंग
गाना मित्र पुस्तक सामान सिनेमा महिना पुढे मागे यात्रा गप्पा मौसम खराब भाषा शहर सब्जी
शाम खिड़की सुबह क्रिकेट अस्पताल कथा हात दूध गणित सोमवार भारत दिल्ली मुंबई पुणे
परीक्षा बस फल कामगार लाल सुंदर माणूस जाता जाता गाँव सस्ता कहानी पहिला दूसरा हवा
दुपार रात्री सार्वजनिक आनंद रास्ता देखना जल्दीसे एकत्र चला पहले पूछकर सड़क
अनुमति मेहनत दुकानें पुस्तकालय पैदल सफर सड़क पेड़ समुद्र फसल बुधवार""".split()
VOCAB = ["<other>"] + sorted(set(COMMON + HI + MR))
INDEX = {word: i for i, word in enumerate(VOCAB)}
MELS, WIDTH, HOP, SIZE = 48, 96, 320, 512
SEED = 3601


# Separately trained acoustic check. Retain original IDs for alignment, with
# extra travel, everyday, banking and refusal vocabulary in the second model.
EXTRA_HI = """आना जाना आएगा सुबह शाम बोलना भूलकर भेजना बताती बताइये रुक जाओ
बैंकवाले रविवार सोमवार मंगलवार अस्पताल भेजिए करना अगर भेजोगे सावधानी
पासकोड सुरक्षित डरिए घबराओ दिखाओ लाना स्टेशन बस कभीभी बताना रुकिए""".split()
EXTRA_MR = """नकोस नयेत सांगितले होऊ देत द्यायचा पाठवायचे सावध रहा द्यावे
कधीच उघडू बोलू करायचे तपासून घ्या येणार घरी शाळा सकाळी संध्याकाळी भेटू जाऊ या""".split()


def use_verifier():
    global SEED, VOCAB, INDEX, HI, MR, OTHER, DILATIONS
    SEED = 4207
    # Long inflections can span more than 40 frames. Include the onset
    # when classifying a shared suffix at a slow speaking rate.
    DILATIONS = [1, 1, 2, 4, 8, 16, 8, 2, 1]
    HI = list(dict.fromkeys(HI + EXTRA_HI))
    MR = list(dict.fromkeys(MR + EXTRA_MR))
    VOCAB = VOCAB + sorted(set(HI + MR) - set(VOCAB))
    INDEX = {word: i for i, word in enumerate(VOCAB)}
    OTHER = [word for word in OTHER if word not in INDEX]


def filters():
    edges = 700 * (np.exp(np.linspace(np.log1p(60 / 700), np.log1p(7600 / 700), MELS + 2)) - 1)
    slope = edges[:, None] - np.fft.rfftfreq(SIZE, 1 / 16000)
    return np.maximum(
        0, np.minimum(-slope[:-2] / np.diff(edges)[:-1, None], slope[2:] / np.diff(edges)[1:, None])
    ).astype("float32")


BANK = filters()
WINDOW = np.hanning(SIZE).astype("float32")


def features(x):
    frames = np.lib.stride_tricks.sliding_window_view(x, SIZE)[::HOP]
    power = np.abs(np.fft.rfft(frames * WINDOW)) ** 2
    mel = np.log(np.maximum(power @ BANK.T, 1e-7))
    return ((mel - mel.mean(axis=0)) / (mel.std(axis=0) + 0.8)).astype("float32")


class Event(c.Structure):
    _fields_ = [
        ("type", c.c_int),
        ("unique", c.c_uint),
        ("pos", c.c_int),
        ("length", c.c_int),
        ("time", c.c_int),
        ("sample", c.c_int),
        ("data", c.c_void_p),
        ("id", c.c_long),
    ]


def synthesize(batch):
    import espeakng_loader as loader

    lib = loader.load_library()
    rate = lib.espeak_Initialize(2, 0, os.path.dirname(loader.get_data_path()).encode(), 0)
    events, audio = [], []

    @c.CFUNCTYPE(c.c_int, c.c_void_p, c.c_int, c.POINTER(Event))
    def collect(buf, count, items):
        if buf and count > 0:
            audio.append(c.string_at(buf, count * 2))
        i = 0
        while items[i].type:
            e = items[i]
            if e.type == 1:
                events.append((e.time, phrase[e.pos - 1 : e.pos - 1 + e.length]))
            i += 1
        return 0

    lib.espeak_SetSynthCallback(collect)
    part, count, out, verifier, narrow = batch
    if verifier:
        use_verifier()
    seed = SEED + part + (20_000 if narrow else 0)
    rng = random.Random(seed)
    noise = np.random.default_rng(seed)
    samples = []
    for _ in range(count):
        lang = rng.choice(["hi", "mr"])
        accent = rng.choice(["", "", "", "+f1", "+m2", "+f3", "+m3", "+f4", "+m4"])
        if verifier and rng.random() < 0.25:
            accent = rng.choice(["+f2", "+m1", "+m5"])
        if lib.espeak_SetVoiceByName((lang + accent).encode()) != 0:
            raise RuntimeError("Unrecognized voice")
        lib.espeak_SetParameter(1, rng.randint(118, 195), 0)
        lib.espeak_SetParameter(3, rng.randint(35, 66), 0)
        terms = list(dict.fromkeys(COMMON + (HI if lang == "hi" else MR)))
        words = [rng.choice(OTHER if rng.random() < 0.12 else terms) for _ in range(10)]
        # Random word order and a variable sentence break. No evaluation utterances as inputs.
        pause = rng.randrange(2, 9)
        phrase = " ".join(words[:pause]) + ". " + " ".join(words[pause:]) + "."
        data = phrase.encode()
        events.clear()
        audio.clear()
        if lib.espeak_Synth(data, len(data) + 1, 0, 1, 0, 1, None, None) != 0:
            raise RuntimeError("Synthesis failed")
        x = np.frombuffer(b"".join(audio), dtype="<i2").astype("float32") / 32768
        x = signal.resample_poly(x, 16000, rate)
        offset = rng.randrange(3000)
        x = np.pad(x, (offset, rng.randrange(8200)))
        if rng.random() < 0.55:
            x = x + noise.normal(0, 10 ** rng.uniform(-4.6, -2.4), len(x)).astype("float32")
        if narrow:
            # Match the 8 kHz mono input clock in Samples.append. Include
            # both simple averaging and a band-limited downsampling filter.
            if rng.random() < 0.5:
                x = signal.resample_poly(x, 1, 2)
            else:
                x = (x[:len(x)//2*2:2] + x[1::2]) * 0.5
            x = np.repeat(x, 2)
        f = features(x)
        labels = np.zeros(len(f), dtype=np.int64)
        for j, (ms, word) in enumerate(events):
            end = events[j + 1][0] if j + 1 < len(events) else len(x) / 16
            # Let long inflected words reach the next word. The verifier
            # handles pauses separately using the signal below.
            stop = end if verifier else min(ms + 680, end)
            labels[
                max(0, round((ms + offset / 16 - 16) / 20)) : round(
                    (stop + offset / 16 - 16) / 20
                )
            ] = INDEX.get(word, 0)
        if verifier:
            # Give long silences the same reject label as out-of-vocabulary
            # words. Preserve quiet consonants at word boundaries.
            power = np.mean(np.lib.stride_tricks.sliding_window_view(x, SIZE)[::HOP] ** 2, axis=1)
            quiet = np.convolve((power > 0.0001).astype(int), np.ones(7), mode="same") == 0
            labels[quiet] = 0
        samples.append((f, labels))
    np.savez(
        out,
        x=np.concatenate([f for f, _ in samples]),
        y=np.concatenate([y for _, y in samples]),
        n=np.array([len(y) for _, y in samples]),
    )


def generate(root, verifier, narrow):
    root.mkdir(parents=True, exist_ok=True)
    count = (1000 if verifier else 900) if narrow else (1600 if verifier else 1000)
    with mp.Pool(3 if narrow else 5, maxtasksperchild=1) as pool:
        pool.map(synthesize, [(i, count, root / f"part-{i}.npz", verifier, narrow)
                              for i in range(10)], chunksize=1)


DILATIONS = [1, 1, 2, 4, 8, 2, 1]


def network():
    import torch.nn as nn

    layers = []
    channels = MELS
    for d in DILATIONS:
        layers.extend(
            [
                nn.Conv1d(channels, WIDTH, 3, padding=d, dilation=d, bias=False),
                nn.BatchNorm1d(WIDTH),
                nn.ReLU(),
                nn.Dropout(0.06),
            ]
        )
        channels = WIDTH
    return nn.Sequential(*layers, nn.Conv1d(WIDTH, len(VOCAB), 1))


def train(root):
    import time
    import torch

    torch.set_num_threads(4)
    torch.manual_seed(SEED)
    device = torch.device("mps" if torch.backends.mps.is_available() else "cpu")

    def load(parts):
        data = [np.load(root / f"part-{i}.npz") for i in parts]
        x, y = [torch.from_numpy(np.concatenate([a[key] for a in data])) for key in ["x", "y"]]
        n = len(x) // 160 * 160
        return (
            x[:n].view(-1, 160, MELS).transpose(1, 2).contiguous().to(device),
            y[:n].view(-1, 160).to(device),
        )

    x, y = load(range(9))
    vx, vy = load([9])
    print(x.shape, device, len(VOCAB))
    model = network().to(device)
    optimizer = torch.optim.AdamW(model.parameters(), lr=0.003)
    epochs = 16
    schedule = torch.optim.lr_scheduler.CosineAnnealingLR(optimizer, epochs, eta_min=0.0002)
    weights = torch.ones(len(VOCAB))
    weights[0] = 0.5
    criterion = torch.nn.CrossEntropyLoss(weight=weights.to(device))
    batch = 64
    for epoch in range(epochs):
        start = time.time()
        model.train()
        total = 0
        for j, idx in enumerate(torch.randperm(x.size(0), device=device).split(batch)):
            optimizer.zero_grad(set_to_none=True)
            loss = criterion(model(x[idx]), y[idx])
            loss.backward()
            optimizer.step()
            total = total + loss.detach()
            if epoch == 0 and j % 50 == 0:
                print(j, loss.item(), time.time() - start)
        schedule.step()
        with torch.no_grad():
            model.eval()
            preds = torch.cat([model(b).argmax(1) for b in vx.split(batch)])
            accuracy = (preds == vy).float().mean().item()
            known = ((preds == vy) & (vy > 0)).sum().item() / (vy > 0).sum().item()
        print(
            epoch + 1,
            round(total.item() / (j + 1), 3),
            round(accuracy, 4),
            round(known, 4),
            round(time.time() - start, 2),
        )
        torch.save(model.state_dict(), root / "model.pt")


def export(root, assets, stem):
    import torch

    model = network()
    model.load_state_dict(torch.load(root / "model.pt", map_location="cpu", weights_only=True))
    model.eval()
    with (assets / f"{stem}.dat").open("wb") as dest:
        WINDOW.astype("<f4").tofile(dest)
        BANK.astype("<f4").tofile(dest)
        for i in range(len(DILATIONS) + 1):
            conv = model[i * 4]
            if i < len(DILATIONS):
                conv = torch.nn.utils.fusion.fuse_conv_bn_eval(conv, model[i * 4 + 1])
            conv.bias.detach().numpy().astype("<f4").tofile(dest)
            conv.weight.detach().numpy().transpose(2, 1, 0).astype("<f4").tofile(dest)
    (assets / f"{stem}.txt").write_text("\n".join(VOCAB) + "\n", encoding="utf-8")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["generate", "train", "export"])
    parser.add_argument("root", type=Path)
    parser.add_argument("--assets", type=Path, default=Path("app/src/main/assets"))
    parser.add_argument("--verifier", action="store_true")
    parser.add_argument("--narrow", action="store_true")
    args = parser.parse_args()
    if args.verifier and args.action != "generate":
        use_verifier()
    if args.action == "generate":
        generate(args.root, args.verifier, args.narrow)
    elif args.action == "train":
        train(args.root)
    else:
        stem = "indic-check" if args.verifier else "indic-words"
        export(args.root, args.assets, stem + ("-8k" if args.narrow else ""))
