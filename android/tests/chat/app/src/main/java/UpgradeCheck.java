package dev.pico.assistant.check;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Locale;

final class UpgradeCheck {
    static void run(Context context, Bundle result) throws Exception {
        ClassLoader loader = context.getClassLoader();
        String pkg = "dev.pico.assistant.";
        Class<?> needle = loader.loadClass(pkg + "Needle");
        Class<?> lfm = loader.loadClass(pkg + "Lfm");
        Class<?> routerClass = loader.loadClass(pkg + "Router");
        Constructor<?> constructor = routerClass.getDeclaredConstructor(needle, lfm);
        constructor.setAccessible(true);
        Object router = constructor.newInstance(needle.getConstructor(Context.class).newInstance(context),
                lfm.getConstructor(Context.class).newInstance(context));
        Method route = RouteCheck.method(routerClass, "route", String.class, Runnable.class);
        String[] prompts = {"Turn me all about AI from physics to Advance",
                "I want you to give me a detailed paragraph on AI", "Write a story about a timer",
                "How do I turn on my flashlight?", "Turn on the flashlight", "Set a timer for 10 seconds",
                "Get the writing off this image."};
        String[] expected = {"", "", "", "", "toggle_flashlight", "set_timer", "extract_text"};
        int mismatches = 0;
        try {
            for (int i = 0; i < prompts.length; i++) {
                long start = SystemClock.elapsedRealtime();
                Object decision = route.invoke(router, prompts[i], (Runnable) () -> {});
                Object call = RouteCheck.field(decision, "call");
                String name = call == null ? "" : (String) RouteCheck.field(call, "name");
                result.putString("upgrade_route" + i, prompts[i] + " | "
                        + (SystemClock.elapsedRealtime() - start) + "ms "
                        + RouteCheck.field(decision, "trace") + " => "
                        + (call == null ? RouteCheck.field(decision, "message") : name));
                if (!expected[i].equals(name) || (i<4 && !(Boolean)RouteCheck.field(decision,"chat"))) mismatches++;
            }
        } finally {
            RouteCheck.method(lfm, "release").invoke(null);
        }
        result.putInt("upgrade_route_mismatches", mismatches);
        photo(context, result, loader, pkg);
        if (mismatches != 0) throw new AssertionError("Upgrade route mismatches: " + mismatches);
    }

    private static void photo(Context context, Bundle result, ClassLoader loader, String pkg) throws Exception {
        Class<?> capture = loader.loadClass(pkg + "PhotoCapture");
        Method create = RouteCheck.method(capture, "create", Context.class);
        Method discard = RouteCheck.method(capture, "discard", Context.class, Uri.class);
        Uri uri = (Uri) create.invoke(null, context);
        Bitmap image = null;
        try {
            image = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(image);
            canvas.drawColor(Color.WHITE);
            Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
            label.setColor(Color.BLACK);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setTextSize(86);
            label.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("PICO TEST", 256, 256 - (label.ascent() + label.descent()) / 2, label);
            try (OutputStream output = context.getContentResolver().openOutputStream(uri)) {
                if (output == null || !image.compress(Bitmap.CompressFormat.PNG, 100, output))
                    throw new AssertionError("Could not write photo fixture");
            }
            Class<?> vision = loader.loadClass(pkg + "VisionTools");
            Method answer = RouteCheck.method(vision, "answer", Context.class, Uri.class, String.class);
            String text = (String) answer.invoke(null, context, uri, "What words can you see in this photo?");
            result.putString("upgrade_photo_answer", text);
            String description=(String)answer.invoke(null,context,uri,"Describe this picture in a sentence.");
            result.putString("upgrade_photo_description",description);
            if (description != null && description.matches("(?is).*(?:can't|cannot|couldn't) read.*"))
                throw new AssertionError("Contradicts the readable words: " + description);
            if (description==null || description.isEmpty() || description.startsWith("I couldn't") ||
                    description.startsWith("Background:")) throw new AssertionError("No photo explanation");
            if (text == null || !text.toUpperCase(Locale.ROOT).contains("PICO TEST"))
                throw new AssertionError("Fixture text missing from answer: " + text);
        } finally {
            if (image != null) image.recycle();
            discard.invoke(null, context, uri);
        }
    }
}
