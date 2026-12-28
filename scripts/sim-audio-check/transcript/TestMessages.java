package dev.cybersentinel.transcript;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.util.concurrent.*;

/** Inbound only. No audio, intent extras, logs or transcript retrieval. */
public final class TestMessages extends ContentProvider {
    static TestScreen screen;
    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(String method, String arg, Bundle extras) {
        if (Binder.getCallingUid() != 2000) throw new SecurityException();
        Bundle result = new Bundle();
        if ("version".equals(method)) {
            result.putInt("version", 1);
            return result;
        }
        if (arg != null && arg.length() > 1000) return result;
        final int caller = Binder.getCallingPid();
        FutureTask<String> task = new FutureTask<>(() ->
            screen == null ? "closed" : screen.message(method, arg, caller));
        new Handler(Looper.getMainLooper()).post(task);
        try { result.putString("state", task.get(900, TimeUnit.MILLISECONDS)); }
        catch (Exception e) { task.cancel(false); }
        return result;
    }
    @Override public String getType(Uri uri) { return null; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v,String s,String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a) { throw new UnsupportedOperationException(); }
}
