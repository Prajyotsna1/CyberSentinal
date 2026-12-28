package dev.cybersentinel.audiocheck;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.TextView;

/** A visible, one-shot test. Leaving this activity ends the check. */
public final class Foreground extends Activity {
    volatile boolean focused;
    volatile boolean interrupted;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        TextView label = new TextView(this);
        label.setText("Checking microphone access…\n\nKeep this screen open for 5 seconds.\n\nNo speech is read or saved.\nLeave this screen to stop.");
        label.setTextSize(22);
        label.setPadding(48, 48, 48, 48);
        label.setGravity(Gravity.CENTER);
        setContentView(label);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (focused && !hasFocus) interrupted = true;
        focused = hasFocus;
    }

    @Override protected void onPause() {
        interrupted = true;
        super.onPause();
    }
}
