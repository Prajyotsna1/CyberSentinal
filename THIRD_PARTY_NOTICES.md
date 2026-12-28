# Third-Party Notices & Attribution

This project, **ScamCallMonitor**, incorporates architectural patterns, AIDL definitions, and source code adapted from the open-source project **ShizuCallRecorder**.

## ShizuCallRecorder

The privileged call and shell components below are retained as prototype source under `app/src/lab/prototype/`. Standard, Connected and Lab exclude that archive, the scrcpy server and the prototype speech bindings. The older account, feed and speech integrations in `app/src/legacy/` are also excluded from all three APKs. The local summary store and Connected screening service use Android platform APIs.
- **Author**: kitsumed (Med) and contributors
- **Source Repository**: [https://github.com/kitsumed/ShizuCallRecorder](https://github.com/kitsumed/ShizuCallRecorder)
- **License**: GNU General Public License v3.0 (GPL-3.0) or later
- **License Details**: [LICENSE](LICENSE)

### Components Adapted from ShizuCallRecorder:
1. `IShellService.aidl` & `ILogCallback.aidl` — Inter-process communication interface between the application and privileged shell process.
2. `ShellService.kt` — Privileged user service instantiated by Shizuku in the shell process (UID 2000).
3. `ShellAudioPipeline.kt` — Management of Unix domain sockets, kernel pipes (`ParcelFileDescriptor`), and `app_process` child process execution.
4. `ShellCommandExecutor.kt` — Privileged AppOps permission grant execution.
5. `ShizukuConnectionManager.kt` — Shizuku service binding, availability checks, and permission management.
6. `ServerExtractor.kt` — Extraction and SHA-256 hash verification of the bundled `scrcpy-server` binary asset.
7. `ScrcpyConfig.kt`, `ScrcpyAudioCodec.kt`, `ScrcpyAudioSource.kt` — Configuration constants, argument builders, and codec enumeration for `scrcpy-server`.
8. `ScrcpyClient.kt` — Parser for the scrcpy-server binary stream format (4-byte FourCC header and 12-byte packet envelopes).
9. `InCallDetectionService.kt` — Adapted from `InCallService.kt` to hook into Android Telecom framework.

### Independent & Modified Implementations in ScamCallMonitor:
- **`LiveAudioConsumer.kt`**: A newly created consumer class that inspects live audio packets (logging sequence, PTS, size, delta time, codec), pushes statistics to the live UI state, and immediately discards the packets.
- **`LiveAudioCaptureEngine.kt`**: A stripped-down replacement for `AudioRecordingEngine` that does NOT instantiate any `MediaMuxer`, creates NO `.m4a`/`.ogg` audio files, and writes NO data to storage.
- **`LiveCallMonitorService.kt`**: A simplified foreground service designed purely for proof-of-concept capture verification and real-time monitoring state reporting.
- **`MainActivity.kt` & `MonitorState.kt`**: Minimal testing user interface displaying real-time Shizuku, call, and audio packet statistics.

## scrcpy-server
- **Author**: Genymobile
- **Source Repository**: [https://github.com/Genymobile/scrcpy](https://github.com/Genymobile/scrcpy)
- **License**: Apache License 2.0

### Optional local call test

Only the opt-in `onPhoneTest` build packages [scrcpy-server 4.0](https://github.com/Genymobile/scrcpy/releases/tag/v4.0) with the multilingual Whisper Tiny model described below. Its loopback pairing uses [libadb-android 3.1.1](https://github.com/MuntashirAkon/libadb-android/tree/3.1.1) and [spake2-android 2.2.1](https://github.com/MuntashirAkon/spake2-java), [Conscrypt Android 2.5.3](https://github.com/google/conscrypt/tree/2.5.3) and the [Bouncy Castle Java provider 1.81](https://www.bouncycastle.org/about/license/). These pairing dependencies are excluded from ordinary Standard builds. This test APK is for local development and has not undergone distribution review.

## QR code decoding

[ZXing Core 3.5.4](https://github.com/zxing/zxing/releases/tag/zxing-3.5.4) uses the [Apache License 2.0](https://github.com/zxing/zxing/blob/zxing-3.5.4/LICENSE). The Home checker uses its Java decoder on one user-selected image. The resolved JAR has SHA-256 `71de5d89341b5fcf5dd89da7f44e84d825d0e084cdf3ec77c9abe26b0f0ceb13`.

## Optional screenshot reader

Standard and Lab include the single-threaded [Tesseract4Android 4.9.0](https://github.com/adaptech-cz/Tesseract4Android/releases/tag/4.9.0) runtime ([Apache 2.0](https://github.com/adaptech-cz/Tesseract4Android/blob/master/LICENSE)). The AAR SHA-256 is `bce5d6413a1a5ae3d7240033fbbc851ba3217d0a08d9769400e17a077f42cb2a`. The build restricts JitPack to this module and checks the artifact before assembly. The [upstream component list](https://github.com/adaptech-cz/Tesseract4Android#dependencies) includes the following libraries.

- [Tesseract 5.5.1](https://github.com/tesseract-ocr/tesseract/blob/5.5.1/LICENSE)
- [Leptonica 1.85.0](https://github.com/DanBloomberg/leptonica/blob/1.85.0/leptonica-license.txt)
- [libjpeg 9f](https://www.ijg.org/). This software is based in part on the work of the Independent JPEG Group.
- [libpng 1.6.48](https://github.com/pnggroup/libpng/blob/v1.6.48/LICENSE)

The user may import the upstream [English fast model 4.1.0](https://github.com/tesseract-ocr/tessdata_fast/blob/4.1.0/eng.traineddata) under [Apache 2.0](https://github.com/tesseract-ocr/tessdata_fast/blob/4.1.0/LICENSE). It is 4,113,088 bytes with SHA-256 `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2`. Neither APK bundles that file. The preview manifest signature is local to this project. Upstream did not sign it. Check the complete upstream notices, source distribution and signing arrangements before external distribution.

## Optional file transcription

Both APKs build `libcs_media.so` from the vendored [whisper.cpp](https://github.com/ggml-org/whisper.cpp) and ggml source, version `1.9.5-dev`, Git tree `7dcd578685ec70f3bb138c4cb75732c82fc0058d`. The [MIT notice](app/src/main/cpp/whisper-src/LICENSE) accompanies this source. The standalone file reader uses a new JNI interface. It does not compile the archived call bridge or the old speech integration.

Build 55 also compiles the vendored [llamafile matrix kernel](app/src/main/cpp/whisper-src/ggml/src/ggml-cpu/llamafile/sgemm.cpp) on arm64. Its MIT notice follows.

Copyright 2024 Mozilla Foundation

Permission is hereby granted, free of charge, to any person obtaining
a copy of this software and associated documentation files (the
"Software"), to deal in the Software without restriction, including
without limitation the rights to use, copy, modify, merge, publish,
distribute, sublicense, and/or sell copies of the Software, and to
permit persons to whom the Software is furnished to do so, subject to
the following conditions:

The above copyright notice and this permission notice shall be
included in all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF
MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS
BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN
ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

[OpenAI Whisper code and model weights](https://github.com/openai/whisper#license) use the [MIT licence](https://github.com/openai/whisper/blob/main/LICENSE). The app can accept one of the following upstream multilingual conversions from [ggerganov/whisper.cpp](https://huggingface.co/ggerganov/whisper.cpp). Neither Whisper model ships in the APK.

| Model | Bytes | SHA-256 |
| --- | ---: | --- |
| [ggml-tiny.bin](https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-tiny.bin) | 77,691,713 | `be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21` |
| [ggml-base.bin](https://huggingface.co/ggerganov/whisper.cpp/blob/main/ggml-base.bin) | 147,951,465 | `60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe` |

The project signed the preview manifest locally. It covers the model, language codes, engine version, size, whole-file digest, test phrase and SHA-256 of each successive 1 MiB block. The one-use private key was generated in memory and discarded. The signature establishes the preview allowlist only. External distribution requires release provenance and a maintained signing process.

Each APK includes a project-trained 251-word acoustic fallback and an unknown class. [The training procedure](ml/README.md#offline-speech-word-recognizer) uses randomized synthetic utterances from eSpeak NG. The generated `indic-words.dat` weighs 870,704 bytes and the related `indic-words.txt` vocabulary weighs 3,583 bytes. Build 42 adds a separate 304-word verifier and unknown class with `indic-check.dat` (1,113,220 bytes) and `indic-check.txt` (4,407 bytes). The 8 kHz variants `indic-words-8k.dat` and `indic-check-8k.dat` share the corresponding vocabularies and layouts. All four networks use the same project training procedure and synthetic source. [Package inspection](scripts/check-packages.py) pins all six digests. These files are separate from the signed, user-imported Whisper packs.

The known-phrase audio and Android test fixtures were synthesized offline using [eSpeak NG 1.52.0](https://github.com/espeak-ng/espeak-ng) via espeakng-loader 0.2.4. The APK includes no speech synthesizer. The Android platform decodes AAC and renders reports. [Vosk Hindi](https://alphacephei.com/vosk/models) and [Oriserve Swift](https://huggingface.co/Oriserve/Whisper-Hindi2Hinglish-Swift) were host-side comparisons only. Neither their runtimes nor their weights ship with the app.

### Indic speech

The preview includes [Microsoft ONNX Runtime Android 1.32.0](https://github.com/microsoft/onnxruntime/tree/v1.32.0), AAR SHA-256 `8e8dbb412ed4939675a157702f0c1e3621b436a645af7f7244536ac20bfad628`. See the [MIT notices packaged with the APK](app/src/main/assets/indic-notices.txt) and [runtime third-party notices](https://github.com/microsoft/onnxruntime/blob/v1.32.0/ThirdPartyNotices.txt). The merged app manifest removes the runtime's telemetry provider and both network permissions. The reader disables runtime telemetry.

The [IndicConformer conversions by remiai3](https://huggingface.co/remiai3/STT_MODELS_FOR_APP/tree/667748c1d78e6d9265e8c4cba804095842e99047) credit [AI4Bharat](https://huggingface.co/ai4bharat/indic-conformer-600m-multilingual) and declare MIT. Both builds include the common `tokens.txt` as `indic-tokens.txt` with SHA-256 `ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2`. These two files may be imported separately in the compact build or packaged together uncompressed in the offline build. The local import manifests follow the preview signing procedure above.

| File | Bytes | SHA-256 |
| --- | ---: | --- |
| [indic_conformer_hi.onnx](https://huggingface.co/remiai3/STT_MODELS_FOR_APP/blob/667748c1d78e6d9265e8c4cba804095842e99047/indic_conformer_hi.onnx) | 197,595,593 | `915c71e04dd7e5378a4057fdebb252b3a587188e4e99db6d7ce0909ad5ad05fa` |
| [indic_conformer_mr.onnx](https://huggingface.co/remiai3/STT_MODELS_FOR_APP/blob/667748c1d78e6d9265e8c4cba804095842e99047/indic_conformer_mr.onnx) | 197,595,593 | `1ea81e55c4b9b12624c9d02a5b9c1b6f7c871c78a55ff52d333f81cb5136eaf2` |

The known-phrase WAVs use eSpeak NG at rate 135 with hi+m3 and mr+f3. The separate [evaluation](docs/MEDIA_EVALUATION.md#build-37-voice-checks) uses macOS Lekha, [Piper voices](https://huggingface.co/rhasspy/piper-voices/blob/main/voices.json), [Google FLEURS](https://huggingface.co/datasets/google/fleurs) and [agarwalayushi/hinglish](https://huggingface.co/datasets/agarwalayushi/hinglish). Both datasets list [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Test inputs were converted to 16 kHz mono locally. The new evaluation recordings, reference text and TTS models stay outside the APKs and repository. Check original terms, provenance and required notices before external distribution.

Builds 38 and 39 also evaluate spontaneous speech from [VoiceArena Monsoon Hindi](https://huggingface.co/datasets/VoiceArena/MonsoonASR-Open-ASR-leaderboard-hi-IN/tree/a4b7375e9adea16c16100295976cdb0aabd9fb6d), listed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Selected audio is converted to 16 kHz mono PCM and alternate word spellings are used for scoring. The [Hinglish evaluation](docs/MEDIA_EVALUATION.md#build-39-hinglish-comparison) uses two shards from [agarwalayushi/hinglish](https://huggingface.co/datasets/agarwalayushi/hinglish/tree/6aa2a2e6e07e63f84a5b2e388605372b06bbbb97). Frequent English words in other passages informed the project's hand-written spelling list. No corpus sentences, audio, reference labels or participant identifiers are packaged in the app.

### Lab simulation recordings

The four fixed English WAV files under `app/src/lab/assets/exercise/` were generated locally with the same eSpeak NG 1.52.0 and espeakng-loader 0.2.4 described above. No participant voice is included. The two check phrases use en-us+f3 and en-us at rate 140. The demand and control use en-us+f3 at rate 155. All four are mono 16 kHz PCM. Lab and the debug Pilot packages reuse these fixtures. The exercise uses the existing optional Whisper runtime and user-imported pack. Its Vosk case uses a synthetic final-result payload without a Vosk runtime or model.

### Private internet call test

Pilot Device also uses [ZXing Android Embedded 4.3.0](https://github.com/journeyapps/zxing-android-embedded) for optional camera scanning, ZXing Core for invitation codes, [OkHttp and OkHttp TLS 5.1.0](https://github.com/square/okhttp) for ephemeral TLS credentials and [Okio](https://github.com/square/okio). These packages use Apache License 2.0.

The [Build 47 Pilot](docs/M4_M5_BUILD47.md) uses [AndroidX Core-Telecom](https://developer.android.com/develop/connectivity/telecom/voip-app/telecom) 1.1.0 and [WebRTC Android SDK](https://github.com/webrtc-sdk/android) 150.7871.10. The latter packages the native arm64 WebRTC library. Its Maven distribution declares BSD 3-Clause. Review the upstream [WebRTC license](https://webrtc.googlesource.com/src/+/refs/heads/main/LICENSE) and third-party component notices before any external distribution. These dependencies are confined to the opt-in Pilot debug build.

## Guard and the optional voice gateway

Guard uses [OkHttp 5.1.0](https://github.com/square/okhttp) and [Okio](https://github.com/square/okio) under Apache License 2.0 for HTTPS and WebSockets. Its English speech reader uses the Whisper sources and the separately imported Tiny conversion listed above. The simulator feeds a telephone-band conversion of the existing synthetic demand exercise only during instrumentation.

The [standalone gateway](gateway/package.json) uses [Twilio Node 6.4.1](https://github.com/twilio/twilio-node) and [ws 8.23.4](https://github.com/websockets/ws) under the MIT license. [The lockfile](gateway/package-lock.json) pins the server dependency tree. Preserve the notices distributed with those packages when deploying the server. No Twilio SDK, Twilio auth token or provider test fixtures ship in Guard.

## suiss/ui for Jetpack Compose

The [Kotlin registry](https://suiss.app/ui/r/kotlin-suiss/registry.json) supplies Alert, Empty, Collapsible and Progress under `ui/suiss`. The local versions use the app's Material theme, touch feedback and accessibility settings. The [upstream project](https://github.com/e-suiss/ui) distributes these components under the following terms.

MIT License

Copyright (c) 2026 ademceper

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## Android interface

[Plus Jakarta Sans](https://github.com/google/fonts/tree/main/ofl/plusjakartasans) © 2020 The Plus Jakarta Sans Project Authors is bundled unchanged. The [SIL Open Font License 1.1](app/src/main/assets/licenses/PlusJakartaSans-OFL.txt) ships with the app.

The Jetpack Compose implementation draws on public [Cue Mobile](https://www.cuedesign.space/mobile) interaction designs, especially the [stretching tab bar](https://www.cuedesign.space/mobile?c=floating-tab-bar-with-stretching-pill), [mesh gradient](https://www.cuedesign.space/mobile?c=mesh-gradient-welcome-screen), [expanding pill menu](https://www.cuedesign.space/mobile?c=expanding-pill-menu), [settings hub](https://www.cuedesign.space/mobile?c=profile-and-settings-hub) and [chat](https://www.cuedesign.space/mobile?c=ai-chat-screen). All controls are implemented locally in Kotlin. The crystal shield is original artwork generated for this interface.

The seven-second introduction was rendered with [launch-video](https://github.com/SiddDevZ/launch-video-skill/tree/5c9de60baca51136548053dd3eb51c107647adef) by Siddharth ([MIT license](https://github.com/SiddDevZ/launch-video-skill/blob/5c9de60baca51136548053dd3eb51c107647adef/LICENSE)). It uses custom CyberSentinel illustrations and Plus Jakarta Sans. The Android app bundles the silent animation and plays it locally.
