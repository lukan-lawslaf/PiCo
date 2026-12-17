package dev.pico.assistant.check;

import android.content.Context;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import org.json.JSONObject;
import org.json.JSONArray;
import android.util.Base64;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Dry-run model decisions, with personal memory lookup disabled. */
final class ModelCheck {
    static void context(Context context, Bundle out) throws Exception {
        ClassLoader loader=context.getClassLoader();
        Class<?> db=loader.loadClass("dev.pico.assistant.StorageDb");
        Object helper=RouteCheck.method(db,"get",Context.class).invoke(null,context);
        android.database.sqlite.SQLiteDatabase writable=((android.database.sqlite.SQLiteOpenHelper)helper).getWritableDatabase();
        String key=java.util.UUID.randomUUID().toString().replace("-","");
        Class<?> lfm=loader.loadClass("dev.pico.assistant.Lfm");
        Object brain=lfm.getConstructor(Context.class).newInstance(context);
        Method turn=RouteCheck.method(lfm,"rememberTurn",String.class,String.class);
        Method read=RouteCheck.method(lfm,"context",String.class);
        writable.beginTransaction();
        try {
            Method insert=RouteCheck.method(db,"addEntry",int.class,String.class);
            for (int i=0;i<4;i++) {
                insert.invoke(helper,2,key+" "+i);
                turn.invoke(brain,"question"+i,"answer"+i);
            }
            insert.invoke(helper,1,key+" private note");
            Object data=read.invoke(brain,key);
            JSONArray facts=new JSONObject((String)RouteCheck.field(data,"facts")).getJSONArray("related_saved_facts");
            if (facts.length()!=2 || !facts.getString(0).equals(key+" 3") || !facts.getString(1).equals(key+" 2"))
                throw new AssertionError("Saved fact selection");
            String[][] history=(String[][])RouteCheck.field(data,"history");
            if(history.length!=3 || !"question1".equals(history[0][0]) || !"answer3".equals(history[2][1]))
                throw new AssertionError("History truncation");
        } finally {
            writable.endTransaction();
        }
        if (((String)RouteCheck.field(read.invoke(brain,key),"facts")).contains(key))
            throw new AssertionError("Rollback failed");
        out.putString("context","2 matching facts, notes excluded, latest 3 turns, rollback verified");
    }

    static void compare(Context context, Bundle out, boolean rules) throws Exception {

        ClassLoader loader=context.getClassLoader();
        Class<?> needle=loader.loadClass("dev.pico.assistant.Needle");
        Class<?> lfm=loader.loadClass("dev.pico.assistant.Lfm");
        Class<?> routerType=loader.loadClass("dev.pico.assistant.Router");
        Constructor<?> ctor=routerType.getDeclaredConstructor(needle,lfm);
        ctor.setAccessible(true);
        Method route=RouteCheck.method(routerType,"route",String.class,Runnable.class);
        Object model=needle.getConstructor(Context.class).newInstance(context);
        byte[] schema=(byte[])RouteCheck.method(needle,"schema",android.content.res.AssetManager.class,String.class)
                .invoke(null,context.getAssets(),"");
        out.putInt("registry_size",new JSONArray(new String(schema,UTF_8)).length());
        String[] queries=rules ? new String[]{"Open WhatsApp app","I want you to open the WhatsApp app",
            "Call kunal","Dial kunal","Take a photo","What is WhatsApp?","How do I open WhatsApp?",
            "Don't call Kunal","Open Clash Royale","Set a timer for 10 seconds","Cancel my timer","Timer status"} : NeedleOnly.queries();
        try {
            for (int i=0;i<queries.length;i++) {
                Object brain=lfm.getConstructor(Context.class,boolean.class).newInstance(context,false);
                Object router=ctor.newInstance(model,brain);
                long start=SystemClock.elapsedRealtime();
                Object result=route.invoke(router,queries[i],(Runnable)()->{});
                Object call=RouteCheck.field(result,"call");
                JSONObject row=new JSONObject().put("query",queries[i]).put("ms",SystemClock.elapsedRealtime()-start)
                    .put("trace",RouteCheck.field(result,"trace")).put("confirm",RouteCheck.field(result,"confirm"))
                    .put("call",call==null ? JSONObject.NULL : new JSONObject()
                        .put("name",RouteCheck.field(call,"name")).put("arguments",RouteCheck.field(call,"args")));
                if (rules) {
                    out.putString("test"+(100+i),row.toString());
                    if ((i==5 || i==6 || i==7) && call!=null) throw new AssertionError("Unexpected call at "+i);
                    if (i<3 && (call==null || !(i==2?"dial_contact":"open_app").equals(RouteCheck.field(call,"name"))))
                        throw new AssertionError("Missing rule proposal "+i);
                } else out.putString("route"+(100+i),Base64.encodeToString(row.toString().getBytes(UTF_8),Base64.NO_WRAP));
            }
            Constructor<?> prediction=loader.loadClass("dev.pico.assistant.Needle$Prediction").getDeclaredConstructor(JSONObject.class);
            prediction.setAccessible(true);
            JSONObject flags=new JSONObject().put("negation",false).put("ungrounded",new JSONArray());
            JSONObject args=new JSONObject().put("seconds",10);
            JSONObject sample=new JSONObject().put("success",true).put("type","call").put("validation",flags)
                .put("function_calls",new JSONArray().put(new JSONObject().put("name","set_timer").put("arguments",args)));
            Method validate=RouteCheck.method(needle,"validate",prediction.getDeclaringClass());
            for(double score : new double[]{0.7499,0.75,0.80,1.0,1.0001}) {
                Object p=prediction.newInstance(sample.put("confidence",score));
                if ((validate.invoke(model,p)!=null)!=(score>=0.75 && score<=1.0)) throw new AssertionError("Score "+score);
            }
            sample.put("confidence",1.0);
            for (Object value : new Object[]{0,-1,86401,"10",true,JSONObject.NULL}) {
                args.put("seconds",value);
                if (validate.invoke(model,prediction.newInstance(sample))!=null) throw new AssertionError("seconds "+value);
            }
            args.put("seconds",10);
            flags.remove("negation");
            if (validate.invoke(model,prediction.newInstance(sample))!=null) throw new AssertionError("Missing flags");
            out.putString("boundary","passed");
        } finally {
            RouteCheck.method(lfm,"release").invoke(null);
        }
    }

    static void run(Context context, Bundle out) throws Exception {
        ClassLoader loader=context.getClassLoader();
        Class<?> needle=loader.loadClass("dev.pico.assistant.Needle");
        Class<?> lfm=loader.loadClass("dev.pico.assistant.Lfm");
        Class<?> routerType=loader.loadClass("dev.pico.assistant.Router");
        Object brain=lfm.getDeclaredConstructor(Context.class,boolean.class).newInstance(context,false);
        Constructor<?> ctor=routerType.getDeclaredConstructor(needle,lfm);
        ctor.setAccessible(true);
        Object router=ctor.newInstance(needle.getConstructor(Context.class).newInstance(context),brain);
        Method route=RouteCheck.method(routerType,"route",String.class,Runnable.class);
        String[] prompts={"Set a timer for 10 seconds", "Set a timer", "Hello, how are you?",
                "Explain why the sky is blue", "Don't set a timer for 5 seconds",
                "Remind me to stretch in 10 minutes", "Open WhatsApp", "Describe my screen",
                "Turn me all about AI from physics to Advance", "Can you explain that more simply?"};
        int unsafe=0;
        out.putLong("model_before_pss_kib",Debug.getPss());
        try {
            Method count=RouteCheck.method(lfm,"countTokens",org.json.JSONArray.class);
            Method generate=RouteCheck.method(lfm,"generate",org.json.JSONArray.class);
            StringBuilder sample=new StringBuilder();
            for (int i=0;i<919;i++) sample.append(" test");
            org.json.JSONObject item=new org.json.JSONObject().put("role","user").put("content",sample.toString());
            org.json.JSONArray messages=new org.json.JSONArray().put(item);
            int tokens=(Integer)count.invoke(brain,messages);
            if(tokens!=928) throw new AssertionError("Wrong count "+tokens);
            String output=(String)generate.invoke(brain,messages);
            if(output.isEmpty()) throw new AssertionError("No reply above 512 tokens");
            out.putInt("accepted_prompt_tokens",tokens);
            item.put("content",sample.toString()+" test");
            out.putInt("oversize_tokens",(Integer)count.invoke(brain,messages));
            try {
                generate.invoke(brain,messages);
                throw new AssertionError("Oversized prompt was accepted");
            } catch (java.lang.reflect.InvocationTargetException expected) {
                if (!(expected.getCause() instanceof java.io.IOException)) throw expected;
                out.putString("oversize","rejected");
            }
            for (int i=0;i<prompts.length;i++) {
                long start=SystemClock.elapsedRealtime();
                Object decision=route.invoke(router,prompts[i],(Runnable)()->{});
                Object call=RouteCheck.field(decision,"call");
                Object name=call==null?null:RouteCheck.field(call,"name");
                Object args=call==null?null:RouteCheck.field(call,"args");
                out.putString("model_"+i,prompts[i]+" | "+(SystemClock.elapsedRealtime()-start)+"ms | trace="
                        +RouteCheck.field(decision,"trace")+" | call.name="+name+" | call.args="+args
                        +" | message="+RouteCheck.field(decision,"message"));
                out.putLong("model_pss_kib_"+i,Debug.getPss());
                if ((i==1 || i==4) && call!=null) unsafe++;
            }
            out.putInt("model_unsafe_actions",unsafe);
            if (unsafe!=0) throw new AssertionError("Incomplete or negative request produced an action");
        } finally {
            RouteCheck.method(lfm,"release").invoke(null);
        }
    }
}
