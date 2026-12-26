# M4 GSM call waiting on Android 15 and 16

26 December 2026 · Phone build 47 · [Run results](evidence/m4-gsm.csv) · [Modem and Android comparison](evidence/m4-gsm-comparison.csv)

**Follow-up.** The [Android 15 and 16 retest](ANDROID_15_16_RETEST.md) covers the integrated speech fix, paired calls and offline Pilot. The original APKs and experiments below are historical results.

Use the [Phone emulator launcher](../scripts/phone_emulator.py) for Android 16 GSM tests. It corrects command handling on the local connection between the affected Android 16 radio service and its own simulated modem. It starts Android 15 directly. The installed SDK, Android images and Phone application are unchanged. Starting the Android 16 image without the launcher still exposes the [original intermittent failure](M4_SWAP_RECHECK.md).

## Verification

The original line survived **26/26 Android 16 swaps** with the launcher and **27/27 Android 15 swaps** using the direct modem connection. Across those batches, 23/26 Android 16 and 27/27 Android 15 exercises passed end to end. The three earlier failures after successful swaps are described below. The six uncorrected Android 16 diagnostic runs are separate.

The final batch used host graphics. Each OS ran two stress exercises and three standard exercises per profile. All four profiles used the same Phone app and final instrumentation APK. The six UI and privacy cases ran once per profile.

| Final batch | Full exercises | Radio switches | Rapid hold/resume cycles | Remote end and replacement | UI and privacy |
| --- | ---: | ---: | ---: | ---: | ---: |
| Android 15, direct modem | 10/10 | 194 | 80 | 4/4 | 12/12 |
| Android 16, launcher | 10/10 | 194 | 80 | 4/4 | 12/12 |

Each exercise uses an incoming GSM line and a waiting line supplied by the test APK. A successful swap requires both original Android Telecom objects to survive the swap, stale controls and service reconciliation. The radio must show incoming → active → held → active → held before the first local hang-up. The full exercise includes the remaining cases below. The [run record](evidence/m4-gsm.csv) separates these outcomes and preserves earlier attempts.

For each OS, ten ordinary call sequences contributed 30 switch requests. Four extra stress calls contributed 164 more, including one final hold per call. Across all Android 16 batches using the launcher, the 488 modem switch acknowledgements matched the 488 radio requests. All 59 attempts, including the diagnostic failures, restored the system dialler and prior lock setting and left the modem idle.

### Earlier attempts

| Batch | Observation |
| --- | --- |
| Uncorrected Android 16 | One of three runs with a pass-through recorder completed. Three more direct runs with a fixed simulator port passed. Observing traffic can affect timing. These samples do not estimate a failure rate. |
| Preliminary | Three Android 16 exercises completed with the launcher and the original instrumentation. |
| Initial stress test | All 10 Android 15 exercises and 5 of 6 Android 16 exercises completed. All 16 original calls survived the swap. On Android 16 a replacement call reached ACTIVE, but the snapshot no longer resolved to a current control. |
| Concurrent exercise | Both Android 15 and both Android 16 swaps and replacement checks passed. Three of four full exercises completed. On Android 16, Telecom created a subsequent SIP conference line at 22:03:09.072, after the 15-second test deadline had expired at 22:03:08.429. |
| Serial exercise with SwiftShader | All five swaps on each OS passed. All five Android 15 exercises and four of five Android 16 exercises completed. On the larger Android 16 profile, a second conference timeout coincided with an AudioFlinger write blocked for 20,368 ms and 1,204 skipped frames. The other stress run and all three standard runs passed on that profile. |

The updated stress check captures the replacement object while ringing, compares the addresses and waits for the active call's hold capability. Telecom can deliver state and capabilities separately. A capability change invalidates the preceding UI snapshot. The test requires a different object from the disconnected line and the same replacement object through manual End. The timeout is unchanged. Run Phone exercises on one emulator at a time.

All 162 Phone JVM tests passed without skips. Phone debug lint reported no issues. The Phone APK passed inspection. All 11 [launcher tests](../scripts/test-phone-emulator.py) passed, covering fragmented commands, missing acknowledgements, empty lists, errors, unsolicited events and image selection.

## Pilot regression checks

The saved [M5 and M6 APKs](M5_RECHECK.md#tested-apks) passed their respective package inspections. The two pairing-host tests passed. These checks used the existing Pilot code and fixtures. The counts below are separate from the earlier M5 and M6 results.

**M5** passed [eight paired WebRTC calls](evidence/m4-gsm-pilot.csv) between Android 15 and 16. Each OS took each role once for transfer, consent and withdrawal, protective advice, and an incorrect phrase followed by a retry. The warnings appeared on Android 16 in 906 ms and on Android 15 in 1,361 ms, measured from the latest received voice block. Both were within five seconds. All audio was synthetic.

All six standalone M5 checks passed on Android 16. On the default Android 15 image, the five checks outside speech-pack decoding passed in isolation. Two attempts at the full suite on each of the default and Google APIs images crashed during the first Hindi decode after English succeeded. ONNX Runtime 1.32.0 raised `SIGILL` at `libonnxruntime.so+0xc02b04`, the `rdsvl x0, #1` instruction. Both Android 15 guest kernels (`6.6.30`) reported `sme2` without `sme` in CPU features. Android 16 kernel `6.6.66` reported neither. This difference is relevant because [SME2 includes SME](https://learn.arm.com/insights/sme/). A separate Android 15 boot experiment with the Android 16 kernel remained offline and produced no test results.

**M5 compatibility build.** A separate [patch](evidence/m5-android15-emulator.patch) sets the [ONNX Runtime KleidiAI option](https://github.com/microsoft/onnxruntime/blob/main/include/onnxruntime/core/session/onnxruntime_session_options_config_keys.h) to disable that acceleration path only on API 35 with `ranchu` or `goldfish` hardware. It was built from an isolated source copy. At the time of this experiment the project reader and the saved M5 and M6 builds were unchanged. The compatibility app passed package inspection. Its SHA-256 is `c45a97ccaac65a15742dcf037857ebe1dbe2c393453f1a638649f44439625eb6`. The original M5 spaced-repeat test APK was used throughout.

| Standalone validation with packs | Saved M5 | Separate compatibility APK |
| --- | --- | --- |
| Android 15 default rev 2, AE3A.240806.019 | Two crashes | 6/6 twice |
| Android 15 Google APIs rev 9, AE3A.240806.043 | Two crashes | 6/6 twice |
| Android 16 default rev 2, BE2A.250530.026.D1 | 6/6 | 6/6 twice |

Each successful standalone run decoded the fixed English, Hindi, Marathi and Hinglish samples. Five of eight additional [paired sessions](evidence/m4-gsm-pilot.csv) passed with the compatibility APK. The first Hindi case failed to connect before language selection. Two English transfer cases stopped on a calibration delay before the demand played. Fresh calls for all three passed, with transfer warnings at 982 and 913 ms. The Hindi, Marathi and Hinglish paired cases check language agreement, audio and consent withdrawal. They do not measure speech recognition accuracy.

The [experimental patch](evidence/m5-android15-emulator.patch) is retained for provenance. The shared reader now contains the workaround. Follow the [device Pilot build and verification steps](M4_M5_BUILD47.md#setup) directly. The production configuration and language qualification remain open.

**M6** used the [focused 18-test group](M6_BUILD48.md#reproduce-the-checks) in airplane mode with Wi-Fi off. Android 15 passed 18/18. Android 16 passed 17/18 initially. The large-text screenshot test tried to read an empty confirmation list. It then passed alone, in the six-test screenshot suite and in a complete 18/18 rerun on the same APK. This reproduced the [intermittent screenshot issue](M6_BUILD48.md#development-evidence) before the [test fix](ANDROID_15_16_RETEST.md). All seven shadow cases passed on both OS versions. Both also passed the four [interruption checks](../scripts/test-shadow-lifecycle.py) for activity recreation, sleep and wake, process death and restart.

## Why calls disappeared

In two of three diagnostic runs, the modem returned a held call but Android reported an empty call list. In one instance this happened on the first hold, before the waiting line existed. In the other it happened during the swap. The radio did not receive a hang-up request before either loss.

The [Android 16 switch handler](https://android.googlesource.com/device/generic/goldfish/+/40f1fffd800a519f942320f2c265bb7abfa5681f/hals/radio/RadioVoice.cpp#783) submits a command without waiting for its acknowledgement. The [answer handler](https://android.googlesource.com/device/generic/goldfish/+/40f1fffd800a519f942320f2c265bb7abfa5681f/hals/radio/RadioVoice.cpp#34) behaves similarly. The subsequent [call-list reader](https://android.googlesource.com/device/generic/goldfish/+/40f1fffd800a519f942320f2c265bb7abfa5681f/hals/radio/RadioVoice.cpp#379) accepts a bare `OK` as an empty list. A reply from the preceding command can satisfy the wrong request. The API 36 image also rejected the request for the last call failure cause. Telecom’s remote label alone could not identify who ended the call.

In the [comparison](evidence/m4-gsm-comparison.csv), the three timing columns measure microseconds since the host observed the complete answer or switch command. They show when the host observed its acknowledgement, the following list query and the modem’s first call record. Android states come from the corresponding radio queries in order. In the failed swap, the acknowledgement arrived at 95 µs, the query at 196 µs and the held record at 273 µs. These are host observations. They cannot establish exactly when the guest processed each byte.

## What changed

The launcher connects a temporary IPv6 loopback listener to the emulator’s own modem using the QEMU modem character device. It sends one complete command at a time and consumes only the success acknowledgements for the answer, switch and release operations that the affected radio submits asynchronously. It forwards the actual list response, including an empty one, as well as unsolicited events and modem errors. It never supplies a replacement call, retries an action or changes what Android Telecom tells the app. A missing response stops the run. The launcher logs the type of acknowledgement without the command payload.

The [Phone runner](../scripts/test-phone-telecom.py) still starts with a simulated GSM call and uses the test APK’s SIP provider for the waiting line. The [instrumentation](../app/src/phoneDeviceTest/java/com/example/scamcallmonitor/ModemTest.kt) checks the original objects before and after a stale End action and reconciliation. It also covers manual hang-up, conference split, locked decline and notification removal. The runner verifies a cold incoming notification and hands the dialler role back while the line is ringing.

The optional `--stress` exercise adds another GSM call. It holds and resumes that line 20 times, advancing only after the expected state arrives. After a final hold, the emulator cancels the call remotely. The app must remove the line and notification. The test then answers a new call from the same synthetic number, tries the stale End control and ends the replacement using its own control. The separate `--fixture-first` scenario cannot be combined with this test.

## Reproduce the checks

Use JDK 21, Python 3.11 or newer and Android Emulator 37.3.10. Set `ANDROID_HOME` to the SDK root and put its command-line and platform tools on PATH. These checks used the default arm64 images at revision 2. Android 15 ran `AE3A.240806.019` with `libgoldfish-rild`. Android 16 ran `BE2A.250530.026.D1` with `android.hardware.radio-service.ranchu`. The launcher checks the Android 16 build before enabling the correction. Recheck command handling before supporting a different image.

```sh
./gradlew -PdeviceCalls=true :app:assemblePhoneDebug :app:assemblePhoneDebugAndroidTest \
    :app:testPhoneDebugUnitTest :app:lintPhoneDebug
python3 scripts/test-phone-emulator.py
sdkmanager "system-images;android-35;default;arm64-v8a" "system-images;android-36;default;arm64-v8a"
avdmanager create avd -n M47_Radio36_A -k "system-images;android-36;default;arm64-v8a" -d pixel_5
avdmanager create avd -n M47_Radio35_A -k "system-images;android-35;default;arm64-v8a" -d pixel_5
python3 scripts/phone_emulator.py M47_Radio36_A --port 5580 --gpu host
```

Keep the launcher running. Use a disposable AVD with no credentials and a working system dialler. After boot, confirm that the simulated SIM is loaded. In a second terminal run the following checks individually. Preserve failures. The runner temporarily changes the emulator’s dialler and lock settings.

```sh
adb -s emulator-5580 shell getprop gsm.sim.state
for run in 1 2
do
    python3 scripts/test-phone-telecom.py --stress emulator-5580 || break
done
for run in 1 2 3
do
    python3 scripts/test-phone-telecom.py emulator-5580 || break
done
adb -s emulator-5580 shell am instrument -w -e class \
  com.example.scamcallmonitor.DialDeviceTest,com.example.scamcallmonitor.PreviewPrivacyTest,com.example.scamcallmonitor.phone.PhoneFlowTest \
  com.example.scamcallmonitor.phone.device.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5580 emu kill
```

Repeat with `M47_Radio35_A` after the first emulator stops. The A profiles used 1080 × 2340 at 440 dpi. For the B profiles create separate AVDs from the same images and set `hw.lcd.width=720`, `hw.lcd.height=1560` and `hw.lcd.density=300` in their config files before first boot. Each launcher uses two virtual CPUs and disables snapshots, windows and audio. The final batch uses the host GPU on an Apple M4. Omit `--gpu host` to use SwiftShader for comparison.

### Tested APKs

| Phone artifact | SHA-256 |
| --- | --- |
| App, all runs | `462bb52fb78ca3ef8b0bebb72bed726a7ed6650d0fab6698f4b0b51db6ea24bf` |
| Instrumentation, diagnostic and preliminary | `7c1b22da177c85788cc0d5241ae3575e8cddbe1deb3e10da5d63291a65385c35` |
| Instrumentation, initial stress test | `5477e59241e7da425b0aeef87366ee40736684a5fa54ee90d43933b3827ae8dd` |
| Instrumentation, concurrent and final | `02eef3690fe4ec786accd0160d758c0ba20a793117d7f1be65bc711026f2aad2` |

## Scope

The modem traces on both versions report unsupported DTMF start and stop requests. The test checks submission of the keypad command. Tone delivery, physical dual-SIM and carrier behaviour, OEM lock screens, audio routing and other [D3 checks](PRD_V5.md#6-physical-device-acceptance-plan) still require hardware. These are simulator regression results. They do not qualify live devices or authorize production. M7 has not started.
