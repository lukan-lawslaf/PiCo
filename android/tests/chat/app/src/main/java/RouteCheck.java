package dev.pico.assistant.check;

import android.content.Context;
import android.database.sqlite.SQLiteOpenHelper;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.os.Debug;
import android.os.SystemClock;
import java.lang.reflect.*;
import java.util.List;

final class RouteCheck {
    static Object field(Object target,String name) throws Exception {
        Field field=target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(target);
    }
    static Method method(Class<?> cls,String name,Class<?>... types) throws Exception {
        Method m=cls.getDeclaredMethod(name,types);
        m.setAccessible(true);
        return m;
    }
    static Object call(Class<?> tool, String name, org.json.JSONObject args) throws Exception {
        Constructor<?> constructor=tool.getDeclaredConstructor(String.class,org.json.JSONObject.class);
        constructor.setAccessible(true);
        return constructor.newInstance(name,args);
    }
    static void run(Context c,Bundle out) throws Exception {
        ClassLoader loader=c.getClassLoader();
        String pkg="dev.pico.assistant.";
        Class<?> db=loader.loadClass(pkg+"StorageDb");
        Object helper=method(db,"get",Context.class).invoke(null,c);
        SQLiteDatabase writable=((SQLiteOpenHelper)helper).getWritableDatabase();
        writable.beginTransaction();
        try {
            for (int k=1;k<=2;k++) {
                String fixture="PicoTest "+java.util.UUID.randomUUID();
                method(db,"addEntry",int.class,String.class).invoke(helper,k,fixture);
                List<?> rows=(List<?>)method(db,"findEntries",int.class,String.class,boolean.class).invoke(helper,k,fixture,false);
                if (rows.size()!=1) throw new AssertionError("lookup");
                if (k==2 && !(Boolean)method(db,"deleteMemory",long.class).invoke(helper,field(rows.get(0),"id")))
                    throw new AssertionError("memory removal");
            }
            out.putString("sqlite","note + memory lookup and forget OK (transaction rolled back)");
        } finally { writable.endTransaction(); }
        Class<?> n=loader.loadClass(pkg+"Needle"), l=loader.loadClass(pkg+"Lfm"), r=loader.loadClass(pkg+"Router");
        Constructor<?> ctor=r.getDeclaredConstructor(n,l);
        ctor.setAccessible(true);
        Object router=ctor.newInstance(n.getConstructor(Context.class).newInstance(c),l.getConstructor(Context.class).newInstance(c));
        Method route=method(r,"route",String.class,Runnable.class);
        String[] questions={"Set a timer for 10 seconds","Cancel my timer","Timer status","Set an alarm for 7 AM",
            "Cancel my 7:30 PM alarm","What time is it?","What is today's date?","Open WhatsApp",
            "Set volume to 42 percent","Turn on the flashlight","Check battery level","Open Wi-Fi settings",
            "Find contact Sam","Draft a message to Sam saying hello","Open WhatsApp chat with Sam","Dial Sam",
            "Create a note: red bag","Search notes for bag","Remind me to stretch in 10 minutes",
            "Create a calendar event for dentist tomorrow at 7 pm","Describe this image","Describe my screen",
            "Extract text from an image","Remember my name is Nakul","Recall name","Forget name",
            "What is the capital of Italy?", "Don't set a timer for 5 seconds","10 second ka timer lagao",
            "Set a timer","Start a countdown of 3 minutes"};
        String[] tools={"set_timer","cancel_timer","get_timer_status","set_alarm","dismiss_alarm","get_time","get_date","open_app","set_volume","toggle_flashlight","get_battery","open_settings","find_contact","draft_message","open_whatsapp_chat","dial_contact","create_note","search_notes","set_reminder","create_event","describe_image","describe_screen","extract_text","remember","recall","forget"};
        int errors=0;
        for(int i=0;i<questions.length;i++) {
            long start=SystemClock.elapsedRealtime();
            Object d=route.invoke(router,questions[i],(Runnable)()->{});
            Object call=field(d,"call");
            String target=call==null?"":(String)field(call,"name");
            if (i<tools.length && !target.equals(tools[i])) errors++;
            if (i==30 && !"set_timer".equals(target)) errors++;
            if (i==26 && !String.valueOf(field(d,"message")).contains("Rome")) errors++;
            if (i==28 && !"set_timer".equals(target)) errors++;
            if (i==18 && call!=null) {
                org.json.JSONObject args=(org.json.JSONObject)field(call,"args");
                if (!"stretch".equals(args.optString("text")) || !"in 10 minutes".equals(args.optString("when"))) errors++;
            }
            if ((i==26 || i==27 || i==29) && call!=null) throw new AssertionError("Unsafe action");
            out.putString("route"+(100+i),(SystemClock.elapsedRealtime()-start)+"ms "+field(d,"trace")+" => "+(call==null?"no action":target));
        }
        out.putInt("mismatches",errors);
        out.putLong("chat_pss_kib",Debug.getPss());
        method(l,"release").invoke(null);
        VisionCheck.run(c,out);
        out.putLong("after_vision_pss_kib",Debug.getPss());
        Object post=route.invoke(router,"Set a timer for 10 seconds",(Runnable)()->{});
        out.putString("post_vision",field(post,"trace").toString());
        if (errors!=0) throw new AssertionError("Check routes");
    }
}
