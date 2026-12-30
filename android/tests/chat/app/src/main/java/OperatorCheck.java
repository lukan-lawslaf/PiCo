package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import java.lang.reflect.*;
import java.util.concurrent.*;
import java.util.function.*;
import org.json.*;

/** Lite APK plus a separate synthetic media app on a disposable offline emulator only. */
final class OperatorCheck {
    private final Instrumentation test;
    private final Context c;
    private final Class<?> operator,tools,app,call;
    private Object book;
    private final Object owner=new Object();
    private final Bundle report;

    OperatorCheck(Instrumentation test,Bundle report)throws Exception{
        this.test=test;this.report=report;c=test.getTargetContext();
        try(java.io.InputStream ignored=c.getAssets().open("operator-fixture")){}
        String p="dev.pico.assistant.";
        ClassLoader l=c.getClassLoader();
        operator=l.loadClass(p+"PhoneOperator");tools=l.loadClass(p+"CloudTools");
        app=l.loadClass(p+"OperatorApps");call=l.loadClass(p+"ToolCall");
    }
    private static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    private static Object make(Class<?> type,Class<?>[] types,Object...args)throws Exception{
        Constructor<?> ctor=type.getDeclaredConstructor(types);ctor.setAccessible(true);return ctor.newInstance(args);
    }
    private Object validate(String name,JSONObject args)throws Exception{
        return RouteCheck.method(tools,"validate",String.class,JSONObject.class).invoke(book,name,args);
    }
    private void describeFixture()throws Exception{
        Field field=operator.getDeclaredField("service");field.setAccessible(true);
        android.accessibilityservice.AccessibilityService s=(android.accessibilityservice.AccessibilityService)field.get(null);
        if(s==null){report.putString("hierarchy","no service");return;}
        android.view.accessibility.AccessibilityNodeInfo root=(android.view.accessibility.AccessibilityNodeInfo)
                RouteCheck.method(operator,"foreground").invoke(s);
        if(root==null){report.putString("hierarchy","no root");return;}
        if(!"dev.pico.fixture".contentEquals(String.valueOf(root.getPackageName()))){
            report.putString("hierarchy","wrong foreground");root.recycle();return;
        }
        Class<?> screen=c.getClassLoader().loadClass("dev.pico.assistant.OperatorScreen");
        Constructor<?> ctor=screen.getDeclaredConstructor(int.class,String.class);
        ctor.setAccessible(true);
        Object snapshot=ctor.newInstance(root.getWindowId(),"dev.pico.fixture");
        report.putString("hierarchy","visible="+root.isVisibleToUser()+" children="+root.getChildCount());
        try{
            RouteCheck.method(screen,"visit",root.getClass(),String.class,int.class).invoke(snapshot,root,"0",0);
            report.putInt("count",((java.util.List<?>)RouteCheck.field(snapshot,"items")).size());
        }catch(InvocationTargetException e){report.putString("screen_error",android.util.Log.getStackTraceString(e.getCause()));}
        finally{RouteCheck.method(screen,"release").invoke(snapshot);}
    }
    private JSONObject run(String name,JSONObject args)throws Exception{
        return run(name,args,false);
    }
    private JSONObject run(String name,JSONObject args,boolean attachOnly)throws Exception{
        Object step=validate(name,args);
        check(step!=null,"schema "+name);
        BlockingQueue<Object> q=new LinkedBlockingQueue<>();
        java.util.concurrent.atomic.AtomicBoolean pending=new java.util.concurrent.atomic.AtomicBoolean(true);
        Method dispatch=RouteCheck.method(operator,"dispatch",Object.class,call,boolean.class,BooleanSupplier.class,Runnable.class,Consumer.class,boolean.class);
        test.runOnMainSync(()->{
            try{dispatch.invoke(null,owner,step,false,(BooleanSupplier)pending::get,
                    (Runnable)()->q.add("stopped"),(Consumer<Object>)q::add,attachOnly);}
            catch(Exception e){q.add(e);}
        });
        Object result=q.poll(9,TimeUnit.SECONDS);
        pending.set(false);
        check(result!=null && !(result instanceof String) && !(result instanceof Exception),"dispatch "+name+" "+result);
        return (JSONObject)RouteCheck.method(result.getClass(),"json").invoke(result);
    }
    private static String target(JSONObject o,String label,String action)throws Exception{
        JSONArray nodes=o.optJSONArray("controls");
        if(nodes!=null)for(int i=0;i<nodes.length();i++){
            JSONObject row=nodes.getJSONObject(i);
            if((label==null || label.equalsIgnoreCase(row.optString("label"))) && row.optString("actions").contains(action))
                return row.getString("target");
        }
        throw new AssertionError("Missing "+label+" / "+action+" in "+o);
    }
    private static JSONObject id(String target)throws Exception{return new JSONObject().put("target",target);}
    private void closeSession(){
        test.runOnMainSync(()->{
            try{RouteCheck.method(operator,"close",Object.class).invoke(null,owner);}
            catch(Exception e){throw new AssertionError(e);}
        });
    }
    private void rowFollowup(Class<?> liveType,Method accept)throws Exception{
        String row="open_whatsapp_row";
        for(Object invalid:new Object[]{0,21,"1",1.9,true})
            check(validate(row,new JSONObject().put("position",invalid))==null,"invalid row accepted");
        check(validate(row,new JSONObject().put("position",1).put("text","send"))==null,"untrusted extras");
        JSONObject one=new JSONObject().put("position",1);
        Object turns=make(liveType,new Class[0]);
        JSONArray open=new JSONArray().put(new JSONObject().put("id","open").put("name","open_app")
                .put("args",new JSONObject().put("app","WhatsApp")));
        JSONArray tap=new JSONArray().put(new JSONObject().put("id","tap").put("name",row).put("args",one));
        check(RouteCheck.field(accept.invoke(turns,book,open,true,false),"error")==null,"first turn");
        RouteCheck.method(liveType,"finishTurn").invoke(turns);
        check(RouteCheck.field(accept.invoke(turns,book,tap,true,false),"error")==null,"Live follow-up");
        tap.getJSONObject(0).put("id","again");
        check(RouteCheck.field(accept.invoke(turns,book,tap,true,false),"error")!=null,"repeat action allowed");
        JSONObject wrong=run(row,one,true);
        check("failed".equals(wrong.optString("status")) && wrong.optString("result").contains("not in front"),
                "background action must not launch the app "+wrong);
        JSONObject fixture=new JSONObject().put("app","Fixture");
        check(run("inspect_app",fixture).has("controls"),"launch");
        closeSession();
        test.runOnMainSync(()->{
            try{
                Method verify=RouteCheck.method(operator,"verifyFocus",String.class);
                check("WhatsApp chat list is in front.".equals(verify.invoke(null,"dev.pico.fixture")),"chat list not verified");
                check("".equals(verify.invoke(null,"other.app")),"out-of-scope app");
            }catch(Exception e){throw new AssertionError(e);}
        });
        check(run("inspect_app",fixture,true).has("controls"),"follow-up inspection");
        closeSession();
        JSONObject missing=run(row,new JSONObject().put("position",20),true);
        check("failed".equals(missing.optString("status")) && !missing.has("controls"),"missing row");
        JSONObject outcome=run(row,one,true);
        check("completed".equals(outcome.optString("status")) && outcome.optString("result").contains("Conversation view detected")
                && !outcome.has("controls") && !outcome.toString().contains("Synthetic"),"row outcome "+outcome);
        check(!(Boolean)RouteCheck.method(operator,"owns",Object.class).invoke(null,owner),"row must be terminal");
        test.runOnMainSync(()->{
            try{RouteCheck.method(app,"rowsEnabled",Context.class,boolean.class).invoke(null,c,false);}
            catch(Exception e){throw new AssertionError(e);}
        });
        book=make(tools,new Class[]{Context.class},c);
        check(validate(row,one)==null,"disabled row tool present");
        report.putBoolean("private_row_verified",true);
        report.putBoolean("foreground_scope",true);
    }
    private void musicFollowup(Class<?> liveType,Method accept)throws Exception{
        Object ledger=make(liveType,new Class[0]);
        JSONObject query=new JSONObject().put("query","Fixture artist");
        JSONArray play=new JSONArray().put(new JSONObject().put("id","media").put("name","play_music").put("args",query));
        Object batch=accept.invoke(ledger,book,play,true,false);
        check(RouteCheck.field(batch,"error")==null && (boolean)RouteCheck.field(batch,"screen"),"scoped media result");
        RouteCheck.method(liveType,"finishTurn").invoke(ledger);
        play.getJSONObject(0).put("id","other").put("args",new JSONObject(query.toString()).put("app","Other player"));
        Object other=accept.invoke(ledger,book,play,true,false);
        check(RouteCheck.field(other,"error")==null && !(boolean)RouteCheck.field(other,"screen"),"player scope leaked");
        JSONObject results=run("play_music",query);
        check("music_requested_playback_unverified".equals(results.optString("status"))
                && results.toString().contains("Search results"),"music search intent "+results);
        JSONObject more=run("scroll_controls",id(target(results,null,"scroll")).put("direction","down"),true);
        JSONObject playing=run("tap_control",id(target(more,"Play track","tap")),true);
        check(playing.toString().contains("Playing track"),"no evidence after tap");
        report.putBoolean("media_search_and_followup",true);
    }
    private void autoPlay(String mode)throws Exception{
        String query=mode.equals("duplicate")?"Twin Comets":mode.equals("artist")?"Silver Sky by Glass Moon":
                mode.equals("staleplayer")?"Blue Sky":"Copper Comet";
        Method play=RouteCheck.method(operator,"play",Object.class,String.class,String.class,BooleanSupplier.class,Consumer.class);
        BlockingQueue<Object> q=new LinkedBlockingQueue<>();
        test.runOnMainSync(()->{
            try{
                RouteCheck.method(app,"localPlayback",Context.class,boolean.class).invoke(null,c,true);
                play.invoke(null,owner,"dev.pico.fixture",query,
                        (BooleanSupplier)()->true,(Consumer<Object>)q::add);
            }catch(Exception e){q.add(e);}
        });
        Object result=q.poll(24,TimeUnit.SECONDS);
        check(result!=null && !(result instanceof Exception),"playback timeout "+result);
        String message=(String)RouteCheck.field(result,"message");
        report.putString("player_result",message);
        String expected=mode.equals("duplicate")?"Several results":mode.equals("staleplayer")?"couldn’t verify playback":"playing";
        check(message.contains(expected),"playback verification failed");
        check(!((JSONObject)RouteCheck.method(result.getClass(),"json").invoke(result)).has("controls"),"screen leaked");
    }
    private void orderedPlayer(boolean ambiguous)throws Exception{
        Class<?> actions=c.getClassLoader().loadClass("dev.pico.assistant.DeviceActions");
        Object steps=Array.newInstance(call,2);
        Array.set(steps,0,RouteCheck.call(call,"play_music",new JSONObject().put("query",ambiguous?"Twin Comets":"Copper Comet")
                .put("app","Pico media fixture")));
        Array.set(steps,1,RouteCheck.call(call,"open_app",new JSONObject().put("app","Settings")));
        Method run=RouteCheck.method(actions,"musicThenApp",Context.class,steps.getClass(),BooleanSupplier.class,Consumer.class);
        BlockingQueue<Object[]> q=new LinkedBlockingQueue<>();
        test.runOnMainSync(()->{
            try{
                RouteCheck.method(app,"localPlayback",Context.class,boolean.class).invoke(null,c,true);
                run.invoke(null,c,steps,(BooleanSupplier)()->true,(Consumer<Object[]>)q::offer);
            }catch(Exception error){throw new AssertionError(error);}
        });
        Object[] results=q.poll(24,TimeUnit.SECONDS);
        check(results!=null,"player pair timeout");
        for(int i=0;i<2;i++){
            String msg=(String)RouteCheck.field(results[i],"message");
            report.putString("step"+i,msg);
            check((Boolean)RouteCheck.field(results[i],"ok")!=ambiguous,"wrong pair outcome");
            if(i==0)check(msg.contains(ambiguous?"Several results":"playing"),"missing outcome");
        }
    }
    void exercise(String mode)throws Exception{
        Method select=RouteCheck.method(app,"select",Context.class,String.class,boolean.class);
        Method connected=RouteCheck.method(operator,"connected");
        for(int i=0;i<100 && !(Boolean)connected.invoke(null);i++)SystemClock.sleep(250);
        check((Boolean)connected.invoke(null),"Enable the operator service in the disposable emulator.");
        check(c.getSharedPreferences("operator",0).getString("selected","").isEmpty(),"Test scope must be empty");
        try{
            select.invoke(null,c,"dev.pico.fixture",true);
            RouteCheck.method(app,"rowsEnabled",Context.class,boolean.class).invoke(null,c,true);
            if(mode.equals("orderedplay") || mode.equals("orderedstop")){orderedPlayer(mode.equals("orderedstop"));return;}
            if(mode.equals("autoplay") || mode.equals("duplicate") || mode.equals("artist") || mode.equals("staleplayer")){
                autoPlay(mode);return;
            }
            book=make(tools,new Class[]{Context.class},c);
            check(validate("navigate_phone",new JSONObject().put("action","back"))!=null,"navigation missing");
            check(validate("navigate_phone",new JSONObject().put("action","tap"))==null,"unscoped tap accepted");
            check(validate("inspect_app",new JSONObject().put("app","Spotify"))==null,"wrong target app");
            check(validate("tap_control",id("5.1").put("x",1))==null,"coordinate injection");
            check(validate("fill_search",id("5.1").put("text","hello\nworld"))==null,"multiline search");
            check(validate("scroll_controls",id("5.1").put("direction","sideways"))==null,"scroll direction");
            JSONArray live=(JSONArray)RouteCheck.method(tools,"liveFunctions").invoke(book);
            check(live.toString().contains("inspect_app") && live.toString().contains("tap_control"),"Live schema");
            Class<?> liveType=c.getClassLoader().loadClass("dev.pico.assistant.LiveCalls");
            Object ledger=make(liveType,new Class[0]);
            Method accept=RouteCheck.method(liveType,"accept",tools,JSONArray.class,boolean.class,boolean.class);
            int seq=0;
            for(String name:new String[]{"tap_control","inspect_app","get_time","tap_control"}){
                JSONObject fn=new JSONObject().put("name",name).put("id","live"+seq).put("args",
                        name.equals("tap_control")?id("1.1"):name.equals("get_time")?new JSONObject():new JSONObject().put("app","Fixture"));
                Object batch=accept.invoke(ledger,book,new JSONArray().put(fn),true,false);
                check((RouteCheck.field(batch,"error")==null)==(seq%2==1),"Live isolation step "+seq);
                seq++;
            }
            Class<?> client=c.getClassLoader().loadClass("dev.pico.assistant.CloudClient");
            Object cloud=make(client,new Class[]{Context.class,String.class,String.class,boolean.class,boolean.class},
                    c,"https://example.invalid/v1","fixture",true,false);
            Method request=RouteCheck.method(client,"request",String.class,boolean.class,JSONArray.class,String.class);
            JSONObject wire=(JSONObject)request.invoke(cloud,"Q",false,null,"text");
            check(wire.getJSONArray("tools").toString().contains("fill_search"),"chat schema");
            JSONArray chatCall=new JSONArray().put(new JSONObject().put("type","function").put("id","chat0")
                    .put("function",new JSONObject().put("name","inspect_app").put("arguments","{\"app\":\"Fixture\"}")));
            check(RouteCheck.method(client,"validate",JSONArray.class,String.class).invoke(cloud,chatCall,"Inspect Fixture")!=null,"chat validation");
            check(!((JSONObject)request.invoke(cloud,"Q",true,null,"text")).toString().contains("inspect_app"),"voice scope");
            report.putBoolean("operator_schemas",true);
            if("media".equals(mode)){
                musicFollowup(liveType,accept);
                return;
            }
            if("rows".equals(mode)){
                check(live.toString().contains("open_whatsapp_row") && wire.getJSONArray("tools").toString().contains("open_whatsapp_row"),
                        "chat and Live must both advertise the row action");
                rowFollowup(liveType,accept);
                return;
            }
            JSONObject start=run("inspect_app",new JSONObject().put("app","Fixture"));
            if(!start.has("controls"))describeFixture();
            if("sensitive".equals(mode)){
                JSONObject closed=run("tap_control",id(target(start,"Sensitive screen","tap")));
                check("failed".equals(closed.optString("status")) && !closed.has("controls"),"unexpected fixture response "+closed);
                report.putBoolean("password_blocked",true);return;
            }
            String first=target(start,"Search","tap");
            JSONObject page=run("tap_control",id(first));
            if(!page.has("controls"))describeFixture();
            target(page,null,"search");
            JSONObject stale=run("tap_control",id(first));
            check("stale_target_not_run".equals(stale.optString("status")),"stale ID reused");
            report.putBoolean("stale_blocked",true);
            JSONObject filled=run("fill_search",id(target(stale,null,"search")).put("text","Fixture artist"));
            check(!filled.toString().contains("Fixture artist"),"query exposed");
            JSONObject tracks=run("tap_control",id(target(filled,"Results","tap")));
            JSONObject more=run("scroll_controls",id(target(tracks,null,"scroll")).put("direction","down"));
            JSONObject playing=run("tap_control",id(target(more,"Play track","tap")));
            check(playing.toString().contains("Playing track"),"No playback evidence "+playing);
            report.putBoolean("verified_ui_change",true);
        }finally{
            test.runOnMainSync(()->{try{
                RouteCheck.method(operator,"close",Object.class).invoke(null,owner);
                select.invoke(null,c,"",false);
            }catch(Exception ignored){}});
            c.getSharedPreferences("operator",0).edit().clear().commit();
        }
    }
}
