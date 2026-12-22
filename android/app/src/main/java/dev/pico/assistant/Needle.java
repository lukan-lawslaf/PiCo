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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;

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

    static final int MAX_ACTIONS=2;
    static final double THRESHOLD = 0.75;
    private static final ExecutorService reverseWorker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Pico-Needle-reverse");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile boolean verifiedFullRegistry;

    static final class Prediction {
        final String name;
        final JSONObject args;
        final double confidence;
        final boolean safe, negated, complete, overLimit;
        final JSONArray calls;
        final String trigger;

        Prediction(JSONObject result) {
            this(result,"");
        }

        Prediction(JSONObject result,String trigger) {
            this.trigger=trigger;
            calls = result.optJSONArray("function_calls");
            JSONObject call = calls != null && calls.length() == 1 ? calls.optJSONObject(0) : null;
            name = call == null ? "" : call.optString("name", "");
            args = call == null ? null : call.optJSONObject("arguments");
            confidence = result.opt("confidence") instanceof Number ? result.optDouble("confidence", -1) : -1;
            JSONObject check = result.optJSONObject("validation");
            JSONArray ungrounded = check == null ? null : check.optJSONArray("ungrounded");
            negated = check != null && check.optBoolean("negation");
            JSONArray suppressed=result.optJSONArray("suppressed_calls");
            overLimit=(calls==null?0:calls.length()) + (suppressed==null?0:suppressed.length()) > MAX_ACTIONS;
            complete = !overLimit && Boolean.TRUE.equals(result.opt("success")) && "call".equals(result.optString("type"))
                    && calls!=null && calls.length()>0 && (suppressed==null || suppressed.length()==0)
                    && ungrounded != null && ungrounded.length() == 0
                    && Boolean.FALSE.equals(check.opt("negation")) && confidence >= 0 && confidence <= 1;
            safe=complete && confidence>=THRESHOLD;
        }
    }

    static final class PredictionPair {
        final Prediction normal, reversed;

        PredictionPair(Prediction normal, Prediction reversed) {
            this.normal = normal;
            this.reversed = reversed;
        }
    }

    static void markFullRegistryVerified() {
        verifiedFullRegistry = true;
    }

    PredictionPair predictForRouting(String query) {
        if (!verifiedFullRegistry || !matchedTrigger(query).isEmpty())
            return new PredictionPair(predict(query), null);
        return predictPair(query);
    }

    /** Diagnostic and warm-path pair. Focused commands need only the normal prediction. */
    PredictionPair predictPair(String query) {
        try { schema(assets, query); }
        catch (IOException | JSONException | RuntimeException unavailable) {
            return new PredictionPair(predict(query), null);
        }
        if (!matchedTrigger(query).isEmpty()) return new PredictionPair(predict(query), null);

        Future<Prediction> reverse = reverseWorker.submit(() -> predict(query, true));
        Prediction normal;
        try {
            normal = predict(query);
        } catch (RuntimeException | Error failure) {
            await(reverse); // Do not leave native inference running alongside unrelated work.
            throw failure;
        }
        return new PredictionPair(normal, await(reverse));
    }

    private static Prediction await(Future<Prediction> reverse) {
        boolean interrupted = false;
        try {
            for (;;) {
                try { return reverse.get(); }
                catch (InterruptedException waiting) { interrupted = true; }
                catch (ExecutionException failure) {
                    Throwable cause = failure.getCause();
                    if (cause instanceof Error) throw (Error) cause;
                    if (cause instanceof RuntimeException) throw (RuntimeException) cause;
                    throw new IllegalStateException("Reverse prediction failed.", cause);
                }
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    // Two user-approved shortcuts. They restrict tool choice, never supply arguments.
    private static final Map<Pattern,String> triggers = new java.util.LinkedHashMap<>();
    private static final Map<String,byte[]> focused = new HashMap<>();
    static synchronized String matchedTrigger(String query) {
        for (Map.Entry<Pattern,String> rule:triggers.entrySet())
            if (rule.getKey().matcher(query).find()) return rule.getValue();
        return "";
    }

    // The same rule check applies on each history-free pass. Only the ORIGINAL
    // request can authorize a launch/dial. Rewrites cannot expand that scope.
    static synchronized boolean allowed(String name,String originalMatch) {
        return originalMatch.isEmpty() ? !focused.containsKey(name) : name.equals(originalMatch);
    }

    private static final Map<String,JSONObject> parameters = new HashMap<>();
    private static byte[] registry, reversed;
    private static synchronized byte[] schema(AssetManager assets, String query) throws IOException, JSONException {
        if (registry==null) {
            byte[] raw;
            try (InputStream stream=assets.open("tools.json");
                 ByteArrayOutputStream out=new ByteArrayOutputStream()) {
                byte[] buf=new byte[4096];
                int n;
                while ((n=stream.read(buf))!=-1) out.write(buf,0,n);
                raw=out.toByteArray();
            }
            JSONArray all=new JSONArray(new String(raw,StandardCharsets.UTF_8));
            for (int i=0;i<all.length();i++) {
                JSONObject tool=all.getJSONObject(i);
                tool.remove("family");
                JSONArray patterns=tool.optJSONArray("triggers");
                tool.remove("triggers"); // Only the two explicit Java shortcuts use them.
                if (patterns!=null && patterns.length()>0) {
                    String name=tool.getString("name");
                    if (!name.equals("open_app") && !name.equals("dial_contact"))
                        throw new JSONException("Unapproved trigger for "+name);
                    focused.put(name,new JSONArray().put(tool).toString().getBytes(StandardCharsets.UTF_8));
                }
                if (patterns!=null) for(int j=0;j<patterns.length();j++) {
                    triggers.put(Pattern.compile(patterns.getString(j),Pattern.CASE_INSENSITIVE),tool.getString("name"));
                }
                parameters.put(tool.getString("name"), tool.getJSONObject("parameters"));
            }
            JSONArray other=new JSONArray();
            for(int i=all.length()-1;i>=0;i--) other.put(all.get(i));
            reversed=other.toString().getBytes(StandardCharsets.UTF_8);
            registry=all.toString().getBytes(StandardCharsets.UTF_8);
        }
        byte[] chosen=focused.get(matchedTrigger(query));
        return chosen==null ? registry : chosen;
    }

    // Validate the entire array before handing any action to Android. The engine
    // reports one confidence for the whole response, not one per action.
    ToolCall[] plan(Prediction p,String original,String originalRule,double threshold) {
        if (!p.complete || p.confidence<threshold || ToolCall.blocked(original)) return null;
        ToolCall[] steps=new ToolCall[p.calls.length()];
        for(int i=0;i<steps.length;i++) {
            JSONObject call=p.calls.optJSONObject(i);
            if(call==null) return null;
            String name=call.optString("name","");
            ToolCall step=ToolCall.validate(name,call.optJSONObject("arguments"),parameters.get(name));
            if(step==null || !step.argumentsIn(original)) return null;
            // Raw probes omit the focused single-command gate. Unfocused batches
            // always have a manual preview, including launches and contact actions.
            if(originalRule!=null && (steps.length==1 || !originalRule.isEmpty()) && !allowed(name,originalRule))
                return null;
            steps[i]=step;
        }
        return steps;
    }

    boolean checkRaw(JSONObject raw,String query) {
        return plan(new Prediction(raw),query,null,0)!=null;
    }

    ToolCall validate(Prediction p) {
        if (!p.safe) return null;
        return ToolCall.validate(p.name, p.args, parameters.get(p.name));
    }

    static boolean agree(ToolCall[] first,ToolCall[] other) {
        if(first==null || other==null || first.length!=other.length) return false;
        for(int i=0;i<first.length;i++) {
            ToolCall a=first[i], b=other[i];
            if(!a.name.equals(b.name) || a.args.length()!=b.args.length()) return false;
            for(java.util.Iterator<String> keys=a.args.keys();keys.hasNext();) {
                String key=keys.next();
                Object x=a.args.opt(key), y=b.args.opt(key);
                if(x instanceof String && y instanceof String) {
                    if(!((String)x).equalsIgnoreCase((String)y)) return false;
                } else if(!x.equals(y)) return false;
            }
        }
        return true;
    }

    Prediction predict(String query) { return predict(query,false); }

    Prediction predict(String query,boolean reverse) {
        if (AVAILABLE) {
            try {
                byte[] selected=schema(assets,query);
                byte[] text=query.getBytes(StandardCharsets.UTF_8);
                byte[] raw;
                if(reverse && selected==registry) {
                    System.loadLibrary("pico_reverse");
                    raw=inferReversed(assets,text,reversed);
                } else raw=infer(assets,text,selected);
                if (raw != null) return new Prediction(new JSONObject(new String(raw, StandardCharsets.UTF_8)),matchedTrigger(query));
            } catch (LinkageError | JSONException | IOException | RuntimeException unavailable) {
                // Empty predictions never authorize actions.
            }
        }
        return new Prediction(new JSONObject(),matchedTrigger(query));
    }

    /** Diagnostic used by the on-device smoke test. */
    public boolean proposeTimer(int seconds) {
        Prediction p = predict("Set a timer for " + seconds + " seconds.");
        return p.safe && "set_timer".equals(p.name) && p.args.optInt("seconds") == seconds;
    }

    private static native byte[] infer(AssetManager assets, byte[] query, byte[] schema);
    private static native byte[] inferReversed(AssetManager assets, byte[] query, byte[] schema);
}
