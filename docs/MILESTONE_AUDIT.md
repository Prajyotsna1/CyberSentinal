# CyberSentinel milestone audit · 20 December 2026

**Build 39 is a development preview.** The December dashboard has working flows for all seven milestones. Core still needs independent validation. Hindi, Marathi and Hinglish speech remain experimental. Lab runs simulations only. Live monitoring remains off in both installs.

This audit compares the original 15-page proposal with [revision 4 of the Android PRD](PRD.md), which defines the implementation scope for `dec_month`. The [original feature map](PRD.md#original-feature-map) covers F1–F20. Earlier build records remain in the [development plan](DEVELOPMENT_PLAN.md). Use the [setup guide](../SETUP_AND_TESTING_GUIDE.md) to repeat these checks.

## Build 39 checks

**1.14.0-dec-preview · rules dec-2.4.2.** All [nine technical regressions](evidence/build-39-regressions.csv) improved against builds 37 and 38. On four synthetic voices, all 32 expected English words matched. All four demands triggered Danger and all four protective messages produced complete readings without a false warning.

- The [speech results](MEDIA_EVALUATION.md#build-39-hinglish-comparison) compare 80 technical recordings and 84 spontaneous recordings. They distinguish word recognition from script choice. The [review screen](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough) keeps the original and lets the user choose how many English terms appear in Latin script.
- The [Lab audio exercise](LAB_EVALUATION.md#build-39-recording-check) used the existing queue, drain and display limits. No live call or physical phone was used.
- Standard passed B02 for offline and compact debug and unsigned release packages. The installed offline APKs matched the recorded SHA-256 digests. All four debug APKs passed signature and 16 KB alignment checks. The unsigned offline Standard release also passed alignment. Both apps exclude network permissions and the telemetry initializer.
- Eight Python checks passed. The [app suite counts](evidence/build-39-test-counts.csv) include tests shared by the two variants. Android tests used Android 16 arm64 emulators in airplane mode. Optional recording evaluations are separate.

| Variant | JVM passed | Android passed | Android suite time | Debug lint |
| --- | ---: | ---: | ---: | --- |
| Standard | 132/132 | 77/77 | 139.874 s | 0 errors, 17 update notices |
| Lab | 146/146 | 83/83 | 181.652 s | No issues |

The debug digests identify the tested APKs in `app/build/outputs/preview39`. A later Gradle build may package identical entries in a different order.

| Offline artifact | Build 39 SHA-256 |
| --- | --- |
| Standard debug | `169f7992c35f312ddb0c8e1448064595190859044bf8d9318d9d88d62d13f0d9` |
| Lab debug | `f847024745204f85b02c2b1827626ebe3398b556e762076a0a66d87132f076f7` |
| Standard release, unsigned | `232a6c58da353d8578969e007e1389abfdc024551a0f826205e79ab1bd88a52a` |

## Build 38 checks

**1.13.0-dec-preview · rules dec-2.4.2.** [Hinglish file review](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough) now offers English spellings and the masked original. Low-confidence mixed speech can get up to two additional acoustic passes. The other language settings retain their existing readers.

- The [speech comparison](MEDIA_EVALUATION.md#build-38-hinglish-comparison) covers technical tutorials and spontaneous speech from 42 different speakers. English spelling improves on both technical samples. Mixed speech still needs careful review, and no individual accent has been certified.
- Four new synthetic OTP requests triggered Danger. The app found a protective cue in all four matching warnings against sharing. One returned Unable. The other three and all four ordinary file upload instructions returned No clear warning. The [Lab recording check](LAB_EVALUATION.md#build-38-recording-check) uses unchanged timing limits.
- B02 passed on compact and offline Standard packages in debug and unsigned release. Both installed offline debug APKs matched the build digests. All four debug APKs passed signature verification. These and the offline unsigned Standard release passed 16 KB alignment checks. Both apps continue to exclude network permissions and the runtime telemetry initializer. All six Python evaluation tests passed.

The debug digests below refer to the tested copies in `app/build/outputs/preview38`. Rebuilding after the compact checks changed the ZIP entry order. SHA-256 matched for all 479 Standard and 483 Lab files inside the offline packages.

The [suite counts](evidence/build-38-test-counts.csv) cover Android 16 arm64 emulators in airplane mode. Standard and Lab share tests. Optional media comparisons are separate.

| Variant | JVM passed | Android passed | Android suite time | Debug lint |
| --- | ---: | ---: | ---: | --- |
| Standard | 128/128 | 76/76 | 159.531 s | 0 errors, 17 dependency update notices |
| Lab | 142/142 | 82/82 | 208.176 s | No issues |

| Offline artifact | Build 38 SHA-256 |
| --- | --- |
| Standard debug | `fddaf2b42fe3a242e91ff3a0850a3d6a169ba38a6de6cb0b6d211dc37ff87d1f` |
| Lab debug | `8d4f03d735adb03a87bed9f2ece61fe534630ebcc7a4ba6af2ff903f010e48ed` |
| Standard release, unsigned | `04c063cf2f6820c429db0a3dbd21e10884958b5411f25c91516511b638b35c62` |

## Build 37 checks

**1.12.0-dec-preview · rules dec-2.4.1.** See the [offline setup guide](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough) for the APK with language models included and the smaller build with optional imports.

- The [three second-voice misses](MEDIA_EVALUATION.md#build-37-voice-checks) now trigger Danger. Across the 33-clip synthetic set each installation passed 34 request checks and 32 advice checks with the two Whisper configurations. Hindi and Hinglish share the new reader. Marathi has its own reader.
- [Public recordings](MEDIA_EVALUATION.md#natural-speech) show better transcription on all three small samples. The mixed-script Hinglish error rate remains high. Results by accent and on real phones are unknown.
- The original 44 speech checks and two OCR checks passed. The [Lab timing exercise](LAB_EVALUATION.md#build-37-recording-check) retains its five-second limit. Live call capture remains off.
- Both compact and offline Standard packages passed B02 in debug and unsigned release. The first package check caught network permissions inherited from ONNX Runtime. Both variants now remove those permissions and the telemetry initializer. Runtime telemetry is disabled. The four final debug manifests were inspected, and both installed offline APKs matched their build digests. All four debug APKs and the offline Standard unsigned release passed 16 KB alignment. All six Python evaluation tests passed.

The [complete suite counts](evidence/build-37-test-counts.csv) cover the final offline builds on Android 16 arm64 in airplane mode. Standard and Lab share tests. The file comparisons and timed recordings are additional checks.

| Variant | JVM passed | Android passed | Android suite time | Debug lint |
| --- | ---: | ---: | ---: | --- |
| Standard | 119/119 | 73/73 | 176.025 s | 0 errors, 17 dependency update notices |
| Lab | 133/133 | 79/79 | 163.91 s | No issues |

| Offline artifact | Build 37 SHA-256 |
| --- | --- |
| Standard debug | `3e653d4a48cef83a20eb3e2a42aa64e4c4d5aedd4ae6d2fa9a6ccff70a8d076c` |
| Lab debug | `1a4af35952b41aa711e099d7332f19879fb4c98965a13debcc240fb8ed9d1ab6` |
| Standard release, unsigned | `d18811ff96ff1a643fdd726715b275d6b423982cf2a4939376e3a4750ca1a84c` |

## Build 36 checks

**1.11.0-dec-preview · rules dec-2.4.0**. The [audio walkthrough](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough) covers pack setup, recording language and manual correction.

- **Speech recognition.** Both signed packs in Standard and Lab now recover the three earlier missed demands after review. A short unreadable recording can use an offline vocabulary of 251 words. Hinglish has its own recording option. Partial and phonetic readings flag uncertainty. The [file evaluation](MEDIA_EVALUATION.md#build-36-offline-file-checks) includes the 44 speech checks, both OCR checks, limitations and timings.
- **Lab timing.** The short English path reduces encoder padding and removes duplicate hashing during verification of the active pack. All three [concurrent Tiny exercises](LAB_EVALUATION.md#build-36-recording-check) completed within the original limits. No real call or participant audio was used.
- **Packaging.** Standard debug and unsigned release passed B02, including checks for the new model and vocabulary digests. Both debug builds matched the installed APKs. The three APKs passed 16 KB alignment. The Python evaluation suite passed all six tests.

### Build 36 verification

The [complete suite counts](evidence/build-36-test-counts.csv) cover both variants on Android 16 arm64 in airplane mode. They share tests. Optional file comparisons and timed exercises are separate.

| Variant | JVM passed | Android passed | Android suite time | Debug lint |
| --- | ---: | ---: | ---: | --- |
| Standard | 115/115 | 72/72 | 271.962 s | 0 errors, 17 dependency update notices |
| Lab | 129/129 | 78/78 | 259.632 s | No issues |

In an earlier Standard run the emulator's System UI process crashed during the demo test. The activity lost its Compose view. Both full suites passed on the final APKs after restarting the emulator with software graphics. The separate [second-voice tests](MEDIA_EVALUATION.md#separate-voice-and-picker-checks) missed three of four expected warnings. The original synthetic regressions cannot establish speaker-independent accuracy.

| Artifact | Build 36 SHA-256 |
| --- | --- |
| Standard debug | `fd0ff3838f46557f824f63efd3e963ecdd18474d4365af784026f115ace202b9` |
| Lab debug | `d3a6d818d6dd21deedd1e9dc10ab3b13db08a4edd134288eb3dce390f3037951` |
| Standard release, unsigned | `6b0b9321babda23e7c8061e87f69063fce76faa7ea407c659cf4eef6308767da` |

## Build 35 checks

**1.10.0-dec-preview · rules dec-2.4.0**. The [setup guide](../SETUP_AND_TESTING_GUIDE.md#offline-payment-regression) includes the two-line payment example, saved-check filters and reader setup. The earlier build 34 device matrix remains historical.

| Area | What changed | Regression check |
| --- | --- | --- |
| Paste and Android Share | A message can include one UPI link at the end of a line. Query fields remain inert. A malformed or repeated link supplies no amount, and independent demands can still warn. | Check both orders of the message and link. Switch Receive to Pay. Try duplicate amounts and split fields. |
| Text and media | The detector distinguishes reassurance from refusals and requires whole payment words. Masked deadlines retain their meaning. OCR rejects ambiguous amount fragments. | Check reassurance and genuine advice in four languages, “send feedback”, a masked time limit and split or ranged amounts. |
| QR and files | Home labels the QR picker. A missing reader can be installed from the result. Failed links have a retry action. | Cancel a picker, import a reader, then retry an addition. The previous result stays intact and a fresh file selection is required. |
| Call logs | Saved checks load as they scroll into view. Warning and UPI filters appear when they narrow the list. Stale edits leave other records readable. | Delete the last matching entry. Expire one of two summaries and attempt to save the expired edit. |

### Build 35 verification

Both variants built offline on `dec_month` at `ff74b8a` with the existing local changes and this update. A disposable Android 16 arm64 emulator ran the [complete suites](evidence/build-35-test-counts.csv) offline. The suites share tests. Counts are per variant.

| Variant | JVM passed | Android passed | Android suite time | Debug lint |
| --- | ---: | ---: | ---: | --- |
| Standard | 113/113 | 68/68 | 310.519 s | 0 errors, 17 dependency update notices |
| Lab | 127/127 | 74/74 | 247.019 s | No issues |

The six Python evaluation checks passed. The Standard debug and unsigned release APKs passed the B02 packaging checks. Both debug APKs and the unsigned Standard release passed 16 KB alignment. Both installed debug APKs matched their build digests. The synthetic [file recognition results](MEDIA_EVALUATION.md#build-35-offline-file-checks) are separate from these counts.

On the second emulator, an Android share of the synthetic PIN demand produced Danger in Hindi. Switching to English kept the check. Adding the sample QR through Android’s picker required confirmation. Receive showed the ₹2,000 direction conflict and masked payee. Pay restored the PIN warning. Undo removed the payment and kept the warning.

The separate [Lab recording check](LAB_EVALUATION.md#build-35-recording-check) timed out on advice during concurrent testing and passed in isolation. Performance under load remains unresolved.

The reset check used only the disposable Lab installation. After confirmation, the app closed. The installed Tiny pack and language preference were gone, the original file in Downloads remained, and Call logs was empty on relaunch.

| Artifact | Build 35 SHA-256 |
| --- | --- |
| Standard debug | `a6126b0a4813c134507081004a6c48cefd6d5684ac54a92f3749a591f65102e6` |
| Lab debug | `0ef959885f950c1edd5b71b6ff4487ce9270406e2c80d94f063609ada8ef20d8` |
| Standard release, unsigned | `9d062974bfe439ccc8468b1fd956844c83878c2b189624076788eb9adc3c2de6` |

## Milestones and outstanding work

| Milestone and acceptance cases | Working in this preview | What still blocks acceptance or release |
| --- | --- | --- |
| **0 · T00, initial T05** · B01, B04 | In-place upgrade, four tabs, manual checker, payment direction and a fresh offline build from copied sources. The preview script now supports `--test` on a selected emulator. | Repeat B01 from a checkout of the recorded project changes. Verify the signed candidate, attributed dependencies, corresponding source, model provenance and supported distribution channel. |
| **1 · T01a, T03a, T04** · B03, P03, U01, R01–R03 | Setup stays Off without consent. Help works before a check, including combined exposure and financial recovery. Demo calls use synthetic caller lines and have no real call, message or storage actions. | Check recovery destinations on an Indian handset under an approved procedure. Have two speakers per language review critical copy and announcements. Validate physical permission changes before any live test. |
| **2 · T02, T03b, T05** · D01–D08, U02–U03, Q01–Q06 | Paste, share, QR, link, undo and timeout. Results identify the first observed cue, source and reasons behind a warning. The checker distinguishes protective advice, private code demands and public codes. | Repeat the offline demo with evaluator-selected inputs. Run held-out language and payment sets, including unusable items. Repeat TalkBack and accessibility checks with users on phones. |
| **3 · T01b, T06** · B02, P01–P02, S01–S03 | Separate packages, offline startup, reviewed encrypted summaries, corrections, legacy review, expiry and deletion. Debug and unsigned Standard release checks passed. | Test the signed build across phone vendors. Check logs, recents, lock, cloud restore, device transfer, legacy migration, erase and external copies. Use disposable installs for irreversible tests. |
| **4 · T07** · H01–H02 | Six paired scenarios in each of four display languages, a comparison after answering, and a manually reviewed check-in outside Practice. Tips has Roman Hinglish guidance. A scorer now checks paired pilot results. | T07 stays open for independent review of all 24 pairs, critical guidance and accessibility. Run the 32-person counterbalanced pilot and review participant actions, understanding and recovery. |
| **5 · T08** · M01–M04 | Optional English OCR and Whisper file review, local IndicConformer models, Hinglish selection, editable partial readings, timestamps, visible gaps, editable amounts and masked text. User-reviewed PDF sharing and content-free evaluation tools. | Improve code-switching and validate each language, accent group and input type on held-out data. Check PDF readers and grant expiry, storage exhaustion, cancellation, memory, temperature and speed. Opus remains disabled. |
| **6 · T09** · L01–L05 | Lab simulations exercise consent, route failures, warnings, fake disconnect confirmation, bounded completion, interruptions and explicit QR linking. Optional English files run through Whisper. | All seven [live-operation items](PRD.md#t09-live-lab-only) remain open. They require reviewed consent, physical devices, two-sided audio and real platform integration. No cellular route is approved. |

**Original feature scope.** F2, F5–F9, F11–F13 and F15–F18 use the revised Core behaviors. F3 and F14 cover selected files. F10 and F20 span reviewed summaries, observed evidence and Media. F1, live parts of F2/F6/F7 and F19 remain Lab exercises. F4 cloud audio, predicted scam stages, OTP surveillance, automatic messages to relatives and automatic disconnects remain outside the preview. The current PRD replaces or defers these proposals.

## Changes made after build 28

| Build | Change and check |
| --- | --- |
| 29 · 1.8.0 | Completed five Tips rules and seven guides in Roman Hinglish. Removed the misleading automatic OTP warning claim and distinguished recovery from reporting suspicious communications. Checked the guidance against the [Reserve Bank of India booklet](https://rbi.org.in/commonperson/images/FAME202426022024.pdf#page=31) and [Department of Telecommunications guidance](https://www.pib.gov.in/PressReleaseIframePage.aspx?PRID=2307871&lang=2&reg=48). Help and Practice passed 9/9 Android checks. |
| 30 · 1.8.1 | Added **Show observed cues**, source and reason labels, original-order evidence and tests for negation, warning prefixes, pressure, warning bypass and public codes in mixed-language text. Home and accessibility passed 7/7. |
| 31 · 1.8.2 | Replaced preset demo scores with decisions from synthetic caller lines. Added an ordinary account reminder and a timed transcript. Clearing the conversation keeps the clock and evidence. Ending the demo clears the session. Setup and demo passed 4/4. |
| 32 · 1.9.0 | Marked intervals of at least two seconds without a transcript, preserved clause boundaries across gaps and masked spoken digits across spans. Pinned Cancel below the review list. The corrected review and media group passed 13/13 on Android 16. [Native media results](MEDIA_EVALUATION.md#build-32-offline-regression) include three missed demands. |
| 33 · 1.9.1 | Restricted postal PIN handling to address context, kept UPI PIN requests visible and removed unused percentage displays. Lab shows the observed reason, rejects stale evidence after 60 seconds and keeps a warning visible until dismissal or end. Duplicate evidence after dismissal no longer produces a misleading all-clear. Added pilot and media scorers and the emulator test option. |
| 34 · 1.9.2 | Limited Whisper workers to the CPUs available to the calling thread, up to three. If CPU affinity cannot be read, use one worker. The only runtime change since build 33 is in the offline file reader. |

**Privacy impact.** The new cues are fixed labels. A reviewed recording can add a gap flag to a retained summary. Older summaries default to no recorded gap. No source audio, image, message, extracted secret or new permission is needed for these changes. Tests used synthetic content, fake external actions and local packs. The main emulator was updated in place. The ordinary suite exercises data reset with a fake request. The [earlier disposable-device check](DEVELOPMENT_PLAN.md#verification-record) covers an actual reset.

## Build 34 native and device checks

- **Speech performance.** The same six synthetic files took 22,964–45,360 ms each on the two-core Android 12 emulator before the change and 2,115–3,594 ms each afterwards. The reader now caps worker threads at the number of CPUs available to the process. Host load varied. See the [paired measurements](MEDIA_EVALUATION.md#build-34-on-two-emulator-cores).
- **Recognition.** Android 12 and 16 agreed on all six decisions. English demands produced Danger, the protective control stayed below Danger, and Hindi, Marathi and mixed Hindi-English demands all returned Unable. The multilingual misses remain open. English OCR returned Danger on the synthetic screenshot.
- **Help.** Across [20 cold starts](evidence/build-34-help-api31.csv) of the Help shortcut on Android 12, nearest-rank p95 time to the first activity window was 867 ms. The measurement used Android’s `am start -S -W` TotalTime with the HELP_NOW action. The first and last accessibility trees included the financial-loss option. On Android 16, two taps from Home showed recovery, bank and reporting actions offline. No call, report, message or payment was sent.
- **Lab.** The [isolated recording test](LAB_EVALUATION.md#build-34-recording-check) displayed Danger for the simulated demand in 1,312 ms and No clear warning for the advice in 1,677 ms. Earlier loaded runs timed out on build 33 during readiness and build 34 waiting for a result. A successful retry leaves reliability under load open.
- **Installed apps.** Standard and Lab were upgraded in place on `emulator-5554`. Both installed APK digests matched the local debug builds. Standard opened in English. Lab retained Hindi with phone access denied. System showed monitoring Off in both.

## Verification record

The source is `dec_month` at `ff74b8aef6a47f0f425b2d1def876f458efb7f85` plus local December changes. The app is `1.9.2-dec-preview` (code 34), with suffix `-lab` on Lab. The rule version is `dec-2.3.0`. The classifier is `cybersentinel-tfidf-lr-v1` with SHA-256 `9f107476a32a8f1fd8fd4d552f80b3bad3fb00cc9e5567f5bdf81b39ddf7da13`. Toolchain versions were JDK 21.0.13.1, Gradle 9.3.1, SDK 36, NDK 28.2.13676358 and CMake 3.22.1.

- **JVM** · Standard 107 passed, Lab 121 passed, zero skips. The variants share tests. Counts are per run.
- **Evaluation scripts** · Six synthetic checks passed for paired outcomes, input rejection, cohort boundaries, missing warnings, speed and accuracy. No independent participant or speech data was generated.
- **Packaging** · Both debug lint tasks passed. Standard reported 17 available-version notices. Lab reported no warnings. The Standard manifest, code, dependencies and task graph checks passed for debug and release. Both debug APKs and the unsigned Standard release passed 16 KB alignment checks.
- **Offline rebuild** · A temporary Git checkout included the wrapper, executable scripts and non-ignored Android build inputs. Existing dependency caches were available. Gradle ran with the build and configuration caches disabled. The checkout tree was `dc92b62f028f17474104f72f14877db9aa47f264`. All 49 tasks executed, Standard assembled and 107 JVM tests passed in the clean checkout. The project branch and index were left untouched.

| Artifact | Build 34 SHA-256 |
| --- | --- |
| Standard debug | `591e011d4d9b89e691576b97fa078c0fbb2216847e340c76380ff25704973ec3` |
| Lab debug | `42942dfcceb9379c4e88bb628d7224bb044484701e2872cddd9d68dadef87065` |
| Standard release, unsigned | `70fbca3415dca9ae0f1f2c77bbc80df6141375ecabfd2c10d834f32c6995dd18` |

### Offline emulator runs

All installations used arm64 Android images. The primary Android 16 emulator retained its existing data and separate English Standard and Hindi Lab preferences. The other four devices were temporary AOSP emulators. Times in this table are Android instrumentation suite durations. They vary with concurrent emulators and build tasks.

| Android | API | Standard build 33 | Duration |
| --- | ---: | ---: | ---: |
| 12 | 31 | 64/64 | 99.496 s |
| 13 | 33 | 64/64 | 83.171 s |
| 14 | 34 | 64/64 | 127.868 s |
| 15 | 35 | 64/64 | 91.487 s |
| 16 | 36 | 64/64 | 137.649 s |

Lab build 33 passed 70/70 on Android 16 in 181.112 s. Its optional native recording pair runs separately.

### Build 34 final runs

| Android | Variant | Tests passed | Duration |
| --- | --- | ---: | ---: |
| 12 · API 31 | Standard | 64/64 | 77.334 s |
| 16 · API 36 | Standard | 64/64 | 115.552 s |
| 16 · API 36 | Lab | 70/70 | 134.689 s |

The [per-suite counts](evidence/preview-test-counts.csv) include the successful full runs and build 34 JVM suites. The earlier failures are recorded below. The Android 16 targeted tests passed 13/13 media checks in each variant and 6/6 Lab simulation checks.

**Build 34 manual regression.** On Android 12 in airplane mode with Wi-Fi disabled, Android Files returned the [synthetic payment QR](evidence/qr-2000-test.png). The checker showed ₹2,000 and a masked payee. Receive produced Danger. Pay removed the direction warning and retained independent verification. New check followed by the [unsupported QR](evidence/qr-unsupported-test.png) showed Unable with Help and no stale amount. New check restored the blank field. An Android share of protective advice produced no warning. A separate share with a threat and a code demand produced Danger and hid the digits. Expanding the cues showed pressure before the private code request, with both labelled as reasons. These were development fixtures selected during implementation. The independent demonstration remains open.

Failures and retests are part of the record.

- Android 12 first exposed an intermittent missing Compose root in check-in and a reproducible hidden Cancel at 200% text. Build 32 moved Cancel outside the scrolling list. The test now scrolls to rows as they enter the list. The complete Android 12 rerun passed. The three review cases passed again with the final keyboard handling.
- On Android 15, build 32 missed the expected masked accessibility node while the disposable launcher was unresponsive. After restarting that launcher, the targeted build 33 rerun passed 10/10, followed by the full suite above.
- On Android 16 the initial Standard and Lab runs passed 63/64 and 69/70. Both lost the confirmation row between editing the OCR amount and tapping Confirm. The test now clears input focus, waits for the keyboard to close and scrolls to the visible button. The selected Standard review suite passed 3/3 twice before the full rerun. This was a change to test synchronization. Both build 33 application APKs stayed identical during those retests.
- Cold Home launches under concurrent build load took 3,615 ms for Standard and 1,493 ms for Lab. A later Standard launch took 1,134 ms. The slowest observed Lab relaunch took 7,974 ms during concurrent testing. These are individual Home startup observations. The cold Help and text-result p95 gates need their own measurements on the reference phone.

## Independent release evidence still needed

1. **[Core evaluation](CORE_EVALUATION.md).** Freeze the build and separate speaker and script families. Two reviewers should label and adjudicate 50 actionable and 50 genuine cases for each of English, Hindi, Marathi and Roman Hinglish. Require at least 45/50 Danger on scams and at most 1/50 on genuine inputs per group. Count an unreadable actionable case as a miss. Independently check 120 or more payments, at least 30 per category, with all handled correctly and no external actions.
2. **[Pilot](CORE_EVALUATION.md#scoring-the-paired-pilot).** Include eight adults per language, at least eight older adults, six newer UPI users and TalkBack users. Require verification before simulated harm on at least 80% of guided scam tasks, a gain of 10 percentage points or more, a genuine-task completion decline of at most five points and 28/32 finding financial help unaided within 20 seconds.
3. **[Device matrix](PRD.md#device-and-failure-matrix).** Include current stable Android and three phone vendors across 4 GB, 6–8 GB and higher memory tiers. Record p95 cold Help within two seconds and text results within 500 ms on the baseline phone. Any privacy leak or unintended real action blocks the affected release.
4. **[Media evaluation](MEDIA_EVALUATION.md#scoring-a-held-out-cohort).** Repeat the independent 50 + 50 gate per promoted language and input type. Score action, negation and amount errors, and p95 speech time below 0.8× duration. Verify the actual pack, device tier and reader. Synthetic English results cannot establish multilingual accuracy.
5. **[Lab evaluation](LAB_EVALUATION.md).** Obtain qualified legal and consent review before external live testing. Validate withdrawal, eligibility, both speakers, Whisper and Vosk finals, sample timing, bridge and audio loss, actual alert restrictions, haptics, session identity and Telecom confirmation. Require ten consecutive agreed calls per device, OS and route including a ten-minute call. Check earpiece, speaker and Bluetooth separately. Measure at least 40/50 timely warnings per supported language, p95 delivery within five seconds and undelivered alerts separately. Stop on undisclosed gaps, privacy failures, crashes or severe thermal events.
