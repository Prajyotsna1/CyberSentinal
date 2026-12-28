# CyberSentinel Build 54

Android 12+ arm64 development previews. Standard, Connected, Lab, Guard and private device Pilot use version code 54 and names starting with `1.29.0`. The standalone Phone and the offline Phone and Pilot exercises keep their separate versions.

## What changed

- Home, Saved checks, Tips, Practice and System keep screenshot protection during tab changes. The media reader, dialler, in-call screen and private Pilot use the same window safeguards. They exclude autofill and content capture and disable Recents screenshots on Android 13 and later. This also limits screen sharing. The controls still expose Android accessibility information.
- Screening numbers, gateway fields, invitation tokens and experimental account credentials use private editors. The fields avoid saving editing state on recreation. The gateway setup form scrolls on small screens and announces connection results.
- Bottom tabs show a selection bar and expose a single selected tab to screen readers. At large sizes Saved checks gets extra space. UPI payment direction shows a selection mark and exposes one radio group. Inputs and buttons have higher contrast outlines.
- Saved-check actions include their date and time for screen readers. Summary and PDF review have named panes. Comparison announces the number selected and the result. Save and share failures are announced. System → Privacy and data explains when unsaved checks and practice answers disappear.
- The preview adds no permissions. No classifier, payment decision, call deadline or automatic ending policy changed. Standard and ordinary Connected have no Internet permission. Online account experiments use a separate package.

## Device results on 27 December 2026

The physical test device was a Nothing A001 with Android 16, API 36, firmware 2610281604 and 7,403 MiB of visible memory. It used USB debugging and synthetic data. The network, system font, accessibility settings, phone roles and runtime permission choices were left alone. Test layouts used 200% type in English, Hindi, Marathi and Hinglish.

| Preview | Android test executions passed | Cold Help p95 over ten launches |
| --- | ---: | ---: |
| Standard | 97 | 1,463 ms |
| Connected | 102 | 1,573 ms |
| Lab | 103 | 1,520 ms |
| Guard, focused | 12 | 1,661 ms |
| Private device Pilot, focused | 16 | 1,552 ms |

The [physical device worksheet](evidence/build-54-device-checks.csv) records the APK hashes, observed outcomes and timing misses. These 330 executions include shared tests repeated by package. Standard, Connected, Lab and private Pilot preserved a synthetic encrypted summary across the 53-to-54 upgrade and kept it deleted after reopening. Guard used a fresh phone installation. A clean Android 16 emulator separately verified upgrades to the final Standard, Connected and Guard APKs.

The first Standard run exposed a clipped Tips label and an assertion that confused placeholder text with a restored draft. Both were corrected. A later Help verification assertion failed once and passed on the unchanged APK during the complete rerun and five consecutive individual checks. The log and storage scans found no synthetic markers. No app UID byte counters increased during the Help and payment checks.

**Speech timing remains a limitation on this phone.** Guard's cached reader processed 20 short inputs with a p95 of 1,304 ms. The 8-, 12- and 20-second samples took 2,961, 3,180 and 3,436 ms. All three exceeded the two-second deadline. The benchmark now reports those misses separately. Late results remain ineligible for automatic ending. These measurements used synthetic inputs on USB, with no carrier or provider call.

Standard processed the English screenshot and eleven audio files on two runs. Both runs warned on the seven demands, gave no warning on the control and returned **Unable to assess** on three incomplete advice readings. On both runs, six of eleven files finished in under 80% of their duration. The three advice files and two short demand files missed this target. Corrupt replacement, failed storage, interruption and removal tests passed.

The JVM suites passed 1,881 executions across ten configurations. Standard, Connected and Guard release lint reported no issues. Separate offline emulator checks passed on APIs 31, 33, 34, 35 and 36. The isolated account demo passed five local backend tests and seven phases across Android 15 and 16 emulators, including deletion and revocation. The regular previews have no account UI.

The local build folder contains `out/build54/VERIFICATION.md`, five debug previews under `out/build54/artifacts`, checksums and per-package results. Test counts include repeated cases across packages. The development results cannot establish public release readiness.

## Reproduce the checks

Use the [Build 51 toolchain](BUILD51.md#reproduce-the-local-checks) and Python 3.11 or later. For the private device Pilot use an existing [lab host](M4_M5_BUILD46.md#build). The host run includes the previous regression suites, JVM variants, release lint, package and model checks, and hardware runner tests. The package checks reject an exported report provider, an unexpected report authority or embedded instrumentation markers.

```sh
ML_PYTHON=/path/to/training-venv/bin/python ./scripts/test-build54.sh
```

### USB phone

Use a dedicated, unlocked test phone with an arm64 Android 12+ installation. The harness uses ADB for development. Keep just one authorized USB phone connected. Keep the screen on while tests run. Use synthetic inputs only. The runner never chooses a phone role, grants runtime permissions, changes device settings, places calls, opens a real report, signs in or clears the app. Test packages remain installed. The encrypted fixture is separate from normal history and removed after the upgrade check.

```sh
./gradlew --offline --max-workers=2 :app:assembleStandardDebug :app:assembleStandardDebugAndroidTest \
  :app:assembleConnectedDebug :app:assembleConnectedDebugAndroidTest \
  :app:assembleGuardDebug :app:assembleGuardDebugAndroidTest \
  :app:assembleLabDebug :app:assembleLabDebugAndroidTest
run=$(mktemp -d "${TMPDIR:-/tmp}/build54.XXXXXX")
python3 -B scripts/test-build54-device.py --usb standard "$run/standard.json" --fresh
python3 -B scripts/test-build54-device.py --usb connected "$run/connected.json" --fresh
python3 -B scripts/test-build54-device.py --usb lab "$run/lab.json" --fresh
python3 -B scripts/test-build54-device.py --usb guard "$run/guard.json" --fresh
```

For private device Pilot, use the initialized lab host to build the device variant. The offline exercise uses in-memory samples. It does not start a peer session.

```sh
./gradlew --offline --max-workers=2 -PdeviceCalls=true :app:assemblePilotDebug :app:assemblePilotDebugAndroidTest
python3 -B scripts/test-build54-device.py --usb pilot-device "$run/pilot-device.json" --fresh
```

For a clean test of replacement, substitute `--upgrade-from out/build53/artifacts` for `--fresh`. Both install modes require an empty package and test slot. The upgrade mode verifies the previous package, version and signing identity, writes a reviewed synthetic OCR and QR summary with Build 53, installs 54 in place and verifies the labels, intent, amount, retention deadline and deletion. Without an install flag the exact current app and test APKs must already be installed. Each run requires a new report filename.

Use `--emulator emulator-5554` instead of `--usb` on a dedicated Android virtual device. The report records the device type. Never enter emulator results into the physical-device worksheet.

The runner compares installed hashes, measures Android's reported time for ten cold Help launches, and checks every expected test result. Standard, Connected and Lab run their complete default suites. Guard and private Pilot use an explicit list of privacy, accessibility and synthetic checks to avoid launching phone or peer integration tests. Optional native tests require separate model files.

The runner looks for three synthetic strings in the app UID's available logs and private data folders. Only aggregates are written. Camera, keyboard, accessibility service and vendor logs remain outside the scan. The Help and payment test checks app UID transmit and receive counters. This measures those flows during that interval. It cannot replace a network trace or a human privacy review.

### Optional native file tests

With the exact Standard app and test APKs installed, use verified local model files. The runner uses only test cache paths and refuses to overwrite existing fixtures. It tests English screenshot reading, eleven synthetic WAV and M4A files, corrupt replacements, simulated storage failure, cancellation and removal. No microphone or personal file is used.

```sh
python3 -B scripts/test-build54-media.py --usb --ocr "$ENGLISH_OCR" --tiny "$TINY" "$run/media.json"
```

For Guard use the [synthetic speech benchmark](BUILD52.md#reproduce-the-checks). Test a paired provider, real call routes or automatic ending only under the separate controlled protocol. The [account sandbox exercise](M2_M3_BUILD42.md#repeat-the-account-tests) uses two disposable emulators and a local demo project.

## Manual acceptance

Use this alongside the [D1–D6 device plan](PRD_V5.md#6-physical-device-acceptance-plan) and [release worksheets](M7_RELEASE_REVIEW.md#complete-a-review). Bind evidence to the actual APK hash. Leave unmeasured combinations unverified. Do not record personal identifiers, screenshots of private data, transcripts or credentials.

| Exercise | Expected observation |
| --- | --- |
| Install on stock devices with developer options off. Decline every optional role. Repeat an in-place upgrade. | Help, typed and QR checks, file review and retained summaries work without setup. The original expiration stays fixed. |
| At 320 dp, 200% and maximum supported text size, repeat English, Hindi, Marathi and Hinglish with TalkBack. | Hear the selected tab, one masked warning, payment direction and confirmation choices. Reach Close, Cancel, recovery and verification without clipped controls. Never dial a public number during testing. |
| Compare two synthetic investment checks, then edit the selection. Open a redacted PDF preview. | Hear the selected count and result. Only reviewed labels appear. A cancelled or expired share cannot reopen. Recipients can keep copies they already obtained. |
| Enter a dummy code, rotate, background, lock, inspect Recents, then return. Try the same in the number editor and gateway dialog. | No private snapshot, restored draft, automatic submission or repeated action. |
| Repeat on a nearly full device with a damaged pack. Verify backup, transfer and restore on an authorized second device. Inspect app network traffic and logs. | Prior good data survives failed writes. Missing readers cannot claim success. Private data stays excluded. No undeclared transfers or restored secrets. |
| Use the isolated account demo with two test identities and devices. Delete an account during an open review. | Online actions require confirmation. Revocation clears stale previews and queued operations. Existing local copies follow their separate retention policy. |

Automated semantics and layout checks cannot establish spoken TalkBack quality. One phone cannot establish cross-vendor behavior, accessibility sign-off, carrier coverage, battery efficiency or production approval. The release decision stays on Hold.
