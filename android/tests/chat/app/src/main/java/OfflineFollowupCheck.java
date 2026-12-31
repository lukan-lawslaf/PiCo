package dev.pico.assistant.check;

import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import org.json.JSONArray;
import org.json.JSONObject;

/** Synthetic offline routing only; no executor, saved memory or activity. */
final class OfflineFollowupCheck {
    static void run(Context context, Bundle out) throws Exception {
        ClassLoader loader=context.getClassLoader();
        Class<?> needle=loader.loadClass("dev.pico.assistant.Needle");
        Class<?> lfm=loader.loadClass("dev.pico.assistant.Lfm");
        Class<?> router=loader.loadClass("dev.pico.assistant.Router");
        Constructor<?> constructor=router.getDeclaredConstructor(needle,lfm);
        constructor.setAccessible(true);
        Method route=RouteCheck.method(router,"route",String.class,Runnable.class);
        Object model=needle.getConstructor(Context.class).newInstance(context);
        String[] prompts={"Hello could you tell me about how ai works", "Give me more details",
                "Everything you know", "Tell me all about ai you know", "What time is it?"};
        Object brain=null, routing=null;
        try {
            for (int i=0;i<prompts.length;i++) {
                // The first four turns share synthetic in-memory conversation only.
                if (i==0 || i==4) {
                    brain=lfm.getConstructor(Context.class,boolean.class).newInstance(context,false);
                    routing=constructor.newInstance(model,brain);
                }
                long start=SystemClock.elapsedRealtime();
                Object result=route.invoke(routing,prompts[i],(Runnable)()->{});
                long elapsed=SystemClock.elapsedRealtime()-start;
                JSONArray steps=new JSONArray();
                for (Object call : (Object[])RouteCheck.field(result,"steps")) {
                    steps.put(new JSONObject().put("name",RouteCheck.field(call,"name"))
                            .put("arguments",RouteCheck.field(call,"args")));
                }
                JSONObject row=new JSONObject().put("prompt",prompts[i]).put("elapsed_ms",elapsed)
                        .put("trace",RouteCheck.field(result,"trace"))
                        .put("chat",RouteCheck.field(result,"chat"))
                        .put("confirm",RouteCheck.field(result,"confirm"))
                        .put("message",JSONObject.wrap(RouteCheck.field(result,"message")))
                        .put("steps",steps);
                out.putString("followup_"+i,row.toString());
            }
        } finally {
            RouteCheck.method(lfm,"release").invoke(null);
        }
    }
}
