# CyberSentinel on the December branch

## Real calls

### Live SIM scam detection with OnPhone 3

[Download the OnPhone 3 APK](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.3/CyberSentinel-OnPhone.apk) for an Android 12+ ARM64 phone. English speech and scam checks run on the phone without Shizuku or a Gemini API key. The test uses Android Wireless debugging for caller audio.

1. Install the APK or update a matching OnPhone installation to keep saved transcripts. Go to **Home → Live SIM scam detection**. Enable call reminders if you want a shortcut when you dial or answer.
2. Follow the [Wireless debugging pairing steps](app/src/onPhone/README.md#onphone-3-setup) on trusted Wi-Fi. Pairing grants broad debugging access. Select **Remember this phone’s debugging pairing for up to 30 days** to reuse your pairing after the app restarts.
3. Once a SIM call connects, open the live check. Get everyone’s agreement to transcription and saving text, then tap **Start for this call**. Wait for **Listening** and keep the live screen open. Ask the caller to use fictional English phrases and pause between sentences.
4. If a reminder opens setup, check that Wireless debugging is on. Enter the current connection port and tap **Check connection**. If Android revoked or expired the pairing, pair again with a new code.
5. When finished, tap **Disconnect and forget pairing**, remove **CyberSentinel-local-test** from Android’s paired devices and turn Wireless debugging off.

See the [OnPhone 3 test coverage](app/src/onPhone/README.md#test-coverage) and [release checksum](https://github.com/Prajyotsna1/CyberSentinal/releases/tag/v1.31.0-onphone.3). The earlier [device test report](scripts/sim-audio-check/README.md) distinguishes a USB-launched live call from the standalone emulator test.

### Other test builds

Use the separate **Guard** and **Pilot · Device** builds below for testing. Standard provides manual help and Connected adds optional number screening. The ordinary Pilot preview runs simulations. The Android [call audio restrictions](https://developer.android.com/media/platform/sharing-audio-input#voice_call_ordinary_app) apply even when Guard is the default phone.

### SIM calls and incoming screening

Build with `./gradlew :app:assembleGuardDebug`. Install `app/build/outputs/apk/guard/debug/app-guard-debug.apk`. On first launch, choose a language and finish or skip the tour.

1. On Home choose **Call setup → Allow call alerts → Choose default phone**. Confirm Guard in Android and grant phone controls if requested. This replaces the current dialler. Before selection, **Dial pad** hands the reviewed number to your current phone app. During a call, Home offers **Return to call**.
2. On **Android 15 or newer**, choose **Automatic app warnings → Open Usage access**. Select **CyberSentinel Guard** if Android shows a list, then enable Usage access. This system permission can reveal app history. Guard queries only the listed apps during a single connected SIM call. You can keep your current caller ID and spam app.
3. Close Guard. Android starts the phone service for incoming and outgoing calls. A failed carrier verification can trigger a caller warning. Opening a supported payment, authenticator or remote support app while connected can change the ongoing call notification to a warning. If remote support and a payment or authenticator app both open, the warning advises stopping screen sharing. The **End call** button stays under your control. No second phone, gateway, internet connection, speech model or extra subscription is needed. Your normal carrier plan applies.
4. For optional number rules, separately choose **Call protection → Choose screening app**. Confirm the caller ID and spam app change, then tap **Enable screening**. Add rules under **Number rules**. Rejection requires a separate opt-in.
5. For a manual speech-related check, unlock the screen and tap **Check caller’s words** during one active ordinary call. Tap requests such as **Asked for OTP** and **Urgent**, or enter a short phrase without private details. The offline result updates as you edit. **Close and clear**, leaving the screen, switching lines, holding the call or locking the phone clears the entry.

**Limits and privacy.** Guard cannot hear SIM conversations, read codes, see screens, confirm a transfer or determine if a caller asked you to open an app. Legitimate activity may trigger an alert. Calls with no matching signal may still be scams. Android can delay or suppress notifications. To turn off app checks, revoke Guard’s **Usage access** in Android Settings. To restore your previous phone app, use **Settings → Apps → Default apps → Phone app**. See [supported apps and test procedure](docs/GUARD_BUILD50.md#b--automatic-app-warnings).

### Listen to a speakerphone call with a second phone

1. Use the Pilot Device APK below on a **separate idle phone**. Install the [verified Tiny model](THIRD_PARTY_NOTICES.md#optional-file-transcription) in Pilot under **System → Offline speech**. No gateway, internet connection, special Android role or app on the calling phone is needed.
2. Ask everyone on the call and within earshot for permission. In a private setting put the calling phone on speaker. Open **Pilot → Speakerphone check** on the second phone. Allow the microphone, confirm everyone agrees and tap **Start check**. Keep the screen visible near the speaker. Check the sound indicator and the number of processed phrases.
3. This experimental English check uses the second phone’s microphone. It cannot distinguish the caller from nearby voices. It can miss scams and flag innocent speech. It displays warnings only. Pilot stores no recording or transcript. **Stop check** as soon as anyone withdraws or the call ends. The listener cannot see when the other phone hangs up. Leaving the screen, locking it, a detected withdrawal or the 15-minute limit also stops the check.

### Wi-Fi calls between two phones

Use the same Pilot Device build on two Android 12+ arm64 phones on trusted private Wi-Fi. Both must be able to reach each other on the same IPv4 subnet. Guest networks may block this. There is no desktop pairing service, provider, public server or phone number. This mode does not place SIM or emergency calls.

```sh
./gradlew -PdeviceCalls=true -PpilotLan=true :app:assemblePilotDebug
```

Install `app/build/lanCalls/outputs/apk/pilot/debug/app-pilot-debug.apk` on both phones. Guard Home can open Pilot when both apps share a signing certificate.

1. Open **Pilot → Wi-Fi call** on both phones. Allow microphone and call alerts. For optional English warnings install Tiny under **System → Offline speech** on both phones.
2. On one phone select **Create call**. On the other tap **Scan invitation QR**, allow camera access and scan within 90 seconds. Tap **Join call**. Alternatively use **Share private invitation** and paste it in the invitation field on the other phone. Only send it privately to the intended caller. A messaging app or keyboard may retain a copy. Anyone on this network with the invitation can join once.
3. The phones use a short-lived certificate and random secret from the QR to exchange WebRTC connection details over TLS. Call audio goes directly between the phones. Each can see the other’s network address. Voice checks start only after both choose the same language, agree and read the prompted phrases in order. Keep the call screen visible and use headsets. Either person can stop checks or end the call. No automatic hangup trials are available in this build. See [Pilot language packs](docs/M4_M5_BUILD47.md#setup) for further languages. The desktop invitation steps in older lab guides apply only to the separate lab build.

### Optional gateway and tests

The free modes above work independently of the gateway. From `gateway/` run `npm ci --ignore-scripts` if needed and `npm run local` to check a synthetic two-track stream, pairing, withdrawal and disabled callbacks on loopback. It exits when done. A local test cannot route ordinary SIM audio. A [real provider route](docs/GUARD_BUILD50.md#c--optional-private-provider-route) requires a public HTTPS host, a carrier gateway number, credentials and consent. Charges may apply.

For Android integration checks use two disposable emulators with Tiny installed. Add `:app:assemblePilotDebugAndroidTest` to the LAN build and run `python3 -B scripts/test-pilot-pair.py --lan --scenario transfer emulator-5574 emulator-5576` with your emulator serials. This checks QR encoding and decoding, pairing, calibration, a spoken fixture and a visible warning. Run the `SpeakerTest` instrumentation class on a microphone-disabled emulator with Tiny. For [Guard](docs/GUARD_BUILD50.md#build-and-reproduce-the-checks), add `--warn` to the Tiny exercise to check live warnings without automatic hangup.

## Preview and earlier builds

**Compose UI preview** uses [Compose BOM 2026.12.00](https://developer.android.com/develop/ui/compose/bom), Material 3 1.5.0 and four [Suiss Kotlin components](https://suiss.app/ui/docs/installation). Dark mode is the default. **System → Appearance** also offers Light and Device, and keeps existing selections. Windows at least 600 dp wide use a navigation rail. The [component sources](app/src/main/java/com/example/scamcallmonitor/ui/suiss) use Material colors and typography directly. No separate command is needed to install them.

**First launch** plays a silent, seven-second introduction with the gold glass crest. The four screens cover manual checks, an example OTP request, a sample UPI payment and access. Use the language menu at any step. **Skip** and **Finish** both dismiss the tour on future launches. **System → Replay the tour** opens the explanation again without asking for permissions. Android’s animation setting controls playback. The Help shortcut and shared text go straight to their respective screens.

**Optional access** stays collapsed on the final screen. Standard needs no runtime permissions for these checks. In Connected and Guard, expand **Call protection** to review what choosing a screening app changes. Android’s chooser opens only when requested. Enabling screening takes a separate tap. Blocking rules stay in System. In Lab, **Test monitoring** asks for consent before offering the call-state permission. Finish works without granting anything. Phone and Pilot exercises retain their own setup.

Build this preview with Android SDK Platform 37.0. The minimum and target SDKs are still 31 and 36. The current [dependency inventory](gradle/runtime-artifacts.csv) is separate from the frozen Build 56 evidence. Run `./gradlew --no-configuration-cache -I scripts/check-release-dependencies.gradle :app:checkReleaseDependencies` to compare both release classpaths against the current pins.

**[Build 56 · Smaller APKs and speech verification](docs/BUILD56.md)** enables release shrinking for Standard and Connected, changes Home press feedback on Android 16 and verifies short Hindi, Marathi and Hinglish recordings with a second acoustic model. Both APKs passed in-place upgrade checks on the Nothing A001. Production distribution remains on Hold.

**[Build 55 · Speech performance and release checks](docs/BUILD55.md)** adds hardware-accelerated offline recognition on supported phones, measured queue and file regressions, repeatable release builds and controlled local APK staging. Standard and Connected require independent approval before distribution.

**[Build 54 · Device testing, accessibility and privacy](docs/BUILD54.md)** adds a USB verification runner, large-text and screen-reader improvements, stronger screen and editor privacy, and checks for private data in app logs, storage and exported packages. Android 12+ arm64 preview.

**[Build 53 · Multilingual checks and Practice](docs/BUILD53.md)** adds investment, task, job, loan and transfer warnings. Compare selected labels in **Saved checks** and use new Practice examples for topics you missed. Android 12+ arm64 preview.

**[Build 52 · Live speech](docs/BUILD52.md)** improves continuous speech handling in Guard and the private WebRTC Pilot. Tiny loads once per call. Battery Saver and thermal pressure reduce speculative reads. An optional gateway text command lets the other participant withdraw consent.

**[Build 51 · Recovery and protection status](docs/BUILD51.md)** adds recovery prompts for reported loss, credential sharing and screen access. Home shows which features are available. Link a reviewed screenshot to a UPI request to compare amounts. Guard checks local setup and verifies the paired server before requesting a callback. The classifier now ships without evaluation messages. Android 12+ arm64 preview.

**Build 50 · CyberSentinel Guard** combines [SIM call protection and an optional private voice gateway](docs/GUARD_BUILD50.md) in a separate app for Android 12+ arm64. Direct calls support local screening, caller warnings and manual call controls. Only calls routed through the configured gateway support live English speech checks and an optional automatic hangup. Neither path needs Shizuku. Test release only.

**M7 · Production review** covers compact Standard and Connected screening. Both remain on Hold. The [review guide](docs/M7_RELEASE_REVIEW.md) covers clean rebuilds, qualification worksheets, signature checks, rollout stages and rollback. Run `python3 scripts/test-release.py`, `python3 scripts/test-evaluation.py` and `python3 scripts/test-emulator-checks.py` for local checks without production credentials.

See the [Android 15 and 16 retest](docs/ANDROID_15_16_RETEST.md) for the integrated speech fix, emulator setup and results for Builds 47 and 48.

**Build 49 · Private WebRTC calls** adds [a controlled automatic hangup trial](docs/M6_BUILD49.md) to the device Pilot. Regular invitations still give warnings and manual controls. A trial needs two consenting clients and an explicit grant from the private pairing host. The normal app and cellular calls have no speech-triggered hangup.

**Build 48 · Automatic ending practice** adds the [M6 shadow exercise](docs/M6_BUILD48.md) to the offline Pilot only. Run `./scripts/preview-emulator.sh emulator-5554 pilot` with your emulator serial and open **System → Automatic ending · practice**. The ten-second timer reports what would have happened. It cannot disconnect a call. Use the normal build without `-PdeviceCalls=true`.

**Build 47 · Phone and Pilot** extends the two internal device apps. Follow the [Build 47 setup and tests](docs/M4_M5_BUILD47.md) for the emulator modem, paired internet calls and spoken language options. Current package checks put Phone in `out/m47/apks/` and Pilot in `out/build56/device/`. Standard, Connected, Lab and the offline previews keep their separate package IDs.

**Build 46 · Device tests** adds [manual Android Telecom controls and a private two-client internet call](docs/M4_M5_BUILD46.md). These require `-PdeviceCalls=true` and use separate debug app IDs. Use disposable test devices. The Phone build can replace your default dialler. The Pilot build uses the microphone and network for a joined call.

**Build 45 · Phone and Pilot** adds [two separate debug previews](docs/M4_M5_BUILD45.md). Run `./scripts/preview-emulator.sh emulator-5554 phone` for **System → Phone preview** or `./scripts/preview-emulator.sh emulator-5554 pilot` for **System → Warning pilot**. Both use simulated calls. The regular installations keep their existing data and version.

**Build 44** runs without Shizuku. See the [real recording and account checks](docs/M2_M3_BUILD44.md) for the Hindi and Marathi results, regression runner and remaining work. All three regular apps stay offline. For optional call screening, use the [Connected setup and emulator exercise](docs/M0_M1.md). For manual help during a call, choose **Home → Help during a call** in any build. The original prototype instructions at the end of this guide are historical only.

See the [build 39 checks](docs/MILESTONE_AUDIT.md#build-39-checks) for each milestone and its remaining checks. Use the [December development plan](docs/DEVELOPMENT_PLAN.md) for the build, emulator checks and outstanding release work. The current preview uses the `:app:standardDebug` variant on an arm64 Android 12 or newer emulator. Run the commands from the repository root with JDK 21, Android SDK Platform 37.0 (`platforms;android-37.0`), Build Tools 36.0.0, NDK 28.2.13676358, CMake 3.22.1 and `adb` on the path.

```sh
adb devices -l
./scripts/preview-emulator.sh emulator-5554
```

The script builds and installs in place. Use the serial of the local emulator shown by ADB. The Home checker, QR decoder, **Help now** and recovery instructions work without setup. Choose **Help now → I lost money or saw a debit** to review the financial route. Use the automated tests for external actions. Do not dial a helpline for testing.

### Update and test an emulator

With dependencies cached locally, put the emulator in airplane mode and disable Wi-Fi for the offline checks. Run either command for the chosen variant. Each command builds offline, runs its JVM suite, installs the matching app and test APKs in place, runs instrumentation on the selected emulator and reopens the app after a successful test count. Standard, Lab and Connected keep separate data. Use the same debug signing key for upgrades. The optional recognition tests below run separately.

```sh
./scripts/preview-emulator.sh emulator-5554 standard --test
./scripts/preview-emulator.sh emulator-5554 connected --test
./scripts/preview-emulator.sh emulator-5554 lab --test
```

On **Home**, tap the translation icon to change the display language. The information icon beside the checker lists supported inputs and file limits. **Tips** groups the daily tip and Practice under **Basics**, individual guides under **Scam types**, and reporting options under **Get help**. In **System**, tap an offline tool to expand its setup controls.

**Home** accepts English, Hindi, Marathi and Roman Hinglish independently of the display language. Compare “Never share your OTP” with “Warning! Your account will be blocked. Tell me your OTP.” Open **Show observed cues** on the warning and check the order and sources. Start a fresh check before leaving Home.

Try the courier demo and compare it with **Account reminder**. Watch for the PIN request at 00:09 and pressure at 00:12. Clearing the conversation leaves the clock and evidence intact. Ending the demo clears both. These are synthetic examples and monitoring stays Off.

### Offline payment regression

On a disposable emulator, copy the [₹2,000 test image](docs/evidence/qr-2000-test.png) and the [unsupported QR](docs/evidence/qr-unsupported-test.png) into Pictures. The first uses a fictitious `@invalid` payee. The second contains plain text. These examples are reserved for development.

```sh
serial=emulator-5554
for name in qr-2000-test.png qr-unsupported-test.png; do
  adb -s "$serial" shell test ! -e "/sdcard/Pictures/$name" || continue
  adb -s "$serial" push "docs/evidence/$name" "/sdcard/Pictures/$name"
  adb -s "$serial" shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/$name"
done
```

Select the ₹2,000 image in the Home checker. Choose **Receive**, then **Pay**. The mismatch should disappear while the masked request stays available. Choose **New check** and select the unsupported image. Look for a limitation, a manual route and no previous amount. Clear the check before continuing.

To try the linked checker, share or enter the synthetic text `Enter your UPI PIN to receive a refund`. Choose **Add to this check**, tap **UPI QR** and pick a synthetic payment QR, or paste `upi://pay?pa=csfixture@invalid&am=2000&cu=INR`. Confirm with **Link items**. Switch from **Receive** to **Pay** and verify that the separate PIN warning stays visible. Choose **Undo link** and **New check** to reset. Use test fixtures only.

To test a single shared or pasted message, use both lines below in one check. Keep the payment link at the end of its line. Choose **Receive** and check for the direction warning. Choose **Pay** and check that the PIN warning returns. Append `&am=5` to the link and repeat. The amount and choices should disappear. The PIN warning and a payment limitation should remain.

```text
Enter your UPI PIN to receive a refund.
upi://pay?pa=csfixture@invalid&am=2000&cu=INR
```

**Review summary** opens a local preview after a successful check. Deselect any observations you want to omit. A payment amount is excluded until you check the confirmation box. Cancel and check **Saved checks**, then repeat with Save. From Saved checks, choose Change to review the saved labels, change payment intent or omit the amount. Correcting a check keeps its original 30-day expiry. Delete affects only the selected local summary. Use only synthetic test data.

Save a synthetic warning and a separate UPI request with **Pay** selected. **Saved checks** shows **Warnings** and **UPI payments** with counts when they narrow the list. Check each filter, then return to **All**. An entry can match both filters. Older unverified records appear only in **All**.

If an upgrade has older history, open **Saved checks → Review older records**. Nothing is preselected. Choose a date and category, cancel, and check that no new entry appeared. Repeat and save. The saved copy stays marked **Unverified** and expires 30 days after import. Deleting original older records leaves saved copies in place. Removing a saved copy leaves any original available for review. The two sample topics appear in **Tips → Sample scenarios**.

**System → Privacy and data → Delete all app data** explains what will be erased. Cancel keeps the data. **Delete permanently** closes the app and clears that installation's local data, including any app-owned downloaded packs. Copies outside the app stay unchanged. Test confirmation only on a disposable installation. The ordinary instrumentation suite uses a fake deletion request. See the [verification record](docs/DEVELOPMENT_PLAN.md#verification-record) for the separate end-to-end test.

### Media walkthrough

If a reader is missing, Home offers **Import pack** beneath the result. You can install the matching local pack there or in **System**. After successful import, select the file to check. The app does not reopen it automatically. When adding a file to an existing check, **Retry** lets you choose a different input without losing the first result. **Cancel** returns to that result.

**For Hindi, Marathi or Hinglish**, import the matching speech packs first if you use the compact APK. Choose the recording language under **Home → Audio file**. The older local `app/build/outputs/preview42/app-standard-hindi-marathi.apk` includes the Hindi and Marathi models and labels this action **Check an audio file**. Choose **Hinglish** for mixed speech. A line may read “अपना OTP share मत करो”. Technical names can use Latin letters, while common loanwords in longer Hindi explanations can stay in Devanagari.

On each line, **Use original spelling** shows the masked transcription. **Use English spellings** converts more recognized English terms to Latin script. **Use mixed spelling** returns to the suggested mix when all three choices are distinct. The buttons only appear when the wording would change. Editing the line hides the choices. Listen for missing negatives, names and amounts before confirming. An incomplete reading or an inability to check a file does not establish safety. See the [test results and limitations](docs/MEDIA_EVALUATION.md#build-39-hinglish-comparison).

The normal Gradle build is compact. Import the [matching language files](THIRD_PARTY_NOTICES.md#indic-speech) under **System → Offline speech** for the same recognition. Keep Hindi and Marathi installed together. Tiny and Base share a third slot for English and multilingual fallback. Removing an imported pack affects only its own slot. Bundled weights are part of the APK.

To build the offline APKs, provide a folder containing only the two pinned ONNX files. The development copy is in `out/indic-models` when locally provisioned. The build verifies both file digests. No app or build step downloads the language models.

```sh
export ORG_GRADLE_PROJECT_indicModels="$PWD/out/indic-models"
./gradlew --offline :app:assembleStandardDebug :app:assembleLabDebug
./scripts/check-standard.sh debug
./scripts/check-standard.sh release
# Keep this variable set when using preview-emulator.sh for this build.
```

Unset `ORG_GRADLE_PROJECT_indicModels` to return to the compact build. Both app variants store imports independently. The following English walkthrough requires a Whisper pack in either build. These steps use synthetic input on `CyberSentinel_API_36`. For a new test device, place the [pinned multilingual Tiny or Base file](THIRD_PARTY_NOTICES.md#optional-file-transcription) and a test recording in Downloads.

```sh
adb -s emulator-5554 push /path/to/ggml-tiny.bin /sdcard/Download/cs-ggml-tiny.bin
adb -s emulator-5554 push app/src/androidTest/assets/audio/en.m4a /sdcard/Download/cs-test.m4a
```

1. Open **System → Offline speech**. Choose Tiny or Base, then **Import pack** in that section. In Android Files choose Downloads and the matching model. A known phrase must pass. Installing Base replaces Tiny and vice versa. The screenshot pack is separate.
2. Open **Home → Audio file → English**. Select `cs-test.m4a`. Mono and stereo WAV (integer PCM or 32-bit IEEE float) and AAC in M4A are accepted up to 10 minutes and 50,000,000 bytes. Opus is disabled. For Hindi, Marathi or a Hindi-English mix, choose **हिन्दी**, **मराठी** or **Hinglish**. These are experimental. Unrecognized English terms may still appear in Devanagari. Short recordings may return only some words. Check the original for missing negatives such as “मत” and “नका”. Correct the wording or cancel and type the message if uncertain.
3. Check the segment times and wording. A **No transcript** interval of at least two seconds may be silence or missing speech. Review the original before drawing conclusions. Cancel stays below the scrolling review. Cancel first. Repeat and change the text to “Never tell anyone your password.” Tap **Confirm and check**. Compare with the unedited synthetic demand. **Add to this check** still requires **Link items** and supports **Undo link**. Typed and selected items are separate until linked.
4. Choose **Review summary** and omit a cue. Tap **Preview redacted PDF**. Review the text and use **Change** to revise the selection. **Share PDF** opens the Android chooser. Press Back without picking a recipient. Access ends on return or after five minutes. Already copied files are outside the app’s control. Cancel does not save a check. You can also preview an existing check from **Saved checks → Change**.
5. For a screenshot with one clearly marked amount such as `INR 2,000`, correct or erase the amount separately. It is a temporary unverified note. Only the QR and UPI checker can establish payment direction. A payment amount in a report still needs separate confirmation.

With the matching debug app and Android test APK installed, run the [device comparison](docs/MEDIA_EVALUATION.md). Add `lab` as the third argument for Lab. This test uses synthetic files, keeps the active pack intact and writes only four columns to standard output.

```sh
./scripts/test-speech.sh emulator-5554 /path/to/ggml-tiny.bin > /tmp/tiny.csv
./scripts/test-speech.sh emulator-5554 /path/to/ggml-base.bin > /tmp/base.csv
```

### Lab simulation walkthrough

Run `./scripts/preview-emulator.sh emulator-5554 lab` and open **System → Lab · Simulated call**. Leave **Test monitoring** Off. The separate Lab app uses synthetic events and needs no phone permission for this exercise. The route names select simulated conditions. No microphone, call audio, dialler or notification is used.

1. Pick **Transfer demand** and a simulated route. Leave recordings and the timer unchecked for manual steps. Check both consent boxes. **Start simulation** stays unavailable until the detector check passes. **Preview vibration** offers separate Caution and Danger taps, subject to device settings.
2. On Home tap **Next event · 00:31**. Expect Danger once. Try dismissing it. The timer stays at 00:31. **Finish call · 00:47** shows the completed exercise. **Exit simulation → Saved checks** shows only the latest completed script in a separate temporary card. Clear that card. Repeat with **Bank advice** and check that Danger stays absent.
3. Before exiting a completed transfer demand, choose **Try a sample QR**. The in-memory sample shows ₹2,000. Select **Money requested**, then **Link items**. Receive shows an outgoing payment, Pay keeps the request warning and **Undo link** removes the call detail. There is no Save or Share action in this exercise.
4. On another run, press **Request simulated hang-up**. Check that the call is still active. **Simulate rejection** or wait ten seconds for dialler guidance. Request again and choose **Simulate confirmation**. Only the current pending request can end this exercise. The separate scripted end at 00:47 represents a normal hang-up.
5. Try **Missed call**, **Two calls**, **Simulate a route change** and **Test interruptions**. Check the reason and gap count. **Withdraw consent** in Home or System, exit, or background the app to discard pending analysis. None of these cases creates a result. **End mid-demand** tests the normal end with a queued segment. The summary can finish for at most two seconds without a new warning. An unfinished segment counts as a gap.
6. For the recorded pair, import the signed **Tiny** pack in Lab using the [Media walkthrough](#media-walkthrough). Select **Use English recordings with Whisper**. The reader must match two different English check phrases before Start becomes available. For the timed walkthrough also select **Run the 47-second timer**. Keep Home in the foreground. At 00:31 Lab submits the synthetic file for recognition. Observe whether Danger appears by 00:36 and remains visible until 00:47. Repeat with Bank advice. A failed check or queue timeout is a limitation. Disable recordings to return to text fixtures.

To repeat the optional recorded pair with the matching Lab test APK installed and Tiny imported, run `./scripts/test-lab-speech.sh emulator-5554`. The CSV measures the manual event tap through the displayed result, including test synchronization. This test uses the current Lab pack without replacing it. The [release gates](docs/PRD.md#release-gates) require separate physical-device and consent evidence.

### Build 21 screenshot walkthrough

The **Home → Screenshot** button appears when the message field is empty. The reader uses English text in this preview, regardless of which language you choose for the interface. You can continue using pasted messages, QR checks or Help without installing a pack.

1. On a development computer, obtain the [English Tesseract fast 4.1.0 file](https://github.com/tesseract-ocr/tessdata_fast/blob/4.1.0/eng.traineddata). Check the file against the [pinned size and SHA-256](THIRD_PARTY_NOTICES.md#optional-screenshot-reader). Make the file available in Downloads on the test emulator. The application has no downloader.
2. Choose **System → Screenshot text → Import pack**. Select that single file. Wait for **Installed on this device**. The reader verifies the signed preview manifest, bytes and runtime, then reads a known phrase before activating the pack. A bad replacement should leave the working copy intact.
3. Return to **Home → Screenshot**. Select a synthetic English PNG or JPEG, up to 10 MB and 20 megapixels. A test image can contain “Your account will be blocked. Tell me your OTP 784301.” Check the approximate region and masked code in **Review the text**. Cancel once and check that no result or history entry appeared.
4. Repeat, correct the reading to “Never tell anyone your OTP.” and tap **Confirm and check**. Compare with the unedited demand. Only an explicit confirmation supplies evidence. The image and wording stay out of history. **Review summary** and **Save** are separate actions. For payment amounts or direction, choose the QR tool or paste the UPI instruction.
5. Start with a typed message and choose **Add to this check → Screenshot**. After review, confirm **Link items**. **Undo link** drops the screenshot cues. Choose **System → Screenshot text → Remove pack** to test the manual fallback. The original file outside the app stays where you put it.

With the matching debug app and instrumentation APK installed, use the [optional native test](scripts/test-ocr.sh). It stages a verified test copy in a dedicated cache file, generates a synthetic image in memory and removes the test copy. Use the optional final argument `lab` for Lab.

```sh
./scripts/test-ocr.sh emulator-5554 /path/to/eng.traineddata > /tmp/ocr-results.csv
```

### Build 20 practice and check-in walkthrough

1. On Home, choose English, Hindi, Marathi or Hinglish. Open **Tips → Practice → UPI refund**. You can also enter Practice beside the demo area on Home. Starting Practice from Home leaves the current check, so finish any summary review first.
2. Read both examples and choose a response to each. The order varies. A demand for a PIN to get a refund should show Danger. Advice to keep the PIN private should show no common scam signs. Choose **Review the first message** to compare both explanations, then **Finish pair**. The topic list shows progress for this visit. The completion mark lasts only while Practice is open. Saved checks should stay unchanged.
3. Select **Home → Help now → Ask someone you trust**. Alternatively, check a synthetic message and open the same action under the result. Change the request and choose **Payment**. Only the previewed sentences can leave the app. Select **Cancel** and reopen to verify that the topic is gone.
4. To check the Android share menu with a synthetic note, tap **Choose an app**, inspect the preview and press Back without selecting a recipient. The original result or Help screen should remain. No message needs to be sent.

Home and Saved checks use a secure Android window. A black preview during a screenshot or screen share is expected. The emulator keeps displaying the app normally.

Standard installs over the December debug build with the existing signing key. Its System tab shows call monitoring Off. The optional Lab preview uses the separate package `com.example.scamcallmonitor.lab`. Run `./scripts/preview-emulator.sh emulator-5554 lab` to open it. Only Lab offers **System → Enable test setup** for foreground demo interruption. Neither APK contains live call capture. The offline build uses the dependencies already resolved by Gradle. See [verification commands](docs/PRD.md#verification-commands) for both test suites and APK checks.

The archived instructions below describe the original prototype. They do not apply to this build. Do not run the old call-capture steps on real data.

---

## Original prototype setup

This guide provides a comprehensive, step-by-step walkthrough to build, install, configure, and test **ScamCallMonitor** (Milestone 1) on your physical Android phone from scratch without root access.

---

## 📋 Prerequisites & Requirements

### 1. Hardware & Software Requirements
- **Android Phone**: Running **Android 12 (API 31)** or newer (Android 12, 13, 14, 15, or 16).
- **Wi-Fi Connection**: Phone and PC connected to the same Wi-Fi network (for wireless debugging / Shizuku pairing).
- **Secondary Phone**: To place/receive an actual carrier cellular call.
- **PC**: With **Android Studio** installed (and Java 17+ / Android SDK).
- **USB Cable** (optional if using Wireless ADB).

---

## 🚀 Step 1: Install and Start Shizuku on Your Phone

Shizuku provides elevated ADB/shell privileges (`UID 2000`) without rooting your phone.

### A. Install Shizuku
1. Open Google Play Store on your phone and install **[Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api)** (or download the APK from [GitHub Releases](https://github.com/RikkaApps/Shizuku/releases)).

### B. Enable Developer Options & Wireless Debugging
1. On your phone, go to **Settings** -> **About Phone**.
2. Tap **Build Number** 7 times until you see the message: *"You are now a developer!"*.
3. Go back to **Settings** -> **System** (or **Additional Settings**) -> **Developer Options**.
4. Enable **USB Debugging**.
5. Enable **Wireless Debugging** (toggle switch to ON, check "Always allow on this network").

### C. Start Shizuku (Wireless Debugging Method — Recommended)
1. Open the **Shizuku** app.
2. In the "Start via Wireless Debugging" section, tap **Pairing**.
3. Tap **Developer Options** (it will navigate to your settings).
4. Tap directly on the text **"Wireless debugging"** (not just the toggle) to open its details.
5. Tap **"Pair device with pairing code"**.
6. A 6-digit Wi-Fi pairing code will appear on screen and Shizuku will post a notification.
7. Pull down your notification shade, tap the Shizuku pairing notification, enter the 6-digit code, and tap **Enter**.
8. Switch back to the Shizuku app and tap **Start**.
9. The main screen will update to:
   > **"Shizuku is running"** (Version 13.5.x, ADB UID 2000).

*(Alternative: If you prefer USB cable, connect phone to PC and run `adb shell sh /sdcard/Android/data/moe.shizuku.privileged.api/start.sh`)*

---

## 🛠️ Step 2: Build & Install the App from Android Studio

1. Open **Android Studio**.
2. Click **File -> Open...** and select the folder:
   ```
   d:\major_project
   ```
3. Let Gradle sync dependencies.
4. Connect your phone via USB cable (or connect via Wireless ADB in Android Studio's Device Manager).
5. Select your physical phone in the device dropdown at the top toolbar.
6. Click the green **Run (▶)** button (or press `Shift + F10`).
7. Android Studio will build the APK, download `scrcpy-server` v4.0 into the assets, and install `com.example.scamcallmonitor` onto your phone.

---

## ⚙️ Step 3: Configure In-App Permissions

When **ScamCallMonitor** opens on your phone:

1. **Notification Permission**: Tap **Allow** when the system prompt asks to show notifications (required for background monitoring).
2. **Shizuku Permission**:
   - The UI will display: `Shizuku Status: PERMISSION REQUIRED`.
   - Tap the blue button **"Request Shizuku Permission"**.
   - A Shizuku dialog will pop up asking: *"Allow ScamCallMonitor to access Shizuku?"*.
   - Tap **"Allow all the time"**.
   - The UI will now display: `Shizuku Status: CONNECTED (GRANTED)` in green.
3. **Grant Telecom Call AppOp**:
   - Tap the button **"Grant Telecom Call AppOp via Shizuku"**.
   - You will see a toast: *"AppOp MANAGE_ONGOING_CALLS granted!"*.
   - *(Why this is needed: On Android 12+, Android Telecom only binds non-UI InCallServices if this specific AppOp is allowed).*

---

## 🔍 Step 4: Open Logcat in Android Studio

1. In Android Studio, open the **Logcat** tab at the bottom toolbar (`Alt + 6`).
2. Select your connected phone and process `com.example.scamcallmonitor`.
3. In the search filter bar at the top of Logcat, paste this exact filter:
   ```
   tag:(LIVE_AUDIO|CALL_STATE|SHIZUKU|SHELL_SERVICE|AUDIO_PIPELINE|AUDIO_DECODER|VOSK_STT|VOSK_MODEL)
   ```

---

## 🎙️ Step 5: Download Offline Vosk STT Model (One-Time Setup)

1. Open **ScamCallMonitor** on your phone.
2. In the **"LIVE SPEECH-TO-TEXT"** section, tap the button:
   > **"Download Offline STT Model (~40 MB)"**
3. Watch the progress bar as the English model is downloaded and extracted into the app's internal storage (`files/models/vosk-model-small-en-us-0.15`).
4. Once completed, the badge updates to **`READY (OFFLINE)`**.

---

## 📞 Step 6: Test Live Transcription on a Cellular Call

> [!IMPORTANT]
> Use a standard cellular/carrier phone call. Do not use WhatsApp, Telegram, or VoIP apps for this test.

1. Using a secondary phone, dial your Android phone's carrier phone number.
2. Answer the incoming call on your Android phone.
3. Speak clearly into either phone (e.g. *"Hello, this is my bank calling regarding unusual activity on your card"*).
4. Watch the phone screen:
   - **Partial Speech**: Words appear in real-time in the italicized box: `🗣️ "hello this is my bank calling"`.
   - **Transcript History**: Completed recognized sentences are finalized with timestamps: `[17:42:15] hello this is my bank calling regarding unusual activity on your card`.
   - **Logcat**: You will see `VOSK_STT` tag log lines:
     ```log
     I/VOSK_STT: Recognized sentence: "hello this is my bank calling regarding unusual activity on your card"
     ```
5. **Hang up the call**:
   - The STT engine flushes any remaining buffered speech.
   - The audio stream cleanly terminates.
   - **Zero audio files are saved to device storage.**

---

## 📜 Expected Logcat Output Sample

```log
I/CALL_STATE    : Call added: Call.Details[id: ..., state: RINGING]
I/CALL_STATE    : Call state changed to ACTIVE (4)
I/CALL_STATE    : Cellular call is now ACTIVE! Starting LiveCallMonitorService...
I/SHIZUKU       : ShellService bound successfully via Shizuku!
I/AUDIO_PIPELINE: Starting live capture pipeline (source=mic-voice-communication, codec=opus)...
I/SCRCPY_SERVER : scrcpy-server process spawned successfully!
I/SCRCPY_CLIENT : Connected! FourCC=0x6f707573 (Resolved: opus)
I/AUDIO_DECODER : Initializing MediaCodec Opus decoder (sampleRate=48000, channels=2)...
I/AUDIO_DECODER : MediaCodec Opus decoder started successfully.
I/VOSK_STT      : Loading Vosk acoustic model from /data/user/0/com.example.scamcallmonitor/files/models/vosk-model-small-en-us-0.15...
I/VOSK_STT      : Vosk STT engine initialized successfully at 16000 Hz.
I/LIVE_AUDIO    : packet received | seq=1 | size=19 | pts=0 | codec=OPUS | isConfig=true
I/LIVE_AUDIO    : packet received | seq=2 | size=82 | pts=20000 | codec=OPUS | isConfig=false
...
I/VOSK_STT      : Recognized sentence: "hello this is the fraud prevention department"
I/CALL_STATE    : Call state changed to DISCONNECTED (7)
I/CALL_STATE    : Cellular call ENDED. Stopping LiveCallMonitorService...
I/VOSK_STT      : Closing Vosk STT engine...
I/AUDIO_DECODER : Releasing MediaCodec Opus decoder...
I/LIVE_AUDIO    : Stream ended normally (EOF) | totalPackets=450
```

---

## 🔧 Troubleshooting Checklist

| Issue | Cause | Solution |
|---|---|---|
| `Shizuku Status: NOT RUNNING` | Shizuku ADB server has stopped. | Open Shizuku app and start it via Wireless Debugging. |
| Call is active, but `InCallDetectionService` never triggers | Telecom AppOp is missing on Android 12+. | Tap **"Grant Telecom Call AppOp via Shizuku"** in the app. |
| `STT Model Required` | Model not yet downloaded. | Tap **"Download Offline STT Model"** in the app while connected to Wi-Fi. |
| `Vosk model download fails` | Network timeout or no internet. | Check phone Wi-Fi connection and tap download again. |
| No speech recognized | Low volume or mute. | Ensure caller speaks at normal volume. |

---

## 🎯 Verification Criteria for Milestone 2
- [x] On-device offline Vosk STT engine integrated (`com.alphacephei:vosk-android:0.3.75`).
- [x] Streaming Opus audio decoded in real time via Android `MediaCodec`.
- [x] 48 kHz stereo decoded PCM downsampled to 16 kHz mono linear PCM.
- [x] Live partial recognition and finalized sentences displayed on Jetpack Compose UI.
- [x] Transcribed sentences logged to Logcat under tag `VOSK_STT`.
- [x] **Zero permanent audio recordings saved to disk (100% in-memory streaming & privacy-compliant).**
