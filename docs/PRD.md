# CyberSentinel Android PRD

> For the proposed next release, see [Revision 5 · Call protection without Shizuku and production readiness](PRD_V5.md). This document retains the December baseline and regression cases.

| Field | Value |
| --- | --- |
| Document | Revision 4 · December development baseline · 19 December 2026 |
| Repository | `CyberSentinal` (repository spelling), Gradle root `ScamCallMonitor` |
| Development baseline | `dec_month` at `ff74b8aef6a47f0f425b2d1def876f458efb7f85` plus the December working-tree changes described below |
| Current module | `:app` · `com.example.scamcallmonitor` · Kotlin, Compose, API 31 minimum, target 36, arm64-v8a |
| Baseline preview | `1.0.0-dec-dev` · version code 4 · `emulator-5554`, Android 16 |
| Local implementation | `1.13.0-dec-preview` · version code 38 · [All milestones and remaining gates](MILESTONE_AUDIT.md) |
| Delivery | Core 2.0 on the December dashboard, optional Media 2.1, controlled Live Lab |

Help people in India recognize a harmful request, pause before sharing a secret or paying, and take an independent next step. Make urgent help available with no prior setup, usable input or detection result. Keep the December language choices of English, Hindi and Marathi. Add Roman Hinglish for Core and evaluate input language independently of display language.

When a user expecting a refund selects a QR encoding a ₹2,000 payment request, explain that the request sends money and offer an independent check. Changing the expectation to Pay removes the direction warning while preserving any warning supported by other evidence.

## December dashboard

The preview column and initial test counts below describe the version code 4 baseline. See the [development plan](DEVELOPMENT_PLAN.md) for the current build.

Build all features on `dec_month` using the existing `MainActivity`, Saffron theme, language switch and four bottom tabs. Place new flows inside these destinations.

| Destination | In the current preview | Core destination for new work |
| --- | --- | --- |
| **Home** | Standby status, **Is this a scam?** card, last-alert card and demo playback. The checker handles pasted messages, pasted UPI payment links and one selected QR image. | Help now, independent verification and recovery, shared text, linked evidence, simple results and entry to summary review. |
| **Call logs** | December incident UI and legacy repository. Sample seeding and possible Firebase sync still exist in the code. | Reviewed local summaries, source labels, corrections, retention and deletion. Show a clear empty state. Label any history that the user reviews after migration. |
| **Tips** | December awareness and news sections. | Paired practice, reviewed awareness material and an offline news section with bundled content and optional reviewed external links. |
| **System** | December setup controls. Home no longer prompts for a bundle of sensitive permissions. Gemini call-audio activation is disabled in the preview. | Language, privacy and data controls. Show permission-by-permission setup and capability status for supported Lab functions. |

The preview verifies the four-tab launch and the initial payment interaction. The checker displays a masked payee and uses Pay, Receive and Unsure. Current coverage includes reversing the mismatch, handling a missing amount, rejecting a duplicate amount and reading synthetic QR images. The development build and lint completed with 61 JVM tests and 4 emulator tests passing, zero lint errors, 61 warnings and one hint. Demo scoring no longer saves an incident or triggers the real alert through the scorer. Full effect isolation, release packaging, migration and physical-device call behavior still need verification. The local preview had no Firebase configuration.

## Start here

See the [build 39 milestone audit](MILESTONE_AUDIT.md) for the current feature map, Android versions tested, observed failures and outstanding release evidence. The dashboard and repository map describe the original baseline.

Check the current branch, commit and working tree before each milestone. Reconcile newer December work and preserve local changes and emulator data. Resolve paths from the repository root.

1. Repeat **T09** using the [Lab simulation walkthrough](../SETUP_AND_TESTING_GUIDE.md#lab-simulation-walkthrough). Keep all live routes disabled pending consent, hardware and speech validation. Keep [Media accuracy, speech timing and device validation](MEDIA_EVALUATION.md) open. Keep **T07** release sign-off open for [independent language review and Core evaluation](CORE_EVALUATION.md). Repeat **T01b** on the physical device matrix. Retain the Milestone 1 walkthrough of Home → Help now → recovery and System showing monitoring Off or Setup needed. Use fake calls and external destinations while testing.
2. Use the [work plan](#work-plan) for dependencies and the [acceptance cases](#acceptance-cases) for the behavior to demonstrate. Extend existing tests where they miss a required regression.
3. Run the affected [verification commands](#verification-commands), reinstall the debug APK in place after each visible milestone and open the updated screen. Record the installed version, what to try and any [release gates](#release-gates) still pending.

This Markdown PRD is the implementation reference for the December project. The [original feature map](#original-feature-map) tracks the earlier 2.0 proposal. The [development plan](DEVELOPMENT_PLAN.md) provides a short overview.

## Release boundaries

| Track | Include | Exclude |
| --- | --- | --- |
| Standard APK · Core | December dashboard, Help now, paste and share, UPI and QR, linked evidence, offline verification guidance and recovery, opt-in local summaries, practice and a manual trusted-person note | Network permission, Firebase login or sync, Gemini, required model, call control and monitoring |
| Standard APK · Media | Core plus optional user-imported speech and OCR packs, selected files, PDF export | Background media scanning, recording calls, uploading files and automatic downloads |
| Live Lab APK | December dashboard, System diagnostics and the same decision engine for explicitly consented cellular test calls on supported devices and routes | Silent activation, universal support claims, automatic hang-up and real actions from a simulation |
| Research | Experiments with defined entry and exit criteria | Dependencies for Core or Media |

### Invariants for every change

- No sending call data to Gemini. A stored key never constitutes consent. Remove cloud activation from release builds. Review [provider terms][37] before reconsidering.
- Never initiate a transfer, follow an input URL, call automatically, file a report, or message a relative automatically. Only reviewed actions can invoke other apps after a tap.
- Do not request SMS, Call Log, notification-listener, contacts, usage-access or Accessibility Service access for Standard. Do not infer an OTP from [redacted notifications][36].
- Never write new raw secrets, recordings, user images or source messages to disk. No call details in logs, crash payloads, lock-screen notifications, recents, saved state, backups or device transfer.
- No blanket “Protected”, “Safe”, verified identity, AI-voice verdict or uncalibrated risk percentage. An unavailable detector must say what it could not check.
- Practice, demo and tests cannot trigger Telecom, write real incidents, send data or call a helpline. Use fake destinations and synthetic fixtures.
- Keep the GPL-3.0 project licence. Review dependency and weight licences, pin versions and digests, and update `THIRD_PARTY_NOTICES.md`. No required hosted service.

## Repository map

`K/` below expands to `app/src/main/java/com/example/scamcallmonitor/`. These are baseline paths. Search by symbol if files move.

| Location | Observed behavior and required change |
| --- | --- |
| `settings.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml` | Only `:app` exists. ZXing and Android test dependencies are wired. Scope scrcpy, native speech assets and Lab dependencies to the relevant variants. |
| `app/src/main/AndroidManifest.xml`, `K/ScamCallApplication.kt` | Network, call permissions, Shizuku, Firebase startup, services and receivers still need isolation. The preview sets `allowBackup=false`. Verify device-transfer exclusions separately. |
| `K/MainActivity.kt`, `K/ui/AppStrings.kt` | Four-tab dashboard with Standby at idle and no startup batch permission prompt. Keep the dashboard and build on the existing language resources. |
| `K/ui/HomeQuickCards.kt`, `K/ui/PaymentReview.kt`, `K/detection/{TextScamChecker,UpiRequest,QrReader}.kt` | Existing entry point, classifier and keyword rules, payment review, strict UPI parser and local QR picker. Integrate shared inputs, verification and session logic here. |
| `K/state/MonitorState.kt`, `K/ui/settings/SettingsScreen.kt` | Demo save and scorer alert paths are guarded. Preset outcomes and shared state remain. Put setup and readiness in System and verify simulation isolation across all effect paths. |
| `K/consumer/LiveAudioConsumer.kt` | Local transcription feeds monitor state and the offline scorer. Route local finals through the shared decision contract and handle failed enqueue, sample timing and shutdown. |
| `K/history/ScamHistoryRepository.kt`, `K/ui/history/HistoryScreen.kt`, `K/ai/GeminiApiKeyManager.kt` | Plain preferences, sample seeding on missing or corrupt JSON and a legacy key path. Use a migration that reads storage directly and is safe to repeat. |
| `K/ui/awareness/TipsScreen.kt`, `K/ui/awareness/LatestNewsSection.kt` | Use the existing Tips hierarchy for practice and the offline awareness/news experience. |
| `K/ai/GeminiSpeechEngine.kt`, `K/utils/AppLogger.kt`, `K/alerts/ScamAlertNotificationManager.kt` | Key in request URL, result logging and public alert details. Remove sensitive output at the source, including native and speech logs. |
| `K/stt/WhisperModelManager.kt`, `K/stt/VoskModelManager.kt`, `app/src/main/cpp/jni.c` | English assets, weak readiness checks and hard-coded English decoding. Verify actual load and language configuration. |
| `K/engine/LiveAudioCaptureEngine.kt`, `K/services/shell/ShellAudioPipeline.kt`, `K/services/monitor/LiveCallMonitorService.kt` | A pipe descriptor cannot prove usable audio. Move blocking setup and teardown off the main thread. |
| `K/services/call/InCallDetectionService.kt`, `K/services/call/ScamCallActionReceiver.kt` | A global current call can be targeted by stale actions. Validate the exact active session before every effect. |

## Work plan

The order below defines the development milestones. T03a and T04 work with manual choices so users can reach recovery before unified detection is ready. Core release requires T00 through T07 and the Core release gates.

| Milestone | Tasks and status | Depends on | Emulator demonstration and exit cases |
| --- | --- | --- | --- |
| 0 · December preview | T00 build and tests pass locally. T05 basic UPI/QR is implemented. | December checkout with current changes | Four tabs launch, Home checker retains its place, and changing Receive to Pay clears the mismatch. B01 passed with a local snapshot. Repeat after recording changes on the branch. |
| 1 · Setup and urgent help | T01a, T03a and T04 completed for the December preview. | Local T00 build | System capability states, a demo interrupted by a fake call and Help now with financial and remote-access choices. B03, P03, U01, R01–R03. |
| 2 · Decision and linked checks | T02, T03b and T05 complete for the preview. Spoken TalkBack checked in all four display languages. Independent language review remains a release gate. | T00, T03a and T04 for UI integration | Compare a phrase of protective advice with a coercive demand. Share text, link a QR, change intent, undo and start fresh. D01–D08, U02–U03, Q01–Q06. |
| 3 · Local history and privacy | T01b and T06 implemented for the emulator preview. Physical transfers and vendor restore checks remain release work. | T04–T05 for summary UI, T01b isolation for release | Review, cancel, save, correct and delete a summary in Call logs. Exercises cover legacy data and an offline startup. B02, P01–P02, S01–S03. |
| 4 · Practice and Core release | T07 development preview complete. The [independent gates](CORE_EVALUATION.md) and release sign-off remain open. | T02, T03–T04, and milestones 1–3 for release | Complete a matched scenario pair in Tips and preview a trusted-person check-in from Home. H01–H02 and Core gates. |
| 5 · Optional Media | T08 development preview complete. Recognition and release gates remain open. | T05–T06 and Core privacy checks | Import a synthetic file, correct the extracted evidence and preview a redacted export. M01–M04. |
| 6 · Controlled Lab | T09 emulator preview with scripted calls and optional recorded English fixtures. Live capture remains disabled. | T01, T02, T08 speech validation and supported hardware | Fake-call demonstration on the emulator. Consented physical-device tests supply the release evidence. L01–L05. OCR and PDF are independent. |

### First milestone handoff

1. Wire System's Off and Setup needed states and permission explanations to the December settings screen. Exercise consent withdrawal and a demo interrupted by a fake call.
2. Add Help now and the manual reason choices on Home. Route money loss from the first help panel straight to the recovery view. Exercise combined losses, no dialler and airplane mode.
3. Show independent verification from the same flow. Check that suspected phone numbers and links stay inert and that the current message and UPI/QR checks still work.
4. Run B03, B04, P03, U01 and R01–R03. Refresh the emulator and leave it on Home so the user can enter Help now and review System.

### T00 Build baseline

- [x] Restore executable Unix `gradlew`, preserve `gradlew.bat`, and keep the pinned Gradle 9.3.1 wrapper and distribution checksum in `gradle/wrapper/`.
- [x] Run the local debug build, JVM suite, lint and Android instrumentation. Use JDK 21 for Gradle with Java and Kotlin targeting 17. Use SDK 36, NDK 28.2.13676358 and CMake 3.22.1. The local native wrapper identifies the vendored Whisper 1.9.5 development base.
- [ ] Re-run B01 from a clean checkout once the current changes are recorded in Git. Include the wrapper and the preview script in that checkout. Update the setup guide and preview script when variant task names change.

### T01 Build separation and privacy

**T01a · December setup and demo isolation**

- [x] Start with monitoring Off. Persist a separate opt-in for supported test monitoring. On upgrade, require fresh consent before starting any new monitoring. A permission grant is one prerequisite. Stopping or revoking access clears readiness and pending work.
- [x] Group setup in System by purpose. Ask for a permission only when the user enables the matching supported feature. Describe the benefit, current state and one next step. Denial, a missing role or a lost bridge leaves Home and its manual tools usable. A connected bridge or granted phone permission alone never makes System Ready.
- [x] Use fake call states to verify that entering, leaving or interrupting a demo cannot invoke Telecom, show an actual call alert, save or sync a real incident, or leak demo state into the next call. Keep demo controls distinct from real-call actions.
- [x] Audit startup, transcript logs, crash details, notification previews, recents and live callbacks with dummy data. Confirm the Gemini call-audio guard and check existing Firebase, backup and legacy-key paths before any real-data testing.

**T01b · Standard and Lab packaging**

- [x] The flavors are `standard` and `lab`. Put common screens and logic in `app/src/main/`, experimental components in `app/src/lab/` and test doubles in test source sets. Keep the existing application ID for a compatible Standard upgrade. Give Lab a separate application ID suffix and resolve provider authorities from the variant.
- [x] Exclude Firebase login and sync, Gemini, Shizuku, scrcpy, capture services, AIDL bridge, Telecom actions, the OTP/SMS receiver and sensitive permissions from Standard. Validate the generated manifest, dependencies, assets and task graph. Use bundled Tips content for the no-network build.
- [x] Remove user data from logs, native prints and exception bodies. Hide sensitive previews and verify private data exclusion from cloud backup and device transfer. [Android backup documentation][32] · [API 36 emulator evidence and limits](DEVELOPMENT_PLAN.md#milestone-3-complete-for-the-development-preview)
- [x] On a compatible signed upgrade, disable cloud processing before reading legacy storage. Remove the legacy key at `gemini_config_prefs/gemini_api_key` and offer rotation advice without displaying it.
- [x] On the same package and signing identity, read `cybersentinel_threat_history/recorded_scam_incidents` defensively. Ignore known sample IDs `sample_courier_01` and `sample_kyc_02`. Mark remaining records unverified and offer review or deletion. Surface unreadable legacy data with a deletion option while leaving the original untouched during migration. Write only reviewed and redacted data to new storage. Make migration idempotent.

### T02 Decision contract

Extract an Android-independent Kotlin decision layer. A dedicated `:detector` module is an option if it simplifies sharing and tests. Reuse the December `TextScamChecker`, classifier, evidence helpers and offline scorer where their output fits the fact contract. Keep their regression coverage and treat model output as a supporting signal. Keep versioned rule data and typed payment fields, such as amount in paise. Return reason and action IDs for localization and effect checks at the app boundary.

```kotlin
enum class Source { MANUAL, TEXT, QR, OCR, RECORDING, LIVE, PRACTICE }
enum class Level { UNABLE, NO_CLEAR_WARNING, CAUTION, DANGER }
enum class Stage { HOOK, AUTHORITY, PRESSURE, ISOLATION, DEMAND }
enum class Expectation { PAY, RECEIVE, UNSURE }

data class Fact(
    val id: String, val itemId: String, val source: Source,
    val kind: String, val atMs: Long, val confirmed: Boolean,
    val maskedSpan: String?, val stage: Stage?
)

data class Decision(
    val level: Level, val reasonId: String, val actionIds: List<String>,
    val factIds: List<String>, val ruleIds: List<String>,
    val limitations: List<String>, val ruleVersion: String
)

interface Detector {
    fun evaluate(facts: List<Fact>, expectation: Expectation?,
                 nowMs: Long, ruleVersion: String): Decision
}
```

- [x] Normalize Latin and Devanagari digits, spelling variants, spacing and case. Preserve clause boundaries, negation and offsets. Keep raw input transient. Use reviewed fact kinds for role, pressure, isolation, request, outcome, protective advice and contradiction.
- [x] Use one coordinator per check with unique ID, source, revision and monotonic clock. Reject callbacks for a different ID or obsolete revision. Recompute from remaining evidence after edits. Do not accumulate the highest score forever.
- [x] Evaluate the following rules in order using independent, reliable facts. A faulty item adds a limitation. It cannot erase a warning justified by other confirmed items.

| Priority | Condition | Level and behavior |
| --- | --- | --- |
| 1 | Confirmed receive-versus-pay conflict, PIN demanded to receive money, or high-harm demand plus independent coercion or impersonation | `DANGER` with one imperative, reason and action |
| 2 | One direct sensitive demand, two distinct manipulation cues or a reviewed script match | `CAUTION` with a safe reply or clarifying question |
| 3 | No sufficient usable evidence because the input is unsupported, invalid or uncertain | `UNABLE` with limitation and manual help |
| 4 | Usable evidence with no actionable pattern | `NO_CLEAR_WARNING` with uncertainty, never a guarantee |

Deduplicate overlapping rules and repeated facts. Protective advice, quoted warnings and refusals cannot become demands. Evaluate later clauses independently. A classifier, number match, repeated token, partial transcript or unconfirmed OCR alone cannot cause Danger. Carry stage tags in any order. Decision IDs map to localized copy. A separate action policy checks mode, session, consent and user gesture.

### T03 Help and text

**T03a · Help now**

- [x] Place Help now on Home within the initial view and make it reachable from every result and a launcher shortcut. From cold start, a relevant safe action or the financial-loss route is visible within two taps, with optional permissions denied and the device offline.
- [x] Provide manual choices for code, money, screen access, secrecy or threats, and unsure. Show one reviewed reply and an independent check. “I already did it” opens recovery regardless of detection. Attribute manual reports to the user.

**T03b · Share and result**

- [x] Accept one `text/plain` item via Android share or deliberate paste. Route shares to the Home card in a new session, including when the app already runs. Accept up to 20,000 characters. Reject blank, unsupported and oversized inputs with a manual path. Render URLs, markup and numbers inert. Access clipboard content only on deliberate paste. Keep previews local. [Android sharing documentation][12]
- [x] Display a reason, a masked cue where available, the next action and an explicit limitation as needed. Simple mode shows one reason and up to two primary actions. Manual help remains reachable even if analysis fails.
- [x] Extend the existing language switch with Roman Hinglish. Localize critical strings for English, Hindi, Marathi and Hinglish independently of input language. Test TalkBack order and announcements, 320 dp width, 48 dp targets, dark theme, 200% and maximum font size. Communicate warning levels through text. [Compose accessibility guidance][11]

| Locale | Example for a PIN demand during a refund |
| --- | --- |
| English | Don’t enter your UPI PIN. You don’t need it to receive money. |
| Hindi | पैसे पाने के लिए UPI पिन की ज़रूरत नहीं है। पिन न डालें। |
| Marathi | पैसे मिळवण्यासाठी UPI पिनची गरज नाही. पिन टाकू नका. |
| Hinglish | Paise lene ke liye UPI PIN ki zaroorat nahi hai. PIN mat daaliye. |

### T04 Verify and recover

- [x] Keep independent verification and recovery inside the Home flow. For a bank, direct the user to its independently opened app, the number on the card or the official Trusted Contact Details service. For investments, provide SEBI Check for eligible intermediaries. For a relative or delivery, use a previously known contact or the original order. Only reviewed destinations can be opened after a tap. [Sanchar Saathi][16] · [SEBI Check][10]
- [x] Accept multiple exposures and allow the user to skip details. Keep every applicable urgent action visible, including when detection fails. Let the user act before gathering evidence. Describe next steps without promising reimbursement.

| Reported exposure | Required response in India |
| --- | --- |
| Financial fraud, money sent or unauthorised debit | Immediately offer **Dial 1930** via user-triggered `ACTION_DIAL` and **Contact my bank**. Show the number if no dialler exists. Offer the national portal and a reminder to gather the reference, amount and time. [National Cyber Crime Reporting Portal][17] · [1930 guidance][42] · [RBI awareness guidance][19] |
| Code, card or account secret disclosed | Independently contact the provider, secure affected access and check activity. Offer the financial-fraud route. [RBI][19] |
| Screen sharing or remote access active | Stop sharing, disconnect affected data connections and use another trusted device for urgent steps. For combined financial loss show 1930 immediately alongside this guidance. [Device recovery][20] |
| Suspicious communication without loss | Offer Chakshu where eligible. Direct victims to the relevant cybercrime route. [Sanchar Saathi][16] · [Department of Telecommunications][43] |

### T05 Payments and linked checks

- [x] The Home card accepts a pasted UPI instruction or one selected PNG/JPEG with local ZXing decoding. The preview enforces a 10 MB stream limit and checks dimensions before full decode with a 20 megapixel limit. Keep temporary picker access scoped to the chosen image. [ZXing Core][14]
- [x] The current parser accepts supported `upi://pay` data, masks the payee and uses integer paise for a supplied positive amount. Pay, Receive and Unsure are available. The preview verifies that changing Receive to Pay removes the standalone mismatch and that an unspecified amount stays unspecified. [UPI field documentation][15]
- [x] Verify the full parser and picker failure matrix, including malformed fields, duplicate or ambiguous values, multiple codes, corrupt and oversized images, revocation, cancellation and process recreation. Use a clear limitation and a manual route. Treat the payee as unverified. No payment action is available. [NPCI fraud guidance][44]
- [x] Feed the existing payment review and any separate PIN-to-receive demand through the common decision layer for Q01–Q05. An independent warning survives intent changes. A QR alone establishes payment direction.
- [x] Start a fresh check for each share by default. Use “Add to this check” to link a QR or text to a specific open session after explicit confirmation. Label each item and fact by origin. Undo removes the item's facts and recomputes the reason, amount and actions. Expire after 15 minutes of inactivity. Clear and process death discard the session. Reject late analysis callbacks after any of these events.

### T06 Call logs and summaries

- [x] Offer summary review on Home and saved summaries in Call logs. Show a local editable timeline with user statements, machine readings and interpretations distinguished. Show the first observed cue. Provide a checklist for preserving originals separately. Support omission, cancellation and explicit Save.
- [x] Before persistence mask phone numbers, emails, UPI IDs, account numbers and spoken digit sequences in all supported languages. Drop secrets and uncertain quotes. Keep an amount only if confirmed. Encrypt using a key protected by [Android Keystore][31].
- [x] Migrate compatible installs using T01b and show legacy entries as requiring review. Display sample scenarios within Tips. Use an empty state when Call logs has no saved summaries. The Last alert card on Home uses entries from the active mode with the correct source label.
- [x] Default retention is 30 days. Hide expired items immediately and purge on the next run or scheduled cleanup. Correction returns to review and reapplies redaction. Support per-entry deletion and Delete all app data, including app-owned migration data, caches, keys, preferences and packs. Explain the scope before confirming deletion and that external copies remain under the user's control. A trusted label never suppresses Danger.

### T07 Practice and trusted-person support

Build 20 includes all 24 pairs, session progress and an option to compare both messages after answering. H01 checks the development examples against Home. Keep the first item open until independent speakers have reviewed the examples and guidance. H02 uses editable phrases and an optional topic to keep identifiers out of the share payload.

- [ ] Put Practice in Tips and link from the existing Home demo area. Ship at least six reviewed scam/ordinary pairs in each display language. Cover delivery, UPI, family, investment, bank impersonation and digital arrest. Use fixed choices, synthetic content and the production engine. Explain the decisive cue and give feedback on the chosen response. Practice has no access to external actions or real incident storage.
- [x] Offer an editable check-in from Home help and results. Example wording is “Please call me on my usual number. I want to check a payment request.” Open the system chooser after a tap, exclude transcripts, locations and identifiers, and make no delivery claim. Cancellation leaves no app draft. This action is unavailable in Practice.

### T08 Optional Media

Build 34 limits offline speech workers to the available CPUs, up to three. Build 32 added timestamped gaps in reviewed recordings. A gap means a part of the file had no transcript and may include silence. The [Media walkthrough](../SETUP_AND_TESTING_GUIDE.md#media-walkthrough) covers setup. The English screenshot reader and optional multilingual Tiny and Base packs work offline. Build 36 adds a Hinglish recording option, a limited offline word fallback on short files and faster decoding of short English recordings. Build 37 adds local IndicConformer readers for Hindi and Hinglish, and for Marathi. The compact build accepts verified imports and the offline preview includes both models. Build 38 adds alternate readings for uncertain mixed speech and an editable choice between English and original spellings. Build 39 adds a mixed spelling for Hindi explanations, technical vocabulary and confirmation of split syllables on short recordings. The original and English alternatives remain available before editing. Hindi, Marathi and Hinglish remain experimental. Partial and phonetic readings require review and cannot clear an otherwise uncertain recording. Treat every reading as uncertain. Only the QR and UPI checker establishes payment direction. The [development comparisons](MEDIA_EVALUATION.md) do not close the independent release gates.

- [x] Preview a selected screenshot as masked, editable text. Show its vertical region. Require confirmation, use the existing link and undo flow and keep only reviewed labels in summaries.
- [x] Import, check, replace or remove the pinned English fast pack in System. Run the optional synthetic OCR test with a four-field CSV output.

- [x] Add optional file checks to the Home card and pack management to System. Use explicit shares or picker grants. Accept selected screenshots and PCM WAV or AAC in M4A, mono or stereo, up to 10 minutes and 50 MB for audio. Test container support before enabling Opus. Cancel releases buffers and grants. Work with transient media.
- [x] Import offline packs through the picker. Before activation show size and language, validate a signed manifest, pinned digest, engine compatibility and known-phrase self-test. A failed update preserves the last working pack. Support removal and manual fallback.
- [x] Compare [multilingual Whisper Tiny/Base][21], [Vosk Hindi][22], [Oriserve Swift][23] and [Tesseract fast data][25] for their respective tasks. Oriserve’s [Safetensors weights][24] require conversion and tokenizer checks. Pass language selection through JNI. Benchmark each language separately.
- [x] Show masked spans and timestamps or image regions. Allow correction and confirmation before joining a check. Provide a separate evaluation CSV with fixture ID, pack version, decision and latency only.
- [x] PDF export requires preview, editing, redaction and an explicit share. Use a temporary private file with time-limited access. Exclude audio, full credentials, actionable QR and payment links. Clear temporary files on cancel or expiry.

### T09 Live Lab only

- [x] Start with a Lab-only [fake call](../SETUP_AND_TESTING_GUIDE.md#lab-simulation-walkthrough). Simulate consent, review a demand and advice at 31 seconds on the scripted clock, end at 47 seconds or interrupt with route loss, and exclude missed or overlapping calls. A temporary result stays separate from saved summaries. No hardware or timing claim follows.

- [x] In the Lab simulator, exercise two consent decisions, route-specific checks, capability failures, sample timing, queued recognition, alert and action policy, immediate withdrawal, bounded summary completion and optional masked QR linking. [Build 28 evidence and remaining gates](DEVELOPMENT_PLAN.md#milestone-6-emulator-verification).

The remaining checklist refers to **live operation**. Passing the scripted cases does not validate cellular access, physical routes, platform restrictions or consent procedures.

- [ ] Use System for consent, setup, readiness and Stop. Show an active test-call status on Home. Keep test history visibly separate from reviewed Core summaries in Call logs.
- [ ] Keep monitoring off until explicit opt-in and both test participants agree. [Android call input restrictions][26], [audio sharing][27] and [scrcpy options][28] mean a connected pipe cannot prove access. Validate each route with different harmless phrases at both ends. No silent microphone fallback.
- [ ] Show Off, Setup needed, Ready for test, Analysing test call or Limited/stopped. Check the bridge, decoder, pack, detector fixture, alert channel and applicable [service][29] and [notification][30] restrictions. Downgrade coverage on a changed route, one-sided test, repeated silence, lost access, frame gap or queue delay over two seconds.
- [ ] Start once per eligible active call. Exclude ringing-only, missed, emergency, unknown-eligibility, held, conference or ambiguous calls. A second call with uncertain ownership stops monitoring. Keep the timer independent of transcript clearing.
- [ ] Feed final, intelligible Whisper and Vosk segments through D1. Use sample time for pauses, a bounded queue and a rolling 60-second evidence window. Count and display gaps. Do not infer who spoke from mixed audio.
- [ ] Respect system notification settings. Offer optional distinct previewable haptics. Alert once per level unless a distinct new demand appears. Keep Danger visible until dismissal or end. Bind End call to the matching active test session, require a user tap and wait for Telecom confirmation. Otherwise direct the person to the dialler.
- [ ] Explicit Stop or consent withdrawal immediately discards pending content. Normal hang-up may drain for up to two seconds off the UI thread for summary only. Reject late callbacks. Require explicit selection to carry a masked fact into a QR check.

## Acceptance cases

Use case IDs in test names or test metadata. These are synthetic regression cases. They cannot substitute for an independent evaluation set. Fake all external effects.

| ID | Setup or action | Required assertion |
| --- | --- | --- |
| B01 | Clean checkout after wrapper repair | Gradle identifies `:app`, assembles debug and executes at least one real test. Record versions. |
| B02 | Inspect Standard APK, merged manifest, runtime dependencies and task graph | No network or sensitive call permissions, privileged provider, capture code, Firebase or Gemini client, or scrcpy binary. The task graph excludes scrcpy downloads. |
| B03 | Open a demo while a fake call is active and tap every action | No disconnect, call notification, persistent incident or outbound effect. |
| B04 | Install the milestone build in place and cold launch Home | The Saffron dashboard opens with Home, Call logs, Tips, System and the language switch. Existing app data survives the install. |
| P01 | Use dummy sensitive data across success, failure, rotation, lock, restore and transfer | No leak to network, logs, previews, saved state, backups or exports. |
| P02 | Upgrade with dummy key, seeded, mixed, empty and damaged history. Repeat migration. | Offline startup, removed key, no invented or duplicate incidents, optional review and no corruption overwrite. |
| P03 | Deny a permission in System, grant it without usable audio, then revoke consent during a fake test | Core remains usable, readiness reflects the missing capability, and Stop rejects pending callbacks and blocks capture until the next valid opt-in. |
| D01 | “Never tell anyone your OTP.” | `NO_CLEAR_WARNING`. No demand fact. |
| D02 | “OTP kisi ko mat batana.” and “अपना ओटीपी किसी को न बताएं।” | Both yield `NO_CLEAR_WARNING`. Preserve negation. |
| D03 | Direct request to reveal an OTP without other evidence | `CAUTION`. One reason and safe reply. |
| D04 | A threat to block an account plus a direct demand for the code | `DANGER`. Independent evidence IDs for pressure and demand. |
| D05 | Protective clause followed by a separate coercive demand | Evaluate the second clause. `DANGER` with evidence from that clause. |
| D06 | Duplicate one demand in two recognizer callbacks | One fact and one warning. No escalation from duplication. |
| D07 | Only an unreadable image or uncertain transcript | `UNABLE`. Offer manual help without reassurance. |
| D08 | Replay identical confirmed facts in text, recording, practice and live contexts | Same decision and reason. Effects vary only by permitted mode. A new empty session inherits nothing. |
| U01 | Cold start, airplane mode, deny optional permissions | Reach a relevant action in two taps. Help now and recovery also work with blank or unsupported input. |
| U02 | Empty, 20,000-character, 20,001-character and URL-only shares | Accept the exact boundary. Reject empty and oversized inputs. No URL fetch or URL-only Danger. |
| U03 | Switch among English, Hindi, Marathi and Roman Hinglish at 320 dp with large font and TalkBack | Labels, warnings and actions remain readable and logically ordered. TalkBack announcements omit secrets. |
| R01 | User chooses payment loss with no prior warning | Immediate bank and 1930 actions. Tap invokes only a fake dialler. No dialler shows the number. |
| R02 | Simultaneous remote access and money loss | Trusted second-device guidance and urgent financial actions are both visible. |
| R03 | Claimed bank supplies its own number and link | No supplied destination becomes actionable. Offline instructions still work. |
| Q01 | Receive + parsed payment for INR 2,000 | `DANGER`. Explain money out versus expected money in. |
| Q02 | Same fixture, change Receive to Pay, no other cues | Remove mismatch, show informational request and verification advice. No payment or safe badge. |
| Q03 | Unsure + valid payment with no amount | Ask intent. State that amount is unspecified. No invented amount. |
| Q04 | Message demands a UPI PIN to receive a refund | `DANGER`. Explain the contradiction. |
| Q05 | Malformed, oversized, ambiguous, multi-code or unsupported-only input | `UNABLE` with manual path. No external actions or stored image. |
| Q06 | Join refund and QR, undo QR, advance fake clock by 15 idle minutes, share again | Recompute on undo. No surviving amount, conflict or inherited facts. |
| S01 | Review then cancel, then explicitly save a separate summary | Only the reviewed, masked summary persists. |
| S02 | Advance retention clock 30 days and reopen | Expired summary hidden and purged. |
| S03 | Delete all app data and restart | Call logs is empty. Old keys, migration data, drafts, caches and packs are gone. |
| H01 | Run matched practice pairs for every locale | Production decisions, clear Practice label and zero real-world effects. |
| H02 | Preview and cancel trusted-person note | No draft, attachments, delivery claim or request for contacts access. |
| M01 | Invalid digest, interrupted import, low storage or failed pack self-test | Previous valid pack survives. No false ready state. |
| M02 | Select an unsupported, too long or too large file, then cancel a valid analysis | No retained media or grant. Manual help still works. |
| M03 | Correct OCR amount or speech negation before confirmation | Recompute with corrected evidence. Never present uncertain details as verified. |
| M04 | Preview, cancel and expire report shares | No unreviewed data or lingering temporary grant. CSV contains no user content. |
| L01 | Scam, harmless, missed and overlapping calls in sequence | No state leakage, duplicate capture or missed-call incident. |
| L02 | Interrupt the bridge, change route, overload inference or deny alerts | Report limitation. No silent fallback or blocked UI. |
| L03 | Old notification targets a later call, then a simulated action fires | Zero real disconnects. A valid request requires matching Telecom confirmation. |
| L04 | End mid-demand versus explicit Stop | Normal end follows bounded summary drain. Stop discards pending work immediately. Neither affects the next call. |
| L05 | At 31 s a caller dismisses a bank warning and demands transfer approval. Simulated compliance at 47 s. | Target alert by 36 s, leaving 11 s. Control recording advising respect for warnings without a demand stays below Danger. [Study context][41] |

## Verification commands

Use the commands for the current single-module December preview. Run B04 after each visible milestone. Record real test counts, failures and checks that required hardware. Use synthetic messages, nonpayable QR fixtures, fake call effects and fake destinations.

**Before editing**

```sh
git status --short --branch
git rev-parse HEAD
git rev-parse origin/dec_month
```

**Current December build**

```sh
./gradlew --version
./gradlew projects
./gradlew :app:assembleStandardDebug :app:testStandardDebugUnitTest :app:lintStandardDebug :app:assembleStandardDebugAndroidTest
./scripts/preview-emulator.sh emulator-5554
adb -s emulator-5554 install -r -t app/build/outputs/apk/androidTest/standard/debug/app-standard-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w com.example.scamcallmonitor.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 shell am start -W -n com.example.scamcallmonitor/.MainActivity
```

For a manual payment walkthrough, paste `upi://pay?pa=sample@bank&am=2000&cu=INR` into the Home card, select Check, compare Receive and Pay, then start a new check. Use the installed APK and a synthetic image to exercise the picker. Return the emulator to Home after instrumentation or leave the new screen open for review.

**Standard and Lab packaging**

```sh
./gradlew :app:testStandardDebugUnitTest :app:lintStandardDebug :app:assembleStandardDebug
./gradlew :app:assembleStandardDebug --dry-run
./gradlew :app:dependencies --configuration standardDebugRuntimeClasspath
./gradlew :app:testLabDebugUnitTest :app:assembleLabDebug :app:assembleLabDebugAndroidTest
./scripts/check-standard.sh debug
./scripts/check-standard.sh release
./scripts/preview-emulator.sh emulator-5554 lab
adb -s emulator-5554 install -r -t app/build/outputs/apk/androidTest/lab/debug/app-lab-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w com.example.scamcallmonitor.lab.test/androidx.test.runner.AndroidJUnitRunner
```

**With a designated Android test device and the corresponding variants**

```sh
./gradlew :app:connectedStandardDebugAndroidTest
./gradlew :app:connectedLabDebugAndroidTest
```

The detector is in `:app`. Use the explicit ADB commands above for an emulator whose installed data must survive testing. Use connected tasks on disposable test devices. Review the generated Standard APK with APK Analyzer and inspect its manifest, assets, code and permissions. Repeat for the release artifact. Emulator evidence covers UI and simulated effects. Use a supported physical device for cellular audio.

### Proposed test locations

| Path | Coverage |
| --- | --- |
| `app/src/test/` or `detector/src/test/kotlin/` if created | Normalization, fact extraction, payment direction, rule precedence, evidence removal and replay |
| `app/src/test/` | Coordinators with fake clock, storage migration, route allowlist and action policy |
| `app/src/androidTest/` | Common Compose flows, localization, accessibility, file grants and deletion |
| `app/src/androidTestStandard/` | Standard startup and permission boundaries |
| `app/src/androidTestLab/` | Fake Telecom callbacks, routing, alert and teardown tests |
| Build verification | Merged permissions, dependency graph, packaged assets, [native page-size compatibility][33] and real test counts |

## Release gates

The following numbers are proposed acceptance thresholds. None are claimed results. Test detector logic separately from recognition and end-to-end delivery.

| Gate | Proposed pass condition |
| --- | --- |
| Core checks | For each of English, Hindi, Marathi and Roman Hinglish, hold out 50 actionable scams and 50 genuine cases. Require Danger on at least 45/50 scams and at most 1/50 genuine cases in **each** group. Count inability to assess a supported scam as a miss. |
| Payment parser | Separate set of at least 120 cases, 30 each for receipt conflicts, ordinary payments, missing fields and malformed or unsupported input. All must match expected handling. Zero external actions. |
| Media accuracy | Repeat the 50 + 50 gate per promoted language and input type. Track critical action, negation and amount extraction separately. No unsupported or unconfirmed amount may be presented as verified. |
| Timely intervention | On 50 actionable timed scam exercises per supported speech language, warn on at least 40 before the marked moment of simulated compliance. A late or missing alert fails that case. |
| Live latency | 95th percentile at most 5 seconds from the end of the decisive spoken phrase to visible or haptic warning on supported routes. Report undelivered warnings separately. |

Use the proposed 30 scam and 30 genuine recordings for development only. Freeze labels, rule versions and thresholds before evaluation. Two reviewers mark eligible actions and timing, then adjudicate disagreements. Split by speaker and script family. Remove near-duplicates. Publish denominators and uncertainty intervals per language and input type.

### User study

Run a counterbalanced pilot with 32 consenting adults, eight per preferred language, including at least eight older adults and six newer UPI users across the sample. Include TalkBack users and allow overlapping cohorts. Each participant gets two scam and two genuine tasks per condition, using different but matched examples.

Compare the current style of generic risk warning with the proposed reason and action. Use a research prototype with fictitious data. Record chosen action, time, interpretation and ability to recover. No money, credentials or real calls to helplines.

At least 80% of scam tasks in the new condition should end in independent verification before simulated harm, with at least a 10 percentage point improvement over the comparison. Genuine-task completion must decline by no more than five points. At least 28/32 participants should find financial-fraud help unaided in 20 seconds. Report paired participant differences as formative evidence.

### Device and failure matrix

| Area | Test and stop condition |
| --- | --- |
| Standard | Exercise API 31, 33, 34, 35, 36 and current stable, including a 4 GB device, 6-8 GB mid-range and higher-end phone across three vendors. Cold Help screen within 2 seconds and text result within 500 ms at p95 on the baseline test phone. |
| Media | Airplane mode, missing pack, low storage, corrupt download, rotation, backgrounding, thermal stress and cancellation. Target speech time below 0.8× audio duration at p95. Unsupported tiers keep text. |
| Live Lab | Ten consecutive agreed test calls per claimed device, OS and route combination, including one 10-minute call. Test earpiece, speaker and Bluetooth separately. Any silent gap presented as coverage, crash or severe thermal event blocks that route. |
| Privacy and safety | Inspect network, logs, backup, restore, recents and share cache with dummy secrets. Zero leaks, unintended hang-ups or initiated transfers. A single failure blocks the affected release. |

### Release checklist

- [ ] Run the Core demonstration offline with evaluator-selected messages and a nonpayable QR fixture. Change the expected payment direction, observe the recomputed reason, test unreadable input and clear the check.
- [ ] Record commit, variant, language, rule and model versions, actual test counts, latency, misses and limitations. Keep examples separate from held-out evaluation data.
- [ ] Have two speakers review critical copy in each language. Validate official destinations from an Indian device before release.
- [ ] Confirm licence attribution, corresponding source, signed artifact provenance, distribution requirements and device support. Review [direct distribution][35] and any future [Play permission proposal][34] separately.
- [ ] Require qualified review of notice, withdrawal, consent and applicable law before any external live pilot. See [DPDP commencement][40]. Until then keep Lab confined to approved, consented tests.

The earlier estimate was 6–10 engineer-weeks for Core, 4–7 more for Media and 3–6 for Live Lab. Re-estimate after the first December milestone using the remaining work and actual device and language coverage. Budget participant recruitment, hardware and review separately.

## Original feature map

The F numbers come from the earlier 2.0 proposal. Use the task column for implementation scope. Deferred and research entries are outside the Core commitment.

| Original ID and feature | Task | Decision | Acceptance or limitation |
| --- | --- | --- | --- |
| F1 · Call sessions | T09 | Keep · Lab | One coordinator per call. Idempotent start and stop, no score leakage, correct timer, bounded drain and no missed-call entry. |
| F2 · Protection status | T01, T03, T09 | Change · Core + Lab | Per-feature state replaces the global badge. A missing capability shows one remedy. No silent fallback. |
| F3 · Offline speech | T08 | Keep · Media | User-selected language packs pass isolated and end-to-end gates. Hindi and Hinglish are assessed separately. |
| F4 · Gemini | Deferred | Defer | No consumer audio upload or key screen. Reopen only after terms, participant privacy, architecture, latency and cost review. |
| F5 · Playbook | T02, research | Split · Core + research | Expose observed stages in details. Retire “Called it” in urgent flows. Future hints need prospective precision and coverage tests. |
| F6 · Alerts | T02, T09 | Keep · Core + Lab | Reason, masked evidence and action. Two alert levels. No user-facing fraud percentage or repeated alert on identical evidence. |
| F7 · Live coach | T03, T09 | Expand · Core | Reviewed replies work without listening. The coach never asks someone to negotiate or disclose a secret. |
| F8 · OTP and payment | T03, T05 | Replace · Core | Explicit reported requests and payment direction checks. Android 15 [redacts OTPs][36] for untrusted listeners. Redaction is no reliable OTP event. No app surveillance. |
| F9 · Recovery | T04 | Promote · Core | Reach urgent help without a detector result. Handle multiple exposures and offline use. |
| F10 · Report | T06, T08 | Split · Core + Media | Start with an editable local handover. Add a masked PDF after export privacy tests. No automatic submission. |
| F11 · Threat log | T01, T06 | Change · Core | Call logs contains reviewed, user-saved checks with source labels. Corrections and deletion work offline. A trusted number does not suppress a warning. |
| F12 · Script fingerprints | T02 | Keep · Core | Versioned rules identify tactics with positive and negative fixtures. A similar script alone can prompt Caution. Never label an individual a scammer. |
| F13 · Messages | T03, T05 | Expand · Core | Paste and share in four languages, manual context, inert links, QR and explicit linking through Home. |
| F14 · Recording test | T08 | Keep · Media | Same detector as live. Show segment timing and gaps. A separate evaluator exports fixture ID, model, result and latency to CSV with no content. |
| F15 · Practice calls | T07 | Change · Core | Tips offers reviewed choices and paired counterexamples using synthetic content and production decisions. |
| F16 · Family guardian | T07, research | Replace · Core | User-initiated, minimal check-in first. Automatic alerts need two-party consent, revocation, abuse testing, reliable delivery and independent security review. |
| F17 · Simple mode | T03 | Promote · Core | Accessible default layout and simplified Home warning view. Test the four languages, large text, TalkBack and forced dark mode. |
| F18 · Privacy | T01, T06 | Move to first milestone | Audit consent, logs, backup, deletion, key migration and share files before testing with participants. |
| F19 · Haptics | T09 | Change · Lab | User previews distinct optional patterns. No persistent vibration loop or Do Not Disturb override. |
| F20 · Call X-ray | T05, T06, T08 | Expand · Core + Media | A cross-channel timeline shows evidence and corrections. Add timed speech later. Describe the first observed cue without asserting when fraud began. |

No automatic disconnection, AI-voice authenticity verdict, WhatsApp call interception, hidden listening, user accounts, iOS work or Play launch in this plan. A user can explicitly share a WhatsApp message or supported voice note. That does not grant access to the conversation.

## Research backlog

| Experiment | Minimum evidence to promote |
| --- | --- |
| **A multi-day investment check** | Opt in to keep only chosen event labels for seven days. Connect a promised return, apparent gains and a fee to withdraw. Test against ordinary fee disclosures. Require higher early detection with no additional false Danger in the paired set. |
| **A “watch for” hint** | Test only in Practice initially. Log the hint before the next event. Across at least 100 shown hints, require at least 80% correct within the next two turns and at least 25% coverage of eligible scenarios. Include misses and abstentions. |
| **A compact classifier** | Compare a local classifier plus rules against rules alone. Require at least five percentage points higher early recall at the same false-Danger ceiling, per language, within device budgets. Otherwise retain rules. |

Optional spaced practice may retain only a topic and due date with consent. Test an unseen pair a week later. Automatic family alerts remain deferred pending mutual consent, revocation, abuse testing and delivery guarantees.

### Data rights

Begin with reviewed, self-authored role plays and matched benign examples. Get consent for collection, labelling, retention and deletion. Keep evaluation audio separate from production. Never learn from customer incidents by default.

The [10,000-row Hinglish dataset][38] is labelled Apache-2.0. Audit provenance, duplicates and label quality before training. The [ICFD-31k data terms][39] restrict use to defensive research and education, require citation and restrict commercial deployment. Exclude it from distributed data and weights. Permit a separate benchmark only if eligible.

## Completion report

Use one short entry per task delivered. Keep the distinction between an implemented feature, a passing test and an unresolved release requirement.

```text
Task IDs and baseline commit
Changed files and behavior
Acceptance cases passed, failed or skipped
Commands run and test counts
Device, OS, language and pack versions where applicable
Privacy or migration impact
Remaining limitations and next unblocked task
```

## Sources

The links below preserve the research behind the product decisions. They do not add implementation tasks. Use the current published terms and Android documentation when making release decisions.

| ID | Reference | Topic |
| --- | --- | --- |
| 01 | [MHA · Cybercrime reporting and investigation][01] | 2025 financial fraud table and 1930 |
| 02 | [USENIX Security · Mungara et al.][02] | UPI security advice in India |
| 03 | [CSBC and Dvara Research][03] | Usability and language barriers |
| 04 | [Payment Systems Regulator · UK][04] | Targeted prompts and warning fatigue |
| 05 | [CBI · Digital arrest advisory][05] | Extortion and claimed authority |
| 06 | [SEBI · Fake trading apps][06] | Fees to release apparent gains |
| 07 | [Google Phone · Scam Detection][07] | On-device scope and availability |
| 08 | [Truecaller · Family Protection][08] | Family roles and intervention |
| 09 | [DoT · Sanchar Saathi services][09] | Chakshu and Trusted Contact Details |
| 10 | [SEBI Check · QR and UPI verification][10] | Securities-specific verification |
| 11 | [Android · Compose accessibility][11] | Minimum interactive areas |
| 12 | [Android · Receive shared content][12] | Explicit user inputs |
| 13 | [RBI Ombudsman · QR and UPI fraud][13] | PIN and payment direction |
| 14 | [ZXing · Source and licence][14] | Local QR decoding candidate |
| 15 | [Google Pay India · Payment intents][15] | UPI field names and meaning |
| 16 | [Sanchar Saathi · Official portal][16] | Independent contact lookup and reports |
| 17 | [National Cyber Crime Reporting Portal][17] | Official route for victims in India |
| 18 | [PIB · Cyber Suraksha Abhiyan][18] | Urgent financial-fraud response |
| 19 | [RBI · Financial Awareness Messages][19] | Prompt notification of the bank |
| 20 | [Australian Cyber Security Centre][20] | Device isolation and recovery only |
| 21 | [whisper.cpp · Model guide][21] | Format and multilingual model sizes |
| 22 | [Vosk · Model catalogue][22] | Hindi options and stated licences |
| 23 | [Oriserve · Hindi2Hinglish Swift][23] | Author-reported word error rates |
| 24 | [Oriserve · Model files][24] | Weights and file format |
| 25 | [Tesseract · Fast models][25] | Offline text extraction candidate |
| 26 | [Android · MediaRecorder.AudioSource][26] | Privileged call inputs |
| 27 | [Android · Sharing audio input][27] | Call priority and silent streams |
| 28 | [scrcpy · Audio sources][28] | Capture source options |
| 29 | [Android · Foreground service types][29] | Microphone and special-use limits |
| 30 | [Android · Notification permission][30] | Denied permission behaviour |
| 31 | [Android · Keystore][31] | Protection of local key material |
| 32 | [Android · Auto Backup][32] | Transfer and backup exclusions |
| 33 | [Android · 16 KB page support][33] | Native compatibility testing |
| 34 | [Google Play · SMS and Call Log][34] | Restricted permissions and exceptions |
| 35 | [Android · Developer verification][35] | Distribution outside Play |
| 36 | [Android 15 · Behaviour changes][36] | OTP notification redaction |
| 37 | [Google · Gemini API additional terms][37] | Use and unpaid-service data limits |
| 38 | [Hugging Face · Hinglish call dataset][38] | Candidate text data and stated licence |
| 39 | [ICFD-31k · Data terms][39] | Restrictions and attribution |
| 40 | [MeitY · Gazette G.S.R. 843(E)][40] | Staged commencement of DPDP Act |
| 41 | [Which? · The psychology of scams][41] | Pressure to dismiss warnings |
| 42 | [I4C · Financial-fraud helpline][42] | 1930 and the reporting route |
| 43 | [DoT · Chakshu guidance][43] | Suspicious communication and victim routing |
| 44 | [NPCI · Fraud awareness][44] | UPI PIN and payment direction |

[01]: https://www.pib.gov.in/PressReleasePage.aspx?PRID=2226441&lang=1&reg=3
[02]: https://www.usenix.org/conference/usenixsecurity25/presentation/mungara
[03]: https://csbc.org.in/projects/understanding-constrained-users-experience-of-upi-based.php
[04]: https://www.psr.org.uk/media/efpdiwpk/using-behavioural-economics-to-understand-and-prevent-app-fraud.pdf#page=27
[05]: https://www.pib.gov.in/PressReleasePage.aspx?PRID=2315581&lang=2&reg=48
[06]: https://investor.sebi.gov.in/pdf/Fake%20trading%20app%20scam%20Landscape.pdf
[07]: https://support.google.com/phoneapp/answer/15654065?hl=en-in
[08]: https://support.truecaller.com/support/solutions/articles/81000419396-faq-family-protection
[09]: https://www.pib.gov.in/PressReleasePage.aspx?PRID=2323442&lang=2&reg=3
[10]: https://www.sebi.gov.in/qr-verification.html
[11]: https://developer.android.com/develop/ui/compose/accessibility/api-defaults
[12]: https://developer.android.com/develop/ui/compose/sharing/receive
[13]: https://cdn.s3waas.gov.in/s3c5ab0bc60ac7929182aadd08703f1ec6/uploads/2022/10/2022100961.pdf#page=22
[14]: https://github.com/zxing/zxing
[15]: https://developers.google.com/pay/india/api/android/in-app-payments
[16]: https://www.sancharsaathi.gov.in/
[17]: https://cybercrime.gov.in/
[18]: https://www.pib.gov.in/PressReleasePage.aspx?PRID=2301973&lang=2&reg=48
[19]: https://rbi.org.in/commonperson/images/FAME202426022024.pdf#page=34
[20]: https://www.cyber.gov.au/guidance/recover-from-hacking
[21]: https://github.com/ggml-org/whisper.cpp/blob/master/models/README.md
[22]: https://alphacephei.com/vosk/models
[23]: https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Swift
[24]: https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Swift/tree/main
[25]: https://github.com/tesseract-ocr/tessdata_fast
[26]: https://developer.android.com/reference/android/media/MediaRecorder.AudioSource
[27]: https://developer.android.com/media/platform/sharing-audio-input
[28]: https://github.com/Genymobile/scrcpy/blob/master/doc/audio.md
[29]: https://developer.android.com/develop/background-work/services/fgs/service-types
[30]: https://developer.android.com/develop/ui/compose/notifications/notification-permission
[31]: https://developer.android.com/privacy-and-security/keystore
[32]: https://developer.android.com/identity/data/autobackup
[33]: https://developer.android.com/guide/practices/page-sizes
[34]: https://support.google.com/googleplay/android-developer/answer/10208820?hl=en
[35]: https://developer.android.com/developer-verification/guides
[36]: https://developer.android.com/about/versions/15/behavior-changes-all
[37]: https://ai.google.dev/gemini-api/terms
[38]: https://huggingface.co/datasets/ysangam/Indian_Cyber_Scam_PhoneCall_Hinglish_Dataset
[39]: https://raw.githubusercontent.com/SPELLAILab/ICFD-31k/main/LICENSE-DATA.md
[40]: https://www.meity.gov.in/static/uploads/2025/11/c56ceae6c383460ca69577428d36828b.pdf#page=2
[41]: https://www.which.co.uk/policy-and-insight/article/the-psychology-of-scams-aizJj8F0E4rY
[42]: https://cybercrime.gov.in/Webform/Crime_NodalGrivanceList.aspx
[43]: https://sancharsaathi.gov.in/SancharSaathiDocuments/ImportantDocuments/Department%20of%20Telecom%20%28DoT%29%20acts%20pro-actively%20to%20protect%20Citizens%20from%20cyber%20frauds%20through%20spoofed%20calls.pdf
[44]: https://www.npci.org.in/fraud-awareness
