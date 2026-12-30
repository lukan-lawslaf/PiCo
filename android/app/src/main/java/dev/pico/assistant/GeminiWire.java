package dev.pico.assistant;

import android.util.Base64;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.net.ssl.SSLException;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.handshake.ServerHandshake;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** One Gemini BidiGenerateContent session. A closed instance cannot be restarted. */
final class GeminiWire {
    static final String DEFAULT_MODEL = "gemini-4-live";
    private static final URI ENDPOINT = URI.create("wss://generativelanguage.googleapis.com/ws/"
            + "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent");
    private static final int CONNECT_TIMEOUT_MS = 12000;
    private static final int READY_TIMEOUT_MS = 20000;
    private static final int SEND_TIMEOUT_MS = 3000;
    private static final int MAX_MESSAGE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_QUEUED_CHARS = 2 * 1024 * 1024;
    private static final int MAX_JPEG_BYTES = 1024 * 1024;
    private static final int MAX_AUDIO_BYTES = 64 * 1024;

    /** Calls are serialized. Marshal to the UI explicitly and return promptly. */
    interface Listener {
        void ready();
        void audio(byte[] pcm);
        void interrupted();
        void transcript(boolean user, String text);
        void turnComplete();
        default void thinking() {}
        void calls(JSONArray calls);
        void cancelCalls(JSONArray ids);
        void closed(String reason);
    }

    private final Listener listener;
    private final WebSocketClient socket;
    private final String setup;
    private final boolean backgroundThinking;
    private final Thread sender;
    private final Object callbacks = new Object();
    private final AtomicBoolean ended = new AtomicBoolean();
    private final ArrayBlockingQueue<String> outbound = new ArrayBlockingQueue<>(64);
    private volatile boolean started, ready;
    private long lastVideoNanos;
    private int queuedChars;

    GeminiWire(String key, String model, String instructions, JSONArray functions, Listener listener) {
        this(key, model, GeminiModels.DEFAULT, instructions, functions, listener);
    }

    GeminiWire(String key, String model, String effort, String instructions, JSONArray functions, Listener listener) {
        if (key == null || !key.matches("[!-~]{1,1024}"))
            throw new IllegalArgumentException("Enter a valid Gemini API key.");
        if (listener == null) throw new IllegalArgumentException("A Gemini listener is required.");
        this.listener = listener;
        backgroundThinking = GeminiModels.backgroundThinking(model, effort);
        try {
            setup = setupMessage(model, effort, instructions, functions);
        } catch (JSONException malformed) {
            throw new IllegalArgumentException("Invalid Gemini Live configuration.");
        }
        socket = new WebSocketClient(ENDPOINT, new Draft_6455(Collections.emptyList(), MAX_MESSAGE_BYTES),
                Collections.singletonMap("x-goog-api-key", key), CONNECT_TIMEOUT_MS) {
            @Override public void onOpen(ServerHandshake handshake) {
                removeHeader("x-goog-api-key");
                if (ended.get()) {
                    forceClose();
                    return;
                }
                try {
                    send(setup);
                } catch (RuntimeException failure) {
                    finish("Could not initialize Gemini Live.", false);
                }
            }

            @Override public void onMessage(String message) { receive(message); }

            @Override public void onMessage(ByteBuffer message) {
                if (message.remaining() > MAX_MESSAGE_BYTES) {
                    finish("Gemini Live returned an oversized message.", false);
                    return;
                }
                receive(StandardCharsets.UTF_8.decode(message).toString());
            }

            @Override public void onClose(int code, String reason, boolean remote) {
                finish(closeReason(code, reason), false);
            }

            @Override public void onError(Exception error) {
                String reason = "Gemini Live connection failed. Check the connection and API key.";
                if (error instanceof SSLException) reason = "Gemini Live TLS verification failed.";
                else if (error instanceof UnknownHostException) reason = "Gemini Live could not resolve Google’s server.";
                else if (error instanceof SocketTimeoutException) reason = "Gemini Live connection timed out.";
                finish(reason, false);
            }
        };
        socket.setTcpNoDelay(true);
        socket.setDaemon(true);
        sender = new Thread(this::sendLoop, "Pico-Gemini-send");
        sender.setDaemon(true);
    }

    private static String setupMessage(String model, String instructions, JSONArray functions) throws JSONException {
        return setupMessage(model, GeminiModels.DEFAULT, instructions, functions);
    }

    private static String setupMessage(String model, String effort, String instructions, JSONArray functions) throws JSONException {
        String id = model == null || model.trim().isEmpty() ? DEFAULT_MODEL : model.trim();
        if (id.startsWith("models/")) id = id.substring("models/".length());
        if (!id.matches("[a-zA-Z0-9_.-]{1,180}")) throw new IllegalArgumentException("Invalid Gemini Live model ID.");
        JSONObject generation = new JSONObject().put("responseModalities", new JSONArray().put("AUDIO"));
        JSONObject thinking = GeminiModels.thinkingConfig(id, GeminiModels.Purpose.LIVE, effort);
        if (thinking != null) generation.put("thinkingConfig", thinking);
        JSONObject config = new JSONObject()
                .put("model", "models/" + id)
                .put("generationConfig", generation)
                .put("inputAudioTranscription", new JSONObject())
                .put("outputAudioTranscription", new JSONObject())
                .put("contextWindowCompression", new JSONObject().put("slidingWindow", new JSONObject()));
        if (instructions != null && !instructions.trim().isEmpty()) {
            config.put("systemInstruction", new JSONObject().put("parts",
                    new JSONArray().put(new JSONObject().put("text", instructions))));
        }
        if (functions != null && functions.length() > 0) {
            JSONArray declarations = functions;
            if (GeminiModels.backgroundThinking(id, effort)) {
                declarations = new JSONArray();
                for (int i = 0; i < functions.length(); i++) declarations.put(new JSONObject(functions.getJSONObject(i).toString())
                        .put("behavior", "NON_BLOCKING"));
            }
            config.put("tools", new JSONArray().put(new JSONObject().put("functionDeclarations", declarations)));
        }
        return new JSONObject().put("setup", config).toString();
    }

    synchronized void start() {
        if (started || ended.get()) return;
        started = true;
        try {
            socket.connect();
            sender.start();
        } catch (RuntimeException unavailable) {
            finish("Could not connect to Gemini Live.", false);
        }
    }

    void audio(byte[] pcm) {
        if (!accepting() || pcm == null || pcm.length == 0) return;
        if (pcm.length > MAX_AUDIO_BYTES || (pcm.length & 1) != 0) {
            finish("Invalid microphone audio for Gemini Live.", false);
            return;
        }
        media("audio", "audio/pcm;rate=16000", pcm, false);
    }

    void video(byte[] jpeg) {
        if (!accepting() || jpeg == null || jpeg.length == 0 || jpeg.length > MAX_JPEG_BYTES) return;
        synchronized (outbound) {
            long now = System.nanoTime();
            if ((lastVideoNanos != 0 && now - lastVideoNanos < TimeUnit.SECONDS.toNanos(1))
                    || outbound.size() > 4) return;
            lastVideoNanos = now;
            media("video", "image/jpeg", jpeg, true);
        }
    }

    void text(String text) {
        if (!accepting() || text == null || text.trim().isEmpty()) return;
        realtime("text", text, false);
    }

    void pauseMic() {
        if (accepting()) realtime("audioStreamEnd", true, false);
    }

    void results(JSONArray responses) {
        if (!accepting() || responses == null || responses.length() == 0) return;
        try {
            send(new JSONObject().put("toolResponse", new JSONObject().put("functionResponses", responses)), false);
        } catch (JSONException malformed) {
            finish("Could not encode a Gemini Live tool result.", false);
        }
    }

    void close() { finish("", true); }

    private boolean accepting() { return ready && !ended.get(); }

    private void media(String field, String mime, byte[] content, boolean disposable) {
        try {
            JSONObject blob = new JSONObject().put("mimeType", mime)
                    .put("data", Base64.encodeToString(content, Base64.NO_WRAP));
            realtime(field, blob, disposable);
        } catch (JSONException malformed) {
            finish("Could not encode Gemini Live media.", false);
        }
    }

    private void realtime(String field, Object value, boolean disposable) {
        try {
            send(new JSONObject().put("realtimeInput", new JSONObject().put(field, value)), disposable);
        } catch (JSONException malformed) {
            finish("Could not encode Gemini Live input.", false);
        }
    }

    private void send(JSONObject object, boolean disposable) {
        String message = object.toString();
        boolean accepted;
        synchronized (outbound) {
            if (!accepting()) return;
            accepted = message.length() <= MAX_QUEUED_CHARS - queuedChars && outbound.offer(message);
            if (accepted) queuedChars += message.length();
        }
        if (!accepted && !disposable)
            finish("Gemini Live could not keep up with input. Please restart the session.", false);
    }

    private void sendLoop() {
        long readyDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(READY_TIMEOUT_MS);
        try {
            while (!ended.get()) {
                if (!ready && System.nanoTime() >= readyDeadline) {
                    finish("Gemini Live did not complete setup in time.", false);
                    return;
                }
                String message = outbound.poll(100, TimeUnit.MILLISECONDS);
                if (message == null) continue;
                synchronized (outbound) { queuedChars = Math.max(0, queuedChars - message.length()); }
                long limit = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(SEND_TIMEOUT_MS);
                // Java-WebSocket has its own unbounded queue. Keep at most one pending frame there.
                while (!ended.get() && socket.hasBufferedData() && System.nanoTime() < limit) Thread.sleep(10);
                if (ended.get()) return;
                if (!socket.isOpen() || socket.hasBufferedData()) {
                    finish("Gemini Live connection stalled while sending input.", false);
                    return;
                }
                socket.send(message);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException failure) {
            finish("Gemini Live could not send input.", false);
        }
    }

    private void receive(String message) {
        if (ended.get()) return;
        if (message.length() > MAX_MESSAGE_BYTES) {
            finish("Gemini Live returned an oversized message.", false);
            return;
        }
        try {
            JSONObject event = new JSONObject(message);
            JSONObject error = event.optJSONObject("error");
            if (error != null) {
                finish(apiReason(error), false);
                return;
            }
            if (event.has("goAway")) {
                finish("Gemini Live ended this connection. Start a new session to continue.", true);
                return;
            }
            synchronized (callbacks) {
                if (ended.get()) return;
                if (event.optJSONObject("setupComplete") != null && !ready) {
                    ready = true;
                    listener.ready();
                }
                if (!accepting()) return;
                JSONObject content = event.optJSONObject("serverContent");
                if (content != null) receiveContent(content);
                if (!accepting()) return;
                JSONObject call = event.optJSONObject("toolCall");
                if (call != null) {
                    JSONArray calls = call.getJSONArray("functionCalls");
                    if (calls.length() > 0) listener.calls(calls);
                }
                if (!accepting()) return;
                JSONObject cancellation = event.optJSONObject("toolCallCancellation");
                if (cancellation != null) {
                    JSONArray ids = cancellation.getJSONArray("ids");
                    if (ids.length() > 0) listener.cancelCalls(ids);
                }
            }
        } catch (JSONException | IllegalArgumentException malformed) {
            finish("Gemini Live returned an invalid protocol message.", false);
        } catch (RuntimeException callbackFailure) {
            finish("Gemini Live could not process the response.", false);
        }
    }

    private void receiveContent(JSONObject content) throws JSONException {
        boolean interrupted = content.optBoolean("interrupted");
        if (interrupted) listener.interrupted();
        if (!accepting()) return;
        transcript(content.optJSONObject("inputTranscription"), true);
        if (!accepting()) return;
        transcript(content.optJSONObject("outputTranscription"), false);
        if (!accepting()) return;
        JSONObject modelTurn = content.optJSONObject("modelTurn");
        JSONArray parts = modelTurn == null ? null : modelTurn.optJSONArray("parts");
        if (!interrupted && parts != null) {
            for (int i = 0; i < parts.length() && accepting(); i++) {
                JSONObject inline = parts.getJSONObject(i).optJSONObject("inlineData");
                if (inline == null) continue;
                String mime = inline.optString("mimeType").toLowerCase(Locale.ROOT);
                String[] parameters = mime.split(";");
                if (!"audio/pcm".equals(parameters[0].trim())) continue;
                for (int j = 1; j < parameters.length; j++) {
                    String parameter = parameters[j].trim();
                    if (parameter.startsWith("rate=") && !"rate=24000".equals(parameter))
                        throw new JSONException("Unexpected sample rate");
                }
                byte[] pcm = Base64.decode(inline.getString("data"), Base64.DEFAULT);
                if ((pcm.length & 1) != 0) throw new JSONException("Invalid PCM length");
                if (pcm.length > 0) listener.audio(pcm);
            }
        }
        if (accepting()) {
            if (backgroundThinking) {
                String state = content.optString("interactionStatus");
                if ("IDLE".equals(state) || (state.isEmpty() && content.optBoolean("turnComplete"))) listener.turnComplete();
                else if ("IN_PROGRESS".equals(state) && content.optBoolean("turnComplete")) listener.thinking();
            } else if (content.optBoolean("turnComplete")) listener.turnComplete();
        }
    }

    private void transcript(JSONObject transcription, boolean user) {
        if (transcription == null) return;
        String text = transcription.optString("text", "");
        if (!text.isEmpty()) listener.transcript(user, text);
    }

    // Only fixed, actionable categories cross to the UI. Server/transport exception messages can
    // include credentials, media data or arbitrary text and are never forwarded or logged.
    private static String apiReason(JSONObject error) {
        switch (error.optString("status")) {
            case "PERMISSION_DENIED": case "UNAUTHENTICATED":
                return "Gemini Live API key or model access was denied.";
            case "RESOURCE_EXHAUSTED": return "Gemini Live quota is exhausted. Try again later.";
            case "INVALID_ARGUMENT": return "Gemini Live rejected the session configuration.";
            case "NOT_FOUND": return "The selected Gemini Live model is unavailable. Refresh models in Google Gemini settings.";
            case "UNAVAILABLE": return "Gemini Live service is temporarily unavailable.";
            default: return "Gemini Live returned a service error.";
        }
    }

    private static String closeReason(int code, String reason) {
        String detail = reason == null ? "" : reason.toLowerCase(Locale.ROOT);
        if (detail.contains("quota") || detail.contains("resource_exhausted") || detail.contains("rate limit"))
            return "Gemini Live quota or rate limit was reached. Try again later.";
        if (detail.contains("api key") || detail.contains("unauthenticated") || detail.contains("permission denied"))
            return "Gemini Live API key or model access was denied.";
        if (detail.contains("model") && (detail.contains("not found") || detail.contains("not supported")))
            return "The selected Gemini Live model is unavailable. Refresh models in Google Gemini settings.";
        switch (code) {
            case 1000: case 1001: return "Gemini Live connection ended.";
            case 1008: return "Gemini Live rejected or expired the session. Check model access and start again.";
            case 1009: return "Gemini Live rejected an oversized message.";
            case 1011: return "Gemini Live service could not complete the session. Try again later.";
            default: return "Gemini Live connection was lost.";
        }
    }

    private void finish(String reason, boolean graceful) {
        final boolean connected;
        synchronized (this) {
            if (!ended.compareAndSet(false, true)) return;
            ready = false;
            connected = started;
        }
        synchronized (outbound) {
            outbound.clear();
            queuedChars = 0;
        }
        sender.interrupt();
        if (connected) {
            // A stopped user session loses its media immediately; give the socket a short chance
            // to send a normal close frame, then release even a blocked handshake or writer.
            Thread cleanup = new Thread(() -> {
                try {
                    if (graceful && socket.isOpen()) {
                        socket.close();
                        Thread.sleep(500);
                    }
                    for (int i = 0; i < 20 && socket.getSocket() == null; i++) Thread.sleep(50);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } finally {
                    forceClose();
                }
            }, "Pico-Gemini-close");
            cleanup.setDaemon(true);
            cleanup.start();
        }
        synchronized (callbacks) { listener.closed(reason); }
    }

    private void forceClose() {
        Socket network = socket.getSocket();
        if (network != null) {
            try { network.close(); } catch (IOException ignored) { }
        }
    }
}
