# Build 45 · Phone controls and warning pilot

[Revision 5](PRD_V5.md) · [Build 44](M2_M3_BUILD44.md) · [Setup](../SETUP_AND_TESTING_GUIDE.md)

Both milestones are in development. The two new Android 12+ arm64 packages are debug-only. Each starts with its own storage and language preference. Standard, Connected and Lab retain version code 44. Neither new package asks to become the default phone app, listens to calls or uses a network. No automatic ending is implemented.

| App | Version | Application ID | Entry point |
| --- | --- | --- | --- |
| CyberSentinel Phone | 1.20.0-dec-preview-phone | `com.example.scamcallmonitor.phone` | System → Phone preview |
| CyberSentinel Pilot | 1.20.0-dec-preview-pilot | `com.example.scamcallmonitor.pilot` | System → Warning pilot |

Use the existing [Gradle and emulator setup](../SETUP_AND_TESTING_GUIDE.md). Replace the example serial with a local test emulator. The commands install both apps independently.

```sh
./scripts/preview-emulator.sh emulator-5554 phone
./scripts/preview-emulator.sh emulator-5554 pilot
```

## M4 · Try the phone controls

1. Choose **Simulate incoming call → Answer**. Try Hold, Resume, Mute, Speaker and Dial pad. The keypad counts test tones without showing the digits. **Help during a call** opens the existing manual checklist.
2. Choose **Add a waiting call → Answer**. The first call goes on hold. Resume it and check that the other line moves to hold. End each line separately. Try **Simulate outgoing call** with either sample SIM.
3. Before declining another incoming call, select **Simulate no confirmation**. After ten seconds the phone shows **Couldn't confirm the call ended**. Close the preview to discard the test session.
4. Outside a simulation, the keypad accepts digits and one leading plus. **Open in Phone** passes a manually entered number to an external app for review using [ACTION_DIAL](https://developer.android.com/guide/components/intents-common#DialPhone). This is a real handoff. Automated tests use a fake destination. Never place emergency or public helpline test calls.

[PhoneCalls](../app/src/phoneCore/java/com/example/scamcallmonitor/phone/PhoneCalls.kt) maps object identity to transient views. It checks the current view, state, capability and ownership before dispatch, waits for the provider to confirm disconnection and removes subscriptions on removal. The UI uses [PracticePhone](../app/src/phone/java/com/example/scamcallmonitor/phone/PracticePhone.kt). The [Android Call adapter](../app/src/phoneCore/java/com/example/scamcallmonitor/phone/TelecomCalls.kt) compiles separately from the regular packages and has no registered service or production caller.

**Remaining M4 work** includes the complete [default phone experience](https://developer.android.com/reference/android/telecom/InCallService), inbound dial intents, Telecom placement and emergency routing, real SIM and endpoint selection, notification and lock-screen controls, conference and process recovery, D3 on hardware and distribution review. Keep the role request absent until the phone app is complete.

## M5 · Try the warning pilot

1. Read the explanation. Choose **Continue without analysis** and confirm the test call stays open. End it and start a new one. The other client is a scripted peer in this process. Only synthetic recordings are available.
2. Choose **I agree to this test → Test transfer demand**. The default mode replays paired English samples with a known final text. Expect Danger. Choose **Keep call** to dismiss it. Repeat the same demand within a minute to check that the warning count stays at one.
3. Choose **Stop analysis**. Both clients discard pending work. End the test call and start a fresh one. Repeat with **Test bank advice** and expect zero warnings. Try **Simulate peer withdrawal** or **Simulate route change** during a replay. A new call requires new agreement.
4. For the optional reader, first import the pinned Tiny pack in the Pilot app under **System → Offline speech**. Select **Use the offline English speech pack** before agreeing. Two distinct phrases must match. The reader transcribes the selected remote fixture at its end. A failure stops analysis. There is no scripted fallback.

[PilotCall](../app/src/pilot/java/com/example/scamcallmonitor/pilot/PilotCall.kt) uses one-use in-memory invitations with a 60-second join limit and separate endpoint votes. Stop and End have distinct semantics. Each endpoint processes paired 16 kHz samples off the UI thread with a two-second queue budget, rejects discontinuity, bounds periods of silence or missing signal, and clears buffers. Only non-overlapping final remote segments feed the existing detector. Evidence expires after 60 seconds of sample or elapsed time. Normal completion immediately discards unfinished work and retains only the warning count on screen. Closing or backgrounding the preview discards the session. Neither feature writes call history.

[FixtureCall](../app/src/pilot/java/com/example/scamcallmonitor/pilot/FixtureCall.kt) replays the same four synthetic WAV assets used by Lab. The amplitude check only exercises sample continuity. The optional Whisper path reads a complete local file. Neither establishes live voice detection, speaker identity or streaming performance.

**Remaining M5 work** includes authenticated invitations between real clients, encrypted media transport and relay policy, Core-Telecom integration, foreground call and microphone lifecycle, independent remote consent and withdrawal, verified channel identity, streaming recognition, approved models, accessible alert delivery, privacy review, D4/D5 on physical devices and per-language evaluation. No partner cellular route is enabled.

## Reproduce the checks

```sh
./gradlew --offline :app:testPhoneDebugUnitTest :app:testPilotDebugUnitTest \
  :app:assemblePhoneDebug :app:assemblePilotDebug \
  :app:assemblePhoneDebugAndroidTest :app:assemblePilotDebugAndroidTest \
  :app:lintPhoneDebug :app:lintPilotDebug
python3 scripts/check-packages.py debug
```

Add `--test` to either emulator preview command to run its full Android suite. For the optional Tiny run, install the matching app and test APKs, import Tiny and run the following on the emulator.

```sh
pkg=com.example.scamcallmonitor.pilot
adb -s emulator-5554 shell am instrument -w -e pilotSpeech Tiny \
  -e class "$pkg.PilotFlowTest#warningKeepAndAdviceOnFreshCall" \
  "$pkg.test/androidx.test.runner.AndroidJUnitRunner"
```

## Development verification

The local `dec_month` working tree was built offline with JDK 21 and Android SDK 36. The debug JVM runs passed on Standard (150), Connected (167), Lab (164), Phone (156) and Pilot (160). Counts include shared tests repeated per package. The Firebase emulator suite is separate. The [package audit](../scripts/check-packages.py) checks manifests, permissions, variant-specific classes and fixture assets, dependencies, native libraries, signatures and zip alignment in the five debug APKs.

The Android checks used a disposable read-only instance of the API 36 arm64 emulator, in airplane mode with Wi-Fi off. Test destinations were fake. The installed APK digests matched the local outputs.

| Debug package | SHA-256 |
| --- | --- |
| Phone | `d55473808f006a2a150d44b5478fe793d5fc748fbbf64365fc605d0c3f2ba7ef` |
| Pilot | `2f59e7f7ec46ee8204fa03643746e7a1391353c74239b11388316b1becb954cc` |

Both preview lint tasks passed. The focused Android runs passed five tests per app, including three shared privacy checks in each. A separate Pilot run passed with the pinned multilingual Tiny pack already present in the disposable installation. Both the scripted and file-reader paths displayed Danger and a specific warning for the transfer, then zero warnings for the protective advice in a fresh session. An earlier test caught a generic explanation when a single segment contained both a bank reference and an instruction to ignore a warning. The explanation now checks the confirmed cues in the contributing segment. A separate test guards against showing that instruction on a bank reference alone.

These results cover selected development fixtures. The full shared Android suite, physical devices, independent language review and real endpoints were outside this run.
