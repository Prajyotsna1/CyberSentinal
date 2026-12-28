"""
CyberSentinel on-device scam classifier: dataset checks -> training -> evaluation -> model.json export.

Model: char n-gram TF-IDF (analyzer='char_wb', n=2..5, sublinear tf, l2 norm) + multinomial Logistic Regression.
The exported model.json is read by app/.../detection/ScamClassifier.kt, which re-implements the exact same
maths in Kotlin. A separate, synthetic test resource checks parity without publishing evaluation text.

Usage (local or Colab):
    python train_scam_classifier.py --train data/dataset.csv --test data/test.csv --out out
    python train_scam_classifier.py --train data/dataset.csv --test data/test.csv --check-only
    python train_scam_classifier.py ... --install      # also copies model.json into the app's assets/

CSV columns: text,label,language,source
"""

from __future__ import annotations

import argparse
import json
import re
import shutil
import sys
import unicodedata
from datetime import datetime, timezone
from pathlib import Path

import numpy as np
import pandas as pd

LABELS = ["courier", "kyc_bank", "digital_arrest", "loan_lottery", "job_task", "investment", "benign"]
BENIGN = "benign"
LANGUAGES = {"en", "hi", "hinglish", "mr"}
TARGET_PER_CLASS = 200
TARGET_TEST_PER_CLASS = 30

NGRAM_RANGE = (2, 5)
APP_ASSET = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "assets" / "scam_model.json"


# ----------------------------------------------------------------------------------------------
# Dataset checks
# ----------------------------------------------------------------------------------------------

def normalise(text: str) -> str:
    """Used only for duplicate / leakage detection, not for training."""
    t = unicodedata.normalize("NFKC", str(text)).lower()
    t = re.sub(r"[^\w\s]", " ", t)
    return re.sub(r"\s+", " ", t).strip()


def load_csv(path: Path, name: str) -> pd.DataFrame:
    df = pd.read_csv(path, dtype=str, keep_default_na=False, encoding="utf-8")
    missing = {"text", "label", "language", "source"} - set(df.columns)
    if missing:
        sys.exit(f"[{name}] missing columns: {sorted(missing)}")
    for col in ("text", "label", "language", "source"):
        df[col] = df[col].str.strip()
    df["label"] = df["label"].str.lower()
    df["language"] = df["language"].str.lower()
    df["source"] = df["source"].str.lower()
    return df


def check_dataset(df: pd.DataFrame, name: str, target: int) -> tuple[pd.DataFrame, list[str]]:
    problems: list[str] = []
    n0 = len(df)

    empty = df["text"] == ""
    if empty.any():
        problems.append(f"{empty.sum()} empty text rows dropped")
    df = df[~empty]

    bad_label = ~df["label"].isin(LABELS)
    if bad_label.any():
        problems.append(f"{bad_label.sum()} rows with unknown label dropped: {sorted(df.loc[bad_label, 'label'].unique())}")
    df = df[~bad_label]

    bad_lang = ~df["language"].isin(LANGUAGES)
    if bad_lang.any():
        problems.append(f"{bad_lang.sum()} rows with unknown language (allowed {sorted(LANGUAGES)}): "
                        f"{sorted(df.loc[bad_lang, 'language'].unique())}")

    df = df.assign(_norm=df["text"].map(normalise))
    conflicts = (df.groupby("_norm")["label"].nunique() > 1).sum()
    if conflicts:
        raise ValueError(f"{name}: {conflicts} conflicting labels. Resolve before deduplication.")
    dup = df.duplicated("_norm", keep="first")
    if dup.any():
        problems.append(f"{dup.sum()} duplicate texts dropped")
    df = df[~dup]

    print(f"\n=== {name}: {len(df)} usable rows (of {n0}) ===")
    table = (df.groupby("label")
               .agg(rows=("text", "size"),
                    synthetic=("source", lambda s: (s == "synthetic").sum()),
                    en=("language", lambda s: (s == "en").sum()),
                    hi=("language", lambda s: (s == "hi").sum()),
                    hinglish=("language", lambda s: (s == "hinglish").sum()),
                    mr=("language", lambda s: (s == "mr").sum()))
               .reindex(LABELS, fill_value=0))
    print(table.to_string())
    short = table[table["rows"] < target]
    if len(short):
        problems.append(f"below target of {target}/class: " + ", ".join(f"{k}={v}" for k, v in short["rows"].items()))
    for p in problems:
        print(f"  ! {p}")
    return df, problems


def check_leakage(train: pd.DataFrame, test: pd.DataFrame) -> pd.DataFrame:
    leaked = test["_norm"].isin(set(train["_norm"]))
    if leaked.any():
        print(f"\n  ! {leaked.sum()} test rows also appear in training data - removed from test set:")
    return test[~leaked]


# ----------------------------------------------------------------------------------------------
# Training / evaluation / export
# ----------------------------------------------------------------------------------------------

def build_vectorizer(n_docs: int, max_features: int):
    from sklearn.feature_extraction.text import TfidfVectorizer
    return TfidfVectorizer(
        analyzer="char_wb",
        ngram_range=NGRAM_RANGE,
        lowercase=True,
        sublinear_tf=True,
        norm="l2",
        min_df=2 if n_docs >= 300 else 1,
        max_features=max_features,
        dtype=np.float64,
    )


def evaluate(y_true, y_pred, out: Path, title: str) -> dict:
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    from sklearn.metrics import (ConfusionMatrixDisplay, classification_report, confusion_matrix,
                                 precision_recall_fscore_support)

    report = classification_report(y_true, y_pred, labels=LABELS, zero_division=0, output_dict=True)
    print("\n" + classification_report(y_true, y_pred, labels=LABELS, zero_division=0, digits=3))

    # What the app actually acts on: scam (any non-benign class) vs benign.
    yt = np.array([y != BENIGN for y in y_true])
    yp = np.array([y != BENIGN for y in y_pred])
    p, r, f, _ = precision_recall_fscore_support(yt, yp, average="binary", zero_division=0)
    fp_benign = int((~yt & yp).sum())
    print(f"Scam-vs-benign: precision={p:.3f} recall={r:.3f} F1={f:.3f}  "
          f"(benign calls wrongly flagged: {fp_benign} of {int((~yt).sum())})")

    cm = confusion_matrix(y_true, y_pred, labels=LABELS)
    fig, ax = plt.subplots(figsize=(8, 7))
    ConfusionMatrixDisplay(cm, display_labels=LABELS).plot(ax=ax, cmap="Blues", xticks_rotation=45, colorbar=False)
    ax.set_title(title)
    fig.tight_layout()
    fig.savefig(out / "confusion_matrix.png", dpi=160)
    plt.close(fig)

    per_class = {k: {"precision": round(v["precision"], 4), "recall": round(v["recall"], 4),
                     "f1": round(v["f1-score"], 4), "support": int(v["support"])}
                 for k, v in report.items() if k in LABELS}
    return {
        "accuracy": round(report["accuracy"], 4),
        "macro_f1": round(report["macro avg"]["f1-score"], 4),
        "scam_vs_benign": {"precision": round(p, 4), "recall": round(r, 4), "f1": round(f, 4),
                           "benign_false_positives": fp_benign},
        "per_class": per_class,
        "confusion_matrix": {"labels": LABELS, "matrix": cm.tolist()},
    }


# Deliberately independent of both CSV sets. Test-only resource, never an Android asset.
PARITY_TEXTS = (
    "", "hello", "Repeat   this phrase twice twice.", "The red bus arrived on time.",
    "Please check the parcel reference at the counter.", "Never share your verification code.",
    "Your account will close today. Give your PIN.", "The gallery opens at nine.",
    "आज दुकान कितने बजे खुलेगी?", "अपना पासवर्ड कभी मत बताओ।", "मला ओटीपी सांगा.",
    "आज घरी उशिरा येईन.", "Refund ke liye PIN mat dena.", "Kya mera order aa gaya?",
    "UPI payment के लिए दबाव", "Courier शुल्क ₹२५",
)


def write_parity(model: dict, path: Path) -> None:
    """Exercise sklearn's analyzer against exactly the rounded, exported parameters."""
    from sklearn.feature_extraction.text import TfidfVectorizer
    vec = TfidfVectorizer(analyzer=model["analyzer"], vocabulary=model["vocabulary"],
                          ngram_range=(model["ngram_min"], model["ngram_max"]),
                          lowercase=model["lowercase"], sublinear_tf=model["sublinear_tf"],
                          norm=model["norm"])
    vec.fit([""])
    vec.idf_ = np.asarray(model["idf"])
    weights = np.asarray(model["weights"]).reshape(-1, len(model["labels"]))
    z = vec.transform(PARITY_TEXTS) @ weights + model["intercept"]
    e = np.exp(z - z.max(axis=1, keepdims=True))
    probabilities = e / e.sum(axis=1, keepdims=True)
    fixtures = [{"text": t, "proba": row.round(8).tolist()} for t, row in zip(PARITY_TEXTS, probabilities)]
    path.write_text(json.dumps(fixtures, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def export_model(vec, clf, n_train: int, path: Path) -> None:
    labels = [str(c) for c in clf.classes_]
    vocab = {str(k): int(v) for k, v in vec.vocabulary_.items()}
    n_features = len(vocab)
    coef = clf.coef_  # (n_classes, n_features)

    # Round to keep the file small; fixtures are computed from the *rounded* model so the
    # Kotlin parity test checks exactly what ships.
    idf = np.round(vec.idf_, 6)
    coef_r = np.round(coef, 6)
    intercept = np.round(clf.intercept_, 6)

    model = {
        "format": "cybersentinel-tfidf-lr-v1",
        "trained_at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
        "labels": labels,
        "benign_label": BENIGN,
        "analyzer": "char_wb",
        "ngram_min": NGRAM_RANGE[0],
        "ngram_max": NGRAM_RANGE[1],
        "lowercase": True,
        "sublinear_tf": True,
        "norm": "l2",
        "n_features": n_features,
        "n_train": n_train,
        "vocabulary": vocab,
        "idf": idf.tolist(),
        # Feature-major layout: weights[j * n_classes + k] = coef[k][j] (fast sparse dot product on device).
        "weights": coef_r.T.reshape(-1).tolist(),
        "intercept": intercept.tolist(),
    }
    path.write_text(json.dumps(model, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    write_parity(model, path.with_name("shipped_parity.json"))
    print(f"\nExported {path} ({path.stat().st_size / 1e6:.2f} MB, {n_features} features, {len(labels)} classes)")


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--train", type=Path, nargs="+", required=True, help="one or more training CSVs (merged)")
    ap.add_argument("--test", type=Path, help="hand-written held-out test CSV (never used for training)")
    ap.add_argument("--out", type=Path, default=Path("out"))
    ap.add_argument("--C", type=float, default=4.0, help="inverse regularisation strength")
    ap.add_argument("--max-features", type=int, default=30000)
    ap.add_argument("--check-only", action="store_true")
    ap.add_argument("--install", action="store_true", help=f"copy model.json to {APP_ASSET}")
    args = ap.parse_args()

    # Keep evaluation reports and test inputs outside any Android source set.
    if (APP_ASSET.parents[2] in args.out.resolve().parents or args.out.resolve() == APP_ASSET.parents[2]):
        ap.error("Use an output directory outside app/src. Use --install for the sanitized model.")
    from sklearn.linear_model import LogisticRegression
    from sklearn.model_selection import train_test_split

    train_raw = pd.concat([load_csv(p, p.name) for p in args.train], ignore_index=True)
    print("\nTraining sources: " + ", ".join(f"{p.name} ({len(load_csv(p, p.name))})" for p in args.train))
    print(train_raw["source"].value_counts().to_string())
    train_df, _ = check_dataset(train_raw, "TRAIN", TARGET_PER_CLASS)

    honest_test = False
    test_df = None
    if args.test and args.test.exists():
        test_df, _ = check_dataset(load_csv(args.test, "TEST"), "TEST", TARGET_TEST_PER_CLASS)
        test_df = check_leakage(train_df, test_df)
        honest_test = len(test_df) > 0
    if args.check_only:
        return

    if not honest_test:
        print("\n" + "!" * 90 +
              "\n  No usable --test file: evaluating on a random 20% split of the TRAINING data."
              "\n  These numbers are NOT valid for the report - write the hand-made test set (step 7)."
              "\n" + "!" * 90)
        train_df, test_df = train_test_split(train_df, test_size=0.2, random_state=42, stratify=train_df["label"])

    args.out.mkdir(parents=True, exist_ok=True)
    vec = build_vectorizer(len(train_df), args.max_features)
    x_train = vec.fit_transform(train_df["text"])
    clf = LogisticRegression(C=args.C, max_iter=3000, class_weight="balanced")
    clf.fit(x_train, train_df["label"])

    y_pred = clf.predict(vec.transform(test_df["text"]))
    title = "Held-out test set" if honest_test else "Random split of training data (NOT for report)"
    metrics = evaluate(list(test_df["label"]), list(y_pred), args.out, title)
    metrics["evaluated_on"] = "hand_written_test_set" if honest_test else "random_split_of_training_data"
    metrics["n_test"] = int(len(test_df))

    # Step 10 helper: what the model gets wrong, to guide new training data.
    wrong = test_df.assign(predicted=y_pred)[lambda d: d["label"] != d["predicted"]]
    wrong[["text", "label", "predicted", "language", "source"]].to_csv(args.out / "misclassified.csv", index=False)
    (args.out / "metrics.json").write_text(json.dumps(metrics, indent=2), encoding="utf-8")
    print(f"Wrote {args.out / 'confusion_matrix.png'}, metrics.json, misclassified.csv ({len(wrong)} rows)")

    model_path = args.out / "model.json"
    export_model(vec, clf, len(train_df), model_path)

    if args.install:
        APP_ASSET.parent.mkdir(parents=True, exist_ok=True)
        resources = APP_ASSET.parents[2] / "test/resources"
        resources.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(args.out / "shipped_parity.json", resources / "shipped_parity.json")
        shutil.copyfile(model_path, APP_ASSET)
        print(f"Installed into app: {APP_ASSET}")


if __name__ == "__main__":
    main()
