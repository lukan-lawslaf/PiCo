package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Locale;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONObject;

/** Opt-in authenticated model test using generated media and a synthetic read-only tool. */
final class GeminiWireCheck {
    private static final class Events {
        final AtomicInteger ready = new AtomicInteger(), turns = new AtomicInteger();
        final AtomicInteger pcmBytes = new AtomicInteger(), nonzeroChunks = new AtomicInteger();
        final AtomicReference<String> failure = new AtomicReference<>();
        final LinkedBlockingQueue<JSONArray> calls = new LinkedBlockingQueue<>();
        private final StringBuilder transcript = new StringBuilder();

        synchronized void append(String text) { transcript.append(text); }
        synchronized String spoken() { return transcript.toString(); }
        synchronized void clearTurn() {
            transcript.setLength(0);
            pcmBytes.set(0);
            nonzeroChunks.set(0);
        }

        Object callback(Method method, Object[] args) {
            switch (method.getName()) {
                case "ready": ready.incrementAndGet(); break;
                case "audio":
                    byte[] bytes = (byte[]) args[0];
                    if ((bytes.length & 1) != 0) failure.set("A PCM frame had an odd length.");
                    pcmBytes.addAndGet(bytes.length);
                    for (byte value : bytes) {
                        if (value != 0) { nonzeroChunks.incrementAndGet(); break; }
                    }
                    break;
                case "transcript": if (!(Boolean) args[0]) append((String) args[1]); break;
                case "turnComplete": turns.incrementAndGet(); break;
                case "calls": calls.offer((JSONArray) args[0]); break;
                case "closed":
                    String reason = (String) args[0];
                    if (reason != null && !reason.isEmpty()) failure.compareAndSet(null, reason);
                    break;
                case "interrupted": failure.compareAndSet(null, "The synthetic turn was interrupted."); break;
                case "cancelCalls": failure.compareAndSet(null, "The synthetic tool was canceled."); break;
                default: throw new AssertionError(method.getName());
            }
            return null;
        }
    }

    private static void expect(boolean condition, String problem) {
        if (!condition) throw new AssertionError(problem);
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters) throws Exception {
        Method method = type.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static void await(Events events, BooleanSupplier condition, int seconds, String problem) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            expect(events.failure.get() == null, events.failure.get());
            Thread.sleep(100);
        }
        expect(events.failure.get() == null, events.failure.get());
        expect(condition.getAsBoolean(), problem);
    }

    private static String normalized(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static byte[] worksheet() {
        Bitmap bitmap = Bitmap.createBitmap(768, 512, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.WHITE);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            paint.setColor(Color.BLACK);
            paint.setTextSize(66);
            canvas.drawText("BLUEBERRY", 70, 190, paint);
            canvas.drawText("31 + 8 = ?", 70, 350, paint);
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            expect(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, buffer), "Could not generate worksheet.");
            return buffer.toByteArray();
        } finally {
            bitmap.recycle();
        }
    }

    static void run(Instrumentation test, Bundle out) throws Exception {
        Context context = test.getTargetContext();
        ClassLoader loader = context.getClassLoader();
        Class<?> settingsType = loader.loadClass("dev.pico.assistant.GeminiSettings");
        Constructor<?> settingsConstructor = settingsType.getDeclaredConstructor(Context.class);
        settingsConstructor.setAccessible(true);
        Object settings = settingsConstructor.newInstance(context);
        String key = (String) method(settingsType, "key").invoke(settings);
        String model = (String) method(settingsType, "model").invoke(settings);
        expect(key != null && !key.isEmpty(), "Save a Gemini API key before running this opt-in check.");

        Class<?> wireType = loader.loadClass("dev.pico.assistant.GeminiWire");
        Class<?> listenerType = loader.loadClass("dev.pico.assistant.GeminiWire$Listener");
        Constructor<?> constructor = wireType.getDeclaredConstructor(String.class, String.class,
                String.class, JSONArray.class, listenerType);
        constructor.setAccessible(true);
        Events events = new Events();
        Object listener = Proxy.newProxyInstance(loader, new Class<?>[]{listenerType},
                (proxy, callback, arguments) -> events.callback(callback, arguments));
        JSONArray tools = new JSONArray().put(new JSONObject().put("name", "get_battery")
                .put("description", "Read battery percentage from the synthetic test fixture."));
        Object wire = constructor.newInstance(key, model,
                "You are evaluating synthetic visual and tool fixtures. Answer in English, briefly. "
                        + "For a battery question use get_battery and report its returned value.", tools, listener);
        key = null;

        try {
            out.putString("gemini_model", model);
            method(wireType, "start").invoke(wire);
            await(events, () -> events.ready.get() == 1, 25, "Gemini setup acknowledgement missing.");
            out.putBoolean("gemini_setup", true);

            method(wireType, "video", byte[].class).invoke(wire, (Object) worksheet());
            Thread.sleep(700);
            method(wireType, "text", String.class).invoke(wire,
                    "Read the exact word on the worksheet image and solve the printed arithmetic. Say the word and answer.");
            await(events, () -> events.turns.get() >= 1, 45, "Gemini did not finish the vision response.");
            String vision = events.spoken(), visionNormalized = normalized(vision);
            out.putString("gemini_vision_transcript", vision);
            out.putInt("gemini_vision_pcm_bytes", events.pcmBytes.get());
            expect(events.pcmBytes.get() > 0 && events.nonzeroChunks.get() > 0, "No audible model PCM for vision.");
            expect(visionNormalized.contains("blueberry") && (visionNormalized.contains("39")
                    || visionNormalized.contains("thirtynine")), "Gemini did not identify the generated worksheet.");
            expect(events.calls.isEmpty(), "Unexpected tool call in the vision turn.");
            out.putBoolean("gemini_vision_ok", true);

            events.clearTurn();
            method(wireType, "text", String.class).invoke(wire,
                    "Use the get_battery function to check battery now, then tell me its returned percentage.");
            await(events, () -> !events.calls.isEmpty(), 30, "Gemini did not request the synthetic battery tool.");
            JSONArray calls = events.calls.remove();
            expect(calls.length() == 1, "Gemini proposed multiple synthetic actions.");
            JSONObject call = calls.getJSONObject(0);
            String name = call.getString("name"), id = call.getString("id");
            JSONObject args = call.optJSONObject("args");
            out.putString("gemini_tool_raw_name", name);
            out.putString("gemini_tool_raw_arguments", args == null ? "{}" : args.toString());
            out.putString("gemini_tool_id", id);
            expect("get_battery".equals(name) && !id.isEmpty() && (args == null || args.length() == 0),
                    "Unexpected raw synthetic tool call.");
            out.putBoolean("gemini_tool_validated", true);
            JSONArray responses = new JSONArray().put(new JSONObject().put("name", name).put("id", id)
                    .put("response", new JSONObject().put("result", "Synthetic battery reading: 73 percent.")));
            method(wireType, "results", JSONArray.class).invoke(wire, responses);
            out.putString("gemini_tool_fixture_result", "73 percent");
            await(events, () -> events.turns.get() >= 2, 45, "Gemini did not finish the tool response.");
            String reply = events.spoken(), replyNormalized = normalized(reply);
            out.putString("gemini_tool_transcript", reply);
            out.putInt("gemini_tool_pcm_bytes", events.pcmBytes.get());
            expect(events.pcmBytes.get() > 0 && events.nonzeroChunks.get() > 0, "No audible model PCM after tool result.");
            expect(replyNormalized.contains("73") || replyNormalized.contains("seventythree"),
                    "Gemini did not use the synthetic result.");
            expect(events.calls.isEmpty(), "Gemini requested an additional synthetic action.");
            out.putBoolean("gemini_tool_ok", true);
        } finally {
            method(wireType, "close").invoke(wire);
        }
    }
}
