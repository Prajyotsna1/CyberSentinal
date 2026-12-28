package dev.cybersentinel.audiocheck;

import android.Manifest;
import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

/** Ask the phone owner through Android's own microphone permission dialog. */
public final class PermissionScreen extends Activity {
    volatile boolean answered;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setText("Speakerphone microphone test\n\nAndroid will check whether the microphone is silenced. No speech is read, saved or sent.");
        text.setGravity(Gravity.CENTER);
        text.setPadding(48, 48, 48, 48);
        text.setTextSize(20);
        setContentView(text);
        requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, 1);
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        answered = true;
    }
}
