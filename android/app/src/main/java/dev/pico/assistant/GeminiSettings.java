package dev.pico.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

/** Google's key can never be routed to the configurable chat endpoint. */
final class GeminiSettings {
    private static final String ALIAS="pico.gemini.v1";
    private static final Object WRITE_LOCK = new Object();
    static final String HOST="generativelanguage.googleapis.com";
    static final String DEFAULT_MODEL="gemini-4-live";
    private final SharedPreferences prefs;
    GeminiSettings(Context context) {
        prefs=context.getSharedPreferences("gemini",Context.MODE_PRIVATE);
    }
    boolean saved() { return prefs.contains("ciphertext"); }
    String model() { return prefs.getString("model",DEFAULT_MODEL); }
    String liveEffort() { return prefs.getString("liveEffort", GeminiModels.DEFAULT); }
    String searchModel() { return prefs.getString("searchModel", GoogleStudio.SEARCH_MODEL); }
    String searchEffort() { return prefs.getString("searchEffort", GeminiModels.DEFAULT); }
    String imageEffort() { return prefs.getString("imageEffort", GeminiModels.DEFAULT); }
    String imageModel() { return prefs.getString("imageModel", GoogleStudio.IMAGE_MODEL); }

    GeminiModels catalog() {
        if (!saved() || !prefs.contains("catalog")) return null;
        try { return GeminiModels.fromPage(new JSONObject(prefs.getString("catalog", ""))); }
        catch (Exception invalid) { return null; }
    }

    boolean modelVerified() {
        GeminiModels models = catalog();
        return models != null && models.contains(GeminiModels.Purpose.LIVE, model());
    }

    void save(String key,String model) throws Exception {
        if(!GeminiModels.validId(model)) throw new IllegalArgumentException("Invalid Live model ID.");
        synchronized (WRITE_LOCK) {
            SharedPreferences.Editor edit = prefs.edit().putString("model", model);
            if (!model.equals(model())) edit.remove("liveEffort");
            if (!key.isEmpty()) edit.remove("catalog");
            writeKey(edit, key);
            commit(edit);
        }
    }

    void saveVerified(String key, GeminiModels models, String live, String liveEffort,
                      String search, String searchEffort, String image, String imageEffort) throws Exception {
        if (models == null) throw new IllegalArgumentException("Verify Google's model list first.");
        validate(models, GeminiModels.Purpose.LIVE, live, liveEffort);
        validate(models, GeminiModels.Purpose.SEARCH, search, searchEffort);
        validate(models, GeminiModels.Purpose.IMAGE, image, imageEffort);
        synchronized (WRITE_LOCK) {
            SharedPreferences.Editor edit = prefs.edit().putString("model", live).putString("liveEffort", liveEffort)
                    .putString("searchModel", search).putString("searchEffort", searchEffort).putString("imageModel", image).putString("imageEffort", imageEffort)
                    .putString("catalog", models.toJson().toString());
            writeKey(edit, key);
            commit(edit);
        }
    }

    private static void validate(GeminiModels models, GeminiModels.Purpose purpose, String model, String effort) {
        if (!model.isEmpty() && !models.contains(purpose, model)) throw new IllegalArgumentException("Select a listed Gemini model.");
        if (!GeminiModels.efforts(model, purpose).contains(effort)) throw new IllegalArgumentException("Choose a supported reasoning effort.");
    }

    /** Refresh metadata for the exact saved key. Ignore results from any superseded credentials. */
    void cacheModels(String checkedKey, GeminiModels models) throws Exception {
        synchronized (WRITE_LOCK) {
            if (!checkedKey.equals(key())) throw new java.io.IOException("Gemini key changed. Refresh models and try again.");
            commit(prefs.edit().putString("catalog", models.toJson().toString()));
        }
    }

    void saveStudio(GeminiModels.Purpose purpose, String model, String effort) throws Exception {
        synchronized (WRITE_LOCK) {
            GeminiModels models = catalog();
            if (model.isEmpty() || models == null) throw new IllegalArgumentException("Refresh Google's model list first.");
            validate(models, purpose, model, effort);
            SharedPreferences.Editor edit = prefs.edit();
            if (purpose == GeminiModels.Purpose.SEARCH) edit.putString("searchModel", model).putString("searchEffort", effort);
            else if (purpose == GeminiModels.Purpose.IMAGE) edit.putString("imageModel", model).putString("imageEffort", effort);
            else throw new IllegalArgumentException("Unknown Studio feature.");
            commit(edit);
        }
    }

    // Do not offer a rejected default again on the next request, even if models.list still names it.
    void rejected(String checkedKey, GeminiModels.Purpose purpose, String model) {
        synchronized (WRITE_LOCK) {
            try {
                if (!saved() || !checkedKey.equals(key())) return;
                if (purpose == GeminiModels.Purpose.SEARCH && model.equals(searchModel()))
                    prefs.edit().putString("searchModel", "").remove("searchEffort").apply();
                if (purpose == GeminiModels.Purpose.IMAGE && model.equals(imageModel()))
                    prefs.edit().putString("imageModel", "").remove("imageEffort").apply();
            } catch (Exception ignored) { /* Changing credentials must not mask the original failure. */ }
        }
    }

    private void writeKey(SharedPreferences.Editor edit, String key) throws Exception {
        if(key.isEmpty() && !saved()) throw new IllegalArgumentException("Enter your Gemini API key.");
        if(!key.isEmpty()) {
            if(!key.matches("[a-zA-Z0-9_.-]{16,256}")) throw new IllegalArgumentException("Invalid Google API key format.");
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,CloudSettings.secret(ALIAS,true));
            cipher.updateAAD(HOST.getBytes(StandardCharsets.US_ASCII));
            edit.putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP))
                .putString("ciphertext",Base64.encodeToString(cipher.doFinal(key.getBytes(StandardCharsets.US_ASCII)),Base64.NO_WRAP));
        }
    }

    private static void commit(SharedPreferences.Editor edit) throws java.io.IOException {
        if(!edit.commit()) throw new java.io.IOException("Could not save Gemini settings.");
    }
    String key() throws Exception {
        if(!saved()) throw new IllegalStateException("Set your Gemini key first.");
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,CloudSettings.secret(ALIAS,false),
                new GCMParameterSpec(128,Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP)));
        c.updateAAD(HOST.getBytes(StandardCharsets.US_ASCII));
        return new String(c.doFinal(Base64.decode(prefs.getString("ciphertext",""),Base64.NO_WRAP)),StandardCharsets.US_ASCII);
    }
    void clear() throws Exception {
        synchronized (WRITE_LOCK) {
            commit(prefs.edit().clear());
            CloudSettings.removeSecret(ALIAS);
        }
    }
}
