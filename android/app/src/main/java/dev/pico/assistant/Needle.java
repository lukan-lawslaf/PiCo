package dev.pico.assistant;

import android.content.Context;
import android.content.res.AssetManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;

/** Checks a validated timer duration with the on-device Needle 3 model. */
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

    /** Runs model inference and should be called off the UI thread. */
    public boolean proposeTimer(int seconds) {
        if (!AVAILABLE || seconds < 1 || seconds > 24 * 60 * 60) {
            return false;
        }

        byte[] response = completeTimer(assets, seconds);
        if (response == null) {
            return false;
        }

        try {
            JSONObject result = new JSONObject(new String(response, StandardCharsets.UTF_8));
            JSONArray calls = result.getJSONArray("function_calls");
            JSONObject validation = result.optJSONObject("validation");
            if (!result.optBoolean("success") || !"call".equals(result.optString("type"))
                    || calls.length() != 1 || validation == null || validation.getBoolean("negation")
                    || validation.getJSONArray("ungrounded").length() != 0) {
                return false;
            }

            JSONObject call = calls.getJSONObject(0);
            JSONObject arguments = call.getJSONObject("arguments");
            Object proposed = arguments.get("seconds");
            return "set_timer".equals(call.getString("name")) && arguments.length() == 1
                    && proposed instanceof Integer && ((Integer) proposed) == seconds;
        } catch (JSONException invalidResponse) {
            return false;
        }
    }

    private static native byte[] completeTimer(AssetManager assets, int seconds);
}
