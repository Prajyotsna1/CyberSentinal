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
    private Button pairButton,connectButton, test,reminders;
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
        note("Live SIM test",27,FG).setTypeface(null,Typeface.BOLD);
        note("Checks one call until you stop, leave the screen or hang up. Get everyone’s permission first. The test saves text on this phone and discards audio.",15,FG);
        action("View saved transcript",FG,v->open(true));
        status=note("",17,MINT);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        test=action("Open test during a call",MINT,v->open(false));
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
        pairButton=action("Pair on this phone",GOLD,v->run(true));
        connectButton=action("Check connection",MINT,v->run(false));
        action("Disconnect",FG,v->{ if(!busy){clear();worker.execute(()->{PhoneLink.disconnectHere();update("Disconnected. Forget the pairing in Settings.");});} });
        note("3   Leave split screen. Once connected, tap the call reminder or open the test here. Reuse the connection for later calls while it stays active. If the app process restarts, pair again.",15,FG);
        setContentView(scroll); update(PhoneLink.ready()?"Connected to this phone":"No active test");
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
        runOnUiThread(()->{
            if(isDestroyed())return;
            status.setText(text);test.setEnabled(!busy && PhoneLink.ready());test.setAlpha(test.isEnabled()?1f:.45f);
            pairButton.setEnabled(!busy && !PhoneLink.ready());connectButton.setEnabled(!busy && PhoneLink.paired());
            if(!busy && !"No active test".equals(text)) Toast.makeText(this,text,Toast.LENGTH_LONG).show();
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
        clear();busy=true;update(pair?"Pairing…":"Checking this phone…");
        worker.execute(()->{
            String result;
            try{
                if(pair)PhoneLink.pairHere(a,pin);
                PhoneLink.connectHere(getApplicationContext(),b);
                result="Ready for one agreed test call";
            } catch(Throwable e){
                PhoneLink.disconnectHere();
                result=PhoneLink.paired()?"Check the connection port and try again.":"Pairing failed. Get a new code and check both ports.";
                result+=" ("+e.getClass().getSimpleName()+")";
            }
            final String msg=result;
            runOnUiThread(()->{
                busy=false;
                if(isDestroyed() || isFinishing())return;
                if(openAfterCheck && PhoneLink.ready() && hasWindowFocus()){
                    open(false);finish();
                } else update(msg);
                openAfterCheck=false;
            });
        });
    }
    @Override protected void onResume(){
        super.onResume();
        refreshReminders();
        if(getIntent().getBooleanExtra("fromCall",false)){
            getIntent().removeExtra("fromCall");
            if(PhoneLink.ready()){open(false);finish();return;}
            int port=PhoneLink.reconnectPort();
            if(PhoneLink.validPort(port)){
                connect.setText(Integer.toString(port));
                openAfterCheck=true;
                run(false);
                return;
            }
            update(PhoneLink.paired() ? "Check the connection port to reconnect." : "Pair first to check this call.");
        }
        if(test!=null && !busy && test.isEnabled() && !PhoneLink.ready())update("Connection ended. Check Wireless debugging.");
    }
    @Override protected void onStop(){openAfterCheck=false;clear();super.onStop();}
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
}
