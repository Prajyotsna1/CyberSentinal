package dev.cybersentinel.audiocheck;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder.AudioSource;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;

/** Checks Android policy flags only. Never reads audio samples or controls a call. */
public final class InputCheck extends Instrumentation {
    private static final String GUARD = "com.example.scamcallmonitor.guard";

    private String mode;

    @Override public void onCreate(Bundle args) {
        mode = args.getString("mode", "idle");
        super.onCreate(args);
        start();
    }

    private String input(int source, Foreground foreground) {
        AudioRecord record = null;
        try {
            AudioFormat format = new AudioFormat.Builder()
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16000).build();
            record = new AudioRecord.Builder().setAudioSource(source).setAudioFormat(format)
                .setBufferSizeInBytes(32000).build();
            if (record.getState() != AudioRecord.STATE_INITIALIZED) return "uninitialized";
            if (foreground == null) return "initialized";
            if (!validScreen(foreground)) return "interrupted";
            record.startRecording();
            for (int i = 0; i < 4; i++) {
                SystemClock.sleep(100);
                if (!validScreen(foreground)) return "interrupted";
            }
            String status = null;
            for (int i = 0; i < 5; i++) {
                if (!validScreen(foreground)) return "interrupted";
                AudioRecordingConfiguration config = record.getActiveRecordingConfiguration();
                if (config == null) return "no-config";
                String next = config.isClientSilenced() ? "silenced" : "not-silenced";
                if (status != null && !status.equals(next)) return "changed";
                status = next;
                SystemClock.sleep(150);
            }
            return status;
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName();
        } finally {
            if (record != null) record.release();
        }
    }

    @Override public void onStart() {
        Context app = getTargetContext();
        Bundle result = new Bundle();
        boolean mic = app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        if (!mic && mode.equals("idle")) {
            PermissionScreen grant = (PermissionScreen) startActivitySync(new Intent(app, PermissionScreen.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            try {
                for (int i = 0; i < 600 && !grant.answered; i++) SystemClock.sleep(100);
                mic = app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
            } finally {
                runOnMainSync(grant::finish);
            }
        }
        boolean idle = app.getSystemService(AudioManager.class).getMode() == AudioManager.MODE_NORMAL;
        result.putBoolean("ordinaryMicPermission", mic);
        result.putBoolean("normalAudioMode", idle);
        PackageManager pm = app.getPackageManager();
        try {
            pm.getApplicationInfo(GUARD, 0);
            for (String permission : new String[]{"CAPTURE_AUDIO_OUTPUT", "CAPTURE_VOICE_COMMUNICATION_OUTPUT",
                    "CALL_AUDIO_INTERCEPTION"}) {
                result.putBoolean("guard." + permission, pm.checkPermission(
                    "android.permission." + permission, GUARD) == PackageManager.PERMISSION_GRANTED);
            }
        } catch (PackageManager.NameNotFoundException e) {
            result.putString("guard", "not-installed");
        }
        boolean emulator = Build.HARDWARE.equals("ranchu") || Build.HARDWARE.equals("goldfish");
        boolean phoneTest = mode.equals("phone-speaker") && !emulator;
        if (mic && (phoneTest || (emulator && (mode.equals("emulator-baseline") || mode.equals("emulator-speaker"))))) {
            AudioManager audio = app.getSystemService(AudioManager.class);
            boolean speaker = !mode.equals("emulator-baseline");
            if (!matches(audio, speaker)) {
                result.putString("route", "not-ready");
                finish(Activity.RESULT_CANCELED, result);
                return;
            }
            Foreground screen = (Foreground) startActivitySync(new Intent(app, Foreground.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            boolean complete;
            try {
                waitForIdleSync();
                for (int i = 0; i < 30 && !screen.focused && !screen.interrupted; i++) SystemClock.sleep(100);
                boolean valid = validScreen(screen);
                if (valid) {
                    result.putString("MIC", input(AudioSource.MIC, screen));
                    result.putString("VOICE_RECOGNITION", input(AudioSource.VOICE_RECOGNITION, screen));
                    result.putString("VOICE_COMMUNICATION", input(AudioSource.VOICE_COMMUNICATION, screen));
                }
                result.putBoolean("speakerTest", speaker);
                result.putInt("audioMode", audio.getMode());
                complete = valid && validScreen(screen);
            } finally {
                runOnMainSync(screen::finish);
            }
            finish(complete ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
            return;
        }
        if (!mode.equals("idle") || !mic || !idle) {
            finish(Activity.RESULT_CANCELED, result);
            return;
        }
        result.putString("MIC", input(AudioSource.MIC, null));
        result.putString("VOICE_RECOGNITION", input(AudioSource.VOICE_RECOGNITION, null));
        result.putString("VOICE_DOWNLINK", input(AudioSource.VOICE_DOWNLINK, null));
        result.putString("VOICE_CALL", input(AudioSource.VOICE_CALL, null));
        finish(Activity.RESULT_OK, result);
    }

    private boolean validScreen(Foreground screen) {
        return screen.focused && !screen.interrupted &&
            matches(screen.getSystemService(AudioManager.class), !mode.equals("emulator-baseline"));
    }

    private boolean matches(AudioManager audio, boolean speaker) {
        if (!speaker) return audio.getMode() == AudioManager.MODE_NORMAL;
        AudioDeviceInfo device = audio.getCommunicationDevice();
        return audio.getMode() == AudioManager.MODE_IN_CALL && device != null &&
            device.getType() == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
    }
}
