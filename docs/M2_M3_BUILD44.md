# Build 44 · Checking spoken negatives and account access

**1.19.0-dec-preview** · [Requirements](PRD_V5.md) · [Build 43 baseline](M2_M3_BUILD43.md) · [Account data map](M3_DATA_MAP.md)

M2 and M3 remain in development. **M4 stays on hold.** The Standard debug APK includes the pinned Hindi and Marathi packs for arm64 Android 12 or later. Choose **Home → Check an audio file**, select हिन्दी or मराठी and listen to the recording before confirming a draft. Check who was asked to act, any negative, and any spoken amount. If a draft is unclear, cancel and type the message. Recognition errors remain possible even in drafts marked complete.

## M2 · What changed

- [IndicReader](../app/src/main/java/com/example/scamcallmonitor/media/IndicReader.kt) now records word onset times and scores while decoding. The app checks both vocabulary entries for Marathi नाही. A weak score can request another listen. It cannot add a negative on its own.
- [NegationCheck](../app/src/main/java/com/example/scamcallmonitor/media/NegationCheck.kt) rechecks at most one boundary per chunk. Two different windows must agree on the negative, the next word and their timing. This covers a dropped word, a weak Hindi ही and a clipped beginning. The first pass must score at least 0.70. Both local negative onsets must score at least 0.30 and one must reach 0.45. These are development thresholds. The passes use the same model and can share errors.
- A weak Hindi ने at the end can mask a clipped नहीं. With both preceding words intact the reader checks two overlapping windows, with a negative score of at least 0.15 in both and 0.25 in one. If the immediately preceding word is weak and disputed, a third window must confirm the earlier word and final negative at the same times. Each negative score must reach 0.20 and two must reach 0.30. The disputed word becomes **…**. Digits and negative words block this replacement.
- The [short-file word recognizer](../app/src/main/java/com/example/scamcallmonitor/media/IndicWords.kt) checks negative words against the original timing even for partial results. This protects repeated refusals and allows a different number of opening words when the same negative is heard at the same time. A low-confidence isolated न overlapping a sustained competing word can only yield an incomplete draft. The earlier rule for a clipped opening syllable still requires a verified reading and another intact negative.
- Short, previously unreadable turns up to eight seconds can retain words shared across three passes at aligned times. Disputed words appear as **…**. A changed negative, changed digit or moved long pause blocks this recovery. The reader keeps the original time intervals. All recoveries stay incomplete. The risk detector, action policy, model files and full-draft confidence threshold are unchanged.

## Real speech on Android

The comparison uses public human speech on offline API 36 arm64 emulators. Each conversational turn was tested at its original 16 kHz and again as downsampled 8 kHz PCM. These variants share the same recording. They do not reproduce a live call. Missing drafts count as empty strings. Character error rate (CER) includes all insertions, deletions and substitutions after the same masking and normalization used in [Build 43](M2_M3_BUILD43.md#human-speech-measurements).

A **negative difference** means the ordered list of selected surface forms differed from the reference. It may reflect omission, insertion, spelling, inflection or conversational particles. Matching counts alone can hide substitutions and a matching list cannot verify the scope of a negative. Both conversation sets are development data. There are no independent action, caller intent or scam labels.

### Original conversations

[Build 43](evidence/build-43-talk.csv) and [Build 44](evidence/build-44-talk.csv) used the same 48 turns.

| Language | Rate | Complete | Partial | Missing | Previous CER | Current CER | Files with negative differences |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Hindi | 16 kHz | 13 | 11 | 0 | 15.13% | 13.18% | 1 → 0 |
| Hindi | 8 kHz | 17 | 7 | 0 | 14.19% | 12.31% | 1 → 0 |
| Marathi | 16 kHz | 15 | 1 | 8 | 36.58% | 36.58% | 6 → 6 |
| Marathi | 8 kHz | 13 | 3 | 8 | 35.26% | 35.26% | 6 → 6 |

Hindi turn 103 now retains both instances of नहीं at both rates. Turn 106 contains the similar-sounding ही and gained no negative. Turns 108 and 113 now have partial drafts at both rates. All three recovered cases still return Unable. The eight Marathi excerpts with no signal above 128 in signed 16-bit PCM remain unreadable. They account for all negative differences on the original Marathi set.

### Additional conversations

The [earlier APK](evidence/build-43-additional.csv) and [current APK](evidence/build-44-additional.csv) ran on 91 more turns. Those include 63 Hindi and four Marathi turns with reference negatives, plus twelve other turns in each language. The extra turns share source conversations with the original set. The two sets contain no identical full PCM files.

| Language | Rate | Complete | Partial | Missing | Previous CER | Current CER | Files with negative differences |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Hindi | 16 kHz | 37 | 34 | 4 | 17.75% | 14.77% | 14 → 9 |
| Hindi | 8 kHz | 37 | 31 | 7 | 16.83% | 16.83% | 12 → 12 |
| Marathi | 16 kHz | 11 | 3 | 2 | 16.44% | 16.06% | 2 → 1 |
| Marathi | 8 kHz | 12 | 2 | 2 | 15.02% | 15.02% | 1 → 1 |

Hindi turns 323, 335, 341 and 344 now produce partial drafts at 16 kHz, including all three negatives in 341. Their 8 kHz variants remain unreadable. Hindi 362 now retains its clipped final नहीं at 16 kHz. The preceding word remains unresolved and is shown as **…**. Its 8 kHz reading already contained the negative. Marathi 316 now retains its opening नाही and final ना at both rates. The 16 kHz correction reduced its character edits from eight to four. This is the one comparison flag to inspect. The draft changed from complete with No clear warning to partial with Unable. The 8 kHz reading already contained both words. Marathi 305 is short and unclear to the model. In Marathi 313 only the last two whole 10 ms frames out of 607 exceed the reader's amplitude floor. Both clips remain in the totals.

Across the two conversation sets there were 139 source turns and 278 file runs. Files with fewer tracked negatives than their reference fell from 32 to 24. Two had extra negatives and nine had equal counts with different forms or order in both builds. In total, negative differences fell from 43 to 35. Twelve of the remaining fourteen Marathi differences are on the original eight quiet turns and two are on 313. Hindi has 21 remaining differences. These are file counts, including variants and missing drafts. They are unsuitable for a language promotion decision.

### Read speech and regression controls

The [development](evidence/build-44-dev.csv), [comparison](evidence/build-44-compare.csv) and [previously reserved](evidence/build-44-fresh.csv) FLEURS files had unchanged edit counts, draft status, decisions and negative measurements across all 308 runs. They are now all development sets. The six existing differences remain on comparison Hindi 006, comparison Marathi 003 and 006, and the additional float Marathi 201 in one or more formats. Comparison Hindi 021 and 033 and development Marathi 008 remain unreadable. Unchanged metrics do not establish verbatim agreement.

All public sets combined cover 291 source turns or utterances and 586 file runs. Build 44 produced 447 complete drafts, 98 partial drafts and 41 missing drafts. Across all formats eight missing drafts became partial and one complete draft became partial. Character edits fell from 5,204 to 5,033 over 41,706 reference characters. The [24 synthetic controls](evidence/build-44-indic-files.csv) separately produced Danger for eight demands and No clear warning for the 16 advice and ordinary files. These are regression checks. Do not infer live call accuracy, latency or safety from them. The emulators shared a busy host.

### Replication

Use the [source revisions, attribution and license terms](M2_M3_BUILD43.md#sources-and-replication), [pinned input hashes](evidence/build-43-public-inputs.sha256) and [preview APK hashes](evidence/build-44-apks.sha256). The datasets are [Humyn Labs Indic High Fidelity MultiSpeaker ASR](https://huggingface.co/datasets/humyn-labs/Indic-High-Fidelity-MultiSpeaker-ASR/tree/2e4879d569bd57f675c227a41fecf4a2e56f467c/data) and [Google FLEURS](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd/data), both under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Changes include clipping at source timestamps, resampling and format conversion. Public files, transcripts and archives stay outside version control. The result CSVs contain anonymous measurements only.

The [runner](../scripts/test-public-speech.py) uses the same two Hindi conversations and one Marathi conversation as Build 43. The additional set skips every previously selected turn, accepts 1.3–12 second intervals with a peak above 128, and takes all turns containing a listed negative plus the first twelve other eligible turns per language. Selection uses reference words before recognition. The two languages have different sample sizes and many turns share speakers. These sets cannot establish independent performance. Use Python 3.12, PyArrow, SciPy and macOS afconvert for preparation.

Install the [bundled Standard build and its matching tests](M2_M3_BUILD42.md#repeat-on-a-disposable-arm64-avd). Use a disposable emulator with Wi-Fi off and airplane mode on. Repeating the additional run on Build 43 provides its baseline. Run the commands below from the repository root. The comparison deliberately flags changes of draft status or decision for manual inspection. Keep participant data out of this public fixture workflow.

```sh
python3 scripts/test-public-speech.py prepare "$SOURCE" "$WORK/recordings"
python3 scripts/test-public-speech.py conversations "$SOURCE" "$WORK/recordings/talk"
python3 scripts/test-public-speech.py additional "$SOURCE" "$WORK/recordings/additional"
for group in talk additional dev compare fresh; do
  python3 scripts/test-public-speech.py run "$SERIAL" "$WORK/recordings/$group" > "$WORK/$group.csv"
  python3 scripts/test-public-speech.py report "$WORK/$group.csv" --before "docs/evidence/build-43-$group.csv"
done
python3 scripts/test-indic-files.py "$SERIAL"
python3 scripts/test-evaluation.py
```

## M3 · Revoked access and reviewed imports

The [account sandbox](../app/src/accountSandbox/java/com/example/scamcallmonitor/accounts/AccountViewModel.kt) now signs out on an explicit authentication or verification rejection from the local callable. This happens on the next request. There is no background polling. The client clears its token, open selection, listed summaries, approval queue and encrypted journal. It warns that interrupted changes may have reached the server. An offline error or a missing individual summary does not end the session.

[Import confirmation](../app/src/connected/java/com/example/scamcallmonitor/accounts/SummarySync.kt) now compares the refreshed summary with every reviewed field, including save time, cues, payment intent and optional amount. A failed confirmation discards the preview. Local history retains the original deadline.

Three contract tests, five local service integration tests and a Connected JVM round trip passed. The [two-emulator runner](../scripts/test-account-devices.py) passed the multilingual offline choice, explicit account workflow, open review test and four paired phases. An additional session deleted an account while a preview was open. The next import cleared the signed-in state, review, list and encrypted queue while the local record remained. Two Android import and journal tests also passed, including changed fields under an unchanged revision. See the [local setup](M2_M3_BUILD42.md#repeat-the-account-tests) and [draft data map](M3_DATA_MAP.md). No production service was changed.

## Verification and open work

The [test counts](evidence/build-44-test-counts.csv) include shared tests across variants. JVM suites passed 150 Standard, 167 Connected and 164 Lab tests. Bundled Standard passed 84 Android tests. Compact Connected and Lab each passed 28 Android media tests. The evaluation scripts passed 17 Python tests. The account tests above used the same account implementation in the earlier candidate, before the final change to clipped speech. The final sandbox also compiled and passed lint. The two Connected import and journal tests ran again on the final compact package.

The bundled Standard debug APK passed B02 and the installed APK matched its saved SHA-256. Debug APKs, unsigned release APKs and release bundles passed package inspection for Standard, Connected and Lab. Lint reported no errors. Standard has 17 dependency update warnings. Connected, Lab and the account sandbox had no lint findings. All regular packages remain offline and have the account UI disabled.

**No language promotion or M4 work.** M2 still needs the [independent evaluation](M2_M3.md#independent-scoring-protocol), including disjoint consented speakers and scripts, fluent review of action, polarity and amounts, real devices, text, payment, OCR and usability cohorts. The public samples cannot establish pretraining independence or performance on a real call. M3 still needs privacy approval, language review, staging, a hosted deletion page, monitored production infrastructure and physical two-device D6 verification.
