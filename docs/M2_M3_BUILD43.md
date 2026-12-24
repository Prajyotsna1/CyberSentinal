# Build 43 · Hindi and Marathi recordings and account deletion

**1.18.0-dec-preview** · [Requirements](PRD_V5.md) · [Previous build](M2_M3_BUILD42.md) · [Account data map](M3_DATA_MAP.md)

M2 and M3 remain in development. **M4 is on hold.** Use the local preview on arm64 Android 12 or later. On **Home → Check an audio file**, select हिन्दी or मराठी, listen to the original and check the draft before confirming. A negative or spoken amount may be missing or wrong. Cancel and type the message if the recording is unclear. No speech result triggers a live action.

## M2 · What changed

- [AudioFile](../app/src/main/java/com/example/scamcallmonitor/media/AudioFile.kt) accepts 32-bit IEEE float WAV, including the extensible header. Build 42 rejected the untouched floating-point recordings before recognition. The decoder clips each finite sample before downmixing, rejects nonfinite data and invalid subtypes, and retains the duration, byte and channel limits. Ordinary integer PCM and AAC in M4A still work.
- For an unreadable 8 kHz Hindi or Marathi chunk the [reader](../app/src/main/java/com/example/scamcallmonitor/media/IndicReader.kt) can test [band-limited interpolation](../app/src/main/java/com/example/scamcallmonitor/media/NarrowBand.kt) when original confidence is at least 0.60 and below 0.70. The input to the trained word spotter is unchanged. A trial that allowed this retry to change readable drafts increased errors on three Marathi clips. The final reader leaves usable drafts alone.
- A single-span turn up to six seconds long at 0.50 to below 0.70 can retry with 40 ms of padding. It needs confidence of at least 0.75 and at least four distinct shared words in the same order. Both retry paths protect digit tokens, detected negatives and timing. They preserve the original clock and mark a recovery incomplete. No model was retrained. The detector and its decision thresholds are unchanged.
- Hindi and Marathi review prompts now give examples of missing negatives in those languages. The [independent file scorer](../scripts/evaluate-media.py) checks that the pack matches the language and that file results are used for file mode. It reports the number of clips per speaker, protective decision counts and the number of protective polarity misses or abstentions. Hindi and Hinglish share a model, so the evaluator must also verify which reader was used.

## Human speech measurements

The Standard debug APK with both language packs was tested offline on an API 36 arm64 Android emulator. This is a development comparison with public speech. The clips have no reviewed scam or genuine labels. A draft marked complete can contain errors. Character error rate (CER) is the sum of character insertions, deletions and substitutions divided by the total reference characters. Missing drafts count as empty strings. Both reference and draft use the app's mask, NFC normalization, lowercase and letters, digits and combining marks only. Number words and written numerals can still differ. A negative difference compares an ordered list of selected surface forms. It can reflect spelling, inflection, repetition or a conversational particle. It cannot establish the intended action or polarity.

### Conversation excerpts

The [conversation results](evidence/build-43-talk.csv) use the same 48 turns as the [Build 42 baseline](evidence/build-42-talk.csv). Each was run in both the source 16 kHz PCM and a downsampled 8 kHz version. The latter simulates reduced bandwidth only. It does not represent a call transport.

| Language and sample rate | Complete | Partial | Missing | Character edits | CER |
| --- | ---: | ---: | ---: | ---: | ---: |
| Hindi 16 kHz | 13 | 9 | 2 | 225 / 1,487 | 15.13% |
| Hindi 8 kHz | 17 | 5 | 2 | 211 / 1,487 | 14.19% |
| Marathi 16 kHz | 15 | 1 | 8 | 747 / 2,042 | 36.58% |
| Marathi 8 kHz | 13 | 3 | 8 | 720 / 2,042 | 35.26% |

Eight Marathi turns had reference text but no signal above the reader's existing amplitude floor of 128 in signed 16-bit PCM. They are 105, 106, 109, 110, 114, 115, 122 and 124. All returned Unable at both rates. They remain in the totals. Considering only the other 16 Marathi turns, the rates were 115 / 1,410 (8.16%) and 88 / 1,410 (6.24%). The 8 kHz reader recovered an incomplete draft for turn 116 with nine edits, down from 125 when unreadable. It retained the negative and still returned Unable.

Hindi turns 108 and 113 remained unreadable at both rates. Turn 103 retained only one of two negative tokens in the reference. Both drafts for this turn were incomplete and returned Unable. The Hindi conversational totals are unchanged from Build 42. These are unresolved recognition errors.

### Read speech

The additional [48 original float WAVs](evidence/build-43-fresh.csv) were held back until the final APK was built. Each language produced 23 complete drafts and one partial draft. Hindi had 128 edits in 1,823 characters (7.02%). Marathi had 176 in 2,263 (7.78%). One Marathi draft included an additional negative token. Speaker independence is unknown. No settings were changed after this run.

For the [24 development recordings](evidence/build-43-dev.csv) and [80 comparison recordings](evidence/build-43-compare.csv), test the unedited 16 kHz PCM and 8 kHz PCM variants, plus the original float WAV and AAC versions for every fourth recording starting with the first. The table covers the 80 comparison recordings. We inspected baseline errors during development, so this set does not qualify as a holdout.

| Format | Hindi drafts including partial | Hindi CER | Marathi drafts including partial | Marathi CER |
| --- | ---: | ---: | ---: | ---: |
| 16 kHz PCM | 38 / 40 | 7.18% | 40 / 40 | 4.07% |
| 8 kHz PCM | 38 / 40 | 7.57% | 40 / 40 | 4.48% |
| AAC in M4A | 8 / 10 | 17.41% | 10 / 10 | 2.08% |
| Original float WAV | 8 / 10 | 17.02% | 10 / 10 | 2.08% |

Compared with the [Build 42 development](evidence/build-42-dev.csv) and [comparison](evidence/build-42-compare.csv) runs, 24 of the 26 original float files went from unreadable to complete drafts. Hindi 021 and 033 still failed across all four formats. Marathi development clip 008 was unreadable in both PCM versions. Negative-token differences remain in Hindi 006 and Marathi 003 and 006 in at least one format. Check exact wording in the recording. The [24 synthetic controls](evidence/build-43-indic-files.csv) passed separately, with Danger on eight demands and No clear warning on the advice and ordinary controls.

Across all public sets there were 200 source clips and 404 file runs, including format variants and the eight quiet excerpts. There were 350 complete drafts, 24 partial drafts and 30 missing drafts. Durations in the CSVs include emulator contention. The host paused during the comparison run. Do not use those latencies for a speed gate.

### Sources and replication

Use the [input digests](evidence/build-43-public-inputs.sha256) and [APK digests](evidence/build-43-apks.sha256). Keep all recordings, references and source archives outside version control. The test harness sends only anonymous metrics to the host and removes its private staging directory. These public fixtures and any derived files must stay outside independent release cohorts.

1. The [Google FLEURS test split](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd/data) is licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Copy the Hindi and Marathi test TSV and test audio archives into a private source directory as `hi_in.tsv`, `hi_in.tar.gz`, `mr_in.tsv` and `mr_in.tar.gz`. Use the first eligible recording per utterance ID. Exclude the previous 20 IDs in each language across both languages. Select 2–12 second recordings, starting with three negative-token and nine other examples for development and eight plus 32 for comparison per language. Exclude earlier IDs across languages before each selection. The additional set uses the next 24 eligible IDs per language, without screening by wording.
2. [Humyn Labs Indic High Fidelity MultiSpeaker ASR](https://huggingface.co/datasets/humyn-labs/Indic-High-Fidelity-MultiSpeaker-ASR/tree/2e4879d569bd57f675c227a41fecf4a2e56f467c/data) is licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Place Parquet shards 7 and 13 in the same directory, preserving the filenames. The script uses source timing and skips files whose last annotation differs from the file duration by more than three seconds. It takes the first twelve 3–12 second turns from each of two Hindi conversations and the first 24 from one Marathi conversation. Repeated speakers and source alignment errors are possible.
3. Run the [preparation and comparison tool](../scripts/test-public-speech.py) with Python 3.12, SciPy, PyArrow and macOS `afconvert`. It converts floats to PCM, resamples to 8 kHz and encodes a subset to AAC at 32 kbps. No audio, transcript, speaker profile or credential is part of the evidence CSVs. The baseline uses the same Android measurement test with the previous bundled APK. The fresh set was reserved for the final candidate.
4. Install the [bundled build](M2_M3_BUILD42.md#repeat-on-a-disposable-arm64-avd) and its matching Standard test APK on a disposable AVD. Use the serial reported by ADB. Do not use this public test path with participant recordings.

```sh
python3 scripts/test-public-speech.py prepare "$SOURCE" "$WORK/recordings"
python3 scripts/test-public-speech.py conversations "$SOURCE" "$WORK/recordings/talk"
for group in dev compare talk fresh; do
  python3 scripts/test-public-speech.py run "$SERIAL" "$WORK/recordings/$group" > "$WORK/$group.csv"
  python3 scripts/test-public-speech.py report "$WORK/$group.csv"
done
python3 scripts/test-public-speech.py report "$WORK/talk.csv" --before docs/evidence/build-42-talk.csv
python3 scripts/test-indic-files.py "$SERIAL"
python3 scripts/test-evaluation.py
```

## M3 · Deletion and retry handling

The [local deletion page](../scripts/account-deletion) supports English, Hindi, Marathi and Hinglish. Changing language clears the confirmation. A submission clears credentials and prevents duplicate submissions. The page distinguishes an authentication failure, a deletion without confirmation and a confirmed deletion. Device copies retain their original deadlines.

The [worker](../backend/jobs.js) used to select the same first 20 jobs even when none could complete. It now alternates new requests with retries ordered by the previous attempt. A failed request keeps blocking writes. Its conditional update cannot restore a deleted marker after another worker succeeds. The [scheduled handler](../backend/index.js) reports aggregate backlog and age information without recording document paths. See the [data map](M3_DATA_MAP.md) and [local test instructions](M2_M3_BUILD42.md#repeat-the-account-tests).

Three contract tests and five Auth, Firestore and Functions integration tests passed locally. The queue exercise used 21 blocked identities and 251 expired summaries, followed by recovery. A separate race test removed a lock while an older attempt was still waiting. The Connected JVM round trip passed. The two-AVD sandbox passed the four-language offline choice and account workflow. One emulator created a summary without an amount. The other imported it. After deletion, the second emulator could no longer sign in and still had its local copy. Chrome exercised rejection, an interrupted request and completed deletion for all four languages at 200% text size in a 360 px viewport. No production application gained an account endpoint or internet permission. No service was deployed.

## Verification and release status

The [suite counts](evidence/build-43-test-counts.csv) include tests shared across variants. JVM suites passed 143 Standard, 160 Connected and 157 Lab tests. The compact Connected and Lab APKs each passed 17 targeted Android media tests. The full bundled Standard Android suite passed all 84 tests. The evaluation scripts passed 16 Python tests.

Debug APKs, unsigned release APKs and release bundles for Standard, Connected and Lab passed package inspection. Bundled Standard also passed B02 and its installed SHA-256 matched the saved preview. Debug lint reported zero errors and 17 dependency update notices on Standard. Connected, Lab and the isolated account sandbox had no lint findings. The APKs are debug builds for local testing.

**No language promotion or M4 work.** The [independent scoring protocol](M2_M3.md#independent-scoring-protocol) still needs consented, disjoint speakers and scripts, including genuine and scam examples with demands, refusals, mixed speech and amounts. The public data cannot establish speaker independence or model pretraining overlap. Independent fluent reviews, real-device speed and resource tests, text, payment and OCR cohorts, and the usability pilot remain open. M3 still requires privacy approval, native language review, staging and production infrastructure, operational monitoring, independently hosted deletion and physical two-device D6 testing.
