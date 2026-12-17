package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.speech.SpeechRecognizer;
import org.json.*;
import java.lang.reflect.*;
import static dev.pico.assistant.check.RouteCheck.*;

final class CloudCheck {
    private static final String BASE="https://openrouter.ai/api/v1";
    private static final String MODEL="nvidia/nemotron-3.5-super-vl:free";

    private static Object construct(Context c,String name,Class<?>[] types,Object...args) throws Exception {
        Constructor<?> ctor=c.getClassLoader().loadClass("dev.pico.assistant."+name).getDeclaredConstructor(types);
        ctor.setAccessible(true);
        return ctor.newInstance(args);
    }
    private static Object client(Context c,boolean tools) throws Exception {
        return construct(c,"CloudClient",new Class<?>[]{Context.class,String.class,String.class,boolean.class,boolean.class},
                c,BASE,MODEL,tools,true);
    }
    private static Object settings(Context c) throws Exception {
        return construct(c,"CloudSettings",new Class<?>[]{Context.class},c);
    }
    private static JSONObject call(String name,String arguments) throws Exception {
        return new JSONObject().put("type","function").put("function",
                new JSONObject().put("name",name).put("arguments",arguments));
    }
    private static void check(boolean condition,String why) {
        if(!condition) throw new AssertionError(why);
    }

    static void run(Instrumentation test,Bundle out) throws Exception {
        Context c=test.getTargetContext();
        Object active=client(c,true);
        Method validate=method(active.getClass(),"validate",JSONArray.class,String.class);
        JSONObject timer=call("set_timer","{\"seconds\":10}");
        JSONArray single=new JSONArray().put(timer);
        String query="Set a timer for 10 seconds";
        check(validate.invoke(active,single,query)!=null,"valid timer");
        check(validate.invoke(client(c,false),single,query)==null,"chat only");
        check(validate.invoke(active,single,"Do not set a timer")==null,"negation");
        check(validate.invoke(active,new JSONArray().put(timer).put(timer).put(timer),query)==null,"max actions");
        check(validate.invoke(active,new JSONArray().put(timer).put(call("nonsense","{}")),query)==null,"partial batch");
        check(validate.invoke(active,new JSONArray().put(call("set_volume","{\"percent\":105}")),query)==null,"range");
        check(validate.invoke(active,new JSONArray().put(call("set_timer","{\"seconds\":\"10\"}")),query)==null,"types");
        check(validate.invoke(active,new JSONArray().put(call("get_time","{\"extra\":1}")),query)==null,"extra field");
        JSONObject pdf=call("create_pdf","{\"title\":\"Test\",\"text\":\"Lesson\"}");
        check(validate.invoke(active,new JSONArray().put(pdf),"Write a PDF")!=null,"pdf");
        check(validate.invoke(active,new JSONArray().put(pdf).put(timer),query)==null,"pdf pair");
        Object prefs=settings(c);
        for(String invalid:new String[]{"http://example.com","https://key@example.com","https://example.com?key=x","https://example.com/#x"}) {
            try { method(prefs.getClass(),"validBase",String.class).invoke(null,invalid);throw new AssertionError("unsafe URL"); }
            catch(InvocationTargetException expected) {check(expected.getCause() instanceof IllegalArgumentException,"URL error");}
        }
        if((Boolean)field(prefs,"saved")) {
            String token=(String)method(prefs.getClass(),"key").invoke(prefs);
            check(token!=null && !token.isEmpty(),"decrypt");
            try {
                method(prefs.getClass(),"save",String.class,String.class,String.class,boolean.class,boolean.class,boolean.class)
                        .invoke(prefs,"https://example.invalid/v1",MODEL,"",true,true,false);
                throw new AssertionError("key reused on different host");
            } catch(InvocationTargetException expected) {check(expected.getCause() instanceof IllegalArgumentException,"provider binding");}
            out.putString("keystore","decrypt and endpoint binding pass");
        }
        if(android.os.Build.VERSION.SDK_INT>=31)
            out.putBoolean("onDeviceRecognizer",SpeechRecognizer.isOnDeviceRecognitionAvailable(c));
        if(android.os.Build.VERSION.SDK_INT>=33 && out.getBoolean("onDeviceRecognizer")) {
            java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
            java.util.concurrent.atomic.AtomicReference<SpeechRecognizer> ref=new java.util.concurrent.atomic.AtomicReference<>();
            test.runOnMainSync(()->{
                SpeechRecognizer s=SpeechRecognizer.createOnDeviceSpeechRecognizer(c);
                ref.set(s);
                s.checkRecognitionSupport(new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"en-IN")
                        .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,"free_form")
                        .putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE,true),c.getMainExecutor(),
                        new android.speech.RecognitionSupportCallback() {
                    public void onSupportResult(android.speech.RecognitionSupport result) {
                        int count=0;
                        for(String language:result.getInstalledOnDeviceLanguages())
                            if(language.toLowerCase(java.util.Locale.ROOT).startsWith("en")) count++;
                        out.putInt("reportedEnglishPacks",count);
                        done.countDown();
                    }
                    public void onError(int code) { out.putInt("packCheckUnavailable",code);done.countDown(); }
                });
            });
            done.await(4,java.util.concurrent.TimeUnit.SECONDS);
            test.runOnMainSync(()->ref.get().destroy());
        }
        java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(1);
        android.speech.tts.TextToSpeech tts=new android.speech.tts.TextToSpeech(c,status->ready.countDown());
        try {
            if(ready.await(5,java.util.concurrent.TimeUnit.SECONDS) && tts.getVoices()!=null) {
                int count=0;
                for(android.speech.tts.Voice v:tts.getVoices()) {
                    if(!v.isNetworkConnectionRequired() && "en".equals(v.getLocale().getLanguage())
                            && !v.getFeatures().contains(android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) count++;
                }
                out.putInt("offlineEnglishVoices",count);
            }
        } finally { tts.shutdown(); }
        out.putBoolean("onlineEnabled",(Boolean)field(prefs,"enabled"));
        out.putString("cloud","validation and endpoint checks passed");
    }

    // Explicitly selected, synthetic network test. Never launches the PDF picker.
    static void pdf(Instrumentation test,Bundle out) throws Exception {
        Context c=test.getTargetContext();
        Object prefs=settings(c);
        check(BASE.equals(field(prefs,"base")) && MODEL.equals(field(prefs,"model")),"OpenRouter test settings required");
        String key=(String)method(prefs.getClass(),"key").invoke(prefs);
        String text="Create a PDF called Gravity with a 100 word lesson on gravity for a child.";
        Object client=client(c,true);
        Object result=method(client.getClass(),"route",String.class,String.class,boolean.class).invoke(client,text,key,false);
        Object step=field(result,"call");
        out.putString("route",field(result,"trace").toString());
        check(step!=null && "create_pdf".equals(field(step,"name")) && (Boolean)field(result,"confirm"),"Missing PDF proposal");
        int length=((JSONObject)field(step,"args")).getString("text").length();
        check(length>=100,"Empty lesson");
        out.putInt("lessonChars",length);
        android.app.Activity a=test.startActivitySync(new android.content.Intent().setClassName(c,"dev.pico.assistant.MainActivity")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        java.util.concurrent.FutureTask<Void> task=new java.util.concurrent.FutureTask<>(()->{
            try {
                for(String name:new String[]{"sound","needleEnabled","onlineTurn"}) {
                    Field f=a.getClass().getDeclaredField(name);
                    f.setAccessible(true);
                    f.setBoolean(a,!"sound".equals(name));
                }
                method(a.getClass(),"finishRouting",String.class,result.getClass()).invoke(a,text,result);
                android.app.AlertDialog d=(android.app.AlertDialog)field(a,"planReview");
                check(d!=null && d.isShowing(),"Review absent");
                d.cancel();
                check(field(a,"pdfBody")==null,"Unexpected export");
                out.putString("pdf_review","review opened and canceled");
            } finally { a.finish(); }
            return null;
        });
        test.runOnMainSync(task);
        task.get();
    }

    static String usbCheck(Context c,String key,boolean save) throws Exception {
        Object client=client(c,true);
        Method route=method(client.getClass(),"route",String.class,String.class,boolean.class);
        Object answer=route.invoke(client,"Explain gravity to a child in one sentence.",key,false);
        boolean chat=(Boolean)field(answer,"chat") && !((String)field(answer,"message")).trim().isEmpty();
        Object result=route.invoke(client,"Set a timer for 10 seconds.",key,false);
        Object step=field(result,"call");
        boolean timer=step!=null && "set_timer".equals(field(step,"name")) &&
                ((JSONObject)field(step,"args")).getInt("seconds")==10 && (Boolean)field(result,"confirm");
        boolean decider=((String)field(result,"trace")).contains("Decider allowed");
        String stored="no";
        if(save) {
            Object prefs=settings(c);
            if((Boolean)field(prefs,"saved") && !key.equals(method(prefs.getClass(),"key").invoke(prefs))) {
                stored="existing-key-preserved";
            } else {
                method(prefs.getClass(),"save",String.class,String.class,String.class,boolean.class,boolean.class,boolean.class)
                    .invoke(prefs,BASE,MODEL,key,false,true,true);
                Object fresh=settings(c);
                stored=key.equals(method(fresh.getClass(),"key").invoke(fresh)) && !(Boolean)field(fresh,"enabled")
                        ? "encrypted-online-off" : "failed";
            }
        }
        return "chat="+chat+" timer="+timer+" decider="+decider+" stored="+stored;
    }
}
