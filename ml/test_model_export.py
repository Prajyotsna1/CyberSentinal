"""Build 51 regression checks. Run with the training environment, without any private input."""
import csv
import json
from pathlib import Path
import runpy
import shutil
import subprocess
import sys
import tempfile
import unittest
from zipfile import ZipFile

import train_scam_classifier as trainer

ROOT = Path(__file__).resolve().parents[1]
AUDIT = runpy.run_path(str(ROOT / "scripts/check-packages.py"))
CANARY = "test-only-sentence-f4c0f29e-70de-4654-b782"


class ExportTest(unittest.TestCase):
    def test_normalised_conflicts_are_fatal_before_duplicates_are_removed(self):
        rows = trainer.pd.DataFrame([
            ["Hello there.", "benign", "en", "synthetic"],
            ["hello there!", "courier", "en", "synthetic"]
        ], columns=["text", "label", "language", "source"])
        with self.assertRaisesRegex(ValueError, "conflicting labels"):
            trainer.check_dataset(rows, "TEST", 1)

    def test_install_publishes_only_model_parameters(self):
        with tempfile.TemporaryDirectory() as folder:
            # Exercise the real --install path in a throwaway project.
            root = Path(folder)
            script = root / "ml/train_scam_classifier.py"
            script.parent.mkdir()
            shutil.copyfile(trainer.__file__, script)
            held_out = root / "evaluation.csv"
            held_out.write_text(f"text,label,language,source\n{CANARY},benign,en,synthetic\n")
            command = [sys.executable, script, "--train", ROOT / "ml/data/dataset.csv",
                       "--test", held_out, "--install", "--out", root / "results"]
            subprocess.run(command, check=True, stdout=subprocess.DEVNULL, cwd=root)
            app = root / "app/src"
            asset = app / "main/assets/scam_model.json"
            fixtures = app / "test/resources/shipped_parity.json"
            self.assertEqual([asset], [p for p in (app / "main").rglob("*") if p.is_file()])
            self.assertEqual(asset.read_bytes(), (root / "results/model.json").read_bytes())
            self.assertNotIn(CANARY, asset.read_text())
            self.assertNotIn("parity_fixtures", json.loads(asset.read_text()))
            self.assertEqual([case["text"] for case in json.loads(fixtures.read_text())],
                             list(trainer.PARITY_TEXTS))
            self.assertNotIn(CANARY, fixtures.read_text())

    def test_release_checker_rejects_extra_examples_and_changed_weights(self):
        raw = trainer.APP_ASSET.read_bytes()
        AUDIT["check_classifier"](raw)
        model = json.loads(raw)
        for extra in ("parity_fixtures", "test_examples", "metrics"):
            with self.assertRaises(SystemExit):
                AUDIT["check_classifier"](json.dumps({**model, extra: [CANARY]}).encode())
        model["weights"][0] += 0.01
        with self.assertRaises(SystemExit):
            AUDIT["check_classifier"](json.dumps(model).encode())

    def test_both_parity_resources_match_current_parameters(self):
        with tempfile.TemporaryDirectory() as folder:
            output = Path(folder) / "parity.json"
            resources = ROOT / "app/src/test/resources"
            for asset, fixture in ((trainer.APP_ASSET, "shipped_parity.json"),
                                   (resources / "scam_model_fixture.json", "seed_parity.json")):
                model = json.loads(asset.read_text())
                self.assertNotIn("parity_fixtures", model)
                self.assertNotIn("metrics", model)
                trainer.write_parity(model, output)
                self.assertEqual(output.read_bytes(), (resources / fixture).read_bytes())


def verify_packages(paths):
    with (ROOT / "ml/data/team_test_seed.csv").open() as f:
        excluded = {row["text"].encode() for row in csv.DictReader(f)} | {CANARY.encode()}
    cases = ROOT / "app/src/test/resources/build53"
    for fixture in cases.glob("messages/*.txt"):
        for line in fixture.read_text().splitlines():
            excluded.update(text.encode() for text in line.split("|"))
    for path in paths:
        with ZipFile(path) as archive:
            prefix = "base/" if path.suffix == ".aab" else ""
            model = archive.read(prefix + "assets/scam_model.json")
            AUDIT["check_classifier"](model)
            if model != trainer.APP_ASSET.read_bytes():
                raise ValueError(f"Stale model in {path}")
            for member in archive.namelist():
                data = archive.read(member)
                if "build53/" in member or any(example in data for example in excluded):
                    raise ValueError(f"Evaluation text in {path.name} / {member}")
        print(f"{path.name} passed model and example checks")


if __name__ == "__main__":
    if sys.argv[1:2] == ["--packages"]:
        if len(sys.argv) < 3:
            sys.exit("Supply at least one APK or AAB")
        verify_packages(map(Path, sys.argv[2:]))
    else:
        unittest.main()
