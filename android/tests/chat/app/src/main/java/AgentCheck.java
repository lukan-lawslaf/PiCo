package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import java.lang.reflect.*;
import java.util.ArrayList;
import org.json.*;

/** Android API readings stay here. Only synthetic values are returned to the free model. */
final class AgentCheck {
    private static JSONObject fn(String id,String name,JSONObject args)throws Exception {
        return new JSONObject().put("name",name).put("id",id).put("args",args);
    }
    private static void liveRequests(Context c,Object book,Bundle out)throws Exception{
        ClassLoader loader=c.getClassLoader();
        // Isolate the switches and synthetic key marker from the user's preferences.
        String prefName="test_pico17_"+java.util.UUID.randomUUID();
        android.content.SharedPreferences fixture=c.getSharedPreferences(prefName,0);
        Context isolated=new android.content.ContextWrapper(c) {
            @Override public Context getApplicationContext(){return this;}
            @Override public android.content.SharedPreferences getSharedPreferences(String name,int mode){return fixture;}
        };
        try{
            Method review=RouteCheck.method(loader.loadClass("dev.pico.assistant.DeviceStep"),"reviewLive",Context.class);
            fixture.edit().putBoolean("review_all",true).putBoolean("review_extra",true).apply();
            check(!(boolean)review.invoke(null,isolated),"Live inherited chat approval");
            fixture.edit().putBoolean("review_live",true).apply();
            check((boolean)review.invoke(null,isolated),"explicit Live review ignored");
            Class<?> cloud=loader.loadClass("dev.pico.assistant.CloudClient");
            Object client=make(cloud,new Class[]{Context.class,String.class,String.class,boolean.class,boolean.class},
                    isolated,"https://example.invalid/v1","fixture",false,false);
            Method request=RouteCheck.method(cloud,"request",String.class,boolean.class,JSONArray.class,String.class);
            JSONArray tools=((JSONObject)request.invoke(client,"Q",false,null,"text")).getJSONArray("tools");
            check(tools.length()==1 && "verify_on_web".equals(tools.getJSONObject(0).getJSONObject("function").getString("name")),"web with device actions off");
            fixture.edit().putBoolean("automatic",false).apply();
            check(!((JSONObject)request.invoke(client,"Q",false,null,"text")).has("tools"),"search disabled");
            fixture.edit().putBoolean("automatic",true).apply();
            check(!((JSONObject)request.invoke(client,"Q",true,null,"text")).has("tools"),"web during hands-free speech");
            RouteCheck.method(cloud,"document",String.class).invoke(client,"Q");
            check(!((JSONObject)request.invoke(client,"Q",false,null,"document")).has("tools"),"web on document");
            out.putBoolean("live_and_web_preferences",true);
        } finally {c.deleteSharedPreferences(prefName);}
        Class<?> type=loader.loadClass("dev.pico.assistant.LiveCalls");
        Object ledger=make(type,new Class[0]);
        Method accept=RouteCheck.method(type,"accept",book.getClass(),JSONArray.class,boolean.class,boolean.class);
        Method finish=RouteCheck.method(type,"finishTurn");
        Method errors=RouteCheck.method(type,"errors",JSONArray.class,String.class);
        JSONObject query=new JSONObject().put("query","Fixture title").put("app","Fixture player");
        JSONArray combined=new JSONArray().put(fn("app","open_app",new JSONObject().put("app","Different player")))
                .put(fn("song","play_music",query));
        Object result=accept.invoke(ledger,book,combined,true,false);
        String error=(String)RouteCheck.field(result,"error");
        check(error!=null && RouteCheck.field(result,"steps")==null,"mixed handoff must be atomic");
        JSONArray replies=(JSONArray)errors.invoke(null,combined,error);
        check(replies.length()==2 && "song".equals(replies.getJSONObject(1).getString("id"))
                && replies.getJSONObject(0).getJSONObject("response").has("error"),"correlated errors");
        JSONArray pair=new JSONArray().put(fn("player","open_app",new JSONObject().put("app","Fixture player")))
                .put(fn("track","play_music",new JSONObject().put("query","Fixture title")));
        Object matched=accept.invoke(ledger,book,pair,true,false);
        check((Boolean)RouteCheck.method(matched.getClass(),"opensPlayer").invoke(matched),"single app and music handoff");
        finish.invoke(ledger);
        JSONArray ordered=new JSONArray().put(fn("firstMusic","play_music",query))
                .put(fn("thenApp","open_app",new JSONObject().put("app","Fixture second")));
        Object order=accept.invoke(ledger,book,ordered,true,false);
        check(RouteCheck.field(order,"error")==null && !(Boolean)RouteCheck.field(order,"screen"),"music then app rejected");
        finish.invoke(ledger);
        JSONArray unspecified=new JSONArray().put(fn("ambiguousMusic","play_music",new JSONObject().put("query","Fixture title")))
                .put(fn("unsafeApp","open_app",new JSONObject().put("app","Fixture second")));
        check(RouteCheck.field(accept.invoke(ledger,book,unspecified,true,false),"error")!=null,"allowed picker under app");
        out.putBoolean("ordered_handoff",true);
        JSONArray music=new JSONArray().put(fn("target","play_music",query));
        check(RouteCheck.field(accept.invoke(ledger,book,music,true,true),"error")!=null,"overlap");
        check(RouteCheck.field(accept.invoke(ledger,book,music,false,false),"error")!=null,"disabled");
        result=accept.invoke(ledger,book,music,true,false);
        Object step=Array.get(RouteCheck.field(result,"steps"),0);
        check("Fixture player".equals(((JSONObject)RouteCheck.field(step,"args")).getString("app")),"target app lost");
        check(RouteCheck.field(accept.invoke(ledger,book,new JSONArray().put(fn("again","play_music",query)),true,false),
                "error")!=null,"same mutation twice");
        JSONArray readings=new JSONArray();
        for(int i=0;i<5;i++) readings.put(fn("read"+i,"get_time",new JSONObject()));
        check(RouteCheck.field(accept.invoke(ledger,book,readings,true,false),"error")==null,"remaining budget");
        JSONArray next=new JSONArray().put(fn("next","get_date",new JSONObject()));
        check(RouteCheck.field(accept.invoke(ledger,book,next,true,false),"error")!=null,"limit");
        finish.invoke(ledger);
        check(RouteCheck.field(accept.invoke(ledger,book,next,true,false),"error")==null,"next turn");
        check(RouteCheck.field(accept.invoke(ledger,book,music,true,false),"error")!=null,"replayed ID");
        check(RouteCheck.field(accept.invoke(ledger,book,new JSONArray().put(fn("new","play_music",query)),true,false),
                "error")==null,"new request after reset");
        check(RouteCheck.field(accept.invoke(ledger,book,new JSONArray().put(fn("bad","set_volume",
                new JSONObject().put("percent",201))),true,false),"error")!=null,"invalid volume");
        finish.invoke(ledger);
        Method output=RouteCheck.method(type,"outputEnded"),input=RouteCheck.method(type,"inputStarted");
        for(String[] sample:new String[][]{{"open_app","app","Spotify","spotify"},
                {"control_music","action","pause","pause"},{"set_alarm","time","noon","12:00 PM"}}){
            String name=sample[0];
            JSONArray initial=new JSONArray().put(fn(name+"1",name,new JSONObject().put(sample[1],sample[2])));
            check(RouteCheck.field(accept.invoke(ledger,book,initial,true,false),"error")==null,"first "+name);
            output.invoke(ledger);output.invoke(ledger);
            JSONArray echo=new JSONArray().put(fn(name+"2",name,new JSONObject().put(sample[1],sample[3])));
            Object blocked=accept.invoke(ledger,book,echo,true,false);
            check(String.valueOf(RouteCheck.field(blocked,"error")).contains("Repeated"),"duplicate "+name);
            input.invoke(ledger);
            JSONArray fresh=new JSONArray().put(fn(name+"3",name,new JSONObject().put(sample[1],sample[3])));
            check(RouteCheck.field(accept.invoke(ledger,book,fresh,true,false),"error")==null,"fresh "+name);
            finish.invoke(ledger);
        }
        Class<?> handoff=loader.loadClass("dev.pico.assistant.AndroidHandoff");
        String terms="watches & bands #1";
        android.content.Intent search=(android.content.Intent)RouteCheck.method(handoff,"browser",String.class,String.class)
                .invoke(null,terms,"Chrome");
        check("com.android.chrome".equals(search.getPackage()) && terms.equals(search.getData().getQueryParameter("q"))
                && "www.google.com".equals(search.getData().getHost()),"browser search encoded");
        Class<?> phone=loader.loadClass("dev.pico.assistant.PhoneTools");
        android.net.Uri draft=(android.net.Uri)RouteCheck.method(phone,"whatsappUri",String.class,String.class)
                .invoke(null,"+15550000000","Hello & goodbye?");
        check("Hello & goodbye?".equals(draft.getQueryParameter("text")) && "wa.me".equals(draft.getHost()),"draft");
        check(android.provider.AlarmClock.ACTION_SHOW_ALARMS.equals(RouteCheck.method(phone,"settingsAction",String.class)
                .invoke(null,"alarms")),"alarm list");
        android.content.Intent alarm=(android.content.Intent)RouteCheck.method(loader.loadClass("dev.pico.assistant.DeviceActions"),
                "alarmIntent",java.time.LocalTime.class).invoke(null,java.time.LocalTime.NOON);
        check(alarm.getIntExtra(android.provider.AlarmClock.EXTRA_HOUR,-1)==12 && !alarm.getBooleanExtra(
                android.provider.AlarmClock.EXTRA_SKIP_UI,true),"noon alarm");
        Method retry=RouteCheck.method(loader.loadClass("dev.pico.assistant.CloudClient"),"retryDelay",String.class);
        check((int)retry.invoke(null,"2")==2000 && (int)retry.invoke(null,"20")==-1,"bounded retry");
        for(String value:new String[]{"speaker","auto","other"}){
            finish.invoke(ledger);
            Object audio=accept.invoke(ledger,book,new JSONArray().put(fn(value,"set_live_output",
                    new JSONObject().put("output",value))),true,false);
            check((RouteCheck.field(audio,"error")!=null)==value.equals("other"),"output validation");
        }
        out.putBoolean("live_recovery",true);
        check(android.provider.Settings.ACTION_SETTINGS.equals(RouteCheck.method(phone,"settingsAction",String.class)
                .invoke(null,"")),"default settings");
        Method excerpt=RouteCheck.method(loader.loadClass("dev.pico.assistant.ExcerptActivity"),"excerpt",android.content.Intent.class);
        android.content.Intent share=new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_TEXT,"  Synthetic meeting on Friday  ");
        check("Synthetic meeting on Friday".equals(excerpt.invoke(null,share)),"text share");
        check("".equals(excerpt.invoke(null,share.setType("image/png"))),"non-text share");
        share.setAction(android.content.Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                .putExtra(android.content.Intent.EXTRA_PROCESS_TEXT,"Selected words");
        check("Selected words".equals(excerpt.invoke(null,share)),"text selection");
        check("".equals(excerpt.invoke(null,share.putExtra(android.content.Intent.EXTRA_PROCESS_TEXT,new String(new char[1601])))),"excerpt bound");
        java.util.ArrayList<android.content.Intent> launches=new java.util.ArrayList<>();
        Context background=new android.content.ContextWrapper(c){
            @Override public void startActivity(android.content.Intent i){launches.add(i);}
        };
        Method dispatch=RouteCheck.method(handoff,"dispatch",Context.class,loader.loadClass("dev.pico.assistant.ToolCall"));
        Method validate=RouteCheck.method(book.getClass(),"validate",String.class,JSONObject.class);
        Object list=validate.invoke(book,"open_settings",new JSONObject().put("section","alarms"));
        Object set=validate.invoke(book,"set_alarm",new JSONObject().put("time","noon"));
        for(Object command:new Object[]{list,set})dispatch.invoke(null,background,command);
        check(launches.size()==2 && android.provider.AlarmClock.ACTION_SHOW_ALARMS.equals(launches.get(0).getAction())
                && android.provider.AlarmClock.ACTION_SET_ALARM.equals(launches.get(1).getAction())
                && (launches.get(1).getFlags()&android.content.Intent.FLAG_ACTIVITY_NEW_TASK)!=0,"background Clock handoffs");
        out.putBoolean("operator_023",true);
        Method interrupted=RouteCheck.method(type,"interrupted",JSONArray.class,JSONArray.class);
        JSONArray partial=new JSONArray().put(new JSONObject().put("id","read0").put("response",new JSONObject().put("status","completed")));
        JSONArray recovered=(JSONArray)interrupted.invoke(null,readings,partial);
        check(recovered.length()==5 && "completed".equals(recovered.getJSONObject(0).getJSONObject("response").getString("status"))
                && recovered.getJSONObject(1).getJSONObject("response").getString("error").contains("unknown")
                && recovered.getJSONObject(2).getJSONObject("response").getString("error").contains("Skipped"),"partial result lost");
        Class<?> call=loader.loadClass("dev.pico.assistant.ToolCall");
        Method fingerprint=RouteCheck.method(loader.loadClass("dev.pico.assistant.CloudClient"),"fingerprint",call);
        java.util.HashSet<String> distinct=new java.util.HashSet<>();
        for(JSONObject args:new JSONObject[]{new JSONObject().put("a","x, b=y"),new JSONObject().put("b","y").put("a","x"),
                new JSONObject().put("a",1),new JSONObject().put("a","1")})
            distinct.add((String)fingerprint.invoke(null,make(call,new Class[]{String.class,JSONObject.class},"fixture",args)));
        check(distinct.size()==4,"typed fingerprint collision");
        out.putBoolean("partial_outcomes",true);
    }
    // Local fixture only. Never launch these actions on a personal installation.
    static void orderedFixture(Instrumentation test,Bundle result)throws Exception{
        Context c=test.getTargetContext();
        try(java.io.InputStream ignored=c.getAssets().open("operator-fixture")){}
        ClassLoader loader=c.getClassLoader();
        Class<?> call=loader.loadClass("dev.pico.assistant.ToolCall");
        Class<?> actions=loader.loadClass("dev.pico.assistant.DeviceActions");
        Object steps=Array.newInstance(call,2);
        Array.set(steps,0,RouteCheck.call(call,"play_music",new JSONObject().put("query","Fixture artist").put("app","Pico media fixture")));
        Array.set(steps,1,RouteCheck.call(call,"open_app",new JSONObject().put("app","Settings")));
        Method run=RouteCheck.method(actions,"musicThenApp",Context.class,steps.getClass(),
                java.util.function.BooleanSupplier.class,java.util.function.Consumer.class);
        android.app.Activity a=test.startActivitySync(new android.content.Intent().setClassName(c,"dev.pico.assistant.MainActivity")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        java.util.concurrent.ArrayBlockingQueue<Object[]> pending=new java.util.concurrent.ArrayBlockingQueue<>(1);
        test.runOnMainSync(()->{
            try{run.invoke(null,a,steps,(java.util.function.BooleanSupplier)()->true,(java.util.function.Consumer<Object[]>)pending::offer);}
            catch(Exception error){throw new AssertionError(error);}
        });
        Object[] outcomes=pending.poll(10,java.util.concurrent.TimeUnit.SECONDS);
        check(outcomes!=null,"sequence timeout");
        for(int i=0;i<2;i++){
            result.putString("step"+i,(String)RouteCheck.field(outcomes[i],"message"));
            check((Boolean)RouteCheck.field(outcomes[i],"ok"),"dispatch failed");
        }
        android.os.SystemClock.sleep(2500);
    }
    static void check(boolean value,String message){ if(!value)throw new AssertionError(message); }
    static Object make(Class<?> type,Class<?>[] types,Object... args) throws Exception {
        Constructor<?> ctor=type.getDeclaredConstructor(types);ctor.setAccessible(true);return ctor.newInstance(args);
    }
    static void run(Instrumentation test, Bundle out,boolean real) throws Exception {
        run(test,out,real,false);
    }
    static void run(Instrumentation test, Bundle out,boolean real,boolean dependent) throws Exception {
        Context c=test.getTargetContext();
        ClassLoader loader=c.getClassLoader();
        String p="dev.pico.assistant.";
        Class<?> cls=loader.loadClass(p+"CloudClient"),ex=loader.loadClass(p+"CloudClient$Executor");
        Class<?> step=loader.loadClass(p+"DeviceStep"),call=loader.loadClass(p+"ToolCall"),outcome=loader.loadClass(p+"DeviceStep$Outcome");
        Class<?> catalog=loader.loadClass(p+"CloudTools");
        Object book=make(catalog,new Class[]{Context.class},c);
        Method validate=RouteCheck.method(catalog,"validate",String.class,JSONObject.class);
        Method review=RouteCheck.method(step,"review",call,boolean.class,boolean.class,boolean.class);
        Method run=RouteCheck.method(step,"run",Context.class,call);
        Object sampleNote=validate.invoke(book,"create_note",new JSONObject().put("text","test"));
        Object dial=validate.invoke(book,"dial_contact",new JSONObject().put("contact","Fixture"));
        check(sampleNote!=null && dial!=null && !(Boolean)review.invoke(null,sampleNote,false,false,true),"routine review");
        check((Boolean)review.invoke(null,sampleNote,true,false,false) && (Boolean)review.invoke(null,dial,false,false,false),"review boundaries");
        for(String name:new String[]{"open_app","play_music","control_music","open_instagram_reels"}){
            Object action=RouteCheck.call(call,name,new JSONObject());
            check(!(Boolean)review.invoke(null,action,false,false,true),"routine launch prompted");
            check((Boolean)review.invoke(null,action,false,true,true),"review-all bypassed");
        }
        out.putBoolean("routine_launch_without_modal",true);
        check(validate.invoke(book,"shell",new JSONObject())==null,"unknown function");
        check(validate.invoke(book,"set_volume",new JSONObject().put("percent",120))==null,"volume bounds");
        for(String name:new String[]{"get_date","get_time","get_battery","get_power_mode","get_storage","get_network","get_volume"}){
            Object req=validate.invoke(book,name,new JSONObject());
            check((Boolean)RouteCheck.field(run.invoke(null,c,req),"ok"),"Android read "+name);
        }
        out.putString("actions","7 Android readings verified locally, review boundaries and invalid actions passed");
        if(!real){
            liveRequests(c,book,out);
            return;
        }
        String base="https://openrouter.ai/api/v1",model="nvidia/nemotron-3.5-super-vl:free";
        Class<?> settings=loader.loadClass(p+"CloudSettings");
        Object config=make(settings,new Class[]{Context.class},c);
        check(base.equals(RouteCheck.field(config,"base")) && model.equals(RouteCheck.field(config,"model")),"preset required");
        String key=(String)RouteCheck.method(settings,"key").invoke(config);
        Object client=make(cls,new Class[]{Context.class,String.class,String.class,boolean.class,boolean.class},c,base,model,true,false);
        ArrayList<String> steps=new ArrayList<>();
        java.util.ArrayList<String> observed=new java.util.ArrayList<>();
        String marker="PICO"+java.util.UUID.randomUUID().toString().substring(0,6);
        Class<?> db=loader.loadClass(p+"StorageDb");
        Object helper=RouteCheck.method(db,"get",Context.class).invoke(null,c);
        android.database.sqlite.SQLiteDatabase sql=((android.database.sqlite.SQLiteOpenHelper)helper).getWritableDatabase();
        Object executor=Proxy.newProxyInstance(loader,new Class[]{ex},(obj,m,args)->{
            Object[] plans=(Object[])args[0];Object response=Array.newInstance(outcome,plans.length);
            for(int i=0;i<plans.length;i++){
                String name=(String)RouteCheck.field(plans[i],"name");
                if(dependent) {
                    check(!steps.contains(name),"repeated action");
                    if(name.equals("create_note")){
                        String note=((JSONObject)RouteCheck.field(plans[i],"args")).getString("text");
                        check(steps.size()==2 && note.contains(marker) && note.contains(observed.get(0))
                                && note.contains(observed.get(1)),"dependent note must include both real readings");
                        sql.beginTransaction();
                        try {
                            Object result=run.invoke(null,c,plans[i]);
                            check((Boolean)RouteCheck.field(result,"ok"),"note did not run");
                            check(android.database.DatabaseUtils.longForQuery(sql,
                                    "SELECT count(*) FROM entries WHERE text=?",new String[]{note})==1,"actual inserted row");
                            Array.set(response,i,result);
                        } finally {sql.endTransaction();}
                        check(android.database.DatabaseUtils.longForQuery(sql,
                                "SELECT count(*) FROM entries WHERE text=?",new String[]{note})==0,"rollback");
                        out.putString("temporary_note","Inserted via DeviceStep and verified in SQLite, then rolled back");
                    } else {
                        check(name.equals("get_time") || name.equals("get_date"),"unexpected model action");
                        Object result=run.invoke(null,c,plans[i]);
                        observed.add((String)RouteCheck.field(result,"message"));
                        Array.set(response,i,result);
                    }
                    steps.add(name);continue;
                }
                String value;
                switch(name){
                    case "get_battery":value="73 percent";break;
                    case "get_volume":value="18 percent";break;
                    case "get_storage":value="12 GB available";break;
                    default:throw new AssertionError("Unexpected call "+name);
                }
                steps.add(name);
                Array.set(response,i,RouteCheck.method(outcome,"done",String.class).invoke(null,value));
            }
            return response;
        });
        RouteCheck.method(cls,"configure",ex,boolean.class,String.class).invoke(client,executor,false,"");
        Object result=RouteCheck.method(cls,"route",String.class,String.class,boolean.class).invoke(client,
                dependent?"First use get_date and get_time to check today's date and current time. Wait for BOTH results. Then use create_note to save a note containing "+marker+" and the two exact result strings verbatim, including punctuation and spaces. Report the outcome briefly.":
                "Check my battery percentage, media volume and free storage. Use the phone functions. Report all three numbers and the difference between battery and volume in percentage points.",key,false);
        String text=String.valueOf(RouteCheck.field(result,"message"));
        out.putString("steps",steps.toString());
        out.putString("answer",text.substring(0,Math.min(text.length(),300)));
        out.putString("trace",String.valueOf(RouteCheck.field(result,"trace")));
        if(dependent)check(steps.size()==3 && steps.get(2).equals("create_note"),"multi-round note");
        else check(steps.size()==3 && text.contains("73") && text.contains("18") && text.contains("12") && text.contains("55"),"3-step synthesis");
    }
}
