package dev.pico.assistant;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Selects a photo or screenshot and interprets its pixels with the bundled Mirage model. */
final class VisionTools {
    private static final int PICK_IMAGE = 12730, PICK_SCREENSHOT = 12731, PICK_TEXT = 12732;
    private static final int MAX_IMAGE_SIDE = 1920;
    private static final String UNAVAILABLE = "Offline image analysis is unavailable in this build.";
    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<MainActivity, Object> pendingResults = new WeakHashMap<>();

    private VisionTools() {}

    static void execute(MainActivity activity, String name, JSONObject args) {
        if (!Needle.isAvailable()) {
            activity.reply(UNAVAILABLE);
            return;
        }
        int request;
        switch (name) {
            case "describe_image": request = PICK_IMAGE; break;
            case "describe_screen": request = PICK_SCREENSHOT; break;
            case "extract_text": request = PICK_TEXT; break;
            default: throw new IllegalArgumentException("Unknown vision tool: " + name);
        }
        if (request == PICK_SCREENSHOT) {
            Toast.makeText(activity, "Choose a screenshot to describe", Toast.LENGTH_SHORT).show();
        }
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                activity.startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), request);
                return;
            } catch (ActivityNotFoundException unavailable) {
                // Use the system document picker on devices without a photo picker.
            }
        }
        try {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("image/*");
            activity.startActivityForResult(picker, request);
        } catch (ActivityNotFoundException unavailable) {
            activity.reply("I couldn't open an image picker.");
        }
    }

    static boolean onActivityResult(MainActivity activity, int request, int result, Intent data) {
        if (request < PICK_IMAGE || request > PICK_TEXT) return false;
        Uri image = data == null ? null : data.getData();
        if (result != Activity.RESULT_OK || image == null) {
            activity.reply("No image selected.");
            return true;
        }

        Object token = new Object();
        pendingResults.put(activity, token);
        Context context = activity.getApplicationContext();
        WeakReference<MainActivity> owner = new WeakReference<>(activity);
        worker.execute(() -> {
            String message = analyze(context, image, request);
            ui.post(() -> {
                MainActivity current = owner.get();
                if (current != null && pendingResults.get(current) == token) {
                    pendingResults.remove(current);
                    if (!current.isFinishing() && !current.isDestroyed()) current.reply(message);
                }
            });
        });
        return true;
    }

    static void cancel(MainActivity activity) {
        pendingResults.remove(activity);
    }

    private static String analyze(Context context, Uri image, int request) {
        Bitmap bitmap;
        try {
            bitmap = decode(context.getContentResolver(), image);
        } catch (IOException | IllegalArgumentException | SecurityException unreadable) {
            return "I couldn't open that image. Choose another photo or screenshot.";
        }
        if (bitmap == null) return "I couldn't decode that image.";

        try {
            if (bitmap.getWidth() > MAX_IMAGE_SIDE || bitmap.getHeight() > MAX_IMAGE_SIDE) {
                return "That image is too large to analyze.";
            }
            byte[] rgb = packedRgb(bitmap);
            String options;
            switch (request) {
                case PICK_TEXT:
                    options = "{\"sections\":[\"text\"],\"max_text_lines\":60}";
                    break;
                case PICK_SCREENSHOT:
                    options = "{\"sections\":[\"scene\",\"objects\",\"text\"],\"fields\":[\"bbox\"],"
                            + "\"max_objects\":8,\"max_text_lines\":30}";
                    break;
                default:
                    options = "{\"sections\":[\"scene\",\"objects\"],\"fields\":[\"bbox\"],\"max_objects\":8}";
            }
            byte[] result = analyzeRgb(context.getAssets(), rgb, bitmap.getWidth(), bitmap.getHeight(), options);
            if (result == null) return "I couldn't analyze that image offline.";
            return format(new JSONObject(new String(result, StandardCharsets.UTF_8)), request);
        } catch (JSONException invalidResult) {
            return "I couldn't analyze that image offline.";
        } catch (UnsatisfiedLinkError unavailable) {
            return UNAVAILABLE;
        } finally {
            bitmap.recycle();
        }
    }

    private static Bitmap decode(ContentResolver resolver, Uri image) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, image), (decoder, info, source) -> {
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int width = info.getSize().getWidth();
                int height = info.getSize().getHeight();
                int longest = Math.max(width, height);
                if (longest > MAX_IMAGE_SIDE) {
                    double scale = (double) MAX_IMAGE_SIDE / longest;
                    decoder.setTargetSize(Math.max(1, (int) Math.round(width * scale)),
                            Math.max(1, (int) Math.round(height * scale)));
                }
            });
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream stream = resolver.openInputStream(image)) {
            BitmapFactory.decodeStream(stream, null, options);
        }
        int longest = Math.max(options.outWidth, options.outHeight);
        options.inSampleSize = 1;
        while (longest > MAX_IMAGE_SIDE) {
            options.inSampleSize *= 2;
            longest = longest / 2 + longest % 2;
        }
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        try (InputStream stream = resolver.openInputStream(image)) {
            return BitmapFactory.decodeStream(stream, null, options);
        }
    }

    private static byte[] packedRgb(Bitmap bitmap) {
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        int[] row = new int[width];
        byte[] rgb = new byte[width * height * 3];
        int offset = 0;
        for (int y = 0; y < height; y++) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1);
            for (int pixel : row) {
                int alpha = pixel >>> 24;
                rgb[offset++] = overWhite((pixel >>> 16) & 255, alpha);
                rgb[offset++] = overWhite((pixel >>> 8) & 255, alpha);
                rgb[offset++] = overWhite(pixel & 255, alpha);
            }
        }
        return rgb;
    }

    private static byte overWhite(int channel, int alpha) {
        return (byte) (255 - ((255 - channel) * alpha + 127) / 255);
    }

    private static String format(JSONObject result, int request) {
        String text = recognizedText(result.optJSONArray("text"));
        if (request == PICK_TEXT) return text.isEmpty() ? "I didn't find readable text." : text;

        StringBuilder description = new StringBuilder();
        JSONObject scene = result.optJSONObject("scene");
        if (scene != null) {
            String caption = scene.optString("description").trim();
            if (!caption.isEmpty()) description.append(caption);
            if (description.length() == 0) {
                Iterator<String> keys = scene.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    Object value = scene.opt(key);
                    if (key.isEmpty() || !(value instanceof String) || ((String) value).trim().isEmpty()) continue;
                    if (description.length() > 0) description.append('\n');
                    description.append(Character.toUpperCase(key.charAt(0)))
                            .append(key.substring(1).replace('_', ' ')).append(": ").append(value);
                }
            }
        }
        JSONArray objects = result.optJSONArray("objects");
        LinkedHashSet<String> names = new LinkedHashSet<>();
        if (objects != null) {
            for (int i = 0; i < objects.length(); i++) {
                JSONObject object = objects.optJSONObject(i);
                if (object == null) continue;
                String name = object.optString("name").trim();
                if (!name.isEmpty()) names.add(name);
            }
        }
        if (!names.isEmpty()) {
            if (description.length() > 0) description.append('\n');
            description.append("Visible objects: ").append(String.join(", ", names)).append('.');
        }
        if (!text.isEmpty() && request == PICK_SCREENSHOT) {
            if (description.length() > 0) description.append("\n\n");
            description.append("Readable text:\n").append(text);
        }
        return description.length() > 0 ? description.toString() : "I couldn't describe that image.";
    }

    private static String recognizedText(JSONArray lines) {
        if (lines == null) return "";
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < lines.length(); i++) {
            JSONObject line = lines.optJSONObject(i);
            if (line == null) continue;
            String value = line.optString("string").trim();
            if (value.isEmpty()) continue;
            if (text.length() > 0) text.append('\n');
            text.append(value);
        }
        return text.toString();
    }

    private static native byte[] analyzeRgb(AssetManager assets, byte[] rgb, int width, int height, String options);
}
