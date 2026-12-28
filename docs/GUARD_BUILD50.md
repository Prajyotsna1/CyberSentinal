# CyberSentinel Guard · Build 50

Guard is a separate test app for Android 12 and newer on arm64. Its package is `com.example.scamcallmonitor.guard`. It has no Shizuku, root, microphone, accessibility service or call log permission. Standard, Connected and the private WebRTC pilot keep their own call paths.

| Call route | What Guard can do |
| --- | --- |
| Ordinary SIM number, including a direct outgoing call | Act as the Android phone app. Answer, decline or end a call manually. On eligible incoming calls, warn about a local block match or failed carrier verification. Optionally reject an exact blocked number before it rings. On Android 15+ also offer automatic warnings when selected apps come to the foreground during a call. |
| Private gateway number or approved gateway callback | Ring the subscriber's SIM through Twilio. After consent and pairing, check the other person's English speech on the phone, show warnings and optionally request that the provider end that routed call. |

Android [restricts access to call audio](https://developer.android.com/media/platform/sharing-audio-input#voice_call_ordinary_app). Selecting a [default phone](https://developer.android.com/reference/android/telecom/InCallService) or [screening service](https://developer.android.com/reference/android/telecom/CallScreeningService) does not unlock a direct SIM conversation. An incoming call to the existing mobile number still uses the first row. Dial emergency numbers directly from the phone. Never send them through this gateway.

## A · Direct SIM calls

Guard cannot read the words in Android Live Caption. On the tested Redmi 15 5G, the installed Xiaomi subtitles package also reported offline subtitles unsupported. The [phone checks](../scripts/sim-audio-check/README.md#live-caption-on-the-redmi-15-5g) document the firmware, the earlier transcript prototype and how to retest after an update.

A [separate, one-call diagnostic](../scripts/sim-audio-check/README.md#one-consented-call-with-the-debugging-account) detected the simulated scam on that Redmi using its debugging account and local speech model. This required a USB launch and participant consent. Installing Guard or making it the default dialler does not enable that diagnostic.

1. Install the debug APK on a test handset. Open **System → SIM call controls**. Allow call alerts, then select **Choose default phone** and confirm Guard in Android. On some devices incoming calls appear in a notification. Check the call alert settings if needed. Selecting Guard replaces the existing phone app for incoming and ongoing calls.
2. For optional local number rules, under **Call protection**, select **Choose screening app**. Confirm Guard as the caller ID and spam app, then tap **Enable screening**. You can skip this role and keep your existing screening app for the warnings in section B.
3. Open **Number rules**. Add an international number with its country code and mark it Block or Allow. Rules stay encrypted on this device. Turn on **Reject blocked numbers** and confirm only if you want exact block matches rejected before ringing. A disabled switch lets calls through. Losing the screening role disarms rejection.
4. Check incoming and ongoing calls on the unlocked call screen. A failed carrier check is a warning only. Android can omit contacts, hidden numbers or caller verification. Local matching requires a complete international number or an unambiguous Indian mobile on a single Indian SIM and network. Unknown or ambiguous input, a lookup error or a timeout lets the call through. A displayed number can be spoofed.
5. To undo the change, turn off screening, remove the rules if desired and restore both previous apps in **Android Settings → Default apps**. Verify your regular dialler and incoming notifications again.

## B · Automatic app warnings

With Guard as the default phone and call notifications enabled, use **Call setup → Automatic app warnings → Open Usage access**. Android’s Usage access can reveal app history. On Android 15+, Guard uses a [package and event filter](https://developer.android.com/reference/android/app/usage/UsageEventsQuery.Builder) to ask only for foreground openings of these apps.

| Type | Supported apps |
| --- | --- |
| Payments and banking | Google Pay India, PhonePe, Paytm, BHIM, YONO SBI, ICICI iMobile, Axis Mobile |
| Remote support | AnyDesk, TeamViewer QuickSupport, TeamViewer Host |
| Verification codes | Google Authenticator, Microsoft Authenticator |

Android binds the phone service even when Guard’s main screen is closed. During one eligible active SIM call, Guard checks about once per second, with up to four seconds of overlap for late events. No query starts before the active interval. App checks skip screen-off and locked queries, short or hidden numbers, emergencies and callbacks, held calls, conferences and overlapping lines. A new interval starts after a hold or interruption. Older Android versions lack the package filter and get no app checks.

Only category flags and a warning stay in memory for this interval. Guard writes no event history and sends no usage events to the gateway. Android maintains its own usage and notification records. Guard checks neither screen contents nor messages. Alerts describe app openings and cannot confirm a scam, screen sharing, an OTP request or a payment. An app already open before connection may be missed. Calls can be scams even without any warning.

To test, close Guard, then during a normal call with a trusted person bring a supported payment app to the foreground. No payment, sign-in, screenshot or code is needed. Check the call notification for **Verify before paying**. End the call and check that the warning disappears. Android notification settings and Do Not Disturb can affect delivery. Revoke **Usage access** to stop app checks. You can restore the previous default phone independently.

## C · Optional private provider route

This path requires a Twilio Voice number, a separate subscriber number, a public HTTPS hostname, a server with Node.js 22 or newer and simultaneous voice and data on the phone. Calls, both legs and streaming can incur charges. Confirm availability, permitted routing, participant consent, provider retention and pricing for the specific country and account before any live test. This is a single-subscriber service with one call at a time. Use a dedicated number, limit geographic permissions and set spending alerts.

### Configure the server

Run the [gateway](../gateway/server.mjs) as an unprivileged service. Use one process with a private environment file. The process keeps current call state in memory. Restart only between calls.

```sh
cd gateway
npm ci --ignore-scripts
npm test
umask 077
cp -n .env.example .env
openssl rand -hex 32
```

The template defaults to `GATEWAY_MODE=local`. In this mode `npm start` runs a loopback self-test with synthetic media and exits. It has no carrier connection. Run `npm run local` to force this test independently of the environment. For free phone-only options see [real calls](../SETUP_AND_TESTING_GUIDE.md#real-calls).

Only for a separately provisioned provider, change `GATEWAY_MODE` to `provider`. Store the generated value securely as `DEVICE_TOKEN`. Protect the environment file and never commit it. Configure these values from [the template](../gateway/.env.example).

| Setting | Value |
| --- | --- |
| `PUBLIC_ORIGIN` | The exact public origin, such as `https://voice.example.org`, lowercase with no path, port or trailing slash. |
| `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN` | The owning account's credentials. These stay on the host. |
| `GATEWAY_NUMBER` | Dedicated Twilio Voice number in international form. |
| `SUBSCRIBER_NUMBER` | The distinct SIM number that Twilio calls. Never forward this SIM back to the gateway. |
| `DEVICE_TOKEN` | Private 64-character lowercase hexadecimal token for this installation. Rotate it on the server if lost. |
| `OUTBOUND_ALLOWLIST` | Empty disables callbacks. Otherwise use comma-separated international destinations with no spaces. Only include approved, non-emergency test numbers. |
| `AUTO_MODE` | Start with `warn`. Use `shadow` to practise a countdown without hanging up. Only `disconnect` permits a real provider request after per-call arming. |
| `PORT` | Loopback HTTP port, default 8080. Keep this private. |

Start the service from `gateway/` with `node --env-file=.env server.mjs`. The [Caddy example](../gateway/Caddyfile) expects `VOICE_HOST` set to the bare public hostname in Caddy's environment. Terminate TLS on 443, preserve paths and WebSocket upgrades, and proxy to loopback. Do not expose the raw port. Use a trusted certificate and disable request body, path and authorization header logging. Limit request rates at the proxy, especially for pairing and callbacks. Keep the host clock synchronized.

In Twilio's number configuration, set the incoming voice webhook to HTTP **POST** at `https://voice.example.org/voice` and the call status callback to **POST** at `https://voice.example.org/status`, substituting your host. The gateway checks [provider signatures](https://www.twilio.com/docs/usage/webhooks/webhooks-security) against the configured origin. The [Number answer hook](https://www.twilio.com/docs/voice/twiml/number) handles private prompts. The [Streams API](https://www.twilio.com/docs/voice/api/stream-resource) opens both audio tracks over WSS only after consent, device pairing and verification of both active call legs. No Twilio credential belongs on the phone.

### Pair and use the phone

1. Set Guard as the phone app and allow call alerts. Install the exact [multilingual Tiny model](../THIRD_PARTY_NOTICES.md#optional-file-transcription) under **System → Offline speech**. The compact APK has no Whisper weights. Live checks in this build use English and Tiny. Imported Base and Indic file readers are separate.
2. Under **System → Private voice gateway**, select **Connect gateway**. Enter the HTTPS origin and the device token, then **Verify and save**. The app stores the verified configuration in encrypted app storage. Use **Remove gateway** to delete the local pairing. Rotate the server token as well to revoke access.
3. For incoming calls, give the other person the gateway number. They may press 1 to agree or decline and continue without analysis. The gateway rings the subscriber's SIM. An agreed call privately announces a six-digit code to the subscriber. Enter it only in the Guard call screen and select **I agree, start checks**. Never read this code to another person. The number alone cannot start analysis.
4. For outgoing calls, choose **Request callback** with an approved destination. Review the number and cost notice and choose **Call me**. On the incoming callback press 1 to authorize dialing. Enter the private code on the phone. The destination is separately asked to agree before media starts. The ordinary dial pad always uses Android Telecom.
5. In warning mode, review alerts and choose **Keep call**, **End now** or **Stop analysis**. In practice or disconnect mode, tap the mode control, read the explanation, enable it and **Arm for this call**. It starts off on every call. An allowlisted remote number is ineligible for automatic hangup. A failed rule lookup also disables arming.
6. A final high-risk demand plus separate pressure, impersonation or advice to bypass a warning can start a visible ten-second countdown. A single keyword cannot trigger disconnection. **Keep call** cancels automatic action for the call. **Stop analysis** stops checks. The gateway must still verify both legs at expiry. Only the original routed parent call can be targeted. A timeout or rejection is unconfirmed. Use the normal End button if needed.

The subscriber can stop checks directly. The other party can say “stop analysis” in English or hang up. Recognition can miss spoken withdrawals. The subscriber must stop checks immediately on withdrawal. A trusted phone, foreground call screen and uninterrupted stream are required. A lock, lost focus, second call, route change, mute, media gap, delay or uncertain context can stop checks or disarm automatic ending. Automation is unavailable after five minutes. An otherwise normal call may continue. Speech recognition can make mistakes and warnings can miss scams.

### Privacy and test boundaries

Twilio carries both legs even when checks are declined. With checks on, the gateway receives two [telephone audio tracks](https://www.twilio.com/docs/voice/media-streams) and relays them to the phone. Guard uses the local channel to check for speech during a possible hangup and decodes the remote channel on the device. Neither the supplied gateway nor Guard intentionally writes call audio or transcripts to history. Active call state includes phone numbers and identifiers. The server keeps a bounded in-memory digest of recently accepted incoming call IDs for up to an hour to discourage replay. Android, the carrier, Twilio, infrastructure and provider diagnostics may separately keep metadata or webhook bodies, including private prompts. Review those settings before use.

Treat this as a test build. Physical SIM behavior, caller-ID presentation, call waiting, lock and Bluetooth transitions, actual provider timing, consent flows, recognition accuracy, billing and distribution approval need separate verification. Start with consenting test numbers in warning mode, exercise refusal and the stop button, then test shadow mode and cancellation. Do not treat emulator checks as field qualification.

## Build and reproduce the checks

Use the Android SDK, NDK and Java versions in the [project setup guide](../SETUP_AND_TESTING_GUIDE.md). The following commands assume Gradle dependencies are already cached. Omit `--offline` for a first dependency resolution. Use the normal build without the device-test or account-sandbox flags.

```sh
./gradlew --offline --max-workers=2 :app:assembleGuardDebug :app:assembleGuardDebugAndroidTest :app:testGuardDebugUnitTest
./gradlew --offline --max-workers=2 :app:testGuardReleaseUnitTest :app:lintGuardRelease
python3 -B scripts/check-packages.py debug --guard
python3 -B scripts/check-packages.py release --guard
(cd gateway && npm ci --ignore-scripts && npm test)
```

The installable test app is `app/build/outputs/apk/guard/debug/app-guard-debug.apk`. The release checks build an unsigned APK and `app/build/outputs/bundle/guardRelease/app-guard-release.aab`. Release signing, Play declarations and review are separate.

For [the Android test](../scripts/test-guard.py), use an idle, disposable Android 16 arm64 emulator whose AVD name starts with `M50_`. Use at least four virtual CPU cores for the speech test. Ensure Node, OpenSSL and adb are on PATH and local port 18443 is free. For example, with serial `emulator-5574` and the matching Tiny model on the host, run

```sh
python3 -B scripts/test-guard.py emulator-5574 --tiny /path/to/ggml-tiny.bin
```

The script installs test packages, grants permissions, temporarily changes both default roles and Usage access, and replaces disposable rules. It checks blocked, allowed and unknown GSM calls, the ringing warning with rejection disabled, and the ongoing warning during a simulated call. An instrumentation-only observer maps Android Settings to a payment event so the test needs no bank app. It verifies lock-screen redaction, the End button and cleanup.

With `--tiny`, the script also pairs a test gateway and feeds a synthetic narrowband demand over a loopback TLS connection through the Android speech reader. Provider REST operations use a fake. The certificate override exists only in instrumentation. Repeat with `--keep` to cancel during the countdown and verify zero provider hangups. Omit `--tiny` for SIM-only tests. The script leaves the app, test data and any model on that emulator. A slow device may miss the two-second speech deadline and disable analysis. Do not lengthen the deadline to force a passing result.

## Local verification for Build 50

On the four-core Android 16 arm64 emulator, the combined run reported a block decision in 63 ms and allow decisions in 6 ms and 7 ms for the allowlisted and unknown numbers. These are individual service binding to decision measurements. An answered test call ended via the manual control. On a separate synthetic gateway call, the in-call panel read the encrypted configuration, accepted the private code and ran the real Tiny reader on the converted demand. After the visible countdown, the provider stand-in received exactly one completion for the routed parent. The independent simulated SIM line remained active until the test explicitly ended it. A second run tapped **Keep call**, waited beyond the original deadline and verified no completion was sent.

A two-core run with the live simulated SIM line missed the speech deadline. Guard stopped analysis and cancelled automatic ending. The four-core runs used the same deadline. Verify sustained timing, battery use and thermal behavior on each intended handset. The gateway suite also exercises the Twilio SDK's request serialization against a local HTTP client double. None of these checks placed a paid call.
