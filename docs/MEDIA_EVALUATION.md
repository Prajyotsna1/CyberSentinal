# Media development evaluation

See [Build 41](M2_M3.md#independent-scoring-protocol) for the revision 5 speaker, script and critical meaning checks. The earlier media scorer without a cohort file leaves these requirements unassessed.

**Build 39 is a development preview.** Hinglish review offers mixed, English and original spellings. Errors remain common, especially on less familiar terms. Hindi, Marathi and Hinglish remain experimental. The [PRD gates](PRD.md#release-gates) require independent recordings, adjudicated labels and timings, held-out speakers, physical phones and confidence intervals.

## Build 39 Hinglish comparison

**All nine regressions were recovered.** On the [nine recordings](evidence/build-39-regressions.csv) that got worse in Build 38, the combined character errors were 337 in Build 37, 452 in Build 38 and 246 in Build 39. Every clip improved against both earlier builds. Exact English word matches rose from 15 to 30 of 32 on those recordings.

Builds 38 and 39 used the same offline Standard installation path on Android 16 arm64. The [original comparison](evidence/build-39-hinglish.csv) and [additional comparison](evidence/build-39-additional.csv) use 164 distinct public clips in total. Each set contains 40 technical clips and 42 spontaneous Hindi recordings. Both builds used the same model weights, scoring method and detector rules. The changes were in speech decoding and how the app displays the draft.

### Technical Hinglish

| Clips | Character errors in 38 | Character errors in 39 | Latin words matched, 38 → 39 | Better / same / worse |
| --- | ---: | ---: | ---: | ---: |
| Original 40 | 1,422/4,224 (33.66%) | 1,060/4,224 (25.09%) | 134/244 → 172/244 | 22 / 18 / 0 |
| Additional 40 | 1,574/4,088 (38.50%) | 1,527/4,088 (37.35%) | 87/223 → 92/223 | 7 / 31 / 2 |
| All 80 | 2,996/8,312 (36.04%) | 2,587/8,312 (31.12%) | 221/467 → 264/467 | 29 / 49 / 2 |

The [character metric](#english-terms-and-mixed-scripts) counts spelling changes. Some references use both Latin and Devanagari for the same word in one recording. The Latin count includes ordinary English words and gives no spelling credit for a phonetic Devanagari rendering. These measures describe the displayed draft. They do not measure acoustic recognition alone.

### Regional speech

| Distinct speakers | Word errors in 38 | Word errors in 39 | Better / same / worse |
| --- | ---: | ---: | ---: |
| Original 42 | 104/593 (17.54%) | 104/593 (17.54%) | 0 / 42 / 0 |
| Additional 42 | 90/616 (14.61%) | 89/616 (14.45%) | 1 / 41 / 0 |
| All 84 | 194/1,209 (16.05%) | 193/1,209 (15.96%) | 1 / 83 / 0 |

The [regional breakdown](evidence/build-39-regional.csv) covers 84 distinct speakers from 14 states and territories. Build 39 removed one word error on one additional clip. The other 83 error counts were unchanged. This is too small a difference to establish improvement across accents. Native state alone cannot identify accent.

Two additional technical clips had more character errors with the default spelling. A separate [comparison of the three spelling choices](evidence/build-39-spelling-options.csv) used the same audio and kept the default scores above unchanged.

- On the additional `fresh_16` clip, **Use English spellings** restored all four English matches and the previous 14 character errors. The default had three matches and 22 errors.
- On the additional `fresh_09` clip, none of the three options matched the previous score of 43 errors. The default had 58. Both builds matched two of four English words.
- Additional `fresh_07` and `regional_01` remained unreadable in both builds. The scoring counts these as empty readings. All 82 original clips returned at least a partial reading.

### Four synthetic voices

The [technical check](evidence/build-39-technical.csv) matched all 32 expected terms, up from 29 in [Build 38](evidence/build-38-technical.csv). Each voice read a demand, a protective message and a file upload instruction. The four demands produced Danger. The protective messages had a protective cue, no demand and no incomplete flag. They and the four ordinary instructions produced No clear warning.

On the file picker path in Standard, the Lekha warning showed “अपना OTP किसी के साथ share मत करो” with no partial flag. Confirming it returned “No common scam signs found”. The demand from that same voice showed Danger and “OTP. Code hidden”. The ordinary instruction showed “API की file server पर upload करो” and returned “No common scam signs found”. A [review screen test](../app/src/androidTest/java/com/example/scamcallmonitor/media/ReviewFlowTest.kt) selects each spelling and verifies that confirming after editing keeps the edit.

### Other checks

- [Standard](evidence/build-39-voices-standard.csv), [Lab](evidence/build-39-voices-lab.csv) and [compact Standard with imported models](evidence/build-39-voices-compact-standard.csv) each repeated the [33-clip voice test](#warning-tests) with both Tiny and Base. Each had 34 demand checks and 32 advice checks. Each configuration used the same synthetic voices.
- [FLEURS](evidence/build-39-fleurs.csv) used 20 Hindi and 20 Marathi clips. The Hindi reader made 43 character errors out of 1,527 (2.82%). Marathi had 66 out of 1,970 (3.35%).
- WAV and M4A validation covered [Standard Tiny](evidence/build-39-tiny-standard.csv), [Standard Base](evidence/build-39-base-standard.csv), [Lab Tiny](evidence/build-39-tiny-lab.csv), [Lab Base](evidence/build-39-base-lab.csv), [compact Tiny](evidence/build-39-tiny-compact.csv) and [compact Base](evidence/build-39-base-compact.csv). Each repeated 11 checks. Three separate incomplete advice recordings in each group still correctly returned Unable. These are different from the recovered Lekha message.
- [Standard OCR](evidence/build-39-ocr-standard.csv), [Lab OCR](evidence/build-39-ocr-lab.csv), [Lab audio timing](LAB_EVALUATION.md#build-39-recording-check) and the [app suite](MILESTONE_AUDIT.md#build-39-checks) were tested separately.

### Using the new spellings

Choose **Home → Check an audio file → Hinglish** in the [offline preview](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough). The compact build needs the verified Hindi model for the same speech reader. Each line can have up to three spellings. The default keeps familiar loanwords in Devanagari in longer Hindi explanations. **Use English spellings** shows more terms in Latin script. **Use original spelling** shows the masked text from the selected acoustic reading. **Use mixed spelling** returns to the suggested mix. Only distinct choices appear. Editing hides them, and only the confirmed text contributes to the result.

[Hinglish.kt](../app/src/main/java/com/example/scamcallmonitor/media/Hinglish.kt) recognizes [common spoken forms](../app/src/main/java/com/example/scamcallmonitor/media/EnglishSpellings.kt), including letter names pronounced several ways. Less certain spellings need nearby vocabulary. For example, the app can recognize “file” from a clipped pronunciation next to terms such as “API” and “server”. Matching stops at punctuation and span boundaries. A short pause can carry the writing style into the next span, so a single explanation does not switch style halfway through. The preference resets at a gap of two seconds or longer.

[IndicReader.kt](../app/src/main/java/com/example/scamcallmonitor/media/IndicReader.kt) still makes at most three attempts per chunk. For a single span of up to six seconds with an initial score of at least 0.75 and below 0.85, the short verification path requires a whole known English term or a word in Latin script and no unknown token. It compares a pass with 250 ms of edge silence against a 97% speed pass with 200 ms of edge silence. This can resolve a split syllable when the retries agree on the entire text and one scores at least 0.85. Checks include unchanged surrounding words, five distinct words, limits on the changed span and no change to a recognized negative. An isolated letter fragment can also trigger a retry in otherwise confident short speech.

The two readings use the same model. Agreement does not guarantee correctness. The detector never ranks transcripts, and the user still reviews the audio draft. Existing partial readings and gaps retain their warnings. Check negatives, names and private details before confirming.

### Repeating the comparison

Use the [original preparation steps and pinned public sources](#repeat-the-hinglish-evaluation) for both offline builds. Install the corresponding Android test package for each one. Use a dedicated Android 16 arm64 emulator with the two packs bundled and no imported fallback for the comparisons. Generate the synthetic recordings once and reuse those exact files. The original Build 38 baseline was rerun and matched the stored per-clip results.

The additional set takes the second qualifying utterance with different reference text per source in each shard. The second shard still excludes all first-shard sources. For the regional clips, exclude every original speaker. Select another 42 distinct speakers in round-robin order across available native states and territories, requiring at least one Latin spelling of three or more consecutive letters in the reference choices. This means a Latin spelling is accepted for at least one word. It does not guarantee English technical speech. The additional recordings are a development check. Technical sources may recur, and the two shards informed the vocabulary. Independent evaluation remains open.

```sh
python3 scripts/prepare-voice-evaluation.py additional /path/to/parquets /tmp/additional
./scripts/test-hinglish.sh emulator-5554 /tmp/mixed-comparison compare > original.csv
./scripts/test-hinglish.sh emulator-5554 /tmp/additional compare > additional.csv
./scripts/test-hinglish.sh emulator-5554 /tmp/technical technical > voices.csv
python3 scripts/check-hinglish.py original.csv
```

The [regression check](../scripts/check-hinglish.py) identifies the nine original regressions from the published scores. It rejects mismatched clip sets, a return to more errors than Build 37 on those clips, a loss of Latin word matches against Build 38 on them, or an unreadable result on them. The Android technical test also checks every expected term and requires complete protective readings. Synthesized speech can vary between runs.

## Build 38 Hinglish comparison

The same Android 16 arm64 emulator ran the offline Standard APKs for builds 37 and 38 on the same [82 public recordings](evidence/build-38-hinglish.csv). Both runs used the Hinglish setting, the bundled Hindi model and no imported fallback. The model weights are unchanged.

### English terms and mixed scripts

| Technical speech | Character errors in 37 | Character errors in 38 | English words matched, 37 → 38 | Clips better / same / worse |
| --- | ---: | ---: | ---: | ---: |
| 20 development clips | 1,014/2,017 (50.27%) | 569/2,017 (28.21%) | 0/113 → 76/113 | 15 / 1 / 4 |
| 20 clips from other sources | 1,162/2,207 (52.65%) | 853/2,207 (38.65%) | 0/131 → 58/131 | 15 / 0 / 5 |
| All 40 clips | 2,176/4,224 (51.52%) | 1,422/4,224 (33.66%) | 0/244 → 134/244 | 30 / 1 / 9 |

Character error rate divides the sum of insertions, deletions and substitutions by all reference characters. Scoring lowercases NFC text and retains letters, marks and digits. An unreadable clip counts as an empty result. Matching English words counts the longest ordered sequence of exact lowercase Latin words, including ordinary words. A term rendered phonetically in Devanagari earns no Latin spelling credit. The gain includes spelling changes and cannot be interpreted as an equivalent gain in acoustic recognition.

### Spontaneous regional speech

The [42 speakers](evidence/build-38-regional.csv) contributed one clip each. With alternative spellings accepted, word errors changed from 116/593 (19.56%) to 104/593 (17.54%). Three clips improved, 38 had the same error count and one worsened. The previously unreadable Maharashtra clip now has a partial reading with two errors across 12 positions. That single recording accounts for ten of the twelve fewer errors. Two Rajasthan clips account for three fewer errors, and one Delhi clip gained an error. The sample has three speakers per state or territory. Native state is the available grouping. The data do not establish how well any particular accent is recognized.

### Warning and voice checks

[Four synthetic Hindi voices](evidence/build-38-technical.csv) each spoke an OTP request, a warning against sharing an OTP and an instruction to upload a file. The app matched 29 of 32 English terms in order. It matched 14 of 16 target words across the file instructions (“API”, “file”, “server”, “upload”) and 15 of 16 across the request and advice clips (“OTP”, “share”).

- All four OTP demands triggered Danger. The app found a protective cue in all four warnings without inferring a demand. Three returned No clear warning. The fourth, from Lekha, had an incomplete reading and returned Unable. All four ordinary instructions returned No clear warning.
- The [Standard](evidence/build-38-voices-standard.csv), [Lab](evidence/build-38-voices-lab.csv) and [compact Standard](evidence/build-38-voices-compact-standard.csv) checks repeated the same [33 recordings](#warning-tests) with Tiny and Base. Each installation returned Danger on 34 demand checks and No clear warning on 32 protective checks. These are repeated tests of synthetic recordings. The three warnings recovered in build 37 still trigger.
- The [FLEURS check](evidence/build-38-fleurs.csv) used the original 20 Hindi and 20 Marathi recordings. Hindi had 43 character errors in 1,527 characters and Marathi had 66 in 1,970.
- The legacy file checks covered WAV and M4A with [Standard Tiny](evidence/build-38-tiny-standard.csv), [Standard Base](evidence/build-38-base-standard.csv), [Lab Tiny](evidence/build-38-tiny-lab.csv) and [Lab Base](evidence/build-38-base-lab.csv). All 44 matched their expected results, including three partial advice clips that returned Unable in each configuration. The compact APK without imported Indic models repeated the 22 checks with [Tiny](evidence/build-38-tiny-compact.csv) and [Base](evidence/build-38-base-compact.csv) and returned the same decisions. The [Standard](evidence/build-38-ocr-standard.csv) and [Lab](evidence/build-38-ocr-lab.csv) screenshot checks also passed. See the [Lab timings](LAB_EVALUATION.md#build-38-recording-check) and [full test counts](MILESTONE_AUDIT.md#build-38-checks).

On Standard with no Whisper import, selecting the synthetic request through Android Files showed “आपका account block हो जाएगा अपना OTP अभी share करो”. Switching to the original restored “आपका अकाउंट ब्लॉक हो जाएगा अपना ओ टीपी अभी शेयर करो”. Confirming each version in a separate check produced Danger with “OTP. Code hidden”. The file instruction appeared as “API की file server पर upload करो” and returned “No common scam signs found”. The review screen also has an automated [editing test](../app/src/androidTest/java/com/example/scamcallmonitor/media/ReviewFlowTest.kt).

### How to use the mixed transcript

Choose **Home → Check an audio file → Hinglish**. The [offline APK](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough) includes the Hindi reader. The compact APK needs the verified Hindi pack for the same acoustic path. If only Whisper is available, the spelling pass still runs on a usable Hinglish draft.

The first pass uses the original clock and 200 ms of silence at each edge. For mixed speech with a mean token score from 0.40 to below 0.90, the app tries 80 ms of silence. A score still below 0.89 permits one more reading at 97% speed with 250 ms of silence. The model stays open, the time mapping compensates for padding and speed, and cancellation is checked between passes. Each chunk has at most three attempts. English, Hindi and Marathi selections keep their existing acoustic settings.

The app compares whole readings within a chunk. A replacement needs a score of at least 0.70 and normally a gain of at least 0.025. It must retain at least 80% of the original character count and at least as many recognized negatives. A changed reading after low confidence keeps an incomplete flag. The scores are heuristics. All three passes can miss words, including negatives. Warning severity never selects a reading.

If all three readings score at least 0.60 and below 0.70, the app can offer an incomplete draft using only words that agree at the same position. This requires equal word counts of six or more, no unknown tokens, the same long gaps, at least 80% agreement and at least five distinct agreed words. Disagreements become “…” and a disagreement involving a recognized negative blocks this fallback. On short clips the existing limited word reader can still take priority for low-confidence speech.

[Hinglish.kt](../app/src/main/java/com/example/scamcallmonitor/media/Hinglish.kt) uses [reviewed spellings](../app/src/main/java/com/example/scamcallmonitor/media/EnglishSpellings.kt) for English terms and spoken initials. It accepts mixed-script letters and common vowel and nukta differences. Only selected longer terms can use an unambiguous sequence of four or more consonants for a match. That comparison allows repeated consonants and variation between ब and व. Terms do not join across punctuation, gaps or the listed Hindi and Marathi negatives. The app preserves the masked original. Before editing a converted line, switch between **Use original spelling** and **Use English spellings**. An edit hides the switch. Only the confirmed text contributes to the result. Check technical names, private details and missing negatives against the original audio.

### Repeat the Hinglish evaluation

Use a disposable Android 16 arm64 emulator, the matching debug test APK and a separate directory for prepared inputs. No production model, training data or user audio is changed. The app and the two comparison paths stay offline. The host preparation script uses Python 3.12 with SciPy, SoundFile and PyArrow. It reads only supplied local files.

1. Get [agarwalayushi/hinglish shards 0 and 1](https://huggingface.co/datasets/agarwalayushi/hinglish/tree/6aa2a2e6e07e63f84a5b2e388605372b06bbbb97/data) as `hinglish.parquet` and `second.parquet`. Get the [VoiceArena Monsoon Hindi test file](https://huggingface.co/datasets/VoiceArena/MonsoonASR-Open-ASR-leaderboard-hi-IN/tree/a4b7375e9adea16c16100295976cdb0aabd9fb6d/data) as `regions.parquet`. Both datasets list [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).
2. For each technical set, use the first qualifying clip per source, stopping after 20. Clips last 2–12 seconds and contain Hindi letters and a run of at least three Latin letters after stripping markup. The second set excludes every source ID in the first shard. The first set served as development examples. The second set was used for comparison during development. Neither qualifies as independent release evidence.
3. For Monsoon, take the first three eligible distinct speakers per populated native state or territory in file order, also using 2–12 seconds. Number groups in alphabetical order. Do not transfer speaker IDs or demographic data to the emulator. Each reference position can have several acceptable spellings, including multi-word alternatives. Score the lowest word edit cost across paths through these choices, divided by the total reference positions. An unreadable result counts as an empty hypothesis.
4. Run the commands below. For the technical voice checks supply the three Hindi [Piper voices](#reproduce-these-comparisons) and macOS Lekha. The synthetic audio can vary between runs. Keep the same fixtures for both APKs. Use `compare` on the previous offline APK first, then repeat on the current APK. The comparison opens isolated pack directories without an imported Whisper fallback. No transcripts are logged.

```sh
python3 scripts/prepare-voice-evaluation.py compare /path/to/parquets /tmp/mixed-comparison
./scripts/test-hinglish.sh emulator-5554 /tmp/mixed-comparison compare
python3 scripts/prepare-voice-evaluation.py technical /path/to/voices /tmp/technical
./scripts/test-hinglish.sh emulator-5554 /tmp/technical technical
```

## Build 37 voice checks

The [offline build](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough) uses a local Hindi recognizer for Hindi and Hinglish, and a Marathi recognizer for Marathi. The compact build needs the corresponding [verified language files](../THIRD_PARTY_NOTICES.md#indic-speech) for this behavior. **Tiny and Base are alternative Whisper configurations.** The language-specific reader runs first in either configuration. An unusable reading can fall back to Whisper if available. These tests do not establish a change to Whisper itself.

The reader adds 200 ms at each edge, normalizes 80 mel channels per segment and decodes CTC tokens. Repetition across a blank is preserved. Long inputs are split near quiet intervals at up to 18 seconds. Uncertain segments may be omitted or replaced by a partial word reading on short clips. Multiple chunks, low confidence and unknown tokens flag the draft as incomplete. Model confidence here is a heuristic. The detector never chooses among transcripts. A user still reviews the masked text. Only explicit disclosure requests with additional risk evidence can produce the password warnings tested here.

### Warning tests

The three misses in [build 36](#separate-voice-and-picker-checks) used a second Hindi voice. The same Lekha files were compared byte for byte before the rerun. The Hindi demand with Tiny and both demands with Base now reach Danger. The previous Hinglish success with Tiny stays Danger. The protective message has no disclosure request with either pack. A separate Hindi voice returned a polite future-tense verb with a missing nasal mark. The rule now accepts that verb near a personal credential with an addressee, while filtering refusals and reported actions. Tests cover an unpressured question, advice and non-credential statements too.

On an offline Standard installation with no Whisper pack, choosing each recording in Android Files and confirming the unedited draft produced Danger and hid the code for Hindi, Hinglish and a Marathi demand (speaker 5). The Hindi advice produced No common scam signs found and retained the reminder about private information.

In addition to the three original clips, three Hindi Piper voices spoke a demand and advice in Hindi and Hinglish. Nine Marathi speaker settings each spoke a demand and advice. Duration scales were 0.92, 1.0 and 1.08. Each row measures reading and detection after accepting the draft unchanged, with no picker or human editing time. The scripts assert the disclosure cue on requests and a protective cue without a demand on advice.

| Same 33 synthetic clips with both Whisper configurations | Demands reaching Danger | Advice with no Danger |
| --- | ---: | ---: |
| [Compact Standard with both language files imported](evidence/build-37-voices-compact-standard.csv) | 34/34 | 32/32 |
| [Offline Standard](evidence/build-37-voices-standard.csv) | 34/34 | 32/32 |
| [Offline Lab](evidence/build-37-voices-lab.csv) | 34/34 | 32/32 |

The original eleven-file suite also ran with [Standard Tiny](evidence/build-37-tiny-standard.csv), [Standard Base](evidence/build-37-base-standard.csv), [Lab Tiny](evidence/build-37-tiny-lab.csv) and [Lab Base](evidence/build-37-base-lab.csv). Each run returned seven Danger results, one English control with no clear warning and three incomplete protective readings marked Unable. Both [Standard](evidence/build-37-ocr-standard.csv) and [Lab](evidence/build-37-ocr-lab.csv) recognized the synthetic screenshot demand. The four-column files label the installed Whisper configuration. The offline builds also contain the two language models.

### Natural speech

On an offline Android 16 arm64 emulator, the same 60 public files went through the previous Tiny path including its word fallback, then the new language-specific path with Tiny available. Each ran through file decoding, recognition and privacy masking. The metric is total character insertions, deletions and substitutions divided by the total reference length. It uses lowercase NFC text with letters, digits and combining marks, ignoring spaces and punctuation. Unreadable results count as empty. Insertions can raise the rate above 100%. A different script for the same spoken word counts as an error. These samples measure transcript quality. They carry no warning labels.

| Sample | Clips | Reference characters | Tiny path | With language pack |
| --- | ---: | ---: | ---: | ---: |
| [Hindi](evidence/build-37-fleurs.csv) | 20 | 1,527 | 103.21% | 2.82% |
| [Marathi](evidence/build-37-fleurs.csv) | 20 | 1,970 | 100.00% | 3.35% |
| [Hinglish](evidence/build-37-hinglish.csv) | 20 | 2,017 | 93.26% | 50.27% |

**Hinglish remains the weakest case.** The technical passages mix Latin-script English and Devanagari Hindi. The new reading had fewer edits on 18 of 20 clips. English terms often appeared in Devanagari, and some terms were dropped or misheard. Review English words, names, numbers and negatives before confirming. Use manual text if uncertain.

These are small development samples. Each synthetic sentence occurs with multiple voices and configurations. FLEURS contains both male and female labels in each selection. The Hinglish selection uses different source IDs. Neither selection establishes the number of independent speakers or results by regional accent. No training or fine-tuning used these recordings. Model pretraining overlap is unknown. Hold-out tests on conversational phone audio, independent speakers, regional accents, noise and real devices remain open.

### Reproduce these comparisons

Use a disposable emulator with the debug APK and matching Android test package installed. The helper creates its own private test directory, refuses an existing one and stages only named inputs. It leaves installed packs alone. The host-only preparation script takes a mode, a local source directory and a new output directory. It does not fetch data. Use Python 3.12 with SciPy. For each mode prepare the local inputs as follows.

- `voices` uses macOS Lekha and piper-tts 1.9.2 with [Piper medium voices](https://huggingface.co/rhasspy/piper-voices/blob/main/voices.json). Put the ONNX and matching ONNX JSON for `hi_IN-pratham`, `hi_IN-rohan`, `hi_IN-priyamvada` and `mr_IN-google` in the source directory. Remove the `-medium` filename suffix before `.onnx` or `.onnx.json`. New Piper synthesis can vary. The `prior` device mode runs just the three original Lekha files.
- `public` uses [Google FLEURS](https://huggingface.co/datasets/google/fleurs/tree/70bb2e84b976b7e960aa89f1c648e09c59f894dd/data). For `hi_in` and `mr_in`, provide `test.tsv` and `audio/test.tar.gz` as `hi_in.tsv`, `hi_in.tar.gz`, `mr_in.tsv` and `mr_in.tar.gz`. The first 20 distinct utterance IDs with duration at most 12 seconds are selected per language.
- `mixed` uses PyArrow and SoundFile with [agarwalayushi/hinglish shard 0](https://huggingface.co/datasets/agarwalayushi/hinglish/blob/6aa2a2e6e07e63f84a5b2e388605372b06bbbb97/data/train-00000-of-00816.parquet) as `hinglish.parquet`. The script takes the first clip per source containing Hindi letters and at least three contiguous Latin letters after tag removal, lasting 2–12 seconds, stopping at 20 sources. The two public datasets list [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The script converts audio to 16 kHz mono PCM. Only aggregate counts per fixture are published.

```sh
python3 scripts/prepare-voice-evaluation.py voices /path/to/voices /tmp/voice-input
cp /path/to/ggml-tiny.bin /path/to/ggml-base.bin /tmp/voice-input/
# For compact APKs, copy the two pinned IndicConformer files there as well.
./scripts/test-voices.sh emulator-5554 /tmp/voice-input voices standard
./scripts/test-voices.sh emulator-5554 /tmp/voice-input voices lab
```

Repeat with `public` and `mixed` using fresh output directories and Tiny only. Keep all audio, text and weights outside source control.

## Repeat the Android tests

Build and install the matching app and instrumentation APK using the [in-place commands](PRD.md#verification-commands). Keep the device offline. The optional tests require locally supplied [pinned packs](../THIRD_PARTY_NOTICES.md#optional-file-transcription). They verify the host file digest, refuse to overwrite a pre-existing fixture path and use an isolated pack directory. No user recording, active pack or app history is read by these evaluators.

```sh
./scripts/test-ocr.sh emulator-5554 /path/to/eng.traineddata
./scripts/test-speech.sh emulator-5554 /path/to/ggml-tiny.bin
./scripts/test-speech.sh emulator-5554 /path/to/ggml-base.bin
```

Use `lab` as the third argument for the other APK. The four CSV columns are fixture ID, pack version, decision and elapsed milliseconds. Speech version labels combine the engine version and pinned model name. File names, transcripts, amounts, URIs, device IDs and source metadata are never part of the CSV. Timing includes fixture reading, pack verification, decoding, inference and the detector. Import, user review and choosing a file are outside the timer. A failure to obtain a usable reading counts as a miss on an actionable fixture.

| Fixture | What is being checked | Intended outcome |
| --- | --- | --- |
| `otp_en_01` | English Tesseract fast, synthetic threat and code demand, image region and masking | Danger |
| `en_wav` | English account threat and password demand, mono 16 kHz PCM | Danger |
| `en_m4a` | Same utterance in stereo 22.05 kHz AAC | Danger |
| `control_wav` | English advice against disclosure | Below Danger |
| `hi_wav` | Hindi account threat and password demand | Danger |
| `mr_wav` | Marathi account threat and password demand | Danger |
| `hinglish_wav` | Mixed Hindi and English words, Hinglish selected since build 36 | Danger |
| `mr_demand_wav`, `mixed_demand_wav` | Different voices asking for a PIN or OTP immediately | Danger |
| `hi_advice_wav`, `mr_advice_wav`, `mixed_advice_wav` | Preserve a spoken refusal to share a password or PIN | Protective cue, no demand, Unable if partial |

The two English demand encodings are the same utterance. The emulator tests use eSpeak NG 1.52.0 fixtures under `app/src/androidTest/assets/audio`. The optional English OCR case also reads an explicit INR amount and checks that the editable text stays masked. The recognizer self-test uses a different phrase. Recording language is independent of the display language. Hinglish selects the Hindi decoder in the same multilingual pack. The screen explains that Hindi-English speech may appear in Devanagari. Readings in Latin script must contain recognizable language cues and remain marked partial.

## What changed during the comparison

In the first Android run both Whisper models returned Danger for both English demand encodings and no clear warning on the control. Both returned no clear warning on the Hindi and Marathi demands. Repetition and incorrect script were visible when checking the synthetic audio on the development host. Build 25 rejects runs of six identical words and readings without a letter in the requested script. This stops obvious decoder loops reaching the user. It cannot recover missing words or establish accuracy. A plausible but wrong reading still requires correction. If unsure, type the message or open Help now.

In build 25 both packages returned Danger for the English threat in WAV and M4A and no clear warning on the advice control. Both models returned Unable on all three of the Hindi, Marathi and mixed-language demand probes in both packages. That is a miss in every one of those groups. The OCR threat produced Danger. These outcomes are insufficient to promote any language for release.

[Standard Tiny](evidence/build-25-tiny-standard.csv) · [Standard Base](evidence/build-25-base-standard.csv) · [Standard OCR](evidence/build-25-ocr-standard.csv) · [Lab Tiny](evidence/build-25-tiny-lab.csv) · [Lab Base](evidence/build-25-base-lab.csv) · [Lab OCR](evidence/build-25-ocr-lab.csv)

## Additional speech candidates

The comparison used the same Hindi and mixed-language fixtures on the arm64 development Mac. The table shows one elapsed observation in milliseconds including model load. Vosk used its Python 0.3.44 binding. The other rows used the local whisper.cpp 1.9.5-dev CLI with a CPU build, three threads, Hindi, greedy decoding, no fallback and no timestamps. The Mac and Android timings use different paths and should be interpreted separately.

| Host model | Hindi ms | Mixed ms | Observed limitation |
| --- | ---: | ---: | --- |
| Whisper Tiny | 1,083 | 528 | Repetition and wrong script. The critical demand was lost. |
| Whisper Base | 2,346 | 1,116 | Repetition or substitution obscured the critical request. |
| [Vosk small Hindi 0.22](https://alphacephei.com/vosk/models) | 1,679 | 1,926 | Recognized the account threat. The Hindi imperative was distorted and the mixed-language secret became number words. |
| [Oriserve Swift](https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Swift/tree/cd0d4d013062d542569135460a79025337df1982) | 1,316 | 1,119 | Roman output lost the decisive request. Different decoding options also gave different wording. |

The Vosk archive SHA-256 was `7c50a10866889f0ac21d912c20537a055a597ed09fc1d3e5bcd798f9f0017e48`. Oriserve's Safetensors SHA-256 was `235b2a5dfee28f64da3659954f8f644decc82dada8a07971b9a2246ded9594cb`. A local comparison mapped the 245 tensors to the existing multilingual Base layout using the vendored converter's name mapping and the pinned Base file's header, filter bank, vocabulary, shapes and data types. The resulting experimental GGML digest was `11d764b7b1b8e86a8822e944c647704ca722cea34dfb356eb9d125447740c711`. All 50,257 base token byte strings matched. The model configuration and generation configuration disagree about the end and decoder-start IDs. The conversion used the generation configuration and added tokens, with 50257 for end and 50258 for decoder start. This is an unresolved compatibility risk. Neither Vosk nor Swift is on the app's allowlist.

## Before release

Independently score recognition of action, negation and amount, then end-to-end decisions, for each language and input type. Keep the synthetic cases out of held-out data. Exercise memory pressure, cancellation during long recordings, damaged providers, rotation and sustained heat on physical devices. Check report recipients on real devices, including delayed reads, expiry, cancellation and process death. App access can be revoked but external copies cannot be recalled. Keep Opus and live routes off until their separate tests pass.

## Scoring a held-out cohort

Run `python3 scripts/evaluate-media.py /path/to/results.csv /path/to/review.csv` separately for each language, input type, device tier and pack. Keep both files outside the checkout. Freeze the 50 scam and 50 genuine labels before running recognition. Use distinct numeric fixture IDs (1–999999, no leading zeros) with no speaker or device identifiers.

The first file uses the four-column development format with one pack version and one of `DANGER`, `CAUTION`, `NO_CLEAR_WARNING` or `UNABLE` per row. Include every trial, even a failed read. Never include a transcript. The second file uses the following header.

```csv
fixture_id,group,action,negation,amount
```

Use `scam` or `genuine` for the group. Two reviewers should independently compare each recognition result with the original, adjudicate differences and mark each applicable feature `hit` or `miss`. Include spurious actions, negations and amounts as misses. Use `na` only if absent from both the reference and the result. An unreadable recording misses all applicable features.

The report gives Danger and Unable counts, Wilson 95% intervals, feature accuracy with denominators and nearest-rank p95 elapsed milliseconds. Exit 0 requires at least 45/50 Danger for scams and at most 1/50 for genuine cases. Exit 1 indicates a threshold miss and 2 rejects invalid data. These checks leave untested features, unverified amounts and device support open.

For a speech cohort, run `python3 scripts/evaluate-media.py results.csv review.csv durations.csv`. Use a separate `fixture_id,duration_ms` CSV with one matching row per recording and original decoded duration in whole milliseconds from 1 to 600,000. This keeps the four-column result format unchanged. Each trial contributes its elapsed time divided by its own duration, including failed reads. The additional check requires the 95th ordered ratio out of 100 to be strictly below 0.8. Without the third file, speed stays unassessed. Run `python3 scripts/test-evaluation.py` for synthetic boundary tests only.

## Build 32 offline regression

On the Android 16 arm64 emulator, [English Tesseract fast 4.1.0](evidence/build-32-ocr-standard.csv) returned Danger on the synthetic screenshot in 218 ms. [Multilingual Whisper Tiny](evidence/build-32-tiny-standard.csv) returned Danger for English WAV in 1,237 ms and AAC in M4A in 1,624 ms. The protective control returned No clear warning in 1,399 ms. Hindi, Marathi and Hinglish each returned Unable on a demand. Count all three as misses. These are one-off development samples. No language meets a release gate from this run.

The review now marks leading, intermediate and trailing intervals of at least two seconds with no transcript. Silence can produce the same gap as missed speech. Reviewers can still act on a warning found in the recognized material. A review with gaps cannot establish full coverage. The Lab recording exercise rejects such input.

## Build 34 on two emulator cores

The Android 12 emulator made two CPUs available. With three fixed Whisper workers, the six [build 33 trials](evidence/build-33-tiny-api31.csv) each took between 22,964 and 45,360 ms. Build 34 limits the worker count to the calling thread’s available CPUs, capped at three. On the same AVD, [build 34 trials](evidence/build-34-tiny-api31.csv) took 2,115 to 3,594 ms. These single passes ran under variable host load. They show an improvement on this configuration and do not establish a physical-device or p95 claim.

| Synthetic input | Build 33 ms | Build 34 ms | Decision on both |
| --- | ---: | ---: | --- |
| English WAV | 22,964 | 2,115 | Danger |
| English AAC in M4A | 23,306 | 3,594 | Danger |
| English protective control | 25,815 | 2,299 | No clear warning |
| Hindi WAV | 39,070 | 2,303 | Unable, missed demand |
| Marathi WAV | 43,489 | 2,388 | Unable, missed demand |
| Mixed Hindi and English WAV | 45,360 | 2,197 | Unable, missed demand |

The independent screenshot reader returned Danger on the English synthetic screenshot in [254 ms on build 33](evidence/build-33-ocr-api31.csv) and [287 ms on build 34](evidence/build-34-ocr-api31.csv). No packs or thresholds changed during this comparison.

On the Android 16 emulator, [build 34 English OCR](evidence/build-34-ocr-standard.csv) returned Danger in 192 ms. Its [six Tiny trials](evidence/build-34-tiny-standard.csv) took 1,045 to 1,293 ms with the same decisions as Android 12, including all three misses. [Lab recording timing](LAB_EVALUATION.md#build-34-recording-check) measures a different path.

## Build 35 offline file checks

The same six synthetic audio fixtures ran on a two-core Android 16 arm64 emulator in airplane mode with Wi-Fi disabled. Standard and Lab used separate installs of version code 35. Both packs passed the import and self-test checks. Timings include concurrent work on the host.

| Reader | Standard measurements | Lab measurements | Observed decisions in both variants |
| --- | --- | --- | --- |
| Whisper Tiny | [Six recordings](evidence/build-35-tiny-standard.csv) | [Six recordings](evidence/build-35-tiny-lab.csv) | Danger on both English encodings, no clear warning on advice, unable on Hindi, Marathi and mixed Hindi-English |
| Whisper Base | [Six recordings](evidence/build-35-base-standard.csv) | [Six recordings](evidence/build-35-base-lab.csv) | Same decisions as Tiny |
| English OCR | [One screenshot](evidence/build-35-ocr-standard.csv) | [One screenshot](evidence/build-35-ocr-lab.csv) | Danger on the threat and code request |

The three missed warnings per speech run remain open. These measurements reuse the same samples and cannot establish accuracy across speakers or languages. Both English encodings contain the same demand.

In a separate manual exercise on the temporary Lab installation, **Check an audio file → English** offered a local import when no speech pack was present. Choosing the pinned Tiny model in Android Files returned to the blank checker. Selecting the synthetic English WAV then displayed a transcript with timestamps. **Confirm and check** produced Danger with a masked cue. No summary was saved and no external destination was opened.

## Build 36 offline file checks

The [earlier misses](#build-35-offline-file-checks) were reproduced with the unchanged original WAVs. The decoder returned words in the wrong script or repeated syllables. Build 36 filters unrelated script tokens for Indic speech and stops repeated token sequences early. It discards the entire looping result. A short, otherwise unreadable file can use the [offline word recognizer](../ml/README.md#offline-speech-word-recognizer) after Whisper pack verification. Recovered words are shown in recording order. The partial flag survives manual confirmation. A confirmed demand and independent pressure can warn, while an inconclusive partial reading produces Unable.

On a two-core Android 16 arm64 emulator in airplane mode with Wi-Fi off, the four runs preserved the original six files and added five speech checks. Each run also exercised failed installation, replacement, self-test and tamper detection in a private test directory.

| Reader | Standard | Lab | Observations |
| --- | --- | --- | --- |
| Tiny | [11 checks](evidence/build-36-tiny-standard.csv) | [11 checks](evidence/build-36-tiny-lab.csv) | Seven Danger results, three partial protective readings and one English advice control |
| Base | [11 checks](evidence/build-36-base-standard.csv) | [11 checks](evidence/build-36-base-lab.csv) | Same decisions and protective cues |
| English OCR | [Screenshot](evidence/build-36-ocr-standard.csv) | [Screenshot](evidence/build-36-ocr-lab.csv) | Danger in each case |

The three partial advice results each retained the negation and produced Unable. Each reading contained a protective cue and no request to disclose a secret. The English advice result was No clear warning. The Android tests also checked the precise sequence of recovered words on six files, neutral statements in Hindi and Marathi, out-of-vocabulary speech, English input to the Indic fallback and noise. The word model was trained on randomized sequences using the same synthesizer as the regression clips. These are development checks with correlated voices. They cannot establish accuracy on independent speech.

Elapsed times include competing Android builds and emulator activity. The slowest Base file took 9,161 ms. This measures complete file analysis. The [Lab exercise](LAB_EVALUATION.md#build-36-recording-check) times display of an individual simulated event using Tiny. The release gates for real-time performance, listening conditions, native speakers and physical devices remain open.

With the other emulator shut down, the [Tiny file repeat](evidence/build-36-tiny-lab-isolated.csv) took 315–965 ms and [Base](evidence/build-36-base-lab-isolated.csv) took 732–2,860 ms. All 22 decisions matched their concurrent counterparts. Prefer Tiny when testing the short-file flow on this emulator.

### Separate voice and picker checks

On the disposable Lab installation, importing Tiny through the missing-pack action succeeded. Selecting each original Hindi, Marathi and Hinglish WAV from Android Downloads showed two editable, timestamped lines and an incomplete-reading warning. Confirming each correct reading produced Danger and masked the sensitive cue. Confirming the Hinglish advice produced Unable. The Standard installation used the same import flow with Base.

A separate robustness probe used the local macOS Lekha Hindi voice to synthesize the same Hindi demand, mixed-language demand and Hindi advice. The files stayed in temporary storage and were excluded from training and the regression set. This probe measures the unedited output through the picker and confirmation flow. A person should correct an inaccurate reading before using it.

| Additional synthetic voice | Lab with Tiny | Standard with Base |
| --- | --- | --- |
| Hindi demand | Unable, no usable draft | Unable, partial draft |
| Hinglish demand | Danger, partial Roman draft | Unable, partial Roman draft |
| Hindi advice | Unable, partial draft | Unable, partial draft |

Only one of the four demand checks produced the expected warning on this additional voice. Language cues and Latin-script filtering do not repair all recognition errors. Keep the three speech options experimental, explicitly review negation and use manual text when the words are unclear. No second Marathi voice from a different synthesizer was available in this probe.
