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
        final ToolCall[] steps;
        Result(ToolCall[] steps,String trace,boolean review) {
            this.steps=steps;
            this.call=steps.length==1?steps[0]:null;
            this.message=null;
            this.source="";
            this.trace=trace;
            this.chat=false;
            this.confirm=review || steps.length>1 || steps[0].args.length()==0;
        }
        final String message, trace, source;
        final boolean confirm, chat;
        Result(ToolCall call, String message, String trace, boolean confirm, boolean chat) {
            this(call,message,trace,confirm,chat,"");
        }
        Result(ToolCall call, String message, String trace, boolean confirm, boolean chat,String source) {
            this.source=source;
            this.call=call;
            this.steps=call==null?new ToolCall[0]:new ToolCall[]{call};
            this.message=message;
            this.trace=trace;
            this.confirm=confirm;
            this.chat=chat;
        }
    }

    private static String trace(Needle.Prediction p) {
        return (p.trigger.isEmpty()?"":"[rule match: "+p.trigger+"] ")+
                (p.calls==null?"[]":p.calls.toString()) +
                (p.confidence<0?"":String.format(Locale.US," %.4f",p.confidence));
    }

    private Result clarify(String raw,Lfm.ContextData context,String path) throws Exception {
        String reply=brain.respond(raw,context,true);
        return new Result(null,reply,path+" → LFM text only · no action",false,true);
    }

    private static Result limit(String path) {
        return new Result(null,"Please ask for one or two actions at a time. Nothing was run.",
                path+" → too many actions",false,false);
    }

    // A second ordering tests sensitivity to tool placement. Only a validated
    // agreement can use the higher score. Focused calls have just one schema.
    private Result verify(Needle.Prediction p,Needle.Prediction reversed,String query,String original,String rule,
                          StringBuilder path,boolean retry,int expectedCount) {
        path.append("Needle ").append(trace(p));
        if(p.overLimit) return limit(path.toString());
        ToolCall[] steps=needle.plan(p,original,rule,0);
        if(steps==null || (expectedCount>0 && steps.length!=expectedCount)) {
            path.append(" → validation failed");
            return null;
        }
        double score=p.confidence;
        if(p.trigger.isEmpty()) {
            Needle.Prediction other=reversed==null?needle.predict(query,true):reversed;
            path.append(" → reversed ").append(trace(other));
            if(other.overLimit) return limit(path.toString());
            if(!Needle.agree(steps,needle.plan(other,original,rule,0))) {
                path.append(" → disagreement");
                return null;
            }
            score=Math.max(score,other.confidence);
        }
        if(score<Needle.THRESHOLD) {
            path.append(" → below 75%");
            return null;
        }
        if(p.trigger.isEmpty()) Needle.markFullRegistryVerified();
        return new Result(steps,path+(retry?" → validated retry":" → validated"),retry || !p.safe);
    }

    Result route(String raw, Runnable onLfm) {
        if(needle==null) {
            onLfm.run();
            try {
                return new Result(null,brain.reply(raw),"Needle off → LFM chat",false,true);
            } catch(Exception | LinkageError unavailable) {
                return new Result(null,"Local chat is unavailable.","Needle off → LFM unavailable",false,false);
            }
        }
        Needle.PredictionPair predictions=needle.predictForRouting(raw);
        Needle.Prediction first=predictions.normal;
        StringBuilder trace=new StringBuilder();
        Result direct=verify(first,predictions.reversed,raw,raw,first.trigger,trace,false,0);
        if(direct!=null) return direct;
        String path=trace.toString();
        boolean veto=first.negated || ToolCall.blocked(raw);
        boolean batch=first.calls!=null && first.calls.length()>1;
        onLfm.run();
        try {
            Lfm.ContextData context=brain.context(raw);
            String intent=brain.intent(raw,context);
            path+=" → LFM "+intent;
            switch (intent) {
                case "CHAT":
                    return new Result(null,brain.reply(raw,context),path,false,true);
                case "WORK":
                    if (veto) return clarify(raw,context,path+" → veto");
                    String rewrite=brain.command(raw,context);
                    if (rewrite.isEmpty() || rewrite.contains("\n") || rewrite.length()>360)
                        return clarify(raw,context,path+" → invalid rewrite");
                    Needle.PredictionPair retried=needle.predictForRouting(rewrite);
                    Needle.Prediction second=retried.normal;
                    trace=new StringBuilder(path).append(" → ").append(rewrite).append(" → ");
                    Result retry=verify(second,retried.reversed,rewrite,raw,first.trigger,trace,true,batch?first.calls.length():0);
                    return retry==null?clarify(raw,context,trace+" → rejected"):retry;
                case "ASK":
                default:
                    return clarify(raw,context,path);
            }
        } catch (Exception | LinkageError unavailable) {
            return new Result(null,"Local inference failed. No phone action ran.",
                    path+" → LFM unavailable · "+unavailable.getClass().getSimpleName(),false,false);
        }
    }
}
