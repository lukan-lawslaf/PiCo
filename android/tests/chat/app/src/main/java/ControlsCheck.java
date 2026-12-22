package dev.pico.assistant.check;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Switch;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.util.concurrent.FutureTask;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class ControlsCheck {
    private interface Job { void run() throws Exception; }
    private static void ui(Instrumentation test, Job job) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> { job.run(); return null; });
        test.runOnMainSync(task);
        task.get();
    }
    private static View find(View root, Class<?> type, String description) {
        if (root instanceof Switch && type==Switch.class && description!=null &&
                description.contentEquals(((Switch)root).getText()))return root;
        if (type.isInstance(root) && (description == null || description.contentEquals(
                root.getContentDescription() == null ? "" : root.getContentDescription()))) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = find(group.getChildAt(i), type, description);
                if (found != null) return found;
            }
        }
        return null;
    }
    private static void checkWallpaper(Instrumentation test,Activity activity, Uri uri, Bundle out) throws Exception {
        Class<?> art=activity.getClassLoader().loadClass("dev.pico.assistant.WallpaperArt");
        java.io.File dir=new java.io.File(activity.getCacheDir(), "wallpaper-"+java.util.UUID.randomUUID());
        if(!dir.mkdir())throw new AssertionError("No test cache");
        Context isolated=new android.content.ContextWrapper(activity){
            @Override public Context getApplicationContext(){return this;}
            @Override public java.io.File getNoBackupFilesDir(){return dir;}
        };
        java.io.File copy=new java.io.File(dir,"pico-background.webp");
        try {
            CompletableFuture<Bitmap> prepared=new CompletableFuture<>();
            RouteCheck.method(art,"prepare",Context.class,Uri.class,Consumer.class)
                    .invoke(null,isolated,uri,(Consumer<Bitmap>)prepared::complete);
            Bitmap photo=prepared.get(5,TimeUnit.SECONDS);
            if(photo==null || photo.getWidth()!=720 || photo.getHeight()!=1280 || copy.exists())
                throw new AssertionError("Photo preview");
            ui(test,()->{
                RouteCheck.method(activity.getClass(),"previewPhoto",Bitmap.class).invoke(activity,photo);
                Dialog dialog=(Dialog)RouteCheck.field(activity,"log");
                if(find(dialog.findViewById(android.R.id.content),View.class,"Use as background")==null)
                    throw new AssertionError("Missing preview action");
                dialog.dismiss();
            });
            Method store=RouteCheck.method(art,"store",Context.class,Bitmap.class,Consumer.class);
            CompletableFuture<Boolean> saved=new CompletableFuture<>();
            store.invoke(null,isolated,photo,(Consumer<Boolean>)saved::complete);
            if(!saved.get(5,TimeUnit.SECONDS) || copy.length()==0 || copy.length()>512*1024)
                throw new AssertionError("Private WebP");
            CompletableFuture<Bitmap> loaded=new CompletableFuture<>();
            RouteCheck.method(art,"load",Context.class,String.class,boolean.class,Consumer.class)
                    .invoke(null,isolated,"custom",false,(Consumer<Bitmap>)loaded::complete);
            if(loaded.get(5,TimeUnit.SECONDS).getWidth()!=720)throw new AssertionError("Photo reload");
            CompletableFuture<Boolean> removed=new CompletableFuture<>();
            store.invoke(null,isolated,null,(Consumer<Boolean>)removed::complete);
            if(!removed.get(5,TimeUnit.SECONDS) || copy.exists())throw new AssertionError("Remove photo");
            out.putString("custom_photo","Preview, private WebP, reload and removal passed in isolated cache");
        } finally {copy.delete();dir.delete();}
    }

    static void run(Instrumentation test, Bundle out) throws Exception {
        Context context = test.getTargetContext();
        Activity activity = test.startActivitySync(new Intent().setClassName(context, "dev.pico.assistant.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        SharedPreferences prefs = activity.getPreferences(0);
        boolean existed = prefs.contains("confirm"), original = prefs.getBoolean("confirm", true);
        Class<?> capture = context.getClassLoader().loadClass("dev.pico.assistant.PhotoCapture");
        Method discard = RouteCheck.method(capture, "discard", Context.class, Uri.class);
        Uri[] fixture = new Uri[1];
        try {
            out.putBoolean("master_enabled",(Boolean)RouteCheck.field(activity,"needleEnabled"));
            if((Boolean)RouteCheck.method(activity.getClass(),"canExecuteOnline").invoke(activity)
                    && !context.getSharedPreferences("agent",0).getBoolean("review_all",false)) {
                Class<?> gateType=context.getClassLoader().loadClass("dev.pico.assistant.ActionGate");
                Class<?> callType=context.getClassLoader().loadClass("dev.pico.assistant.ToolCall");
                Object gate=AgentCheck.make(gateType,new Class[]{activity.getClass(),java.util.function.BooleanSupplier.class},
                        activity,(java.util.function.BooleanSupplier)()->true);
                Object calls=java.lang.reflect.Array.newInstance(callType,2);
                java.lang.reflect.Array.set(calls,0,RouteCheck.call(callType,"get_date",new org.json.JSONObject()));
                java.lang.reflect.Array.set(calls,1,RouteCheck.call(callType,"get_time",new org.json.JSONObject()));
                Object[] steps=(Object[])RouteCheck.method(gateType,"perform",calls.getClass(),int.class).invoke(gate,calls,0);
                if(steps==null || !(Boolean)RouteCheck.field(steps[0],"ok") || !(Boolean)RouteCheck.field(steps[1],"ok"))
                    throw new AssertionError("Foreground gate did not run the readings");
                out.putString("android_gate","Date and time executed on UI thread with no review");
            }
            ui(test, () -> {
                Class<?> tool = context.getClassLoader().loadClass("dev.pico.assistant.ToolCall");
                Method review = RouteCheck.method(activity.getClass(), "needsReview", String.class, tool);
                String exact = "Set a timer for 10 seconds";
                Object call = RouteCheck.call(tool, "set_timer", new org.json.JSONObject().put("seconds",10));
                RouteCheck.method(activity.getClass(), "openSettings").invoke(activity);
                Dialog dialog = (Dialog) RouteCheck.field(activity, "log");
                Switch toggle = (Switch) find(dialog.findViewById(android.R.id.content), Switch.class, "Review uncertain actions");
                if (toggle == null) throw new AssertionError("Settings switch missing");
                toggle.setChecked(true);
                if (!(Boolean) review.invoke(activity, exact, call)) throw new AssertionError("Confirmation on");
                toggle.setChecked(false);
                if ((Boolean) review.invoke(activity, exact, call)) throw new AssertionError("Confirmation off");
                if (!(Boolean) review.invoke(activity, "Set a timer for 30 seconds", call))
                    throw new AssertionError("Mismatched timer bypassed review");
                out.putString("controls_review", "Switch shown; exact on=true off=false; mismatch=true");
                dialog.dismiss();
            });
            fixture[0] = (Uri) RouteCheck.method(capture, "create", Context.class).invoke(null, context);
            Bitmap bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
            try (OutputStream stream = context.getContentResolver().openOutputStream(fixture[0])) {
                if (stream == null || !bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
                    throw new AssertionError("Could not write fixture");
            } finally { bitmap.recycle(); }
            checkWallpaper(test,activity,fixture[0],out);
            ui(test, () -> {
                RouteCheck.method(activity.getClass(), "choosePhoto", String.class).invoke(activity, new Object[]{null});
                Dialog dialog = (Dialog) RouteCheck.field(activity, "log");
                View root = dialog.findViewById(android.R.id.content);
                if (find(root, View.class, "Camera") == null || find(root, View.class, "Gallery") == null)
                    throw new AssertionError("Photo choices missing");
                dialog.dismiss();
                ((EditText) RouteCheck.field(activity, "input")).setText("");
                RouteCheck.method(activity.getClass(), "onActivityResult", int.class, int.class, Intent.class)
                        .invoke(activity, 12730, Activity.RESULT_OK, new Intent().setData(fixture[0]));
                if (!fixture[0].equals(RouteCheck.field(activity, "photo")) ||
                        !((View) RouteCheck.field(activity, "sendButton")).isEnabled())
                    throw new AssertionError("Photo attachment or send unavailable");
                View remove = find(activity.findViewById(android.R.id.content), View.class, "Remove attachment");
                if (remove == null || !remove.performClick() || RouteCheck.field(activity, "photo") != null)
                    throw new AssertionError("Photo removal failed");
                out.putString("controls_photo", "Camera and Gallery shown; synthetic gallery photo attached, send enabled, removed");
            });
        } finally {
            if (existed) prefs.edit().putBoolean("confirm", original).commit();
            else prefs.edit().remove("confirm").commit();
            try { ui(test, activity::finish); }
            finally { if (fixture[0] != null) discard.invoke(null, context, fixture[0]); }
        }
    }
}
