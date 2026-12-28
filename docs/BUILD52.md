# CyberSentinel Build 52

Build 52 targets Android 12+ on arm64. Standard, Connected, Lab, Guard and the private device Pilot use version code 52 and version names starting with `1.27.0`. The offline Phone and Pilot exercises and standalone device Phone retain their separate versions.

## What changes on a call

Guard checks English speech on a [paired gateway call](GUARD_BUILD50.md) after both people agree. The [private WebRTC Pilot](M6_BUILD49.md) checks the other participant's voice after consent and calibration. Direct SIM calls still have no speech analysis.

- A long turn can continue past eight seconds. The reader retains the beginning of a sentence, including a quiet lead-in. After 500 ms of quiet it checks the whole uncommitted turn. During speech it can advance through successive complete sentences when two timed readings agree and both contain following context. A committed interval contributes only once.
- A changed or missing negative, a gap in a draft, a partial reading or an unresolved turn that exceeds the 21-second buffer stops analysis. The screen explains incomplete coverage. The call stays under manual control. The buffer accommodates 20 seconds of speech plus lead-in and silence. It never treats a full buffer as an endpoint.
- A provisional reading cannot trigger a warning. A stable sentence alone cannot start a countdown while speech continues. Missing final punctuation, an unfinished clause, a withdrawal, an uncertain context or a missed deadline disarms automatic ending. These conservative checks may miss demands. Default mode remains warnings only.
- The queue still has a two-second deadline. The evidence window is 60 seconds. No recording, transcript, model state or decision is reused across calls. **Keep call** cancels automatic ending for the call. **Stop analysis** clears checks and leaves normal call controls available.

## Speed, power and memory

The English reader verifies Tiny and opens its weights once per live session. Each decode uses fresh Whisper state, the same text masking and quality checks as file import, and PCM directly from the remote channel. Stop interrupts pending work. A reader that is still inside native code frees its weights when that read exits. A changed pack generation invalidates the session. Imported files still authenticate independently. Hindi, Marathi and Hinglish in the private Pilot continue to use their own readers after English calibration.

The first short turn gets endpoint priority. Repeated speculative reads back off during long phrases. The reader skips them during a pause, after a decode of one second or more, in Battery Saver or at Android thermal status Moderate or higher. Endpoint checks and timeouts remain active. Whisper uses at most three workers and leaves room for phone audio and the UI by using one fewer worker than available cores, with a minimum of one. Keeping Tiny available costs roughly the size of the weights in resident memory while the call is active. Check actual process memory on each device.

## Optional remote withdrawal by text

The gateway uses both tracks of a [unidirectional Media Stream](https://www.twilio.com/docs/voice/media-streams). This route does not receive in-call keypad events. Spoken withdrawal can be missed. The subscriber should stop analysis immediately when asked.

The new text option is off by default. It requires a gateway number provisioned for incoming SMS as well as voice. On a controlled test number, configure the [incoming message webhook](https://www.twilio.com/docs/messaging/guides/webhook-request) as HTTPS **POST** to `/withdraw` on the same public origin. Verify routing, messaging availability, costs and privacy settings before enabling `SMS_WITHDRAWAL=on` between calls. Deploy the matching gateway files. No Android SMS permission is needed.

When enabled, the consent prompt explains how the remote participant can text **NO CHECKS** to the gateway from the number on the call. The gateway verifies the provider signature, account, sender, destination and message ID. On receipt it invalidates the private code and any pending approval, discards buffered audio, stops forwarding, asks the provider to [stop the stream](https://www.twilio.com/docs/voice/api/stream-resource) and closes analysis. It sends no reply message or hangup request. There is no resume command. A bounded set of message ID digests suppresses duplicate deliveries for up to an hour in memory.

Delivery may be delayed or unavailable. A late message can stop a later call from the same number. A message received after a disconnect has been dispatched cannot undo it. The provider and carrier may retain messages and metadata, and charges may apply. Use manual Stop or hang up when immediate withdrawal is necessary. Do not log webhook bodies or authentication headers.

## Development measurements

The Android 16 arm64 emulator runs used fixed synthetic English inputs. The comparison uses the same native engine in both paths. The file path verifies and opens Tiny on each read. The call path reuses its weights. Text after masking, timestamps and completeness agreed on every pair.

| Emulator | Pairs | File p95 | Call p95 | File / call mean process CPU per read | 20-second call input |
| --- | ---: | ---: | ---: | ---: | ---: |
| Two cores | 20 | 578 ms | 469 ms | 546 / 443 ms | 1,515 ms |
| Four cores | 20 | 375 ms | 380 ms | 653 / 599 ms | 681 ms |
| Four cores | 100 | 487 ms | 391 ms | 748 / 680 ms | 837 ms |

All timed reads in these final benchmarks met the two-second deadline. In earlier combined SIM and gateway tests, running two workers on two cores missed the deadline twice and automatic ending was cancelled. The emulator audio service occupied most of a core. After reducing the worker count, the same combined test passed twice on two cores and once on four. The loopback tests also covered a continuous 20-second turn, **Keep call** and remote withdrawal during the countdown.

In separate four-core processes with 20 reads each, p95 post-read proportional memory was 165 MiB for files and 216 MiB for calls. Closing the call reader reduced the final sample from 200 MiB to 127 MiB. Emulator measurements vary with host load. CPU time is only a proxy for power use. The charging emulator could not measure battery savings.

## Reproduce the checks

Use the [Build 51 toolchain](BUILD51.md#reproduce-the-local-checks). The host script runs the app matrix, gateway and benchmark tests, package isolation, release lint and model scans. With an existing pinned private lab host it also builds, tests and inspects the device Pilot. To initialize a new isolated lab, use the [host setup](M4_M5_BUILD46.md#build). Initializing again rotates trust.

```sh
ML_PYTHON=/path/to/training-venv/bin/python ./scripts/test-build52.sh
```

Use an idle, disposable API 36 arm64 emulator with an AVD name starting with `M50_` for the [simulated Guard test](GUARD_BUILD50.md#build-and-reproduce-the-checks). The first command temporarily changes default roles, installs the debug app and writes synthetic data. All provider calls and text delivery use a loopback fixture. Set `ANDROID_SERIAL` and `TINY` to the emulator serial and pinned Tiny file.

```sh
python3 -B scripts/test-guard.py "$ANDROID_SERIAL" --tiny "$TINY"
for mode in keep withdraw continuous; do
    python3 -B scripts/test-guard.py "$ANDROID_SERIAL" --tiny "$TINY" --skip-sim --"$mode"
done
base=com.example.scamcallmonitor
adb shell am instrument -w -e class "$base.LiveSpeechTest#loadOnceInvalidationAndCancellation" \
    -e liveLifecycle yes "$base.guard.test/androidx.test.runner.AndroidJUnitRunner"
python3 -B scripts/benchmark-live.py "$ANDROID_SERIAL" --count 20 --log out/paired.log
```

The paired benchmark alternates the file and call paths on two fixed synthetic English inputs. It compares masked text, timestamps and completeness, times verification and native loading separately, and checks 8-, 12- and 20-second inputs. It reports nearest-rank p95 latency, deadline misses, process CPU time, post-read proportional memory (PSS) and thermal status. The file path uses the same native engine with per-read verification, WAV handling, load and teardown. Both paths share a process and the resident model in paired mode. Use separate runs for memory and battery comparisons.

For a physical test phone, install Guard and its instrumentation APK and import the signed Tiny model through System. Use the same device, brightness, battery settings and starting thermal state, with other workloads idle. Use wireless debugging while unplugged, reverse the order on repeat runs and allow the phone to cool. The charge counter includes whole-device consumption. A missing counter, active charging, a short measurement or emulator readings cannot establish a battery saving.

```sh
for path in file call; do
    python3 -B scripts/benchmark-live.py "$ANDROID_SERIAL" --path "$path" --count 200 --log "out/$path.log"
done
```

Use the [private Pilot procedure](M6_BUILD49.md#reproduce-on-isolated-emulators) with two disposable, microphone-disabled emulators for WebRTC. The signed grant format is unchanged and each grant remains bound to the exact installed APK.

These are development previews. Physical battery and thermal trials, real provider behavior, independent evaluation, production signing and distribution approval require separate evidence.
