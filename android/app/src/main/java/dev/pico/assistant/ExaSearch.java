package dev.pico.assistant;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Stateless Exa MCP calls. The model never supplies a destination, query, credential or tool name. */
final class ExaSearch {
    private static final String ENDPOINT="https://mcp.exa.ai/mcp?tools=web_search_exa,web_fetch_exa";
    private static final String LIMIT="Exa's search limit was reached. Try later, check your Exa key in Settings or use Google Search in Studio.";
    private static final String EMPTY="Exa returned no usable web evidence. Try a more specific query or use Studio.";
    private static final Pattern SOURCE=Pattern.compile("(?im)^(?:Title: |# )?([^\\r\\n]*)\\r?\\nURL: +(https://\\S+)[ \\t]*\\r?$");
    private volatile HttpsURLConnection active;
    private volatile boolean canceled;

    static final class Failure extends IOException {
        Failure(String reason){super(reason);}
    }
    static final class Evidence {
        final JSONArray passages=new JSONArray();
        final StringBuilder sources=new StringBuilder("\n\nSources\n");
    }

    void cancel(){
        canceled=true;
        HttpsURLConnection http=active;
        if(http!=null)new Thread(http::disconnect,"Pico-Exa-cancel").start();
    }

    Evidence lookup(String question,String key) throws Exception {
        Set<String> links=GoogleStudio.publicLinks(question);
        if(links.size()>4)throw new Failure("Send up to four public links at a time.");
        if(links.isEmpty() && question.length()>2000)throw new Failure("Shorten the search question to 2,000 characters.");
        JSONObject args=links.isEmpty()?new JSONObject().put("query",question).put("numResults",5):
                new JSONObject().put("urls",new JSONArray(links)).put("maxCharacters",6000);
        JSONObject params=new JSONObject().put("name",links.isEmpty()?"web_search_exa":"web_fetch_exa").put("arguments",args);
        byte[] body=new JSONObject().put("jsonrpc","2.0").put("id",1).put("method","tools/call")
                .put("params",params).toString().getBytes(StandardCharsets.UTF_8);
        HttpsURLConnection http=(HttpsURLConnection)new URL(ENDPOINT).openConnection();
        active=http;
        try {
            if(canceled)throw new Failure("Web check canceled.");
            http.setInstanceFollowRedirects(false);
            http.setUseCaches(false);
            http.setConnectTimeout(10000);
            http.setReadTimeout(30000);
            http.setRequestMethod("POST");
            http.setDoOutput(true);
            http.setRequestProperty("Content-Type","application/json");
            http.setRequestProperty("Accept","application/json, text/event-stream");
            if(!key.isEmpty())http.setRequestProperty("x-api-key",key);
            http.setFixedLengthStreamingMode(body.length);
            try(OutputStream out=http.getOutputStream()){out.write(body);}
            int status=http.getResponseCode();
            if(status==429)throw new Failure(LIMIT);
            if(status==401 || status==403)throw new Failure("Exa denied access. Check your Exa key in Settings or use Studio.");
            if(status<200 || status>=300)throw new Failure("Exa returned HTTP "+status+". Try again later.");
            try(InputStream in=http.getInputStream()){
                return parse(readReply(in),links);
            }
        } catch(Failure e){throw e;}
        catch(IOException e){throw new Failure(canceled?"Web check canceled.":"Couldn't connect to Exa. Check the network and retry.");}
        catch(JSONException e){throw new Failure("Exa returned an unreadable response.");}
        finally {active=null;http.disconnect();}
    }

    // An SSE stream can stay open after the matching response.
    static JSONObject readReply(InputStream input)throws IOException,JSONException{
        BufferedInputStream in=new BufferedInputStream(input);
        ByteArrayOutputStream line=new ByteArrayOutputStream();
        StringBuilder data=new StringBuilder();
        boolean stream=false;
        for(int count=0;count<512*1024;count++){
            int b=in.read();
            if(b!=-1 && b!='\n'){line.write(b);continue;}
            String s=line.toString("UTF-8").trim();
            line.reset();
            if(s.startsWith("data:") || s.startsWith("event:") || s.startsWith(":"))stream=true;
            if(!stream)data.append(s);
            else if(s.startsWith("data:"))data.append(s.substring(5).trim()).append('\n');
            if((b==-1 || (stream && s.isEmpty())) && data.length()>0){
                JSONObject envelope=new JSONObject(data.toString());
                if(envelope.optInt("id",-1)==1)return envelope;
                data.setLength(0);
            }
            if(b==-1)break;
        }
        throw new Failure("Exa returned an incomplete or oversized reply.");
    }

    static Evidence parse(JSONObject envelope,Set<String> links)throws Exception{
        JSONObject result=envelope.optJSONObject("result");
        if(result==null || !envelope.isNull("error"))throw new Failure("Exa rejected the web request. Try again later.");
        JSONObject meta=result.optJSONObject("_meta");
        if(meta!=null && meta.optBoolean("ai.exa/rateLimited"))throw new Failure(LIMIT);
        if(result.optBoolean("isError"))throw new Failure("Exa couldn't complete the lookup. Check the query or public link.");
        JSONArray content=result.getJSONArray("content");
        Evidence evidence=new Evidence();
        Set<String> seen=new HashSet<>();
        Set<String> missing=new HashSet<>();
        for(String link:links)missing.add(GoogleStudio.pageKey(link));
        for(int i=0;i<content.length() && seen.size()<5;i++){
            JSONObject part=content.optJSONObject(i);
            if(part==null || !"text".equals(part.optString("type")))continue;
            String text=part.optString("text","");
            if(text.startsWith("You've hit Exa's free MCP rate limit"))throw new Failure(LIMIT);
            String separator=links.isEmpty()?"\\r?\\n\\r?\\n---\\r?\\n\\r?\\n":"\\r?\\n\\r?\\n(?=# [^\\r\\n]+\\r?\\nURL: )";
            for(String block:text.split(separator)){
                Matcher source=SOURCE.matcher(block);
                if(!source.find() || seen.size()>=5)continue;
                String url=GoogleStudio.safeWebUrl(source.group(2));
                String passage=block.substring(source.end()).trim();
                if(url==null || passage.replaceFirst("^(?:(?:Published|Author):[^\\r\\n]*\\s*)+","").trim().isEmpty())continue;
                String id=GoogleStudio.pageKey(url);
                if(!links.isEmpty() && !missing.remove(id))continue;
                if(!seen.add(id))continue;
                String title=source.group(1).trim();
                if(title.isEmpty())title=URI.create(url).getHost();
                title=title.substring(0,Math.min(160,title.length()));
                evidence.sources.append('[').append(seen.size()).append("] ").append(title).append('\n').append(url).append('\n');
                evidence.passages.put(new JSONObject().put("source",seen.size()).put("title",title)
                        .put("url",url).put("excerpt",passage.substring(0,Math.min(links.isEmpty()?3000:6000,passage.length()))));
            }
        }
        if(!missing.isEmpty())throw new Failure("Exa couldn't verify reading every link. Check the public URLs or paste the relevant text.");
        if(seen.isEmpty())throw new Failure(EMPTY);
        return evidence;
    }
}
