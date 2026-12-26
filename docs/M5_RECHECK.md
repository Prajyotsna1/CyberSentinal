# M5 warning and consent recheck

26 December 2026 · Development builds 47 and 48 · [Paired call results](evidence/m5-recheck.csv)

## What changed

The baseline transfer failed with either emulator as the host. During investigation, a pause split two clauses, and a provisional read scheduled during the pause ran on the next syllable. The recognizer could then miss the transfer when reading the second clause alone. A separately observed calibration failure dropped the start of the first phrase. An experiment with a different codec also exposed a rejected 8 to 16 kHz playout transition. The final app keeps the original WebRTC codec negotiation and speech model.

- The reader waits for 500 ms of quiet and skips a scheduled provisional read that falls in a pause. A decode taking at least a second suppresses the next provisional read. Only final speech can affect a warning. The two-second queue limit, five-second warning check, interruption rules and exact calibration match remain in place.
- The audio callback tolerates sample-rate changes between complete output samples. A mid-sample change still stops analysis. Recorder locks no longer span UI or permission checks.
- The listener can request a slower repeat of an unrecognized phrase. The request contains no speech and grants no consent. Verification waits for the local phrase match and the peer acknowledgement. Pending calibration speech cannot count toward a warning. Both participants need the updated app for the repeat request.
- The emulator uses native 16 kHz synthetic speech. The first attempt and the transfer and advice recordings are unchanged. A repeat begins only after capture finishes. The device-pilot test APK alone contains the alternate reading. It uses the same voice, words and language with short gaps between words.
- The runner can swap host devices and reverse which participant votes first, receives the remote example, chooses Keep and withdraws consent. It verifies that both sides clear consent, calibration, audio and warnings while the call remains open. The transfer case checks the demand and bypass evidence as well as visible Danger, the explanation and Keep call. The advice case requires processed remote speech.

## Measurement

Two disposable API 36 arm64 emulators ran microphone-disabled WebRTC calls using fresh invitations, local signaling and separately staged, verified speech packs. Each paired session counts once. Some sessions overlapped compilation, lint, other emulator tests or local account checks. The times measure from the latest received voice block to the visible warning in Android’s accessibility tree. They exclude transport latency before that block. These are repeated synthetic examples and cannot estimate accuracy in the field.

The first test APK used a slower repeat with no added word gaps. One advice session stopped with one-sided audio during calibration before the advice played. It is recorded as a failure, never as a correct no-warning decision. In a separate recognition check, each recording had three start positions across one uncompressed and five Opus encodings. Only these locally generated copies were used in that check. The original first reading matched 3/18 times, the first slower repeat 12/18, and the spaced repeat 18/18. These are development fixtures used to choose a repeat recording. The paired checks use the same app APK for both test versions. The CSV retains the earlier failure. The separate initial diagnostics on experimental builds are excluded from these counts. They included missed words, one-sided stops and processing delays during concurrent work.

| Test | First test APK | Spaced repeat test APK |
| --- | ---: | ---: |
| Transfer warning | 8/8 | 2/2 |
| Consent and withdrawal | 4/4 | 2/2 |
| Protective advice | 3/4 | 4/4 |
| Deliberately incorrect first phrase | — | 2/2 |
| Other paired scenarios | 11/11 | — |

The table shows passed sessions over attempts. The same app passed 36/37 sessions. Each emulator received five transfer warnings. The ten warnings appeared in 870–1,393 ms with a median of 993 ms. Both emulators hosted and received examples. The retry case requires an explicit repeat request after the wrong phrase and successful verification of the correct phrase.

## Other checks through M6

The [M4 swap investigation](M4_SWAP_RECHECK.md) separates the GSM results from a two-line Telecom control. The [GSM follow-up](M4_GSM.md) compares modem replies with Android's call list and documents the corrected emulator launch procedure. The results below describe the original runs before that change.

- All seven debug JVM suites passed. Counts include shared cases. Standard ran 150, Connected 167, Lab 164, Phone preview 161, Pilot preview 178, device Phone 161 and device Pilot 161. The regular and device package audits passed.
- Five Connected checks and six simulated inbound screening decisions passed. The two blocked calls were rejected. Allowed and unlisted calls were allowed. The temporary screening role was removed.
- Six Lab Android tests, 22 evaluation tests, the OCR fixture, 11 Tiny fixtures and 24 Hindi and Marathi variations passed their assertions. Three incomplete Tiny advice readings returned Unable as expected.
- Three account contract checks and five local Firebase integration checks passed. Seven additional two-emulator sandbox steps passed, including reviewed import, remote deletion and revocation. No production account was used.
- All six Phone UI and privacy checks passed. The original rapid modem swap passed 3/6 times. All three failures occurred on emulator 5580. In the two isolated failures examined, Android requested hold and the radio returned an empty call list. One trace explicitly recorded a remote disconnect. There was no app hang-up request at the swap. Adding a two-second pause after DTMF passed 4/6 attempts. The two failed paced swaps were on emulator 5588. A paced failure also showed a remote disconnect on hold. The experiment did not resolve this, so the original modem script and Phone app remain unchanged. Both default diallers were restored. The intermittent GSM swap remains open.
- Both pairing-host tests passed. All six device-pilot validation checks passed with both test APKs, including all four language options, double-size warning controls, PCM fidelity, a 400 ms pause, provisional negation and sample-rate changes. The offline M6 Pilot passed all 92 Android tests. The nine Pilot and shadow tests passed again. Activity recreation, screen sleep and wake, process death and restart each passed twice. Countdown expiry leaves the simulated call open.

## Scope

The device Pilot and offline Pilot remain separate debug apps. Build numbers stayed at 47 and 48 respectively. No hardware was qualified. Real microphones, long calls, Bluetooth, carrier and dual-SIM behavior, actual accessibility delivery, independent speech and shadow evaluation, privacy review and controlled disconnect validation remain open. M7 has not started. See [M5 reproduction steps](M4_M5_BUILD47.md#reproduce-the-emulator-checks) and [M6 limits](M6_BUILD48.md).

## Tested APKs

The device Pilot embeds a local test host certificate expiring on 2 January 2027 at 09:39:47 UTC. Generating a new host certificate requires rebuilding and reinstalling on both endpoints. A variant switch also changed ZIP entry ordering on a later M5 rebuild. All unpacked entries matched the saved build before the test-only fixture update. The app checksums below refer to the saved APKs installed for the paired runs.

| File | SHA-256 |
| --- | --- |
| M5 device Pilot | `e0aac47330b6a17b0afa71fd495362b4d99056e870a6dd0b48f0a8b77d7419a8` |
| First test APK | `48bfd951b335956989971af36c2c56d754ec7a89730ee494d8ba208c28c7efab` |
| Spaced repeat test APK | `7071da8b50f963dcb3883e75d071e52901b3dd9bf3b91b76fda86e0ff6217e13` |
| M6 offline Pilot | `76a7a4193191ed7acf43ff6588eb707098fcf1e0ba33fb72b64654b4f644a9d2` |
