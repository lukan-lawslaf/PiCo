package dev.pico.assistant;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Iterator;
import java.util.Locale;
import java.util.regex.Pattern;

/** Validate a model-selected call. Never infer a tool or supply missing arguments. */
final class ToolCall {
    final String name, prompt;
    final JSONObject args;

    ToolCall(String name, JSONObject args) {
        this.name=name;
        this.args=args;
        this.prompt=name.replace('_',' ') + (args.length()==0 ? "" : "\n"+args.toString());
    }

    static ToolCall validate(String name, JSONObject args, JSONObject schema) {
        if (schema==null || args==null) return null;
        JSONObject properties=schema.optJSONObject("properties");
        JSONArray required=schema.optJSONArray("required");
        if (properties==null || required==null) return null;
        for (int i=0;i<required.length();i++)
            if (!args.has(required.optString(i))) return null;
        for (Iterator<String> it=args.keys();it.hasNext();) {
            String key=it.next();
            JSONObject spec=properties.optJSONObject(key);
            if (spec==null) return null;
            Object value=args.opt(key);
            switch (spec.optString("type")) {
                case "integer":
                    if (!(value instanceof Integer) || (Integer)value < spec.optInt("minimum",Integer.MIN_VALUE)
                            || (Integer)value > spec.optInt("maximum",Integer.MAX_VALUE)) return null;
                    break;
                case "string":
                    if (!(value instanceof String) || ((String)value).trim().isEmpty()) return null;
                    JSONArray options=spec.optJSONArray("enum");
                    if(options!=null) {
                        boolean found=false;
                        for(int index=0;index<options.length();index++)
                            if(value.equals(options.optString(index))) found=true;
                        if(!found) return null;
                    }
                    break;
                default: return null;
            }
        }
        // Preserve Android's value constraints after tool selection.
        if (args.has("percent") && (args.optInt("percent")<0 || args.optInt("percent")>100)) return null;
        if (args.has("seconds") && (args.optInt("seconds")<1 || args.optInt("seconds")>86400)) return null;
        if (args.has("state") && !args.optString("state").matches("(?i)on|off|toggle")) return null;
        if (args.has("time") && CancelRequest.alarmTime(args.optString("time"))==null
                && !("dismiss_alarm".equals(name) && "next".equalsIgnoreCase(args.optString("time")))) return null;
        if (args.has("when") && LocalWhen.parse(args.optString("when"),java.time.ZonedDateTime.now())==null) return null;
        return new ToolCall(name,args);
    }

    boolean argumentsIn(String original) {
        String text=original.toLowerCase(Locale.ROOT);
        for (Iterator<String> keys=args.keys(); keys.hasNext();) {
            String key=keys.next();
            String slot=String.valueOf(args.opt(key)).toLowerCase(Locale.ROOT);
            if (slot.isEmpty() || !Pattern.compile("(?<![\\p{L}\\p{N}])"+Pattern.quote(slot)+"(?![\\p{L}\\p{N}])").matcher(text).find()) return false;
        }
        return true;
    }

    // Existing negation and conditional veto is validation only. It cannot choose a tool.
    static boolean blocked(String raw) {
        return Pattern.compile("(?iu)"+".*(?:\\b(?:don't|dont|do not|never|not|mat|nahi|nahin|unless|if|instead|except|pretend|imagine)\\b|मत |नहीं ).*").matcher(raw.replace('’','\'')).matches();
    }
}
