<p align="center">
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/CyberSentinel-intro.mp4"><img src="docs/launch/intro.webp" width="100%" alt="CyberSentinel for Android 12 and newer, ARM64. Check messages and UPI requests offline. The animated gold shield follows a parcel, message, payment request and phone call."></a>
</p>

<p align="center">
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.4/CyberSentinel-OnPhone.apk"><img src="docs/launch/download.svg" alt="Download the combined OnPhone 4 APK" height="56"></a>
  &nbsp;
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/CyberSentinel-intro.mp4"><img src="docs/launch/play.svg" alt="Download the seven-second MP4 with sound" height="56"></a>
</p>

<p align="center">
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.4/CyberSentinel-OnPhone.apk"><strong>Download OnPhone 4</strong></a> &nbsp;·&nbsp;
  <a href="#test-a-live-sim-call">Live SIM setup</a> &nbsp;·&nbsp;
  <a href="#install-onphone-4">Install</a> &nbsp;·&nbsp;
  <a href="#try-a-check">Try a check</a> &nbsp;·&nbsp;
  <a href="#build-from-source">Build</a> &nbsp;·&nbsp;
  <a href="https://github.com/Prajyotsna1/CyberSentinal/releases">Releases</a>
</p>

**CyberSentinel** helps you spot pressure tactics in a message, a payment request or something a caller just said. It shows which words raised a warning and what you can do next. Checks run on your phone in **English, Hindi, Marathi and Hinglish**.

![The gold shield on first launch, the offline Home checker and a practice message asking for an OTP](docs/launch/screens.png)

## Install OnPhone 4

**[Download CyberSentinel-OnPhone.apk](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.4/CyberSentinel-OnPhone.apk)** · Android 12+ · ARM64 · 196 MiB · [Prerelease notes and checksum](https://github.com/Prajyotsna1/CyberSentinal/releases/tag/v1.31.0-onphone.4)

Install just **OnPhone 4** for live SIM scam detection, Guard’s call screening and controls, Pilot’s Wi-Fi calling and speakerphone checks, and offline checks and practice. Choose **Update** over a matching OnPhone 3 installation to keep your transcripts and saved pairing.

| Feature | Open |
| --- | --- |
| Live SIM scam detection | **Home → Live SIM scam detection** |
| Guard screening and block rules | **System → Call protection** |
| Guard phone controls and app warnings | **Home → Call setup** |
| Pilot Wi-Fi calls and speakerphone checks | **Home → Wi-Fi and speakerphone checks** |
| Offline message checks, QR checks and practice | **Home**, **Practice** and **System** |

See the [one-app setup guide](SETUP_AND_TESTING_GUIDE.md#install-onphone-4) for the optional Android roles and permissions. A Wi-Fi call uses the same APK on both phones.

## Test a live SIM call

English transcription and scam detection run on the phone without Shizuku or a Gemini API key. Android Wireless debugging gives the app access to caller audio on compatible phones.

1. **Install or update.** Open the APK on your phone. Choose **Update** if you already have the matching OnPhone build. Uninstalling erases saved transcripts. Finish or skip the tour, then open **Home → Live SIM scam detection**.
2. **Enable reminders** if you want a shortcut when you dial or answer. Tap **Enable call reminders** and allow Phone and Notifications. You can also start manually without these permissions.
3. **Pair on trusted Wi-Fi.** Open **Developer options → Wireless debugging** beside CyberSentinel in split screen. Enter the **connection port** shown on the main Wireless debugging screen. Tap **Pair device with pairing code**. Keep the dialog open and enter its separate **pairing port** and six-digit code in CyberSentinel. Select **Remember this phone’s debugging pairing for up to 30 days** if you want to reuse it after the app restarts. Tap **Pair on this phone**. Pairing grants broad debugging access. Keep the code private.
4. **Start a check.** Once **Ready for one agreed test call** appears, leave split screen. On a connected SIM call, tap the reminder or **Open live check during a call**. Get everyone’s agreement to transcription and saving text. Check the consent box and tap **Start for this call**. Wait for **Listening** and keep the transcript visible and unlocked.
5. **Try a fictional example.** Ask the other person to say “Your bank account will be blocked. Tell me your one-time password immediately.” Pause and look for a transcript and **Possible scam** warning. Never use real codes. The app can miss scams even when no warning appears.

**For the next call**, confirm consent again. Tapping the reminder can reconnect using your saved pairing and last working port. If the port changed, enter the current connection port and tap **Check connection**. Leaving the transcript, locking the phone or hanging up ends detection.

**After testing**, tap **Disconnect and forget pairing**, forget **CyberSentinel-local-test** in Android’s Wireless debugging settings and turn Wireless debugging off.

An Android 16 emulator verified the in-place update, Guard’s call service, both Pilot screens, saved pairing storage and the SIM consent gate. A physical SIM speech check and an end-to-end two-phone Wi-Fi call remain unverified with OnPhone 4. See the [test results](app/src/onPhone/README.md#test-coverage).

## Earlier editions

Standard and Connected are the [1.31.0 Preview 1](https://github.com/Prajyotsna1/CyberSentinal/releases/tag/v1.31.0-preview.1) editions. The standalone Guard and Pilot builds are available for development tests.

| Download | Choose it for | Setup |
| --- | --- | --- |
| [**Standard APK**](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/CyberSentinel-1.31.0-standard-arm64.apk) | Message checks, UPI QR review, practice and manual call help | No runtime permissions required |
| [**Connected APK**](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-preview.1/CyberSentinel-1.31.0-connected-arm64.apk) | All Standard features plus local allow and block rules for eligible incoming numbers | Optional Android call-screening role, then a separate enable switch |

Download the APK on your phone and open it with the Android package installer. The first screen opens in Hindi. Tap **हिं** at the top to change languages. You can finish the four-step tour without granting access. Use **System → Replay the tour** to see it again, or **System → Appearance** to switch from Dark to Light or Device.

> [!IMPORTANT]
> OnPhone uses a development signing certificate. Standard and Connected use the Preview certificate. A build signed with a different certificate cannot be upgraded in place. Uninstalling erases local data. Use a separate test device if you need to keep your current installation.

<details>
<summary>Verify the downloads and signing certificates</summary>

For OnPhone, download its [SHA256SUMS.txt](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.4/SHA256SUMS.txt) into the same folder as the APK. Use a separate folder for the other preview checksums.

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

OnPhone uses network access for local pairing, Pilot Wi-Fi calls and an optional configured voice gateway. Call reminders use Phone and Notifications to show a shortcut based on call state. During a consented live SIM check, the app processes the caller’s speech locally, saves encrypted text and warnings and discards the audio. Use **View saved transcript → Delete all saved tests** to erase the transcripts.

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
