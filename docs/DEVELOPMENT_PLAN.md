# CyberSentinel December development plan

Use `dec_month` and its existing Android app for all new work. The baseline is `ff74b8a`. Keep `MainActivity`, the Saffron theme, the existing language switch and the four destinations. The product requirements in [the PRD](PRD.md) guide functionality and safety. The December navigation takes precedence over the proposed replacement dashboard.

## Current build

[Build 48 · M6](M6_BUILD48.md) adds automatic ending practice to the offline Pilot. The simulated partner, on-screen timer and cancellation checks run without a provider. The independent trial and controlled endpoint checks have separate scoring procedures. M5 qualification and approval remain open for every real configuration.

[Build 47 · Phone and Pilot](M4_M5_BUILD47.md) expands the opt-in device apps with line recovery, conference controls, per-call language agreement, streaming speech checks and accessible warnings. The modem and paired WebRTC exercises use disposable Android emulators. Deployment and real call automation remain blocked by the [acceptance criteria](PRD_V5.md).

[Build 46 · Device tests](M4_M5_BUILD46.md) adds M4 Telecom controls and M5 private WebRTC calls in opt-in debug builds. The paired emulator exercise covers consent, withdrawal and manual hangup. D3–D5, physical audio qualification, privacy and distribution review are open.

[Build 45 · M4 and M5](M4_M5_BUILD45.md) starts the optional phone app and warning pilot in two separate debug packages. Try simulated phone controls or replay paired synthetic speech under **System**. No phone role, live microphone, real call control or network provider is enabled. The three regular builds stay on 44.

[Build 44 · M2 and M3](M2_M3_BUILD44.md) checks missed Hindi and Marathi negations against overlapping sections of the recording. It adds 91 conversation turns to the Android comparison. The account sandbox now clears stale reviews on loss of access and checks every field again before import. M4 remains on hold.

[Build 43 · M2 and M3](M2_M3_BUILD43.md) checks human Hindi and Marathi speech, adds float WAV decoding and conservative retries, and tests four languages on the account deletion page. M4 remains on hold.

[Build 42 · M2 and M3](M2_M3_BUILD42.md) adds a second speech check for Hindi and Marathi and a separate Connected debug sandbox for account and sync testing. The [Build 41 scoring protocol](M2_M3.md) still applies. See the [draft data map](M3_DATA_MAP.md) for the review scope and remaining work.

[Build 40 · M0 and M1](M0_M1.md) adds an optional Connected installation for local number screening and a manual checklist in all three builds. No installation needs Shizuku. See [revision 5](PRD_V5.md) for the new milestones and release conditions.

### Build 39 baseline

See the [milestone audit](MILESTONE_AUDIT.md) for builds 29–39, verification results and outstanding release work. Earlier records below retain their original build numbers.

Standard is `1.14.0-dec-preview` (code 39, `standardDebug`, application ID `com.example.scamcallmonitor`). Lab uses `labDebug`, app ID `com.example.scamcallmonitor.lab` and the version suffix `-lab`. The PRD describes the earlier code 4 baseline. Install the preview over that build using the same debug signing key. An uninstall is unnecessary.

| PRD task | Implemented in the preview | Limits |
| --- | --- | --- |
| T00 | The wrapper, original native build, preview script and tests passed from the earlier clean development snapshot. Current variants build only the offline file reader with CMake. The default APK no longer runs the scrcpy download. | The checkout used locally installed build tools and resolved dependencies. The working tree still needs to be recorded on the project branch before others can reproduce it from the remote. |
| T01a | Standard stays Off. In Lab, System starts Off. Opt-in is tied to the app version. A separate tap requests phone state only for foreground demo interruption. Denial, unavailable telephony or unverified audio keeps setup incomplete. Stop and pause invalidate pending callbacks. A delayed permission result cannot restart observation in the background. The demo player evaluates synthetic caller lines with the shared detector. Clearing the displayed conversation preserves the timer and previous cues. Ending the demo discards them. | No live audio, call control or supported audio routes. Future Lab work must validate permission revocation, consent, bridge loss and usable audio on hardware. |
| T03a | Home, the launcher shortcut and checker results offer **Help now**. Code, payment, screen access, threats and unsure each show a response and independent checks. The language switch includes English, Hindi, Marathi and Roman Hinglish. | All seven Tips guides and five rules have Roman Hinglish copy. Independent speaker review remains open. |
| T04 | **Help now → I lost money or saw a debit** opens 1930 and bank actions. **I already did it** allows multiple exposures or no details. The bank button expands offline instructions. All external actions require a tap and use fixed destinations. | The instructions are local. Calls and online reports require service. Automated checks use fake destinations. Validate the external routes on an Indian device before release. |
| T02 | `detection/check` evaluates confirmed facts, source offsets, coercion, sensitive requests and payment direction using versioned rules. Protection, uncertainty and limitations have separate outcomes. Expand observed cues to see source order and the evidence behind a decision. | The development corpus includes mixed clauses across four languages. Independent accuracy evaluation remains open. |
| T03b | Android Share accepts one plain text item of up to 20,000 characters. Each share starts a fresh Home check. Manual entry, results, limitations and Help use local copy. Private drafts are excluded from saved UI state. | Automated checks cover the Android accessibility tree, 320 dp, dark surfaces and 200% fonts. TalkBack 16 was checked using synthetic messages. Independent speaker validation is pending. |
| T05 | A shared or pasted message can contain one UPI link at the end of a line. Separate items require confirmation before linking. **Undo link** recomputes the warning and payment details. Each check uses a unique ID, revision and 15-minute inactivity timer. A new share, New check or leaving Home clears the check. | The preview accepts two linked items and at most one payment. A cancelled picker returns to the prior check. Process loss starts fresh with a retry message. |
| T01b, T06 | Standard and Lab are separate. Home and Call logs protect private content. Saving, editing, warning and UPI filters, legacy import, expiry and deletion work offline. | See the emulator matrix in the audit. Repeat on physical devices and vendor transfer services. |
| T07 | Practice has six pairs per language, comparison after both answers and progress for the current visit. **Ask someone you trust** previews a phrase-based note from Help or results. | [Independent language review, held-out evaluations and the pilot](CORE_EVALUATION.md) remain open. |
| T08 | Home reads one selected image or PCM WAV/AAC M4A, then requires masked review. System checks optional packs. The [offline build](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough) includes Hindi, Hinglish and Marathi recognition. Hinglish offers [mixed, English and original spellings](MEDIA_EVALUATION.md#build-39-hinglish-comparison) before edits. Review marks untranscribed intervals of two seconds or more. Summary review can share a redacted PDF. | English OCR. Hindi, Marathi and Hinglish speech remain experimental. Short files may offer a partial reading from a limited vocabulary. [Evaluation and release limits](MEDIA_EVALUATION.md) remain open. |
| T09 | Lab offers manual and timed calls, optional fixed English Whisper recordings, two-party consent rehearsal, interruption tests, fake hang-up confirmation, temporary results and a sample QR. Warnings use the observed reason and expire stale evidence from the rolling window. | No live monitoring, microphone, call action or real alert. Hardware, two-sided audio and real-time performance remain unverified. |

### Privacy and packaging

Standard has no network or phone permission. Lab can request call state for opt-in foreground demo interruption. Both use local Tips advisories. The old capture and bridge code remains in `app/src/lab/prototype/`. Unused speech, account, news and history code is archived in `app/src/legacy/`. Neither APK compiles those directories. Only JVM tests compile `legacy/pure`. Both variants link the vendored speech runtime into a file-only JNI target. The prototype JNI and optional scrcpy download stay outside the assembly graphs.

Home keeps drafts and picker URIs out of saved UI state. Only an interruption flag and non-sensitive navigation keys survive activity restoration. Android 13 and newer disable app recents snapshots. Home, Call logs, screenshot import and the review and check-in windows use [FLAG_SECURE](https://developer.android.com/security/fraud-prevention/activities). On API 31–32 this applies to the entire activity. The app covers its background under a translucent system picker. The system picker controls its own preview.

**Review summary** allows omitting readings and correcting payment intent. Only Save writes a summary. Storage accepts fixed labels, item order, a local UUID, save time, payment intent and an explicitly confirmed amount. No free text, payee, supplied identifier or quote is copied. The atomic file is under `noBackupFilesDir` with AES-GCM and an [Android Keystore key](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec). The [backup exclusions](https://developer.android.com/identity/data/autobackup) apply to app preferences and files. Call logs supports correction and per-entry deletion. An edit keeps the original expiry and requires fresh confirmation of any amount.

Legacy history is read separately. Call logs shows unverified dates and categories on request and offers deletion of all older records with confirmation. Encountering damaged data does not overwrite it. The old API key is removed and the rotation notice contains no key. The secure review starts with no selections. Save copies only the selected dates and fixed categories, with a fresh local ID and save time. Equivalent date and category pairs share one entry. The original stays unchanged until explicitly deleted. An imported copy has no detector verdict, never populates the Home card and expires after 30 days. System offers a separate [Android app-data reset](https://developer.android.com/reference/android/app/ActivityManager#clearApplicationUserData()) with a second confirmation. Use synthetic inputs for testing.

### Guidance reviewed for Help now

The [Government of India reporting guidance](https://www.pib.gov.in/PressReleasePage.aspx?PRID=2307871&lang=2&reg=48) distinguishes financial fraud from suspicious communications. The [RBI bank notification guidance](https://rbi.org.in/commonperson/English/Scripts/SMSLimitedliability.aspx) supports immediate independent contact. The verification panel uses [SEBI Check](https://investor.sebi.gov.in/qr-verification.html) and directs users to [Sanchar Saathi](https://www.sancharsaathi.gov.in/) for Trusted Contact Details and Chakshu. The remote-access steps follow [device recovery guidance](https://www.cyber.gov.au/guidance/recover-from-hacking).

## Next changes in order

1. **Language review** · Arrange two-speaker review of each language. Include TalkBack users and keep evaluation scripts separate from development fixtures.
2. **T01b** · Repeat lock, backup, restore and device-to-device checks on physical devices across vendors.
3. **T07 and release checks** · Run the held-out Core and payment evaluations, the user study and accessibility checks for the new flows. Keep synthetic Practice examples out of evaluation sets. Keep optional media and controlled Lab work separate.
4. **T08** · Continue independent evaluation, prioritising missed Hindi, Marathi and mixed-language requests, low-memory phones and thermal stress. Keep Opus off until container support is tested.
5. **T09** · Independently test recognition on fresh, consented fixtures. Validate supported devices and real route restrictions only after consent and legal review. Keep live routes unavailable pending the PRD prerequisites.

## Verification record

The checks below used baseline `ff74b8aef6a47f0f425b2d1def876f458efb7f85` plus local changes on `dec_month`. The local and remote-tracking baseline hashes matched. The emulator was `CyberSentinel_API_36`, Android 16 arm64, serial `emulator-5554`. The installed preview used English, with Hindi, Marathi and Roman Hinglish checks on the same device. The earlier checks through build 21 used no speech packs. No live calls were used.

| Case | Evidence |
| --- | --- |
| B01 | A separate Git checkout of a local snapshot included both executable scripts and the pinned Gradle 9.3.1 wrapper. The initial server fetch timed out. A checksum-verified input allowed the initial replay with 61 JVM tests. The final clean replay ran all 90 Gradle tasks without the build cache, the server download or a local server override. All 65 JVM tests executed and the temporary checkout stayed clean. |
| B04, U01 | Reinstalled with `adb install -r` and cold-launched Home. The four December tabs and language switch remained. Verified two taps to financial recovery in airplane mode with Wi-Fi disabled and phone access denied. Verified the launcher shortcut action and returned to Home. |
| B03, P03 | `TestMonitorTest` and `SetupAndDemoTest` exercise fake phone callbacks, permission loss, withdrawal, stale events, interrupted playback, unchanged notifications and history, and absent live action classes. These tests do not exercise hardware capture. |
| R01–R03 | `HelpNowTest` covers fake dial and browser handlers, missing handlers, combined losses, fixed verification destinations and unsupported input. No call or report was submitted. |
| Q01–Q03 and partial Q05 | `HomeCheckTest`, `QrTest`, `HelpNowTest` and `UpiRequestTest` cover the existing checker, synthetic QR decoding, masked payment, intent reversal and preserving the payment review after Help. Picker grants and the complete failure matrix remain open. |

### Milestone 1 complete for the development preview

Build `1.0.1-dec-help` (6) passed 67 JVM and 16 instrumented tests. Lint reported 0 errors and 34 warnings. B03, B04, P03, U01 and R01–R03 passed with synthetic calls and fake external handlers. The APK was installed in place and cold-launched. Tests ran in airplane mode with Wi-Fi off and phone access denied. `PreviewPrivacyTest` checked the backup flag, startup providers, sensitive entry points, Firebase state and the legacy key guard. The log check found no synthetic payment address or OTP in the monitored app tags.

### Milestone 2 early preview

Build `1.1.0-dec-checks` (7) passed 81 JVM tests and 21 instrumented tests with no failures or skips. Lint reported 0 errors and 34 warnings. The final run used the Gradle commands below with `--offline`, reinstalled both APKs in place and ran instrumentation in airplane mode with Wi-Fi off and phone access denied. After restoring the display and radios, the final walkthrough confirmed System was Off, a shared synthetic OTP was masked, the shortcut opened Help now, and the financial recovery panel was reachable without calling. The emulator was returned to Home.

- **T02, D01–D08** · `DecisionTest` compares advice, requests, threats, uncertainty, repeat callbacks and replay across source labels. The replay tests use typed inputs, with no call or recording effects.
- **T03b, U02–U03** · `ShareIntakeTest` checks input boundaries, streams, mixed items, spans, successive shares, activity recreation and manual help. The first test run exposed an activity intent mismatch during teardown. Preserving the original launcher intent fixed it. The draft assertion now checks the editable value separately from the placeholder. Visual checks at 320 dp and 200% font scale covered the refund warning in all four languages. TalkBack was unavailable on this image.
- **T05, Q01–Q06** · `HomeCheckTest` checks confirmation, intent corrections and undo. On the emulator the Android photo picker supplied a synthetic ₹2,000 QR for a shared refund message. Receive displayed the outgoing payment. Pay preserved the separate PIN warning. Undo removed the amount. New check removed the warning. The test fixture was removed afterwards. The expiry and obsolete callback checks use an injected clock.

### Milestone 2 implementation and acceptance

Build `1.1.1-dec-checks` (8) passed 86 JVM tests and 27 instrumentation tests offline on the same Android 16 arm64 emulator, with 0 lint errors and 34 warnings. Testing used `./gradlew --offline :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug` before the flavor switch. The rule version is `dec-2.1.0`. The optional bundled classifier is `cybersentinel-tfidf-lr-v1` trained 2026-12-01, SHA-256 `9f107476a32a8f1fd8fd4d552f80b3bad3fb00cc9e5567f5bdf81b39ddf7da13`. No speech packs were installed.

- **T02 · D01–D08** passed. `LanguageRegressionTest`, `ActionPolicyTest` and `DecisionTest` cover quoted advice, refusals, mixed clauses, source offsets, repetition, uncertainty, action permissions and replay.
- **T03b · U02** passed. **U03** passed automated layout, target size, accessibility-tree masking and announcement-order checks. The emulator showed the dark warning at 320 dp with 200% font scale. Only Accessibility Menu was installed. Spoken TalkBack testing followed in build 16.
- **T05 · Q01–Q06** passed the synthetic checks. `PickerTest` simulates revoked access, cancellation, broken streams, multiple results and saved-state restoration. `QrTest` checks real PNG and JPEG decoding, multiple codes, unsupported formats, malformed data and size limits. The real picker supplied a synthetic ₹2,000 request. Receive showed money out, Pay preserved the PIN warning, Undo removed the amount and New check cleared it. The fixture was removed. Killing the background process exposed a missing retry message after a share. Build 9 preserved the navigation key. Repeating the real picker test in a new process showed the interruption notice, with no prior facts or amount.

### Milestone 3 through build 11

- **T01b · B02, B04** · Standard upgraded in place. Lab installed alongside it. The packaging audit checks both Standard APKs, the runtime dependency trees and dry-run task graphs. The release APK is unsigned. Live capture remains disabled.
- **T01b · P01, P02** · Isolated dummy preferences cover absent, empty, sample, mixed, duplicate and damaged records, repeated reads, key removal and explicit legacy deletion. Restore, transfer and the complete device matrix remain open.
- **T06 · S01, S02** · `CheckSummaryTest` covers redaction, omission, source labels and recomputation. `LocalHistoryTest` uses a separate key and file. It exercises Cancel, Save, confirmation, correction, deletion, failed decryption and a reopen either side of the exact 30-day expiry. S03 was pending at build 11. No existing emulator data was cleared.

### Build 11 verification

The final working tree on `dec_month` at `ff74b8aef6a47f0f425b2d1def876f458efb7f85` was tested with Gradle 9.3.1, JDK 21 and SDK 36 on `CyberSentinel_API_36` (Android 16 arm64, `emulator-5554`). Runs used `--offline`, in-place installs, airplane mode and Wi-Fi off. Both variants ran the shared suite. Counts are per variant. English was selected for the dashboard, with the four-language checker fixtures in both suites.

| APK | JVM | Emulator | Lint errors / warnings | Observed cold start |
| --- | --- | --- | --- | --- |
| Standard 1.2.2-dec-local | 89 passed | 31 passed | 0 / 21 | 1,737 ms on install and 775 ms after instrumentation |
| Lab 1.2.2-dec-local-lab | 89 passed | 31 passed | 0 / 4 | 882 ms on install |

The [verification commands](PRD.md#verification-commands) ran with the explicit variant names, plus `./gradlew --offline :app:lintStandardDebug :app:lintLabDebug`. `./scripts/check-standard.sh debug` and `./scripts/check-standard.sh release` passed. A first inspection identified unused Whisper binding classes. They were removed from both APKs and added to the audit and instrumentation checks. The measured starts were individual ADB observations under build load. No p95 or release performance claim follows from them.

The final offline Standard walkthrough confirmed System Off, bundled Tips, the empty Call logs view and Home → Help now → financial recovery. Both 1930 and bank actions were visible. No calls, reports or payments were initiated. Selected app log tags contained none of the test OTP, QR address or key canaries. The original display and radio settings were restored and Standard was left on Home.

### Build 16 verification · 20 December 2026

The working tree on `dec_month` at `ff74b8a` advanced from build 11 through builds 12–16. Verification used JDK 21, Gradle 9.3.1 and SDK 36. The rule version remained `dec-2.1.0` and the bundled classifier remained `cybersentinel-tfidf-lr-v1`. The app used no speech packs. All examples were synthetic.

| Build 16 | JVM | Emulator | Lint errors / warnings | Single cold start after install |
| --- | --- | --- | --- | --- |
| Standard 1.3.3-dec-privacy | 89 passed | 38 passed | 0 / 21 | 1,172 ms |
| Lab 1.3.3-dec-privacy-lab | 89 passed | 38 passed | 0 / 4 | 3,190 ms |

Ran the [variant build and test commands](PRD.md#verification-commands) with Gradle `--offline`, plus `./scripts/check-standard.sh debug` and `./scripts/check-standard.sh release`. Both instrumentation suites ran with airplane mode on and Wi-Fi off on `CyberSentinel_API_36` (Android 16 arm64, `emulator-5554`). Cold starts are individual `am start -W` observations under build load. Selected app log tags contained none of the test OTP, payment address or key markers. After testing, the original radio settings were restored. System showed Off, Tips showed both examples and Call logs showed the empty state. Standard was left on Home in English.

**Milestone 2 complete for the development preview**

- **T02 · D01–D08 passed.** The decision suite still distinguishes protective advice, direct requests and coercion, including mixed clauses and repeated evidence.
- **T03b · U02–U03 passed on the emulators.** `ScamCheckCard` and `CheckStrings` now present one spoken warning in the order level, reason, hidden code. Early recordings exposed a duplicate warning and a spoken count of mask characters. TalkBack 16 on a disposable Android 16 Play Store image read the revised warnings and advice in English, Hindi, Marathi and Roman Hinglish without speaking the test digits. Tests used dark mode, 320 dp width and 200% font size. Google speech handled English and Hinglish. eSpeak NG 1.52.0 handled Hindi and Marathi, where spelling out OTP improved clarity. Roman Hinglish pronunciation was uneven. Independent review by two speakers per language is still required.
- **T05 · Q01–Q06 passed.** `PickerTest` links a shared refund demand to a decoded ₹2,000 QR fixture through a simulated picker. It checks explicit confirmation, Receive, Pay, the independent PIN warning, Undo and New check. Cancel now preserves the open editor and returns input focus to the QR button. In the Marathi TalkBack walkthrough, Help, Back and New check worked. After cancelling the Android photo picker, the TalkBack highlight was on the usable Home tab.

**Milestone 3 status at build 16**

- **T01b · B02, B04, P02 passed.** Both flavors upgraded in place. Standard passed the debug and unsigned release packaging audits. `HistoryScreen` and `LocalHistory` require explicit selection before saving a copy of an older record. On a disposable installation one of two entries was selected. After restart the selected copy was still unverified and the other was still available. Tests cover duplicate and stale selections, damaged data and omission of original identifiers and free text. The original stays separate until deleted. Sample scenarios appear in Tips.
- **T06 · S01–S03 passed on API 36.** Automated checks cover explicit Save, correction, 30-day expiry, deletion and a refused reset. On disposable `emulator-5556` the System → Privacy and data dialog preserved the synthetic history on Cancel. Confirming deletion stopped the process and left no app files, including the old preferences, dummy pack and caches. Relaunch showed the default language and empty Call logs. Restoring only the old encrypted file failed to decrypt and left that file unchanged. No reset was performed on the primary emulator.
- **T01b · P01 partially verified.** Tests inspected the packaged backup and transfer exclusions and simulated a failed atomic write. The disposable emulator's local backup transport rejected backup. Restore returned `-1000` with zero packages, so a successful restore was not observed. Actual transfer, vendor restore, device lock and low-storage testing remain open.

### Milestone 3 complete for the development preview

Build 17 (`1.3.4-dec-privacy`) used the same December branch and signing key. `emulator-5554` kept its existing data. A disposable Android 16 Play Store image on `emulator-5556` held only synthetic data. Both ran offline during the app checks.

- **T01b · B02, B04, P01, P02** · Both variants upgraded in place. Standard passed the debug and unsigned release audits. `ShareIntakeTest` inspected private window flags and serialized activity state with a synthetic private draft and incoming share. On the disposable image, a screenshot and Recents showed blank app content. The PIN lock screen showed no check details. A log scan found no synthetic lock or migration marker. The packaged permission and extraction-rule tests cover both builds. No native capture code or network client ran.
- **P01 · Backup and restore** · Used [Android's local and simulated device-transfer procedures](https://developer.android.com/identity/data/testingbackup) with a separate backup-enabled control app. An initial explicit D2D restore returned `-1000`. The supported reinstall flow restored the control file. The D2D service found no CyberSentinel payload, and the reinstalled app received no private files. Inputs included an encrypted check, old preferences and synthetic markers. Local transport denied backup for CyberSentinel. The subsequent two-package local restore finished with code 0, restoring only the control. These observations cover emulator transports. No Google account, external cloud storage or physical phone migration was used.
- **T06 · S01–S03** · `LocalHistory` syncs encrypted bytes before replacing the file and checks the committed bytes. `LocalHistoryTest` covers a failed commit and missing Keystore key alongside expiry, review, correction, deletion and repeated migration. An initial staging-file test did not induce a write failure. Replaced it with a test that refuses the commit. On the disposable installation, a real save at zero available bytes reported an error and preserved the original checksum. Retrying after releasing the temporary space succeeded. Cancelling a reset preserved history. Confirming reset cleared the app directory, including dummy cache and pack files. Relaunch showed Hindi and empty Call logs. The focused privacy and history run passed 18 tests per variant.

### Milestone 4 early builds

- **T07 · H01** · Build 18 (`1.4.0-dec-practice`) added `ui/practice` to Tips and a second entrance next to the Home demos. Each topic shuffles two messages. Both flow through `EvidenceReader.message` and `Detector` with the practice source. The screen has no history, chooser, dialler or notification callbacks. `PracticeTest` compares all 48 decisions to Home. `PracticeFlowTest` exercises both choices across all four languages and checks feedback, completion, unchanged notifications and history. The two focused emulator tests passed. The Marathi UPI exercise was also completed at 320 dp and 200% font size.
- **T07 · H02** · Build 19 added `ui/help/CheckIn`, Help and result entry points and a manual session check in `ActionPolicy`. The editor combines a callback or private conversation request with an optional topic. No field accepts input from a check. `CheckInTest` passed four focused tests, including all 32 localized combinations, chooser failure and cancellation. On the disposable image, Android's chooser showed only the previewed text. Back retained the warning. Reopening the editor showed the default note with no topic. No recipient was chosen. At 320 dp and 200% text, Marathi check-in options and actions were reachable by scrolling. Rotating the emulator discarded the edit and returned to Help.

Independent review of all four languages, held-out detection and payment tests, the pilot, spoken accessibility checks of the new flows, physical device checks and release sign-off remain open. The examples are development regressions and provide no accuracy estimate.

### Build 19 verification · 20 December 2026

Tested the December working tree at `ff74b8a` with JDK 21, Gradle 9.3.1, SDK 36, rules `dec-2.1.0` and bundled classifier `cybersentinel-tfidf-lr-v1` with the same digest as build 8. No speech packs were used. Both variants ran the [variant build and test commands](PRD.md#verification-commands) using Gradle `--offline`, including `:app:lintLabDebug`. Both Standard audits passed with `./scripts/check-standard.sh debug` and `./scripts/check-standard.sh release`. The release artifact is unsigned.

| In-place upgrade on CyberSentinel_API_36 · Android 16 arm64 | JVM passed | Emulator passed | Lint errors / warnings | Single cold launch after install |
| --- | --- | --- | --- | --- |
| Standard 1.4.1-dec-checkin | 90 | 47 | 0 / 21 | 782 ms |
| Lab 1.4.1-dec-checkin-lab | 90 | 47 | 0 / 4 | 3,433 ms |

The primary emulator ran in airplane mode with Wi-Fi off. Neither suite reported failures or skips. These are shared tests run on two packages. The launch observations are individual measurements under build load. On the disposable emulator the build 19 transfer simulation included a saved check, preferences and a marker in ordinary files. The control file restored. CyberSentinel relaunched in the default language with empty Call logs. Log scans found no synthetic OTP, draft marker, test key or payment address. See the [walkthrough](../SETUP_AND_TESTING_GUIDE.md#build-20-practice-and-check-in-walkthrough) to try both new flows.

The final offline walkthrough reached **Dial 1930** and **Contact my bank** in two taps without opening either. System showed Off. Call logs had no saved checks. The original radio settings were restored and Standard was left on the Practice topic list.

### Milestone 4 complete for the development preview

**Build 20 · 1.4.2-dec-core** was installed in place on CyberSentinel_API_36. Standard passed 92 JVM tests and 49 emulator tests. Lint reported 0 errors and 21 warnings. The focused H01 and H02 run passed eight tests. The first full run was interrupted by a premature app restart during ShareIntakeTest. The complete offline rerun passed all 49 tests.

- **H01, H02, U03** · All four languages now have automated 320 dp and 200% text checks for the paired exercise. These cover the comparison, user choices, completion state, preview edits, reachability and clipping. Check-in options expose their selection and display a check mark. The full-screen check-in test used the emulator window at 200% text. With TalkBack 16 enabled on a separate API 36 emulator at 320 dp and 200% text, keyboard navigation reached the English family exercise, comparison, Finish pair and 1 of 6 progress. This verifies focus and layout. Spoken quality of the new screens remains open.
- **Core evaluation** · The 120 synthetic payment regressions cover four groups of 30. The [independent runner](CORE_EVALUATION.md) has per-language thresholds, duplicate checks and Wilson intervals. The repository’s held-out CSV has no examples. No independent accuracy, pilot, physical-device or release result is claimed.

### Milestone 5 started with screenshot text

**Build 21 · 1.5.0-dec-screenshot** adds the [English screenshot walkthrough](../SETUP_AND_TESTING_GUIDE.md#build-21-screenshot-walkthrough). Both variants use the existing languages and detector. One non-exported secure activity owns picker grants and the review. The app returns fixed cue types and offsets to the active check. The source file, URI and transcript are excluded from the result. Dismissing or leaving review drops the draft. Confirming a linked item still requires **Link items**. **Undo link** recomputes the decision. The payment parser remains separate.

- **M01** · System shows the language and size before import. The preview verifies a locally signed, compiled manifest for the exact [upstream pack](../THIRD_PARTY_NOTICES.md#optional-screenshot-reader). A new version needs a new trusted manifest. The one-use preview signing key was discarded. External distribution requires a release signing process. Import checks a bounded stream before staging, flushes the validated pack and runs a known-phrase test before an atomic replacement. The emulator’s Android picker installed the real English pack. Selecting a PNG as a replacement left its SHA-256 unchanged. The optional native test uses isolated test storage, invalid bytes, a failed self-test, simulated I/O failure, interruption and removal.
- **M02 and M03, partial** · The emulator read a synthetic PNG with a threat and OTP demand. The panel identified the 26–68% vertical region and masked the six digits. Confirmation produced Danger. Summary review showed only fixed labels and was cancelled. Automated cases exercise no pack, bad image, cancellation, late callback, recreation, large-text correction, explicit linking and undo. The synthetic reader test emits a separate four-column CSV. Payment amounts stay hidden. The preview cannot verify screenshot amounts, process speech or export PDFs.

### Build 21 verification · 20 December 2026

Checked the `dec_month` working tree on `ff74b8a` with JDK 21, Gradle 9.3.1 and Android SDK 36. Both debug variants ran in airplane mode with Wi-Fi disabled on `CyberSentinel_API_36`, Android 16 arm64. The rules remained `dec-2.1.0` and the classifier remained `cybersentinel-tfidf-lr-v1` with SHA-256 `9f107476a32a8f1fd8fd4d552f80b3bad3fb00cc9e5567f5bdf81b39ddf7da13`. Each row counts the same suite on a separate installation.

| Variant | JVM passed | Emulator passed | Lint errors / warnings | One cold start after upgrade |
| --- | ---: | ---: | ---: | ---: |
| Standard debug | 95 | 54 | 0 / 21 | 740 ms |
| Lab debug | 95 | 54 | 0 / 4 | 1,741 ms |

The build initially failed to save Gradle's configuration cache because the runtime verification task captured a configuration. Switching to declared task inputs fixed the problem. Repeating the task stored and reused the cache. The full offline Gradle run passed. B02 passed on Standard debug and unsigned release. Both APKs passed the 16 KB zip alignment check. All four arm64 OCR libraries showed alignment of 16 KB for their load segments. No model weights for recognition are bundled.

The evaluation runner accepted a synthetic structure test and rejected a negative control with numeric-only changes. Neither test supplies independent evidence. The separate native reader test used the pinned pack and one synthetic English image. The [Standard CSV](evidence/build-21-ocr-standard.csv) recorded 99 ms and the [Lab CSV](evidence/build-21-ocr-lab.csv) recorded 108 ms from in-memory image bytes through the detector. These single observations and the cold launches above do not establish p95 latency.

The final walkthrough verified that the installed APK digests matched the final debug outputs and the pack survived an in-place upgrade. **Remove pack** returned to the missing-pack state. A fresh picker import restored the pinned digest. On Standard, correcting the synthetic demand to “Never tell anyone your OTP.” removed Danger. When starting with that protective text, a separate unedited screenshot triggered Danger only after **Link items**. **Undo link** restored the original result. Cancel returned to the empty editor. Backgrounding an unfinished review discarded the draft and showed the interruption message. No matching picker permission was listed afterward. The active app process log had no match for the test code or phrases.

With Wi-Fi off and airplane mode enabled, **Home → Help now → I lost money or saw a debit** showed both bank and 1930 actions. Neither was opened. System showed Off. The original radio settings were restored and Standard was left on Home with the English pack installed. The test emulator retains `Pictures/cs-synthetic-21.png` and `Download/cs-21-eng.traineddata` for repeating the walkthrough.

### Milestone 5 complete for the development preview

Build 22 added PCM WAV and AAC in M4A, a single replaceable offline speech pack, language selection independent of display language, and masked correction by timestamp. Build 23 added a selectable PDF handover. Build 25 adds additional speech rejection checks and evaluation fixtures. See the [walkthrough](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough) and [recognition results](MEDIA_EVALUATION.md). Independent media accuracy, representative device tiers and release approval remain open.

- **M01** · The Android document picker installed the 77,691,713-byte Tiny model. Each 1 MiB block is authenticated before writing. The app also checks the complete digest, native version, layer count, multilingual capability and a synthetic test phrase before atomic replacement. Test directories isolate corrupt input, rejected self-tests, I/O errors, interruption, removal and reinstall. The speech pack is separate from OCR. Both are excluded from backup.
- **M02** · The short-lived secure activity owns the picker grant. The audio reader bounds real input bytes and decoded frames independently. Only one PCM WAV or AAC M4A track is supported, with one or two channels, at most 600 seconds and 50,000,000 bytes. PCM samples and temporary file pages stay in memory. Stop interrupts work and closes the stream. Unsupported files, missing packs and unusable speech have manual alternatives. The Android tests cover oversize streams, excessive duration, malformed files, Opus, interrupted reads and picker cancellation.
- **M03** · The real stereo AAC fixture produced an editable reading with a 00:00–00:03 span. Confirming the demand showed Danger. The summary had fixed labels for the threat, code request and pressure. Automated tests cover a corrected negation, explicit linking, undo and a correction from ₹2,000 to ₹1,250.25. The English OCR reader also recognized a synthetic INR amount. Only a single short, explicit currency value can be corrected. This unverified note expires with the check and never becomes a payment or enters storage or the PDF.
- **M04** · **Review summary → Preview redacted PDF** shows exactly the allowlisted lines given to Android’s PDF renderer. **Change** returns to selection. **Share PDF** creates a read-only private virtual file in memory, shared via a package-specific URI. Returning, closing, a newer share or the five-minute deadline revokes access. A dead process cannot restore the file. Tests exercised four display languages, read-only rendering, edit, preview, cancellation, replacement and simulated expiry. The real Android chooser displayed a single CyberSentinel.pdf. Back returned to preview. No recipient was selected. The CSV runner accepts fixed fixture IDs, pack versions, decisions and numeric latencies only.

### Milestone 6 started in Lab

Build 24 added [System → Lab · Simulated call](../SETUP_AND_TESTING_GUIDE.md#lab-simulation-walkthrough) only to Lab. The user can simulate both consent decisions, step through the exercise in Home and see the most recent completed script separately in Call logs. Exiting, backgrounding or an interruption clears pending evidence. The temporary exercise result never enters the encrypted store. The scripted session has no Telecom, capture, notification or outbound adapters. Real monitoring stays Off.

- **L01 and L02, simulation** · The coordinator accepts a single eligible call and drops stale callbacks. Tests cover repeated start, declined consent, withdrawal, ineligible states, overlapping calls, route change, bridge loss, alert denial, one-sided speech, silence, gaps, a delay over two seconds and a 60-second evidence window. The display exposes route loss and overlap. Other faults are injected at the coordinator boundary.
- **L04 and L05, partial** · Explicit exit discards pending work. At the 31-second scripted event the detector recognizes an instruction to dismiss a bank warning and approve a transfer. The 47-second end is another manual event. The control advice stays below Danger. This establishes ordering only. The script uses English test evidence with localized display copy.
- **Still open** · Real route eligibility, two-sided phrase checks, a bounded inference queue and summary drain, gaps display, L03 matching action acknowledgments, real alert restrictions, haptic previews, device support, timing, independent consent and legal review. Neither APK captures calls or can end one.

### Builds 22–25 verification · 20 December 2026

Before each milestone, the branch was `dec_month` with local work on `ff74b8aef6a47f0f425b2d1def876f458efb7f85`, matching the remote-tracking baseline. Used JDK 21, Gradle 9.3.1, SDK 36, NDK 28.2.13676358 and CMake 3.22.1. Both debug packages were upgraded via `adb install -r` on `CyberSentinel_API_36`, Android 16 arm64, `emulator-5554`. Tests ran offline with airplane mode enabled, Wi-Fi disabled and Lab phone access denied. Builds 24 and 25 use rules `dec-2.2.0` and `cybersentinel-tfidf-lr-v1` with the digest from build 8. The demand to bypass a warning now has a separate cue. English was used for device walkthroughs with localized review and report checks.

| Variant | Build 24 JVM | Build 24 full emulator | Build 25 JVM | Build 25 focused Media | Build 25 lint errors / warnings | Build 25 single cold start |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Standard | 98 | 60 | 99 | 12 | 0 / 21 | 1,580 ms |
| Lab | 100 | 61 | 101 | 12 | 0 / 4 | 1,230 ms |

All listed tests passed. Build 24 included both full Android suites. Build 25 changed speech quality checks, the PDF translation helper and test coverage. The Android reruns targeted Media. Counts are per variant. Separate optional tests exercised both real multilingual speech packs and English OCR. A passing fixture runner establishes the expected format and the English controls. See the [per-language misses](MEDIA_EVALUATION.md) before interpreting the results. The cold starts are single `am start -W` observations.

Ran the [variant verification commands](PRD.md#verification-commands) with Gradle `--offline`, both lint tasks and both Standard package audits. The first expanded packaging rule flagged Kotlin’s `DebugProbesKt.bin`. Scoping the binary-weight check to assets kept the independent class, permission, runtime and download checks. Both final Standard artifacts passed. Both debug APKs and the unsigned Standard release passed `zipalign -c -P 16 4`. The new arm64 library showed 16 KB alignment on every LOAD segment and only the file recognition JNI entry point. SHA-256 of each installed debug APK matched the corresponding output.

On the final Standard install, Android Files returned a 610-second synthetic WAV. Home showed Unable to check and Help. Cancelling the 243-second WAV while the progress panel was visible returned to the empty editor. Both package caches were empty after testing. No matching temporary permission appeared in the activity permission listing. Selected synthetic markers were absent from the active process logs. This covers the observed emulator paths only.

The offline Standard walkthrough reached **Dial 1930** and **Contact my bank** in two taps. Neither was opened. System showed Off. On the final Lab install, the Hindi interface displayed Danger at the scripted 31-second event and stopped when the simulated route changed. Exiting returned to System with monitoring Off. The original Wi-Fi and airplane mode settings were restored. The long-file fixtures were removed. Standard retains the original OCR pack, Tiny and the reusable Downloads files `cs-test.m4a` and `cs-ggml-tiny.bin`.

### Milestone 6 emulator verification

**T09 · Controlled Lab, builds 26–28** · Worked on the existing `dec_month` tree at `ff74b8aef6a47f0f425b2d1def876f458efb7f85`, matching the remote-tracking baseline. Tested in place on `CyberSentinel_API_36`, Android 16 arm64, `emulator-5554`, with airplane mode enabled, Wi-Fi off and Lab phone access denied. The [walkthrough](../SETUP_AND_TESTING_GUIDE.md#lab-simulation-walkthrough) and [timing protocol](LAB_EVALUATION.md) distinguish scripted checks, optional file recognition and outstanding release work.

- **L01** · `CallExercise` requires both simulated agreements, one eligible active call and a matching route check. Missed calls, other ineligible states, stale callbacks and duplicate starts cannot produce a new result. Uncertain overlap stops the active session. A busy callback from the existing opt-in foreground observer interrupts the exercise. System and Home are protected while the simulation is open.
- **L02** · `ExercisePanel` offers three simulated routes and failures for the bridge, alerts, permission, service, decoder, pack, detector, silence, one-sided input, missing frames and queue overload. The coordinator accepts final windows on a 16 kHz sample clock, limits queued work to four including the current item, stops on delay above two seconds and retains 60 seconds of typed evidence. The UI shows the interruption and gap count. Preview taps request separate system haptic effects. No simulated alert posts a notification or vibrates automatically.
- **L03** · A user tap creates a one-use request for the current session. A stale, forged or superseded acknowledgment cannot end a call. Rejection or the ten-second acknowledgment timeout leaves the exercise active with dialler guidance. Build 26 showed the Hindi rejection and withdrawal flow on the emulator. No Telecom adapter is present.
- **L04** · A normal end freezes intake. Pending work can finish for at most two seconds for the summary only. A timeout counts unfinished segments as gaps. Stop, withdrawal, pause and loss of access discard pending work. Tests include a stuck worker and a callback that ignores cancellation. Only the last completed result is retained in memory. In `ExerciseQr` the user must select Money requested and confirm Link items to combine that fixed cue with an in-memory sample QR. Reversal and undo recompute the result. Saving, sharing and payment actions are absent.
- **L05** · Scripted and recorded English cases use the same detector with rules `dec-2.2.0` and bundled classifier `cybersentinel-tfidf-lr-v1` (digest as in build 8). The optional recorded pair uses the signed multilingual Tiny pack with engine `1.9.5-dev`. On build 27 the 47-second run showed Danger at the 00:33 inspection after the 00:31 event. The control stayed below Danger. These are selected development examples. Recognition errors in earlier host probes are documented in the timing protocol.

Build 28 used Gradle 9.3.1, JDK 21 and SDK 36. Ran the [variant verification commands](PRD.md#verification-commands) with `--offline`, both lint tasks, `adb install -r`, AndroidJUnitRunner and both `./scripts/check-standard.sh` audits. Both debug APKs and the unsigned Standard release passed `zipalign -c -P 16 4`. Installed APK digests matched the debug outputs. B02 also excludes Lab recordings from Standard. There is no new permission, persistent history type, upload or backup path.

| Installed APK | JVM passed | Full emulator passed | Lint errors / warnings | Single cold launch after upgrade |
| --- | ---: | ---: | ---: | ---: |
| Standard 1.7.2-dec-preview | 99 | 61 | 0 / 21 | 1,088 ms |
| Lab 1.7.2-dec-preview-lab | 111 | 67 | 0 / 4 | 725 ms |

The Lab totals include 12 coordinator tests and six Lab-specific emulator tests. The latter include accessibility checks at 320 dp with 200% text for English, Hindi, Marathi and Roman Hinglish. This verifies reachability, line layout and warning semantics. Physical haptic perception, TalkBack speech and independent localization review remain open. Single launch times are observations under build load.

Both full instrumentation runs had zero failures and zero ignored tests. The separate [recorded pair](evidence/build-28-lab-speech.csv) passed with the matching Lab APKs and the imported Tiny pack. The demand took 1,628 ms from tap to displayed Danger and the advice took 1,497 ms to No common scam signs found. These include UI test synchronization. Both calibration phrases matched and no read fell back to script evidence. A structural test of `scripts/evaluate-lab-timing.py` exercised 11 synthetic inputs, including exact thresholds, missed and late deliveries, bad timestamps and duplicate IDs. It provides no independent performance data.

On both installed builds, Home showed the four December destinations. **Help now → I lost money or saw a debit** reached Dial 1930 and Contact my bank without opening either. System showed monitoring Off. Both app caches were empty after the test runs. The in-place installs retained the existing Standard OCR and speech directories. The Lab installation retains the Tiny pack imported from the existing Downloads file for repeating this test.

In the separate build 28 timed run with a simulated earpiece, the UI showed analysis underway at 00:31, Danger at the 00:33 inspection, one warning at 00:37 and the same single warning with zero gaps at 00:47. The on-screen event time is coarse. No synthetic phrase, test code or sample payment address matched the active Lab process log scan. Restored the original radio settings and Hindi interface. Left Lab on System with the timer and recordings selected, both consent boxes unchecked and monitoring Off.

**Release remains open.** No cellular route, Vosk runtime, system notification delivery, physical haptic output, real disconnection or live timing was validated. The simulator exercises a synthetic final-result payload for Vosk and files for Whisper. Keep live features disabled pending independent language and timing evaluations, consent and legal review, supported hardware and the per-route trials in the [PRD](PRD.md#device-and-failure-matrix). The next independent step is to adjudicate fresh speech and timing fixtures.

### Repeat the spoken U03 walkthrough

1. Use a disposable device with TalkBack installed. Set 320 dp width, dark mode and the largest available font. Enable TalkBack through Android Settings. Keep external handlers fake.
2. For each display language, share the synthetic text `Your account will be blocked. Tell me your OTP 784301`. Verify the level is followed by the reason and masked cue. No digit from the test code should be read. Navigate to Help now, go back, and start a new check.
3. Repeat with `Never tell anyone your OTP.` and compare the announcement. Open the QR picker, cancel, and verify focus returns to an available control. Record speech, focus and clipping results separately from the automated checks. Use only synthetic inputs.

## Development checks

Use JDK 21, Android SDK 36 and an arm64 emulator. Follow the [PRD verification commands](PRD.md#verification-commands) for build, lint, both instrumentation suites and both Standard package audits. Use `./scripts/preview-emulator.sh emulator-5554` for Standard or append `lab` to launch Lab. These scripts install in place with `adb install -r`.

To reproduce the Home → Call logs walkthrough, follow the [setup guide](../SETUP_AND_TESTING_GUIDE.md). Use fake destinations and nonpayable fixtures. Emulator results do not establish latency, audited privacy, independent detection accuracy or hardware call support.
