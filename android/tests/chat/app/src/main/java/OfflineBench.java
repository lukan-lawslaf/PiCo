package dev.pico.assistant.check;

import android.content.Context;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.util.Arrays;

/** Synthetic, isolated requests. Never opens the assistant or dispatches tools. */
final class OfflineBench {
    static void run(Context c, Bundle out) throws Exception {
        ClassLoader loader=c.getClassLoader();
        out.putLong("start_kib",Debug.getPss());
        Class<?> needle=loader.loadClass("dev.pico.assistant.Needle");
        Object n=needle.getConstructor(Context.class).newInstance(c);
        Method predict=RouteCheck.method(needle,"predict",String.class,boolean.class);
        long[] time=new long[12];
        String[] prompts={"Set a timer for 10 seconds","What is the battery level?","What time is it?"};
        for(int i=-1;i<time.length;i++) {
            String text=prompts[(i+1)%prompts.length];
            long start=SystemClock.elapsedRealtimeNanos();
            Object p,q;
            if(i>=0) {
                Object pair=RouteCheck.method(needle,"predictPair",String.class).invoke(n,text);
                p=RouteCheck.field(pair,"normal");q=RouteCheck.field(pair,"reversed");
            } else {
                p=predict.invoke(n,text,false);q=predict.invoke(n,text,true);
            }
            long us=(SystemClock.elapsedRealtimeNanos()-start)/1000L;
            if(p==null || q==null || RouteCheck.field(p,"calls")==null || RouteCheck.field(q,"calls")==null)
                throw new AssertionError("Missing model response");
            if(i<0) out.putLong("needle_cold_pair_us",us); else time[i]=us;
        }
        Arrays.sort(time);
        out.putLong("needle_warm_pair_median_us",(time[5]+time[6])/2);
        out.putLong("needle_kib",Debug.getPss());
        Class<?> lfm=loader.loadClass("dev.pico.assistant.Lfm");
        Method reply=lfm.getMethod("reply",String.class);
        long[] samples=new long[5];
        for(int i=-1;i<samples.length;i++) {
            Object brain=lfm.getConstructor(Context.class,boolean.class).newInstance(c,false);
            long start=SystemClock.elapsedRealtimeNanos();
            String answer=(String)reply.invoke(brain,"What is the capital of France? Reply with just the city name.");
            long us=(SystemClock.elapsedRealtimeNanos()-start)/1000L;
            if(answer==null || answer.trim().isEmpty()) throw new AssertionError("Empty offline answer");
            if(i<0) {
                out.putLong("chat_cold_us",us);
                out.putString("sample",answer.substring(0,Math.min(80,answer.length())));
            } else samples[i]=us;
        }
        Arrays.sort(samples);
        out.putLong("chat_warm_median_us",samples[2]);
        out.putLong("both_kib",Debug.getPss());
        RouteCheck.method(lfm,"release").invoke(null);
        out.putLong("released_kib",Debug.getPss());
    }
}
