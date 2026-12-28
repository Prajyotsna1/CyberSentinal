package dev.cybersentinel.transcript;

import android.content.Context;
import android.security.keystore.*;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** A single user-requested test transcript. No plain text on disk or in backups. */
final class Transcript {
    private static final String KEY = "transcript-test";
    private final AtomicFile file;
    Transcript(Context context) { file = new AtomicFile(new File(context.getNoBackupFilesDir(), "last-test")); }
    private static KeyStore store() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        return store;
    }
    private static SecretKey key(boolean create) throws Exception {
        SecretKey key = (SecretKey) store().getKey(KEY, null);
        if (key != null || !create) return key;
        KeyGenerator gen = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256).build());
        return gen.generateKey();
    }
    void write(String text) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] iv = cipher.getIV();
        if (iv.length != 12) throw new IOException();
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        try {
            byte[] data = cipher.doFinal(bytes);
            FileOutputStream out = file.startWrite();
            try { out.write(iv); out.write(data); file.finishWrite(out); }
            catch (IOException e) { file.failWrite(out); throw e; }
        } finally { Arrays.fill(bytes, (byte)0); }
    }
    String read() throws Exception {
        if (!file.getBaseFile().exists()) return "";
        byte[] data = file.readFully();
        if (data.length < 28) throw new IOException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, data, 0, 12));
        byte[] bytes = cipher.doFinal(data, 12, data.length - 12);
        try { return new String(bytes, StandardCharsets.UTF_8); } finally { Arrays.fill(bytes, (byte)0); }
    }
    void clear() throws Exception { file.delete(); store().deleteEntry(KEY); }
}
