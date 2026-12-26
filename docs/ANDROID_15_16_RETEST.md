# Android 15 and 16 compatibility retest

26–27 December 2026 · Development builds 47 and 48 · `dec_month` working tree on `998504f`

Both default emulators passed the final Phone, speech and offline Pilot checks. All 17 sessions in the last paired batch passed. Two earlier paired failures and three offline failures are recorded below. These runs preceded the [M7 release review](M7_RELEASE_REVIEW.md).

## Integrated changes

- The [shared Indic reader](../app/src/main/java/com/example/scamcallmonitor/media/IndicReader.kt) sets `mlas.disable_kleidiai=1` before creating an ONNX Runtime session on API 35 with `ranchu` or `goldfish` hardware. This avoids the [illegal instruction seen on Android 15](M4_GSM.md#pilot-regression-checks). The [scope test](../app/src/test/java/com/example/scamcallmonitor/media/IndicDecoderTest.kt) covers both emulators, adjacent API levels and other hardware. Model files, verification and the default acceleration settings on other configurations are unchanged.
- The [paired runner](../scripts/test-pilot-pair.py) checks mutual Wi-Fi reachability and waits for idle CPU before issuing invitations. In consent mode it runs each guest's local audio checks separately before starting the two clients together. The [recorder fixture](../app/src/pilotDeviceTest/java/com/example/scamcallmonitor/TestVoice.kt) counts captured samples so the opening silence lasts at least 850 ms of audio even if the emulator stalls. The test records join and calibration durations without saving speech. No failed call is retried by the runner. The two-second queue limit, exact calibration requirement and five-second warning limit remain in force.
- The [large-text review test](../app/src/androidTest/java/com/example/scamcallmonitor/media/ScreenshotFlowTest.kt) clears focus and waits for the keyboard to disappear before scrolling. It verifies a single masked confirmation per tap and a visible Cancel action at 320 dp and 200% text in four languages.
- The [preview test launcher](../scripts/preview-emulator.sh) waits for boot completion and [five seconds of stable Android configuration](../scripts/wait-emulator-ui.sh) after installation. An activity recreation during a system overlay update can remove the test's Compose content.
- The [offline expiry test](../app/src/pilotShadowAndroidTest/java/com/example/scamcallmonitor/pilot/shadow/ShadowFlowTest.kt) lets Compose advance frames while limiting full UI queries during the ten-second countdown to one every 200 ms. It requires the initial countdown and final simulated outcome to be displayed. Cancellation, interruption and call ending still fail the test. The app's 500 ms visibility limit is unchanged.

## Verification

Android Emulator 37.3.10 ran disposable arm64 guests with two virtual CPUs, host graphics, snapshots off and microphone input disabled. The default images were Android 15 revision 2 (`AE3A.240806.019`) and Android 16 revision 2 (`BE2A.250530.026.D1`). Phone and device Pilot used 720 × 1560 at 300 dpi. Offline Pilot used 1080 × 2340 at 440 dpi, in airplane mode with Wi-Fi off.

**Phone.** On each default image the standard and stress modem exercises both passed, including the swap, stale controls, lock-screen decline and cold dialler handoff. Each stress run added 20 hold/resume cycles, remote release and a same-number replacement. The previous dialler and lock setting were restored and both modems were idle. All six UI and privacy tests passed on each OS. Android 16 used the [modem launcher](M4_GSM.md#reproduce-the-checks). Android 15 used the direct connection.

**Device Pilot with speech packs.** Both runs passed 6/6 tests on each default image and on the Android 15 Google APIs revision 9 image (`AE3A.240806.043`). Each run required a nonempty reading in English, Hindi, Marathi and Hinglish using verified packs. The Hindi and Hinglish modes share a Hindi clip. The previous Hindi crash did not recur. The [timings](evidence/android-15-16-packs.csv) include a Hindi decode of 18,708 ms during the first Google APIs run under high load. These standalone checks establish compatibility only. They cannot establish live-call performance.

**Paired device Pilot.** The [session log](evidence/android-15-16-pairs.csv) shows 28/30 passes across all attempts and 17/17 in the final batch (sessions 14–30). Each session counts once across both endpoints. Both versions hosted consent and withdrawal, transfer warnings, protective advice and the deliberately incorrect first phrase followed by a retry. Both also hosted Hindi, Marathi and Hinglish selection checks. The two advice sessions processed remote speech without a warning. The ordinary call, decline, language disagreement, mute, hold, route change, background and process death cases all passed.

All six transfer warnings appeared in 789–985 ms, including two sessions with the voting and receiving roles reversed. The last checks measured 962 ms on Android 15 and 918 ms on Android 16. The interval runs from the latest received voice block to the visible warning and controls in the accessibility tree. It excludes earlier network latency. The five-second limit was unchanged.

**Offline Pilot.** The full and focused groups overlap. The focused group includes all six screenshot cases, both Pilot cases, all seven shadow cases and three privacy checks. The four separate interventions cover activity recreation, sleep and wake, process death and a fresh start. No optional external OCR or public speech evaluation was requested in the offline suites.

| Default image | Full suite | Focused group after cold boot | Separate interventions |
| --- | ---: | ---: | ---: |
| Android 15 | 92/92 | 18/18 | 4/4 |
| Android 16 | 92/92 | 18/18 | 4/4 |

### Earlier paired attempts

The [paired run log](evidence/android-15-16-pairs.csv) retains unsuccessful attempts. In session 12 the two local synthetic audio tests ran concurrently on the two guests and both reported `DELAY`. In session 13 the revised runner completed the local audio checks in sequence, but both clients failed before the call became active. The host was heavily loaded. The failure logs do not establish the cause of the connection failure. Neither attempt counts as a successful withdrawal.

For the next batch the host finished all other emulator work and sampled at least 35% idle CPU over two seconds before starting each command. The runner also checked each guest before issuing invitations. Sessions 14 and 15 passed both local tests and the six remaining tests per endpoint with each OS hosting once. Both calls lost consent and cleared audio and calibration state on withdrawal while the conversation remained open.

### Earlier offline attempts

The initial Android 15 run passed 91/92 and its focused group passed 18/18. Android 16 passed 92/92 initially and 17/18 in the focused group. Both failures timed out waiting for the outcome after the countdown appeared. The two emulators and build work overlapped. The logs cannot establish the exact cause of those timeouts. All six additional standalone large-text runs passed, three per OS. Both emulators also passed recreation, sleep/wake, process death and restart.

After the countdown test change, the first Android 15 focused run passed 17/18. Android logged a configuration change and `wm_relaunch_resume_activity` for the test activity about half a second after launch. The first edit then failed with “No compose hierarchies found.” The full run passed on the same installation. On a fresh boot with the startup check, the last observed configuration change preceded the test activity by more than six seconds. The focused run passed on both versions.

### Build and host checks

All seven debug JVM suites passed with no skips. The regular variants ran Standard 151, Connected 168, Lab 165, Phone 163 and Pilot 179 tests. Device Phone ran 163 and device Pilot ran 162. Shared cases occur in several suites. The five regular and two device debug packages passed inspection. Both device variants and offline Pilot passed lint. The 11 modem launcher, five paired readiness, two signaling host and 22 evaluation tests passed.

The [checksums](evidence/android-15-16-apks.sha256) identify the local app and test APKs. The `m6` and `final` directories contain identical offline app APKs. Only the instrumentation APK changed for the countdown. Run `shasum -a 256 -c docs/evidence/android-15-16-apks.sha256` from the repository root with the saved files in `out/pre-m7`.

## Reproduction and limits

Use JDK 21 and SDK 36. Follow the [offline Pilot steps](M6_BUILD48.md#reproduce-the-checks), [Phone steps](M4_GSM.md#reproduce-the-checks) and [device Pilot steps](M4_M5_BUILD47.md#reproduce-the-emulator-checks). Save each APK before switching Gradle variants. Run timed tests after Gradle finishes. Put the verified Tiny, Hindi and Marathi packs on both device Pilot guests and supply `-e packs yes` for the standalone decode check. The local pairing certificate used here expires on 2 January 2027 at 09:39:47 UTC. A replacement requires rebuilding and reinstalling on both endpoints.

**Production remains on hold.** These checks use synthetic audio and simulated calls. They do not qualify physical devices, live speech accuracy, accessibility delivery or real disconnects. Hardware testing, independent evaluation, privacy review and [release approval](PRD_V5.md#8-production-approval-and-rollback) remain open.
