# M7 · Android 16 emulator checks

**27 December 2026 · Development evidence. Both packages remain on Hold.** See the [production review](M7_RELEASE_REVIEW.md) for the independent sign-offs and [physical checks](PRD_V5.md#6-physical-device-acceptance-plan) still required. All trials below used disposable API 36 arm64 Android Virtual Devices (AVDs), the default revision 2 image `BE2A.250530.026.D1`, 1080 × 2340 at 440 dpi, host graphics and Android Emulator 37.3.10. Snapshots and audio input were off. The instrumentation guest used 4 KB pages.

## Offline instrumentation

A clone of `862a24d` lacked all 21 shared instrumentation source files. The app was built in the clone, then the test packages were rebuilt with the unchanged local tests now tracked in `dd70f06`. All 2,348 release inputs in the test checkout matched that commit. The only Android source additions since the reviewed builds were those test files. No local changes to the speech engine, Phone or Pilot were included.

| Debug package | Shared tests | Variant tests | Default run |
| --- | ---: | ---: | ---: |
| Standard | 83 | 1 | [84/84](evidence/m7-emulator/standard-tests.json) |
| Connected | 83 | 5 | [88/88](evidence/m7-emulator/connected-tests.json) |
| Lab | 83 | 6 | [89/89](evidence/m7-emulator/lab-tests.json) |

All six installed APKs matched their [build digests](evidence/m7-emulator/debug-apks.sha256). A copy of each debug APK is in the ignored `out/m7/emulator/debug/` directory on the build host. The suites repeat common cases across variants. They include privacy, backup restrictions, encrypted history, manual Help, payment checks, file review, large text, simulated failures and PDF sharing controls. Lab uses simulated calls and remains outside the release scope. Some methods perform additional checks only when supplied with optional fixtures. The default totals alone cannot establish recognition accuracy or timing.

### Reproduce

Use the [M7 build environment](M7_RELEASE_REVIEW.md#reproduce-the-engineering-checks) with `adb`, `avdmanager` and `emulator` on PATH. Use a fresh development checkout and two **empty disposable** phone AVDs. Keep existing AVDs and user data separate. Install the default Android 36 arm64 system image in advance. Use free even ports on this host and run from the project root.

```sh
set -eu
umask 077
run=$(mktemp -d)
export ANDROID_AVD_HOME="$run/avds"
mkdir "$ANDROID_AVD_HOME"
for name in M7_36 M7_Release; do
  printf 'no\n' | avdmanager create avd --name "$name" --device pixel_5 \
    --package 'system-images;android-36;default;arm64-v8a'
done
emulator -avd M7_36 -port 5564 -cores 3 -memory 2560 -gpu host \
  -no-window -no-audio -no-boot-anim -no-snapshot > "$run/debug.log" 2>&1 &
emulator -avd M7_Release -port 5566 -cores 2 -memory 2048 -gpu host \
  -no-window -no-audio -no-boot-anim -no-snapshot > "$run/release.log" 2>&1 &
debug=emulator-5564
release=emulator-5566
for serial in "$debug" "$release"; do
  adb -s "$serial" wait-for-device
  name=M7_36
  if [ "$serial" = "$release" ]; then name=M7_Release; fi
  test "$(adb -s "$serial" emu avd name | tr -d '\r' | head -1)" = "$name"
  until [ "$(adb -s "$serial" shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 1; done
  adb -s "$serial" shell cmd connectivity airplane-mode enable
  adb -s "$serial" shell svc wifi disable
  adb -s "$serial" shell wm dismiss-keyguard
  adb -s "$serial" shell settings put system screen_off_timeout 1800000
done
./gradlew --offline --max-workers=3 \
  :app:assembleStandardDebug :app:assembleStandardDebugAndroidTest \
  :app:assembleConnectedDebug :app:assembleConnectedDebugAndroidTest \
  :app:assembleLabDebug :app:assembleLabDebugAndroidTest
apk=app/build/outputs/apk
for track in standard connected lab; do
  package=com.example.scamcallmonitor
  if [ "$track" != standard ]; then package="$package.$track"; fi
  adb -s "$debug" install "$apk/$track/debug/app-$track-debug.apk"
  adb -s "$debug" install -t "$apk/androidTest/$track/debug/app-$track-debug-androidTest.apk"
  sleep 5
  adb -s "$debug" shell am instrument -w -r \
    "$package.test/androidx.test.runner.AndroidJUnitRunner" > "$run/$track.log"
  python3 scripts/check-emulator-tests.py "$track" "$run/$track.log"
done
```

The [result checker](../scripts/check-emulator-tests.py) verifies the exact test methods, start and completion events, declared counts, runner summary and final status. It rejects missing sources, skips, duplicates, crashes and incomplete logs. Keep raw logs private. The parser expects the current Kotlin convention of one test class per file and `@Test fun` methods.

## Optional file readers

| Debug package | OCR | Tiny | Base |
| --- | ---: | ---: | ---: |
| Standard | [1/1](evidence/m7-emulator/standard-ocr.csv) | [11/11](evidence/m7-emulator/standard-tiny.csv) | [11/11](evidence/m7-emulator/standard-base.csv) |
| Connected | [1/1](evidence/m7-emulator/connected-ocr.csv) | [11/11](evidence/m7-emulator/connected-tiny.csv) | [11/11](evidence/m7-emulator/connected-base.csv) |
| Lab | [1/1](evidence/m7-emulator/lab-ocr.csv) | [11/11](evidence/m7-emulator/lab-tiny.csv) | [11/11](evidence/m7-emulator/lab-base.csv) |

Every OCR fixture returned Danger. For each Tiny and Base run the seven demand files returned Danger, the control returned No clear warning and all three incomplete advice clips returned Unable. An Unable result leaves the user without a complete reading. The tests check that the app withholds a verdict in that case. They cannot establish full transcription accuracy.

Standard's [24 Hindi and Marathi controls](evidence/m7-emulator/standard-indic.csv) used dedicated packs and three scenarios per language with four input variations. All eight demands returned Danger. All 16 ordinary and protective recordings returned No clear warning. Across the table, these controls and the two Lab scenarios below, the 95 outcomes reuse fixtures and include overlapping test coverage. No independent cohort or public speech set was used.

Supply the [pinned files](../THIRD_PARTY_NOTICES.md) on the host. Set `packs` to a directory with `eng.traineddata`, `ggml-tiny.bin`, `ggml-base.bin`, `indic_conformer_hi.onnx` and `indic_conformer_mr.onnx`. Each app uses a private test directory. Do not add these files to the compact package.

```sh
for track in standard connected lab; do
  ./scripts/test-ocr.sh "$debug" "$packs/eng.traineddata" "$track"
  ./scripts/test-speech.sh "$debug" "$packs/ggml-tiny.bin" "$track"
  ./scripts/test-speech.sh "$debug" "$packs/ggml-base.bin" "$track"
done
python3 scripts/test-indic-files.py "$debug" --packs "$packs"
```

On the disposable Lab installation, stage the verified Tiny pack for the optional recorded exercise. Refuse to replace an existing pack. The [Lab pair](evidence/m7-emulator/lab-pair.csv) displayed Danger in 515 ms for the demand and No clear warning in 498 ms for the protective advice. This measures a simulated tap through the displayed result.

```sh
lab=com.example.scamcallmonitor.lab
tiny=be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21
test "$(shasum -a 256 "$packs/ggml-tiny.bin" | awk '{print $1}')" = "$tiny"
adb -s "$debug" shell run-as "$lab" mkdir -p no_backup/speech
adb -s "$debug" shell run-as "$lab" test ! -e no_backup/speech/model
adb -s "$debug" shell -T "run-as $lab sh -c 'cat > no_backup/speech/model'" < "$packs/ggml-tiny.bin"
./scripts/test-lab-speech.sh "$debug"
```

## Release APK checks

The [release runner](../scripts/test-release-emulator.py) accepts clean, unsigned Hold previews and a dedicated, initially empty `M7_` API 36 emulator. Start in airplane mode, with Wi-Fi off, no existing CyberSentinel install, no calls and no screening role. Use the English default system UI and the Pixel 5 profile above. The runner signs a temporary copy with a disposable key, checks the certificate and payload, and verifies the installed APK hash. It reads visible controls from Android's accessibility tree. It removes its test app, releases the screening role and restores airplane mode. No production key or real outgoing call is involved.

Run against the **full private folders** on the build host. The compact records checked into Git do not include the APKs or source archives.

```sh
python3 scripts/test-emulator-checks.py
for track in connected standard; do
  python3 scripts/test-release-emulator.py "$release" "out/m7/integrity/$track" "$run/$track"
done
adb -s "$release" emu kill
adb -s "$debug" emu kill
```

The [Standard](evidence/m7-emulator/standard-release.json) and [Connected](evidence/m7-emulator/connected-release.json) records identify both the unsigned release inputs and the temporary APK hashes. The runner selected Hindi, Marathi, Hinglish and English in each app, cold-started the Help shortcut in airplane mode and verified the localized loss-recovery choice. No destination was contacted.

### Connected screening

The test used Android's role picker, verified that granting the role alone left screening off and saved two synthetic rules through the app UI. It enabled screening and confirmed rejection separately. The simulated modem was active only for the incoming trials. Wi-Fi remained off and the default dialler stayed unchanged.

- [50 synthetic incoming events](evidence/m7-emulator/screening.csv) produced 17 correct rejections, 17 explicit allows and 16 unlisted allows. All callbacks matched. The nearest-rank p95 was 7 ms and the maximum was 9 ms between Telecom binding and completion. The timing excludes work before binding.
- The runner revoked the screening role, reopened the app, then granted the role again. Both rules survived, screening stayed off, and [Telecom recorded Allow for all three fixtures](evidence/m7-emulator/disarmed.csv), including the previously blocked number.
- An initial test stopped before the batch because it checked the switch label's state. The checkable parent held the actual value. A separate three-event diagnostic confirmed the app's decisions. The runner now reads the parent and has a regression test. Only the full rerun contributes to the 50-event results.

These results cannot establish carrier coverage, withheld or contact handling, physical-device speed, independent recognition accuracy or witnessed rollback. No emulator row was added to a physical matrix and no approval was issued.
