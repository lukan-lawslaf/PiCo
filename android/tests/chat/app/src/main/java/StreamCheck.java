package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.os.Bundle;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.*;
import org.json.*;

/** Exercise the production decoder over fragmented, synthetic, zero-network input. */
final class StreamCheck {
    private static final String END="data: [DONE]\r\n\r\n";
    private static void check(boolean ok,String key){if(!ok)throw new AssertionError(key);}
    private static String frame(JSONObject delta,String reason)throws Exception{
        JSONObject choice=new JSONObject().put("index",0).put("delta",delta).put("finish_reason",reason);
        return "data:"+new JSONObject().put("model","fixture").put("choices",new JSONArray().put(choice))+"\r\n\r\n";
    }
    private static JSONObject part(int index,String id,String name,String arguments)throws Exception{
        return new JSONObject().put("index",index).put("id",id).put("type","function").put("function",
                new JSONObject().put("name",name).put("arguments",arguments));
    }
    private static JSONObject read(Method parser,String s,List<String> visible,boolean stopped)throws Exception{
        InputStream stream=new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8)){
            @Override public int read(byte[] b,int off,int len){return super.read(b,off,Math.min(len,3));}
        };
        return (JSONObject)parser.invoke(null,stream,(BooleanSupplier)()->stopped,(Consumer<String>)visible::add);
    }
    private static void reject(Method parser,String wire,boolean stopped)throws Exception{
        try{read(parser,wire,new ArrayList<>(),stopped);throw new AssertionError("Released an incomplete or unsafe result");}
        catch(InvocationTargetException expected){
            if(!(expected.getCause() instanceof IOException || expected.getCause() instanceof JSONException))throw expected;
        }
    }
    static void run(Instrumentation test,Bundle result)throws Exception{
        ClassLoader l=test.getTargetContext().getClassLoader();
        Method parser=RouteCheck.method(l.loadClass("dev.pico.assistant.CloudStream"),"read",
                InputStream.class,BooleanSupplier.class,Consumer.class);
        List<String> visible=new ArrayList<>();
        String a=": keep-alive\n\n"+frame(new JSONObject().put("role","assistant").put("content",JSONObject.NULL)
                .put("reasoning","hidden").put("reasoning_content","hidden").put("reasoning_details","hidden"),null);
        String b=frame(new JSONObject().put("content","हैलो 🌏"),null);
        String c=frame(new JSONObject().put("content","!"),"stop")+frame(new JSONObject(),"stop")
                +"data: {\"choices\":[],\"usage\":{\"total_tokens\":20}}\n\n";
        JSONObject answer=read(parser,a+b+c+END,visible,false);
        check(!visible.isEmpty() && visible.get(0).equals("हैलो 🌏") && !visible.toString().contains("hidden"),"preview isolation");
        check(!answer.toString().contains("hidden") && answer.getJSONObject("usage").getInt("total_tokens")==20
                && "हैलो 🌏!".equals(answer.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")),
                "visible answer, usage and UTF-8");
        String first=frame(new JSONObject().put("tool_calls",new JSONArray().put(part(0,"a","open_app","{\"app\":\"E\\"))
                .put(part(1,"b","get_time","{"))),null);
        String last=frame(new JSONObject().put("tool_calls",new JSONArray().put(part(1,null,null,"}"))
                .put(part(0,null,null,"\"x\"}"))),"tool_calls");
        JSONObject tool=read(parser,b+first+last+END,visible,false);
        JSONArray calls=tool.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getJSONArray("tool_calls");
        check(calls.length()==2 && visible.get(visible.size()-1).isEmpty()
                && new JSONObject(calls.getJSONObject(0).getJSONObject("function").getString("arguments")).getString("app").equals("E\"x")
                && calls.getJSONObject(1).getJSONObject("function").getString("arguments").equals("{}"),"fragmented tool calls");
        reject(parser,first+last,false);
        reject(parser,first+last+END,true);
        reject(parser,first+END,false);
        reject(parser,b+c+"data: {\"error\":{\"message\":\"ignored\"}}\n\n"+END,false);
        reject(parser,first+frame(new JSONObject(),"length")+END,false);
        reject(parser,first+last+b+END,false);
        reject(parser,b+frame(new JSONObject(),"content_filter")+END,false);
        reject(parser,first+frame(new JSONObject().put("tool_calls",new JSONArray().put(part(0,"d","other","}"))),"stop")+END,false);
        reject(parser,frame(new JSONObject().put("tool_calls",new JSONArray().put(part(6,"c","other","{}"))),"stop")+END,false);
        result.putBoolean("stream_text_and_tools",true);
        result.putBoolean("stream_interruptions_blocked",true);
    }
}
