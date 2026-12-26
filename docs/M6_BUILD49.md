# Build 49 · Automatic ending on private WebRTC calls

This Android 12+ arm64 debug Pilot (`com.example.scamcallmonitor.pilot.device`) handles one encrypted, invitation-only conversation between two test clients. It uses decoded remote audio for recognition and checks the local channel for continuity and speech overlap. Both clients process speech locally. The lab host receives session descriptions and never receives the call audio or transcripts.

Standard, Connected, the Phone app and the [offline exercise](M6_BUILD48.md) have no access to this feature. Android [restricts cellular call audio](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource#VOICE_CALL). Dialler status alone cannot supply it. SIM calls, emergency calls and third-party calls cannot enter this flow. No Shizuku, root, accessibility service or speakerphone recording is involved. Production remains on Hold.

## Start a private trial

1. Follow [the host setup](M4_M5_BUILD46.md#build) on an isolated network. Use a new private address only when changing the pairing host. Running `init` rotates trust and requires rebuilding both clients. The default emulator address is `10.0.2.2`. Keep the private key on the workstation. Check both client clocks and the host certificate expiry.
2. Build with JDK 21 and SDK 36. Install the exact same standalone APK on both devices. Install Tiny under **System → Offline speech** on each phone. Hindi and Hinglish also need the Hindi pack. Marathi also needs the Marathi pack. These languages and physical audio routes still require separate qualification.

```sh
./gradlew --offline --max-workers=2 -PdeviceCalls=true \
  :app:assemblePilotDebug :app:assemblePilotDebugAndroidTest :app:testPilotDebugUnitTest
apk=app/build/deviceCalls/outputs/apk/pilot/debug/app-pilot-debug.apk
node scripts/pilot-pair.mjs start --trial shadow A en speaker "$apk"
```

3. Give each tester their own invitation privately. In **System → Join private test call**, allow the microphone and call alerts, then join. Pick the authorized output on A before consenting. Both testers read the disclosure, select the same spoken language and agree. Read the prompted English calibration phrases in order. A reads first.
4. On A open **Practice countdown · Off**, read the walkthrough, enable it and choose **Arm for this call**. Use a synthetic demand and a separate pressure cue, for example “Please ignore the warning from the bank. Please approve the transfer.” Observe the warning with **Keep call**, **End now** and **Stop analysis**. A completed practice timer leaves the call connected.
5. For a separately approved, controlled disconnect test only, start a fresh pair using the command below. Repeat the consent and arming steps under **Automatic hangup · Off**. When the timer finishes and both clients still qualify, the owning client requests a real disconnect of this internet call. A submitted request cannot be undone.

```sh
node scripts/pilot-pair.mjs start --trial disconnect A en speaker "$apk"
```

Use `node scripts/pilot-pair.mjs start` for warnings alone. The optional arguments select one mode (`shadow` or `disconnect`), one controlling device (`A` or `B`), spoken language (`en`, `hi`, `hi-Latn`, `mr`), that device's route (`earpiece`, `speaker`, `wired`, `bluetooth`) and the exact approved APK. This grant is a lab control. It does not confer privacy, legal, distribution or release approval. Use synthetic material on disposable clients until those reviews are complete.

## Decision and cancellation

The host signs an invitation-specific permission using its temporary RSA key. The client verifies it with the pinned certificate, hashes its own APK and bounds the five-minute lifetime with wall and elapsed clocks. The grant covers this WebRTC provider only. A missing or invalid grant leaves manual control. Both phones must acknowledge the same trial mode during consent. A peer cannot arm the local policy.

Only final remote evidence after arming can qualify. A high-risk demand must be accompanied by a distinct threat, secrecy instruction, impersonation or request to bypass a warning. Urgency or a general Danger score alone cannot qualify. The policy rejects protective, uncertain, overlapping and stale evidence. It waits for an utterance boundary before starting the warning. Recognition and context filtering can still miss scams or misunderstand ordinary speech.

The ten seconds start after the whole warning and its controls are drawn. Clipping, focus loss, lock, a stalled UI, a mute, hold, route change, withdrawal, expired grant or new speech during the countdown cancels the action. **Keep call** disarms the rest of this call. **Stop analysis** clears transient evidence on both phones. Normal one-sided and silence limits still apply to regular invitations. During a verified trial two live audio streams and fresh peer heartbeats allow a quiet response interval bounded by 20 seconds of silence or 30 seconds on one side. Frame loss, skew and the two-second queue deadline remain enforced.

At expiry, the client requests a fresh readiness reply over the ordered control channel. A later visible frame must still pass all checks on the same call. The shadow path cannot submit. The live path requests one disconnect from the owning Core-Telecom call. Only provider success yields a confirmed automatic end. Rejection or timeout leaves manual controls when the call remains active. There is no automatic retry, stored countdown, saved audio, transcript or call history.

## Reproduce on isolated emulators

Use two microphone-disabled arm64 emulators on shared emulator Wi-Fi with the same APK, Tiny pack, speaker route and synchronized clocks. Follow [the paired test setup](M4_M5_BUILD47.md#reproduce-the-emulator-checks) with a loopback host. The runner installs the test APK and sends synthetic PCM through WebRTC. Finish builds before starting timed runs.

```sh
node --test scripts/pilot-pair.test.mjs
python3 -B scripts/test-pilot-readiness.py
for scenario in auto-shadow auto-keep auto-stop auto-advice auto-overlap auto-end; do
  python3 -B scripts/test-pilot-pair.py --scenario "$scenario" emulator-5570 emulator-5572 || break
done
python3 -B scripts/test-pilot-pair.py --scenario auto-end --reverse-roles emulator-5570 emulator-5572
python3 -B scripts/check-packages.py debug --device-calls
```

## Development observations · 27 December 2026

Two disposable Android 16 arm64 emulators used the speaker route, the English Tiny reader, disabled host audio and synthetic speech on WebRTC. The tested standalone device APK had SHA-256 `cef8c47c5c44929adb5d1e16b1f33eb2fb8a4847e448ffdbb939af0f578277be`. The digest changes when the pinned certificate, host or build changes.

| Test on this APK | Observation |
| --- | --- |
| Transfer demand, A armed | Visible countdown, provider confirmed one automatic end, both endpoints ended |
| Transfer demand, B armed | One cancellation during eligibility checks before display. A fresh call completed and both endpoints ended |
| Practice | One run stopped before display. A fresh call completed the timer with the call still connected |
| Keep call | The accessibility action disarmed the call. It stayed connected past the deadline |
| Remote Stop | Both phones stopped analysis. The active call remained connected |
| Overlapping speech | Remote demand produced a Danger warning. Local speech suppressed automatic ending |
| Bank advice | Recognition completed without a warning or automatic ending |

The two missed countdowns remain unexplained. Fresh calls are separate observations. Earlier development runs also encountered unresponsive emulator system UI, a disconnected test network and a test that targeted the label instead of its clickable button. These are engineering checks with repeated synthetic clips. They cannot establish detection accuracy, a false-disconnect rate, physical device performance or approval for a route or language. Keep automatic ending out of production.
