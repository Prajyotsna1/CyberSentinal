# Complete Setup & Testing Guide: ScamCallMonitor on Android (From Scratch)

## OnPhone 4 setup

Install just the [combined OnPhone 4 APK](https://github.com/Prajyotsna1/CyberSentinal/releases/download/v1.31.0-onphone.4/CyberSentinel-OnPhone.apk) for live SIM checks, Guard screening and call controls, Pilot Wi-Fi calls and speakerphone checks, and offline checks. The [OnPhone 4 setup guide](https://github.com/Prajyotsna1/CyberSentinal/blob/v1.31.0-onphone.4/SETUP_AND_TESTING_GUIDE.md#install-onphone-4) covers Wireless debugging for SIM audio and the optional permissions for Guard and Pilot.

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
