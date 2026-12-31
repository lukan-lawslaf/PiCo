package dev.pico.assistant.check;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.provider.AlarmClock;
import android.widget.EditText;
import android.widget.TextView;
import android.view.inputmethod.EditorInfo;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import java.lang.reflect.Method;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;

public class Probe extends Instrumentation {
    private boolean rawNeedle, compare, contextCheck, sweep, rules;
    private int sweepStart;
    private boolean modes;
    private Bundle checks;
    private boolean compact, reverse, multi, baseline, mixed, holdout, planCheck;
    private String variant;
    private boolean cancellation, routes, reading, panels, upgrade, controls, english, model;
    @Override public void onCreate(Bundle args) {
        checks=args==null?new Bundle():args;
        multi=args!=null && "multi".equals(args.getString("suite"));
        modes=args!=null && "modes".equals(args.getString("suite"));
        planCheck=args!=null && "plan".equals(args.getString("suite"));
        mixed=args!=null && "mixed".equals(args.getString("suite"));
        holdout=args!=null && "holdout".equals(args.getString("suite"));
        if (multi || mixed || holdout) {
            compact="yes".equals(args.getString("compact"));
            reverse="yes".equals(args.getString("reverse"));
            baseline="yes".equals(args.getString("baseline"));
            sweepStart=Integer.parseInt(args.getString("start","0"));
        }
        rawNeedle = args != null && "needle".equals(args.getString("suite"));
        sweep = args != null && "sweep".equals(args.getString("suite"));
        if (args!=null && "trial".equals(args.getString("suite"))) variant=args.getString("variant","A");
        if (sweep) sweepStart = Integer.parseInt(args.getString("start","0"));
        compare = args != null && "compare".equals(args.getString("suite"));
        rules = args != null && "rules".equals(args.getString("suite"));
        contextCheck = args != null && "context".equals(args.getString("suite"));
        model = args != null && "model".equals(args.getString("suite"));
        english = args != null && "english".equals(args.getString("suite"));
        panels = args != null && "panels".equals(args.getString("suite"));
        reading = args != null && "reading".equals(args.getString("suite"));
        upgrade = args != null && "upgrade".equals(args.getString("suite"));
        controls = args != null && "controls".equals(args.getString("suite"));
        routes = args != null && "routes".equals(args.getString("suite"));
        cancellation = args != null && "cancel".equals(args.getString("suite"));
        start();
    }

    private static Field field(Activity a, String name) throws Exception {
        Field f = a.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static String visibleAnswer(Activity a) {
        try{
            TextView v=(TextView)RouteCheck.method(a.getClass(),"currentAnswer").invoke(a);
            return v==null?"":v.getText().toString();
        }catch(Exception unavailable){throw new AssertionError(unavailable);}
    }
    private void testComposer(Context c, Bundle result) throws Exception {
        Activity a = startActivitySync(new Intent().setClassName(c, "dev.pico.assistant.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            EditText input = (EditText)field(a, "input").get(a);
            Field sound = field(a, "sound");
            Method transcript = a.getClass().getMethod("onTranscript", String.class);
            AtomicReference<String> output = new AtomicReference<>("");
            runOnMainSync(() -> {
                try {
                    sound.setBoolean(a, false); // only the test activity, never the saved setting
                    transcript.invoke(a, "What is the capital of Italy?");
                    input.onEditorAction(EditorInfo.IME_ACTION_SEND);
                } catch (Exception e) {
                    output.set(e.toString());
                }
            });
            for (int i = 0; i < 150 && !output.get().contains("Rome"); i++) {
                SystemClock.sleep(100);
                runOnMainSync(() -> output.set(visibleAnswer(a)));
            }
            result.putString("composer", output.get());
            if (!output.get().contains("Rome")) throw new AssertionError("Missing reply in UI");
            Field shortcuts=field(a,"shortcuts"), log=field(a,"log");
            runOnMainSync(() -> {
                try {
                    ((android.view.ViewGroup)shortcuts.get(a)).getChildAt(0).performClick();
                    android.app.Dialog dialog=(android.app.Dialog)log.get(a);
                    if (dialog==null || !dialog.isShowing()) throw new Exception("Tool sheet unavailable");
                    dialog.dismiss();
                    result.putString("tools","opened");
                    transcript.invoke(a,"Check battery level");
                    input.onEditorAction(EditorInfo.IME_ACTION_SEND);
                } catch (Exception e) { output.set(e.toString()); }
            });
            TextView heading=(TextView)field(a,"heading").get(a);
            for (int i=0;i<150 && !output.get().contains("Battery is at");i++) {
                SystemClock.sleep(100);
                runOnMainSync(() -> output.set(heading.getText()+" "+visibleAnswer(a)));
            }
            if (!output.get().contains("Battery is at")) throw new AssertionError("Battery action failed: "+output.get());
            result.putString("battery","confirmed in Pico UI");
        } finally {
            runOnMainSync(a::finish);
        }
    }

    private void testCancel(Context c, Bundle result) throws Exception {
        Activity a = startActivitySync(new Intent().setClassName(c, "dev.pico.assistant.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        // Block the alarm intent before it can reach the user's Clock app.
        ActivityMonitor monitor = addMonitor(new IntentFilter(AlarmClock.ACTION_DISMISS_ALARM), null, true);
        try {
            Class<?> toolClass=c.getClassLoader().loadClass("dev.pico.assistant.ToolCall");
            Method execute=a.getClass().getDeclaredMethod("execute",String.class,toolClass);
            execute.setAccessible(true);
            Object alarmCall=RouteCheck.call(toolClass,"dismiss_alarm",new org.json.JSONObject().put("time","19:30"));
            Object cancelCall=RouteCheck.call(toolClass,"cancel_timer",new org.json.JSONObject());
            Field sound = field(a, "sound");
            Field deadline = field(a, "deadline");
            Method start = a.getClass().getDeclaredMethod("startTimer", int.class);
            Method cancel = a.getClass().getDeclaredMethod("cancelTimer");
            start.setAccessible(true);
            cancel.setAccessible(true);
            AtomicReference<Throwable> failure = new AtomicReference<>();
            runOnMainSync(() -> {
                try {
                    sound.setBoolean(a, false);
                    execute.invoke(a,"Cancel my 7:30 PM alarm",alarmCall);
                    if (monitor.getHits() != 1 || !visibleAnswer(a).contains("Asked Clock"))
                        throw new AssertionError("Alarm handoff missing");
                    result.putString("alarm", visibleAnswer(a) + " (intercepted)");
                    if (deadline.getLong(a) != 0 || c.getSharedPreferences("timer", 0).contains("end")) {
                        result.putString("timer", "Skipped, existing timer");
                        return;
                    }
                    if (android.os.Build.VERSION.SDK_INT >= 33 &&
                            c.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0 &&
                            !a.getPreferences(0).getBoolean("askedAlerts", false)) {
                        result.putString("timer", "Skipped to avoid requesting permission");
                        return;
                    }
                    start.invoke(a, 120);
                    long end = deadline.getLong(a);
                    if (end == 0) throw new AssertionError("Timer not started");
                    try {
                        execute.invoke(a,"Remove my 10 second timer",cancelCall);
                        if (deadline.getLong(a) != end) throw new AssertionError("Wrong timer canceled");
                        execute.invoke(a,"Remove my timer",cancelCall);
                        if (deadline.getLong(a) != 0 || c.getSharedPreferences("timer", 0).contains("end"))
                            throw new AssertionError("Timer still active");
                        result.putString("timer", "Mismatch preserved, then canceled and cleared");
                    } finally {
                        if (deadline.getLong(a) == end) cancel.invoke(a);
                    }
                } catch (Throwable t) { failure.set(t); }
            });
            if (failure.get() != null) throw new AssertionError(failure.get());
        } finally {
            removeMonitor(monitor);
            runOnMainSync(a::finish);
        }
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context c = getTargetContext();
            if ("recovery23".equals(checks.getString("suite"))) {
                RecoveryCheck.run(c,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("offline_followup".equals(checks.getString("suite"))) {
                OfflineFollowupCheck.run(c, result);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if ("ordered_fixture".equals(checks.getString("suite"))) {
                AgentCheck.orderedFixture(this,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("live_text_tools".equals(checks.getString("suite"))) {
                new LiveTextCheck(c,result).run("operator23".equals(checks.getString("mode")));
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("free_navigation".equals(checks.getString("suite"))) {
                new FreeNavigationCheck(this,result).run(checks.getString("mode","all"));
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("public_web".equals(checks.getString("suite"))) {
                // Only the free model, a synthetic question, a fresh conversation and no device executor.
                ClassLoader loader=c.getClassLoader();
                Class<?> prefs=loader.loadClass("dev.pico.assistant.CloudSettings");
                java.lang.reflect.Constructor<?> ctor=prefs.getDeclaredConstructor(Context.class);
                ctor.setAccessible(true);
                Object settings=ctor.newInstance(c);
                String base="https://openrouter.ai/api/v1", model="nvidia/nemotron-3.5-super-vl:free";
                if(!base.equals(RouteCheck.field(settings,"base")) || !model.equals(RouteCheck.field(settings,"model"))
                        || !(Boolean)RouteCheck.field(settings,"enabled") || c.getSharedPreferences("exa",0).contains("token"))
                    throw new AssertionError("Expected active free OpenRouter Nemotron and guest web only.");
                Class<?> client=loader.loadClass("dev.pico.assistant.CloudClient");
                ctor=client.getDeclaredConstructor(Context.class,String.class,String.class,boolean.class,boolean.class,String.class);
                ctor.setAccessible(true);
                String key=(String)RouteCheck.method(prefs,"key").invoke(settings);
                Object instance=ctor.newInstance(c,base,model,true,false,RouteCheck.field(settings,"effort"));
                String q="fetch".equals(checks.getString("mode"))?"Read https://example.com/ and tell me its purpose.":
                        "What is the latest stable Android WorkManager release version and date?";
                if("wire".equals(checks.getString("mode"))){
                    org.json.JSONObject request=(org.json.JSONObject)RouteCheck.method(client,"request",String.class,boolean.class,
                            org.json.JSONArray.class,String.class).invoke(instance,q,false,null,"text");
                    org.json.JSONObject raw=(org.json.JSONObject)RouteCheck.method(client,"post",String.class,String.class,
                            org.json.JSONObject.class).invoke(instance,"/chat/completions",key,request);
                    org.json.JSONObject choice=raw.getJSONArray("choices").getJSONObject(0);
                    String wire=choice.getJSONObject("message").optString("tool_calls","none").replace(key,"[redacted]");
                    result.putString("synthetic_tools",wire.substring(0,Math.min(600,wire.length())));
                    result.putString("finish",choice.optString("finish_reason"));
                    finish(Activity.RESULT_OK,result);
                    return;
                }
                Object answer=RouteCheck.method(client,"route",String.class,String.class,boolean.class).invoke(instance,q,key,false);
                String message=(String)RouteCheck.field(answer,"message");
                result.putString("trace",(String)RouteCheck.field(answer,"trace"));
                result.putBoolean("sources",message!=null && message.contains("\n\nSources\n"));
                if(!(Boolean)RouteCheck.field(answer,"chat") && message!=null)result.putString("failure",message);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("catalog".equals(checks.getString("suite"))) {
                ClassLoader loader=c.getClassLoader();
                Class<?> settings=loader.loadClass("dev.pico.assistant.GeminiSettings");
                java.lang.reflect.Constructor<?> ctor=settings.getDeclaredConstructor(android.content.Context.class);
                ctor.setAccessible(true);
                java.lang.reflect.Method key=settings.getDeclaredMethod("key");
                key.setAccessible(true);
                Class<?> models=loader.loadClass("dev.pico.assistant.GeminiModels");
                java.lang.reflect.Method fetch=models.getDeclaredMethod("fetch",String.class);
                fetch.setAccessible(true);
                Object preferences=ctor.newInstance(c);
                String credential=(String)key.invoke(preferences);
                Object catalog=fetch.invoke(null,credential);
                result.putBoolean("chat_search",c.getSharedPreferences("exa",0).getBoolean("automatic",true));
                result.putString("search_selection",(String)RouteCheck.method(settings,"searchModel").invoke(preferences));
                for(String id:new String[]{"gemini-2.5-flash-lite","gemini-3.1-flash-lite","gemini-3.5-flash-lite"}){
                    javax.net.ssl.HttpsURLConnection http=(javax.net.ssl.HttpsURLConnection)
                            new java.net.URL("https://generativelanguage.googleapis.com/v1beta/models/"+id).openConnection();
                    try {
                        http.setInstanceFollowRedirects(false);
                        http.setConnectTimeout(8000);http.setReadTimeout(8000);
                        http.setRequestProperty("x-goog-api-key",credential);
                        result.putInt("metadata_"+id,http.getResponseCode());
                    } catch(java.io.IOException failure) {result.putInt("metadata_"+id,0);}
                    finally {http.disconnect();}
                }
                Class<?> feature=loader.loadClass("dev.pico.assistant.GeminiModels$Purpose");
                java.lang.reflect.Method choices=models.getDeclaredMethod("choices",feature);
                choices.setAccessible(true);
                for(Object purpose:feature.getEnumConstants())
                    result.putString("listed_"+purpose,choices.invoke(catalog,purpose).toString());
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("pico10".equals(checks.getString("suite"))) {
                StreamCheck.run(this,result);
                GeminiFixtureCheck.run(this,result);
                GoogleStudioCheck.run(this,result);
                LibraryCheck.run(this,result);
                OfficeFilesCheck.run(this,result);
                AgentCheck.run(this,result,false);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("dependent".equals(checks.getString("suite"))) {
                AgentCheck.run(this,result,true,true);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("nemotron_steps".equals(checks.getString("suite"))) {
                AgentCheck.run(this,result,true);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("gemini_wire".equals(checks.getString("suite"))) {
                GeminiWireCheck.run(this,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("offline_bench".equals(checks.getString("suite"))) {
                OfflineBench.run(c,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("online_ui".equals(checks.getString("suite"))) {
                OnlineCheck.ui(this,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("online".equals(checks.getString("suite"))) {
                OnlineCheck.run(this,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("cloudusb".equals(checks.getString("suite"))) {
                CloudUsb.run(this,result,checks);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("cloudpdf".equals(checks.getString("suite"))) {
                CloudCheck.pdf(this,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("copilot".equals(checks.getString("suite"))) {
                CloudCheck.run(this,result);
                OnlineCheck.policy(c,result);
                PdfCheck.run(this,result);
                LiveCheck.run(this,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if(modes) {
                ModeCheck.run(this,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if(planCheck) {
                PlanCheck.run(this,result);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if(multi || mixed || holdout) {
                MultiCheck.run(this,baseline,sweepStart,holdout?"holdout":mixed?"mixed":"multi",reverse,compact);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if (variant!=null) {
                ThresholdCheck.trial(c,this,variant);
                finish(Activity.RESULT_OK,result);
                return;
            }
            if (sweep) {
                ThresholdCheck.run(c, this, sweepStart);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (rawNeedle) {
                NeedleOnly.run(c, result);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (contextCheck) {
                ModelCheck.context(c, result);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (compare || rules) {
                ModelCheck.compare(c, result, rules);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (model) {
                ModelCheck.run(c, result);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (english) {
                EnglishCheck.run(c, result);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (controls) {
                ControlsCheck.run(this, result);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (upgrade) {
                UpgradeCheck.run(c, result);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if ("avatars".equals(checks.getString("suite"))) {
                new ReadingCheck(this,result).avatarPreviews("yes".equals(checks.getString("motion")));
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("conversation".equals(checks.getString("suite"))) {
                new ReadingCheck(this,result).conversation();
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("operator".equals(checks.getString("suite"))) {
                new OperatorCheck(this,result).exercise(checks.getString("mode","normal"));
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("web_panels".equals(checks.getString("suite"))) {
                new ReadingCheck(this,result).webPanels();
                finish(Activity.RESULT_OK,result);
                return;
            }
            if (panels) {
                new ReadingCheck(this,result).panels();
                finish(Activity.RESULT_OK,result);
                return;
            }
            if (reading) {
                new ReadingCheck(this,result).run();
                finish(Activity.RESULT_OK,result);
                return;
            }
            if (routes) {
                RouteCheck.run(c,result);
                finish(Activity.RESULT_OK, result);
                return;
            }
            if (cancellation) {
                testCancel(c, result);
                finish(Activity.RESULT_OK, result);
                return;
            }
            ClassLoader loader = c.getClassLoader();
            Class<?> needle = loader.loadClass("dev.pico.assistant.Needle");
            Object router = needle.getConstructor(Context.class).newInstance(c);
            Method timer = needle.getMethod("proposeTimer", int.class);
            result.putString("timer_before", timer.invoke(router, 10).toString());
            Class<?> lfm = loader.loadClass("dev.pico.assistant.Lfm");
            Object chat = lfm.getConstructor(Context.class).newInstance(c);
            Method reply = lfm.getMethod("reply", String.class);
            Method release = lfm.getDeclaredMethod("release");
            release.setAccessible(true);
            result.putLong("before_kib", Debug.getPss());
            String[] questions = {"What is the capital of France?", "What country is that city in?",
                    "Why is the sky blue?", "What is 2 plus 3?"};
            for (int i = 0; i < questions.length; i++) {
                if (i == 3) {
                    release.invoke(null);
                    result.putLong("released_kib", Debug.getPss());
                    chat = lfm.getConstructor(Context.class).newInstance(c);
                }
                long t = SystemClock.elapsedRealtime();
                Object answer = reply.invoke(chat, questions[i]);
                result.putString("answer" + i, (SystemClock.elapsedRealtime()-t) + "ms " + answer);
                result.putLong("pss_kib" + i, Debug.getPss());
            }
            result.putString("timer_after", timer.invoke(router, 10).toString());
            release.invoke(null);
            if (!"true".equals(result.getString("timer_before")) || !"true".equals(result.getString("timer_after")))
                throw new AssertionError("Needle validation failed");
            testComposer(c, result);
            finish(Activity.RESULT_OK, result);
        } catch (Throwable t) {
            result.putString("error", android.util.Log.getStackTraceString(t));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
