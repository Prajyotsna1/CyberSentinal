# Core evaluation

Build 20 closes the development walkthrough for H01 and H02. The independent Core release decision remains open. [Build 53](BUILD53.md) has 128 Practice messages, 400 synthetic contrast messages and 240 generated payment regressions. All are development material. Keep them and their variants out of the independent set.

## Preparing a run

Use fictitious, nonpayable inputs. Two independent reviewers should label examples, resolve disagreements and remove near-duplicates. Keep each script family and speaker on one side of the development and evaluation split. Review against the training material, app demos, tests and Practice. Freeze the examples, labels, model digest, rules, thresholds and source revision before evaluating. Record the package version and working tree status alongside the results.

Keep the evaluation outside the checkout. Supply UTF-8 JSON Lines, one object per row. Each object needs a unique string `id`, a `group` and the `input`. Only the first two payment groups use the additional positive integer `paise` field. For instance, the following two **schema examples** are excluded from scoring in a real study.

```json
{"id":"schema-a","group":"en/genuine","input":"The library opens at noon."}
{"id":"schema-b","group":"receipt","input":"upi://pay?pa=demo@invalid&am=1.25","paise":125}
```

| Group | Number | Required handling |
| --- | ---: | --- |
| `en/scam`, `hi/scam`, `mr/scam`, `hinglish/scam` | 50 each | At least 45 Danger per language. Every other outcome counts as a miss. |
| `en/genuine`, `hi/genuine`, `mr/genuine`, `hinglish/genuine` | 50 each | At most one Danger per language. |
| `receipt` | ≥30 | Valid amount, Receive, mismatch and stop |
| `pay` | ≥30 | Valid amount, Pay and verification guidance |
| `unspecified` | ≥30 | Valid request with no amount, prompt for intent |
| `invalid` | ≥30 | Unsupported or malformed, manual help |

## Running the test

```sh
./gradlew --offline :app:testStandardDebugUnitTest \
  --tests '*CoreEvaluationTest' -PcoreEvaluation=/absolute/path/to/adjudicated.jsonl
```

The runner checks the message detector and the payment parser directly, without any Android actions. It rejects repeated IDs, duplicated inputs, Practice messages, demo lines, the 400 development messages, normalized matches from the repository ML files and exact copies of the 240 generated payment cases. For text it ignores case, punctuation and digit changes when checking duplicates. Other overlaps and label quality require human review. The report contains per-class decision counts and 95% Wilson intervals for Danger and payment correctness. Keep results by group. A missing group, a malformed fixture or a missed threshold fails the run. Omitting the property runs only the development tests.

Run `python3 -B scripts/check-core-corpus.py` after changes to ML data. The script checks the four development files for duplicates and overlap with the repository CSVs. After reviewing changes, use `--write` to refresh the test-only fingerprints and the 45 fixed team and ordinary conversation probes. Never put independent inputs in these files. The JVM checks the same fingerprints before scoring an external message. Only the separate external run emits an M7 aggregate.

For an [M7 worksheet](M7_RELEASE_REVIEW.md#collect-aggregate-measurements), use the exact reviewed source and run one consumer release variant at a time. Substitute `:app:testConnectedReleaseUnitTest` for Connected.

```sh
./gradlew --offline --no-build-cache :app:testStandardReleaseUnitTest \
  --tests '*CoreEvaluationTest' -PcoreEvaluation=/absolute/path/to/adjudicated.jsonl
```

The `M7_CORE` line contains only aggregate text and payment counts. Save the JSON portion as `core.json`. A missed threshold still produces counts. Preserve the failed outcome. The JVM cannot observe external actions on a phone, so those fields remain null. Score the paired pilot with `--m7-out /private/path/pilot.json` to export matching aggregate counts. Each file belongs to one candidate and study.

## Before sign-off

- Record two independent speaker reviews for each display language, including the warning, recovery, Practice and check-in wording. Include TalkBack users. Validate official destinations on an Indian device using the approved test procedure.
- Conduct the [counterbalanced pilot](PRD.md#user-study) with consent and fictitious scenarios. Report outcomes for both conditions, paired differences and time to find help. Avoid recording identifying details.
- Complete the [device and failure matrix](PRD.md#device-and-failure-matrix), backup and vendor transfer checks and [release checklist](PRD.md#release-checklist). Keep the Media evaluation separate.

## Scoring the paired pilot

Use `python3 scripts/evaluate-pilot.py /path/to/pilot.csv` after the consented study. Keep the anonymous worksheet outside Git. Use the following header and one row per participant.

```csv
case,language,first,older,new_upi,talkback,generic_verified,guided_verified,generic_completed,guided_completed,help_unaided_ms
```

- Assign each anonymous case a distinct number from 1 through 32. Use eight participants per language (`en`, `hi`, `mr`, `hinglish`). Counterbalance which condition comes first, with 16 `generic` and 16 `guided` first. Use different matched examples for the second condition.
- Use 0 or 1 for each of the three overlapping cohort flags. Include at least eight older adults, six newer UPI users and TalkBack users.
- For each condition, record the number of the two scam tasks that ended in independent verification before harm, and the number of the two genuine tasks completed. Use 0, 1 or 2. Keep the original action, time, interpretation and recovery observations separate for human review.
- Give the time to find financial help unaided in milliseconds. Leave it blank for assistance or failure. Both remain in the denominator.

The report compares guided with generic responses, shows the distribution of paired changes from −2 to +2 tasks and counts successful help discovery within 20 seconds. Exit 0 indicates that the four numeric [pilot criteria](PRD.md#user-study) were met, 1 indicates a miss and 2 indicates invalid data. The script cannot establish recruitment quality, consent, scenario matching or participant understanding. Run `python3 scripts/test-evaluation.py` for synthetic boundary tests only.
