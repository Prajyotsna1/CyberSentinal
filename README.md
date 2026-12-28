<p align="center">
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/CyberSentinel-intro.mp4"><img src="docs/launch/intro.webp" width="100%" alt="CyberSentinel for Android 12 and newer, ARM64. Check messages and UPI requests offline. The animated gold shield follows a parcel, message, payment request and phone call."></a>
</p>

<p align="center">
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/CyberSentinel-1.31.0-standard-arm64.apk"><img src="docs/launch/download.svg" alt="Download the Standard preview APK" height="56"></a>
  &nbsp;
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/CyberSentinel-intro.mp4"><img src="docs/launch/play.svg" alt="Download the seven-second MP4 with sound" height="56"></a>
</p>

<p align="center">
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.1/CyberSentinel-OnPhone.apk"><strong>Download OnPhone APK · Live SIM test</strong></a> &nbsp;·&nbsp;
  <a href="#test-a-live-sim-call">Live SIM setup</a> &nbsp;·&nbsp;
  <a href="#choose-your-apk">APKs</a> &nbsp;·&nbsp;
  <a href="#try-a-check">Try a check</a> &nbsp;·&nbsp;
  <a href="#build-from-source">Build</a> &nbsp;·&nbsp;
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases">Releases</a>
</p>

**CyberSentinel** helps you spot pressure tactics in a message, a payment request or something a caller just said. It shows which words raised a warning and what you can do next. Checks run on your phone in **English, Hindi, Marathi and Hinglish**.

![The gold shield on first launch, the offline Home checker and a practice message asking for an OTP](docs/launch/screens.png)

## Test a live SIM call

**[Download CyberSentinel-OnPhone.apk](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.1/CyberSentinel-OnPhone.apk)** · Android 12+ · ARM64 · 180 MiB · [Prerelease notes and checksum](https://github.com/Prajyotsna1/CyberSentinal/releases/tag/v1.31.0-onphone.1)

Open the downloaded APK on your test phone and tap **Install**. If you already have the matching test viewer, tap **Update** to keep its saved text. Finish or skip the tour, then look for **Live SIM test** on Home. Standard, Connected and Guard don’t include this feature.

**The linked release is OnPhone 1.** It includes the English speech model and has a 45-second limit. The [OnPhone 2 source build](app/src/onPhone/README.md) removes that timer and adds optional call reminders. With an active connection, tap the reminder, confirm everyone's consent and choose **Start for this call**. Keep the transcript visible. The same pairing works across calls while the app process and debugging connection stay active.

Pairing grants broad debugging access. Use a trusted test phone and keep the pairing code private.

1. **Pair.** On trusted Wi-Fi, enable **Developer options → Wireless debugging**. Open **Home → Live SIM test** beside Settings in split screen. Enter the **connection port** from the Wireless debugging page. Tap **Pair device with pairing code**. Keep the dialog open, enter its separate **pairing port** and code in CyberSentinel, then tap **Pair on this phone**.
2. **Call.** Once **Ready for one agreed test call** appears, exit split screen and make a SIM call. Get everyone’s consent to transcribe and save text. Once connected, return to CyberSentinel full screen, tap **Open test during a call**, check consent and tap **Start 45-second test**.
3. **Verify.** At **Listening**, ask the other person to say “Your bank account will be blocked. Tell me your one-time password immediately.” Pause and look for a transcript and **Possible scam** warning. Never share real codes.

**Troubleshooting.** Re-pair after an app restart. Locking the screen or switching apps stops detection. [Testing so far](scripts/sim-audio-check/README.md) covers a USB-launched SIM call and standalone pairing on an emulator. Phone-only SIM detection still needs verification.

After testing, tap **Disconnect**, forget **CyberSentinel-local-test** in Settings and turn off Wireless debugging. See the [setup and build guide](app/src/onPhone/README.md) for details.

## Choose your APK

All three APKs target **Android 12 or newer** with a **64-bit ARM** processor. Standard and Connected are the [1.31.0 Preview 1](https://github.com/Prajyotsna1/CyberSentinal/releases/tag/v1.31.0-preview.1) editions. OnPhone is a separate development prerelease from `dec_month`.

| Download | Choose it for | Setup |
| --- | --- | --- |
| [**OnPhone APK**](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.1/CyberSentinel-OnPhone.apk) | English caller transcription and scam warnings during a short, consented SIM call | [Pair on the phone and start each test](#test-a-live-sim-call) |
| [**Standard APK**](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/CyberSentinel-1.31.0-standard-arm64.apk) | Message checks, UPI QR review, practice and manual call help | No runtime permissions required |
| [**Connected APK**](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/CyberSentinel-1.31.0-connected-arm64.apk) | All Standard features plus local allow and block rules for eligible incoming numbers | Optional Android call-screening role, then a separate enable switch |

The separate [Guard test build](SETUP_AND_TESTING_GUIDE.md#real-calls) can warn you automatically on one phone during ordinary SIM calls. On Android 15 or newer, opt in to alerts when a supported payment, authenticator or remote support app opens during a call. After setup, Guard works with its main screen closed. It checks these events locally without accessing the conversation. Guard also offers incoming number checks and manual phrase checks. The separate Pilot build supports Wi-Fi calls between two phones.

Download the APK on your phone and open it with the Android package installer. The first screen opens in Hindi. Tap **हिं** at the top to change languages. You can finish the four-step tour without granting access. Use **System → Replay the tour** to see it again, or **System → Appearance** to switch from Dark to Light or Device.

> [!IMPORTANT]
> OnPhone uses a development signing certificate. Standard and Connected use the Preview certificate. A build signed with a different certificate cannot be upgraded in place. Uninstalling erases local data. Use a separate test device if you need to keep your current installation.

<details>
<summary>Verify the downloads and signing certificates</summary>

For OnPhone, download its [SHA256SUMS.txt](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.1/SHA256SUMS.txt) into the same folder as the APK. Use a separate folder for the other preview checksums.

```sh
shasum -a 256 -c SHA256SUMS.txt
apksigner verify --print-certs CyberSentinel-OnPhone.apk
```

The OnPhone certificate SHA-256 fingerprint is `31f11878904d3808810276b60c6345ddeff121073d8dfcd67e77e17ac6c24930`.

Download [SHA256SUMS.txt](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/SHA256SUMS.txt) alongside your APK. For Standard, run the following in the download folder with Android Build Tools on your path.

```sh
grep 'standard-arm64.apk$' SHA256SUMS.txt | shasum -a 256 -c -
apksigner verify --print-certs CyberSentinel-1.31.0-standard-arm64.apk
```

Standard and Connected use the CyberSentinel Preview certificate. Its SHA-256 fingerprint is `ba2102340330c530e545f199a0b6c2ceca55946e3ca141b3baccef2db79bba3b`.

</details>

## Try a check

1. Open **Home** and paste this fictional message into **Is this a scam?**

   > Your parcel is on hold. Tell me your OTP right now or we will cancel delivery.

2. Tap **Check**, then **Show observed cues**. Look for the request for a one-time password and the pressure to act quickly.
3. Start a new check with *Never share your OTP.* Compare how the app reads a warning about sharing a code and a demand for one.

For a payment example, save the [₹2,000 test QR](docs/evidence/qr-2000-test.png) to your device. Open **UPI QR**, select the image and switch between **Receive** and **Pay**. The example uses a fictional payee. The checker shows the payment direction without sending money.

| When you want to… | Open |
| --- | --- |
| Follow a conversation that changes from routine to urgent | **Home → Try a demo scam call** |
| Check words from a screenshot or recording | **Screenshot** or **Audio file**. Some readers need an [offline language pack](SETUP_AND_TESTING_GUIDE.md#media-walkthrough). |
| Find next steps while a caller is waiting | **Help now** or **Help during a call** |
| Revisit a result without keeping the original conversation | **Review summary → Save**, then **Saved checks** |
| Rehearse a response in your language | **Practice** |

### What stays on the phone

Standard and Connected check text and files you choose. Neither reads your SMS inbox, listens to live calls or uploads your checks. Saved summaries expire after 30 days and can be deleted sooner. Opening a website, calling a number or sharing a report hands that action to another app.

OnPhone uses network permission for pairing with the phone itself. During a consented test it processes the caller’s speech locally and saves encrypted text and warnings on the phone. It discards the audio. Use **View saved transcript → Delete all saved tests** to erase the transcripts.

The checker can miss scams or flag legitimate messages. A result cannot verify a caller’s identity or prove that a payment is safe.

<details>
<summary>Replay the silent intro · 7 seconds</summary>

<p align="center">
  <img src="app/src/main/res/drawable-nodpi/sentinel_intro.webp" width="360" alt="An animated glass shield stays in place as a parcel, chat, UPI request, QR pattern, call and voice note pass behind it.">
</p>

[MP4 with sound](docs/launch/CyberSentinel-intro.mp4) · [Crest artwork](docs/launch/mark.png) · [Illustrations and animation source](docs/launch/README.md)

</details>

## Build from source

Use **JDK 21** and the Android SDK command-line tools. The Gradle wrapper is included. The default build keeps optional reader packs separate.

```sh
git clone --branch dec_month --single-branch https://github.com/Prajyotsna1/CyberSentinal.git
cd CyberSentinal
sdkmanager 'platforms;android-37.0' 'build-tools;36.0.0' 'ndk;28.2.13676358' 'cmake;3.22.1' 'platform-tools'
./gradlew :app:assembleStandardDebug
adb install -r app/build/outputs/apk/standard/debug/app-standard-debug.apk
```

For Connected, use `:app:assembleConnectedDebug`. To reproduce the unsigned release builds and run both JVM suites, use the following tasks.

```sh
./gradlew :app:assembleStandardRelease :app:assembleConnectedRelease \
  :app:testStandardReleaseUnitTest :app:testConnectedReleaseUnitTest
```

Find the APKs under `app/build/outputs/apk/<edition>/release/`. Signing credentials are kept outside the repository. See the [setup and testing guide](SETUP_AND_TESTING_GUIDE.md) for emulator exercises, supported inputs and separate research builds.

### Explore the project

| Area | Start here |
| --- | --- |
| Android interface | [Jetpack Compose screens](app/src/main/java/com/example/scamcallmonitor/ui) · [First-run tour](app/src/main/java/com/example/scamcallmonitor/ui/WelcomeTour.kt) |
| Offline checks | [Decision logic](app/src/main/java/com/example/scamcallmonitor/detection/check) · [Media readers](app/src/main/java/com/example/scamcallmonitor/media) · [Model training](ml/README.md) |
| Optional call screening | [Connected service and rules](app/src/connected/java/com/example/scamcallmonitor/screening) |
| Verification | [Android tests](app/src/androidTest) · [Evaluation methods](docs/CORE_EVALUATION.md) · [Production review](docs/M7_RELEASE_REVIEW.md) |

The repository also includes separate Lab, Guard, Phone and Pilot experiments. The [gateway](gateway) and [account sandbox](backend) are outside the three downloadable APKs.

[GNU GPL v3](LICENSE) · [Third-party software, artwork and model notices](THIRD_PARTY_NOTICES.md)
