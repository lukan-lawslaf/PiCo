package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import org.json.JSONArray;
import org.json.JSONObject;

/** Tests the production Live wire with in-process events. Never creates a network connection. */
final class GeminiFixtureCheck {
    private static final class Fixture {
        final Object wire;
        final Class<?> type;
        final BlockingQueue<?> outbound;
        final List<String> events = new ArrayList<>();
        final List<byte[]> pcm = new ArrayList<>();
        JSONArray calls, canceled;
        String closed;

        Fixture(ClassLoader loader, JSONArray functions) throws Exception {
            this(loader, "", "Default", functions);
        }

        Fixture(ClassLoader loader, String model, String effort, JSONArray functions) throws Exception {
            type = loader.loadClass("dev.pico.assistant.GeminiWire");
            Class<?> listenerType = loader.loadClass("dev.pico.assistant.GeminiWire$Listener");
            Constructor<?> constructor = type.getDeclaredConstructor(String.class, String.class,
                    String.class, String.class, JSONArray.class, listenerType);
            constructor.setAccessible(true);
            Object listener = Proxy.newProxyInstance(loader, new Class<?>[]{listenerType}, (proxy, callback, args) -> {
                switch (callback.getName()) {
                    case "audio": pcm.add((byte[]) args[0]); events.add("audio"); break;
                    case "transcript": events.add("transcript:" + args[0] + ":" + args[1]); break;
                    case "calls": calls = (JSONArray) args[0]; events.add("calls"); break;
                    case "cancelCalls": canceled = (JSONArray) args[0]; events.add("cancelCalls"); break;
                    case "closed": closed = (String) args[0]; events.add("closed"); break;
                    default: events.add(callback.getName());
                }
                return null;
            });
            wire = constructor.newInstance("synthetic-key-not-a-credential", model, effort, "Fixture instructions", functions, listener);
            outbound = (BlockingQueue<?>) field(type, "outbound").get(wire);
        }

        void receive(JSONObject json) throws Exception { method(type, "receive", String.class).invoke(wire, json.toString()); }
        void ready() throws Exception { receive(new JSONObject().put("setupComplete", new JSONObject())); }
        void audio(byte[] pcm) throws Exception { method(type, "audio", byte[].class).invoke(wire, (Object) pcm); }
        void video(byte[] image) throws Exception { method(type, "video", byte[].class).invoke(wire, (Object) image); }
        void text(String text) throws Exception { method(type, "text", String.class).invoke(wire, text); }
        void pauseMic() throws Exception { method(type, "pauseMic").invoke(wire); }
        void results(JSONArray value) throws Exception { method(type, "results", JSONArray.class).invoke(wire, value); }
        void close() throws Exception { method(type, "close").invoke(wire); }
        JSONObject message() throws Exception {
            Object message = outbound.poll();
            expect(message instanceof String, "Expected serialized wire message.");
            return new JSONObject((String) message);
        }
    }

    private static Field field(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters) throws Exception {
        Method method = type.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static void expect(boolean condition, String problem) {
        if (!condition) throw new AssertionError(problem);
    }

    private static JSONObject blob(byte[] bytes, String mime) throws Exception {
        return new JSONObject().put("mimeType", mime).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP));
    }

    private static JSONObject audioPart(byte[] pcm) throws Exception {
        return new JSONObject().put("inlineData", blob(pcm, "audio/pcm;rate=24000"));
    }

    private static byte[] jpeg() {
        Bitmap bitmap = Bitmap.createBitmap(3, 2, Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.YELLOW);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            expect(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, bytes), "Could not generate JPEG.");
            return bytes.toByteArray();
        } finally { bitmap.recycle(); }
    }

    static void run(Instrumentation test, Bundle out) throws Exception {
        ClassLoader loader = test.getTargetContext().getClassLoader();
        JSONArray functions = new JSONArray().put(new JSONObject().put("name", "get_time").put("description", "Read time"));
        Fixture fixture = new Fixture(loader, functions);
        try {
            JSONObject setup = new JSONObject((String) field(fixture.type, "setup").get(fixture.wire)).getJSONObject("setup");
            expect("models/gemini-4-live".equals(setup.getString("model"))
                    && "AUDIO".equals(setup.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0))
                    && setup.has("inputAudioTranscription") && setup.has("outputAudioTranscription")
                    && setup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations").toString().equals(functions.toString()),
                    "Incorrect Live session setup.");
            byte[] input = {1, 2, 3, 4};
            fixture.audio(input);
            fixture.text("Before ready");
            expect(fixture.outbound.isEmpty(), "Input queued before setup acknowledgment.");
            fixture.ready();
            fixture.ready();
            expect(fixture.events.equals(Arrays.asList("ready")), "Setup acknowledgement was not delivered exactly once.");

            fixture.audio(input);
            JSONObject audio = fixture.message().getJSONObject("realtimeInput").getJSONObject("audio");
            expect("audio/pcm;rate=16000".equals(audio.getString("mimeType"))
                    && Arrays.equals(input, Base64.decode(audio.getString("data"), Base64.DEFAULT)), "Mic PCM serialization failed.");
            byte[] image = jpeg();
            fixture.video(image);
            JSONObject video = fixture.message().getJSONObject("realtimeInput").getJSONObject("video");
            expect("image/jpeg".equals(video.getString("mimeType"))
                    && Arrays.equals(image, Base64.decode(video.getString("data"), Base64.DEFAULT)), "JPEG serialization failed.");
            fixture.video(image);
            expect(fixture.outbound.isEmpty(), "Video exceeded one frame per second.");
            fixture.text("Fixture question");
            expect("Fixture question".equals(fixture.message().getJSONObject("realtimeInput").getString("text")), "Text input missing.");
            fixture.pauseMic();
            expect(fixture.message().getJSONObject("realtimeInput").getBoolean("audioStreamEnd"), "Microphone pause missing.");
            out.putBoolean("gemini_wire_serialization", true);

            byte[] first = {9, 8, 7, 6}, second = {5, 4};
            JSONObject content = new JSONObject().put("inputTranscription", new JSONObject().put("text", "question"))
                    .put("outputTranscription", new JSONObject().put("text", "answer"))
                    .put("modelTurn", new JSONObject().put("parts", new JSONArray().put(audioPart(first)).put(audioPart(second))))
                    .put("turnComplete", true);
            fixture.receive(new JSONObject().put("serverContent", content));
            expect(fixture.events.equals(Arrays.asList("ready", "transcript:true:question", "transcript:false:answer", "audio", "audio", "turnComplete"))
                    && Arrays.equals(first, fixture.pcm.get(0)) && Arrays.equals(second, fixture.pcm.get(1)), "Live PCM or transcripts were lost.");
            fixture.receive(new JSONObject().put("serverContent", new JSONObject().put("interrupted", true)
                    .put("modelTurn", new JSONObject().put("parts", new JSONArray().put(audioPart(second))))));
            expect(fixture.pcm.size() == 2 && fixture.events.get(fixture.events.size() - 1).equals("interrupted"), "Interrupted audio was played.");

            JSONArray calls = new JSONArray().put(new JSONObject().put("id", "fixture-id").put("name", "get_time").put("args", new JSONObject()));
            fixture.receive(new JSONObject().put("toolCall", new JSONObject().put("functionCalls", calls)));
            expect(calls.toString().equals(fixture.calls.toString()), "Raw tool call changed.");
            JSONArray results = new JSONArray().put(new JSONObject().put("id", "fixture-id").put("name", "get_time")
                    .put("response", new JSONObject().put("result", "12:34")));
            fixture.results(results);
            expect(results.toString().equals(fixture.message().getJSONObject("toolResponse").getJSONArray("functionResponses").toString()),
                    "Tool response did not preserve the model's ID, name and result.");
            JSONArray ids = new JSONArray().put("fixture-id");
            fixture.receive(new JSONObject().put("toolCallCancellation", new JSONObject().put("ids", ids)));
            expect(ids.toString().equals(fixture.canceled.toString()), "Tool cancellation ID was lost.");
            out.putBoolean("gemini_wire_events", true);

            fixture.receive(new JSONObject().put("error", new JSONObject().put("status", "PERMISSION_DENIED")
                    .put("message", "do-not-disclose synthetic-key-not-a-credential")));
            expect(fixture.closed != null && fixture.closed.contains("denied") && !fixture.closed.contains("do-not-disclose")
                    && !fixture.closed.contains("synthetic-key"), "Provider error detail was exposed.");
            int eventCount = fixture.events.size();
            fixture.receive(new JSONObject().put("serverContent", content));
            fixture.close();
            expect(fixture.events.size() == eventCount && fixture.outbound.isEmpty(), "Closed session accepted more events.");
            String redacted = (String) method(fixture.type, "closeReason", int.class, String.class)
                    .invoke(null, 1008, "private URI and synthetic-key-not-a-credential");
            expect(!redacted.contains("private") && !redacted.contains("synthetic-key"), "Socket close detail was exposed.");
        } finally { fixture.close(); }

        Fixture thinking = new Fixture(loader, "gemini-4-live", "High", functions);
        try {
            JSONObject setup = new JSONObject((String) field(thinking.type, "setup").get(thinking.wire)).getJSONObject("setup");
            expect("HIGH".equals(setup.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel")), "Live reasoning effort missing.");
            expect("NON_BLOCKING".equals(setup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations").getJSONObject(0).getString("behavior"))
                    && !functions.getJSONObject(0).has("behavior"), "Live background reasoning requires nonblocking tools without changing the caller's declaration.");
            thinking.ready();
            thinking.receive(new JSONObject().put("serverContent", new JSONObject().put("turnComplete", true).put("interactionStatus", "IN_PROGRESS")));
            expect(thinking.events.equals(Arrays.asList("ready", "thinking")), "Intermediate reasoning utterance completed the turn.");
            thinking.receive(new JSONObject().put("serverContent", new JSONObject().put("turnComplete", true).put("interactionStatus", "IDLE")));
            expect(thinking.events.equals(Arrays.asList("ready", "thinking", "turnComplete")), "Live reasoning did not complete on IDLE.");
            thinking.receive(new JSONObject().put("serverContent", new JSONObject().put("turnComplete",true)));
            expect(thinking.events.size()==4 && "turnComplete".equals(thinking.events.get(3)), "Missing interaction status left turn open.");
        } finally { thinking.close(); }
        Fixture legacy = new Fixture(loader, "gemini-2.5-flash-native-audio-latest", "Medium", null);
        try {
            JSONObject setup = new JSONObject((String) field(legacy.type, "setup").get(legacy.wire)).getJSONObject("setup");
            expect(setup.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getInt("thinkingBudget") == 2048, "Legacy Live requires a token budget.");
        } finally { legacy.close(); }
        out.putBoolean("gemini_live_thinking_fixture", true);

        Fixture pressure = new Fixture(loader, null);
        try {
            pressure.ready();
            for (int i = 0; i < 65; i++) pressure.text("queue item");
            expect(pressure.closed != null && pressure.outbound.isEmpty(), "Outbound backpressure did not close and release.");
        } finally { pressure.close(); }
        Fixture malformed = new Fixture(loader, null);
        try {
            malformed.ready();
            malformed.receive(new JSONObject().put("serverContent", new JSONObject().put("modelTurn",
                    new JSONObject().put("parts", new JSONArray().put(audioPart(new byte[]{1}))))));
            expect(malformed.closed != null && malformed.pcm.isEmpty(), "Malformed PCM was accepted.");
        } finally { malformed.close(); }
        out.putBoolean("gemini_wire_backpressure_redaction", true);
    }
}
