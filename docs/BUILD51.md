# CyberSentinel Build 51

This Android 12+ arm64 preview uses version code 51 for Standard, Connected, Guard and Lab. Guard is version `1.26.0-guard`. The other three share `1.26.0-dec-preview` with the relevant track suffix. The separate Phone and Pilot experiments keep their own version numbers.

## What to try

| On the phone | Expected behavior |
| --- | --- |
| Check “I already shared my OTP.” | Confirm with **Yes, show recovery steps** to open the credential checklist. Closing it clears that selection. |
| Check “Money was debited.” or “I shared my screen.” | Open the matching checklist in one tap. No call, report or external action starts automatically. |
| Check “I already paid. Now tell me your PIN immediately.” | The danger warning stays visible alongside recovery help. |
| Check “I sent the meeting notes.” or “I never shared my OTP.” | No recovery suggestion. The general Help entry remains available. |
| Paste a message with a web link | The result explains that the destination was not checked. The checker leaves the link unopened. |
| Review a screenshot for ₹1,000 and add a UPI request for ₹1,000.01 | The difference appears only after you confirm the two items belong together. Undo removes the warning. Try both orders, correct the reading or leave the amount blank. |

The recovery rules cover specific English, Hindi, Marathi and Hinglish statements. They can miss other phrasing. They run on manual or shared inputs and confirmed media. Live speech and Practice do not use these suggestions. Recovery choices and the screenshot amount stay out of saved summaries and reports. The UPI request amount still has its own save control. Differences use whole paise, leave payment direction unchanged and never prove fraud.

## Protection status and upgrades

Home separates offline message and UPI checks from local number screening where available. **Saved checks** replaces **Call logs**. Existing saved summaries retain their original expiry. After a version upgrade, review screening in **System**. The existing upgrade policy retains number rules and turns off both screening switches until you enable them again.

Guard shows direct SIM calls separately. They have no speech analysis. The [Guard setup guide](GUARD_BUILD50.md) covers the phone and screening roles, number rules, Tiny and the optional private gateway. Normal calls and Help remain available without completing gateway setup.

The Home checklist reads local state only. In **System**, check the pairing, default phone role, call notifications, channel and verified Tiny pack. Base cannot replace Tiny for live checks. **Test connection** verifies the paired server without placing a call. A callback requires an explicit destination and confirmation. Guard checks the saved pairing, number exclusions and local requirements, verifies the server's callback capability and rechecks local readiness before sending the request. Both participants still need to agree to analysis. Charges can apply to an actual callback.

## Model export

Build 51 preserves the classifier parameters and removes the embedded metrics and held-out messages. The packaged model SHA-256 is `441634b2cc027e657af281282d21f294466e6e49fafd9cc514aca72f9848d830`. The [training guide](../ml/README.md) describes separate synthetic probability fixtures for both Kotlin tests. Package inspection checks the model fields and digest. The export regression also scans APKs and bundles for the held-out team messages and a synthetic marker.

## Reproduce the local checks

Use the existing Android toolchain with JDK 21, SDK 36, build tools on PATH, NDK 28.2.13676358, CMake 3.22.1 and the Gradle dependencies cached. Use Python 3.12 or later with the training dependencies, Node.js and the gateway dependencies installed.

```sh
ML_PYTHON=/path/to/training-venv/bin/python ./scripts/test-build51.sh
```

This runs the source and host checks, JVM tests, release lint, instrumentation builds, ordinary and Guard package inspections, Standard isolation checks and the model scan. It does not install anything on a device. Install the debug APK under `app/build/outputs/apk/<track>/debug` for a local preview. Release APKs and bundles are unsigned.

For Android tests, use a disposable API 36 arm64 emulator. After building the test APKs, the following example exercises the Guard dashboard, recovery and amount flows. Set `ANDROID_SERIAL` to the disposable emulator first.

```sh
adb install -r app/build/outputs/apk/guard/debug/app-guard-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/guard/debug/app-guard-debug-androidTest.apk
base=com.example.scamcallmonitor
adb shell am instrument -w -e class "$base.GatewayDashboardTest,$base.Build51FlowTest,$base.media.ScreenshotFlowTest" "$base.guard.test/androidx.test.runner.AndroidJUnitRunner"
```

The [Guard test procedure](GUARD_BUILD50.md#build-and-reproduce-the-checks) uses a local server, synthetic GSM calls and a fake provider. It temporarily changes default roles on a disposable emulator and writes synthetic test data. Run both the default and Keep cases with the original deadline.

This development preview has no production approval. [Independent evaluation](CORE_EVALUATION.md), physical devices, real provider behavior and [release review](M7_RELEASE_REVIEW.md) require separate evidence for this build. Earlier approval records and measurements do not transfer to this model digest.
