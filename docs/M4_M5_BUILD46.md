# Build 46 · Phone and Pilot device tests

[Requirements](PRD_V5.md) · [Offline previews](M4_M5_BUILD45.md) · [Setup](../SETUP_AND_TESTING_GUIDE.md)

These are internal Android 12+ arm64 debug builds. The device flag gives each app separate storage, permissions and output paths. Without it, Phone and Pilot stay on the offline Build 45 simulations. Standard, Connected and Lab stay on Build 44. No build enables automatic termination or cellular speech analysis.

| Device app | Application ID | System entry |
| --- | --- | --- |
| Phone | `com.example.scamcallmonitor.phone.device` | Device test · Real calls |
| Pilot | `com.example.scamcallmonitor.pilot.device` | Join private test call |

## Build

Use JDK 21 and the [Android toolchain](../SETUP_AND_TESTING_GUIDE.md). The Pilot test host also needs Node.js and OpenSSL with `req -addext` support. Phone alone needs only the first command. Resolve dependencies on the first build before using offline checks.

```sh
./gradlew -PdeviceCalls=true :app:assemblePhoneDebug :app:assemblePhoneDebugAndroidTest
node scripts/pilot-pair.mjs init
./gradlew -PdeviceCalls=true :app:assemblePilotDebug :app:assemblePilotDebugAndroidTest
```

Find both APKs under `app/build/deviceCalls/outputs/apk/<track>/debug/app-<track>-debug.apk`. The workstation generates a seven-day certificate. Only the public certificate and origin are staged as Pilot assets. Keep `out/pilot-link/host.key` private on the workstation. Rerunning `init` rotates trust and requires rebuilding and reinstalling both Pilot clients. The default host address is the Android emulator alias `10.0.2.2`, with the host bound to loopback.

## M4 · Manual phone controls

Use a disposable test emulator with a known working system dialler. Selecting Phone as the default replaces the incoming and ongoing call interface. The app has no automatic role request. In **System**, enable call alerts and open **Default apps → Phone app**. Choose **CyberSentinel Phone · Device** only for this exercise and restore the prior dialler afterwards.

```sh
adb -s emulator-5580 install -r app/build/deviceCalls/outputs/apk/phone/debug/app-phone-debug.apk
adb -s emulator-5580 shell am start -a android.intent.action.DIAL -d tel:5550100 -p com.example.scamcallmonitor.phone.device
adb -s emulator-5580 emu gsm call 5550101
```

The dial intent opens a review screen. Dismiss it without placing a call. Use only the emulator modem for synthetic incoming calls. Answer through the notification, try Hold and Resume, then End. Never place emergency or public helpline test calls.

The [InCallService](../app/src/phoneDevice/java/com/example/scamcallmonitor/phone/PhoneService.kt) and [in-call UI](../app/src/phoneDevice/java/com/example/scamcallmonitor/phone/InCallActivity.kt) implement manual answer, decline, hold, resume, mute, route, DTMF, account selection, conference controls when offered and offline Help. A tap resolves the exact current call again. End waits for a terminal callback and reports uncertainty at ten seconds. Notification controls expire on a change of call or state. The lock screen hides caller numbers and Help. Outgoing placement uses [Android Telecom](https://developer.android.com/develop/connectivity/telecom/dialer-app). Android owns emergency routing.

**Remaining M4 work** includes D3 across devices and Android versions, particularly dual SIM, waiting and conference calls, Bluetooth, lock-screen and notification restrictions, accessibility, default-app replacement, emergency simulations and process recovery. Distribution and recents policy review remain open.

## M5 · Private internet calls

Use two disposable test endpoints. The Pilot joins a one-to-one WebRTC audio call registered with [Core-Telecom](https://developer.android.com/develop/connectivity/telecom/voip-app/telecom). Each side initiates its own join. No telephone number or mobile dial-out is supported.

1. Install the matching Pilot APK on both devices. For optional English checks, import the [verified Tiny pack](../THIRD_PARTY_NOTICES.md#optional-file-transcription) separately under **System → Offline speech** on each device.
2. Start `node scripts/pilot-pair.mjs start`. Give the A and B invitations to their respective test devices. Each is a secret bearer credential. The pair expires in three minutes. The clients allow up to 90 seconds to connect.
3. In **System → Join private test call**, enter the invitation and allow microphone and call alerts. Tap **Join call** to start voice. Check **Continue without analysis** on one side. Both sides should remain in the call with analysis off. End the call and start a new pair for another test.
4. For a consented internal exercise, each participant must agree on their own device. Wait for both audio streams before reading the distinct English phrases on screen. Both devices must recognize the expected remote phrase before warnings can begin. Silence, missing frames, a changed audio route, mute, hold, backgrounding, a failed model or loss of consent stop analysis. Use a fresh call to try again.
5. **Keep call** dismisses a warning. **Stop analysis** clears pending analysis and signals the other client. **End call** disconnects. If the encrypted transport fails, the call itself may be interrupted.

The [pairing host](../scripts/pilot-pair.mjs) accepts one offer and one answer in memory over certificate-restricted HTTPS. Each can be read once by the other invitation. Both the trusted operator and the other client can see network addresses. Invitations authenticate possession of a slot, without verifying a human identity. The server closes after exchange or expiry. Direct WebRTC media uses DTLS-SRTP. An ordered data channel carries agreement, calibration, withdrawal, heartbeat and end signals. There is no external ICE service, TURN relay or media server. The devices must have direct connectivity. For an isolated internal LAN, initialize with the workstation's private IPv4 address before building. Do not expose this host publicly.

[Audio processing](../app/src/pilotDevice/java/com/example/scamcallmonitor/pilot/CallAudio.kt) converts both streams to 16 kHz and pairs 100 ms blocks. The local signal checks continuity. Only remote utterances go through the English reader. This experimental implementation uses amplitude thresholds and bounded utterances of up to eight seconds. It runs recognition on completed utterances in memory. Only final, non-overlapping segments reach the detector. A two-second processing budget and 60-second evidence window apply. The app does not save audio or transcripts to history. Native WebRTC diagnostics require a separate log privacy check when upgrading the SDK.

**Remaining M5 work** includes physical two-way speech tests, streaming recognition and latency measurements, independent language and route evaluation, accessibility and vibration, D4 and D5 interruption and endurance tests, and privacy and legal review before external participation. The separate manufacturer-supported cellular path has no approval or integration.

## Automated checks

```sh
./gradlew --offline -PdeviceCalls=true :app:lintPhoneDebug :app:lintPilotDebug \
  :app:testPhoneDebugUnitTest :app:testPilotDebugUnitTest
node --test scripts/pilot-pair.test.mjs
python3 scripts/check-packages.py debug --device-calls
python3 scripts/check-packages.py debug
```

The device package audit saves verified copies in `out/m46/apks/`. Gradle may remove previous outputs when switching between device and offline builds. Rebuild the device APKs and instrumentation APKs together before running emulator tests.

For the Phone instrumentation checks on the emulator used above, install the test package alongside Phone. This exercises input handling, permission boundaries and the two simulated call flows.

```sh
adb -s emulator-5580 install -r -t app/build/deviceCalls/outputs/apk/androidTest/phone/debug/app-phone-debug-androidTest.apk
adb -s emulator-5580 shell am instrument -w -e class \
  com.example.scamcallmonitor.DialDeviceTest,com.example.scamcallmonitor.PreviewPrivacyTest,com.example.scamcallmonitor.phone.PhoneFlowTest \
  com.example.scamcallmonitor.phone.device.test/androidx.test.runner.AndroidJUnitRunner
```

Start two clean API 36 arm64 emulators with `-no-audio -no-snapshot` and shared emulator Wi-Fi. Replace both serials below as needed. The helper installs APKs, grants test permissions and dismisses the emulator keyguard. It launches a loopback host, transfers invitations via private app cache, then starts both instrumentation runs. The second command needs Tiny already installed on both emulators.

```sh
python3 scripts/test-pilot-pair.py emulator-5580 emulator-5582
python3 scripts/test-pilot-pair.py --consent emulator-5580 emulator-5582
```

The paired test checks WebRTC connection, Telecom activation, withdrawal while talking and manual end. The consent run also checks independent votes and receipt of paired frames. The synthetic audio test separately feeds known WAV samples through calibration, speech recognition, a transfer warning and dismissal. The helper checks the instrumented process logs for invitation codes, ICE credentials and UUIDs. Host audio stays disabled. These tests cannot establish intelligibility, live microphone quality or real participant consent.
