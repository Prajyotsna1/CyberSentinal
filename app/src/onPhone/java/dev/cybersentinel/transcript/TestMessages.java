package dev.cybersentinel.transcript;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.util.concurrent.*;

/** Only a live, foreground, locally approved test accepts input. No user data flows back. */
public final class TestMessages extends ContentProvider {
    static TestScreen screen;
    @Override public boolean onCreate(){return true;}
    @Override public Bundle call(String method, String session, Bundle input) {
        if(Binder.getCallingUid()!=2000) throw new SecurityException();
        Bundle reply=new Bundle();
        if (session==null || session.length()!=36) return reply;
        final int pid=Binder.getCallingPid();
        short[] frame=input==null?null:input.getShortArray("block");
        if(frame!=null && frame.length!=1600)return reply;
        FutureTask<Boolean> delivery=new FutureTask<>(()->screen!=null && screen.receive(session,pid,method,frame));
        new Handler(Looper.getMainLooper()).post(delivery);
        try {reply.putBoolean("accepted",delivery.get(500,TimeUnit.MILLISECONDS));}
        catch(Exception e){delivery.cancel(false);}
        return reply;
    }
    @Override public String getType(Uri u){return null;}
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
