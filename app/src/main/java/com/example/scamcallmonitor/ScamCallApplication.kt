package com.example.scamcallmonitor

import android.app.Application
import com.example.scamcallmonitor.media.OcrPack
import com.example.scamcallmonitor.media.ScreenshotReader

class ScamCallApplication : Application() {

    internal val history by lazy { com.example.scamcallmonitor.history.LocalHistory(this) }

    internal val speech by lazy {
        com.example.scamcallmonitor.media.SpeechPack(noBackupFilesDir.resolve("speech"), assets) { file, model ->
            com.example.scamcallmonitor.media.FileSpeech.selfTest(file, model, assets)
        }
    }

    internal val ocr by lazy { OcrPack(noBackupFilesDir.resolve("screenshot-ocr"), ScreenshotReader::selfTest) }

    companion object {
        lateinit var instance: ScamCallApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Load our on-device classifier off the main thread (JSON parse takes a few hundred ms).
        Thread({ com.example.scamcallmonitor.detection.ScamClassifierHolder.loadFromAssets(this) }, "classifier-load").start()
    }
}
