# M4 call waiting on the emulator

26 December 2026 · Phone build 47 · [Results by run](evidence/m4-swap.csv) · [Build instructions](M4_M5_BUILD47.md#setup)

This report preserves the original Android 16 failures. See the [GSM follow-up](M4_GSM.md) for the emulator fix, updated launch instructions and subsequent runs on both versions. The Phone app is byte-for-byte identical to the one used in the [M5 recheck](M5_RECHECK.md). Only tests and documentation changed. Physical D3 qualification and distribution review remain open. M7 has not started.

## Results

Both Android 15 emulators passed five consecutive full GSM exercises each. Each ran the original test once and the updated test four times. Every swap returned the first line as held before the manual hang-up. Android 16 completed 7 of 13 exercises with the GSM modem enabled. Four failures occurred before the waiting call arrived and two occurred during the swap.

| Emulator and first line | Full exercises passed | Observation |
| --- | ---: | --- |
| Android 15 GSM, original test | 2/2 | One on each emulator |
| Android 15 GSM, updated test | 8/8 | Both Telecom objects retained their identities |
| Android 16 GSM, original test | 3/4 | One lost line at swap |
| Android 16 GSM, one virtual CPU | 4/7 | One loss each at answer, hold and swap |
| Android 16 with modem simulator disabled | 0/1 | The initial call never rang |
| Android 16 GSM, updated test | 0/2 | Lost the original line at resume and at hold |
| Android 16 test provider, updated test | 7/8 | All eight swaps passed. One later lock-screen check timed out during simultaneous runs and passed in isolation |

All 162 device Phone JVM tests passed. The six dialling, privacy and UI tests passed on both Android 15 and Android 16. Phone lint and the Phone APK inspection passed.

The [CSV](evidence/m4-swap.csv) lists attempts in completion order. The GSM column shows the radio snapshots through the first empty list or up to the manual hang-up. Some queries repeated the same state. A blank indicates there was no initial GSM call to trace. All 32 runs restored the previous dialler and lock setting and left the modem idle. The earlier M5 recheck counts remain separate.

## What the tests cover

The [default runner](../scripts/test-phone-telecom.py) injects an incoming call through the emulator modem. The waiting call comes from the test APK’s SIP provider. Android Telecom has to hold the first call while it activates the second. The runner keeps the original 500 ms interval after submitting the keypad command. It does not retry a lost line.

The new `--fixture-first` control gives both lines to the same test provider. Both use the same synthetic SIP address. This isolates Telecom and the app’s handling of the two call objects. The locked decline and cold dialler handoff still use the modem. Keep these results separate from the GSM swap counts.

The [instrumentation test](../app/src/phoneDeviceTest/java/com/example/scamcallmonitor/ModemTest.kt) checks the account for each line and tracks both Telecom objects. After a stale End action and service reconciliation, the original object must still be held and the waiting object must still be active. A missing line fails the exercise with its local row number and step. A [unit regression](../app/src/testPhone/java/com/example/scamcallmonitor/phone/PhoneCallsTest.kt) also covers loss of the first line before the answer callback. Its stale button cannot send an End request to the survivor.

## Radio evidence

The [selected radio events](evidence/m4-swap-radio.csv) include all six losses and one Android 15 comparison (run 22). The Android 16 baseline failed at the swap in run 2. The radio reported the first call as active, held and active again. Three milliseconds after the next switch request it returned an empty list. There was no preceding radio hang-up request. Telecom recorded a remote disconnect, but the radio returned `REQUEST_NOT_SUPPORTED` (error 6) for the failure cause. The trace does not identify a remote party that ended the call.

Runs 7 and 12 also returned an empty list at answer and hold respectively. During cleanup the same modem index briefly appeared again as active or held. In the isolated run 32 the radio returned an empty list at hold, then reported a held call 2.052 seconds later. There was no waiting call yet.

One possible explanation is a race between a switch acknowledgement and the call list query. The Android 16 reference [switch handler](https://android.googlesource.com/device/generic/goldfish/+/40f1fffd800a519f942320f2c265bb7abfa5681f/hals/radio/RadioVoice.cpp#783) returns after submitting the command. The [call list handler](https://android.googlesource.com/device/generic/goldfish/+/40f1fffd800a519f942320f2c265bb7abfa5681f/hals/radio/RadioVoice.cpp#379) accepts a bare OK as an empty list. The raw command ordering was unavailable on the failing image, so this remains a hypothesis.

The Android 15 image ran `libgoldfish-rild` and the Android 16 image ran `android.hardware.radio-service.ranchu`. Both rejected DTMF start and stop at the radio layer. These tests establish keypad request submission only. Actual tone delivery still needs hardware.

## Reproduction

Use Android Emulator 37.3.10 and disposable `M47_` AVDs with no credentials, a working system dialler and a loaded simulated SIM. Both default arm64 images were revision 2. Android 15 was `AE3A.240806.019` and Android 16 was `BE2A.250530.026.D1`. The Android 16 runs used 1080 × 2340 at 440 dpi. Use two virtual CPUs and run one exercise at a time.

```sh
# Use a fresh AVD name and an unused even port.
sdkmanager "system-images;android-35;default;arm64-v8a"
avdmanager create avd -n M47_Phone35 -k "system-images;android-35;default;arm64-v8a" -d pixel_5
# To match the Android 15 test display, set these values in the new AVD's config.ini before boot.
# hw.lcd.width=720
# hw.lcd.height=1560
# hw.lcd.density=300
emulator -avd M47_Phone35 -port 5578 -cores 2 -gpu swiftshader -no-window -no-audio -no-boot-anim -no-snapshot
```

Build and run in another terminal after boot. Substitute the serial of the Android 16 AVD for the additional control.

```sh
./gradlew -PdeviceCalls=true :app:assemblePhoneDebug :app:assemblePhoneDebugAndroidTest \
  :app:testPhoneDebugUnitTest :app:lintPhoneDebug
python3 scripts/test-phone-telecom.py emulator-5578
python3 scripts/test-phone-telecom.py --fixture-first emulator-5580
```

## SHA-256

| APK | Digest |
| --- | --- |
| Phone | `462bb52fb78ca3ef8b0bebb72bed726a7ed6650d0fab6698f4b0b51db6ea24bf` |
| Original instrumentation | `5ca5b8992a0f3a5234f022c73945fc77e65601d402f1d45a288383ff9f4b8ef9` |
| Updated instrumentation | `7c1b22da177c85788cc0d5241ae3575e8cddbe1deb3e10da5d63291a65385c35` |
