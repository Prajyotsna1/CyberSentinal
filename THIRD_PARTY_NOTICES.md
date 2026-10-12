# Third-Party Notices & Attribution

This project, **ScamCallMonitor**, incorporates architectural patterns, AIDL definitions, and source code adapted from the open-source project **ShizuCallRecorder**.

## ShizuCallRecorder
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
