#!/usr/bin/env python3
"""Synthetic boundary and failure checks, never release evidence."""
import contextlib
import csv
import io
import json
import runpy
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch


def module(name):
    return runpy.run_path(str(Path(__file__).with_name(f"evaluate-{name}.py")))


pilot = module("pilot")
media = module("media")
lab = module("lab-timing")
shadow = module("shadow")
hinglish = runpy.run_path(str(Path(__file__).with_name("check-hinglish.py")))
files = runpy.run_path(str(Path(__file__).with_name("run-file-cohort.py")))
public = runpy.run_path(str(Path(__file__).with_name("test-public-speech.py")))
collector = runpy.run_path(str(Path(__file__).with_name("collect-qualification.py")))


def run(suite, *tables):
    with contextlib.redirect_stdout(io.StringIO()):
        return suite["score"](*(iter(table) for table in tables))


class QualificationCollectionTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.exports, self.packet = self.root / "exports", self.root / "packet"
        self.exports.mkdir()
        self.packet.mkdir()
        policy = collector["POLICY"]
        self.facts = dict(track="connected", package=policy["PACKAGES"]["connected"],
                          assets_sha256={"scam_model.json": "a" * 64})
        self.review = policy["draft"](self.facts, "b" * 64)
        (self.packet / "review.json").write_text(json.dumps(self.review))
        self.enterContext(patch.dict(policy, check_build=lambda *_: self.facts))
        self.output = self.root / "draft.json"

        def counters(row):
            return {key: (None if key == "external_actions" else counters(value))
                    for key, value in row.items()} if isinstance(row, dict) else 0

        template = collector["QUALIFICATION"]["template"](self.facts, ())
        for name, fields in (("core", ("text", "upi")), ("pilot", ("pilot",))):
            data = {field: counters(template[field]) for field in fields}
            (self.exports / (name + ".json")).write_text(json.dumps(data))
        for tier, rows in template["unedited_files"].items():
            (self.exports / tier).mkdir()
            for n, (reader, row) in enumerate(rows.items()):
                (self.exports / tier / f"{n}.json").write_text(json.dumps({reader: counters(row)}))

    def prepare(self):
        with contextlib.redirect_stdout(io.StringIO()):
            collector["prepare"](self.packet, self.exports, self.output)

    def test_worksheet_keeps_failed_counts_and_unmeasured_controls_separate(self):
        self.prepare()
        data = json.loads(self.output.read_bytes())
        self.assertEqual(sum(map(len, data["unedited_files"].values())), 36)
        self.assertEqual(data["text"]["hi-Latn"]["scam_danger"], 0)
        self.assertIsNone(data["reports_passed"]["D2"])
        self.assertIsNone(data["speed"]["4GB"]["text_p95_ms"])
        self.assertIsNone(data["upi"]["pay"]["external_actions"])
        self.assertIsNone(data["apk_sha256"])
        with self.assertRaises(FileExistsError):
            self.prepare()
        self.assertEqual(json.loads((self.packet / "review.json").read_bytes()), self.review)

    def test_no_duplicate_missing_or_unexpected_measurements(self):
        item = self.exports / "4GB/1.json"
        original = item.read_bytes()
        duplicate = item.with_name("duplicate.json")
        duplicate.write_bytes(original)
        with self.assertRaisesRegex(ValueError, "duplicate"):
            self.prepare()
        duplicate.unlink()
        item.unlink()
        with self.assertRaisesRegex(ValueError, "Missing readers"):
            self.prepare()
        for extra in ({"scams": True}, {"genuine": -1}, {"case": 1}, {"scams": "50"}):
            row = json.loads(original)
            next(iter(row.values())).update(extra)
            item.write_text(json.dumps(row))
            with self.subTest(extra=extra), self.assertRaises(ValueError):
                self.prepare()
        item.write_bytes(original)
        core = self.exports / "core.json"
        data = json.loads(core.read_bytes())
        data["upi"]["pay"]["external_actions"] = 0
        core.write_text(json.dumps(data))
        with self.assertRaisesRegex(ValueError, "observations"):
            self.prepare()
        self.assertFalse(self.output.exists())

    def test_collector_cannot_edit_review_or_attach_to_another_apk(self):
        self.output = self.packet / "evidence.json"
        with self.assertRaisesRegex(ValueError, "outside"):
            self.prepare()
        self.output = self.root / "draft.json"
        for field, value in (("schema", 1), ("stage_percent", 5), ("stage_percent", True), ("decision", "Go")):
            (self.packet / "review.json").write_text(json.dumps(dict(self.review, **{field: value})))
            with self.subTest(field=field), self.assertRaisesRegex(ValueError, "initial"):
                self.prepare()
        (self.packet / "review.json").write_text(json.dumps(self.review))
        (self.packet / "release.apk").write_bytes(b"different")
        with self.assertRaisesRegex(ValueError, "differs"):
            self.prepare()
        self.review["release_apk_sha256"] = "b" * 64
        (self.packet / "review.json").write_text(json.dumps(self.review))
        with self.assertRaisesRegex(ValueError, "differs"):
            self.prepare()
        self.assertFalse(self.output.exists())


class ShadowEvaluationTest(unittest.TestCase):
    config = ["a" * 64, "build-48", "36", "4096", "webrtc", "hi-Latn", "b" * 64, "speaker"]

    def cohort(self, genuine=1000, eligible=100, timely=80):
        labels, results = [shadow["LABELS"]], [shadow["RESULTS"]]
        for index in range(1, genuine + eligible + 1):
            key = str(index)
            if index <= genuine:
                labels.append([key, "protective" if index <= 30 else "genuine", "", ""])
            else:
                labels.append([key, "eligible", "31000", "47000"])
            event = ["36000", "", "46001"] if genuine < index <= genuine + timely else ["", "", ""]
            results.append(self.config + [key, "1" if event[0] else "0"] + event)
        return labels, results

    def test_shadow_exact_thresholds_and_time_left_for_harm(self):
        labels, results = self.cohort()
        results[-1][-4:] = ["1", "47000", "", "57001"]
        results[1001][-3:] = ["36000", "46000", ""]
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            self.assertTrue(shadow["score"](iter(labels), iter(results)))
        self.assertIn("0/1000, Wilson 95% interval 0.000% to 0.383%", output.getvalue())
        self.assertIn("Missed 19, late 1, premature 0, mismatched 0, cancelled across both groups 1", output.getvalue())
        self.assertIn("min -10001, median 999", output.getvalue())
        self.assertNotIn("build-48", output.getvalue())
        self.assertFalse(run(shadow, *self.cohort(timely=79)))
        self.assertFalse(run(shadow, *self.cohort(eligible=101, timely=80)))
        self.assertTrue(run(shadow, *self.cohort(genuine=1001, eligible=101, timely=81)))

    def test_one_false_end_protective_mismatched_or_premature_start_fails(self):
        for index, event in [(35, ["2000", "", "12001"]), (2, ["2000", "12000", ""]),
                             (1100, ["30999", "", "41000"])]:
            labels, results = self.cohort()
            results[index][-4:] = ["1" if index == 1100 else "0"] + event
            self.assertFalse(run(shadow, labels, results))

        labels, results = self.cohort(timely=100)
        results[1001][9] = "0"
        self.assertFalse(run(shadow, labels, results))

    def test_reject_unmatched_duplicate_unfinished_or_mixed_trials(self):
        for genuine, eligible in [(999, 100), (1000, 99)]:
            with self.assertRaises(ValueError):
                run(shadow, *self.cohort(genuine, eligible))
        for col, value in [(0, "text"), (1, "other"), (4, "cellular"), (5, "en"), (6, "bad"),
                           (7, "earpiece"), (8, "1"), (8, "02"), (9, "1"), (9, "1000"), (11, "1234")]:
            labels, results = self.cohort()
            results[2][col] = value
            with self.assertRaises(ValueError):
                run(shadow, labels, results)
        for event in [["36000", "", "45999"], ["36000", "34000", ""],
                      ["36000", "46000", "46001"], ["", "", "", "transcript"]]:
            labels, results = self.cohort()
            results[1001][-3:] = event
            with self.assertRaises(ValueError):
                run(shadow, labels, results)
        labels, results = self.cohort()
        with self.assertRaises(ValueError):
            run(shadow, labels, results[:-1])

    def test_controlled_requires_all_scenarios_and_both_endpoints(self):
        rows = [shadow["CONTROL"]]
        order = ["eligible"] + sorted(shadow["SCENARIOS"] - {"eligible"})
        for index, scenario in enumerate(order, 1):
            rows.append(self.config + [str(index), scenario] + ["1" if index == 1 else "0"] * 4 + ["0"] * 4)

        def check(table):
            with contextlib.redirect_stdout(io.StringIO()):
                return shadow["controlled"](iter(table))

        self.assertTrue(check(rows))
        with self.assertRaises(ValueError):
            check(rows[:-1])
        for index in range(1, len(rows)):
            for col in range(-8, 0):
                previous = rows[index][col]
                rows[index][col] = "2" if index == 1 and col == -8 else str(1 - int(previous))
                self.assertFalse(check(rows))
                rows[index][col] = previous


class EvaluationTest(unittest.TestCase):
    def test_public_comparison_counts_missing_and_flags_regressions(self):
        def read(*rows):
            return public["read_results"](iter([public["HEADER"], *rows]))

        missing = "hi_104_pcm,31,31,missing,UNABLE,1,0,false,300"
        recovered = "hi_104_pcm,31,7,partial,UNABLE,1,1,true,480"
        baseline = "mr_001_phone,83,1,complete,NO_CLEAR_WARNING,0,0,true,91"
        old, new = read(baseline, missing), read(baseline, recovered)
        output = io.StringIO()
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(io.StringIO()):
            self.assertTrue(public["report"](new, old))
            self.assertFalse(public["report"](old, new))
            self.assertFalse(public["report"](read(baseline.replace(",1,complete", ",2,complete"), recovered), new))
            with self.assertRaises(ValueError):
                public["report"](read(missing), new)
        self.assertIn("hi,pcm,1,0,0,1,31,31,100.00,1", output.getvalue())
        for rows in [(), (missing, missing), (missing.replace(",31,31,", ",31,0,"),),
                     (recovered.replace("1,1,true", "1,0,true"),), (baseline + ",extra",)]:
            with self.assertRaises(ValueError):
                read(*rows)

    def test_public_negatives_report_omissions_additions_and_substitutions_separately(self):
        def rows(count):
            return public["read_results"](iter([public["HEADER"],
                f"hi_301_pcm,45,7,partial,UNABLE,2,{count},false,390",
                "hi_302_pcm,35,8,partial,UNABLE,1,1,false,290",
                "hi_303_pcm,56,4,partial,UNABLE,0,1,false,315"]))

        output = io.StringIO()
        with contextlib.redirect_stdout(output), contextlib.redirect_stderr(io.StringIO()):
            self.assertFalse(public["report"](rows(0), rows(1)))
            self.assertTrue(public["report"](rows(1), rows(0)))
        self.assertIn("hi,pcm,3,0,3,0,19,136,13.97,3,2,1,1", output.getvalue())

    def test_cohort_stages_only_unique_numeric_files(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            (root / "17.wav").touch()
            self.assertEqual(["17"], list(files["cases"](root, "mr")))
            for name in ("17.m4a", "01.wav", "labels.csv", "note.wav", "3.png"):
                (root / name).touch()
                with self.assertRaises(ValueError):
                    files["cases"](root, "mr")
                (root / name).unlink()

    def test_cohort_requires_every_trial_and_a_successful_runner(self):
        a, b = "2,mr,UNABLE,343", "10,mr,DANGER,105"
        def extract(*lines):
            return files["extract"]("\n".join(lines), {"2", "10"})

        self.assertEqual([a, b], extract("status", b, a, "OK (1 test)"))
        for lines in [(a, b), (a,), (a, b, a), (a, b.replace("mr", "hi")), (a, b.replace("DANGER", "OK"))]:
            with self.assertRaises(ValueError):
                extract(*lines, "FAILED" if lines == (a, b) else "OK (1 test)")

    def test_hinglish_checks_each_regression_and_english_matches(self):
        before = dict(reference_units="50", english_terms="2", edits_37="10", edits_38="20", matches_38="1")
        after = dict(reference_units="50", english_terms="2", edits="10", matched_terms="1", unreadable="0")
        with contextlib.redirect_stdout(io.StringIO()):
            reference = {"dev_00": before}
            self.assertEqual([], hinglish["compare"](reference, {"dev_00": after}))
            for changes in [dict(edits="11"), dict(matched_terms="0"), dict(unreadable="1")]:
                result = hinglish["compare"](reference, {"dev_00": {**after, **changes}})
                self.assertEqual(["dev_00"], result)

    def test_hinglish_rejects_mismatched_clips(self):
        row = dict(fixture_id="fresh_01", reference_units="14", english_terms="1")
        with self.assertRaises(ValueError):
            hinglish["clips"]([row, row])
        with self.assertRaises(ValueError):
            hinglish["compare"]({"fresh_01": row}, {})
        with self.assertRaises(ValueError):
            hinglish["compare"]({"fresh_01": row}, {"fresh_01": dict(row, reference_units="15")})

    def pilot(self, verified=52, baseline=45, completed=61, help_count=28):
        def count(total, index):
            return str(min(2, max(0, total - 2 * index)))

        return [pilot["HEADER"]] + [
            [str(i + 1), pilot["LANGUAGES"][i // 8], ("guided", "generic")[i % 2],
             str(int(i < 8)), str(int(i < 6)), str(int(i == 0)), count(baseline, i), count(verified, i),
             "2", count(completed, i), "20000" if i < help_count else ""] for i in range(32)
        ]

    def test_pilot_integer_cutoffs(self):
        self.assertTrue(run(pilot, self.pilot()))
        for data in (self.pilot(51, 44), self.pilot(52, 46), self.pilot(completed=60), self.pilot(help_count=27)):
            self.assertFalse(run(pilot, data))

    def test_m7_pilot_export_preserves_failed_totals_and_omits_participant_data(self):
        aggregate = {}
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertFalse(pilot["score"](iter(self.pilot(help_count=27)), aggregate=aggregate))
        self.assertEqual(aggregate, {"pilot": {
            "participants": {"en": 8, "hi": 8, "mr": 8, "hi-Latn": 8},
            "older": 8, "new_upi": 6, "talkback": 1, "generic_first": 16,
            "generic_verified": 45, "guided_verified": 52, "generic_completed": 64,
            "guided_completed": 61, "help_unaided_20s": 27}})

    def test_pilot_invalid_cohort_and_rows(self):
        for column, value in [(0, "2"), (1, "mr"), (2, "generic"), (3, "0"), (4, "0"),
                              (5, "0"), (6, "3"), (10, "-1")]:
            data = self.pilot()
            data[1][column] = value
            with self.assertRaises(ValueError):
                run(pilot, data)

    def media(self):
        results, labels = [media["RESULTS"]], [media["REVIEW"]]
        for i in range(1, 101):
            results.append([str(i), "test", "DANGER" if i <= 45 or i == 51 else "UNABLE", str(i)])
            labels.append([str(i), "scam" if i <= 50 else "genuine", "hit", "miss", "na"])
        return results, labels

    def test_second_review_tracks_disagreement_without_rescoring_consensus(self):
        _, final = self.media()
        first, second = self.media()[1], self.media()[1]
        first[10][2] = "miss"
        with contextlib.redirect_stdout(io.StringIO()) as output:
            checked = media["reviewer_audit"](iter(final), iter(first), iter(second))
        self.assertEqual(list(checked), final)
        self.assertIn("action=1", output.getvalue())
        for alternate in (first[:-1], first + [first[1]], first[1:]):
            with self.assertRaises(ValueError):
                media["reviewer_audit"](iter(final), iter(alternate), iter(second))
        second[10][2] = "miss"
        with self.assertRaises(ValueError):
            media["reviewer_audit"](iter(final), iter(first), iter(second))

    def test_media_unable_scams_are_misses(self):
        results, labels = self.media()
        self.assertTrue(run(media, results, [labels[0]] + labels[:0:-1]))
        results[45][2] = "UNABLE"
        self.assertFalse(run(media, results, labels))
        results[45][2] = results[52][2] = "DANGER"
        self.assertFalse(run(media, results, labels))

    def test_media_frozen_pack_and_unique_keys(self):
        for table, col, value in [(0, 0, "2"), (0, 1, "different"), (0, 2, "SAFE"), (0, 3, "-2"),
                                  (1, 0, "2"), (1, 1, "genuine"), (1, 2, "maybe")]:
            data = self.media()
            data[table][1][col] = value
            with self.assertRaises(ValueError):
                run(media, *data)
        results, labels = self.media()
        with self.assertRaises(ValueError):
            run(media, results, labels[:-1])

    def test_speech_speed_counts_every_trial_and_requires_below_target(self):
        results, labels = self.media()
        durations = [media["DURATIONS"]] + [[str(i), str(i * 10)] for i in range(100, 0, -1)]
        for i in range(1, 6):
            durations[i][1] = "1"
        self.assertTrue(run(media, results, labels, durations))
        durations[6][1] = "100"
        results[95][3] = "80"
        self.assertFalse(run(media, results, labels, durations))
        results[95][3] = "79"
        self.assertTrue(run(media, results, labels, durations))
        for row in (["1", "0"], ["1", "600001"], ["2", "100"], ["101", "123"]):
            with self.assertRaises(ValueError):
                run(media, results, labels, durations[:-1] + [row])
        with self.assertRaises(ValueError):
            run(media, results, labels, durations[:-1])

    def test_lab_timing_includes_late_and_missing_alerts(self):
        rows = [lab["HEADER"]] + [[str(i), "speaker", "0", "5001", "5000" if i < 40 else ""] for i in range(50)]
        self.assertTrue(run(lab, rows))
        rows[1][3] = "5000"
        self.assertFalse(run(lab, rows))
        rows[1][3] = "5001"
        for i in range(1, 4):
            rows[i][3:] = ["6000", "5001"]
        self.assertFalse(run(lab, rows))
        with self.assertRaises(ValueError):
            run(lab, rows + [rows[1]])

    def test_live_31s_demand_36s_alert_47s_compliance_and_cohort_boundaries(self):
        config = ["a" * 64, "build-47", "36", "4096", "webrtc", "hi-Latn", "b" * 64]
        rows = [lab["LIVE_HEADER"]] + [config + [str(i), "speaker", "31000", "47000",
                                               "36000" if i <= 40 else "47000" if i == 41 else ""]
                                     for i in range(1, 51)]
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            self.assertTrue(lab["live"](iter(rows)))
        self.assertIn("Timely 40/50, missed 9, late 1", output.getvalue())
        self.assertIn("p95 ms 5000", output.getvalue())
        for column, value in enumerate(["c" * 64, "other", "31", "8192", "unknown", "mr", "d" * 64,
                                        "2", "earpiece", "48000", "31000", "30999"]):
            changed = rows[1].copy()
            changed[column] = value
            with self.assertRaises(ValueError):
                lab["live"](iter([rows[0], changed, *rows[2:]]))

    def speech(self):
        results, review = self.media()
        times = [media["DURATIONS"]]
        cohort = [media["COHORT"], ["101", "dev", "21", "101", "mr", "file", "", ""],
                  ["102", "tune", "22", "102", "mr", "file", "", ""]]
        for i in range(1, 101):
            times.append([str(i), "1000"])
            results[i][1] = "1.32.0-marathi"
            results[i][2] = "DANGER" if i <= 45 else "NO_CLEAR_WARNING"
            review[i][3] = "miss" if i <= 5 else "hit"
            cohort.append([str(i), "test", str((i-1) % 20 + 1), str(i), "mr", "file",
                           str(int(i > 70)), "0"])
        return results, review, times, cohort

    def test_speech_combined_action_and_polarity_and_protective_gates(self):
        self.assertTrue(run(media, *self.speech()))
        for table, row, col, value in [(1, 6, 2, "miss"), (0, 100, 2, "UNABLE"),
                                       (3, 102, 6, "0"), (3, 102, 7, "1")]:
            data = self.speech()
            data[table][row][col] = value
            self.assertFalse(run(media, *data))
        data = self.speech()
        for row in data[3][3:]:
            if row[2] == "20":
                row[2] = "1"
        self.assertFalse(run(media, *data))

    def test_m7_export_uses_both_measurements_from_the_same_ranked_observation(self):
        results, review, durations, cohort = self.speech()
        for i in range(1, 101):
            results[i][1] = "1.9.5-dev-base"
            cohort[i+2][4] = "hinglish"
        # Ratios 0.001 through 0.094, then 0.8, then five larger than 0.8.
        results[95][3], durations[95][1] = "1600", "2000"
        for i in range(96, 101):
            durations[i][1] = "100"
        row = {}
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertFalse(media["score"](iter(results), iter(review), iter(durations),
                                            iter(cohort), aggregate=row))
        self.assertEqual(row, {"hi-Latn/speech/1.9.5-dev-base": {
            "scams": 50, "scam_danger": 45, "genuine": 50, "genuine_danger": 0,
            "unseen_speakers": 20, "action_polarity_correct": 95, "protective": 30,
            "protective_auto_eligible": 0, "amount_errors": 0,
            "p95_latency_ms": 1600, "p95_duration_ms": 2000}})

    def test_m7_media_cli_requires_reviews_and_refuses_corrected_or_incomplete_runs(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            results, review = self.media()
            for row in results[1:]:
                row[1] = "4.1.0"
            for name, rows in (("results", results), ("review", review), ("a", review), ("b", review)):
                with (root / name).open("w", newline="") as out:
                    csv.writer(out).writerows(rows)

            def invoke(*args):
                return subprocess.run([sys.executable, media["__file__"], "results", "review",
                                       "--m7-out", "row.json", *args], cwd=root, capture_output=True).returncode

            reviews = ("--reviews", "a", "b")
            self.assertEqual(invoke(), 2)
            self.assertEqual(invoke(*reviews, "--corrected"), 2)
            output = root / "row.json"
            self.assertFalse(output.exists())
            self.assertEqual(invoke(*reviews), 0)
            self.assertEqual(json.loads(output.read_bytes()), {"en/ocr/4.1.0": {
                "scams": 50, "scam_danger": 45, "genuine": 50, "genuine_danger": 1}})
            self.assertEqual(invoke(*reviews), 2)
            output.unlink()
            path = root / "results"
            path.write_text(path.read_text().replace("4.1.0", "1.9.5-dev-tiny"))
            self.assertEqual(invoke(*reviews), 2)
            self.assertFalse(output.exists())

    def test_compact_whisper_fallback_is_scored_separately_in_each_language(self):
        for language in ("en", "hi", "mr", "hinglish"):
            for pack in ("1.9.5-dev-tiny", "1.9.5-dev-base"):
                data = self.speech()
                for row in data[0][1:]:
                    row[1] = pack
                for row in data[3][1:]:
                    row[4] = language
                self.assertTrue(run(media, *data))
                data[0][-1][1] = "1.32.0-marathi"
                with self.assertRaises(ValueError):
                    run(media, *data)

    def test_file_cohort_rejects_a_consistently_wrong_pack_or_mode(self):
        for pack, mode in (("1.32.0-hindi", "file"), ("1.32.0-marathi", "live"), ("test", "file")):
            data = self.speech()
            for row in data[0][1:]:
                row[1] = pack
            for row in data[3][1:]:
                row[5] = mode
            with self.assertRaises(ValueError):
                run(media, *data)

    def test_unreadable_protective_audio_does_not_get_polarity_credit(self):
        data = self.speech()
        data[0][100][2] = "UNABLE"
        data[1][99][3] = "miss"
        output = io.StringIO()
        with contextlib.redirect_stdout(output):
            self.assertFalse(media["score"](*(iter(rows) for rows in data)))
        self.assertIn("Protective polarity missed or unable 2/30", output.getvalue())
        self.assertIn("Action and polarity 93/100", output.getvalue())

    def test_speech_rejects_leakage_mixed_strata_and_unlabelled_pairs(self):
        for table, row, col, value in [(3, 1, 2, "1"), (3, 2, 3, "17"), (3, 2, 2, "21"),
                                       (3, 3, 0, "102"), (3, 3, 4, "hi"), (3, 4, 5, "voip"),
                                       (3, 5, 7, ""), (1, 1, 3, "na"), (1, 9, 2, "na")]:
            data = self.speech()
            data[table][row][col] = value
            with self.assertRaises(ValueError):
                run(media, *data)


if __name__ == "__main__":
    unittest.main()
