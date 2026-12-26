# Build 47 · Phone and Pilot

[Requirements and exit gates](PRD_V5.md) · [Pairing host and permissions](M4_M5_BUILD46.md) · [Offline previews](M4_M5_BUILD45.md)

Build 47 is an internal Android 12+ arm64 test build. The Phone and Pilot device applications remain separate. The normal build keeps Standard, Connected and Lab on 44 and the two offline previews on 45. No build performs cellular speech recognition or automatic hangup.

## Setup

Use JDK 21, the [Android toolchain](../SETUP_AND_TESTING_GUIDE.md), Node and OpenSSL. Follow the [Build 46 host setup](M4_M5_BUILD46.md#build) once for a new workstation. Check the expiry of an existing certificate before building. Running `init` replaces the trust material and requires rebuilding and reinstalling Pilot on both clients. Keep the host key private.

```sh
openssl x509 -in out/pilot-link/public/pilot-host.pem -noout -enddate
./gradlew -PdeviceCalls=true :app:assemblePhoneDebug :app:assemblePhoneDebugAndroidTest \
  :app:assemblePilotDebug :app:assemblePilotDebugAndroidTest
```

**Phone** uses `com.example.scamcallmonitor.phone.device`. Use only an isolated test environment with a known working default dialler. **System → Device test** links to call alerts, full-screen settings when applicable, the dial pad, system defaults and the current call. Role selection stays in Android settings. The [call service](../app/src/phoneDevice/java/com/example/scamcallmonitor/phone/PhoneService.kt) reconciles live Telecom objects on return. A stale action cannot target a replacement line. Waiting calls take priority, and individual conference controls follow provider capabilities. Caller numbers, account labels and Help are hidden while locked. Manual controls remain available on protected calls. The app reads no recents and requests no call log permissions.

**Pilot** uses `com.example.scamcallmonitor.pilot.device`. Start `node scripts/pilot-pair.mjs start` for each new pair. Follow the [invitation and network instructions](M4_M5_BUILD46.md#m5--private-internet-calls). Joining allows voice. Each participant makes a separate decision on optional analysis. Both clients must have the same spoken language selected. The interface language can differ. Under **System → Offline speech** install the following verified packs on both endpoints.

| Spoken language | Required models |
| --- | --- |
| English | Tiny |
| Hindi or Hinglish | Tiny and Hindi |
| Marathi | Tiny and Marathi |

Tiny verifies a different fixed English phrase in each direction. A reads first. B's prompt appears after the first phrase is verified. When a complete reading misses the expected phrase, the listener requests a slower repeat over the ordered control channel. The one-byte request carries no words and grants no permission. Only an exact match after punctuation and case normalization can verify the remote phrase. After two verified phrases the clients discard calibration buffers and analyse only the remote voice in the agreed language. All four speech paths are experimental. The optional vibration follows the system haptic setting. A user can keep the call, stop analysis on both sides or end the call manually. A lost channel, disagreement, interruption or uncertain input disables checks for the rest of this call. Rejoining requires fresh invitations, consent and calibration.

The [streaming reader](../app/src/pilotDevice/java/com/example/scamcallmonitor/pilot/SpeechWindows.kt) accumulates 100 ms blocks and schedules provisional checks at 2.5 seconds and then every 1.5 seconds. It skips a provisional check that lands in a pause or follows a decode that took at least one second. A pause of up to 400 ms can occur between clauses. The reader finalizes after 500 ms of quiet or when two successive readings agree on a complete time-aligned sentence with following context. A revised or unfinished phrase cannot contribute to a warning. Continuous speech without a reliable boundary can exhaust the eight-second window and stop checks. The processing queue has a two-second budget and evidence expires after 60 seconds. The app retains no audio or transcript history. Fixed synthetic fixtures stay in the build. Replacement of the outgoing microphone stream in the emulator requires the instrumentation APK.

## Reproduce the emulator checks

See the [integrated Android 15 and 16 retest](ANDROID_15_16_RETEST.md). The shared Indic reader configures ONNX Runtime for affected Android 15 emulators when it creates the session. No separate patch is needed.

For Phone, use the [GSM launcher and tested images](M4_GSM.md#reproduce-the-checks). Start the Android 16 AVD with `python3 scripts/phone_emulator.py M47_Radio36_A --port 5580 --gpu host` after creating it. The affected stock image can report an empty call list during an ordinary hold. The launcher keeps answer and switch acknowledgements separate from call lists. Android 15 uses the unmodified emulator connection.

Use two disposable arm64 AVDs named with the prefix `M47_`. Start them with `-no-window -no-audio -no-snapshot`, shared emulator Wi-Fi and no lock credential. Substitute your serials. The scripts install debug builds and grant test permissions. The Phone exercise changes the emulator dialler and lock settings temporarily, then restores them. Its test-only connection service accepts only a fixed invalid SIP address for outbound calls. Never place an emergency or helpline call. Run each command separately and keep a failed run in the record.

The pair runner checks that both guests have distinct addresses on the same Wi-Fi subnet, can reach each other and have at least 50% idle CPU during a one-second sample. It allows 30 seconds for setup before requesting invitations. Finish other builds and tests first. For `--consent`, two local Tiny checks run on each guest in turn. Both must pass on each guest before the runner requests invitations and runs the other six checks per endpoint. A failed call still ends the run. Join and calibration times are instrumentation diagnostics. The five-second limit applies to the visible warning.

```sh
python3 scripts/test-pilot-readiness.py
python3 scripts/test-phone-telecom.py emulator-5580
python3 scripts/test-phone-telecom.py emulator-5586
# Include rapid hold and resume, a remote release, and a same-number callback
python3 scripts/test-phone-telecom.py --stress emulator-5580
# Separate control with two lines from the test provider
python3 scripts/test-phone-telecom.py --fixture-first emulator-5580
python3 scripts/test-pilot-pair.py emulator-5580 emulator-5586
python3 scripts/test-pilot-pair.py --consent --both-directions --rounds 2 emulator-5580 emulator-5586
for scenario in transfer advice
do
  python3 scripts/test-pilot-pair.py --scenario "$scenario" --both-directions --rounds 2 emulator-5580 emulator-5586 || break
  python3 scripts/test-pilot-pair.py --scenario "$scenario" --both-directions --reverse-roles emulator-5580 emulator-5586 || break
done
python3 scripts/test-pilot-pair.py --scenario retry --both-directions emulator-5580 emulator-5586
for scenario in decline mismatch hindi marathi hinglish mute hold route background death
do
  python3 scripts/test-pilot-pair.py --scenario "$scenario" emulator-5580 emulator-5586 || break
done
adb -s emulator-5580 shell am instrument -w -e packs yes -e class \
  com.example.scamcallmonitor.PilotValidationTest \
  com.example.scamcallmonitor.pilot.device.test/androidx.test.runner.AndroidJUnitRunner
```

Use the default loopback host and install all three verified speech packs before the consented scenarios. Synthetic tests replace audio at the recorder callback and send it through WebRTC. The fixture uses its native 16 kHz with microphone processing disabled. The first attempt uses the original recording. For an explicit request to repeat the first phrase, the instrumentation APK supplies a second reading of the same words by the same synthetic voice. This test-only recording, `near-repeat.wav`, was generated with eSpeak NG 1.52.0, espeakng-loader 0.2.4 and en-us+f3 at rate 120 with the word gap set to 5. It has 500 ms of trailing silence. The transfer and advice fixtures are unchanged. The `retry` scenario deliberately begins with the other side’s phrase and requires a repeat request while analysis remains off. Each round starts a new call with new invitations. `--both-directions` swaps the host and guest devices. `--reverse-roles` makes the guest vote first, receive the example and stop analysis. Calibration always starts with the host. The transfer test requires the Danger explanation and Keep call action to be visible on the receiver within five seconds of the latest remote voice block. Phone microphones use the normal WebRTC audio path. Hold and single-route replacement exercise provider callbacks. The death test deliberately terminates the instrumented host after both votes, checks the surviving client and starts a new process. The host helper checks app logs without printing invitation codes or transport credentials.

For repeatable build verification, run the regular package checks before switching to the device flag. Switching variants can remove earlier Gradle outputs. The last command saves the verified debug APKs under `out/m47/apks/`.

```sh
node --test scripts/pilot-pair.test.mjs
python3 scripts/test-evaluation.py
python3 scripts/check-packages.py debug
./gradlew --offline -PdeviceCalls=true :app:lintPhoneDebug :app:lintPilotDebug \
  :app:testPhoneDebugUnitTest :app:testPilotDebugUnitTest
python3 scripts/check-packages.py debug --device-calls
```

## Development evidence

The [M4 GSM follow-up](M4_GSM.md) records the emulator fix and full Android 15 and 16 results. The [earlier swap recheck](M4_SWAP_RECHECK.md) preserves the intermittent failures and the separate two-line control. The default Phone test still requires the original GSM line to survive the swap. The [M5 recheck](M5_RECHECK.md) records the later consent and warning fixes, repeat runs in both directions and the tested APK checksums. The original development results follow.

The [test counts](evidence/build-47-test-counts.csv) record the latest run of each exercise during Build 47 development. The 161 JVM tests per variant include shared tests. Each paired scenario counts once across both emulators. Both variants passed lint, and all seven debug packages passed their respective audits. The [final device APK checksums](evidence/build-47-apks.sha256) identify the packaged candidates. The Pilot certificate in this pair expires on 27 December 2026 at 16:32 UTC. A new host certificate changes the Pilot checksum.

| Exercise | Observed result |
| --- | --- |
| Android 12 and 16 emulator modem | Notification answer, hold, resume, mute, DTMF request submission, a waiting line, stale action rejection, activity recreation, individual end, synthetic outgoing call, conference split and locked decline passed. Both received a fresh incoming notice and handed the dialler role back while the test line kept ringing. One Android 16 run during a concurrent build lost its line on resume. It passed in isolation. |
| WebRTC between API 36 and 31 | Voice-only call, two votes, withdrawal, decline, language mismatch, mute, hold, background, endpoint change and process death passed. The restarted host had no retained session. The surviving client relinquished analysis when the heartbeat stopped. |
| Speech and warnings | Overlapping calibration attempts sometimes lost words and disabled analysis. With sequential prompts, the English transfer and protective-advice runs passed. Two transfer runs observed Danger and Keep call in the accessibility tree 840 ms and 777 ms after the latest remote voice block. The advice run processed a final segment with no warning. |
| Languages and accessibility | All four selections exchanged successfully. The signed packs produced non-empty readings on fixed clips. The four localized warning panels exposed an assertive live region and all three controls at 200% font. Real recognition accuracy, screen reader delivery, haptics and physical audio remain unverified. |
| Timing and retention | A synthetic ten-minute sample clock covered a demand at 31 seconds, a visible warning at 36 and 47 seconds, expiry, and an unrelated later demand. This did not exercise sustained hardware load. |

## Timing and qualification

For an independent, reviewed cohort use `python3 scripts/evaluate-lab-timing.py --live cohort.csv`. Use exactly this header.

```csv
build_sha256,firmware,api,ram_mb,provider,language,model_sha256,case,route,phrase_end_ms,compliance_ms,warning_ms
```

Provide 50 unique fixture indices from 1 to 50 and one exact configuration. Use lowercase SHA-256 digests, a non-identifying firmware label, provider `webrtc`, language `en`, `hi`, `mr` or `hi-Latn` and route `earpiece`, `speaker` or `bluetooth`. All three times use the same call-relative clock. Leave missing warning times empty. The scorer reports late deliveries separately from misses. An alert at compliance is late. At least 40 must arrive before compliance and delivered p95 must be at most 5,000 ms. The regression uses a demand ending at 31 s, warning at 36 s and compliance at 47 s. Never put phone numbers, audio, transcripts or call IDs in this file.

## Distribution review checklist

- Check the [default phone requirements](https://developer.android.com/develop/connectivity/telecom/dialer-app) against the exact build. Phone handles `ACTION_DIAL` with and without a number. Its UI service is bound by Telecom. Outgoing calls use Telecom. The app does not automatically request the role.
- Review the Phone permissions for calling, reading phone state, alerts and full-screen incoming calls. The [package audit](../scripts/check-packages.py) rejects extra permissions, unexpected service exports, test providers, credential files and misplaced native media code. Keep phone recents out of CyberSentinel summaries. Revisit [Play's restricted permissions policy](https://support.google.com/googleplay/android-developer/answer/10208820) before considering any system call history feature.
- Review the Pilot microphone and phone-call foreground service, WebRTC dependency, signaling and peer address disclosure, temporary host certificate and the control-channel consent sequence. The pairing server does not relay audio. No public enrollment or store release is part of this build.

## Exit gates

The emulator exercises are development evidence. D3 still requires physical dual-SIM, carrier controls, OEM lock screens, emergency and callback simulations, Bluetooth and distribution review. D4 requires ten consecutive consented calls per real device, OS, provider and route including one of at least ten minutes. D5 requires real interruptions, alert loss, process death and the later countdown cancellation cases. Test TalkBack and actual haptics on hardware. Obtain privacy and consent review before external testing and qualify each language independently. Partner cellular work requires a documented manufacturer integration and separate approval.

M6 can start with isolated shadow-policy code and synthetic tests. No provider or language has passed the M5 release gates. Keep disconnect authority out of shadow tests. No automatic ending is approved.
