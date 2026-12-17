"""
Scam-TYPE evaluation on whole calls (ml/data/type_eval.csv, never used for training).

Reports, for a model.json:
  line  - scam type of each line alone (argmax over the 6 scam classes)
  app   - the app's current rule: type of the highest-risk 3-line window
  agg   - proposed rule: add up each scam class's probability over every window of the call

Usage: python eval_scam_type.py --model ../app/src/main/assets/scam_model.json
"""
import argparse
import json
from collections import Counter, defaultdict

import numpy as np
import pandas as pd


class Model:
    def __init__(self, path):
        m = json.load(open(path, encoding="utf-8"))
        self.labels = m["labels"]
        self.vocab = m["vocabulary"]
        self.idf = np.array(m["idf"])
        k = len(self.labels)
        self.w = np.array(m["weights"]).reshape(-1, k)
        self.b = np.array(m["intercept"])
        self.lo, self.hi = m["ngram_min"], m["ngram_max"]
        self.benign = self.labels.index(m.get("benign_label", "benign"))

    def proba(self, text):
        counts = defaultdict(int)
        for w in text.lower().split():
            w = " " + w + " "
            for n in range(self.lo, self.hi + 1):
                off = 0
                grams = [w[off:off + n]]
                while off + n < len(w):
                    off += 1
                    grams.append(w[off:off + n])
                for g in grams:
                    j = self.vocab.get(g)
                    if j is not None:
                        counts[j] += 1
                if off == 0:
                    break
        x = np.zeros(len(self.idf))
        for j, c in counts.items():
            x[j] = (1 + np.log(c)) * self.idf[j]
        nrm = np.linalg.norm(x)
        if nrm:
            x /= nrm
        z = x @ self.w + self.b
        e = np.exp(z - z.max())
        return e / e.sum()

    def scam_type(self, p):
        q = p.copy()
        q[self.benign] = -1
        return self.labels[int(q.argmax())]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--model", required=True)
    ap.add_argument("--data", default="data/type_eval.csv")
    ap.add_argument("--fp", default="data/fp_probe.csv", help="ordinary calls that must not raise a red alert")
    args = ap.parse_args()

    m = Model(args.model)
    df = pd.read_csv(args.data, dtype=str, keep_default_na=False)

    line_ok = [m.scam_type(m.proba(t)) == y for t, y in zip(df.text, df.label)]
    print(f"line-level type accuracy: {sum(line_ok)}/{len(line_ok)} = {np.mean(line_ok):.0%}")

    app_ok, agg_ok, rows = 0, 0, []
    for cid, g in df.groupby("call_id", sort=False):
        lines, truth = list(g.text), g.label.iloc[0]
        windows = [" ".join(lines[max(0, i - 2): i + 1]) for i in range(len(lines))]
        probs = [m.proba(w) for w in windows]
        risks = [1 - p[m.benign] for p in probs]
        app_type = m.scam_type(probs[int(np.argmax(risks))])
        total = np.sum(probs, axis=0)
        agg_type = m.scam_type(total)
        app_ok += app_type == truth
        agg_ok += agg_type == truth
        rows.append((cid, truth, app_type, agg_type, max(risks)))
    n = len(rows)
    print(f"call-level type accuracy  app rule: {app_ok}/{n} = {app_ok / n:.0%}   aggregated: {agg_ok}/{n} = {agg_ok / n:.0%}")
    print("\nwrong calls:")
    for cid, truth, a, g, r in rows:
        if a != truth or g != truth:
            print(f"  {cid:24s} truth={truth:15s} app={a:15s} agg={g:15s} max_risk={r:.2f}")
    per = Counter()
    tot = Counter()
    for cid, truth, a, g, r in rows:
        tot[truth] += 1
        per[truth] += g == truth
    print("\naggregated, per type: " + ", ".join(f"{k} {per[k]}/{tot[k]}" for k in sorted(tot)))

    # False alarms on ordinary calls, using the app's red-alert rule
    # (a scam class is the top class AND 1 - P(benign) >= 0.60).
    fp = pd.read_csv(args.fp, dtype=str, keep_default_na=False)
    red = []
    for t in fp.text:
        p = m.proba(t)
        risk = 1 - p[m.benign]
        if risk >= 0.60 and int(p.argmax()) != m.benign:
            red.append((risk, m.labels[int(p.argmax())], t))
    print(f"\nfalse red alerts on ordinary calls: {len(red)}/{len(fp)}")
    for risk, lab, t in sorted(red, reverse=True):
        print(f"  {risk:.2f} {lab:15s} {t}")


if __name__ == "__main__":
    main()
