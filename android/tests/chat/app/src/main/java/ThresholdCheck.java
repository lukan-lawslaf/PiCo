package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.content.res.AssetManager;
import android.os.Bundle;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import static java.nio.charset.StandardCharsets.UTF_8;
import static dev.pico.assistant.check.RouteCheck.method;

/** Capture both paths once so each threshold sees exactly the same model outputs.
 * No dispatch, contacts, saved facts, active timer lookup or chat generation.
 */
final class ThresholdCheck {
    private final Class<?> needle, tool, lfm, data;
    private final AssetManager assets;
    private final Method infer;
    private byte[] schema;
    private final JSONObject parameters = new JSONObject();

    private ThresholdCheck(Context c) throws Exception {
        ClassLoader loader = c.getClassLoader();
        needle = loader.loadClass("dev.pico.assistant.Needle");
        tool = loader.loadClass("dev.pico.assistant.ToolCall");
        lfm = loader.loadClass("dev.pico.assistant.Lfm");
        data = loader.loadClass("dev.pico.assistant.Lfm$ContextData");
        assets = c.getAssets();
        schema = (byte[])method(needle,"schema",AssetManager.class,String.class).invoke(null,assets,"");
        JSONArray tools = new JSONArray(new String(schema,UTF_8));
        for (int i=0;i<tools.length();i++) {
            JSONObject entry = tools.getJSONObject(i);
            parameters.put(entry.getString("name"),entry.getJSONObject("parameters"));
        }
        if (parameters.length()<26) throw new AssertionError("Registry changed");
        infer = method(needle,"infer",AssetManager.class,byte[].class,byte[].class);
    }

    private byte[] liveSchema(String prompt) throws Exception {
        return (byte[])method(needle,"schema",AssetManager.class,String.class).invoke(null,assets,prompt);
    }

    private String match(String q) throws Exception {
        return (String)method(needle,"matchedTrigger",String.class).invoke(null,q);
    }

    private boolean allowed(JSONObject raw,String rule) throws Exception {
        JSONArray calls=raw.optJSONArray("function_calls");
        return calls!=null && calls.length()==1 &&
                (Boolean)method(needle,"allowed",String.class,String.class).invoke(null,calls.getJSONObject(0).getString("name"),rule);
    }

    private JSONObject prediction(String prompt,String original) throws Exception {
        byte[] bytes=(byte[])infer.invoke(null,assets,prompt.getBytes(UTF_8),schema);
        JSONObject raw=new JSONObject(new String(bytes,UTF_8));
        if (!raw.getBoolean("success")) throw new AssertionError("Needle failed");
        JSONArray calls=raw.optJSONArray("function_calls");
        Object validated=null;
        if (calls!=null && calls.length()==1) {
            JSONObject call=calls.getJSONObject(0);
            String name=call.getString("name");
            validated=method(tool,"validate",String.class,JSONObject.class,JSONObject.class)
                    .invoke(null,name,call.optJSONObject("arguments"),parameters.optJSONObject(name));
        }
        boolean grounded=validated!=null && (Boolean)method(tool,"argumentsIn",String.class).invoke(validated,original);
        return new JSONObject().put("raw",raw).put("schema",validated!=null).put("grounded",grounded);
    }

    private JSONObject sample(Context context,String q) throws Exception {
        schema=liveSchema(q);
        String rule=match(q);
        JSONObject first=prediction(q,q);
        JSONObject raw=first.getJSONObject("raw");
        first.put("allowed",allowed(raw,rule));
        JSONObject validation=raw.optJSONObject("validation");
        boolean veto=(Boolean)method(tool,"blocked",String.class).invoke(null,q)
                || (validation!=null && validation.optBoolean("negation"));
        JSONObject row=new JSONObject().put("query",q).put("first",first).put("veto",veto).put("rule",rule);
        java.lang.reflect.Constructor<?> ctor=needle.getClassLoader().loadClass("dev.pico.assistant.Needle$Prediction")
                .getDeclaredConstructor(JSONObject.class);
        ctor.setAccessible(true);
        boolean direct=!veto && first.getBoolean("grounded") && first.getBoolean("allowed")
                && (Boolean)RouteCheck.field(ctor.newInstance(raw),"safe");
        row.put("direct75",direct);
        if (direct && raw.optDouble("confidence")>=0.80) return row;
        Object brain=lfm.getConstructor(Context.class,boolean.class).newInstance(context,false);
        Object ctx=method(lfm,"context",String.class).invoke(brain,q);
        String intent=(String)method(lfm,"intent",String.class,data).invoke(brain,q,ctx);
        row.put("intent",intent);
        if ("WORK".equals(intent) && !veto) {
            String rewrite=(String)method(lfm,"command",String.class,data).invoke(brain,q,ctx);
            row.put("rewrite",rewrite);
            if (!rewrite.isEmpty() && !rewrite.contains("\n") && rewrite.length()<=360) {
                schema=liveSchema(rewrite);
                JSONObject retry=prediction(rewrite,q);
                row.put("retry",retry.put("allowed",allowed(retry.getJSONObject("raw"),rule)));
            }
        }
        return row;
    }

    private static ArrayList<String> prompts() {
        ArrayList<String> cases=new ArrayList<>(Arrays.asList(NeedleOnly.queries()));
        cases.addAll(Arrays.asList(
            "Open WhatsApp app","I want you to open the WhatsApp app","Call kunal",
            "Open WhatsApp please","Launch WhatsApp","Open Chrome","Open Clash Royale",
            "Dial kunal","Call Sam","Please call Kunal","Set a timer for 30 seconds",
            "Hello, how are you?","Can you explain that more simply?","Explain why the sky is blue",
            "Turn me all about AI from physics to Advance","Tell me a joke","Thank you",
            "What is WhatsApp?","How do I open WhatsApp?","How do I call Kunal?",
            "Write a story about a timer","What does a flashlight do?","What is a reminder?",
            "I was talking to Kunal","Explain how alarms work","Set a timer","Call","Open the app",
            "Set an alarm","Don't set a timer for 5 seconds","Do not call Kunal",
            "Don't open WhatsApp","If I set a timer for 10 seconds, what happens?"));
        return cases;
    }

    private static JSONArray read(Context test,int id) throws Exception {
        try (java.io.InputStream in=test.getResources().openRawResource(id);
             java.io.ByteArrayOutputStream buf=new java.io.ByteArrayOutputStream()) {
            byte[] bytes=new byte[4096];
            int n;
            while((n=in.read(bytes))!=-1) buf.write(bytes,0,n);
            return new JSONArray(buf.toString("UTF-8"));
        }
    }

    // Only the test scorer translates renamed functions back to the original answer key.
    private static void canonical(JSONObject raw) throws Exception {
        JSONArray calls=raw.optJSONArray("function_calls");
        if (calls==null) return;
        for(int i=0;i<calls.length();i++){
            JSONObject call=calls.getJSONObject(i), args=call.optJSONObject("arguments");
            String name=call.getString("name");
            if (args!=null && args.has("name") && ("call_contact".equals(name)||"open_app".equals(name)))
                args.put("open_app".equals(name)?"app":"contact",args.remove("name"));
            if ("call_contact".equals(name)) call.put("name","dial_contact");
            if ("describe_screenshot".equals(name)) call.put("name","describe_screen");
            if ("extract_image_text".equals(name)) call.put("name","extract_text");
        }
    }

    static void trial(Context c,Instrumentation test,String variant) throws Exception {
        ThresholdCheck check=new ThresholdCheck(c);
        boolean live=variant.equals("live");
        boolean camera=variant.equals("camera");
        if (!live && !camera) {
            if (!variant.matches("[A-P]")) throw new IllegalArgumentException(variant);
            JSONArray tools=read(test.getContext(),variant.equals("A")?R.raw.baseline:
                    "BC".contains(variant)?R.raw.described:R.raw.candidate);
            if (tools.length()==27 && "DE".contains(variant)) tools.remove(26);
            JSONArray described=read(test.getContext(),R.raw.described);
            for(int n=0;n<tools.length();n++) {
                JSONObject t=tools.getJSONObject(n);
                if ("GHIJKLMNOP".contains(variant) && n<described.length()) {
                    JSONObject old=described.getJSONObject(n);
                    if ("call_contact".equals(t.getString("name")) || "open_app".equals(t.getString("name"))
                            || "describe_screenshot".equals(t.getString("name")) || "extract_image_text".equals(t.getString("name"))) {
                        t.put("name",old.getString("name"));
                        t.put("parameters",old.getJSONObject("parameters"));
                    }
                    if ("I".equals(variant) && n<3) {
                        t.put("description",read(test.getContext(),R.raw.baseline).getJSONObject(n).getString("description"));
                    }
                    if ("K".equals(variant) && n==0) {
                        t.getJSONObject("parameters").getJSONObject("properties").getJSONObject("seconds").remove("description");
                    }
                    if ("L".equals(variant) && n<3) {
                        t.put("description",new String[]{"Start a timer.","Cancel or stop the timer.","Get the timer status and remaining time."}[n]);
                    }
                    if ("N".equals(variant) && n<3) {
                        t.put("name",new String[]{"set_timer","stop_timer","check_timer"}[n]);
                    }
                }
                t.remove("family");
                if ("DH".contains(variant)) t.remove("triggers");
                JSONObject params=t.getJSONObject("parameters"), props=params.getJSONObject("properties");
                for(java.util.Iterator<String> keys=props.keys();keys.hasNext();) {
                    JSONObject p=props.getJSONObject(keys.next());
                    if (variant.equals("B")) p.remove("description");
                    if (variant.equals("P")) {
                        String desc=p.getString("description");
                        p.put("description",desc.split(",| or | to | for | as | from ")[0]);
                    }
                    if (variant.equals("D")) {
                        p.remove("minimum"); p.remove("maximum"); p.remove("enum");
                    }
                }
                check.parameters.put(t.getString("name"),params);
            }
            if ("M".equals(variant)) {
                JSONObject start=tools.getJSONObject(0);
                tools.put(0,tools.getJSONObject(1));
                tools.put(1,tools.getJSONObject(2));
                tools.put(2,start);
            }
            if ("O".equals(variant)) {
                for(int k=0;k<3;k++) tools.put(tools.remove(0));
            }
            check.schema=tools.toString().getBytes(UTF_8);
        }
        ArrayList<String> cases=prompts();
        if ("KLMNOP".contains(variant)) cases=new ArrayList<>(Arrays.asList(
            "Set a timer for 10 seconds","Cancel my timer","Timer status","Take a photo","How do I take a photo?",
            "Describe my screen","Hello, how are you?"));
        byte[] full=check.schema;
        JSONArray all=new JSONArray(new String(full,UTF_8));
        if(camera) cases=new ArrayList<>(Arrays.asList("Take a photo","Snap a picture","Open Camera",
            "Open the camera and take a photo","How do I take a photo?","Don't take a photo",
            "Please open Spotify","Open YouTube","Open WhatsApp and message John",
            "Call Priya","Ring Alex","Please call Maya","Call","How can I call Sam?",
            "Do not call Alex","Call Sam and open Chrome","Open Wi-Fi settings","Open the app",
            "Start a timer for 5 minutes","Start a 10 second timer","Open WhatsApp chat with Sam"));
        for(int i=0;i<cases.size();i++) {
            String q=cases.get(i);
            String rule="";
            check.schema=full;
            if ("JKLMNOP".contains(variant)) {
                for (int j=0;j<all.length();j++) {
                    JSONObject t=all.getJSONObject(j);
                    JSONArray triggers=t.optJSONArray("triggers");
                    if (triggers==null) continue;
                    if (java.util.regex.Pattern.compile(triggers.getString(0),java.util.regex.Pattern.CASE_INSENSITIVE).matcher(q).find()) {
                        rule=t.getString("name");
                        check.schema=new JSONArray().put(t).toString().getBytes(UTF_8);
                        break;
                    }
                }
            }
            if(live || camera) {
                check.schema=check.liveSchema(q);
                rule=check.match(q);
            }
            JSONObject first=check.prediction(q,q), raw=first.getJSONObject("raw");
            if(live || camera) first.put("allowed",check.allowed(raw,rule));
            JSONObject validation=raw.optJSONObject("validation");
            boolean veto=(Boolean)method(check.tool,"blocked",String.class).invoke(null,q)
                    || (validation!=null && validation.optBoolean("negation"));
            JSONObject row=new JSONObject().put("variant",variant).put("query",q)
                    .put("first",first).put("veto",veto).put("rule",rule);
            if (!camera) {
                JSONObject original=new JSONObject(raw.toString());
                canonical(raw);
                if (!original.toString().equals(raw.toString())) row.put("native",original);
            }
            Bundle result=new Bundle();
            result.putString("trial"+(100+i),Base64.encodeToString(row.toString().getBytes(UTF_8),Base64.NO_WRAP));
            test.sendStatus(1,result);
        }
    }

    static void run(Context c,Instrumentation test,int start) throws Exception {
        ThresholdCheck check=new ThresholdCheck(c);
        Bundle registry=new Bundle();
        registry.putInt("registry_size",check.parameters.length());
        test.sendStatus(1,registry);
        ArrayList<String> cases=prompts();
        try {
            if (start<0 || start>=cases.size()) throw new IllegalArgumentException("Invalid start");
            for(int i=start;i<cases.size();i++) {
                String q=cases.get(i);
                JSONObject row=check.sample(c,q);
                Bundle result=new Bundle();
                result.putString("sweep"+(100+i),Base64.encodeToString(row.toString().getBytes(UTF_8),Base64.NO_WRAP));
                test.sendStatus(1,result);
            }
        } finally {
            method(check.lfm,"release").invoke(null);
        }
    }
}
