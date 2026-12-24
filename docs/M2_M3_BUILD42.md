# Build 42 · Hindi and Marathi files and Connected account testing

**1.17.0-dec-preview** · [Requirements](PRD_V5.md) · [Build 41 baseline](M2_M3.md) · [Draft account data map](M3_DATA_MAP.md)

M2 and M3 are in development. M4 is on hold. All three regular packages remain offline. Only the separate Connected debug sandbox has an account screen and a test transport. Use disposable accounts and synthetic files there.

## M2 · Speech

The [Build 41 trials](evidence/build-41-files.csv) abstained on both advice and ordinary speech in Hindi and Marathi. Short recordings were reaching a limited word spotter which always returned partial text. Its vocabulary also lacked the last word of the Hindi travel clip. A fixed training label length could truncate slow Marathi inflections.

- [IndicReader](../app/src/main/java/com/example/scamcallmonitor/media/IndicReader.kt) retries a short borderline single-span Hindi or Marathi CTC reading with different padding and speed. Both additional readings must reach 0.85 with the original words and nearby times. It keeps the original clock.
- [IndicWords](../app/src/main/java/com/example/scamcallmonitor/media/IndicWords.kt) keeps the existing word-spotting result partial. For low-confidence specialist input up to six seconds, a second network with 53 extra words and longer context can now provide a complete draft. It must agree with every shared word in order and time. At most one additional word outside the first vocabulary can occupy an uncovered interval. The app checks sustained scores, speech under each word, uncovered sound, long pauses and repeat timing. It does not use a risk level, expected sentence or filename in decoding.
- The original input sample rate selects the 8 kHz weights. For those files, all four frame offsets must retain the same sequence of sustained IDs. The unshifted reading and at least two further passes must meet the full thresholds. Other rates use the original and a 10 ms offset. A weak initial suffix such as “ना” in “अपना” is accepted only with the longer word supported by both networks and a separate intact negative later in the phrase.
- Partial readings and missing speech continue to count as incomplete. Listen to the original and correct the editable transcript before confirming. English and mixed-language files keep their existing paths. The two IndicConformer files, detector rules and decision thresholds are unchanged from Build 41. See the [training notes](../ml/README.md#build-42-verification-models) and [package checks](../scripts/check-packages.py) for model details.

### Development measurements

The [24 trials](evidence/build-42-indic-files.csv) use six synthetic sources, each repeated unchanged, at half amplitude, with a 10 ms leading delay and downsampled to 8 kHz. All eight demands returned Danger. All eight protective statements and eight ordinary clips returned No clear warning before edits. The four original advice and ordinary recordings matched the expected words exactly in the acoustic test. Both 8 kHz advice clips retained the refusals. Unknown vocabulary, unrelated speech splices and large gaps remain negative tests. In the [Hinglish repeat](evidence/build-42-hinglish-files.csv), the demand returned Danger, the two controls returned No clear warning and an invalid file returned Unable.

These are development cases used during tuning. The transformations reuse the same speakers and scripts. They do not establish human recognition accuracy or independent performance. All three languages remain experimental. There is no live automation. The two acoustic networks use the same synthesizer and can make correlated mistakes. The emulator was busy during timing, so use physical devices for the speed gate.

### Repeat on a disposable arm64 AVD

The local preview folder is `app/build/outputs/preview42/`. The Standard Hindi and Marathi APK includes both packs. For compact Standard, use the verified external packs. Build with the [repository setup](../SETUP_AND_TESTING_GUIDE.md). Match the Standard debug Android test APK to this code.

```sh
./gradlew --offline :app:assembleStandardDebug :app:assembleStandardDebugAndroidTest
adb -s emulator-5554 install -r app/build/outputs/apk/standard/debug/app-standard-debug.apk
adb -s emulator-5554 install -r -t app/build/outputs/apk/androidTest/standard/debug/app-standard-debug-androidTest.apk
python3 scripts/test-indic-files.py emulator-5554 --packs out/indic-models
python3 scripts/test-evaluation.py
```

For a self-contained build, set `ORG_GRADLE_PROJECT_indicModels` to the absolute directory containing only the two pinned ONNX files before building. Omit `--packs` when running the file test on that APK. The runner exits unsuccessfully on any unexpected decision.

Follow the [independent protocol](M2_M3.md#independent-scoring-protocol) with a frozen APK on new speakers and script families. The optional `--reviews first.csv second.csv` argument to [evaluate-media.py](../scripts/evaluate-media.py) compares two independent review files with the adjudicated review, all using the same five columns. It checks all IDs and reports disagreement counts before scoring. An adjudication cannot silently override two identical judgements. A human must verify reviewer independence, consent, withdrawal, provenance and the original timing annotations.

## M3 · Account sandbox

The [sandbox](../app/src/accountSandbox) uses a distinct app ID ending in `.connected.sandbox`, a separate output directory and a debug-only variant. It has no configured production endpoint. The normal APK and bundle checks reject the sandbox client, account screens, endpoints and Internet permission. No legacy account is restored. Local Auth, Functions and Firestore run as `demo-cybersentinel` on loopback. The app uses explicit emulator requests, no automatic analytics, and no stored password or sign-in token. Never use a real password. Authentication emulator logs contain testing links.

1. Open **System → Account**. Read the disclosure, then continue offline or use an @example.invalid test identity. Register and follow the local Auth verification link. Password reset also uses the local emulator. Sign-in alone leaves sync off.
2. Enable sync. Open a saved check in **Call logs** and review its sync fields. Save local edits before submitting a changed summary. The second amount opt-in defaults to off. Only the displayed schema fields can be approved. An audio gap is ineligible. The app keeps imported copies and local history separate from online deletion.
3. Use **List cloud summaries** on the second device. Choose an item and explicitly import a local copy. The app fetches it again on confirmation and declines a changed revision, a local collision or an expired entry. An imported copy keeps its original deadline.
4. Review pending operations under Account. Retries require an explicit action. A conflict needs a fresh view of the cloud version. Delete online separately from deletion in **Call logs**. Signing out or disabling sync cancels work, clears the journal and reports unconfirmed deletion. A request already received by the server may have taken effect.
5. Account deletion requires entering the same credentials again and explicitly confirming permanent deletion. Local reset cannot confirm remote erasure. Offline device copies remain until expiry or local removal.

[SummarySync](../app/src/connected/java/com/example/scamcallmonitor/accounts/SummarySync.kt) limits the journal to 128 changes and three attempts per approval. It records the attempt count before transmission. On restart the same verified owner must enable sync again. The journal restores pending work without dispatching it. Deletions supersede uploads and remove the content. A failed journal write cannot authorize a new upload. The [data map](M3_DATA_MAP.md) covers the retention and implementation limits.

### Repeat the account tests

Use the [Build 41 toolchain](M2_M3.md#m3--local-account-and-summary-tests) and two disposable AVDs. Run `scripts/test-accounts.sh` by itself for backend and Connected JVM integration. For device and browser runs, start the emulators separately and keep them running.

```sh
cd backend
npm ci
./node_modules/.bin/firebase emulators:start --project demo-cybersentinel --only auth,firestore,functions
```

In a second terminal at the project root with Gradle JDK 21, run the following commands. The [paired test](../scripts/test-account-devices.py) temporarily reverses ports 5001 and 9099. It refuses an existing mapping. It installs the sandbox and test APKs on both AVDs and removes its private fixture and port mappings afterward.

```sh
python3 scripts/test-account-devices.py emulator-5554 emulator-5556
node scripts/account-deletion/serve.mjs
```

The [local page](http://127.0.0.1:4176/) operates independently of Android. It signs in again, confirms deletion and distinguishes an interrupted request. To exercise it in a separate terminal with Chrome installed and Node 24 available, run the following commands from the project root.

```sh
npm install --prefix out/account-browser --no-audit --no-fund playwright-core@1.66.1
NODE_PATH="$PWD/out/account-browser/node_modules" node scripts/account-deletion/smoke-test.cjs
```

Stop the local servers and discard the AVDs after testing. The browser page is local and English only. No website was published.

## Release work still open

- M2 needs the disjoint, consented speech and OCR cohorts, two fluent reviewers, independent text and payment cases, the 32-person usability pilot and physical latency, memory, thermal and battery measurements. Retuning requires a new holdout.
- M3 needs the approved data map, fluent language review, staging configuration, production identity lifecycle and transport, operational access and cleanup monitoring, independently hosted deletion, physical two-device and D6 checks. AVDs provide no hardware acceptance result. No legacy rules or live deployment were changed. Public account UI stays disabled.

## Verification record

The [suite counts](evidence/build-42-test-counts.csv) distinguish full runs from repeat checks. Shared tests run once per variant. The default JVM suites passed 140 Standard, 157 Connected and 154 Lab tests. The Connected account round trip also passed separately against the local Firebase services. The backend passed three contract tests and three emulator integration tests. The Python evaluation harness passed 13 tests.

Both API 36 arm64 AVDs ran in airplane mode with Wi-Fi off. The isolated account sandbox used temporary loopback port mappings. The offline choice was exercised at 200% text scale in four languages. The account workflow ran through registration, verification, the reset request, sign-in, explicit sync approval including amount selection, deletion online, disablement, sign-out and account deletion. A second run created an amount-free cloud summary on one AVD, imported on the other, deleted the account and checked rejection of a new login while retaining the offline copy. In Chrome the local page handled an invalid password, an interrupted request and confirmed deletion. Browser local and session storage stayed empty.

The full Android suites passed 82 tests on bundled Standard, 86 on compact Connected and 87 on compact Lab. Standard repeated all 28 file outcomes with no imported packs and passed 17 additional repeat checks for speech and local history. One earlier Lab run failed to see the masked field because an unresponsive Android System UI dialog had taken focus. We dismissed the dialog on that AVD and made the test check the active window’s package before checking both the mask and the absence of raw digits. The full Lab rerun and the separate Standard and Connected accessibility checks passed with that assertion.

The [APK checksums](evidence/build-42-apks.sha256) identify the tested Android packages. The compact and self-contained Standard APKs had identical contents for all 481 shared entries. The two extra files were the signed language models. Rebuilding compact Standard after the bundled variant changed ZIP entry order. Use the supplied SHA-256 list to identify the tested packages.

The debug APKs, unsigned release APKs and release bundles passed package inspection. The compact Standard debug and release builds and bundled Standard debug build passed B02. Standard lint reported 17 dependency update notices and zero errors. Connected, Lab and sandbox debug lint reported no issues. The APKs are for local testing only.
