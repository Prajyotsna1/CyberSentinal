package dev.cybersentinel.test;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import java.lang.reflect.*;
import java.io.*;
import java.util.*;
public class Verify extends Instrumentation {
  public void onCreate(Bundle options){super.onCreate(options);start();}
  public void onStart(){
    Bundle b=new Bundle();
    try {
      Context ctx=getTargetContext();
      if(!Build.HARDWARE.equals("ranchu")&&!Build.HARDWARE.equals("goldfish"))throw new AssertionError();
      Class<?> file=ctx.getClassLoader().loadClass("dev.cybersentinel.transcript.Transcript");
      Constructor<?> ctor=file.getDeclaredConstructor(Context.class);ctor.setAccessible(true);
      Object t=ctor.newInstance(ctx);
      Method read=file.getDeclaredMethod("read"),save=file.getDeclaredMethod("write",String.class),clear=file.getDeclaredMethod("clear");
      read.setAccessible(true);save.setAccessible(true);clear.setAccessible(true);
      if(!"".equals(read.invoke(t)))throw new AssertionError();
      save.invoke(t,"dummy text for testing");
      if(!"dummy text for testing".equals(read.invoke(ctor.newInstance(ctx))))throw new AssertionError();
      if(new String(java.nio.file.Files.readAllBytes(new File(ctx.getNoBackupFilesDir(),"last-test").toPath())).contains("dummy text"))throw new AssertionError();
      Method append=file.getDeclaredMethod("append",String.class);
      append.setAccessible(true);
      String longRow="long synthetic text ".repeat(500);
      append.invoke(t,longRow);
      append.invoke(t,"after rotation");
      append.invoke(ctor.newInstance(ctx),"next session");
      String expected="dummy text for testing\n\n—  New call test  —\n\n"+longRow+"\n\nafter rotation\n\n—  New call test  —\n\nnext session";
      if(!expected.equals(read.invoke(ctor.newInstance(ctx))))throw new AssertionError("pages");
      for(File f:ctx.getNoBackupFilesDir().listFiles()){
        if(f.getName().startsWith("test-page-") && new String(java.nio.file.Files.readAllBytes(f.toPath())).contains("synthetic"))
          throw new AssertionError("plaintext");
      }
      b.putBoolean("encrypted-pages-and-upgrade",true);
      clear.invoke(t);
      if(!"".equals(read.invoke(t)))throw new AssertionError();
      b.putBoolean("encrypted-roundtrip-and-delete",true);
      Activity a=startActivitySync(new Intent().setClassName(ctx,"dev.cybersentinel.transcript.TestScreen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("review",false));
      Class<?> cl=a.getClass();
      Method elapsed=cl.getDeclaredMethod("elapsed",long.class);
      elapsed.setAccessible(true);
      if(!"0:46".equals(elapsed.invoke(null,46000L)) || !"1:02".equals(elapsed.invoke(null,62000L))
          || !"1:01:01".equals(elapsed.invoke(null,3661000L)))throw new AssertionError("elapsed");
      b.putBoolean("duration-display",true);
      Field button=cl.getDeclaredField("stop"); button.setAccessible(true);
      Field consent=cl.getDeclaredField("consent");consent.setAccessible(true);
      Field running=cl.getDeclaredField("running");running.setAccessible(true);
      Field session=cl.getDeclaredField("session");session.setAccessible(true);
      android.widget.Button stop=(android.widget.Button)button.get(a);
      for(int i=0;i<160 && stop.getVisibility()!=0;i++)SystemClock.sleep(80);
      if(stop.getVisibility()!=0||stop.isEnabled())throw new AssertionError("initial");
      b.putBoolean("model-and-consent-gate",true);
      android.widget.CheckBox box=(android.widget.CheckBox)consent.get(a);
      runOnMainSync(()->{box.performClick();stop.performClick();});
      if(running.getBoolean(a)||session.get(a)!=null)throw new AssertionError("idle");
      b.putBoolean("idle-refusal",true);
      runOnMainSync(a::finish);
    }catch(Throwable e){b.putString("error",e.getClass().getName());b.putString("at",e.getStackTrace()[0].toString());}
    finish(Activity.RESULT_OK,b);
  }
}
