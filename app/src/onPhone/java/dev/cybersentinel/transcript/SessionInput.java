package dev.cybersentinel.transcript;

import android.content.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import dalvik.system.InMemoryDexClassLoader;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.zip.*;

/** One foreground test. Only the packaged input library is loaded. There is no file or network output. */
public final class SessionInput {
    private static final String AUTHORITY="content://dev.cybersentinel.transcript.messages";
    private static Context context() throws Exception {
        byte[] dex=null;
        try(ZipFile apk=new ZipFile(Objects.requireNonNull(System.getenv("CLASSPATH")));
            ZipInputStream in=new ZipInputStream(apk.getInputStream(apk.getEntry("assets/scrcpy-server")))){
            for(ZipEntry entry;(entry=in.getNextEntry())!=null;){
                if(entry.getName().equals("classes.dex")){
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    byte[] buf=new byte[65536];
                    for(int count;(count=in.read(buf))>0;)out.write(buf,0,count);
                    dex=out.toByteArray();break;
                }
            }
        }
        ClassLoader classes=new InMemoryDexClassLoader(ByteBuffer.wrap(Objects.requireNonNull(dex)),SessionInput.class.getClassLoader());
        classes.loadClass("com.genymobile.scrcpy.Workarounds").getMethod("apply").invoke(null);
        return (Context)classes.loadClass("com.genymobile.scrcpy.FakeContext").getMethod("get").invoke(null);
    }
    // Only filtered eligibility flags are read. No phone numbers or call logs leave Telecom.
    private static boolean eligible() throws Exception {
        String flags="dumpsys telecom | sed -n '1,/mCallAudioManager:/p' | grep -F '[Call id=' | grep -ioE 'state=[A-Z_]+|emergency|voip=true'";
        java.lang.Process p=new ProcessBuilder("/system/bin/sh","-c",flags).start();
        if(!p.waitFor(800,TimeUnit.MILLISECONDS)){p.destroy();return false;}
        try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){
            return "state=ACTIVE".equals(r.readLine()) && r.readLine()==null;
        }
    }
    private static boolean request(ContentProviderClient ui,String token,short[] frame)throws Exception{
        Bundle input=new Bundle();
        if(frame!=null)input.putShortArray("block",frame);
        Bundle result=ui.call(frame==null?"gate":"frame",token,input);
        return result!=null && result.getBoolean("accepted");
    }
    private static boolean run(String token)throws Exception {
        if(android.os.Process.myUid()!=2000)return false;
        Looper.prepareMainLooper();
        Context context=context();
        if(context.checkSelfPermission("android.permission.CAPTURE_AUDIO_OUTPUT")!=0)return false;
        boolean check=token.equals("check");
        if(!check)UUID.fromString(token);
        try(ContentProviderClient ui=context.getContentResolver().acquireContentProviderClient(Uri.parse(AUTHORITY))){
            if(ui==null)return false;
            if(!check && (!eligible() || !request(ui,token,null)))return false;
            AudioFormat format=new AudioFormat.Builder().setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
            AudioRecord rec=new AudioRecord.Builder().setContext(context).setAudioSource(MediaRecorder.AudioSource.VOICE_DOWNLINK)
                .setAudioFormat(format).setBufferSizeInBytes(48000).build();
            short[] raw=new short[9600],mono=new short[1600];
            try {
                if(rec.getState()!=AudioRecord.STATE_INITIALIZED || rec.getAudioSource()!=MediaRecorder.AudioSource.VOICE_DOWNLINK)return false;
                if(check)return true;  // No recording during connection check.
                if(!request(ui,token,null))return false;
                rec.startRecording();
                int used=0;
                long start=SystemClock.elapsedRealtime(), last=start, next=start+900;
                while(SystemClock.elapsedRealtime()-start<44500){
                    long now=SystemClock.elapsedRealtime();
                    if(now-last>450)return false;
                    if(now>=next){if(!eligible() || !request(ui,token,null))return false;next=now+1000;}
                    int got=rec.read(raw,used,raw.length-used,AudioRecord.READ_NON_BLOCKING);
                    if(got<0)return false;
                    if(got==0){Thread.sleep(5);continue;}
                    used+=got;
                    if(used<raw.length)continue;
                    used=0;
                    AudioRecordingConfiguration config=rec.getActiveRecordingConfiguration();
                    if(config!=null && config.isClientSilenced())return false;
                    for(int i=0;i<mono.length;i++){
                        int value=0;
                        for(int k=0;k<6;k++)value+=raw[6*i+k];
                        mono[i]=(short)(value/6);
                    }
                    Arrays.fill(raw,(short)0);
                    if(!request(ui,token,mono))return false;
                    Arrays.fill(mono,(short)0);
                    last=SystemClock.elapsedRealtime();
                }
                return true;
            } finally {rec.release();Arrays.fill(raw,(short)0);Arrays.fill(mono,(short)0);}
        }
    }
    public static void main(String[] args){
        boolean ok=false;
        try{ok=args.length==1 && run(args[0]);}catch(Throwable ignored){}
        if(ok)System.out.println("CS_TEST_OK");
        System.exit(ok?0:1);
    }
}
