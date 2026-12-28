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

/** Ordered encrypted pages. The original viewer's last-test file remains readable. */
final class Transcript {
    private static final String KEY = "transcript-test";
    // Serialize reads, appends and deletion across activity recreation.
    static final java.util.concurrent.Executor IO = java.util.concurrent.Executors.newSingleThreadExecutor();
    private final AtomicFile file;
    private AtomicFile page;
    private String current = "";
    private File[] pages() throws IOException {
        File[] parts = file.getBaseFile().getParentFile().listFiles((dir,name)->name.matches("test-page-[0-9]{10}"));
        if (parts == null) throw new IOException();
        Arrays.sort(parts);
        return parts;
    }
    void append(String row) throws Exception {
        boolean first = page == null;
        if (first || current.length() >= 8192) {
            File[] parts = pages();
            long next = parts.length == 0 ? 1 : Long.parseLong(parts[parts.length-1].getName().substring(10)) + 1;
            String name = String.format(java.util.Locale.ROOT,"test-page-%010d", next);
            page = new AtomicFile(new File(file.getBaseFile().getParentFile(),name));
            current = first && (parts.length > 0 || file.getBaseFile().exists()) ? "—  New call test  —" : "";
        }
        String updated = current.isEmpty() ? row : current + "\n\n" + row;
        write(page, updated);
        current = updated;
    }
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
    void write(String text) throws Exception { write(file, text); }
    private void write(AtomicFile file, String text) throws Exception {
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
        StringBuilder result = new StringBuilder(read(file));
        for (File part: pages()) {
            if (result.length()>0) result.append("\n\n");
            result.append(read(new AtomicFile(part)));
        }
        return result.toString();
    }
    private String read(AtomicFile file) throws Exception {
        if (!file.getBaseFile().exists()) return "";
        byte[] data = file.readFully();
        if (data.length < 28) throw new IOException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, data, 0, 12));
        byte[] bytes = cipher.doFinal(data, 12, data.length - 12);
        try { return new String(bytes, StandardCharsets.UTF_8); } finally { Arrays.fill(bytes, (byte)0); }
    }
    void clear() throws Exception {
        file.delete();
        for (File part: pages()) new AtomicFile(part).delete();
        store().deleteEntry(KEY);
        page = null;
        current = "";
    }
}
