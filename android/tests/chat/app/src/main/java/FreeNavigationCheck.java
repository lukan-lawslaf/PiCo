package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import java.lang.reflect.*;
import java.util.function.Consumer;
import org.json.*;

/** Optional free-model check. No activity, screen, history, action executor, search service or speech. */
final class FreeNavigationCheck {
    private static final String BASE="https://openrouter.ai/api/v1", MODEL="nvidia/nemotron-3.5-super-vl:free";
    private final Context c;
    private final Class<?> cloud;
    private final String key,effort;
    private final Bundle report;

    FreeNavigationCheck(Instrumentation test,Bundle report)throws Exception{
        this.report=report;
        c=test.getTargetContext();
        ClassLoader loader=c.getClassLoader();
        cloud=loader.loadClass("dev.pico.assistant.CloudClient");
        Class<?> settings=loader.loadClass("dev.pico.assistant.CloudSettings");
        Constructor<?> ctor=settings.getDeclaredConstructor(Context.class);
        ctor.setAccessible(true);
        Object config=ctor.newInstance(c);
        if(!BASE.equals(RouteCheck.field(config,"base")) || !MODEL.equals(RouteCheck.field(config,"model"))
                || !(Boolean)RouteCheck.field(config,"enabled"))throw new AssertionError("Requires enabled free Nemotron preset");
        key=(String)RouteCheck.method(settings,"key").invoke(config);
        effort=(String)RouteCheck.field(config,"effort");
        if(key==null || key.isEmpty())throw new AssertionError("No provider key");
    }
    private boolean ask(String name,String prompt,String expected)throws Exception{
        Constructor<?> ctor=cloud.getDeclaredConstructor(Context.class,String.class,String.class,
                boolean.class,boolean.class,String.class);
        ctor.setAccessible(true);
        Object client=ctor.newInstance(c,BASE,MODEL,true,false,effort);
        if("row".equals(name)){
            RouteCheck.method(cloud,"rememberHandoff",String.class,String.class)
                    .invoke(client,"Open WhatsApp for me.","Opening WhatsApp.");
        }
        if("context".equals(name))RouteCheck.method(cloud,"rememberFailure",String.class,String.class)
                .invoke(client,"Play Copper Night in YT Music and then open WhatsApp","Decider could not confirm that the proposed actions matched your request.\n1. play music\n    query · Copper Night\n    app · YouTube Music\n\n2. open app\n    app · WhatsApp\n No phone actions ran.");
        int[] previews={0};
        RouteCheck.method(cloud,"previews",Consumer.class).invoke(client,(Consumer<String>)s->{if(!s.isEmpty())previews[0]++;});
        JSONObject body=(JSONObject)RouteCheck.method(cloud,"request",String.class,boolean.class,JSONArray.class,String.class)
                .invoke(client,prompt,false,null,"text");
        if("row".equals(name)){
            Class<?> app=c.getClassLoader().loadClass("dev.pico.assistant.OperatorApps");
            report.putBoolean("position_configured",(Boolean)RouteCheck.method(app,"rowsConfigured",Context.class).invoke(null,c));
            // Android suspends the bound service during instrumentation. Exercise the declaration
            // with a synthetic list context only. No accessibility session or executor is created.
            if(!body.getJSONArray("tools").toString().contains("\"name\":\"open_whatsapp_row\"")){
                Object book=RouteCheck.field(client,"book");
                Class<?> tools=book.getClass();
                JSONObject fn=(JSONObject)RouteCheck.method(tools,"rowDefinition").invoke(null);
                RouteCheck.method(tools,"add",JSONObject.class).invoke(book,fn);
                body.getJSONArray("tools").put(new JSONObject().put("type","function").put("function",fn));
                JSONObject instructions=body.getJSONArray("messages").getJSONObject(0);
                instructions.put("content",instructions.getString("content")+" "+RouteCheck.method(tools,"rowInstructions").invoke(null));
                report.putBoolean("synthetic_row_declaration",true);
            }
        }
        if(expected!=null && !body.getJSONArray("tools").toString().contains("\"name\":\""+expected+"\"")){
            report.putString(name,"unavailable in instrumentation");
            return false;
        }
        long start=SystemClock.elapsedRealtime();
        JSONObject response;
        try{
            // Stop at transport + validation. Never follow a tool request, even a web query.
            response=(JSONObject)RouteCheck.method(cloud,"post",String.class,String.class,JSONObject.class,String.class)
                    .invoke(client,"/chat/completions",key,body,"Synthetic check");
        }catch(InvocationTargetException e){
            Throwable cause=e.getCause();
            String kind=cause.getClass().getSimpleName();
            report.putString(name,"Failure".equals(kind)?cause.getMessage():kind);
            return false;
        }
        report.putLong(name+"_ms",SystemClock.elapsedRealtime()-start);
        JSONObject msg=response.getJSONArray("choices").getJSONObject(0).getJSONObject("message");
        JSONArray calls=msg.optJSONArray("tool_calls");
        if(calls==null || calls.length()==0){
            if("context".equals(name)){
                boolean recalled=msg.optString("content","").toLowerCase(java.util.Locale.ROOT).contains("decider");
                report.putBoolean("recalled_decider",recalled);
                if(!recalled)report.putString("synthetic_followup",msg.optString("content","").replaceAll("\\s+"," ").substring(0,Math.min(320,msg.optString("content","").replaceAll("\\s+"," ").length())));
                return recalled;
            }
            boolean phrase=msg.optString("content","").toLowerCase(java.util.Locale.ROOT).contains("copper comet");
            report.putInt(name+"_previews",previews[0]);
            report.putString(name,phrase?"matched synthetic phrase":"text response");
            return expected==null && phrase && previews[0]>0;
        }
        Object[] steps=(Object[])RouteCheck.method(cloud,"validate",JSONArray.class,String.class).invoke(client,calls,prompt);
        if("ordered".equals(name) && steps!=null && steps.length==2){
            JSONObject args=(JSONObject)RouteCheck.field(steps[0],"args");
            String player=args.optString("app");
            boolean valid="play_music".equals(RouteCheck.field(steps[0],"name")) && "open_app".equals(RouteCheck.field(steps[1],"name"))
                    && ("YouTube Music".equalsIgnoreCase(player)||"YT Music".equalsIgnoreCase(player))
                    && args.optString("query").equalsIgnoreCase("Copper Night")
                    && ((JSONObject)RouteCheck.field(steps[1],"args")).optString("app").equalsIgnoreCase("WhatsApp");
            report.putBoolean("ordered_tools",valid);
            if(valid){
                Class<?> tools=steps.getClass();
                boolean approved=(Boolean)RouteCheck.method(cloud,"approved",String.class,tools,String.class,JSONArray.class)
                        .invoke(client,prompt,steps,key,null);
                report.putBoolean("decider_allowed",approved);
                return approved;
            }
            return false;
        }
        if(steps==null || steps.length!=1){
            report.putString(name,steps==null?"invalid function":"multiple functions");return false;
        }
        String actual=(String)RouteCheck.field(steps[0],"name");
        JSONObject args=(JSONObject)RouteCheck.field(steps[0],"args");
        if("ordered".equals(name)){report.putString(name,"single "+actual);return false;}
        boolean valid=actual.equals(expected);
        if("spotify".equals(name))valid&=args.optString("app").equalsIgnoreCase("Spotify") && args.optString("query").equalsIgnoreCase("Copper Night");
        if("browser".equals(name))valid&="Chrome".equals(args.optString("browser")) && "latest watches".equalsIgnoreCase(args.optString("query"));
        if("draft".equals(name))valid&="Alex".equalsIgnoreCase(args.optString("contact")) && "hello".equalsIgnoreCase(args.optString("text"));
        if("row".equals(name))valid&=args.optInt("position")==1;
        if("music".equals(name))valid&=args.optString("query").equalsIgnoreCase("Copper Night");
        report.putString(name,actual+(valid?" · validated":" · mismatch"));
        return valid;
    }
    void run(String mode)throws Exception{
        Class<?> op=c.getClassLoader().loadClass("dev.pico.assistant.PhoneOperator");
        Method connected=RouteCheck.method(op,"connected");
        if("all".equals(mode)||"row".equals(mode)){
            for(int i=0;i<16 && !(Boolean)connected.invoke(null);i++)SystemClock.sleep(250);
            report.putBoolean("service_bound",(Boolean)connected.invoke(null));
        }
        int passed=0,n=0;
        String[][] checks={
                {"stream","Reply with just the words Copper Comet.",null},
                {"reels","Would you like open Instagram and play me a reel?","open_instagram_reels"},
                {"music","Play me a song called Copper Night.","play_music"},
                {"row","Could you like tap on the first number?","open_whatsapp_row"}
        };
        if("recall".equals(mode))checks=new String[][]{{"recall","What issue came?",null}};
        if("operator23".equals(mode))checks=new String[][]{
                {"browser","Open Chrome and search for latest watches","search_browser"},
                {"draft","Open WhatsApp and send hello to Alex","open_whatsapp_chat"}};
        if("sequence".equals(mode))checks=new String[][]{
                {"ordered","Play Copper Night in yt music and then open whatsapp app for me","play_music"},
                {"context","What issue came?",null},
                {"spotify","Play Copper Night on Spotify","play_music"}};
        for(String[] item:checks){
            if(!"all".equals(mode) && !"operator23".equals(mode) && !"sequence".equals(mode) && !item[0].equals(mode))continue;
            n++;
            if(ask("recall".equals(mode)?"context":item[0],item[1],item[2]))passed++;
        }
        report.putString("validated",passed+"/"+n);
        if(n==0 || passed!=n)throw new AssertionError("Some synthetic requests were not verified");
    }
}
