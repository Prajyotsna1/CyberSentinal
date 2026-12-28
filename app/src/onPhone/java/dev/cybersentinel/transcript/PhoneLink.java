package dev.cybersentinel.transcript;

import android.content.Context;
import android.os.Build;
import io.github.muntashirakon.adb.*;
import java.io.*;
import java.math.BigInteger;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.x509.X509V3CertificateGenerator;

/** Connects only to this phone and runs the fixed caller-audio helper. */
final class PhoneLink extends AbsAdbConnectionManager {
    private static final String LOCAL = "127.0.0.1";
    private static volatile PhoneLink instance;
    private final PrivateKey key;
    private final X509Certificate certificate;
    private volatile boolean paired;
    private static volatile int lastPort;

    private PhoneLink(PrivateKey key, X509Certificate certificate) {
        setHostAddress(LOCAL);
        setApi(Build.VERSION.SDK_INT);
        setTimeout(9, TimeUnit.SECONDS);
        setThrowOnUnauthorised(true);
        this.key = key;
        this.certificate = certificate;
    }
    private static PhoneLink newIdentity() throws Exception {
        KeyPairGenerator keys = KeyPairGenerator.getInstance("RSA");
        keys.initialize(2048);
        KeyPair key=keys.generateKeyPair();
        X509V3CertificateGenerator gen=new X509V3CertificateGenerator();
        X500Principal name = new X500Principal("CN=CyberSentinel Local Test");
        gen.setSubjectDN(name); gen.setIssuerDN(name);
        gen.setSerialNumber(new BigInteger(96,new SecureRandom()).add(BigInteger.ONE));
        gen.setNotBefore(new Date(System.currentTimeMillis()-60000));
        gen.setNotAfter(new Date(System.currentTimeMillis()+TimeUnit.DAYS.toMillis(30)));
        gen.setSignatureAlgorithm("SHA256WithRSA");
        gen.setPublicKey(key.getPublic());
        return new PhoneLink(key.getPrivate(), gen.generate(key.getPrivate()));
    }
    @Override protected String getDeviceName(){return "CyberSentinel-local-test";}
    @Override protected PrivateKey getPrivateKey(){return key;}
    @Override protected X509Certificate getCertificate(){return certificate;}

    static boolean paired(){
        PhoneLink current = instance;
        return current != null && current.paired;
    }
    static boolean ready(){
        PhoneLink current = instance;
        return current != null && current.paired && current.isConnected();
    }
    static boolean canReconnect(Context context) {
        return paired() || new RememberedPairing(context).exists();
    }
    static synchronized void pairHere(int port, String pin) throws Exception {
        if (!validPort(port) || !pin.matches("[0-9]{6}")) throw new IllegalArgumentException();
        PhoneLink connection=newIdentity();
        if (!connection.pair(LOCAL,port,pin)) throw new IOException("Pairing rejected");
        closeTransport();
        connection.paired=true;
        lastPort=0;
        instance=connection;
    }
    static boolean validPort(int port){return port>=1024 && port<=65535;}
    static synchronized int restorePort(Context context) throws Exception {
        if (paired()) return lastPort;
        RememberedPairing saved = new RememberedPairing(context);
        if (!saved.exists()) return 0;
        RememberedPairing.Identity identity = saved.read();
        PhoneLink connection = new PhoneLink(identity.key(), identity.certificate());
        connection.paired = true;
        lastPort = identity.port();
        instance = connection;
        return lastPort;
    }
    static synchronized void connectHere(Context context,int port) throws Exception {
        if (!paired() || !validPort(port)) throw new IllegalStateException();
        if (port != lastPort) closeTransport();
        try {
            if (!instance.isConnected() && !instance.connect(LOCAL,port)) throw new IOException();
            if (!launch(context,null)) throw new IOException("Caller audio unavailable");
            lastPort=port;
        } catch (Exception failure) {
            closeTransport();
            throw failure;
        }
    }
    static synchronized void rememberHere(Context context, boolean remember) throws Exception {
        RememberedPairing saved = new RememberedPairing(context);
        if (remember) {
            if (!ready() || !validPort(lastPort)) throw new IllegalStateException();
            saved.save(new RememberedPairing.Identity(instance.key, instance.certificate, lastPort));
        } else if (saved.exists()) {
            saved.delete();
        }
    }
    static synchronized void forgetHere(Context context) throws Exception {
        closeTransport();
        instance=null;
        lastPort=0;
        new RememberedPairing(context).delete();
    }
    private static void closeTransport() {
        PhoneLink current=instance;
        if(current!=null) try{current.disconnect();}catch(Exception ignored){}
    }
    // Android supplies the installed base APK path. The helper has a fixed mode and no stdin.
    static boolean launch(Context context, java.util.UUID consent) throws Exception {
        PhoneLink connection=instance;
        if(connection==null || !connection.paired || !connection.isConnected())throw new IOException();
        boolean test=consent!=null;
        String path=context.getApplicationInfo().sourceDir;
        if(!path.matches("/data/app/[A-Za-z0-9./_=~+-]+/base[.]apk") || path.contains(".."))
            throw new SecurityException();
        // Only the idle check has a fixed duration. Each call frame requires a live UI grant.
        String command="shell:CLASSPATH="+path+(test?"":" /system/bin/timeout 10")+
            " /system/bin/app_process / dev.cybersentinel.transcript.SessionInput "+(test?consent.toString():"check");
        try(AdbStream stream=connection.openStream(command); InputStream in=stream.openInputStream()){
            // Only one fixed success marker. Never display or log shell output.
            BufferedReader lines=new BufferedReader(new InputStreamReader(in));
            for(String line; (line=lines.readLine())!=null;) if(line.equals("CS_TEST_OK"))return true;
            return false;
        }
    }
}
