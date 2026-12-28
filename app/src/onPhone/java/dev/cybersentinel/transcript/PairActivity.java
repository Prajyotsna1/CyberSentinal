package dev.cybersentinel.transcript;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;

public final class PairActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private LinearLayout form;
    private TextView status;
    private EditText pairing, code, connect;
    private CheckBox remember;
    private Button pairButton,connectButton, test,reminders,disconnect;
    private boolean busy, openAfterCheck;
    private static final int INK=0xff10171f, FG=0xffedf3fc, GOLD=0xffffd88a, MINT=0xff8ce9ca;
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private TextView note(String message,int size,int ink){
        TextView t=new TextView(this);t.setText(message);t.setTextSize(size);t.setTextColor(ink);
        t.setPadding(0,dp(9),0,dp(5));form.addView(t,-1,-2);return t;
    }
    private Button action(String title,int color,View.OnClickListener tap){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(16);b.setTypeface(null,Typeface.BOLD);
        GradientDrawable bg=new GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(14));b.setBackground(bg);
        b.setTextColor(INK);b.setFilterTouchesWhenObscured(true);b.setOnClickListener(tap);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(9);b.setMinHeight(dp(50));
        form.addView(b,lp);return b;
    }
    private EditText number(String hint, boolean secret){
        EditText input=new EditText(this);input.setHint(hint);input.setTextColor(FG);input.setHintTextColor(0xffafbccc);
        input.setInputType(InputType.TYPE_CLASS_NUMBER|(secret?InputType.TYPE_NUMBER_VARIATION_PASSWORD:0));
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(secret?6:5)});
        input.setSaveEnabled(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setFilterTouchesWhenObscured(true);form.addView(input,-1,-2);return input;
    }
    private void open(boolean review){
        startActivity(new Intent(this,TestScreen.class).putExtra("review",review));
    }
    @Override protected void onCreate(Bundle s){
        super.onCreate(s);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(INK);
        scroll.setOnApplyWindowInsetsListener((v,in)->{
            Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(dp(21)+i.left,i.top+dp(14),dp(21)+i.right,i.bottom+dp(24));return in;});
        form=new LinearLayout(this); form.setOrientation(LinearLayout.VERTICAL); scroll.addView(form,-1,-2);
        note("CYBERSENTINEL    /    ENGLISH",12,GOLD).setLetterSpacing(.1f);
        note("Live SIM scam detection",27,FG).setTypeface(null,Typeface.BOLD);
        note("Checks one call until you stop, leave the screen or hang up. Get everyone’s permission first. The test saves text on this phone and discards audio.",15,FG);
        action("View saved transcript",FG,v->open(true));
        status=note("",17,MINT);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        test=action("Open live check during a call",MINT,v->openCall());
        note("Optional call reminders use Phone and Notifications to show a shortcut when you dial or answer. No numbers are read. You still confirm each call.",15,FG);
        reminders=action("",FG,v->toggleReminders());
        note("Pairing grants broad debugging access. Use trusted Wi-Fi. This test connects only to this phone. Turn Wireless debugging off and forget the pairing when done.",15,GOLD);
        note("1   In Developer options, turn on Wireless debugging. Note the port after the colon on that page. Keep Settings and CyberSentinel open in split screen.",15,FG);
        action("Developer options",FG,v->{
            try{ startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)); }
            catch(android.content.ActivityNotFoundException e){update("Open Developer options from Settings.");}
        });
        connect=number("Connection port",false);
        note("2   Tap Pair device with pairing code. Enter the new port in the dialog and its code here. Keep the dialog open.",15,FG);
        pairing=number("Pairing port",false);code=number("Six-digit code",true);
        remember=new CheckBox(this);
        remember.setText("Remember this phone’s debugging pairing for up to 30 days");
        remember.setTextColor(FG);
        remember.setTextSize(15);
        remember.setFilterTouchesWhenObscured(true);
        remember.setChecked(new RememberedPairing(this).exists());
        form.addView(remember,-1,-2);
        pairButton=action("Pair on this phone",GOLD,v->run(true));
        connectButton=action("Check connection",MINT,v->run(false));
        disconnect=action("Disconnect and forget pairing",FG,v->forget());
        note("3   Leave split screen. Once the SIM call connects, tap the reminder or open the live check here. Confirm consent for each call. If the connection port changes, enter the new port and tap Check connection.",15,FG);
        setContentView(scroll);
        update(PhoneLink.ready() ? "Connected to this phone" :
            PhoneLink.canReconnect(this) ? "Pairing available. Open a live check to reconnect." : "No active test");
    }
    private void refreshReminders(){
        boolean enabled=CallReminder.enabled(this);
        reminders.setText(!enabled ? "Enable call reminders" : CallReminder.available(this)
            ? "Turn off call reminders" : "Reminders blocked · Turn off");
    }
    private void toggleReminders(){
        if(CallReminder.enabled(this)){
            CallReminder.enable(this,false);
            refreshReminders();
        } else if(CallReminder.available(this)){
            CallReminder.enable(this,true);
            refreshReminders();
        } else {
            String phone=android.Manifest.permission.READ_PHONE_STATE;
            requestPermissions(android.os.Build.VERSION.SDK_INT>=33
                ? new String[]{phone,android.Manifest.permission.POST_NOTIFICATIONS} : new String[]{phone},57);
        }
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request!=57)return;
        boolean allowed=CallReminder.available(this);
        CallReminder.enable(this,allowed);
        refreshReminders();
        if(!allowed)update("Reminders off. Allow Phone and notifications in Android app settings.");
    }
    private void clear(){code.setText("");pairing.setText("");}
    private void update(String text){
        status.setText(text);
        boolean canReconnect=PhoneLink.canReconnect(this);
        test.setEnabled(!busy && canReconnect);
        test.setAlpha(test.isEnabled()?1f:.45f);
        pairButton.setEnabled(!busy && !PhoneLink.ready());
        connectButton.setEnabled(!busy && canReconnect);
        disconnect.setEnabled(!busy && canReconnect);
        remember.setEnabled(!busy);
    }
    private void forget(){
        clear();
        busy=true;
        update("Disconnecting…");
        worker.execute(()->{
            String result;
            try {
                PhoneLink.forgetHere(getApplicationContext());
                result="Disconnected. Also forget CyberSentinel-local-test in Wireless debugging settings.";
            } catch(Exception e) {
                result="Disconnected. Remove CyberSentinel-local-test in Wireless debugging settings.";
            }
            String message=result;
            runOnUiThread(()->{
                if(isDestroyed() || isFinishing())return;
                remember.setChecked(new RememberedPairing(this).exists());
                busy=false;
                update(message);
            });
        });
    }
    private int port(EditText t){
        try{return Integer.parseInt(t.getText().toString());}catch(Exception e){return 0;}
    }
    private void run(boolean pair){
        if(busy)return;
        String pin=code.getText().toString();int a=port(pairing),b=port(connect);
        if(pair && (!PhoneLink.validPort(a)||!pin.matches("[0-9]{6}"))){update("Enter the pairing port and six digits.");return;}
        if(!PhoneLink.validPort(b)||b==a){update("Enter the separate connection port from Wireless debugging.");return;}
        checkConnection(pair,a,pin,b,false);
    }
    private void openCall(){
        if(busy)return;
        if(PhoneLink.ready()){open(false);return;}
        if(!PhoneLink.canReconnect(this)){
            update("Pair first to check this call.");
            return;
        }
        checkConnection(false,0,"",port(connect),true);
    }
    private void checkConnection(boolean pair,int pairingPort,String pin,int requestedPort,boolean openWhenReady){
        openAfterCheck=openWhenReady;
        boolean savePairing=remember.isChecked();
        clear();busy=true;update(pair?"Pairing…":"Checking this phone…");
        worker.execute(()->{
            android.content.Context context=getApplicationContext();
            int tryPort=requestedPort;
            String result;
            try{
                if(pair) {
                    PhoneLink.pairHere(pairingPort,pin);
                } else {
                    int savedPort=PhoneLink.restorePort(context);
                    if(!PhoneLink.validPort(tryPort))tryPort=savedPort;
                }
                PhoneLink.connectHere(context,tryPort);
                try {
                    PhoneLink.rememberHere(context,savePairing);
                    result="Ready for one agreed test call";
                } catch(Exception e) {
                    result="Connected. Could not update the saved pairing.";
                }
            } catch(io.github.muntashirakon.adb.AdbPairingRequiredException e) {
                result="Android no longer accepts this pairing. Pair again with a new code.";
            } catch(Exception e){
                result=PhoneLink.paired() ? "Check that Wireless debugging is on and enter its current connection port."
                    : pair ? "Pairing failed. Get a new code and check both ports." : "Saved pairing unavailable. Pair again.";
            }
            int attemptedPort=tryPort;
            final String msg=result;
            runOnUiThread(()->{
                busy=false;
                if(isDestroyed() || isFinishing())return;
                if(connect.getText().length()==0 && PhoneLink.validPort(attemptedPort))
                    connect.setText(Integer.toString(attemptedPort));
                update(msg);
                if(openAfterCheck && PhoneLink.ready() && hasWindowFocus())open(false);
                openAfterCheck=false;
            });
        });
    }
    @Override protected void onResume(){
        super.onResume();
        refreshReminders();
        if(getIntent().getBooleanExtra("fromCall",false)){
            getIntent().removeExtra("fromCall");
            openCall();
            return;
        }
        if(test!=null && !busy && test.isEnabled() && !PhoneLink.ready())update("Connection ended. Check Wireless debugging.");
    }
    @Override protected void onStop(){openAfterCheck=false;clear();super.onStop();}
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
