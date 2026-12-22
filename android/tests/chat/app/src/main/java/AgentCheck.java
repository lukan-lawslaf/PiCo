package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.os.Bundle;
import java.lang.reflect.*;
import java.util.ArrayList;
import org.json.*;

/** Android API readings stay here. Only synthetic values are returned to the free model. */
final class AgentCheck {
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
        check(validate.invoke(book,"shell",new JSONObject())==null,"unknown function");
        check(validate.invoke(book,"set_volume",new JSONObject().put("percent",120))==null,"volume bounds");
        for(String name:new String[]{"get_date","get_time","get_battery","get_power_mode","get_storage","get_network","get_volume"}){
            Object req=validate.invoke(book,name,new JSONObject());
            check((Boolean)RouteCheck.field(run.invoke(null,c,req),"ok"),"Android read "+name);
        }
        out.putString("actions","7 Android readings verified locally, review boundaries and invalid actions passed");
        if(!real)return;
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
