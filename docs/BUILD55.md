# CyberSentinel Build 55

These historical results predate [Build 56](BUILD56.md). Use its [device instructions](BUILD56.md#repeat-the-device-checks) with the current runners.

Android 12+ arm64. Standard and Connected are the two direct APK candidates for release review. They use version code 55 and version names `1.30.0` and `1.30.0-connected`. Both exclude accounts, call audio, automatic ending and Internet access. The Standard, Connected, Lab, Guard and private device Pilot debug previews retain separate package identities and local development signatures. Standalone Phone and the two offline call exercises keep their earlier versions.

## Speech processing

Build 54 missed the two-second live processing budget on all three long recordings. Five short files also took at least 80% of their playback duration. Its native build disabled the vendored ggml matrix kernel and built the entire CPU backend for baseline arm64.

The [Android build](../app/src/main/cpp/media/CMakeLists.txt) now compiles the vendored llamafile matrix kernel in its own translation unit with half-precision arithmetic enabled. The [dispatcher](../app/src/main/cpp/media/speech_cpu.cpp) checks for **both** scalar and vector FP16 support before calling it. Other phones and unsupported matrix shapes use the previous portable ggml computation. The model signatures, microphone permissions, number masking, sample count, window size, three-worker cap, timeout and automatic ending rules are unchanged. The optimized kernel can round differently. Test the target CPU and language before relying on a reading.

The [device benchmark](../app/src/androidTestGuard/java/com/example/scamcallmonitor/LiveSpeechTest.kt) now checks that all three long readings match separately loaded file reads, including timing spans, completeness and masked text. The file comparisons happen outside the timed live reads. A separate real-time test feeds synthetic 100 ms blocks into the actual analysis queue and checks the outcome for a demand and protective advice. It measures the time from the endpoint block to queue drain, excluding the preceding silence and any network delivery. It has no call-control handle.

## Measured results

The [USB worksheet](evidence/build-55-device-checks.csv) covers one Nothing A001 running Android 16, firmware 2610281604. All five development previews preserved the encrypted test record and its expiry across an in-place upgrade from Build 54. The final suites passed 330 test executions, including focused suites for Guard and device Pilot. Standard and Connected each passed another 14 checks on the non-debuggable release code with a temporary development signature.

| Synthetic input | Build 54 | Build 55 first run | Build 55 repeat |
|---|---:|---:|---:|
| Guard short reads, p95 | 1,304 ms | 459 ms | 483 ms |
| Guard 8 s | 2,961 ms | 993 ms | 958 ms |
| Guard 12 s | 3,180 ms | 1,135 ms | 1,198 ms |
| Guard 20 s | 3,436 ms | 1,485 ms | 1,481 ms |
| Standard files below 80% of playback time | 6/11 | 11/11 | 11/11 |

Guard drained the queue in 491–508 ms after the endpoint, warning on both demand trials and staying quiet on both controls. All eleven file decisions matched Build 54. The three incomplete protective readings remain **Unable to assess**. The benchmarks used synthetic audio and did not measure carrier calls or microphone capture.

The initial Connected suite crashed in Android's `libhwui.so` on RenderThread during the Home details test. The same APK passed five isolated repetitions and a full rerun. The cause remains open. The worksheet retains the crash alongside the repeat results.

The [Standard build](evidence/build-55/standard/build.json) and [Connected build](evidence/build-55/connected/build.json) each reproduced the APK and AAB byte for byte in two clean builds. The [Standard decision](evidence/build-55/standard/review.json) and [Connected decision](evidence/build-55/connected/review.json) remain **Hold**. Independent qualification across handsets, accessibility review, production signing, witnessed rollback and four reviewer signatures remain outstanding.

### Isolated size experiment

R8 reduced a separate copy of the 93.65 MiB Standard APK to 51.48 MiB. The first trial passed package inspection and ten cold Help launches. Its separately compiled test runner could not start because Kotlin and AndroidX tracing interfaces were missing. Keeping the app and relevant runtime interfaces produced a 55.44 MiB APK that passed eleven storage, acoustic, OCR and speech checks on the same phone. All eleven audio files retained their decisions and met the timing target.

Both experiments used temporary development signatures. The reviewed candidates still use the original build settings. Adopting the smaller APK would require a new source freeze, full upgrades and regression tests against that configuration.

## Reproducing the development tests

Start with the [Build 51 tools](BUILD51.md#reproduce-the-local-checks), Python 3.11 or later and a C++17 compiler. The build host needs the Android artifacts cached. Use an initialized private lab for the device Pilot. The [CI workflow](../.github/workflows/android-checks.yml) resolves dependencies and runs host checks without production keys. A manual workflow run also exercises clean builds and temporary signatures.

```sh
ML_PYTHON=/path/to/training-venv/bin/python ./scripts/test-build55.sh
```

Use one unlocked dedicated USB phone. Keep optional roles, runtime grants, network settings and personal data out of the trial. The [device runner](../scripts/test-build54-device.py) checks the exact predecessor digest and signer before in-place replacement. It refuses unrelated installations and occupied test slots. With empty slots the same command installs the predecessor first. Omit the install option when both current development APKs are already installed. The runner leaves the test package available for additional checks.

```sh
run=$(mktemp -d "${TMPDIR:-/tmp}/build55.XXXXXX")
for track in standard connected lab guard pilot-device; do
    python3 -B scripts/test-build54-device.py --usb "$track" "$run/$track.json" \
        --upgrade-from out/build54/artifacts
done
for repeat in 1 2; do
    python3 -B scripts/test-build55-speech.py --usb --tiny "$TINY" guard "$run/guard-$repeat.json"
    python3 -B scripts/test-build55-speech.py --usb --tiny "$TINY" --ocr "$ENGLISH_OCR" \
        standard "$run/standard-$repeat.json"
done
```

These commands use the [pinned Tiny and English OCR packs](../THIRD_PARTY_NOTICES.md). The Guard runner requires an empty speech slot. It verifies and temporarily stages a test model without replacing a user pack. Standard uses cache fixtures. Both remove their temporary files. A deadline miss or a file taking at least 80% of its duration returns a failure. A partial reading of protective advice must remain **Unable to assess**. Throughput and recognition quality are separate results.

## Candidate qualification and signing

Follow the [M7 review process](M7_RELEASE_REVIEW.md) for each direct APK independently. Run from the exact frozen checkout, with the NDK LLVM tools and Android Build Tools on PATH. The two fresh no-cache builds must reproduce the APK and bundle. A new packet begins on Hold. Keep the complete packet in private storage.

```sh
review=$(mktemp -d "$PWD/out/review55.XXXXXX")
for track in standard connected; do
    python3 -B scripts/prepare-release.py --require-clean "$track" "$review/$track"
    python3 -B scripts/test-release-apk.py "$review/$track"
done
```

The signing rehearsal uses a disposable certificate. The production verifier rejects this certificate and Android debug certificates. To exercise the identical release ZIP entries on a dedicated phone that already has the matching preview and instrumentation, use the following additional development trial. It applies the existing Android debug key to a temporary copy, checks the payload, replaces the preview in place, tests the release code and reinstalls the original preview. Its measurements do not qualify a production signing identity.

```sh
for track in standard connected; do
    python3 -B scripts/test-build55-release.py --usb --tiny "$TINY" --ocr "$ENGLISH_OCR" \
        "$review/$track" "$run/release-$track.json"
done
```

For production, the operator supplies an independent [trust directory](M7_RELEASE_REVIEW.md#independent-signatures), the approved unsigned digest and a signed APK from the approved signer. The [delivery tool](../scripts/release-delivery.py) checks the certificate pin, unmodified ZIP contents, model inventory, application ID, manifest, alignment and operational stop list. It creates a separate Hold packet with templates bound to the signed digest. It never transfers signatures or evidence from the unsigned draft.

```sh
python3 -B scripts/release-delivery.py bind "$review/standard" "$review/standard-signed" \
    --trust "$TRUST" --unsigned-sha256 "$APPROVED_SHA256" --signed-apk "$APPROVED_APK"
```

An approved local signing workflow can substitute `--keystore "$KEYSTORE" --alias "$ALIAS"` for `--signed-apk`. Supply `CS_STORE_PASSWORD` and, when different, `CS_KEY_PASSWORD` through the private signing environment. Never put passwords in scripts, packets or command arguments. Signing by itself cannot authorize distribution.

## Controlled delivery

Complete the [independent measurements, rollback rehearsal and four signatures](M7_RELEASE_REVIEW.md#enter-the-qualification-results) for the exact signed build. The channel operator assigns one stable random 128-bit token per installation. The token must be independent of the user, device and phone number. Keep it in the private distribution system. A new token on each retry would defeat cohort control.

```sh
python3 -B scripts/release-delivery.py stage "$APPROVED_PACKET" "$NEW_LOCAL_OUTPUT" \
    --trust "$TRUST" --percent 1 < "$INSTALLATION_TOKEN_FILE"
```

The input is one line of 32 lowercase hexadecimal characters. A hash of the package, signed APK digest and token assigns a stable bucket from 0 through 99. A 1% approval permits bucket 0. The 5%, 25% and 100% stages progressively include the earlier buckets. These percentages are expected shares of a randomly assigned population. Exact small-cohort counts will vary.

The tool verifies the requested approval, its history, the current monitoring record if present and the operations stop list. It checks again after copying. Success produces a local APK and receipt without the token. It performs no network delivery. Recheck immediately before any external distribution. Record each stage's observations and use the [stage progression process](M7_RELEASE_REVIEW.md) before expanding. A stop prevents further staging. Withdrawing existing copies still requires channel action and an upgrade-compatible fix.
