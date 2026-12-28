# Android 16 SIM audio checks

During a real speakerphone call on a Xiaomi 25057RN09I, Android silenced all three microphone sources in the foreground test app. The Nothing A001 and emulator results below are separate checks.

## One consented call with the debugging account

On 28 December 2026 the same Redmi 15 5G (Android 16, HyperOS `OS3.0.303.0.WOUINXM`) had the protected audio permissions under Android's debugging account. A one-time USB launch used that account while Google Phone remained the dialler. The test loaded the project's pinned scrcpy 4.0 audio input code and the existing local Whisper Tiny and Guard detector on the handset. It used the caller-only input and no microphone fallback. This experiment required no audio upload or paid call routing.

* While idle, both caller-only and combined call sources initialized at 48 kHz stereo and were released without starting. Two synthetic English scam checks returned `DANGER` and both control checks returned `NO_CLEAR_WARNING`.
* On one outgoing SIM test call, after the user confirmed everyone's consent on the test screen, Android reported the downlink unsilenced at both checks. There were 442 blocks of 100 ms each, with 131 above the diagnostic's activity threshold.
* The phone finalized seven text entries. The first two produced `NO_CLEAR_WARNING`. The third produced `DANGER`, which remained the cumulative result through entry seven. This is one transition, not five independent detections. The first danger result was computed about 1.2 seconds after the speech window closed, excluding endpoint silence and screen rendering. No independent transcription accuracy measurement was made.
* The test ended after about 44 seconds. Its temporary helper, local model copy, synthetic clips and installer were removed. The [separate test viewer](transcript/TestScreen.java) is designed to retain only the requested final text and warning labels in a single encrypted, app-private file. Use **Delete saved test** to erase it. The APK itself has no microphone or internet permission and cannot start another capture by itself.

The tester confirmed the displayed test phrase, warning and save indicator on the handset. This call used USB for startup. It did not test automatic start on future calls or operation after reboot. The [integrated on-phone build](../../app/src/onPhone/README.md) has a separate pairing and validation procedure.

## Ordinary app checks

| Test | Observed result | What it establishes |
| --- | --- | --- |
| Xiaomi 25057RN09I, Android 16, BP2A.250605.031.A3, 28 December 2026 | With Google Phone as dialler and Guard absent, the isolated app initialized MIC and VOICE_RECOGNITION while idle. VOICE_DOWNLINK and VOICE_CALL threw UnsupportedOperationException. During one active outgoing SIM call with the built-in speaker selected, the app had microphone permission and window focus. Android reported MIC, VOICE_RECOGNITION and VOICE_COMMUNICATION silenced on all five checks per source. | Speaker mode did not make any of the tested inputs usable for live analysis on this call. No speech was read, stored or transcribed. The test APK and the downloaded installer were removed. |
| Nothing A001, Android 16, B4.1-261028-1604, no call | Guard was the default phone. Its audio output capture, voice communication output capture and call audio interception permissions were all absent. With ordinary microphone permission the isolated test APK initialized MIC and VOICE_RECOGNITION. VOICE_DOWNLINK and VOICE_CALL both threw UnsupportedOperationException. | The ordinary input controls worked. The two direct call sources failed to initialize. No recorder was started on the handset. |
| Android 16 arm64 emulator, foreground test window, host audio disabled | Android reported MIC, VOICE_RECOGNITION and VOICE_COMMUNICATION unsilenced when idle. During a simulated GSM call with the built-in speaker route and MODE_IN_CALL, it reported all three silenced. | This tests Android audio policy on the emulator. A live SIM call on Nothing firmware was not tested. |
| Nothing A001, existing Guard Tiny model, synthetic English streaming input | LiveSpeechTest.realtimeQueue returned Danger for the demand and no alert for the control. The measured delays were 527 ms and 505 ms respectively. | One run using 100 ms blocks and the real on-device decoder. Time is measured from the final speech window endpoint to queue drain. It excludes capture, endpoint detection and notification display. |

[Android's input sharing rules](https://developer.android.com/media/platform/sharing-audio-input) and [audio source permissions](https://developer.android.com/reference/android/media/MediaRecorder.AudioSource#VOICE_DOWNLINK) explain why the default phone role and microphone permission cannot provide a remote track. [isClientSilenced](https://developer.android.com/reference/android/media/AudioRecordingConfiguration#isClientSilenced()) reports framework policy. Even a false reading would not establish that the other party is intelligible or distinguishable.

## Live Caption on the Redmi 15 5G

On 28 December 2026 the connected 25057RN09I ran Android 16, HyperOS `OS3.0.303.0.WOUINXM`, with Google Phone as the dialler. The following checks ran while idle. No app was installed, no permissions were changed and no call content was read.

| Check | Observation |
| --- | --- |
| Android settings | The Live Caption settings action had no handler. The default system captions service resource was empty. Opening Caption preferences showed size, style and language controls for media. |
| Xiaomi AI subtitles | The installed package `com.xiaomi.aiasst.vision` version `0.0.1` explicitly declared `isSupportAiSubtitles`, `isSupportOfflineAiSubtitles` and `isSupportVoiceTrans` false. |
| Xiaomi AI Interpreter | The help screen referred to Call toolbox. The Side toolbox screen showed gaming and video options with no Call toolbox entry. The interpreter service and state provider require Xiaomi's signature or privileged permission `ACCESS_SI`. |
| Google Phone | Its `SodaAudioFileDescriptorProvider` was private to the dialler unless access to a particular URI is explicitly granted. No public live caption feed was identified. |

[Live Caption](https://support.google.com/accessibility/android/answer/9350862?hl=en) can display speech locally on supported phones. Android 16's [CaptioningManager](https://developer.android.com/reference/android/view/accessibility/CaptioningManager) reports settings such as whether call captions are enabled. Its callbacks do not deliver spoken words. Guard has no verified source of live SIM captions on this firmware. No caption-based warning was tested on a live call.

The **Live transcript** panel in revision `ff74b8a` displayed text from a [speech decoder](../../app/src/lab/prototype/java/com/example/scamcallmonitor/consumer/LiveAudioConsumer.kt). Its [audio capture prototype](../../app/src/lab/prototype/java/com/example/scamcallmonitor/engine/LiveAudioCaptureEngine.kt) required a privileged shell helper and scrcpy. Restoring the panel alone would leave it without caller audio on this phone.

To repeat the settings resolution and manifest checks after a firmware update, put Android SDK `adb` and `apkanalyzer` on PATH and use Python 3.9 or newer. The script examines temporary copies of the three installed base APKs on the computer. It does not read app data or open any screens. Verify any newly advertised features separately on the phone before testing a call.

```sh
python3 scripts/sim-audio-check/captions.py "$ANDROID_SERIAL"
```

## Reproduce the microphone checks without a live call

Use JDK 21, Android SDK Platform 36 or 37.0, Build Tools 36.0.0, ANDROID_HOME and the Android debug keystore. The default idle check installs a temporary test-only APK with microphone permission, checks input initialization in normal audio mode, then removes the test APK. Idle mode never starts microphone capture. The APK has no internet permission, phone role, call commands, audio reads or file exports. Guard is optional for the input check.

```sh
scripts/sim-audio-check/check.sh "$ANDROID_SERIAL"
```

The two emulator modes require a disposable M50_ Android 16 emulator with host audio disabled. Start the baseline unlocked with no simulated call. For the second run, use the emulator's cellular controls to simulate an incoming call, answer in the Android dialler and select speaker. End the simulated call afterward. These modes briefly activate each recorder to sample the framework's policy flags. They never read audio samples.

```sh
scripts/sim-audio-check/check.sh emulator-5574 emulator-baseline
scripts/sim-audio-check/check.sh emulator-5574 emulator-speaker
```

To reproduce the separate speech test on an idle test device with the matching Guard debug and instrumentation APKs and the verified Tiny model installed, run the following. The test streams the test APK's bundled clips. No call, microphone, gateway or network is needed.

```sh
adb -s "$ANDROID_SERIAL" shell am instrument -w -e liveQueue yes \
  -e class 'com.example.scamcallmonitor.LiveSpeechTest#realtimeQueue' \
  com.example.scamcallmonitor.guard.test/androidx.test.runner.AndroidJUnitRunner
```

## One physical speakerphone check

Use an idle handset and arrange a test call with someone who agrees. Keep USB connected. Choose the second command only if the phone requires its own package installer. It stages a signed diagnostic APK in Downloads for up to five minutes and verifies the installed file before running it.

```sh
scripts/sim-audio-check/check.sh "$ANDROID_SERIAL" phone-speaker
scripts/sim-audio-check/check.sh "$ANDROID_SERIAL" phone-speaker --manual-install
```

Allow microphone access while the app is in use. Wait for the ready message, then place the agreed call within four minutes. Select the built-in speaker and keep the screen unlocked. The visible check activates each microphone source for about one second, querying only Android’s silencing flag. Leaving the test window or changing the route interrupts the check. No words, numbers or audio samples are needed. End the call yourself. The script removes its own test package and any staged APK when it exits. If the phone disconnects, check for leftovers on the phone.

An unsilenced input alone cannot prove that the caller can be heard or that speech analysis works. This tool does not enable ongoing listening.
