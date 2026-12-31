package dev.pico.assistant;

import java.util.HashSet;
import org.json.*;

/** Main-thread ledger. IDs live for the session, mutations and budget for one turn. */
final class LiveCalls {
    private final HashSet<String> ids=new HashSet<>(), changes=new HashSet<>();
    private int used;
    private boolean operating,rowOpened;

    void finishTurn() { used=0; changes.clear(); operating=false;rowOpened=false; }

    private boolean responseEnded;
    // Gemini can close multiple response segments before the next user speaks.
    // Output, interruptions and tool responses alone cannot authorize another mutation.
    void outputEnded(){responseEnded=true;}
    void inputStarted(){
        if(responseEnded){finishTurn();responseEnded=false;}
    }

    private static String effect(ToolCall step){
        switch(step.name){
            case "open_app":return "app:"+step.args.optString("app").trim().toLowerCase(java.util.Locale.ROOT);
            case "set_alarm":return "alarm:"+CancelRequest.alarmTime(step.args.optString("time"));
            case "open_settings":return "settings:"+PhoneTools.settingsAction(step.args.optString("section"));
            case "control_music":
                String action=step.args.optString("action");
                return "transport:"+("skip".equals(action)?"next":action);
            default:return CloudClient.fingerprint(step);
        }
    }

    static final class Batch {
        final JSONArray raw;
        final ToolCall[] steps;
        final String error;
        boolean screen;
        Batch(JSONArray raw,ToolCall[] steps,String error) {
            this.raw=raw;this.steps=steps;this.error=error;
        }
        // Both actions were requested by the model. Android can perform both with
        // one targeted intent, without foregrounding the player before dispatch.
        boolean opensPlayer(){return DeviceStep.opensPlayer(steps);}
    }

    Batch accept(CloudTools registry,JSONArray calls,boolean enabled,boolean pending) {
        String reason=!enabled?"Phone actions are unavailable. Do not retry.":
                pending?"Another action is awaiting review. Wait for its result.":
                rowOpened?"WhatsApp navigation ended. Wait for a new request.":
                calls.length()>CloudTools.LIMIT-used?"Six calls per turn. Wait for the next user request.":null;
        if(reason!=null) return new Batch(calls,null,reason);
        ToolCall[] steps=new ToolCall[calls.length()];
        HashSet<String> proposed=new HashSet<>();
        for(int i=0;i<steps.length;i++){
            JSONObject raw=calls.optJSONObject(i);
            if(raw==null || !(raw.opt("id") instanceof String) || !(raw.opt("name") instanceof String))
                return new Batch(calls,null,"Missing action ID or name.");
            String name=raw.optString("name"), id=raw.optString("id");
            if(id.isEmpty() || id.length()>256 || ids.size()>=1024 || !ids.add(id))
                return new Batch(calls,null,"Invalid or repeated action ID. Do not repeat the action.");
            JSONObject args=raw.has("args")?raw.optJSONObject("args"):new JSONObject();
            ToolCall step=null;
            try {
                if("set_live_output".equals(name))step=ToolCall.validate(name,args,CloudTools.outputSchema());
                else if(DeviceStep.liveSupported(name))step=registry.validate(name,args);
            } catch(JSONException invalid) {
                return new Batch(calls,null,"Invalid action arguments. Ask for clarification.");
            }
            if(step==null) return new Batch(calls,null,"Unsupported action or invalid arguments. Ask for clarification.");
            boolean player=calls.length()==1 && registry.musicScreen(step);
            if(OperatorScreen.tool(name) || player){
                if(calls.length()!=1 || (operating && (player || ChatRows.TOOL.equals(name))) ||
                        (!operating && (used!=0 || (!player && !OperatorScreen.first(name)))))
                    return new Batch(calls,null,"Inspect the app first. One screen call at a time.");
            } else if(operating)return new Batch(calls,null,"Screen tasks cannot call other tools.");
            if(DeviceStep.kind(name)!=DeviceStep.READ) {
                String key=effect(step);
                if(changes.contains(key) || !proposed.add(key))
                    return new Batch(calls,null,"Repeated change blocked. Do not retry.");
            }
            steps[i]=step;
        }
        Batch batch=new Batch(calls,steps,null);
        if(!batch.opensPlayer() && !DeviceStep.musicThenApp(steps))for(int i=0;i<steps.length-1;i++)
            if(DeviceStep.kind(steps[i].name)==DeviceStep.HANDOFF)
                return new Batch(calls,null,"Nothing ran. Use one app handoff, last. Check for conflicting app names.");
        used+=steps.length;
        operating=steps.length==1 && (OperatorScreen.tool(steps[0].name) || registry.musicScreen(steps[0]));
        batch.screen=operating;
        rowOpened=operating && ChatRows.TOOL.equals(steps[0].name);
        changes.addAll(proposed);
        return batch;
    }

    static JSONArray interrupted(JSONArray calls,JSONArray completed){
        int index=completed.length();
        for(int i=index;i<calls.length();i++){
            JSONArray one=errors(new JSONArray().put(calls.opt(i)),i==index?
                    "Interrupted. Outcome unknown. Do not repeat.":"Skipped after an interruption.");
            if(one.length()>0)completed.put(one.opt(0));
        }
        return completed;
    }

    static JSONArray errors(JSONArray calls,String reason) {
        JSONArray out=new JSONArray();
        for(int i=0;i<calls.length() && i<128;i++) {
            JSONObject raw=calls.optJSONObject(i);
            if(raw==null)continue;
            String id=raw.optString("id",""),name=raw.optString("name","");
            if(id.isEmpty() || id.length()>256 || name.isEmpty() || name.length()>128)continue;
            try {
                out.put(new JSONObject().put("id",id).put("name",name)
                        .put("response",new JSONObject().put("error",reason)));
            } catch(JSONException impossible) {throw new AssertionError(impossible);}
        }
        return out;
    }
}
