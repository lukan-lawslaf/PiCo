package dev.pico.assistant.check;

import android.content.Context;
import android.os.Bundle;
import java.lang.reflect.*;
import java.util.concurrent.*;
import org.json.*;

/** Explicit opt-in Google check. No media capture, activity, tool executor or chat storage. */
final class LiveTextCheck {
    final Context c;
    final Bundle report;
    final ClassLoader loader;
    final BlockingQueue<Object> replies=new LinkedBlockingQueue<>();
    LiveTextCheck(Context c,Bundle report){this.c=c;this.report=report;loader=c.getClassLoader();}
    Class<?> type(String name)throws Exception{return loader.loadClass("dev.pico.assistant."+name);}
    Object config(String name)throws Exception{
        Constructor<?> ctor=type(name).getDeclaredConstructor(Context.class);
        ctor.setAccessible(true);
        return ctor.newInstance(c);
    }
    Object get(Object target,String name)throws Exception{
        return RouteCheck.method(target.getClass(),name).invoke(target);
    }
    void run()throws Exception{run(false);}
    void run(boolean operator)throws Exception{
        Object settings=config("GeminiSettings"),book=config("CloudTools");
        String prompt=(String)RouteCheck.method(type("GeminiService"),"instructions",book.getClass(),boolean.class,String.class)
                .invoke(null,book,true,"en");
        Class<?> wire=type("GeminiWire"),listener=type("GeminiWire$Listener");
        Object receive=Proxy.newProxyInstance(loader,new Class<?>[]{listener},(p,m,args)->{
            switch(m.getName()){
                case "calls":replies.offer(args[0]);break;
                case "turnComplete":case "ready":case "closed":replies.offer(m.getName());break;
            }
            return null;
        });
        Constructor<?> ctor=wire.getDeclaredConstructor(String.class,String.class,String.class,String.class,JSONArray.class,listener);
        ctor.setAccessible(true);
        Object session=ctor.newInstance(get(settings,"key"),get(settings,"model"),get(settings,"liveEffort"),prompt,get(book,"liveFunctions"),receive);
        try{
            get(session,"start");
            if(!"ready".equals(replies.poll(35,TimeUnit.SECONDS)))throw new AssertionError("Live setup did not complete");
            report.putBoolean("live_ready",true);
            String[] questions={"While screen sharing, could you open YT Music?","Could you open WhatsApp?"};
            if(operator)questions=new String[]{"Use the phone speaker for your voice.","Open Spotify.","Show my alarms in Clock.","Set an alarm for noon."};
            Constructor<?> ledgerCtor=type("LiveCalls").getDeclaredConstructor();ledgerCtor.setAccessible(true);
            Object ledger=ledgerCtor.newInstance();
            for(int i=0;i<questions.length;i++){
                RouteCheck.method(wire,"text",String.class).invoke(session,questions[i]);
                Object response=replies.poll(30,TimeUnit.SECONDS);
                if(!(response instanceof JSONArray))throw new AssertionError("No launch request on turn "+(i+1));
                JSONArray calls=(JSONArray)response;
                JSONObject call=calls.getJSONObject(0);
                String name=call.getString("name");
                String app=call.getJSONObject("args").optString("app");
                boolean correct=i==0?("YouTube Music".equalsIgnoreCase(app)||"YT Music".equalsIgnoreCase(app)):"WhatsApp".equalsIgnoreCase(app);
                JSONObject args=call.getJSONObject("args");
                if(operator){
                    String expected=new String[]{"set_live_output","open_app","open_settings","set_alarm"}[i];
                    correct=name.equals(expected);
                    if(i==0)correct&="speaker".equals(args.optString("output"));
                    if(i==1)correct&="Spotify".equalsIgnoreCase(app);
                    if(i==2)correct&="alarms".equals(args.optString("section"));
                    if(i==3)correct&=java.time.LocalTime.NOON.equals(RouteCheck.method(type("CancelRequest"),"alarmTime",String.class)
                            .invoke(null,args.optString("time")));
                }else correct&="open_app".equals(name);
                Object batch=RouteCheck.method(ledger.getClass(),"accept",book.getClass(),JSONArray.class,boolean.class,boolean.class)
                        .invoke(ledger,book,calls,true,false);
                report.putString("live_turn_"+(i+1),name+" "+args);
                if(!correct || calls.length()!=1 || RouteCheck.field(batch,"error")!=null)
                    throw new AssertionError("Unexpected tool or arguments on turn "+(i+1));
                if(i+1<questions.length){
                    JSONObject result=new JSONObject().put("id",call.getString("id")).put("name",name)
                        .put("response",new JSONObject().put("status","handed_to_android").put("result","Simulated request accepted. Completion unverified."));
                    RouteCheck.method(wire,"results",JSONArray.class).invoke(session,new JSONArray().put(result));
                    if(!"turnComplete".equals(replies.poll(35,TimeUnit.SECONDS)))throw new AssertionError("No turn completion");
                    get(ledger,"outputEnded");get(ledger,"inputStarted");
                }
            }
        }finally{get(session,"close");}
    }
}
