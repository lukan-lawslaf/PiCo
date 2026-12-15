package dev.pico.assistant;

import java.util.Locale;

/** One original Needle call, at most one LFM rewrite and one Needle retry.
 * All inference runs on the model worker. This class has no device actions.
 */
final class Router {
    final Needle needle;
    final Lfm brain;
    Router(Needle needle, Lfm brain) {
        this.needle=needle;
        this.brain=brain;
    }

    static final class Result {
        final ToolCall call;
        final String message, trace;
        final boolean confirm, chat;
        Result(ToolCall call, String message, String trace, boolean confirm, boolean chat) {
            this.call=call;
            this.message=message;
            this.trace=trace;
            this.confirm=confirm;
            this.chat=chat;
        }
    }

    private static String trace(Needle.Prediction p) {
        return (p.name.isEmpty()?"[]":p.name) + (p.confidence<0?"":String.format(Locale.US," %.2f",p.confidence));
    }

    private static boolean commandLike(String raw) {
        return ToolCall.clean(raw).toLowerCase(Locale.ROOT).matches(
                "(?:(?:i need you to|i want to|please|bhai) )?(?:set|start|stop|turn|switch|wake|make|add|create|delete|remove|cancel|enable|disable|send|call|message|remind|open|launch|dial|schedule|put|save|write down|show me my)\\b.*"
                + "|.*\\b(?:lagao|kholo|karo|countdown|baje utha|yaad dila)\\b.*");
    }

    Result route(String raw, Runnable onLfm) {
        Needle.Prediction first=needle.predict(raw);
        String path="Needle " + trace(first);
        ToolCall grounded=ToolCall.evidence(raw);
        if (grounded!=null && grounded.matches(first))
            return new Result(grounded,null,path,false,false);
        if (ToolCall.blocked(ToolCall.clean(raw)) && grounded==null && (commandLike(raw)
                || !first.name.isEmpty() || raw.matches("(?i).*(timer|alarm|flashlight|volume|contact|message|note).*")))
            return new Result(null,"I didn’t change anything. Please give one direct instruction.",path,false,false);

        onLfm.run();
        String rewrite="";
        try {
            if (grounded==null && !commandLike(raw)) {
                String decision=brain.respond(raw,true);
                if (decision.matches("(?is)^ASK:.*"))
                    return new Result(null,decision.substring(4).trim(),path+" → LFM clarify",false,false);
                if (!decision.matches("(?is)^ACTION:.*"))
                    return new Result(null,decision,path+" → LFM chat",false,true);
                rewrite=decision.substring(7).trim();
            } else {
                rewrite=brain.rewrite(raw,grounded==null?"":grounded.prompt).trim();
            }
            rewrite=rewrite.replaceFirst("(?i)^(command|rewrite|action):\\s*","").replaceAll("^\"|\"$","");
            path+=" → LFM";
        } catch (Exception | LinkageError unavailable) {
            path+=" → LFM unavailable";
            if (grounded==null) return new Result(null,"I couldn’t generate a local reply.",path,false,false);
        }
        if (grounded!=null && grounded.name.isEmpty())
            return new Result(null,grounded.prompt,path+" → clarify",false,false);
        if (rewrite.isEmpty() || rewrite.length()>360 || rewrite.contains("\n") || (rewrite.endsWith("?") && !rewrite.matches("(?i)^(?:what|how much time).*"))) {
            if (grounded==null)
                return new Result(null,"Please specify one action and its details.",path+" → clarify",false,false);
            // Untrusted output cannot supply values. Ask about the original action only.
            return new Result(grounded,null,path+" → confirm",true,false);
        }
        Needle.Prediction second=needle.predict(rewrite,grounded==null?"":grounded.name);
        path+=" → Needle "+trace(second);
        if (grounded!=null) {
            // Both model outputs are untrusted. The original user's slots always win.
            boolean verified=grounded.matches(second);
            return new Result(grounded,null,path+(verified?"":" → confirm"),!verified,false);
        }
        // A paraphrase outside the original grammar requires explicit review.
        // Never let an inferred recipient, value or time silently execute.
        ToolCall suggested=ToolCall.evidence(rewrite);
        if (suggested!=null && suggested.matches(second) && !ToolCall.blocked(raw)
                && !raw.matches("(?i).*\\b(and then|then|aur|and|or)\\b.*")
                && suggested.argumentsIn(raw))
            return new Result(suggested,null,path+" → confirm",true,false);
        return new Result(null,"I’m unsure. Please give one action with its details.",path+" → clarify",false,false);
    }
}
