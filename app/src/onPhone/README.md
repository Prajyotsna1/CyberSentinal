# CyberSentinel · On-phone SIM test

This opt-in development build combines Standard, a one-call screen, a local pairing client and the English model in one APK. It reuses the test viewer’s package ID and signing key so the previously saved transcript stays available. Normal Standard and the public preview are unchanged. This build uses no Shizuku, external gateway or desktop speech processor.

1. [Download CyberSentinel-OnPhone.apk](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.1/CyberSentinel-OnPhone.apk) on an Android 12+ ARM64 test phone. Open it and choose **Install**, or **Update** if you have the matching viewer. Uninstalling first erases saved text. Finish or skip the tour, then tap **Home → Live SIM test**.
2. On trusted Wi-Fi, open Android’s **Developer options → Wireless debugging**. This grants a paired client broad debugging privileges. Put Settings and CyberSentinel in split screen. Enter the **connection port** from the main Wireless debugging page. Ignore the IP address. The client is restricted to this phone’s loopback address.
3. In Settings, select **Pair device with pairing code**. Keep the dialog open. Type the separate **pairing port** and six-digit code into CyberSentinel, then tap **Pair on this phone**. Never share the code. The initial check opens and releases the caller input without starting a recording. The pairing identity lives in app memory, so a process restart requires fresh pairing.
4. Leave split screen. With everyone’s agreement, make a normal non-emergency SIM test call in Phone. Return to CyberSentinel, tap **Open test during a call**, confirm consent to transcription and saving the text, then start. Keep the screen open. Use fictional English phrases with pauses and no actual credentials. A warning can be wrong or late. Silence never establishes safety.
5. Tap **Stop test**, leave the screen, or end the call. Each run lasts at most 45 seconds. No raw audio file is written. Final text and warning labels are saved in encrypted, app-private storage. **View saved transcript** shows the saved tests. **Delete all saved tests** clears them together. Tap **Disconnect**, forget **CyberSentinel-local-test** under paired devices, and switch off Wireless debugging when finished.

Android 16 emulator checks covered updating the viewer, loopback pairing, initializing the input, the consent gate, refusal when idle, model loading, receiving frames and stopping during a simulated call, and encrypted text save, reopen and delete. Host audio was disabled. The simulation verifies the connection and controls only. It does not establish physical downlink quality or scam detection accuracy.

## Local build

Follow the [Android build prerequisites](../../../README.md#build-from-source). To update an existing viewer in place, build with the same debug keystore used for that installation. A new installation can use a fresh local development key.

From the repository root, prepare the two pinned assets and build the APK.

```sh
./scripts/prepare-onphone.sh
./gradlew --no-configuration-cache -PonPhoneTest=true :app:assembleStandardDebug
```

The setup script downloads the multilingual Whisper Tiny weights and scrcpy 4.0 from their upstream projects. It checks their SHA-256 digests and reuses matching files. For an offline build with cached dependencies, supply those files as `out/onphone/assets/tiny.bin` and `out/onphone/assets/scrcpy-server`. Gradle checks both digests again. No other files belong in that folder.

The test APK is `app/build/onPhone/outputs/apk/standard/debug/app-standard-debug.apk`. The standard build without that property must still have no network, recording or phone permissions. Keep this privileged development experiment separate from release distribution.

## Redmi 15 5G validation

On HyperOS `OS3.0.303.0.WOUINXM`, the in-place update to version `1.31.0-dec-preview-onphone` succeeded. The installed APK matched SHA-256 `c89c26579df36c7f8fdd36b28cc204ce62322d2df1734fd1946297afab57ce71`. Google Phone remained the default dialler. On the idle phone a USB-launched check of the packaged input code initialized the call downlink, then released it without capturing samples. This is separate from the [consented USB-launched live test](../../../scripts/sim-audio-check/README.md#one-consented-call-with-the-debugging-account).

To retest storage, model loading and the idle and consent checks, install the test build on an idle, unlocked, disposable Android 16 arm64 emulator with an AVD name beginning with `M50_`. Use a clean installation with no stored text. Run `scripts/sim-audio-check/standalone/check.sh emulator-5574` from the repository root with the appropriate emulator serial. The test uses synthetic text and never pairs, starts a call or records audio.
