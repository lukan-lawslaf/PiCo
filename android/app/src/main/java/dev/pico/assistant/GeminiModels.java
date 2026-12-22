package dev.pico.assistant;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Key-scoped model inventory. The list API describes methods, so use Google's model capability
 * documentation as well to exclude embedding, speech, video and unsupported tool models. */
final class GeminiModels {
    enum Purpose { SEARCH, IMAGE, LIVE }
    private static final String ENDPOINT = "https://" + GeminiSettings.HOST + "/v1beta/models?pageSize=100";
    private static final int MAX_RESPONSE = 1024 * 1024;
    private final TreeMap<String, Model> models = new TreeMap<>();

    static final class Failure extends IOException {
        final boolean canUseCached;
        Failure(String reason) { this(reason, false); }
        Failure(String reason, boolean canUseCached) { super(reason); this.canUseCached = canUseCached; }
    }

    private static final class Model {
        final String id;
        final boolean generate, bidi;
        Model(String id, boolean generate, boolean bidi) {
            this.id = id;
            this.generate = generate;
            this.bidi = bidi;
        }
    }

    static GeminiModels fromPage(JSONObject page) throws JSONException {
        GeminiModels result = new GeminiModels();
        result.addPage(page);
        return result;
    }

    private void addPage(JSONObject page) throws JSONException {
        JSONArray entries = page.optJSONArray("models");
        if (entries == null) {
            if (page.has("models") || page.has("error")) throw new JSONException("Invalid model inventory");
            return;
        }
        for (int i = 0; i < entries.length(); i++) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry == null) continue;
            String resource = entry.optString("name");
            if (!resource.startsWith("models/")) continue;
            String id = resource.substring(7);
            if (!validId(id)) continue;
            JSONArray methods = entry.optJSONArray("supportedGenerationMethods");
            if (methods == null) continue;
            boolean generate = false, bidi = false;
            for (int j = 0; j < methods.length(); j++) {
                String method = methods.optString(j);
                generate |= "generateContent".equals(method);
                bidi |= "bidiGenerateContent".equals(method) || "BidiGenerateContent".equals(method);
            }
            models.put(id, new Model(id, generate, bidi));
        }
    }

    /** Store only validated IDs and the generation-method flags, never provider error bodies or keys. */
    JSONObject toJson() throws JSONException {
        JSONArray entries = new JSONArray();
        for (Model model : models.values()) {
            JSONArray methods = new JSONArray();
            if (model.generate) methods.put("generateContent");
            if (model.bidi) methods.put("bidiGenerateContent");
            entries.put(new JSONObject().put("name", "models/" + model.id)
                    .put("supportedGenerationMethods", methods));
        }
        return new JSONObject().put("models", entries);
    }

    static boolean validId(String id) {
        return id != null && id.matches("gemini-[a-z0-9.-]{2,90}");
    }

    static boolean compatible(String id, Purpose purpose) {
        if (!validId(id)) return false;
        switch (purpose) {
            case LIVE:
                return id.matches("gemini-(live-1|4-live|3\\.8-live(-extended-thinking)?|3\\.1-flash-live-preview|2\\.5-flash-native-audio-(latest|preview(-[0-9-]+)?))");
            case IMAGE:
                return id.matches("gemini-(nano-banana-(3|2\\.1)|(3\\.1-flash(-lite)?|3-pro|2\\.5-flash)-image)(-preview(-[0-9-]+)?)?");
            case SEARCH:
                return id.matches("gemini-(4-carbon|4-neon|4-hydrogen|helium|3\\.[5678]-flash|3\\.[15]-flash-lite|3-flash|3\\.1-pro|3-pro|2\\.5-flash(-lite)?|2\\.5-pro|2\\.0-flash)(-(preview(-[0-9-]+)?|[0-9]{3}))?");
            default: return false;
        }
    }

    boolean contains(Purpose purpose, String id) {
        if (!compatible(id, purpose)) return false;
        Model model = models.get(id);
        return model != null && (purpose == Purpose.LIVE ? model.bidi : model.generate);
    }

    List<String> choices(Purpose purpose) {
        List<String> choices = new ArrayList<>();
        for (String id : models.keySet()) if (contains(purpose, id)) choices.add(id);
        return Collections.unmodifiableList(choices);
    }

    /** GET metadata only. No prompts, generation, Live connection or billing changes. */
    static GeminiModels fetch(String key) throws Failure {
        if (key == null || !key.matches("[a-zA-Z0-9_.-]{16,256}"))
            throw new Failure("Enter a valid Gemini API key.");
        GeminiModels inventory = new GeminiModels();
        String token = "";
        Set<String> seen = new HashSet<>();
        long deadline = System.nanoTime() + 30_000_000_000L;
        try {
            do {
                if (!seen.add(token) || seen.size() > 20 || System.nanoTime() >= deadline)
                    throw new Failure("Google returned an incomplete model list. Refresh and try again.", true);
                String suffix = token.isEmpty() ? "" : "&pageToken=" + URLEncoder.encode(token, "UTF-8");
                HttpsURLConnection http = (HttpsURLConnection) new URL(ENDPOINT + suffix).openConnection();
                try {
                    http.setInstanceFollowRedirects(false);
                    http.setUseCaches(false);
                    http.setConnectTimeout(10000);
                    http.setReadTimeout(10000);
                    http.setRequestMethod("GET");
                    http.setRequestProperty("x-goog-api-key", key);
                    http.setRequestProperty("Accept", "application/json");
                    int status = http.getResponseCode();
                    if (status < 200 || status >= 300) throw new Failure(httpReason(status), status == 429 || status >= 500);
                    if (http.getContentLengthLong() > MAX_RESPONSE) throw new Failure("Google's model list is too large.");
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    try (InputStream in = http.getInputStream()) {
                        byte[] buffer = new byte[8192];
                        int count;
                        while ((count = in.read(buffer)) != -1) {
                            if (count > MAX_RESPONSE - bytes.size()) throw new Failure("Google's model list is too large.");
                            if (System.nanoTime() >= deadline) throw new Failure("Google model discovery timed out. Try again.", true);
                            bytes.write(buffer, 0, count);
                        }
                    }
                    JSONObject page = new JSONObject(bytes.toString("UTF-8"));
                    inventory.addPage(page);
                    token = page.optString("nextPageToken", "");
                    if (token.length() > 4096) throw new Failure("Google returned an invalid model list.");
                } finally { http.disconnect(); }
            } while (!token.isEmpty());
            return inventory;
        } catch (Failure known) { throw known; }
        catch (JSONException invalid) { throw new Failure("Google returned an invalid model list. Refresh and try again."); }
        catch (IOException | SecurityException network) { throw new Failure("Couldn't retrieve Google's models. Check your connection and try again.", true); }
    }

    private static String httpReason(int status) {
        switch (status) {
            case 400: case 401: case 403: return "Google rejected the API key or its model access. Check the key in AI Studio.";
            case 429: return "Google limited model discovery. Wait and try again.";
            default: return "Google model discovery returned HTTP " + status + ". Refresh and try again.";
        }
    }

    static final String DEFAULT = "Default", OFF = "Off", MINIMAL = "Minimal", LOW = "Low",
            MEDIUM = "Medium", HIGH = "High", XHIGH = "Extra high", DYNAMIC = "Dynamic";

    /** Supported wire settings from https://aistudio.google.com/docs/thinking?generate-content=true
     * and https://aistudio.google.com/docs/live-api/capabilities. */
    static List<String> efforts(String model, Purpose purpose) {
        if (model == null || !compatible(model, purpose))
            return Collections.singletonList(DEFAULT);
        if (purpose == Purpose.IMAGE) {
            if (model.startsWith("gemini-nano-banana-")) return options(DEFAULT, MINIMAL, MEDIUM, HIGH);
            if (model.startsWith("gemini-3.1-flash")) return options(DEFAULT, MINIMAL, HIGH);
            return options(DEFAULT);
        }
        if (purpose == Purpose.LIVE) {
            if (model.startsWith("gemini-2.5-flash-native-audio")) return options(DEFAULT, OFF, LOW, MEDIUM, HIGH, DYNAMIC);
            if (model.equals("gemini-3.8-live")) return options(DEFAULT);
            if (model.equals("gemini-3.8-live-extended-thinking")) return options(DEFAULT, LOW, MEDIUM, HIGH);
            return options(DEFAULT, MINIMAL, LOW, MEDIUM, HIGH);
        }
        if (model.startsWith("gemini-2.5-flash-lite")) return options(DEFAULT, OFF, LOW, MEDIUM, HIGH, DYNAMIC);
        // Google's deprecated 2.5 Flash and Pro aliases now route to newer models with different thinking settings.
        if (model.startsWith("gemini-2.5-")) return options(DEFAULT);
        if (model.startsWith("gemini-2.0-")) return options(DEFAULT);
        if (model.equals("gemini-helium")) return options(DEFAULT, MINIMAL, LOW, MEDIUM, HIGH, XHIGH);
        if (model.startsWith("gemini-4-carbon") || model.startsWith("gemini-3.8-flash") || model.startsWith("gemini-3.7-flash") || model.startsWith("gemini-3.1-pro"))
            return options(DEFAULT, LOW, MEDIUM, HIGH);
        if (model.startsWith("gemini-4-")) return options(DEFAULT, LOW, MEDIUM, HIGH, XHIGH);
        if (model.startsWith("gemini-3-pro")) return options(DEFAULT, LOW, HIGH);
        return options(DEFAULT, MINIMAL, LOW, MEDIUM, HIGH);
    }

    private static List<String> options(String... values) { return Arrays.asList(values); }

    static JSONObject thinkingConfig(String model, Purpose purpose, String effort) throws JSONException {
        if (effort == null || DEFAULT.equals(effort)) return null;
        if (!efforts(model, purpose).contains(effort)) throw new IllegalArgumentException("Reasoning effort is unavailable for " + model + ".");
        boolean budget = model.startsWith("gemini-2.5-");
        if (budget) {
            int tokens;
            switch (effort) {
                case OFF: tokens = 0; break;
                case DYNAMIC: tokens = -1; break;
                case LOW: tokens = 512; break;
                case MEDIUM: tokens = 2048; break;
                default: tokens = 8192;
            }
            return new JSONObject().put("thinkingBudget", tokens);
        }
        String level = XHIGH.equals(effort) ? "XHIGH" : effort.toUpperCase(java.util.Locale.ROOT);
        return new JSONObject().put("thinkingLevel", level);
    }

    static boolean backgroundThinking(String model, String effort) {
        return "gemini-3.8-live-extended-thinking".equals(model)
                || ("gemini-4-live".equals(model) || "gemini-live-1".equals(model))
                && (LOW.equals(effort) || MEDIUM.equals(effort) || HIGH.equals(effort));
    }
}
