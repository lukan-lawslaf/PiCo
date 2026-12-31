package dev.pico.assistant.check;

import android.content.Context;
import android.media.*;
import android.os.Bundle;
import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Isolated instrumentation process. No network, capture, audio playback or saved keys. */
final class RecoveryCheck {
    private static int requests;
    private static boolean recover;
    private static String first;
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    private static class Fake extends HttpsURLConnection {
        final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        Fake(URL url){super(url);}
        public boolean usingProxy(){return false;}
        public void connect(){}
        public void disconnect(){}
        public String getCipherSuite(){return "synthetic";}
        public java.security.cert.Certificate[] getLocalCertificates(){return null;}
        public java.security.cert.Certificate[] getServerCertificates(){return null;}
        public OutputStream getOutputStream(){return bytes;}
        public String getHeaderField(String name){return "Retry-After".equals(name)?"0":null;}
        public int getResponseCode() throws IOException {
            String body=bytes.toString("UTF-8");
            if(++requests==1)first=body;
            else check(first.equals(body),"payload changed");
            return requests==1 || !recover?503:200;
        }
        public InputStream getInputStream() throws IOException {
            return new ByteArrayInputStream("{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"Fixture response\"}}]}".getBytes("UTF-8"));
        }
    }
    static void run(Context context,Bundle out)throws Exception{
        try(InputStream marker=context.getAssets().open("operator-fixture")){}
        ClassLoader loader=context.getClassLoader();
        String prefix="dev.pico.assistant.";
        Class<?> media=loader.loadClass(prefix+"LiveMedia");
        Object engine=AgentCheck.make(media,new Class[]{Context.class,loader.loadClass(prefix+"LiveMedia$Listener")},context,null);
        AudioTrack track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(12000).build();
        Field player=media.getDeclaredField("player");player.setAccessible(true);player.set(engine,track);
        try{
            Method route=RouteCheck.method(media,"route",boolean.class);
            check((Boolean)RouteCheck.field(route.invoke(engine,true),"ok"),"speaker rejected");
            check(track.getPreferredDevice()!=null && track.getPreferredDevice().getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,"speaker");
            route.invoke(engine,false);
            check(track.getPreferredDevice()==null,"auto");
            out.putBoolean("speaker_preference",true);
        }finally{RouteCheck.method(media,"close").invoke(engine);}
        // The URL factory belongs only to this throwaway test process.
        URL.setURLStreamHandlerFactory(protocol->new URLStreamHandler(){
            @Override protected URLConnection openConnection(URL url)throws IOException{
                if(!"https".equals(protocol) || !"example.invalid".equals(url.getHost()))throw new IOException("Unexpected host");
                return new Fake(url);
            }
        });
        Class<?> cloud=loader.loadClass(prefix+"CloudClient");
        Method infer=RouteCheck.method(cloud,"infer",String.class,String.class,boolean.class,JSONArray.class,String.class);
        for(int mode=0;mode<4;mode++){
            Object client=AgentCheck.make(cloud,new Class[]{Context.class,String.class,String.class,boolean.class,boolean.class},
                    context,"https://example.invalid/v1","fixture",true,false);
            requests=0;recover=mode==0;
            if(mode==2){
                java.util.function.BiConsumer<Boolean,String> cancel=(done,message)->{
                    if(message.contains("retrying"))try{RouteCheck.method(cloud,"cancel").invoke(client);}
                    catch(Exception e){throw new AssertionError(e);}
                };
                RouteCheck.method(cloud,"events",java.util.function.BiConsumer.class).invoke(client,cancel);
            }
            JSONArray images=mode==3?null:new JSONArray().put("data:image/png;base64,AAAA");
            Object response=infer.invoke(client,"fixture","dummy",false,images,images==null?"text":"image");
            check((Boolean)RouteCheck.field(response,"chat")==recover,"unexpected outcome "+mode);
            check(requests==(mode<2?2:1),"unexpected attempts "+mode+" count "+requests);
            if(mode<3)check(!new JSONObject(first).has("tools"),"image request allowed tools");
        }
        out.putBoolean("retry_once_abort_and_text_isolation",true);
    }
}
