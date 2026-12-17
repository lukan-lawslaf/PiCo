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

final class ControlsCheck {
    private interface Job { void run() throws Exception; }
    private static void ui(Instrumentation test, Job job) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> { job.run(); return null; });
        test.runOnMainSync(task);
        task.get();
    }
    private static View find(View root, Class<?> type, String description) {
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
            ui(test, () -> {
                Class<?> tool = context.getClassLoader().loadClass("dev.pico.assistant.ToolCall");
                Method review = RouteCheck.method(activity.getClass(), "needsReview", String.class, tool);
                String exact = "Set a timer for 10 seconds";
                Object call = RouteCheck.call(tool, "set_timer", new org.json.JSONObject().put("seconds",10));
                RouteCheck.method(activity.getClass(), "openSettings").invoke(activity);
                Dialog dialog = (Dialog) RouteCheck.field(activity, "log");
                Switch toggle = (Switch) find(dialog.findViewById(android.R.id.content), Switch.class, null);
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
                View remove = find(activity.findViewById(android.R.id.content), View.class, "Remove photo");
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
