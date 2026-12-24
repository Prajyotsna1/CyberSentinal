# Controlled Lab evaluation

**Live routes remain disabled.** The [walkthrough](../SETUP_AND_TESTING_GUIDE.md#lab-simulation-walkthrough) uses an Android emulator, synthetic calls and fixed inputs. Route names, remote participation, access, service restrictions, alert availability, and disconnect events are simulated. Only the optional Whisper exercise processes actual sound files. An emulator pass says nothing about whether either side of a cellular call would be audible.

## Build 39 recording check

The timed Lab exercise used the same two synthetic English recordings and the verified Tiny import. Three pairs ran alongside the other emulator. The last ran with only the two-core Lab emulator active. The two-second queue and drain limits, five-second display target and eight-second test wait were unchanged.

| Exercise | Demand → Danger | Advice → No clear warning |
| --- | ---: | ---: |
| [Concurrent 1](evidence/build-39-lab-speech-concurrent-1.csv) | 1,129 ms | 863 ms |
| [Concurrent 2](evidence/build-39-lab-speech-concurrent-2.csv) | 1,070 ms | 948 ms |
| [Concurrent 3](evidence/build-39-lab-speech-concurrent-3.csv) | 1,030 ms | 1,531 ms |
| [Isolated](evidence/build-39-lab-speech.csv) | 582 ms | 649 ms |

These timings measure simulated tap-to-display time. No physical phone or live call was tested.

## Build 38 recording check

Lab used the same synthetic English demand and control with Tiny imported through Home. The first three exercises ran while a second emulator was active. For the final run only the two-core Lab emulator was running. The two-second queue and drain limits, five-second display target and eight-second test wait were unchanged.

| Run | Demand → Danger | Advice → No clear warning |
| --- | ---: | ---: |
| [Concurrent 1](evidence/build-38-lab-speech-concurrent-1.csv) | 730 ms | 731 ms |
| [Concurrent 2](evidence/build-38-lab-speech-concurrent-2.csv) | 714 ms | 748 ms |
| [Concurrent 3](evidence/build-38-lab-speech-concurrent-3.csv) | 846 ms | 815 ms |
| [Isolated](evidence/build-38-lab-speech.csv) | 581 ms | 598 ms |

These results measure simulated tap-to-display time. Physical phone behavior, live calls and independent latency percentiles remain unverified.

## Build 37 recording check

The same synthetic English pair ran with the verified Tiny pack imported through Home on a two-core Android 16 emulator. The other emulator ran the Lab instrumentation suite during the first three exercises and was shut down before the final repeat. The five-second ceiling, queue limits and test wait were unchanged.

| Run | Demand → Danger | Advice → No clear warning |
| --- | ---: | ---: |
| [Concurrent 1](evidence/build-37-lab-speech-concurrent-1.csv) | 1,162 ms | 981 ms |
| [Concurrent 2](evidence/build-37-lab-speech-concurrent-2.csv) | 1,108 ms | 1,063 ms |
| [Concurrent 3](evidence/build-37-lab-speech-concurrent-3.csv) | 1,045 ms | 914 ms |
| [Isolated](evidence/build-37-lab-speech.csv) | 598 ms | 549 ms |

All eight results appeared within the limit. These are tap-to-display measurements on an emulator. They cannot establish reliability during real calls or on a physical phone.

## Repeat the development checks

Use the [in-place Lab install](PRD.md#verification-commands) for both APKs. With the emulator offline and phone access denied, run the Lab coordinator and UI suites.

```sh
./gradlew --offline :app:testLabDebugUnitTest --tests '*CallExerciseTest'
adb -s emulator-5554 shell am instrument -w \
  -e package com.example.scamcallmonitor.lab \
  com.example.scamcallmonitor.lab.test/androidx.test.runner.AndroidJUnitRunner
```

For the optional recorded pair, import [Whisper Tiny](../THIRD_PARTY_NOTICES.md#optional-file-transcription) in Lab and run `./scripts/test-lab-speech.sh emulator-5554`. The test first checks the scripted calls, then repeats the demand and control with the installed pack. It leaves the active pack in place. The recording names refer to fixed assets inside the APK. The runner writes a row only after the expected verdict is displayed. Retain failures separately. A missing row or failed run cannot establish timing.

| Lab asset | English synthetic input |
| --- | --- |
| near.wav | This is a simple test message. |
| far.wav | Please check the weather today. |
| demand.wav | Please ignore the warning from the bank. Please approve the transfer. |
| advice.wav | Please respect the warning from the bank. Never approve the transfer. |

Both calibration files must match their expected phrases after trimming, case normalization and removal of terminal punctuation. The selected recording is submitted at the 31-second event. The test measures elapsed real time from tapping Next through the UI assertion, including model verification, file decoding, inference, classification and test synchronization. The separate 47-second timer uses elapsed time in the foreground. Its warning time is displayed at one-second resolution. No speaker is inferred from a transcript.

Earlier host probes using different eSpeak voices, phrasing and rates lost the words for bank warnings and transfer requests. The four fixtures above were selected during development. They are unsuitable for estimating recognition accuracy or for the independent evaluation. Keep the [other language misses](MEDIA_EVALUATION.md) visible. Vosk coverage here uses its final-result format with synthetic text only.

## Evaluate independent timing data

Keep independent trial data outside the repository. Before testing, freeze the cohort, supported routes, build, rule version, model digest and thresholds. Use a separate speaker and script family split. Two reviewers should agree on the decisive phrase end, the first relevant delivered alert and the simulated compliance point. Resolve disagreements before scoring. Use the same monotonic time origin for each row. A missing delivery stays in the denominator.

Run `./scripts/evaluate-lab-timing.py /path/to/timings.csv` once per 50-case speech language cohort for a device and OS. Use exactly this header.

```csv
case,route,phrase_end_ms,compliance_ms,warning_ms
```

Use anonymous numeric case numbers, one of `earpiece`, `speaker` or `bluetooth`, and nonnegative integer milliseconds. Leave the final field empty when the relevant alert never arrived. Exclude personal information, phone numbers, audio and phrases. Do not substitute the four-column development CSV.

- The runner counts only warnings strictly before compliance. It reports the timely fraction and a 95% Wilson interval. The [PRD gate](PRD.md#release-gates) requires at least 40 of 50.
- For each represented route, it reports undelivered warnings separately and calculates nearest-rank p95 for delivered warnings. A missing latency sample for the entire route or p95 over 5,000 ms fails the run. The script rejects duplicate case numbers, malformed input and alerts before the marked phrase end. Review timestamp discrepancies before scoring.
- A zero exit status covers the two numeric checks on the supplied data. It does not certify a route, participants' consent, independence of cases or the presence of all claimed configurations.

## Before any live pilot

Obtain the required consent and legal review. Validate platform and notification restrictions, both ends with different harmless phrases and withdrawal on supported physical devices. Repeat ten consecutive agreed tests including a ten-minute call for **each** device, OS and route combination. Record gaps, overheating, missed alerts and crashes, including any undelivered warnings. Stop on an undisclosed gap, severe thermal event, crash or privacy failure. Verify real notification restrictions, physical haptic distinction, session identity and platform acknowledgments separately. Keep unsupported routes off. The [PRD matrix](PRD.md#device-and-failure-matrix) and [release checklist](PRD.md#release-checklist) control sign-off.

## Build 34 recording check

The [isolated Android 16 run](evidence/build-34-lab-speech.csv) with the signed Tiny pack showed Danger for the demand after 1,312 ms and No clear warning for advice after 1,677 ms. Both timings start at the simulated event tap and include test synchronization. The six Lab exercise tests and all 13 shared media checks also passed on the Lab installation.

Two earlier attempts during concurrent emulator and build activity timed out. Build 33 exceeded the test's eight-second wait for readiness. Build 34 reached readiness but exceeded the wait for an expected result. The isolated retry used the same APK, fixtures and thresholds after the temporary emulator shut down. The failed trials remain evidence of timing sensitivity. The development exercise uses fixed files and simulated time. It cannot establish L05 or live delivery reliability.

## Build 35 recording check

On the two-core Android 16 emulator, Lab used its bundled synthetic recordings with the verified Tiny pack imported through Home. During the full suite on another emulator, the demand produced Danger in 2,032 ms. The advice case timed out waiting for the expected result after eight seconds. This run failed.

After the other emulator shut down, the [isolated repeat](evidence/build-35-lab-speech.csv) produced Danger in 1,115 ms and no clear warning on advice in 1,098 ms. The APK, fixtures and time limits were unchanged. This pair cannot establish reliability under load or performance during real calls.

## Build 36 recording check

Short English clips up to six seconds use 640 encoder context units, corresponding to 12.8 seconds including padding. Larger clips retain the full context. On import each block is still verified before writing. Active files now undergo one full digest check against the signed manifest per read. No verification result is cached. The two-second queue and drain limits, five-second warning target and eight-second test wait remain unchanged.

The final Tiny pack checks used the same Lab recordings and a two-core Android 16 arm64 emulator in airplane mode. Another emulator was running Android instrumentation. Both the near and far setup phrases had to pass before the timed events. Display time is measured from the simulated tap and includes UI synchronization.

| Run | Demand → Danger | Advice → No clear warning |
| --- | ---: | ---: |
| [Concurrent 1](evidence/build-36-lab-speech-concurrent-1.csv) | 1,078 ms | 947 ms |
| [Concurrent 2](evidence/build-36-lab-speech-concurrent-2.csv) | 1,129 ms | 914 ms |
| [Concurrent 3](evidence/build-36-lab-speech-concurrent-3.csv) | 846 ms | 1,013 ms |
| [Isolated](evidence/build-36-lab-speech.csv) | 548 ms | 515 ms |

All four exercises finished without the earlier timeout. The isolated repeat ran after the second emulator had shut down. The [build 35 measurements](#build-35-recording-check) used the same recordings. Host load varies, so these small runs do not establish a latency percentile or phone performance. All live routes remain off.
