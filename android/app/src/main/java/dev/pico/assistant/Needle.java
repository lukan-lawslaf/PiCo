package dev.pico.assistant;

import android.content.Context;
import android.content.res.AssetManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Runs the original user query against the packaged tool registry. */
public final class Needle {
    private static final boolean AVAILABLE = loadLibrary();
    private final AssetManager assets;

    public Needle(Context context) {
        assets = context.getApplicationContext().getAssets();
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    private static boolean loadLibrary() {
        try {
            System.loadLibrary("pico_needle");
            return true;
        } catch (UnsatisfiedLinkError unavailable) {
            return false;
        }
    }

    static final double THRESHOLD = 0.70;

    static final class Prediction {
        final String name;
        final JSONObject args;
        final double confidence;
        final boolean safe;

        Prediction(JSONObject result) {
            JSONArray calls = result.optJSONArray("function_calls");
            JSONObject call = calls != null && calls.length() == 1 ? calls.optJSONObject(0) : null;
            name = call == null ? "" : call.optString("name", "");
            args = call == null ? null : call.optJSONObject("arguments");
            confidence = result.optDouble("confidence", -1);
            JSONObject check = result.optJSONObject("validation");
            JSONArray ungrounded = check == null ? null : check.optJSONArray("ungrounded");
            safe = result.optBoolean("success") && "call".equals(result.optString("type"))
                    && args != null && ungrounded != null && ungrounded.length() == 0
                    && !check.optBoolean("negation", true) && confidence >= THRESHOLD && confidence <= 1;
        }
    }

    // The first pass always sees every schema. For the single retry a
    // verified intent can narrow the alternatives to the relevant family.
    private static final Map<String,byte[]> schemas = new HashMap<>();
    private static synchronized byte[] schema(AssetManager assets, String focus) throws IOException, JSONException {
        if (schemas.isEmpty()) {
            byte[] raw;
            try (InputStream stream=assets.open("tools.json");
                 ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buf=new byte[4096];
                int n;
                while ((n=stream.read(buf))!=-1) out.write(buf,0,n);
                raw=out.toByteArray();
            }
            JSONArray all=new JSONArray(new String(raw,StandardCharsets.UTF_8));
            Map<String,JSONArray> groups=new HashMap<>();
            Map<String,String> families=new HashMap<>();
            for (int i=0;i<all.length();i++) {
                JSONObject tool=all.getJSONObject(i);
                String family=tool.getString("family");
                tool.remove("family");
                if (!groups.containsKey(family)) groups.put(family,new JSONArray());
                groups.get(family).put(tool);
                families.put(tool.getString("name"),family);
            }
            schemas.put("",all.toString().getBytes(StandardCharsets.UTF_8));
            for (String key:families.keySet())
                schemas.put(key,groups.get(families.get(key)).toString().getBytes(StandardCharsets.UTF_8));
        }
        return schemas.containsKey(focus) ? schemas.get(focus) : schemas.get("");
    }

    Prediction predict(String query) { return predict(query,""); }

    Prediction predict(String query, String focus) {
        if (AVAILABLE) {
            try {
                byte[] raw = infer(assets, query.getBytes(StandardCharsets.UTF_8),schema(assets,focus));
                if (raw != null) return new Prediction(new JSONObject(new String(raw, StandardCharsets.UTF_8)));
            } catch (LinkageError | JSONException | IOException | RuntimeException unavailable) {
                // Empty predictions never authorize actions.
            }
        }
        return new Prediction(new JSONObject());
    }

    /** Diagnostic used by the on-device smoke test. */
    public boolean proposeTimer(int seconds) {
        Prediction p = predict("Set a timer for " + seconds + " seconds.");
        return p.safe && "set_timer".equals(p.name) && p.args.optInt("seconds") == seconds;
    }

    private static native byte[] infer(AssetManager assets, byte[] query, byte[] schema);
}
