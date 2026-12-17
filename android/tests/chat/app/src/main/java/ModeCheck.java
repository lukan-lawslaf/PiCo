package dev.pico.assistant.check;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;
import static dev.pico.assistant.check.RouteCheck.field;
import static dev.pico.assistant.check.RouteCheck.method;

final class ModeCheck {
    private static Switch toggle(View item) {
        if(item instanceof Switch && ((Switch)item).getText().toString().contains("Needle")) return (Switch)item;
        if(item instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)item;
            for(int i=0;i<group.getChildCount();i++) {
                Switch found=toggle(group.getChildAt(i));
                if(found!=null) return found;
            }
        }
        return null;
    }
    interface Check { void run() throws Exception; }
    private static void ui(Instrumentation test,Check check) throws Exception {
        AtomicReference<Throwable> error=new AtomicReference<>();
        test.runOnMainSync(()->{try{check.run();}catch(Throwable t){error.set(t);}});
        if(error.get()!=null) throw new AssertionError(error.get());
    }
    static void mode(Activity a,boolean on) throws Exception {
        method(a.getClass(),"openSettings").invoke(a);
        Dialog d=(Dialog)field(a,"log");
        Switch needle=toggle(d.getWindow().getDecorView());
        if(needle==null || !needle.isEnabled()) throw new AssertionError("Missing switch");
        if(needle.isChecked()!=on) needle.performClick();
        d.dismiss();
        if((Boolean)field(a,"needleEnabled")!=on || a.getPreferences(0).getBoolean("needle_enabled",!on)!=on)
            throw new AssertionError("Mode did not persist");
    }
    static void run(Instrumentation test,Bundle out) throws Exception {
        Context c=test.getTargetContext();
        Intent intent=new Intent().setClassName(c,"dev.pico.assistant.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity first=test.startActivitySync(intent);
        SharedPreferences prefs=first.getPreferences(0);
        boolean wasOn=prefs.getBoolean("needle_enabled",true),saved=prefs.contains("needle_enabled");
        try {
            ui(test,()->{mode(first,false);first.finish();});
            test.waitForIdleSync();
            Activity a=test.startActivitySync(intent);
            try {
                ui(test,()->{
                    if(a==first || (Boolean)field(a,"needleEnabled")) throw new AssertionError("OFF lost on relaunch");
                    ViewGroup shortcuts=(ViewGroup)field(a,"shortcuts");
                    if(shortcuts.getChildAt(0).getVisibility()!=View.GONE) throw new AssertionError("Tools still visible");
                    Field sound=a.getClass().getDeclaredField("sound");
                    sound.setAccessible(true);
                    sound.setBoolean(a,false);
                    Class<?> brain=c.getClassLoader().loadClass("dev.pico.assistant.Lfm");
                    Field chat=a.getClass().getDeclaredField("chat");
                    chat.setAccessible(true);
                    chat.set(a,brain.getConstructor(Context.class,boolean.class).newInstance(c,false));
                    a.getClass().getMethod("onTranscript",String.class).invoke(a,"What is the capital of Italy?");
                    method(a.getClass(),"send").invoke(a);
                });
                AtomicReference<String> path=new AtomicReference<>("");
                for(int i=0;i<300 && path.get().isEmpty();i++){
                    SystemClock.sleep(100);
                    ui(test,()->path.set((String)field(a,"lastRoute")));
                }
                out.putString("chat",path.get());
                if(!path.get().equals("Needle off → LFM chat")) throw new AssertionError("Chat failed");
                ui(test,()->{
                    mode(a,true);
                    if(((ViewGroup)field(a,"shortcuts")).getChildAt(0).getVisibility()!=View.VISIBLE)
                        throw new AssertionError("Tools missing");
                });
                out.putString("toggle","OFF survived activity restart, dictation went to chat, ON restored shortcuts");
            } finally {test.runOnMainSync(a::finish);}
        } finally {
            if(saved) prefs.edit().putBoolean("needle_enabled",wasOn).commit();
            else prefs.edit().remove("needle_enabled").commit();
            test.runOnMainSync(first::finish);
        }
    }
}
