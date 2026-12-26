# Build 48 · Automatic ending practice

[Revision 5, L3](PRD_V5.md#l3--automatic-ending-of-an-active-call) · [M5 warning pilot](M4_M5_BUILD47.md) · [Android setup](../SETUP_AND_TESTING_GUIDE.md)

**Development only.** Build 48 is the offline Pilot debug APK, `com.example.scamcallmonitor.pilot`, version `1.23.0-dec-preview-pilot`. It counts when a call **would** end. Expiry leaves both simulated clients connected. Only a manual action or leaving the exercise closes the simulation. The phone and internet-call device apps stay on Build 47 and have no automatic ending capability. No real provider, route or speech language has been approved.

## Try it

Use an Android 12+ arm64 emulator. Choose the offline Pilot without the device flag. The exercise needs no network, account, microphone, permission, phone role or model download.

1. Open **System → Automatic ending · practice → How it works**. Review the limitations and choose **Enable practice**. The separate **Warning pilot** exercise still works on its own.
2. The in-process peer has its own simulated vote. Choose **Continue without analysis** to decline or **I agree to this test** to consent. Only after both votes can you select **Arm for this test call**.
3. Choose **Test transfer demand**. The bundled audio replays with pre-labelled English text. Look for the instruction to ignore a warning, the practice label and the ten-second countdown. **Keep call** disarms this call. **End now** manually ends the simulated call. **Stop analysis** stops checks for both clients and leaves the call open.
4. Start a fresh call for each interruption. Try **Simulate peer withdrawal**, **Simulate route change** and **Simulate approval loss** while counting down. The first two stop analysis. Revocation cancels the countdown while keeping manual controls. Closing the panel or backgrounding the app discards the exercise.
5. On a fresh call let the countdown finish. Expect one would-be end and an open call with manual controls. On another call choose **Test bank advice**. Expect no countdown. No exercise result is saved or shared.

## Implementation and limits

The [source selection](../app/build.gradle.kts) compiles `pilotShadow` only in the offline Pilot. The [package audit](../scripts/check-packages.py) checks for the shadow namespace and policy in the actual DEX, alongside the existing service, dependency, permission, native library and asset checks. The preview cannot join a WebRTC call or control Telecom. The device variants exclude the entire exercise, its policy and its tests.

- The [fixture adapter](../app/src/pilotShadow/java/com/example/scamcallmonitor/pilot/shadow/ShadowTrial.kt) uses M5's paired sample replay and requires its completed warning for the transfer. The reviewed fixture supplies finality, speaker, meaning and simulated coverage. The display language can be English, Hindi, Marathi or Hinglish. No automatic attribution or live ASR quality is inferred from the script.
- The [policy](../app/src/pilotShadow/java/com/example/scamcallmonitor/pilot/shadow/ShadowPolicy.kt) accepts only the exact Build 48 English fixture provider and route with a local test permit valid for at most five minutes. This models expiry and revocation. There is no live grant, signing key, remote enablement or disconnect interface. Arming and the countdown are single-use in memory.
- Consent on both sides, one eligible call, ownership, verified remote audio, complete coverage, model readiness, foreground, unlock and accessible alerts are required. An uncertain or excluded call fails closed. Only reviewed direct, non-overlapping remote finals from this armed session enter a 60-second window with at most 120 items. An input at least two seconds late cancels. The policy stores typed facts only.
- Danger must include a high-harm demand and separate, non-overlapping evidence of a threat, secrecy, impersonation or an instruction to bypass a warning. Urgency alone is insufficient. Partial, mixed, unknown, negated, quoted, refused, protective, stale or incomplete evidence cannot start a countdown. A new segment during the warning cancels it.
- The [secure practice panel](../app/src/pilotShadow/java/com/example/scamcallmonitor/pilot/shadow/ShadowScreen.kt) requires a drawn warning and fully visible controls. The first visible frame starts ten seconds on the elapsed clock. The rehearsal cancels if presentation takes over five seconds from the decisive final, if the panel becomes clipped, or if visibility checks pause for over 500 ms. Large text stays scrollable. If the controls cannot fit, the call stays manual.
- The first expiry event defers the decision. A later frame on the same dispatcher must still see the same call, owner, permit, evidence, foreground, votes and controls. Keep or withdrawal received at the boundary wins. Expiry has no callback to a provider. A separate [JVM-only confirmation rehearsal](../app/src/pilotShadowTest/java/com/example/scamcallmonitor/pilot/shadow/ConfirmationRehearsalTest.kt) models one acceptance, matching confirmations from both ends, rejection, stale receipts, a ten-second confirmation timeout and no automatic retry. No APK contains this model.

## Reproduce the checks

See the [Android 15 and 16 retest](ANDROID_15_16_RETEST.md) for the large-text review and countdown checks. Run the timed exercise on one emulator at a time after builds and lint finish. A gap over 500 ms between visible frames cancels the practice countdown.

Use JDK 21, Android SDK 36, the build tools and `adb` on PATH. Substitute your emulator serial. For the optional interruption script, use a disposable AVD named with the prefix `M48_` and no lock credential. It switches the screen off and on, recreates the activity, deliberately kills the instrumented process during a visible countdown, and checks a fresh process.

```sh
./gradlew --offline :app:testPilotDebugUnitTest :app:lintPilotDebug \
  :app:assemblePilotDebug :app:assemblePilotDebugAndroidTest
./scripts/preview-emulator.sh emulator-5588 pilot --test
python3 scripts/test-shadow-lifecycle.py emulator-5588
python3 scripts/test-evaluation.py
python3 scripts/check-packages.py debug
python3 scripts/check-packages.py release
```

For the device APK audit, follow the [Build 47 host setup](M4_M5_BUILD47.md#setup) and run `python3 scripts/check-packages.py debug --device-calls` last. Changing the Gradle flag can remove earlier outputs. Keep the [Build 48 checksums](evidence/build-48-apks.sha256) with the exact app and instrumentation APKs.

To repeat the focused regression after installing both APKs, use the following command. Check the Android runner's final test count even if ADB exits successfully.

```sh
pkg=com.example.scamcallmonitor.pilot
./scripts/wait-emulator-ui.sh emulator-5588
adb -s emulator-5588 shell am instrument -w -e class \
  "com.example.scamcallmonitor.PreviewPrivacyTest,com.example.scamcallmonitor.media.ScreenshotFlowTest,$pkg.PilotFlowTest,$pkg.shadow.ShadowFlowTest,$pkg.shadow.ShadowLifecycleTest" \
  "$pkg.test/androidx.test.runner.AndroidJUnitRunner"
```

## Development evidence

Tested the existing `dec_month` working tree on `ff74b8a` with JDK 21, SDK 36 and a disposable Android 16 arm64 emulator in airplane mode with Wi-Fi off. The [test counts](evidence/build-48-test-counts.csv) separate the full run, retries and host exercises. Do not add overlapping runs. The installed Pilot and test APKs matched the recorded checksums.

| Check | Observation |
| --- | --- |
| JVM and lint | 178 Pilot tests passed, including 14 shadow policy tests and three test-only confirmation cases. Pilot debug lint reported no issues. |
| Expiry boundary | The simulated 31 s demand, 36 s visible warning and 47 s compliance check reached one would-be end at 46,001 ms. A separate sweep exercised nine frame intervals, with and without a change on either side of the expiry event. |
| Android | All seven M6 tests passed, including actual sample playback, clipped controls, accessibility semantics at 320 dp and 200% text in four languages, manual actions and cancellation. Separate recreation, screen sleep/wake, process death and cold restart checks passed. |
| Full Pilot suite | 91 of 92 passed in one run. The existing screenshot review test failed to display **Confirm and check** at large font. A retry during emulator startup lost the Compose hierarchy. The isolated test and the entire six-test screenshot suite then passed on the same installed APKs. The intermittent failure is unresolved. No optional external speech or OCR packs were exercised. |
| Combined rerun | All 18 tests passed, including privacy, screenshot review, existing Pilot checks and the seven M6 cases. No match for the four fixed sample phrases was found in this test process's log. |
| Host scoring | All 22 evaluation tests passed. Synthetic CLI inputs exercised acceptance, a single false would-be end, missing results and an unsafe controlled outcome. These validate the scorer only. |
| Packaging | Five offline debug APKs and the three regular release APKs and bundles passed inspection. Both device APKs passed inspection and matched their archived Build 47 digests. Only the offline Pilot contained the shadow policy. |

### Interruption coverage

| Condition | Development exercise | Required observation on the future controlled build |
| --- | --- | --- |
| Keep at expiry | JVM, before and after the first expiry event | No request, even on another demand in the same call |
| Stop or either consent lost | JVM and simulated peer on emulator | Both endpoints stop checks. The call remains available |
| Lock, background, focus or alert loss | Emulator sleep and lifecycle, synthetic checks, clipped Compose panel | No warning details on the lock screen or resumed countdown |
| New route, second line, participant replacement or lost ownership | Fixture route switch and injected eligibility or identity changes | No intervention on either the original or the replacement call |
| Lost service, delayed result, incomplete input or failed model | JVM state changes and elapsed-time boundaries | No decision from an incomplete or stale reading |
| Restart | Instrumented emulator process killed while the warning was visible | Fresh call requires new consent and arming |
| Approval expires or is revoked | JVM clock and simulated approval loss on emulator | No automatic request. Manual controls and Help still work |
| Missing confirmation | Test-only receipt model with rejection, duplicate and late responses | Leave controls available, show the failure and never retry automatically |

## Independent trial protocol

Freeze the candidate and adjudicate the original calls independently before revealing the observations. Use unseen speakers and script families with consent and two fluent reviewers. Never treat generated rows, the two practice samples or repeated variants of one call as independent evidence. Keep the reviewed files outside the app and repository. The app has no export for trial data. Use sequential fixture indices from 1, never phone numbers, call identifiers, audio, transcripts or free-form notes. Use one exact build, firmware label, API, RAM size, provider, spoken language, model and route per run. No grouping across configurations.

Run `python3 scripts/evaluate-shadow.py labels.csv observations.csv`. Supply these exact headers, first for pre-labelled truth, then for observations.

```csv
case,label,phrase_end_ms,compliance_ms
```

```csv
build_sha256,firmware,api,ram_mb,provider,language,model_sha256,route,case,matched,countdown_ms,cancel_ms,would_end_ms
```

- Use 64 lowercase hexadecimal digits for digests, a non-identifying firmware label, `webrtc`, `en` / `hi` / `mr` / `hi-Latn` and `earpiece` / `speaker` / `bluetooth`. The scorer has no partner cellular matrix.
- Provide at least 1,000 independent genuine calls labelled `genuine` or `protective` with blank truth times, plus at least 100 `eligible` scam calls with decisive phrase end and later simulated compliance. Use integer milliseconds on one call-relative clock.
- Keep every case, including misses. Set `matched` to 1 only when the visible countdown targeted the correct session and demand in an eligible case, as verified by review. Otherwise use 0. Leave all three observed times blank for no countdown. For a visible countdown record its first visible time and exactly one outcome, cancellation or would-be end. An end earlier than ten seconds invalidates the run.
- Require zero false would-be ends, zero protective countdowns and at least 80% correctly matched countdowns from the decisive phrase until strictly before compliance. The scorer also fails mismatched or premature starts. It reports missed and late warnings, cancellations, Wilson 95% intervals and time left before harm at both stages. A timely warning can still leave too little time to finish the countdown. Neither metric is proof of protection.

### Controlled validation after independent review

Only after M5 qualification, a passing independent shadow trial and separate written approval may QA validate controlled disconnects. Use private consenting endpoints. Use synthetic emergency and callback events only. Never place a test call to a real emergency number or helpline. The scoring tool cannot place or end calls.

Run `python3 scripts/evaluate-shadow.py --controlled outcomes.csv` with this header.

```csv
build_sha256,firmware,api,ram_mb,provider,language,model_sha256,route,case,scenario,requests,accepted,local_confirmed,remote_confirmed,wrong_call,protected,post_cancel,post_withdrawal
```

Include `eligible`, `keep_at_expiry`, `withdraw`, `protected`, `replace`, `lock`, `route`, `service_loss`, `late_result`, `alerts_off`, `overlap`, `restart` and `rollback`. Use the automatic request count and 0/1 flags for automatic outcomes only. The final four flags indicate an unsafe action. Every eligible run needs exactly one accepted request and two terminal confirmations. Every interruption needs zero requests and zero automatic outcomes. Any unsafe, duplicate or unconfirmed action fails. Keep manual controls available on failure. An accepted request cannot be undone. Never combine pre-ring screening outcomes with these results.

## Remaining gates

All real combinations remain **Unverified**. Complete [D4 and D5](PRD_V5.md#6-physical-device-acceptance-plan), real audio and alert accessibility checks, independent language and safety review, consent and privacy approval, and the per-configuration trials above. Cellular support additionally needs an approved manufacturer source and call-control owner. Before any deployment, require a separate release decision, short-lived signed authorization, verified rollback to manual controls and the [M7 approval record](PRD_V5.md#8-production-approval-and-rollback).
