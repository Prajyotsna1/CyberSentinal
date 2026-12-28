# CyberSentinel · On-phone SIM test

This opt-in development build combines Standard, a one-call screen, a local pairing client and the English model in one APK. It reuses the test viewer’s package ID and signing key so the previously saved transcript stays available. Normal Standard and the public preview are unchanged. This build uses no Shizuku, external gateway or desktop speech processor.

## OnPhone 3 setup

[Download the OnPhone 3 APK](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.3/CyberSentinel-OnPhone.apk) or [build it locally](#local-build). Choose **Update** on a matching OnPhone installation to keep your existing transcripts.

1. Install the APK on an Android 12+ ARM64 phone. Open **Home → Live SIM scam detection**. Tap **Enable call reminders** and allow Phone and Notifications if you want a shortcut when you dial or answer.
2. On trusted Wi-Fi, open Android’s **Developer options → Wireless debugging** beside CyberSentinel in split screen. Enter the **connection port** from the main Wireless debugging screen. Tap **Pair device with pairing code**, then enter the separate **pairing port** and six-digit code in CyberSentinel. Keep the Settings dialog open and keep the code private. Pairing grants broad debugging access.
3. Select **Remember this phone’s debugging pairing for up to 30 days** if you want the app to reconnect after Android restarts its process. Tap **Pair on this phone**. The saved identity is encrypted with Android Keystore and used only for connections to this phone. If the connection port changes, enter the current port and tap **Check connection**. Re-pair if Android has revoked the pairing or it has expired.
4. After a SIM call connects, tap the reminder or **Open live check during a call**. Confirm that everyone agrees to transcription and saving text, then tap **Start for this call**. Wait for **Listening**. Keep the live screen open and unlocked. Hangup, leaving the screen or tapping **Stop test** ends the check.
5. Use **Disconnect and forget pairing** to erase the app’s saved debugging identity. Also forget **CyberSentinel-local-test** in Android’s Wireless debugging settings and turn Wireless debugging off when you finish testing.

Caller speech and scam checks run locally in English without a Gemini API key. Android reserves access to cellular call audio for privileged apps. Wireless debugging supplies that access on compatible devices. For a supported route with developer options off, see [Guard’s private voice gateway](../../../docs/GUARD_BUILD50.md#c--optional-private-provider-route).

## Troubleshooting

- **The app opens pairing or connection setup.** Make sure Wireless debugging is on. Copy the current connection port from the main Wireless debugging screen and tap **Check connection**. Pair again if the app reports that the saved pairing is unavailable.
- **Listening doesn’t start.** Leave split screen and wait for the SIM call to connect. A held, emergency, conference or unsupported call may be ineligible. The reminder opens the consent screen. Tap **Start for this call** after everyone agrees.
- **Speech is missing.** Use short fictional English phrases and pause between sentences. A slow device can fall behind and end the check. A loss of caller audio or a change of call ends the session.
- **Review or delete text.** Open **View saved transcript** for the full history. The app saves finalized text and warning labels in encrypted storage on the phone and discards audio. Tap **Delete all saved tests** to clear the history.

## Test coverage

OnPhone 3 passed 170 unit tests. An Android 16 emulator verified model loading, the consent gate, refusal to start while idle, transcript storage and deletion, and restoration and deletion of a saved test pairing identity. The storage test used a synthetic identity. A fresh Wireless debugging connection and caller speech on a physical SIM call remain unverified with OnPhone 3.

[OnPhone 2](https://github.com/Prajyotsna1/CyberSentinal/releases/tag/v1.31.0-onphone.2) received frames for 64 seconds after a notification tap and explicit start, then stopped on hangup. In a separate Android 16 emulator run, two simulated calls shared one pairing and required separate consent. These checks used no host audio.

## Local build

Follow the [Android build prerequisites](../../../README.md#build-from-source). To update an existing viewer in place, build with the same debug keystore used for that installation. A new installation can use a fresh local development key.

From the repository root, prepare the two pinned assets and build the APK.

```sh
./scripts/prepare-onphone.sh
./gradlew --no-configuration-cache -PonPhoneTest=true :app:assembleStandardDebug
```

The setup script downloads the multilingual Whisper Tiny weights and scrcpy 4.0 from their upstream projects. It checks their SHA-256 digests and reuses matching files. For an offline build with cached dependencies, supply those files as `out/onphone/assets/tiny.bin` and `out/onphone/assets/scrcpy-server`. Gradle checks both digests again. No other files belong in that folder.

The test APK is `app/build/onPhone/outputs/apk/standard/debug/app-standard-debug.apk`. The standard build without that property must still have no network, recording or phone permissions. This development prerelease is separate from the Standard and Connected previews.

## Earlier Redmi 15 5G validation with OnPhone 1

On HyperOS `OS3.0.303.0.WOUINXM`, the in-place update to version `1.31.0-dec-preview-onphone` succeeded. The installed APK matched SHA-256 `c89c26579df36c7f8fdd36b28cc204ce62322d2df1734fd1946297afab57ce71`. Google Phone remained the default dialler. On the idle phone a USB-launched check of the packaged input code initialized the call downlink, then released it without capturing samples. This is separate from the [consented USB-launched live test](../../../scripts/sim-audio-check/README.md#one-consented-call-with-the-debugging-account).

To retest storage, model loading and the idle and consent checks, install the test build on an idle, unlocked, disposable Android 16 arm64 emulator with an AVD name beginning with `M50_`. Use a clean installation with no stored text or pairing. Run `scripts/sim-audio-check/standalone/check.sh emulator-5574` from the repository root with the appropriate emulator serial. The test uses synthetic text and a test identity and never pairs, starts a call or records audio.
