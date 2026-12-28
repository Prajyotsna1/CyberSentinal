# CyberSentinel Build 56

**[Production handoff](BUILD56_RELEASE.md)** · Both direct APKs remain on Hold. The handoff identifies the reviewed hashes, signing inputs and outstanding work by owner.

Standard `1.31.0` and Connected `1.31.0-connected` use version code 56. The [Android build](../app/build.gradle.kts) enables R8 code shrinking and resource shrinking for these two release variants. All debug variants and the Lab and Guard releases retain their previous settings. The standalone Phone and offline call exercises retain their previous version codes.

## Physical upgrade results

One Nothing A001 running Android 16, firmware 2610281604, connected by USB. The table compares non-debuggable release builds using the same Android development certificate on both sides of the in-place upgrade. The [device worksheet](evidence/build-56-device-checks.csv) records the signed APK digests.

| Package | Build 55 | Build 56 | Reduction | Offline suite | Cold Help p95 |
|---|---:|---:|---:|---:|---:|
| [Standard](evidence/build-56/standard/usb.json) | 93.66 MiB | 59.03 MiB | 37.0% | 98 passed | 733 ms |
| [Connected](evidence/build-56/connected/usb.json) | 93.78 MiB | 59.14 MiB | 36.9% | 103 passed | 735 ms |

Both upgrades preserved the encrypted synthetic summary, reviewed labels, payment amount and original expiry. Deleting the summary persisted across reopening. Each package passed ten cold launches, the offline suite, the pinned English OCR check and eleven Tiny audio checks. The three privacy canaries were absent from the available app UID logs and the same private files scanned after replacing each release with its debug preview.

The [shrinker rules](../app/proguard-rules.pro) retain the native entry points and library APIs used from the separate instrumentation APK. The [test rule](../app/src/androidTest/java/com/example/scamcallmonitor/CheckerRule.kt) hosts isolated release screens in the existing main activity. The earlier 55.44 MiB Standard experiment ran a smaller test selection. This build keeps more Compose APIs to support the complete suite.

## Home stability

The [Build 55 Connected crash](BUILD55.md#measured-results) was a native signal in Android's HWUI animation staging. The trace identified no specific button. The original APK passed six additional full Home class runs before the change. A deterministic cause could not be isolated.

On API 36, [checker actions](../app/src/main/java/com/example/scamcallmonitor/ui/ScamCheckCard.kt) that remove or replace themselves now use static Compose press and focus colors in place of a platform ripple. This includes confirmation, observed cues, add, undo and reset. Other OS versions retain Material ripple feedback. Hardware acceleration remains enabled. The [regression](../app/src/androidTest/java/com/example/scamcallmonitor/HomeCheckTest.kt) repeats entry, confirmation, expansion, undo and reset five times in one window and also runs the original case. It checks that the two sources stay ordered and that private digits never reappear.

The release and debug suites passed on both packages. After reinstalling the smaller APKs, [Connected](evidence/build-56/connected/stress.json) repeated its full 103 checks, then completed 18 more details cycles. [Standard](evidence/build-56/standard/stress.json) completed six additional cycles. The recorded Connected runs cover 36 details cycles across debug and release, including 30 on the smaller APK. No RenderThread crash occurred during these checks. This is a device-tested mitigation. A single phone cannot rule out recurrence on other builds of Android.

### Reruns

Only completed runs count toward the results. Every affected suite was repeated in full.

- A Connected debug test failed while selecting Private chat in a second dialog. The [check-in test](../app/src/androidTest/java/com/example/scamcallmonitor/CheckInTest.kt) now distinguishes the button from the matching heading, waits for layout and verifies the default note. Five isolated reruns passed.
- The notification shade obscured a Standard release accessibility test. The active-window assertion rejected System UI before inspecting its tree. The full release upgrade was repeated from the exact Build 55 preview with the same assertion in place.
- A Standard debug run lost its host connection. AndroidJUnitRunner reported a DeadObjectException while disconnecting UiAutomation at teardown.
- During an extra Connected release run the phone timed out and locked. Fourteen tests failed while the app UI was unavailable. The phone logged missing Compose hierarchies. After unlock, Android reported 103 passes but the host disconnected before saving the complete result. A fresh run on the same installed APK and tester supplied the per-class report.

A separate [Android 16 emulator](evidence/build-56/connected/emulator.json) repeated the Connected 55 to 56 upgrade and all 103 checks. It also passed 26 targeted tests covering review, screenshot, screening, check-in and Home, then 12 additional Home tests. These results are separate from the physical phone counts.

## Short speech

The [file fallback](../app/src/main/java/com/example/scamcallmonitor/media/SpeechPack.kt) previously returned a partial reading whenever Whisper produced unreadable Hindi, Marathi or mixed speech and the word spotter found a match. Short files now use the existing independent acoustic verifier. A complete reading requires word order, confidence, shifted timing and sound coverage to pass. Missing words, unverified sound and long gaps retain the previous uncertainty handling. The classifier never chooses a transcript.

| Synthetic advice | Standard | Connected |
|---|---:|---:|
| Hindi | 1,204 ms | 1,241 ms |
| Marathi | 1,028 ms | 971 ms |
| Hinglish | 1,447 ms | 1,339 ms |

All three Tiny drafts matched the [expected original words](../app/src/androidTest/java/com/example/scamcallmonitor/media/AudioFileTest.kt) including the words that tell the listener to keep the password or PIN private. No interval was missing. All three produced **No clear warning**. The English control also produced no warning. All seven demands still produced **Danger**. Every file finished in less than 80% of its duration. Incomplete protective readings still return **Unable to assess**.

Guard's cached Tiny reader processed 20 short inputs at 425 ms p95. The 8, 12 and 20 second synthetic readings took 852, 1,010 and 1,267 ms. Both queue decisions matched expectations and drained within 495 ms. Live rules, consent and call control are unchanged.

## Debug regression checks

The five development packages passed 333 checks in total. Standard passed 98, Connected 103 and Lab 104. Guard passed 12 focused checks and the private Pilot passed 16. The two consumer packages also passed the 201 release checks shown above. The final phone installation uses the smaller, development-signed release builds for Standard and Connected. The test runners and temporary packs were removed.

## Release record

All 1,881 JVM executions across ten variants passed without skips. Standard, Connected and Guard release lint found zero issues. Each release APK and AAB reproduced byte for byte in clean builds. The check-in test update changed only the tester and the source archive. Both release APKs and bundles stayed byte-identical. The first Connected upgrade run used the earlier tester. Both the debug rerun and the second full release run used the final tester. The reported suite totals count each case once per variant.

The first incremental Gradle build differed from the frozen artifacts in its Git metadata, DEX output and startup profile. Those files were excluded from device testing and delivery. Running Gradle again with `--no-build-cache --rerun-tasks` produced identical DEX code, resources, native libraries and startup profiles for both APKs and bundles. The only differing entry was `version-control-info.textproto`, which records Git metadata when Gradle runs in a checkout. The [release preparation script](../scripts/prepare-release.py) builds from a fresh source copy. A repeat with the updated workspace matched the reviewed input list, unsigned APK and AAB for each package byte for byte.

An additional Standard host run missed the 10 ms classifier p95 threshold while two release builds were in progress. The complete suite passed again with the builds run one at a time and the same threshold. The direct checkout reported 8.712 ms p95 for Standard and 1.954 ms for Connected.

[Standard](evidence/build-56/standard/build.json) and [Connected](evidence/build-56/connected/build.json) have separate unsigned review packets. Both decisions remain **Hold**. These development signatures and synthetic phone checks supply no production approval. No external distribution was performed.

The frozen review inputs are recorded at `3961d111ec85187b2ac055795855ac41245cc551` in the local `out/build56/final/build56.bundle`. The [Standard decision](evidence/build-56/standard/review.json) and [Connected decision](evidence/build-56/connected/review.json) refer to the exact unsigned payloads.

## Repeat the device checks

Use the Android 12+ arm64 setup in the [testing guide](../SETUP_AND_TESTING_GUIDE.md), a dedicated unlocked USB phone, the original local Android development key and the [pinned Tiny and English OCR packs](../THIRD_PARTY_NOTICES.md). The regular host matrix runs with `ML_PYTHON=/path/to/training-venv/bin/python ./scripts/test-build55.sh`. The private Pilot uses an initialized lab host. Build the debug APKs and their instrumentation first.

To exercise the release upgrade, start with the exact Build 55 debug preview and an empty test slot for each package. Keep the prior local `artifacts` and `reviews` directories together. Run the following from the development tree with the Android SDK, Build Tools and NDK LLVM tools on PATH. Set `FROZEN` to an absolute path to a clean checkout of the release inputs. The local verification used `out/build56/final/candidate`. The test runners remain in the development tree.

```sh
set -eu
./gradlew --offline :app:assembleStandardDebug :app:assembleStandardDebugAndroidTest \
    :app:assembleConnectedDebug :app:assembleConnectedDebugAndroidTest
mkdir -p out
run=$(mktemp -d "$PWD/out/usb56.XXXXXX")
for track in connected standard; do
    (cd "$FROZEN" && python3 -B scripts/prepare-release.py --require-clean "$track" "$run/$track")
    GIT_DIR="$FROZEN/.git" python3 -B scripts/test-release-apk.py "$run/$track"
    GIT_DIR="$FROZEN/.git" python3 -B scripts/test-build55-release.py --usb --upgrade-from out/build55 \
        --tiny "$TINY" --ocr "$ENGLISH_OCR" --save-apk "$run/$track.apk" \
        "$run/$track" "$run/$track-release.json"
    python3 -B scripts/test-build54-device.py --usb "$track" "$run/$track-debug.json"
done
```

The [release runner](../scripts/test-build55-release.py) checks both Build 55 digests against the archived device worksheet. It installs the matching test APK, stages test fixtures in cache, signs temporary copies with the development key and installs the original unshrunk release. The same tester seeds an encrypted record and reads it after in-place replacement with the smaller Build 56 build. It checks the labels, amount and original expiry, deletes the record, then checks again after reopening. The suite uses the existing main activity for isolated Compose content on release builds. No test host activity is added to the release manifest.

After the release tests, the runner installs the same-version debug preview for fixture removal and a private storage scan. Omit `--upgrade-from` to repeat a release regression when the matching Build 56 debug and test APKs are installed. This mode supplies no version upgrade evidence. The optional `--save-apk` output is a development-signed copy for local testing. Keep it separate from any production packet.

Use the [device runner](../scripts/test-build54-device.py) with `--upgrade-from out/build55/artifacts` for the Lab, Guard and private Pilot previews. The suite for Guard and Pilot deliberately avoids public network sessions, real calls and role changes. Repeat the [file and live benchmarks](../scripts/test-build55-speech.py) after installing the matching Standard and Guard debug and instrumentation packages.

```sh
python3 -B scripts/test-build55-speech.py --usb --tiny "$TINY" --ocr "$ENGLISH_OCR" standard "$run/files.json"
python3 -B scripts/test-build55-speech.py --usb --tiny "$TINY" guard "$run/live.json"
```

The physical checks use synthetic fixtures. They do not qualify speech in the field, real screening callbacks, carrier routing, production signing or distribution. The [M7 release review](M7_RELEASE_REVIEW.md) still governs independent qualification and approval.
