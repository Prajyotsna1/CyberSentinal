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
    private boolean running, finished, writeFailed;
    private long started, beat;
    private int owner, highest;
    private int pendingWrites;
    private LocalSpeech speech;
    private java.util.UUID session;
    private boolean hasAudio;
    private int lastSeverity;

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
        boolean review = getIntent().getBooleanExtra("review",true);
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
        lines=text(body,"",18,TEXT,16);
        preview=text(body,"",16,SECOND,6);
        note=text(col,"No audio stored",14,SECOND,8);
        consent=new CheckBox(this); consent.setText("Everyone agrees to transcription and saving test text on this phone.");
        consent.setTextColor(TEXT); consent.setTextSize(16); consent.setVisibility(View.GONE);
        consent.setFilterTouchesWhenObscured(true); col.addView(consent,-1,-2);
        stop=button(col,"Start for this call",GOLD); stop.setVisibility(View.GONE);
        stop.setOnClickListener(v->{
            if (running) { finishTest("Test stopped"); return; }
            if (!consent.isChecked() || finished) return;
            if (!allowed() || !PhoneLink.ready()) { state.setText("Use full screen on an active SIM call and check pairing.");return; }
            CallReminder.cancel(this);
            running=true; started=beat=now();
            session=java.util.UUID.randomUUID();
            java.util.UUID id=session;
            new Thread(()->{
                boolean ok=false;
                try {ok=PhoneLink.launch(getApplicationContext(),id);} catch(Exception ignored){}
                String status=ok?"Call ended or no longer eligible":"Audio access ended. Check the call and pairing.";
                runOnUiThread(()->{if(running && id.equals(session))finishTest(status);});
            },"one-call test").start(); lines.setText("");
            consent.setVisibility(View.GONE); stop.setText("Stop test");
            state.setText("Starting caller audio…"); note.setText("Only text is saved. Leaving this screen stops the test.");
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
        consent.setOnCheckedChangeListener((b,v)->{ stop.setEnabled(v); stop.setAlpha(v?1f:.5f); });
        stop.setEnabled(false); stop.setAlpha(.5f);
        delete=button(col,"Delete all saved tests",SECOND);
        delete.setVisibility(View.GONE);
        delete.setOnClickListener(v->new AlertDialog.Builder(this).setMessage("Delete all saved test transcripts from this phone?")
            .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                delete.setEnabled(false);
                Transcript.IO.execute(()->{
                    try { file.clear(); runOnUiThread(()->{if(!isDestroyed())recreate();}); }
                    catch(Exception e) { runOnUiThread(()->note.setText("Could not delete. Clear app storage in Settings.")); }
                });
            }).show());
        if (review) {
            title.setText("Saved transcripts");state.setText("No active test");
            lines.setText("Opening saved transcripts…");
            Transcript.IO.execute(()->{
                String history;
                try { history=file.read(); } catch(Exception e) { history=null; }
                String result=history;
                runOnUiThread(()->{
                    if(isDestroyed())return;
                    lines.setText(result==null ? "Could not open the saved tests." :
                        result.isEmpty() ? "No saved transcript yet." : result);
                    if(result==null || !result.isEmpty())delete.setVisibility(View.VISIBLE);
                });
            });
        } else {
            state.setText("Preparing English speech…");
            lines.setText("Use a made-up example only. Ask the other person to speak after “Listening” appears, then pause between sentences.");
            note.setText("No time limit. Leaving this screen or locking stops the test.");
            speech=new LocalSpeech(this);
        }
        setContentView(col);
    }
    private long now(){return SystemClock.elapsedRealtime();}
    static String elapsed(long millis) {
        long seconds=millis/1000;
        return seconds<3600 ? String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60)
            : String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);
    }
    private boolean allowed() {
        return TestMessages.screen==this && hasWindowFocus() && !isInMultiWindowMode()
            && !getSystemService(KeyguardManager.class).isKeyguardLocked()
            && getSystemService(AudioManager.class).getMode()==AudioManager.MODE_IN_CALL;
    }
    private void finishTest(String status) {
        if (finished) return;
        session=null; if(speech!=null)speech.close();
        running=false; finished=true; owner=0;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        state.setText(status); preview.setText(""); stop.setVisibility(View.GONE); consent.setVisibility(View.GONE);
        saveStatus();
        if (saved.isEmpty()) lines.setText("No speech was transcribed. This gives no assurance about the caller.");
        else { delete.setText("Delete all saved tests");delete.setVisibility(View.VISIBLE); }
    }
    private void saveStatus() {
        note.setText(writeFailed ? "Some text could not be saved." : pendingWrites>0 ? "Saving text…" :
            saved.isEmpty() ? "No transcript saved." : "Text saved on this phone  ·  No audio stored");
    }
    private void save(String row) {
        pendingWrites++;
        saveStatus();
        Transcript.IO.execute(()->{
            boolean success;
            try { file.append(row); success=true; } catch(Exception e) { success=false; }
            boolean ok=success;
            runOnUiThread(()->{
                if(isDestroyed())return;
                pendingWrites--;
                if(!ok)writeFailed=true;
                saveStatus();
            });
        });
    }
    private final Runnable tick = new Runnable() {
        public void run() {
            if (running && !allowed()) finishTest("Call or foreground session ended");
            if (running && (!PhoneLink.ready() || now()-beat>(owner==0?6000:1500))) finishTest("Caller audio connection lost");
            if (running) stop.setText("Stop test    ·    "+elapsed(now()-started));
            main.postDelayed(this,250);
        }
    };
    @Override public void onResume() { super.onResume(); TestMessages.screen=this; main.post(tick); }
    @Override public void onPause() {
        if(running)finishTest("Test stopped"); main.removeCallbacks(tick);
        if(TestMessages.screen==this) TestMessages.screen=null; super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f); if (!f && running) finishTest("Test stopped");
    }
    @Override protected void onDestroy(){ if(speech!=null)speech.close();super.onDestroy(); }
    boolean isChecking(){return running;}
    void modelReady(){
        if(finished || isDestroyed())return;
        state.setText("English ready  ·  Caller only");
        consent.setVisibility(View.VISIBLE);stop.setVisibility(View.VISIBLE);
    }
    boolean receive(String id,int pid,String method,short[] pcm){
        if (!running || session==null || !id.equals(session.toString()) || !allowed()
            || !PhoneLink.ready())return false;
        if (owner==0 && "gate".equals(method))owner=pid;
        if (owner!=pid) return false;
        beat=now();
        if ("gate".equals(method))return pcm==null;
        if (!"frame".equals(method) || pcm==null)return false;
        if(!hasAudio){state.setText("Listening  ·  Caller audio only");hasAudio=true;}
        if (!speech.offer(pcm)) {finishTest("Speech check fell behind");return false;}
        return true;
    }
    void display(String op,String arg){
        if ("stop".equals(op)) {finishTest(arg);return;}
        if (!running || !allowed()) return;
        if (arg!=null && op.equals("preview")) preview.setText(arg);
        if (arg!=null && !arg.isEmpty() && op.matches("DANGER|CAUTION|UNABLE|NO_CLEAR_WARNING")){
            int severity = op.equals("DANGER") ? 2 : op.equals("CAUTION") ? 1 : 0;
            if (severity>highest) {
                highest=severity; alert.setVisibility(View.VISIBLE);
                alert.setText(severity==2?"Possible scam. Don’t share codes or send money.":"Be careful. Verify this request independently.");
            }
            String row = elapsed(beat-started)
                + (severity>lastSeverity?(severity==2?"   ·   Possible scam":"   ·   Caution"):"") + "\n" +arg;
            lastSeverity=severity;
            saved += (saved.isEmpty()?"":"\n\n") + row;
            if(saved.length()>12000) {
                int cut=saved.indexOf("\n\n",4000);
                saved=saved.substring(cut<0?saved.length()-8000:cut+2);
            }
            lines.setText(saved); preview.setText(""); scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
            save(row);
        }

    }
}
