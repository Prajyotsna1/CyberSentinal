package dev.cybersentinel.transcript;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** An opt-in, device-local debugging identity. The pairing code is never stored. */
final class RememberedPairing {
    private static final String ALIAS = "onphone-pairing";
    private static final int NONCE_BYTES = 12;
    private final AtomicFile file;

    record Identity(PrivateKey key, X509Certificate certificate, int port) {}

    RememberedPairing(Context context) {
        file = new AtomicFile(new File(context.getNoBackupFilesDir(), ALIAS));
    }

    boolean exists() {
        return file.getBaseFile().isFile();
    }

    void save(Identity identity) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key(true));
        byte[] encodedKey = identity.key().getEncoded();
        byte[] plaintext;
        try {
            byte[] certificate = identity.certificate().getEncoded();
            plaintext = ByteBuffer.allocate(8 + encodedKey.length + certificate.length)
                .putInt(identity.port()).putInt(encodedKey.length).put(encodedKey).put(certificate).array();
        } finally {
            Arrays.fill(encodedKey, (byte) 0);
        }
        byte[] ciphertext;
        try {
            ciphertext = cipher.doFinal(plaintext);
        } finally {
            Arrays.fill(plaintext, (byte) 0);
        }
        byte[] nonce = cipher.getIV();
        if (nonce.length != NONCE_BYTES) throw new IOException("Unexpected nonce size");
        FileOutputStream output = file.startWrite();
        try {
            output.write(nonce);
            output.write(ciphertext);
            file.finishWrite(output);
        } catch (IOException failure) {
            file.failWrite(output);
            throw failure;
        }
    }

    Identity read() throws Exception {
        byte[] ciphertext = file.readFully();
        if (ciphertext.length <= NONCE_BYTES + 16 || ciphertext.length > 8192) {
            throw new IOException("Invalid pairing file");
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, ciphertext, 0, NONCE_BYTES));
        byte[] plaintext = cipher.doFinal(ciphertext, NONCE_BYTES, ciphertext.length - NONCE_BYTES);
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(plaintext))) {
            int port = input.readInt();
            int keyLength = input.readInt();
            if (!PhoneLink.validPort(port) || keyLength <= 0 || keyLength >= input.available()) {
                throw new IOException("Invalid pairing identity");
            }
            byte[] encodedKey = new byte[keyLength];
            try {
                input.readFully(encodedKey);
                PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(encodedKey));
                X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(input);
                certificate.checkValidity();
                if (input.available() != 0) throw new IOException("Trailing pairing data");
                return new Identity(key, certificate, port);
            } finally {
                Arrays.fill(encodedKey, (byte) 0);
            }
        } finally {
            Arrays.fill(plaintext, (byte) 0);
        }
    }

    void delete() throws Exception {
        file.delete();
        store().deleteEntry(ALIAS);
        if (exists()) throw new IOException("Pairing file could not be deleted");
    }

    private static KeyStore store() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        return store;
    }

    private static SecretKey key(boolean create) throws Exception {
        SecretKey key = (SecretKey) store().getKey(ALIAS, null);
        if (key != null) return key;
        if (!create) throw new IOException("Pairing key unavailable");
        KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build());
        return generator.generateKey();
    }
}
