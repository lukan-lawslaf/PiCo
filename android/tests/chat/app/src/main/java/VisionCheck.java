package dev.pico.assistant.check;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

final class VisionCheck {
    private VisionCheck() {}

    static void run(Context context, Bundle result) throws Exception {
        ClassLoader loader = context.getClassLoader();
        Class<?> needle = loader.loadClass("dev.pico.assistant.Needle");
        if (!Boolean.TRUE.equals(needle.getMethod("isAvailable").invoke(null))) {
            throw new AssertionError("Cactus native library unavailable");
        }

        File fixture = File.createTempFile("pico-vision-", ".png", context.getCacheDir());
        Bitmap image = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(image);
            canvas.drawColor(Color.WHITE);
            Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
            label.setColor(Color.BLACK);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            label.setTextSize(86);
            label.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("PICO TEST", 256, 256 - (label.ascent() + label.descent()) / 2, label);
            try (FileOutputStream output = new FileOutputStream(fixture)) {
                if (!image.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    throw new AssertionError("Could not write vision fixture");
                }
            }

            Class<?> vision = loader.loadClass("dev.pico.assistant.VisionTools");
            Method analyze = vision.getDeclaredMethod("analyze", Context.class, Uri.class, int.class);
            analyze.setAccessible(true);
            Uri uri = Uri.fromFile(fixture);
            String description = analyze(vision, analyze, context, uri, "PICK_IMAGE");
            result.putString("vision_description", description);
            if (description.isEmpty() || description.startsWith("I couldn't")) {
                throw new AssertionError("No scene description: " + description);
            }

            String text = analyze(vision, analyze, context, uri, "PICK_TEXT");
            result.putString("vision_ocr", text);
            if (!text.toUpperCase(Locale.ROOT).contains("PICO TEST")) {
                throw new AssertionError("Fixture text missing from OCR: " + text);
            }

            String screen = analyze(vision, analyze, context, uri, "PICK_SCREENSHOT");
            result.putString("vision_screenshot", screen);
            if (screen.indexOf("Readable text:\n") <= 0 || !screen.toUpperCase(Locale.ROOT).contains("PICO TEST")) {
                throw new AssertionError("Screenshot description or OCR missing: " + screen);
            }
        } finally {
            image.recycle();
            fixture.delete();
        }
    }

    private static String analyze(Class<?> vision, Method analyze, Context context, Uri sample, String mode)
            throws Exception {
        Field request = vision.getDeclaredField(mode);
        request.setAccessible(true);
        return (String) analyze.invoke(null, context, sample, request.getInt(null));
    }
}
