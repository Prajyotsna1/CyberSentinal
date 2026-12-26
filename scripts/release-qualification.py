"""Aggregate M7 qualification for a compact consumer APK. Never ingest participant records."""
from pathlib import Path
import runpy

MEDIA = runpy.run_path(str(Path(__file__).with_name("evaluate-media.py")))
PILOT = runpy.run_path(str(Path(__file__).with_name("evaluate-pilot.py")))
LANGUAGES = ("en", "hi", "mr", "hi-Latn")
TIERS = ("4GB", "6-8GB", "above-8GB")
# Version labels emitted by FileCohortTest and SHA-256 constants compiled into the readers.
PACKS = {
    "4.1.0": "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2",
    "1.9.5-dev-tiny": "be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21",
    "1.9.5-dev-base": "60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe",
    "1.32.0-hindi": "915c71e04dd7e5378a4057fdebb252b3a587188e4e99db6d7ce0909ad5ad05fa",
    "1.32.0-marathi": "1ea81e55c4b9b12624c9d02a5b9c1b6f7c871c78a55ff52d333f81cb5136eaf2",
}


def template(facts, reports):
    decisions = dict.fromkeys(("scams", "scam_danger", "genuine", "genuine_danger"))
    speech = dict(decisions, unseen_speakers=None, action_polarity_correct=None, protective=None,
                  protective_auto_eligible=None, amount_errors=None, p95_latency_ms=None, p95_duration_ms=None)
    readers = {"en/ocr/4.1.0": decisions}
    for language in LANGUAGES:
        group = "hinglish" if language == "hi-Latn" else language
        for version in sorted(MEDIA["FILE_PACKS"][group]):
            readers[f"{language}/speech/{version}"] = speech
    return {
        "package": facts["package"], "apk_sha256": None,
        "classifier_sha256": facts["assets_sha256"]["scam_model.json"], "packs_sha256": PACKS.copy(),
        "reports_passed": dict.fromkeys(reports),
        "fluent_reviewers": {lang: [None, None] for lang in LANGUAGES},
        "text": {lang: decisions.copy() for lang in LANGUAGES},
        "upi": {group: dict(trials=None, correct=None, external_actions=None)
                for group in ("receipt", "pay", "unspecified", "invalid")},
        "unedited_files": {tier: {key: row.copy() for key, row in readers.items()} for tier in TIERS},
        "speed": {tier: dict(cold_help_p95_ms=None, text_p95_ms=None, memory_p95_mib=None,
                             battery_and_thermal_reported=None) for tier in TIERS},
        "pilot": dict(participants=dict.fromkeys(LANGUAGES), older=None, new_upi=None, talkback=None,
                      generic_first=None, generic_verified=None, guided_verified=None,
                      generic_completed=None, guided_completed=None, help_unaided_20s=None),
    }


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def structure(value, expected, name):
    if isinstance(expected, dict):
        require(isinstance(value, dict) and value.keys() == expected.keys(), f"Wrong fields in {name}")
        for key, child in expected.items():
            structure(value[key], child, f"{name}/{key}")
    elif expected is not None:
        require(value == expected, f"Wrong {name}")


def counts(row, limit=None):
    return all(type(n) is int and n >= 0 and (limit is None or n <= limit) for n in row.values())


def classification(row):
    return (counts(row) and row["scams"] == row["genuine"] == 50 and 45 <= row["scam_danger"] <= 50
            and row["genuine_danger"] <= 1)


def validate(data, facts, apk, reports):
    """Reject malformed or misbound summaries. Return all missed gates in a completed review."""
    expected = template(facts, reports)
    require(isinstance(apk, str) and len(apk) == 64, "Missing qualification APK digest")
    expected["apk_sha256"] = apk
    # Reviewer labels are independent, anonymous references in the written report.
    for lang in LANGUAGES:
        expected["fluent_reviewers"][lang] = None
    structure(data, expected, "qualification")
    failed = []
    for gate, passed in data["reports_passed"].items():
        require(type(passed) is bool, f"Missing outcome for {gate}")
        if not passed:
            failed.append(gate)
    for lang, reviewers in data["fluent_reviewers"].items():
        require(isinstance(reviewers, list) and len(reviewers) == 2
                and all(isinstance(r, str) and r.strip() for r in reviewers), f"Missing reviewers for {lang}")
        if reviewers[0].strip().casefold() == reviewers[1].strip().casefold():
            failed.append(f"two-speaker-review/{lang}")
    for lang, row in data["text"].items():
        if not classification(row):
            failed.append(f"text/{lang}")
    for group, row in data["upi"].items():
        if not (counts(row) and row["trials"] == row["correct"] >= 30 and row["external_actions"] == 0):
            failed.append(f"upi/{group}")
    for tier, files in data["unedited_files"].items():
        for name, row in files.items():
            passed = classification(row)
            if "/speech/" in name:
                # Use the latency and clip duration from the same nearest-rank observation.
                passed = (passed and 20 <= row["unseen_speakers"] <= 100
                          and 95 <= row["action_polarity_correct"] <= 100
                          and 30 <= row["protective"] <= 100 and row["protective_auto_eligible"] == 0
                          and row["amount_errors"] <= 100 and row["p95_duration_ms"] <= 600_000
                          and 5 * row["p95_latency_ms"] < 4 * row["p95_duration_ms"])
            if not passed:
                failed.append(f"{tier}/{name}")
    for tier, row in data["speed"].items():
        times = {k: v for k, v in row.items() if k != "battery_and_thermal_reported"}
        if not (counts(times) and row["cold_help_p95_ms"] <= 2000 and row["text_p95_ms"] <= 500
                and row["memory_p95_mib"] > 0 and row["battery_and_thermal_reported"] is True):
            failed.append(f"speed/{tier}")
    pilot = data["pilot"]
    people = pilot["participants"]
    totals = {k: v for k, v in pilot.items() if k != "participants"}
    if not (counts(people) and set(people.values()) == {8} and counts(totals, 64)
            and 8 <= pilot["older"] <= 32 and 6 <= pilot["new_upi"] <= 32
            and 1 <= pilot["talkback"] <= 32 and pilot["generic_first"] == 16
            and pilot["help_unaided_20s"] <= 32
            and PILOT["passes"](pilot["generic_verified"], pilot["guided_verified"],
                                pilot["generic_completed"], pilot["guided_completed"], pilot["help_unaided_20s"])):
        failed.append("M2-usability")
    return failed
