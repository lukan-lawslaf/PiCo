package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.content.res.AssetManager;
import android.os.Bundle;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.Method;
import java.util.Scanner;
import static java.nio.charset.StandardCharsets.UTF_8;
import static dev.pico.assistant.check.RouteCheck.method;

/** No model history, rewriting, triggers, device state or execution. */
final class MultiCheck {
    static JSONArray read(Context check,String file) throws Exception {
        int id=check.getResources().getIdentifier(file,"raw",check.getPackageName());
        try (Scanner reader=new Scanner(check.getResources().openRawResource(id),"UTF-8")) {
            return new JSONArray(reader.useDelimiter("\\A").next());
        }
    }

    static void run(Instrumentation test, boolean baseline, int start, String fixture, boolean reverse, boolean compact) throws Exception {
        Context c=test.getTargetContext();
        Context check=test.getContext();
        ClassLoader loader=c.getClassLoader();
        Class<?> needle=loader.loadClass("dev.pico.assistant.Needle");
        Class<?> tool=loader.loadClass("dev.pico.assistant.ToolCall");
        Object engine=needle.getConstructor(Context.class).newInstance(c);
        Method infer=method(needle,"infer",AssetManager.class,byte[].class,byte[].class);
        byte[] packaged=(byte[])method(needle,"schema",AssetManager.class,String.class).invoke(null,c.getAssets(),"");
        JSONArray tools=new JSONArray(new String(packaged,UTF_8));
        JSONObject specs=new JSONObject();
        for (int i=0;i<tools.length();i++) {
            JSONObject entry=tools.getJSONObject(i);
            entry.remove("triggers");
            specs.put(entry.getString("name"),entry.getJSONObject("parameters"));
        }
        if(specs.length()!=(baseline?27:42)) throw new AssertionError("Wrong build: "+specs.length());
        if(compact) {
            JSONArray shortlist=read(check,"compact");
            java.util.HashSet<String> keep=new java.util.HashSet<>();
            for(int i=0;i<shortlist.length();i++) keep.add(shortlist.getString(i));
            for(int i=tools.length()-1;i>=0;i--)
                if(!keep.contains(tools.getJSONObject(i).getString("name"))) tools.remove(i);
            if(tools.length()!=keep.size()) throw new AssertionError("Shortlist mismatch");
        }
        if(reverse) {
            JSONArray reversed=new JSONArray();
            for(int i=tools.length()-1;i>=0;i--) reversed.put(tools.get(i));
            tools=reversed;
        }
        byte[] schema=tools.toString().getBytes(UTF_8);
        JSONArray rows=read(check,fixture);
        for(int i=start;i<rows.length();i++) {
            JSONObject row=rows.getJSONObject(i);
            String q=row.getString("query");
            JSONArray expected=row.getJSONArray("expected");
            boolean supported=true;
            for(int k=0;k<expected.length();k++) if(!specs.has(expected.getJSONObject(k).getString("name"))) supported=false;
            if(!supported && baseline) continue;
            if(!supported) throw new AssertionError("Unknown tool in "+q);
            byte[] output=(byte[])infer.invoke(null,c.getAssets(),q.getBytes(UTF_8),schema);
            if(output==null) throw new AssertionError("Inference failed at "+i);
            JSONObject raw=new JSONObject(new String(output,UTF_8));
            raw.remove("reasoning");
            JSONArray calls=raw.optJSONArray("function_calls");
            JSONObject validation=raw.optJSONObject("validation");
            boolean valid=raw.optBoolean("success") && "call".equals(raw.optString("type")) &&
                    calls!=null && calls.length()>0 && validation!=null &&
                    Boolean.FALSE.equals(validation.opt("negation")) && validation.getJSONArray("ungrounded").length()==0 &&
                    !(Boolean)method(tool,"blocked",String.class).invoke(null,q);
            if(valid && !baseline) {
                valid=(Boolean)method(needle,"checkRaw",JSONObject.class,String.class).invoke(engine,raw,q);
            } else if(valid) {
                for(int k=0;k<calls.length();k++) {
                    JSONObject call=calls.getJSONObject(k);
                    String name=call.getString("name");
                    Object value=method(tool,"validate",String.class,JSONObject.class,JSONObject.class)
                        .invoke(null,name,call.optJSONObject("arguments"),specs.optJSONObject(name));
                    valid &= value!=null && (Boolean)method(tool,"argumentsIn",String.class).invoke(value,q);
                }
            }
            Bundle b=new Bundle();
            b.putString("multi",new JSONObject().put("query",q).put("raw",raw).put("valid",valid).toString());
            test.sendStatus(i,b);
        }
    }
}
