# Build 56 production handoff

**28 December 2026 · Hold for both direct APKs.** The first action for release engineering is to confirm the two application IDs and the upgrade path, approve the unsigned hashes below and obtain the production signatures. Each package can proceed independently. Standard does not depend on the Connected screening trials.

| Candidate | Release JVM | Lint | Physical production rows | Evidence hashes supplied | Approved language and RAM combinations |
| --- | ---: | ---: | ---: | ---: | ---: |
| [Standard 1.31.0](evidence/build-56/standard/review.json) | 169 passed | 0 | 0 | 0 of 18 | 0 of 12 |
| [Connected 1.31.0-connected](evidence/build-56/connected/review.json) | 187 passed | 0 | 0 | 0 of 21 | 0 of 12 |

The [device record](BUILD56.md#physical-upgrade-results) covers 98 Standard and 103 Connected release checks on one Nothing A001 with a development certificate. It includes synthetic data and a USB connection. Both decisions lack a signed production APK, a rollback owner and all four signatures. No rollout has started.

## Sign the correct inputs

Use the private packets in `out/build56/final/reviews/{standard,connected}`. The `artifacts` directory contains development-signed copies. The checkout's incremental builds and earlier review directories are separate. The following digests identify the **unsigned** files only.

| Application ID | Unsigned APK SHA-256 | Engineering record |
| --- | --- | --- |
| `com.example.scamcallmonitor` | `2e986fbad917c17f90762cdbc84fb855a8903059b8c1b41c488bb69dffaa903c` | [Standard](evidence/build-56/standard/build.json) |
| `com.example.scamcallmonitor.connected` | `9250f2379ceeaed66f49339f1cb19298458e51c7b8ac5dae0c4078cc9943abcd` | [Connected](evidence/build-56/connected/build.json) |

1. Confirm ownership and distribution of the existing IDs, signing continuity, production key custody and recovery. Treat the local development installations as separate test installations. A successful upgrade with the development key does not establish compatibility with another signing identity. An ID or payload change needs a new build and review. See [Android app signing](https://developer.android.com/studio/publish/app-signing) and [developer verification](https://developer.android.com/developer-verification).
2. Release engineering and operations supply the [independent trust directory](M7_RELEASE_REVIEW.md#independent-signatures) with `apk-cert.sha256`, `allowed_signers` and the current `stopped-apks.json`. Keep signing secrets out of the project and review. No independently managed trust set was provided in this workspace.
3. Use the approved signing service on the exact unsigned APK. Run the following separately for each package with an approved unsigned digest, signed APK, trust directory and new private output path. The output starts on Hold. Use its **signed APK SHA-256** in every physical row, qualification result and report.

```sh
python3 -B scripts/release-delivery.py bind "out/build56/final/reviews/$track" "$new_packet" \
  --trust "$trust" --unsigned-sha256 "$approved_unsigned_sha256" --signed-apk "$signed_apk"
```

## Work remaining on each signed APK

| Owner | Evidence to complete | Acceptance work |
| --- | --- | --- |
| Engineering and licensing | `M0`, `signing`, `licences` | Attach the exact source, build, dependency and model records. Verify production signing, upgrade support, all notices, source availability and ongoing pack authorization. |
| Device QA | `devices.csv`, `D1`, `D6` | Run stock install and upgrade with developer options off, no Shizuku and optional roles denied. Cover three or more vendors, Indian dual SIM, APIs 31, 33, 34, 35, 36 and current stable. Include English, Hindi, Marathi and Hinglish on each of 4 GB, 6–8 GB and above 8 GB. Test airplane mode, low storage, damaged packs, logs, traffic, backup, vendor transfer, recents, PDF expiry and local erasure. |
| Independent evaluators | `M2-core`, `M2-media`, `M2-speed` | Score 400 unseen texts, at least 120 payment cases with no external actions, and 36 unedited file rows of 100 cases each. Check speech meaning, unseen speakers and latency. Measure Help, text, memory, battery and thermal behavior per tier. See the [exact thresholds and collector](M7_RELEASE_REVIEW.md#enter-the-qualification-results). |
| Usability and language reviewers | `M2-usability`, `accessibility`, `two-speaker-review`, `help-destinations` | Run the [32-person paired study](CORE_EVALUATION.md#scoring-the-paired-pilot), TalkBack and 200% font trials, two fluent reviews per language and Help checks on Indian devices. Use the [manual exercises](BUILD54.md) and the destination notes below. |
| Privacy, legal and channel owner | `privacy-legal`, `channel`, `closed-testing` | Review permissions, observed network behavior, data lifecycle, consent and disclosure copy. Approve the direct distribution channel and document the controlled closed trial, limitations and defect disposition. |
| Operations and independent witness | `rollback.md`, `rollback.json` | Assign an owner. Rehearse halting distribution and installing an upgrade-compatible fix with basic calling and Help available. Also disable Connected screening. Record the date, results and distinct witness. |
| QA and release owner | `qualification.json`, `review.json`, four signatures | Review original reports and aggregates, bind the hashes, resolve defects and stops, and decide all 12 cells. Engineering, independent QA, privacy/legal and release owner each sign the same decision with distinct approved keys. |

**Connected alone** also needs `M1`, `D2` and `screening-policy`. Record carrier, attempts, callbacks and eligible decisions separately. Run at least 50 eligible incoming trials per configuration across allow, block, unmatched, conflict, cold start and lookup failure. Require zero wrong rejections, zero missed deadlines and p95 below 500 ms. Check withheld numbers, contacts, loss of role and missing callbacks. Document delivery limits and review the opt-in and rejection policy. The [platform deadline](https://developer.android.com/reference/android/telecom/CallScreeningService) is five seconds from binding. The project imposes the tighter p95 target. Use controlled numbers only. Simulate emergency events and never call a public helpline.

Plan for [Android 17, API 37](https://android-developers.googleblog.com/2026/06/Android-17.html) and reconfirm current stable at trial time. The validator relies on QA's current-stable flag. The API 36 test phone cannot establish that coverage. Accounts, default dialler, live call audio and automatic ending are outside [both scopes](PRD_V5.md#8-production-approval-and-rollback).

Before collecting signatures run the [M7 preflight](M7_RELEASE_REVIEW.md#independent-signatures). Only a verified signed Go for the exact package and stage can permit delivery. Start at 1%. [Monitor and obtain new approvals](M7_RELEASE_REVIEW.md#monitor-expand-or-stop) before expanding to 5%, 25% and 100%.

## Engineering checks available to reviewers

**Reproducibility.** Both packets refer to `3961d111ec85187b2ac055795855ac41245cc551`. The integrity check read 2,732 tracked files. The 2,420 release inputs matched the working copies by path, content and executable mode, including files absent from the development branch. A fresh source copy with the build cache disabled reproduced all four unsigned APK and AAB hashes. Both inventories matched the 16 assets and eight native libraries, with ELF LOAD alignment of at least 16 KB. All 356 release JVM executions passed without skips. Lint found zero issues. Both disposable signing trials verified the unchanged payload and rejected a mismatched pin and the test identity for production. The final reviews and their worksheets are unchanged.

**Dependencies.** The [runtime inventory](evidence/build-56/runtime-artifacts.csv) lists 90 distinct resolved JARs and AARs shared by the two release variants. The [Gradle check](../scripts/check-release-dependencies.gradle) compares module, filename and SHA-256 on both classpaths. The licence column reflects Maven declarations, including inherited declarations, with the [tagged Tesseract4Android licence](https://github.com/adaptech-cz/Tesseract4Android/blob/4.9.0/LICENSE) filling the missing metadata for that AAR. The inventory covers pre-shrinking dependencies. Review the native subcomponents, project code, models and data separately using the [notices](../THIRD_PARTY_NOTICES.md), [training notes](../ml/README.md) and matching source archive. In particular, the locally signed reader allowlists use a discarded preview key. Establish provenance and a maintained process for future releases. Changing pins or manifests requires a new candidate.

**Privacy review inputs.** Both manifests exclude internet access. The [backup rules](../app/src/main/res/xml/data_extraction_rules.xml) exclude cloud and device transfer. [Selected summary fields](../app/src/main/java/com/example/scamcallmonitor/history/CheckSummary.kt) include labels and optional confirmed amounts, with a 30-day lifetime from first save. [History](../app/src/main/java/com/example/scamcallmonitor/history/LocalHistory.kt) filters expired rows on update. [PDF read access](../app/src/main/java/com/example/scamcallmonitor/media/ReportProvider.kt) lasts up to five minutes. A recipient can retain a copy. Connected additionally stores [number rules](../app/src/connected/java/com/example/scamcallmonitor/screening/ScreeningStore.kt) locally. Cross-check these behaviors against physical traces and the actual disclosure. Retest the [previous intermittent Android 16 Home crash](BUILD56.md#home-stability) across vendors.

**Help review inputs.** Both APKs contain all four [fixed destinations](../app/src/main/java/com/example/scamcallmonitor/ui/help/HelpDestination.kt). All three HTTPS URLs returned HTTP 200 from the build host. The Indian government identifies [1930 and the cybercrime portal](https://www.pib.gov.in/PressReleasePage.aspx?PRID=2355644&lang=2&reg=48). [Sanchar Saathi](https://www.sancharsaathi.gov.in/) supplies the trusted directory and Chakshu, and [SEBI Check](https://investor.sebi.gov.in/qr-verification.html) provides QR verification. On the signed apps, inspect the prefilled dialler without calling, the website handoffs without submitting data, failure handling with no browser or dialler and offline guidance in each language.

## Verify the archived drafts locally

Use the [M7 toolchain](M7_RELEASE_REVIEW.md#reproduce-the-engineering-checks). The private bundles require base commit `83b2e5e32a6274c0c344d8df22000d51f919bc27`. The local review refs keep historical objects available without switching branches or staging edits. Build 55 is needed only for the upgrade exercise.

```sh
set -eu
for item in 55 56; do
    bundle=./out/build55/build55.bundle
    expected=4cdb37bacbc8539de42e54210c0cba3b3d67e794
    if [ "$item" = 56 ]; then
        bundle=./out/build56/final/build56.bundle
        expected=3961d111ec85187b2ac055795855ac41245cc551
    fi
    git bundle verify "$bundle"
    test "$(git bundle list-heads "$bundle" HEAD)" = "$expected HEAD"
    git -c fetch.fsckObjects=true fetch --no-tags --no-write-fetch-head "$bundle" "HEAD:refs/cybersentinel/reviews/build-$item"
    python3 -B scripts/release-source.py --revision "$expected"
done
./gradlew --offline --no-configuration-cache --max-workers=2 \
  -I scripts/check-release-dependencies.gradle :app:checkReleaseDependencies
for track in standard connected; do
    packet="out/build56/final/reviews/$track"
    cmp "$packet/build.json" "docs/evidence/build-56/$track/build.json"
    cmp "$packet/review.json" "docs/evidence/build-56/$track/review.json"
    python3 -B scripts/test-release-apk.py "$packet"
    result=0
    python3 -B scripts/check-release.py "$packet" || result=$?
    test "$result" = 1
done
```

For these drafts exit 1 means rollout is withheld. Exit 2 indicates a verification error. Keep full packets, keys, recordings, personal information and study records out of source control.

## Disposable Android 16 upgrade rehearsal

The [upgrade runner](../scripts/test-release-apk.py) now checks the older APK against its full archived Build 55 record, verifies the test certificate, compares every signed entry with the pinned unsigned APK and checks the models and alignment. The Build 56 package audit still applies to the new APK. Previously that audit rejected the predecessor before installation. The change is confined to the test harness.

The [Standard rerun](evidence/build-56/standard/upgrade-emulator.json) retained Marathi after the 55 to 56 upgrade. All four localized Help shortcuts opened offline at 1080 × 2340 and 440 dpi. These were functional checks on a disposable API 36 arm64 emulator. They supply no physical speed or production signing evidence.

The [Connected rerun](evidence/build-56/connected/upgrade-emulator.json) used the same image at 792 × 1716 and 320 dpi with window, transition and animator scales set to zero. Marathi survived the upgrade and all four Help choices opened offline. All [50 simulated decisions](evidence/build-56/connected/screening.csv) matched, with 17 rejections and 33 allows. Time from binding to completion was 52 ms at p95 and 123 ms maximum. All three fixtures received Allow after [role withdrawal and regrant](evidence/build-56/connected/disarmed.csv), and all three were allowed again after [disabling screening](evidence/build-56/connected/disabled.csv). Offline Help reopened. These are synthetic Telecom callbacks on one emulator. D2 still requires real carrier coverage.

During earlier attempts Android System UI obscured Connected and the host stopped the emulator during a Standard install. Another Connected run preserved Marathi but failed its subsequent Home cold start. Android logged 14,153 ms to launch Home on that run. Keep the timeout in the test history and repeat cold launches on production hardware. Only complete runs count.

Use a fresh, empty [M7 test emulator](M7_EMULATOR_CHECKS.md#reproduce) in airplane mode with Wi-Fi off. Use the development checkout with both review revisions available. The test uses only local emulator events and disposable signatures.

```sh
test_run=$(mktemp -d "$PWD/out/m7-56.XXXXXX")
for track in standard connected; do
    python3 -B scripts/test-release-emulator.py "$serial" \
      "out/build56/final/reviews/$track" "$test_run/$track" \
      --previous "out/build55/reviews/$track"
done
```
