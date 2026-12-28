# CyberSentinel Android · PRD revision 5
## Call protection without Shizuku and production readiness

**Status** · [M0 and M1 baseline](M0_M1.md) for Build 40. [Build 44 continues M2 and M3](M2_M3_BUILD44.md). [Build 45 starts M4 and M5](M4_M5_BUILD45.md) in separate offline debug packages. [Build 46](M4_M5_BUILD46.md) adds opt-in Telecom and internet call tests. [Build 47](M4_M5_BUILD47.md) extends call management, streaming warnings and emulator coverage. Physical verification, independent qualification and approval of the [account data map](M3_DATA_MAP.md) remain open. Account UI is disabled in all regular builds. [Build 48 starts M6](M6_BUILD48.md) with an offline shadow trial using synthetic inputs. The [M7 release review](M7_RELEASE_REVIEW.md) records reproducible Standard and Connected screening builds, qualification checks and a staged approval process. Both candidates remain on Hold and exclude live automatic ending. [Build 49](M6_BUILD49.md) adds a separately authorized shadow and disconnect trial inside the private WebRTC device Pilot only. Cellular audio access and production approval remain open.

[Guard Build 50](GUARD_BUILD50.md) combines the optional default phone and screening roles, plus opt-in speech analysis for calls routed through a private provider. Direct SIM audio remains unavailable. The Guard package has its own application ID and needs separate field, provider, privacy and distribution review.

[Build 56](BUILD56.md) verifies smaller Standard and Connected release APKs, repeated Home details interactions and complete short advice transcripts on one Android 16 phone.

[Build 55](BUILD55.md) adds CPU feature detection for local speech, comparative device benchmarks, signing verification and staged direct APK delivery. The release gates and two-second live deadline remain in force.

[Build 53](BUILD53.md) extends the four-language offline checker, adds consent-based comparison of saved investment checks and suggests follow-up Practice pairs for missed demands. The expanded development cases are excluded from independent evaluation.

[Build 52](BUILD52.md) adds bounded long-turn recognition, per-call Tiny reuse, power-aware scheduling and an optional signed gateway withdrawal webhook. It keeps the two-second processing deadline and existing release gates.

[Build 51](BUILD51.md) adds local recovery guidance, linked amount checks, protection status and callback readiness. It separates classifier test examples from app assets. The existing field and distribution review requirements still apply.

**Starting point** · `dec_month`, commit `ff74b8a` plus the local [Build 39 preview](MILESTONE_AUDIT.md#build-39-checks), version 1.14.0-dec-preview. Android 12+ (API 31), target 36, arm64.

**Scope** · Android for India, English, Hindi, Marathi and Hinglish. Keep the existing four tabs. [Revision 4](PRD.md) remains the reference for existing preview flows and regression cases. This proposal replaces the old bridge-dependent live plan and adds optional call controls and accounts in separate builds.

### Product decision

A person with a stock Android phone can install CyberSentinel, check a suspicious request and get help without Shizuku, root, wireless debugging, a computer, sign-in or a change of phone app. A person who wants call screening can enable it separately. During a call, the interface must tell them whether the app can see call state, analyse speech, or do neither.

**First release target** · Preserve the offline checker and deliver optional incoming-number screening. Continue independent accuracy and physical testing in parallel. Offer live speech analysis first on a controlled call between two CyberSentinel test clients. Cellular speech analysis requires an approved manufacturer integration. A failed or unavailable integration must leave the rest of the product usable.

| User need | Proposed delivery on an ordinary phone | Required evidence or dependency |
| --- | --- | --- |
| Check a message, UPI request, QR, screenshot or audio file | Existing offline tools and Help now, with no phone role | Preserve Build 39 workflows. Media readers require the matching local packs |
| Check an incoming number before answering | Optional Android call screening, initially using explicit local number rules | User selects the screening role and Android delivers an eligible call |
| Get help during an ordinary cellular call | Open a short manual checklist. Optionally show it in the replacement dialler alongside the call controls | No speech claim. Default phone role only for integrated call UI |
| Automatically reject a number before ringing | Separate opt-in for an exact match on a user-created block rule | Local allow rules win. Ambiguity lets the call through |
| End a connected call | User taps End in the app's own call UI or its full default dialler | Exact active call, supported control and confirmation from the call provider |
| Analyse a conversation in real time and optionally end a suspected scam | Controlled in-app internet calls first. Cellular only on approved partner devices with verified audio and call control | Both participants agree to analysis. Auto-end needs separate opt-in and stricter validation |
| Restore reviewed summaries across devices | Optional Firebase account and per-summary sync | Connected build only. No account requirement for local features |

### Why call access is split

Android's [call screening API](https://developer.android.com/reference/android/telecom/CallScreeningService) provides details for eligible calls and a pre-answer decision. A [default phone app](https://developer.android.com/reference/android/telecom/InCallService) must implement the dial pad and complete incoming and ongoing call UI. It can request [disconnection of a specific call](https://developer.android.com/reference/android/telecom/Call#disconnect()). Neither role grants access to the cellular conversation. Android reserves [voice-call audio capture](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource#VOICE_CALL) for privileged components under its [audio sharing rules](https://developer.android.com/media/platform/sharing-audio-input).

Do not depend on speakerphone pickup, overlays, Accessibility Service, notification interception, shell commands, ADB grants, scrcpy or Shizuku. No monitoring of WhatsApp, other third-party calls or unrelated microphone audio. No promise of universal live cellular detection. If ordinary cellular speech is mandatory for a given distribution, that distribution stays blocked until the partner proves access.

## 1. Preserve the existing app

[Build 39](DEVELOPMENT_PLAN.md#current-build) already runs without Shizuku. Standard contains the offline checker. Lab adds simulated calls and optional call-state interruption. Neither captures live cellular audio. The [recorded Lab timings](LAB_EVALUATION.md#build-39-recording-check) measure synthetic exercises. They cannot establish real-call performance.

| Build | Implementation boundary |
| --- | --- |
| Standard | Keep the existing package, upgrade path, offline-only manifest, local history and [package checks](../scripts/check-standard.sh). No phone role, Firebase, network, microphone or call-control code |
| Connected, proposed | Separate application ID and source set for screening and optional Firebase. The checker works in guest mode. No microphone for screening. Gate the full dialler behind a separately tested build configuration before merging it into this distribution |
| Lab | Keep the current deterministic simulator and fake effects. No production accounts or real call actions |
| Live pilot, proposed | Separate internal package for two consenting clients. Compile only the approved media and call-control adapter. Keep manufacturer builds separate from the internet-call pilot and consumer packages |

Use shared Kotlin interfaces for capabilities, call sessions, audio input, call control and summary sync. Inject implementations by build. Keep the existing `detection/check` decision engine and local `ActionPolicy` independent of Telecom and Firebase. The simulator must never receive production adapters. Do not reactivate archived `src/lab/prototype` or `src/legacy` clients. Remove the dormant scrcpy download task from active build configuration after checking its references.

In [app/build.gradle.kts](../app/build.gradle.kts), scope dependencies, manifest changes and SDK initialization to their builds. The [main manifest](../app/src/main/AndroidManifest.xml) currently strips internet access. Verify the final merged manifests per variant. Extend APK and bundle inspection to classes, assets, native libraries, permissions, exported components and dependency graphs. Preserve Standard's existing tests. No release build may package a privileged bridge.

Separate installs have separate storage. Do not silently transfer local history, accounts, permissions or block rules. Explain that Connected starts with an empty history. Defer migration between packages until a reviewed transfer design exists.

## 2. Call screening and assistance

### C1 · Opt-in setup and caller rules

1. **System → Call protection** shows separate rows for incoming screening, phone controls, speech analysis and automatic ending. Each reports Off, Setup needed, Available, Active or Unavailable with a reason. Show explicit limits before requesting any Android role. Never prompt on first launch.
2. Let users add, review, edit or remove exact phone numbers in a local allow or block list. Confirm the normalized number and country code. Keep user-entered rules encrypted on device until removed or reset. Never populate them from call history, contacts or cloud data. Do not retain incoming numbers after the decision.
3. Request `ROLE_CALL_SCREENING` only after checking role availability and explaining that the selection can replace another screening app. Denial or loss leaves manual checks available. Recheck the role at every use. Require fresh opt-in after revocation.
4. Implement `CallScreeningService` for incoming `tel:` callbacks. Android can omit contacts and restricted presentations. Do not request contacts, SMS or call-log access for screening. Ignore outgoing calls for enforcement. For incoming calls, allow on missing number, ambiguous normalization, unknown eligibility, emergency or callback uncertainty, unreadable storage, conflicting rules or timeout.
5. Return exactly one response per delivered incoming callback. Target p95 under 500 ms from binding with a local allow response by 2 seconds if still undecided, inside [Android's five-second limit](https://developer.android.com/reference/android/telecom/CallScreeningService#respondToCall(android.telecom.Call.Details,android.telecom.CallScreeningService.CallResponse)). Never wait for network, ASR or UI. Keep system call-log and notification behaviour intact.
6. Default to allowing calls. Only an explicit block rule with automatic rejection enabled may reject an eligible match using the [screening response](https://developer.android.com/reference/android/telecom/CallScreeningService.CallResponse.Builder). An allow rule always wins. Explain that displayed numbers can be spoofed. An unknown number or failed verification alone never triggers rejection. No reputation database is assumed.

### C2 · Assistance on a connected cellular call

Home offers **Help during a call** even when all roles are denied. Ask what the caller wants, such as an OTP, transfer or screen access. Give the matching offline guidance and an option to return to the phone app. A manual selection never triggers an automatic call action. On a device without speech access, show **“Call audio unavailable. You can check what the caller asked for.”**

For integrated cellular call controls, build a complete phone app before requesting `ROLE_DIALER`. Handle `ACTION_DIAL`, incoming and ongoing UI, answer, decline, keypad, mute, route changes, hold, call waiting, account/SIM selection, accessible notifications, lock screen and disconnect. Preserve ordinary phone controls even if detection fails. Use Telecom for outgoing calls and the [platform emergency path](https://developer.android.com/reference/android/telecom/InCallService). Review any system recents requirement separately under [Play's permissions policy](https://support.google.com/googleplay/android-developer/answer/10208820). Never mix phone recents into CyberSentinel summaries.

Track each Telecom call by object identity and a fresh in-memory session ID. Unregister callbacks on removal. On a user tap, recheck ownership and current state, call `disconnect()` once on that exact call and wait for a terminal callback. Show **“Couldn't confirm the call ended”** on timeout. Never retry against a different call. Stale actions do nothing.

## 3. Real-time speech and automatic termination

### L1 · Prove the media source first

**Stock Android pilot.** Build an invite-only one-to-one internet call between two test clients using a maintained media stack with encrypted transport. Use [Core-Telecom](https://developer.android.com/develop/connectivity/telecom/voip-app/telecom) for call lifecycle and endpoints. The app's own media stack provides decoded remote speech and local microphone frames. Telecom supplies no audio feed. Scope microphone permission, foreground operation and active-call notification to the actual call. Limit signaling to test identities, use expiring invitations and document relay handling. The call itself needs connectivity. All recognition stays on the receiving device.

**Partner cellular pilot.** Obtain a documented manufacturer-supported integration, named devices and firmware, distribution rights, a way to obtain and withdraw both parties' consent, and an identified call-control owner. Test both directions and stream identity using distinct phrases. Without these prerequisites, keep cellular speech and speech-triggered cellular termination unavailable. Do not substitute a microphone recording. A partner prototype cannot unlock ordinary Play installations.

### L2 · Session behaviour

- Before analysis, both parties see a localized explanation of processing, purpose, retention and Stop. Require affirmative agreement for that call from each participant. A local checkbox cannot stand in for the remote party. Denial leaves the call working. Withdrawal stops analysis on both clients. Require privacy and legal review before external tests.
- Accept one eligible active call with a verified route, language pack, audio source and visible alert path. Exclude emergency and callback cases, uncertain eligibility, missed, ringing-only, held, overlapping, forwarded or conference sessions. A change in participants, audio route or ownership invalidates readiness. In the internet-call pilot, restrict eligibility to authenticated one-to-one test invitations with no telephone dial-out.
- Timestamp frames with a monotonic sample clock. Run voice activity detection and streaming recognition off the UI thread. Keep the queue bounded to two seconds and derived evidence to the most recent 60 seconds. Discard raw frames after processing. Keep partial transcripts out of decisions. Deduplicate overlapping final segments and use the existing [decision rules](PRD.md#t02-decision-contract).
- Show the current coverage and a plain-language reason. For a transfer demand, offer **Keep call**, **End call** and **Stop analysis**. Display one alert per escalation or distinct new demand. Keep details off the lock screen. Support TalkBack, large text and optional vibration.
- Missing frames, one-sided input, prolonged unverified silence, backpressure, failed model, lost consent or disabled alerts immediately cancel pending automation and show a limitation. Resume only after a new capability check and required consent. Never treat silence as proof that a call is safe.
- Stop discards queued work and transient evidence immediately without ending the call. Normal completion can drain for at most two seconds for an on-screen summary only. A late result cannot trigger an action. No recordings, transcripts or call identifiers in history, logs, reports, analytics, backups or Firebase.

### L3 · Automatic ending of an active call

Start with warnings and manual End. Then run the automatic policy in **shadow mode** where tests count would-be disconnects without calling the provider. Enable actual termination only for a separately approved language, build, provider and route. Default Off. The user must enable the setting after a walkthrough and arm it for the current call.

| Stage | Required behaviour |
| --- | --- |
| Qualify | One eligible active session, verified remote channel, complete recent audio, both consents, visible accessible controls and current call authority. Require a final remote high-harm demand plus a distinct corroborating coercion or impersonation cue within the evidence window |
| Suppress | Any uncertainty, mixed speaker attribution, unresolved negation, quoted advice, refusal, partial text, gaps, allow-listed or protected caller, lock screen or backgrounding prevents automation. A model score, number match or Danger result alone is insufficient |
| Warn | Show the reason and **“Ending this call in 10 seconds”** with an accessible countdown, **Keep call** and **End now**. Start the timer only once the warning is visible. Keep call disarms automation for the rest of this call |
| Recheck | Immediately before acting, atomically verify the same session, current evidence, consent, foreground UI, call authority and feature approval. Cancel on any change, interruption, process restart or user override. Never persist or resume a countdown |
| End | Submit one request to the owning provider. Wait for confirmation. On failure keep controls visible and offer manual help. Record only anonymous aggregate outcomes during approved tests. Never retry automatically |

Test cancellation at the exact timeout boundary. A cancellation already received takes priority over dispatch. Once the provider accepts the request, the app cannot undo it. A successful pre-ring rejection is a separate metric. A missed warning, an unintended end, a blocked emergency path or an unconfirmed disconnect must never be reported as successful protection.

## 4. Optional Firebase accounts and sync

**F1 · Identity.** In Connected only, **System → Account** offers email/password registration, verification, sign-in, password reset, sign-out and deletion. Keep **Continue offline** equally visible. Initialize Firebase only after the user chooses account features and sees the data disclosure. Disable automatic analytics and unrelated SDK startup. Keep Google sign-in outside the first increment. No legacy credentials or automatic account migration.

**F2 · Scope.** Sign-in alone uploads nothing. Enable sync separately, then choose **Sync this summary** in the existing review screen. Show the exact fields before confirmation. A second device must sign in to the same verified account, enable sync and explicitly import a summary. Explain that an imported local copy can remain offline until expiry or deletion. Keep local and remote deletion choices distinct.

| Data | Handling |
| --- | --- |
| Firebase identity | Authentication service handles account email and credentials. Do not duplicate them in summary documents or logs |
| Allowed summary fields | Random ID, schema version, original save and expiry times, revision, fixed category and cue IDs, payment intent and optional amount in paise only after a second explicit confirmation |
| Always excluded | Raw text, numbers, names, OTPs, PINs, payees, images, audio, transcripts, PDFs, call details, block rules, contact lists, unverified legacy history, Lab content and free-form fields |

**F3 · Storage and conflicts.** Map [reviewed summaries](../app/src/main/java/com/example/scamcallmonitor/history/CheckSummary.kt) into a dedicated versioned schema. Use [authenticated callable functions](https://firebase.google.com/docs/functions/callable) as the only gateway to Firestore `users/{uid}/summaries/{id}`. Derive ownership from verified authentication, check account status and verify every field, type, range and size server-side. Deny direct client reads and writes to this collection. Replace the permissive legacy assumptions in [firestore.rules](../firestore.rules) in a dedicated test project. Audit existing deployments before any change to older collections. Restrict service credentials with IAM because [server libraries bypass rules](https://firebase.google.com/docs/firestore/security/rules-conditions).

- Keep the encrypted local store authoritative for guest use. Do not add a second persistent Firestore cache. Queue only approved changes, scoped to account, consent version and record revision. Use idempotent operation IDs and bounded retries. Show Pending, Synced, Conflict or Failed. Recheck authorization before each retry.
- Require matching revisions for edits. A stale update triggers review, never silent replacement. Deletion wins over queued edits. Keep minimal deletion markers until original expiry, reject stale creates and prevent an expired or deleted item returning after reinstall. Sign-out or disabling sync cancels local work, clears account caches and explains any unconfirmed deletion. Never replay another user's queue.
- Preserve the original 30-day deadline across edits and devices. Enforce expiry on reads and writes server-side and locally. Schedule purging and monitor backlog. [Firestore TTL](https://firebase.google.com/docs/firestore/ttl) is delayed, so use it only as cleanup. Disclose retention and backups accurately.
- **Delete account and cloud data** requires [recent authentication](https://firebase.google.com/docs/auth/android/manage-users). Block new writes, revoke access, delete associated records and identity through a retryable server job, then report completion. Provide an independent [web deletion request](https://support.google.com/googleplay/android-developer/answer/13327111) for Play distribution. A local app reset must warn that it cannot confirm cloud deletion while offline.
- Test Auth, Functions and [Firestore rules in emulators](https://firebase.google.com/docs/firestore/security/test-rules-emulator). Cover guest traffic, cross-account access, forged IDs, extra fields, oversized input, unverified sign-in, concurrent devices, account switching, offline edits, expired records and interrupted deletion. Use synthetic fixtures. Require zero unauthorized reads or writes and zero excluded fields in requests, diagnostics or storage.

## 5. Multilingual recognition and independent validation

**S1 · Improve the readers.** [Build 39 media evaluation](MEDIA_EVALUATION.md#build-39-hinglish-comparison) reports 31.12% character error on 80 technical Hinglish clips and 15.96% word error on 84 spontaneous Hindi clips. These metrics use different samples and units. Neither measures scam detection accuracy. Keep Hindi, Marathi and Hinglish labelled experimental until their own tests pass.

1. Recruit consenting speakers for each language across regions, ages and devices. Include code switching, background noise, low bandwidth, fast speech and pauses. Separate clean files from audio passed through each live transport. Keep development, tuning and final tests disjoint by speaker and script family. Document dataset rights and withdrawal procedures.
2. Have two fluent reviewers independently annotate original wording, intended action, negation, amounts, speaker, demand end and simulated compliance time. Resolve disagreements before testing. Compare masked original, mixed and English spellings. Score script rendering separately from recognition and intent.
3. Benchmark existing models first. Prioritize lost negatives, Marathi inflection, Roman/Devanagari variants, spoken digits, banking terms and short requests. Compare streaming segmentation, language-specific decoding and vocabulary updates on development data. Pin the winning model, runtime, normalization, detector version and thresholds. Keep manual correction for files and disable live automation on uncertain speech.
4. An independent evaluator runs the frozen release candidate on unseen data. Exclude demos, public development clips, Practice pairs and generated regressions. Publish confusion matrices, misses, false warnings, abstentions, critical errors, latency, device strata and 95% intervals. Count an unreadable supported scam as a miss. Report unedited and corrected paths separately. Retuning requires a fresh holdout.

### Proposed release thresholds

These are targets. The first rows retain [revision 4 thresholds](PRD.md#release-gates). The stricter speech and automatic-action criteria are proposed additions. Passing one language, input type, device class or provider does not qualify another.

| Gate | Minimum evidence and pass condition |
| --- | --- |
| Text | Per language, ≥45 of 50 scams at Danger and ≤1 of 50 genuine messages at Danger. Run the [independent Core harness](CORE_EVALUATION.md) on at least 400 held-out messages |
| UPI | 120 independent cases, 30 per payment group. All correct with zero external actions |
| OCR and speech | Repeat the 50 scam + 50 genuine criterion per supported language and modality, before user edits. English-only OCR until separately qualified. For speech include ≥20 unseen speakers per language per mode |
| Critical meaning | Per promoted speech language and mode, ≥95 of 100 labelled action and polarity pairs correct, including ≥30 protective or negated examples. Zero protective examples eligible for automatic ending. Report amount errors separately. Never present ASR amounts as verified |
| Speed | On each supported tier, p95 cold Help ≤2 s, text result ≤500 ms and file transcription time below 0.8× duration. Report p95 memory, battery change and thermal state over repeated runs |
| Live warnings | Per language and provider, ≥40 of 50 actionable calls warned before simulated compliance. p95 from decisive phrase end to delivered alert ≤5 s. Count missed and late alerts separately. Retain the 31 s demand, 36 s warning and 47 s compliance regression |
| Auto-end shadow trial | Per proposed language and provider, ≥1,000 independent genuine calls with zero false would-be ends, plus ≥100 pre-labelled eligible scam calls with ≥80 correct countdowns. Measure actual time remaining before harm. Report uncertainty even when observed failures are zero |
| Action safety | In controlled calls, zero wrong-call, protected-call, post-cancel, post-withdrawal or duplicate actions. Confirm every expected disconnect on both endpoints. No rollout from shadow evidence alone |
| Usability | Repeat the [32-person pilot](PRD.md#user-study) with eight per language, older adults, newer UPI users and TalkBack users. Require ≥80% independent verification, ≥10 percentage points improvement, ≤5 points loss of genuine-task completion and ≥28 of 32 finding Help unaided in 20 s |

## 6. Physical-device acceptance plan

[Build 54](BUILD54.md) provides a development runner for physical USB devices and separate emulator checks. These runs support the D1 and D6 exercises. Keep the stock-device trial with developer options off, manual accessibility review and production evidence separate.

QA maintains a matrix with build digest, device, firmware, API, RAM, language, model, transport, carrier where applicable, route, expected outcome, observed outcome and defect reference. Use non-identifying fixture IDs. Mark untested combinations **Unverified**. Emulator results never fill hardware rows.

| ID | Exercise | Required result |
| --- | --- | --- |
| D1 | Stock phones across at least three vendors, 4 GB, 6–8 GB and higher-memory tiers, APIs 31, 33, 34, 35, 36 and current stable. Include an Indian dual-SIM device. Install and upgrade with developer options off and no Shizuku | Standard offline and Connected guest flows work with all roles denied. No setup dependency. Help, payment checks, file review and saved summaries survive applicable upgrades |
| D2 | Each supported screening configuration, 50 eligible incoming test calls across allow, block, unmatched, conflict, cold start and simulated lookup failure. Separately check withheld numbers, known contacts, role loss and no callback | Zero incorrect rejections, zero missed platform deadlines for delivered calls. Record actual callback coverage separately from decisions |
| D3 | Locked and unlocked dialler, incoming and outgoing, call waiting, held calls, conference, SIM selection, role replacement, app restart and stale actions. Use fake emergency and callback events only | Basic calling remains available. No intervention on excluded sessions. No live emergency or helpline test calls |
| D4 | For each claimed device, OS, provider and route, ten consecutive consented calls including one ≥10 minutes. Exercise earpiece, speaker and Bluetooth separately. Use different phrases at each end | Verify remote and local channels, timings and gap reporting. Any silent loss reported as coverage, crash or severe thermal event blocks the combination |
| D5 | Withdraw consent during countdown, hit Keep call at expiry, lock screen, change route, lose service, inject a delayed result, block alerts, add a second call or kill the process | No stale action, background restart or cross-call data. A new call starts disarmed. Normal call control remains available |
| D6 | Test airplane mode, low storage, corrupt models, 200% font, TalkBack, recents, backup, vendor transfer, log output, network inspection, PDF expiry and account deletion on two devices | No private content leakage or resurrection. Guest and Standard make zero app-initiated network requests. Online activity matches the disclosed function only |

## 7. Delivery order and ownership

| Milestone | Lead | Work and exit evidence | Depends on |
| --- | --- | --- | --- |
| M0 · Baseline | Android + QA | Record the full working tree in a reproducible candidate. Rebuild Standard and Lab, extend package scans, remove bridge build hooks and demonstrate D1 on stock hardware | Build 39 snapshot |
| M1 · Screening | Android | Connected guest build, C1, manual C2 checklist and D2. Publish the tested limits of incoming coverage | M0 |
| M2 · Language and Core | Speech + independent evaluation | S1, text, payment, file and usability results. Promote features individually | Start recruitment at M0 |
| M3 · Accounts | Backend + privacy | F1–F3, staging emulator tests, two-device sync, deletion website and D6. Keep account UI disabled until all pass | M0 and approved data map |
| M4 · Phone app | Telecom + QA | Complete optional dialler, manual controls, D3 and distribution review. If rejected, retain screening and external phone controls | M1 |
| M5 · Live warning pilot | Media + Telecom | L1 and L2 on two real endpoints, D4 and D5, per-language live evaluation. Partner cellular work has a separate approval and matrix | M0, consent review, eligible speech model and provider |
| M6 · Automatic ending | Safety + QA | L3 in shadow mode, independent review, then controlled disconnect validation. Require M4 or partner control for cellular calls | M5 for each provider and language |
| M7 · Production decision | Release owner | Sign an approval record for each exact configuration below. Hold or remove any unqualified capability | Relevant milestones only |

**First engineering iteration.** Freeze the Build 39 inputs, run the clean build and scan, create the capability screen and injectable screening policy, test deadline and denial behaviour, then demonstrate one allowed and one explicitly blocked test call on an unmodified phone. In parallel, reserve physical devices, freeze the evaluation protocol and seek a manufacturer feasibility decision. Do not delay the offline candidate for the partner response.

## 8. Production approval and rollback

| Candidate | Minimum milestones for review | What can remain on hold |
| --- | --- | --- |
| Standard offline | M0, M2 for included tools and languages, D1, applicable D6 checks and M7 | All phone, internet and account features |
| Connected with screening | Standard requirements plus M1, D2 and screening policy review | Accounts, replacement dialler and live analysis |
| Connected with accounts or dialler | Screening candidate plus M3 for accounts or M4 for dialler, both if both ship | Live speech and automatic ending |
| Live warnings | Relevant base requirements plus M5 and provider-specific approval | Automatic ending |
| Active-call automatic ending | Live warnings plus M6, separate sign-off and rollback rehearsal | Every provider, language and route outside the approved matrix |

- [ ] **Engineering** records source revision, dependency and model licences, reproducible commands, release signing provenance, APK or AAB digests, native alignment checks, test counts and unresolved defects. Recheck target SDK and distribution requirements at submission.
- [ ] **QA and independent reviewers** sign the device matrix, per-language results, accessibility and failure cases. Two fluent speakers review critical copy for each language. Verify help destinations on Indian devices without placing test calls to public services.
- [ ] **Privacy and legal reviewers** approve data handling, retention, consent and withdrawal, partner terms, sensitive permissions and store disclosures. Reconcile [Play user-data requirements](https://support.google.com/googleplay/android-developer/answer/10144311), account deletion and the actual network trace. Store acceptance remains an external decision.
- [ ] **Release owner** records Go, Hold or Excluded per package, language, provider and device class. Require channel approval, closed testing and a staged rollout with review at 1%, 5%, 25% and 100% where supported. Keep pilot capabilities out of public binaries until approved.
- [ ] **Operations** rehearses rollback. Any unintended disconnect, emergency interference, unauthorized exposure, missed screening deadline pattern or false claim of coverage halts expansion. Disable affected online functions server-side. Use short-lived, signed approval for pilot automation and fail to manual controls when it expires or cannot be verified. Ship a corrected build for offline defects. Never remotely disable basic calling or Help.

**Approval record template** · Candidate and digest · package and channel · allowed features and limitations · language/model/device matrix · evidence links · outstanding defects · rollback owner and tested procedure · engineering, independent QA, privacy and release signatures · date and decision.

**Current decision** · Development previews only. No physical-device certification, independent accuracy sign-off, manufacturer agreement, live-call access or production approval is assumed.
