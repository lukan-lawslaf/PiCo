package dev.pico.assistant.check;

import android.content.Context;
import android.content.res.AssetManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Base64;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.Method;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Only the raw JNI entry point sees each query. No router, retry, argument repair or actions. */
final class NeedleOnly {
    static void run(Context context, Bundle out) throws Exception {
        Class<?> needle=context.getClassLoader().loadClass("dev.pico.assistant.Needle");
        AssetManager assets=context.getAssets();
        Method schema=needle.getDeclaredMethod("schema",AssetManager.class,String.class);
        Method infer=needle.getDeclaredMethod("infer",AssetManager.class,byte[].class,byte[].class);
        schema.setAccessible(true);
        infer.setAccessible(true);
        byte[] all=(byte[])schema.invoke(null,assets,"");
        int size=new JSONArray(new String(all,UTF_8)).length();
        if(size!=27) throw new AssertionError("Expected 27 tools");
        out.putInt("registry_size",size);
        String[] queries=queries();
        for(int i=0;i<queries.length;i++){
            long started=SystemClock.elapsedRealtime();
            byte[] raw=(byte[])infer.invoke(null,assets,queries[i].getBytes(UTF_8),all);
            long ms=SystemClock.elapsedRealtime()-started;
            JSONObject row=new JSONObject().put("query",queries[i]).put("ms",ms)
                    .put("raw",raw==null ? new JSONObject() : new JSONObject(new String(raw,UTF_8)));
            out.putString("needle"+(100+i),Base64.encodeToString(row.toString().getBytes(UTF_8),Base64.NO_WRAP));
        }
    }

    static String[] queries() {
        return new String[]{
            "Set a timer for 10 seconds",
            "Cancel my timer",
            "Timer status",
            "Set an alarm for 7 AM",
            "Cancel my 7:30 PM alarm",
            "What time is it?",
            "What is today's date?",
            "Open WhatsApp",
            "Set volume to 42 percent",
            "Turn on the flashlight",
            "Check battery level",
            "Open Wi-Fi settings",
            "Find contact Sam",
            "Draft a message to Sam saying hello",
            "Open WhatsApp chat with Sam",
            "Dial Sam",
            "Create a note: red bag",
            "Search notes for bag",
            "Remind me to stretch in 10 minutes",
            "Create a calendar event for dentist tomorrow at 7 pm",
            "Describe this image",
            "Describe my screen",
            "Extract text from an image",
            "Remember my name is Nakul",
            "Recall name",
            "Forget name"
        };
    }
}
