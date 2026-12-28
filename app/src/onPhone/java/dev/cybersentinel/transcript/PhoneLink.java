package dev.cybersentinel.transcript;

import android.content.Context;
import android.os.Build;
import io.github.muntashirakon.adb.*;
import java.io.*;
import java.math.BigInteger;
import java.security.*;
import java.security.cert.Certificate;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.x509.X509V3CertificateGenerator;

/** One in-memory identity. No externally supplied host, command, arguments or input stream. */
final class PhoneLink extends AbsAdbConnectionManager {
    private static final String LOCAL = "127.0.0.1";
    private static volatile PhoneLink instance;
    private final KeyPair key;
    private final Certificate certificate;
    private volatile boolean paired;
    private static volatile int lastPort;

    static int reconnectPort(){ return paired() ? lastPort : 0; }
    private PhoneLink() throws Exception {
        setHostAddress(LOCAL);
        setApi(Build.VERSION.SDK_INT);
        setTimeout(9, TimeUnit.SECONDS);
        setThrowOnUnauthorised(true);
        KeyPairGenerator keys = KeyPairGenerator.getInstance("RSA");
        keys.initialize(2048);
        key=keys.generateKeyPair();
        X509V3CertificateGenerator gen=new X509V3CertificateGenerator();
        X500Principal name = new X500Principal("CN=CyberSentinel Local Test");
        gen.setSubjectDN(name); gen.setIssuerDN(name);
        gen.setSerialNumber(new BigInteger(96,new SecureRandom()).add(BigInteger.ONE));
        gen.setNotBefore(new Date(System.currentTimeMillis()-60000));
        gen.setNotAfter(new Date(System.currentTimeMillis()+86400000));
        gen.setSignatureAlgorithm("SHA256WithRSA");
        gen.setPublicKey(key.getPublic());
        certificate=gen.generate(key.getPrivate());
    }
    @Override protected String getDeviceName(){return "CyberSentinel-local-test";}
    @Override protected PrivateKey getPrivateKey(){return key.getPrivate();}
    @Override protected Certificate getCertificate(){return certificate;}

    private static synchronized PhoneLink local() throws Exception {
        if(instance==null) instance=new PhoneLink();
        return instance;
    }
    static boolean paired(){return instance!=null && instance.paired;}
    static boolean ready(){return paired() && instance.isConnected();}
    static void pairHere(int port, String pin) throws Exception {
        if (!validPort(port) || !pin.matches("[0-9]{6}")) throw new IllegalArgumentException();
        PhoneLink connection=local();
        lastPort=0;
        connection.paired=connection.pair(LOCAL,port,pin);
        if(!connection.paired) throw new IOException();
    }
    static boolean validPort(int port){return port>=1024 && port<=65535;}
    static void connectHere(Context context,int port) throws Exception {
        if(!paired() || !validPort(port)) throw new IllegalStateException();
        if(!instance.isConnected() && !instance.connect(LOCAL,port)) throw new IOException();
        if(!launch(context, null)) throw new IOException("check");
        lastPort=port;
    }
    static void disconnectHere() {
        lastPort=0;
        PhoneLink current=instance;
        if(current!=null) try{current.disconnect();}catch(Exception ignored){}
    }
    // Android supplies the installed base APK path. The helper has a fixed mode and no stdin.
    static boolean launch(Context context, java.util.UUID consent) throws Exception {
        if(!ready())throw new IOException();
        boolean test=consent!=null;
        String path=context.getApplicationInfo().sourceDir;
        if(!path.matches("/data/app/[A-Za-z0-9./_=~+-]+/base[.]apk") || path.contains(".."))
            throw new SecurityException();
        // Only the idle check has a fixed duration. Each call frame requires a live UI grant.
        String command="shell:CLASSPATH="+path+(test?"":" /system/bin/timeout 10")+
            " /system/bin/app_process / dev.cybersentinel.transcript.SessionInput "+(test?consent.toString():"check");
        try(AdbStream stream=instance.openStream(command); InputStream in=stream.openInputStream()){
            // Only one fixed success marker. Never display or log shell output.
            BufferedReader lines=new BufferedReader(new InputStreamReader(in));
            for(String line; (line=lines.readLine())!=null;) if(line.equals("CS_TEST_OK"))return true;
            return false;
        }
    }
}
