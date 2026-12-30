package dev.pico.assistant;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.json.*;

/** Assemble one chat completion. Partial data can update a temporary preview, never invoke a tool. */
final class CloudStream {
    private static final int MAX_EVENT=512*1024, MAX_STREAM=12*1024*1024;
    private static final class Call {
        String id="",name="";
        final StringBuilder args=new StringBuilder();
        void append(JSONObject part)throws JSONException,IOException{
            if(!part.isNull("type") && !"function".equals(part.opt("type")))throw invalid();
            if(!part.isNull("id"))id=metadata(id,part.get("id"));
            if(part.isNull("function"))return;
            JSONObject function=part.getJSONObject("function");
            if(!function.isNull("name"))name=metadata(name,function.get("name"));
            if(!function.isNull("arguments")){
                Object value=function.get("arguments");
                if(!(value instanceof String) || args.length()+((String)value).length()>100000)throw invalid();
                args.append(value);
            }
        }
        private static String metadata(String previous,Object value)throws IOException{
            if(!(value instanceof String))throw invalid();
            String next=(String)value;
            if(next.isEmpty())return previous;
            if(next.length()>200 || (!previous.isEmpty() && !previous.equals(next)))throw invalid();
            return next;
        }
        JSONObject complete()throws JSONException,IOException{
            if(id.isEmpty() || name.isEmpty() || args.length()==0)throw invalid();
            return new JSONObject().put("id",id).put("type","function")
                    .put("function",new JSONObject().put("name",name).put("arguments",args.toString()));
        }
    }
    private final StringBuilder text=new StringBuilder();
    private final Call[] calls=new Call[CloudTools.LIMIT];
    private int count;
    private String finish="",model="";
    private JSONObject usage;
    private long lastPreview;
    private final Consumer<String> preview;
    private CloudStream(Consumer<String> preview){this.preview=preview;}
    private static IOException invalid(){return new IOException("Invalid completion stream");}

    private void accept(JSONObject frame)throws IOException,JSONException{
        if(!frame.isNull("error"))throw invalid();
        if(frame.opt("model") instanceof String)model=frame.getString("model");
        if(frame.optJSONObject("usage")!=null)usage=frame.getJSONObject("usage");
        JSONArray choices=frame.getJSONArray("choices");
        if(choices.length()==0)return;
        if(choices.length()!=1)throw invalid();
        JSONObject choice=choices.getJSONObject(0);
        if(!choice.isNull("error") || choice.optInt("index",0)!=0)throw invalid();
        JSONObject delta=choice.isNull("delta")?new JSONObject():choice.getJSONObject("delta");
        // Never forward provider reasoning fields to a view, chat history, logs or speech.
        if(!delta.isNull("tool_calls")){
            JSONArray fragments=delta.getJSONArray("tool_calls");
            if(fragments.length()>0 && !finish.isEmpty())throw invalid();
            if(fragments.length()>0 && count==0 && preview!=null)preview.accept("");
            for(int i=0;i<fragments.length();i++){
                JSONObject part=fragments.getJSONObject(i);
                if(!(part.opt("index") instanceof Integer))throw invalid();
                int index=part.getInt("index");
                if(index<0 || index>=calls.length)throw invalid();
                if(calls[index]==null)calls[index]=new Call();
                calls[index].append(part);
                count=Math.max(count,index+1);
            }
        }
        if(!delta.isNull("content")){
            Object value=delta.get("content");
            if(!(value instanceof String))throw invalid();
            String chunk=(String)value;
            if((!chunk.isEmpty() && !finish.isEmpty()) || text.length()+chunk.length()>60000)throw invalid();
            text.append(chunk);
            if(preview!=null && count==0 && !chunk.isEmpty()){
                long now=System.nanoTime();
                if(lastPreview==0 || now-lastPreview>=(text.length()>5000?300:110)*1000000L){
                    lastPreview=now;
                    preview.accept(text.toString());
                }
            }
        }
        if(!choice.isNull("finish_reason")){
            String reason=choice.getString("finish_reason");
            if(!("stop".equals(reason) || "tool_calls".equals(reason) || "length".equals(reason))
                    || (!finish.isEmpty() && !finish.equals(reason)))throw invalid();
            finish=reason;
        }
    }
    private JSONObject complete()throws IOException,JSONException{
        if(finish.isEmpty() || (count>0 && "length".equals(finish)) || (count==0 && "tool_calls".equals(finish)))throw invalid();
        JSONObject message=new JSONObject().put("role","assistant").put("content",text.toString());
        if(count!=0){
            JSONArray array=new JSONArray();
            for(int i=0;i<count;i++){
                if(calls[i]==null)throw invalid();
                array.put(calls[i].complete());
            }
            message.put("tool_calls",array);
        }
        return new JSONObject().put("model",model).put("usage",usage).put("choices",
                new JSONArray().put(new JSONObject().put("message",message).put("finish_reason",finish)));
    }

    static JSONObject read(InputStream stream,BooleanSupplier canceled,Consumer<String> preview)throws Exception{
        CloudStream result=new CloudStream(preview);
        StringBuilder data=new StringBuilder(),line=new StringBuilder();
        try(Reader reader=new InputStreamReader(stream,StandardCharsets.UTF_8.newDecoder())){
            char[] chars=new char[4096];
            int n,total=0;
            while((n=reader.read(chars))!=-1){
                if(canceled.getAsBoolean())throw new InterruptedIOException();
                if((total+=n)>MAX_STREAM)throw invalid();
                for(int i=0;i<n;i++){
                    char ch=chars[i];
                    if(ch=='\r')continue;
                    if(ch!='\n'){
                        if(line.length()>=MAX_EVENT)throw invalid();
                        line.append(ch);
                        continue;
                    }
                    if(line.length()==0){
                        if(data.length()==0)continue;
                        String payload=data.toString().trim();
                        data.setLength(0);
                        if("[DONE]".equals(payload))return result.complete();
                        result.accept(new JSONObject(payload));
                    }else if(line.indexOf("data:")==0){
                        if(data.length()+line.length()>MAX_EVENT)throw invalid();
                        if(data.length()>0)data.append('\n');
                        data.append(line,5,line.length());
                    }
                    line.setLength(0);
                }
            }
        }
        throw invalid(); // A cut connection must never release a partial action.
    }
}
