# CyberSentinel OnPhone 4

[Download the combined OnPhone 4 APK](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.4/CyberSentinel-OnPhone.apk) for Android 12+ ARM64. Install just this APK for the offline checker, live SIM scam detection, Guard, Pilot, the Phone practice dial pad and Lab call exercises. Choose **Update** over a matching OnPhone 3 installation to keep saved transcripts and pairing. [Prerelease notes and checksum](https://github.com/Prajyotsna1/CyberSentinal/releases/tag/v1.31.0-onphone.4)

## What to open

| Feature | Open in OnPhone 4 | Setup |
| --- | --- | --- |
| Live SIM scam detection | **Home → Live SIM scam detection** | Pair over Wireless debugging and confirm consent per call. See below. |
| Guard caller ID, screening and block rules | **System → Call protection** | Choose CyberSentinel as the screening app and enable screening. |
| Guard dial pad, call controls, caller verification and automatic app warnings | **Home → Call setup → SIM call controls** | Set CyberSentinel as the default phone app for call controls. Automatic app warnings also need Usage access on Android 15+. |
| Guard routed calls | **System → Private voice gateway** | Configure the [optional provider route](../../../docs/GUARD_BUILD50.md#c--optional-private-provider-route). |
| Pilot Wi-Fi calling and speakerphone checks | **Home → Wi-Fi and speakerphone checks** | Wi-Fi calling uses two phones running the same OnPhone build. A speakerphone check runs on a second phone next to the call. Allow the microphone when prompted. English speech checks use the bundled Tiny model. |
| Phone and Pilot practice, Lab call exercises | **System** | Open the practice dial pad, the Pilot demo or the call exercise. Phone state permission is optional and can pause exercises during a real call. |

The desktop-paired Pilot trials, automatic hang-up rehearsal, experimental Firebase account sandbox and archived Shizuku prototype are separate development builds. The optional voice gateway still needs its provider and server.

## Live SIM setup

1. Install the APK on an Android 12+ ARM64 phone. Open **Home → Live SIM scam detection**. Tap **Enable call reminders** and allow Phone and Notifications if you want a shortcut when you dial or answer.
2. On trusted Wi-Fi, open Android’s **Developer options → Wireless debugging** beside CyberSentinel in split screen. Enter the **connection port** from the main Wireless debugging screen. Tap **Pair device with pairing code**, then enter the separate **pairing port** and six-digit code in CyberSentinel. Keep the Settings dialog open and keep the code private. Pairing grants broad debugging access.
3. Select **Remember this phone’s debugging pairing for up to 30 days** if you want the app to reconnect after Android restarts its process. Tap **Pair on this phone**. The saved identity is encrypted with Android Keystore and used only for connections to this phone. If the connection port changes, enter the current port and tap **Check connection**. Re-pair if Android has revoked the pairing or it has expired.
4. After a SIM call connects, tap the reminder or **Open live check during a call**. Confirm that everyone agrees to transcription and saving text, then tap **Start for this call**. Wait for **Listening**. Keep the live screen open and unlocked. Hangup, leaving the screen or tapping **Stop test** ends the check.
5. Use **Disconnect and forget pairing** to erase the app’s saved debugging identity. Also forget **CyberSentinel-local-test** in Android’s Wireless debugging settings and turn Wireless debugging off when you finish testing.

Caller speech and scam checks run locally in English without Shizuku or a Gemini API key. Android reserves access to cellular call audio for privileged apps. Wireless debugging supplies that access on compatible devices. For a supported route with developer options off, see [Guard’s private voice gateway](../../../docs/GUARD_BUILD50.md#c--optional-private-provider-route).

## Troubleshooting

- **The app opens pairing or connection setup.** Make sure Wireless debugging is on. Copy the current connection port from the main Wireless debugging screen and tap **Check connection**. Pair again if the app reports that the saved pairing is unavailable.
- **Listening doesn’t start.** Leave split screen and wait for the SIM call to connect. A held, emergency, conference or unsupported call may be ineligible. The reminder opens the consent screen. Tap **Start for this call** after everyone agrees.
- **Speech is missing.** Use short fictional English phrases and pause between sentences. A slow device can fall behind and end the check. A loss of caller audio or a change of call ends the session.
- **Review or delete text.** Open **View saved transcript** for the full history. The app saves finalized text and warning labels in encrypted storage on the phone and discards audio. Tap **Delete all saved tests** to clear the history.

## Test coverage

OnPhone 4 passed 250 unit tests. An Android 16 emulator accepted the in-place update from OnPhone 3, held the caller screening and default-phone roles together, and bound the combined app’s phone service for a simulated incoming call. Instrumentation opened both Pilot screens, loaded the bundled speech model, and verified the SIM consent gate, idle refusal, and transcript and pairing storage. A physical SIM speech check and a two-phone Wi-Fi call remain unverified with the combined APK.

OnPhone 3 passed 170 unit tests. An Android 16 emulator verified model loading, the consent gate, refusal to start while idle, transcript storage and deletion, and restoration and deletion of a saved test pairing identity. The storage test used a synthetic identity. A fresh Wireless debugging connection and caller speech on a physical SIM call remain unverified with OnPhone 3.

[OnPhone 2](https://github.com/Prajyotsna1/CyberSentinal/releases/tag/v1.31.0-onphone.2) received frames for 64 seconds after a notification tap and explicit start, then stopped on hangup. In a separate Android 16 emulator run, two simulated calls shared one pairing and required separate consent. These checks used no host audio.

## Local build

Follow the [Android build prerequisites](../../../README.md#build-from-source). To update an existing viewer in place, build with the same debug keystore used for that installation. A new installation can use a fresh local development key.

From the repository root, prepare the two pinned assets and build the APK.

```sh
./scripts/prepare-onphone.sh
./gradlew --no-configuration-cache -PonPhoneTest=true :app:assembleGuardDebug
```

The setup script downloads the multilingual Whisper Tiny weights and scrcpy 4.0 from their upstream projects. It checks their SHA-256 digests and reuses matching files. For an offline build with cached dependencies, supply those files as `out/onphone/assets/tiny.bin` and `out/onphone/assets/scrcpy-server`. Gradle checks both digests again. No other files belong in that folder.

The combined APK is `app/build/onPhone/outputs/apk/guard/debug/app-guard-debug.apk`. The `guard` build without that property produces the standalone Guard edition.

## Earlier Redmi 15 5G validation with OnPhone 1

On HyperOS `OS3.0.303.0.WOUINXM`, the in-place update to version `1.31.0-dec-preview-onphone` succeeded. The installed APK matched SHA-256 `c89c26579df36c7f8fdd36b28cc204ce62322d2df1734fd1946297afab57ce71`. Google Phone remained the default dialler. On the idle phone a USB-launched check of the packaged input code initialized the call downlink, then released it without capturing samples. This is separate from the [consented USB-launched live test](../../../scripts/sim-audio-check/README.md#one-consented-call-with-the-debugging-account).

To retest storage, model loading, the consent gate and the combined app’s Pilot screens, install the test build on an idle, unlocked, disposable Android 16 arm64 emulator with an AVD name beginning with `M50_`. Use a clean installation with no stored text or pairing. Run `scripts/sim-audio-check/standalone/check.sh emulator-5574` from the repository root with the appropriate emulator serial. The test uses synthetic text and a test identity and never pairs, starts a call or records audio.
