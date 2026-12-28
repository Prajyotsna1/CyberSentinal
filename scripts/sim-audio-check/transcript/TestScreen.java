package dev.cybersentinel.transcript;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

/** Foreground, affirmative consent and one active test session are all required. */
public final class TestScreen extends Activity {
    private static final int INK=0xff10171f, TEXT=0xfff2f5f8, SECOND=0xffc3cdda, GOLD=0xffffda86,
        RED=0xffffa392, MINT=0xff91e5c7;
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView state, lines, note, preview, alert, title;
    private Button stop, delete;
    private CheckBox consent;
    private ScrollView scroll;
    private Transcript file;
    private String saved = "";
    private boolean readFailed, running, finished, writeFailed;
    private long started, beat;
    private int owner, highest;

    private int dp(int v) { return Math.round(v*getResources().getDisplayMetrics().density); }
    private TextView text(LinearLayout col, String s, int size, int color, int gap) {
        TextView view = new TextView(this);
        view.setText(s); view.setTextColor(color); view.setTextSize(size);
        view.setPadding(0,dp(gap),0,dp(3)); view.setLineSpacing(dp(2),1f);
        col.addView(view, -1,-2); return view;
    }
    private Button button(LinearLayout col, String s, int color) {
        Button b=new Button(this); b.setText(s); b.setAllCaps(false); b.setTextColor(INK);
        b.setTextSize(17); b.setTypeface(null, Typeface.BOLD);
        GradientDrawable bg = new GradientDrawable(); bg.setColor(color); bg.setCornerRadius(dp(14));
        b.setBackground(bg); b.setFilterTouchesWhenObscured(true);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(55));
        params.topMargin=dp(10); col.addView(b,params); return b;
    }
    @Override public void onCreate(Bundle in) {
        super.onCreate(in);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        file = new Transcript(this);
        try { saved = file.read(); } catch(Exception e) { readFailed = true; }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL); col.setBackgroundColor(INK);
        col.setOnApplyWindowInsetsListener((view,ins)->{
            Insets bars=ins.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            view.setPadding(dp(21)+bars.left,dp(12)+bars.top,dp(14)+bars.right,dp(15)+bars.bottom);
            return ins;
        });
        text(col,"CYBERSENTINEL    /    CALL TEST",12,GOLD,0).setLetterSpacing(.1f);
        title=text(col,"Live transcript",27,TEXT,9); title.setTypeface(null,Typeface.BOLD);
        state=text(col,"Waiting for a test session",16,MINT,6);
        alert=text(col,"",18,RED,5); alert.setVisibility(View.GONE); alert.setTypeface(null,Typeface.BOLD);
        scroll=new ScrollView(this);
        LinearLayout body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body,-1,-2); col.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        lines=text(body, saved.isEmpty() ? "The one-call test needs a temporary helper. No background listening." : saved,18,TEXT,16);
        preview=text(body,"",16,SECOND,6);
        note=text(col,readFailed ? "Could not open the saved test." : saved.isEmpty() ?
            "No recording. Only agreed test text is saved on this phone." : "Saved on this phone  ·  No audio stored",14,SECOND,8);
        consent=new CheckBox(this); consent.setText("Everyone agrees to transcription and saving test text on this phone.");
        consent.setTextColor(TEXT); consent.setTextSize(16); consent.setVisibility(View.GONE);
        consent.setFilterTouchesWhenObscured(true); col.addView(consent,-1,-2);
        stop=button(col,"Start 45-second test",GOLD); stop.setVisibility(View.GONE);
        stop.setOnClickListener(v->{
            if (running) { finishTest("Test stopped"); return; }
            if (!consent.isChecked() || !allowed() || owner==0 || now()-beat>1800 || finished) return;
            running=true; started=now(); lines.setText("");
            consent.setVisibility(View.GONE); stop.setText("Stop test");
            state.setText("Starting caller audio…"); note.setText("Only text is saved. Leaving this screen stops the test.");
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
        consent.setOnCheckedChangeListener((b,v)->{ stop.setEnabled(v); stop.setAlpha(v?1f:.5f); });
        stop.setEnabled(false); stop.setAlpha(.5f);
        delete=button(col,"Delete saved test",SECOND);
        delete.setVisibility(saved.isEmpty() && !readFailed ? View.GONE:View.VISIBLE);
        delete.setOnClickListener(v->new AlertDialog.Builder(this).setMessage("Delete the saved test transcript from this phone?")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                try { file.clear(); recreate(); } catch(Exception e) { note.setText("Could not delete. Clear app storage in Settings."); }
            }).show());
        if (!saved.isEmpty()) { title.setText("Saved transcript"); state.setText("Test ended"); }
        setContentView(col);
    }
    private long now(){return SystemClock.elapsedRealtime();}
    private boolean allowed() {
        return TestMessages.screen==this && hasWindowFocus() && !isInMultiWindowMode()
            && !getSystemService(KeyguardManager.class).isKeyguardLocked()
            && getSystemService(AudioManager.class).getMode()==AudioManager.MODE_IN_CALL;
    }
    private void finishTest(String status) {
        if (!running && owner==0) return;
        running=false; finished=true; owner=0;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        state.setText(status); preview.setText(""); stop.setVisibility(View.GONE); consent.setVisibility(View.GONE);
        note.setText(writeFailed?"Text could not be saved.":saved.isEmpty()?"No transcript saved.":"Saved on this phone  ·  No audio stored");
        if (saved.isEmpty()) lines.setText("No speech was transcribed. This gives no assurance about the caller.");
        else delete.setVisibility(View.VISIBLE);
    }
    private final Runnable tick = new Runnable() {
        public void run() {
            if (owner!=0 && (!allowed() || now()-beat>2500 || (running && now()-started>=45000))) finishTest("Test ended");
            if (running) stop.setText("Stop test    ·    "+Math.max(0,45-(now()-started)/1000)+"s");
            main.postDelayed(this,250);
        }
    };
    @Override public void onResume() { super.onResume(); TestMessages.screen=this; main.post(tick); }
    @Override public void onPause() {
        finishTest("Test stopped"); main.removeCallbacks(tick);
        if(TestMessages.screen==this) TestMessages.screen=null; super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f); if (!f && running) finishTest("Test stopped");
    }
    String message(String op, String arg, int caller) {
        if (finished || readFailed || (!running && !saved.isEmpty())) return "closed";
        if (!allowed()) return owner==0?"waiting":"closed";
        if (owner==0 && op.equals("attach")) {
            owner=caller; state.setText("SIM call connected  ·  English");
            lines.setText("Use a made-up example only. Ask the other person to speak after “Listening” appears, then pause between sentences.");
            consent.setVisibility(View.VISIBLE); stop.setVisibility(View.VISIBLE);
        }
        if (owner!=caller) return "closed";
        beat=now();
        if (op.equals("end")) { finishTest("Test ended"); return "closed"; }
        if (!running) return "ready";
        if (now()-started>=45000) { finishTest("Test ended"); return "closed"; }
        if (arg!=null && op.equals("status")) state.setText(arg);
        if (arg!=null && op.equals("preview")) preview.setText(arg);
        if (arg!=null && !arg.isEmpty() && op.matches("DANGER|CAUTION|UNABLE|NO_CLEAR_WARNING")){
            int severity = op.equals("DANGER") ? 2 : op.equals("CAUTION") ? 1 : 0;
            if (severity>highest) {
                highest=severity; alert.setVisibility(View.VISIBLE);
                alert.setText(severity==2?"Possible scam. Don’t share codes or send money.":"Be careful. Verify this request independently.");
            }
            String row = String.format(Locale.ROOT,"0:%02d",(beat-started)/1000)
                + (severity==2?"   ·   Possible scam":severity==1?"   ·   Caution":"") + "\n" +arg;
            saved += (saved.isEmpty()?"":"\n\n") + row;
            lines.setText(saved); preview.setText(""); scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
            try { file.write(saved); writeFailed=false; note.setText("Text saved on this phone  ·  No audio stored"); }
            catch(Exception e) { writeFailed=true; note.setText("Text could not be saved."); }
        }
        return running?"live":"closed";
    }
}
