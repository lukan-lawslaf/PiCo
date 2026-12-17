package dev.pico.assistant.check;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import static dev.pico.assistant.check.RouteCheck.method;

/** Synthetic boundary tests, then an isolated read-only time/date UI dispatch. */
final class PlanCheck {
    static void run(Instrumentation test, Bundle result) throws Exception {
        Context c=test.getTargetContext();
        String pkg="dev.pico.assistant.";
        ClassLoader loader=c.getClassLoader();
        Class<?> n=loader.loadClass(pkg+"Needle");
        Object engine=n.getConstructor(Context.class).newInstance(c);
        method(n,"schema",android.content.res.AssetManager.class,String.class).invoke(null,c.getAssets(),"");
        Class<?> p=loader.loadClass(pkg+"Needle$Prediction");
        Constructor<?> make=p.getDeclaredConstructor(JSONObject.class);
        make.setAccessible(true);
        Method plan=method(n,"plan",p,String.class,String.class,double.class);
        String query="Tell me the time and date";
        JSONObject raw=new JSONObject("{\"success\":true,\"type\":\"call\",\"validation\":{\"negation\":false,\"ungrounded\":[]},\"function_calls\":[{\"name\":\"get_time\",\"arguments\":{}},{\"name\":\"get_date\",\"arguments\":{}}]}");
        Object steps=null;
        for(double score:new double[]{0.6999,0.70,0.7499,0.75,1.0,1.001}) {
            Object pred=make.newInstance(raw.put("confidence",score));
            for(double threshold:new double[]{0.70,0.75}) {
                Object accepted=plan.invoke(engine,pred,query,"",threshold);
                if((accepted!=null)!=(score>=threshold && score<=1)) throw new AssertionError("score "+score);
                if(accepted!=null) steps=accepted;
            }
        }
        JSONObject second=raw.put("confidence",1).getJSONArray("function_calls").getJSONObject(1);
        for(String name:new String[]{"missing","set_volume","get_date","open_app","toggle_setting"}) {
            JSONObject args=new JSONObject();
            if(name.equals("get_date")) args.put("extra",7);
            if(name.equals("open_app")) args.put("app","Chrome");
            if(name.equals("toggle_setting")) args.put("setting","bad").put("state","on");
            second.put("arguments",args).put("name",name);
            if(plan.invoke(engine,make.newInstance(raw),query+" bad on","",0.75)!=null)
                throw new AssertionError("Partial acceptance: "+name);
        }
        second.put("name","get_date").put("arguments",new JSONObject());
        raw.put("suppressed_calls",new JSONArray().put(second));
        if(plan.invoke(engine,make.newInstance(raw),query,"",0.75)!=null) throw new AssertionError("Suppression");
        result.putString("validation","cutoffs, bad second actions, suppression passed");
        final Object[] actions=(Object[])steps;
        if(actions.length!=2 || !"get_time".equals(RouteCheck.field(actions[0],"name"))
                || !"get_date".equals(RouteCheck.field(actions[1],"name"))) throw new AssertionError("Unsafe steps");
        // Real production routing. Display the proposed batch, cancel before dispatch.
        Class<?> router=loader.loadClass(pkg+"Router"), lfm=loader.loadClass(pkg+"Lfm");
        Constructor<?> create=router.getDeclaredConstructor(n,lfm);
        create.setAccessible(true);
        Object brain=lfm.getConstructor(Context.class,boolean.class).newInstance(c,false);
        String example="Set brightness to 35 percent, volume to 15 percent and start a 60 second timer";
        Object choice=method(router,"route",String.class,Runnable.class).invoke(create.newInstance(engine,brain),
                example,(Runnable)()->{throw new AssertionError("Unexpected LFM fallback");});
        Object[] predicted=(Object[])RouteCheck.field(choice,"steps");
        if(predicted.length!=0 || !RouteCheck.field(choice,"trace").toString().contains("too many actions"))
            throw new AssertionError("Accepted three actions");
        result.putString("blocked",RouteCheck.field(choice,"trace").toString());
        result.putLong("one_order_pss_kib",android.os.Debug.getPss());
        String examplePair="Set brightness to 50 percent, then set volume to 42 percent";
        long started=android.os.SystemClock.elapsedRealtime();
        Object pair=method(router,"route",String.class,Runnable.class).invoke(create.newInstance(engine,brain),
                examplePair,(Runnable)()->{throw new AssertionError("Unexpected LFM fallback");});
        result.putLong("pair_ms",android.os.SystemClock.elapsedRealtime()-started);
        if(((Object[])RouteCheck.field(pair,"steps")).length!=2 || !(Boolean)RouteCheck.field(pair,"confirm"))
            throw new AssertionError("Missing pair");
        result.putString("trace",RouteCheck.field(pair,"trace").toString());
        result.putLong("both_orders_pss_kib",android.os.Debug.getPss());
        for(String text:new String[]{examplePair,"Timer status","Stop the timer","Check battery level","Set a timer for 10 seconds"}) {
            long t=android.os.SystemClock.elapsedRealtime();
            Object warm=method(router,"route",String.class,Runnable.class).invoke(create.newInstance(engine,brain),
                    text,(Runnable)()->{});
            result.putString("warm_"+text,(android.os.SystemClock.elapsedRealtime()-t)+" ms "+RouteCheck.field(warm,"trace"));
        }
        result.putLong("warm_pss_kib",android.os.Debug.getPss());
        Activity a=test.startActivitySync(new Intent().setClassName(c,pkg+"MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        AtomicReference<Throwable> failure=new AtomicReference<>();
        test.runOnMainSync(()->{
            try {
                Class<?> type=a.getClass();
                method(type,"finishRouting",String.class,pair.getClass()).invoke(a,examplePair,pair);
                android.app.AlertDialog review=(android.app.AlertDialog)RouteCheck.field(a,"planReview");
                if(review==null || !review.isShowing()) throw new AssertionError("Review missing");
                review.cancel();
                result.putString("review","Real two-action preview appeared and was canceled");
            } catch(Throwable t) { failure.set(t); }
        });
        test.waitForIdleSync();
        test.runOnMainSync(()->{
            try {
                Class<?> type=a.getClass();
                if(RouteCheck.field(a,"pendingSteps")!=null) throw new AssertionError("Cancel did not clear steps");
                for(String key:new String[]{"sound","batchRequest","pendingSteps"}) {
                    Field f=type.getDeclaredField(key);
                    f.setAccessible(true);
                    f.set(a,key.equals("sound")?Boolean.FALSE:key.equals("batchRequest")?query:actions);
                }
                List<?> history=(List<?>)RouteCheck.field(a,"history");
                int before=history.size();
                method(type,"runSteps").invoke(a);
                if(history.size()!=before+1 || !history.get(history.size()-1).toString().contains("\n")
                        || RouteCheck.field(a,"pendingSteps")!=null) throw new AssertionError("Read-only dispatch failed");
                result.putString("ui","Two read-only results in one reply, queue empty");
            } catch(Throwable t) { failure.set(t); }
            finally { a.finish(); }
        });
        if(failure.get()!=null) throw new AssertionError(failure.get());
    }
}
