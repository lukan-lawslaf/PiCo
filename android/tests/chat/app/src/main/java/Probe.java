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

    private void testComposer(Context c, Bundle result) throws Exception {
        Activity a = startActivitySync(new Intent().setClassName(c, "dev.pico.assistant.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            EditText input = (EditText)field(a, "input").get(a);
            TextView note = (TextView)field(a, "note").get(a);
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
                runOnMainSync(() -> output.set(note.getText().toString()));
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
                runOnMainSync(() -> output.set(heading.getText()+" "+note.getText()));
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
            TextView note = (TextView)field(a, "note").get(a);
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
                    if (monitor.getHits() != 1 || !note.getText().toString().contains("Asked Clock"))
                        throw new AssertionError("Alarm handoff missing");
                    result.putString("alarm", note.getText().toString() + " (intercepted)");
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
                Object catalog=fetch.invoke(null,key.invoke(ctor.newInstance(c)));
                Class<?> feature=loader.loadClass("dev.pico.assistant.GeminiModels$Purpose");
                java.lang.reflect.Method choices=models.getDeclaredMethod("choices",feature);
                choices.setAccessible(true);
                for(Object purpose:feature.getEnumConstants())
                    result.putString("listed_"+purpose,choices.invoke(catalog,purpose).toString());
                finish(Activity.RESULT_OK,result);
                return;
            }
            if ("pico10".equals(checks.getString("suite"))) {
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
