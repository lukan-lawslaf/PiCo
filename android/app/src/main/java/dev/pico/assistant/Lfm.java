package dev.pico.assistant;

import android.content.Context;
import android.content.res.AssetManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;

import static java.nio.charset.StandardCharsets.UTF_8;

/** A short, local conversation. The caller must run inference on the model worker. */
public final class Lfm {
    private static final String SYSTEM = "You are Pico, a helpful offline voice assistant. "
            + "Always reply in plain English, in one or two short sentences. "
            + "Answer directly. If unsure, say so. Never claim you performed an action.";
    private static boolean loaded;
    private final Context app;
    private String previous, answer;

    public Lfm(Context context) {
        app = context.getApplicationContext();
    }

    // Only Cactus tokenizer and config files need real paths. The native loader
    // reads the much larger tensors directly from the signed APK.
    private File metadata() throws IOException {
        File dir = new File(app.getNoBackupFilesDir(), "lfm2.5-350m-int4-80063cdd");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot store LFM config");
        AssetManager assets = app.getAssets();
        for (String name : assets.list("lfm")) {
            if (name.endsWith(".weights")) continue;
            File target = new File(dir, name);
            if (target.isFile()) continue;
            File temp = File.createTempFile("lfm", ".tmp", dir);
            try (InputStream data = assets.open("lfm/" + name)) {
                Files.copy(data, temp.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Files.move(temp.toPath(), target.toPath());
            } finally {
                temp.delete();
            }
        }
        return dir;
    }

    private static JSONObject message(String role, String text) throws JSONException {
        return new JSONObject().put("role", role).put("content", text);
    }

    public String reply(String question) throws IOException, JSONException {
        return respond(question,false);
    }

    String respond(String question, boolean classify) throws IOException, JSONException {
        if (question.getBytes(UTF_8).length > 320) return "Please ask a shorter question.";
        JSONArray messages = new JSONArray().put(message("system", classify
                ? SYSTEM + " For a phone action only, write ACTION: followed by one English command. "
                + "If its details are missing, write ASK: followed by one question. "
                + "For ordinary questions and conversation, answer naturally without a label."
                : SYSTEM));
        if (previous != null && previous.length() + answer.length() + question.length() <= 600) {
            messages.put(message("user", previous)).put(message("assistant", answer));
        }
        messages.put(message("user", question));
        String text = generate(messages);
        if (classify && text.matches("(?is)^(?:ACTION|ASK):.*")) return text;
        previous = question;
        answer = text;
        return text;
    }

    // Separate from chat history. None of this text is executable.
    String rewrite(String original, String hint) throws IOException, JSONException {
        String instruction = "Convert the request to one imperative English command, like 'Open Maps' or 'Set a timer for 60 seconds'. "
                + "Preserve the user's names, numbers and intent. Output one line only. Never perform actions.";
        String prompt = hint.isEmpty() ? original : "Request: " + original + "\nReference: " + hint + "\nCommand:";
        return generate(new JSONArray().put(message("system", instruction)).put(message("user", prompt)));
    }

    private String generate(JSONArray messages) throws IOException, JSONException {
        byte[] bytes;
        synchronized (Lfm.class) {
            if (!loaded) {
                System.loadLibrary("pico_lfm");
                loaded = true;
            }
            bytes = complete(app.getAssets(), metadata().getAbsolutePath(), messages.toString().getBytes(UTF_8));
        }
        if (bytes == null) throw new IOException("Cactus could not run LFM");
        JSONObject result = new JSONObject(new String(bytes, UTF_8));
        String text = result.optString("response", "").trim();
        if (!result.optBoolean("success") || result.optBoolean("cloud_handoff") || text.isEmpty()) {
            throw new IOException("No local answer");
        }
        return text;
    }

    static synchronized void release() {
        if (loaded) unload();
    }

    private static native byte[] complete(AssetManager assets, String folder, byte[] messages);
    private static native void unload();
}
