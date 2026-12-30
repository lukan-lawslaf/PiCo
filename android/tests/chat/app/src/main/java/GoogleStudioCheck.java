package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Offline request and parser checks. Never accesses credentials or a network. */
final class GoogleStudioCheck {
    private static void expect(boolean condition, String problem) {
        if (!condition) throw new AssertionError(problem);
    }

    private static Method method(Class<?> type, String name, Class<?>... parameters) throws Exception {
        Method method = type.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static String field(Object result, String name) throws Exception {
        Field field = result.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return (String) field.get(result);
    }

    private static JSONObject candidate(JSONArray parts, JSONObject grounding) throws Exception {
        JSONObject candidate = new JSONObject().put("finishReason", "STOP")
                .put("content", new JSONObject().put("parts", parts));
        if (grounding != null) candidate.put("groundingMetadata", grounding);
        return new JSONObject().put("candidates", new JSONArray().put(candidate));
    }

    private static JSONObject source(String uri, String title) throws Exception {
        return new JSONObject().put("web", new JSONObject().put("uri", uri).put("title", title));
    }

    private static JSONObject listed(String name, String... methods) throws Exception {
        return new JSONObject().put("name", "models/" + name).put("supportedGenerationMethods", new JSONArray(Arrays.asList(methods)));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void catalog(ClassLoader loader) throws Exception {
        Class<?> type = loader.loadClass("dev.pico.assistant.GeminiModels"), purpose = loader.loadClass("dev.pico.assistant.GeminiModels$Purpose");
        Object search = Enum.valueOf((Class) purpose, "SEARCH"), image = Enum.valueOf((Class) purpose, "IMAGE"), live = Enum.valueOf((Class) purpose, "LIVE");
        JSONObject first = new JSONObject().put("models", new JSONArray()
                .put(listed("gemini-2.5-flash-lite", "generateContent"))
                .put(listed("gemini-3.1-flash-lite", "generateContent"))
                .put(listed("gemini-3.1-flash-lite-image", "generateContent"))
                .put(listed("gemini-4-live", "bidiGenerateContent"))
                .put(listed("gemini-3.1-flash-tts-preview", "generateContent"))
                .put(listed("gemini-embedding-001", "embedContent"))
                .put(listed("gemini-4-live-translate", "bidiGenerateContent"))
                .put(listed("gemini-3.8-live", "generateContent"))
                .put(listed("gemini-3.5-flash", "embedContent")));
        Object inventory = method(type, "fromPage", JSONObject.class).invoke(null, first);
        method(type, "addPage", JSONObject.class).invoke(inventory, new JSONObject().put("models", new JSONArray()
                .put(listed("gemini-2.5-flash-image", "generateContent"))
                .put(listed("gemini-3.1-flash-live-preview", "bidiGenerateContent"))));
        Method choices = method(type, "choices", purpose);
        expect(choices.invoke(inventory, search).equals(Arrays.asList("gemini-2.5-flash-lite", "gemini-3.1-flash-lite")), "Non-search model was offered for grounded search.");
        expect(choices.invoke(inventory, image).equals(Arrays.asList("gemini-2.5-flash-image", "gemini-3.1-flash-lite-image")), "Compatible image models across pages were not retained.");
        expect(choices.invoke(inventory, live).equals(Arrays.asList("gemini-3.1-flash-live-preview", "gemini-4-live")), "Live models lack the required transport or conversation capability.");
        Object restored = method(type, "fromPage", JSONObject.class).invoke(null, method(type, "toJson").invoke(inventory));
        expect(choices.invoke(restored, image).equals(choices.invoke(inventory, image)), "Cache changed model compatibility.");
        Method efforts = method(type, "efforts", String.class, purpose);
        expect(((List<?>) efforts.invoke(null, "gemini-3.8-live", live)).equals(Arrays.asList("Default")), "Unsupported 3.8 Live effort was exposed.");
        expect(((List<?>) efforts.invoke(null, "gemini-3.8-flash", search)).equals(Arrays.asList("Default", "Low", "Medium", "High")), "Incorrect reasoning levels for Gemini 3.8 Flash.");
    }

    private static JSONObject support(int part, String quote, int... indices) throws Exception {
        JSONArray list = new JSONArray();
        for (int number : indices) list.put(number);
        return new JSONObject().put("segment", new JSONObject().put("partIndex", part)
                .put("startIndex", 0).put("endIndex", quote.getBytes(StandardCharsets.UTF_8).length)
                .put("text", quote)).put("groundingChunkIndices", list);
    }

    private static void failures(Method parser, JSONObject data) throws Exception {
        try {
            parser.invoke(null, data);
            throw new AssertionError("Invalid fixture was accepted.");
        } catch (InvocationTargetException rejected) {
            expect(rejected.getCause() instanceof java.io.IOException, "Unexpected parser failure type.");
        }
    }

    private static byte[] image() {
        Bitmap bitmap = Bitmap.createBitmap(2, 3, Bitmap.Config.ARGB_8888);
        try {
            bitmap.eraseColor(Color.BLUE);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            expect(bitmap.compress(Bitmap.CompressFormat.PNG, 100, bytes), "Fixture encoding failed.");
            return bytes.toByteArray();
        } finally { bitmap.recycle(); }
    }

    static void run(Instrumentation test, Bundle out) throws Exception {
        Class<?> type = test.getTargetContext().getClassLoader().loadClass("dev.pico.assistant.GoogleStudio");
        Method searchBody = method(type, "searchBody", String.class);
        Method parseSearch = method(type, "parseGrounded", JSONObject.class);
        Method imageBody = method(type, "imageBody", String.class, String.class);
        Method parseImage = method(type, "parseImage", JSONObject.class);

        JSONObject search = (JSONObject) searchBody.invoke(null, "What is new?");
        expect(search.getJSONArray("tools").getJSONObject(0).has("googleSearch")
                && search.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
                        .getJSONObject(0).getString("text").contains("What is new?"), "Grounding request was not declared.");
        Method reasoningBody = method(type, "searchBody", String.class, String.class, String.class);
        JSONObject budget = ((JSONObject) reasoningBody.invoke(null, "gemini-2.5-flash-lite", "Off", "Fixture"))
                .getJSONObject("generationConfig").getJSONObject("thinkingConfig");
        expect(budget.getInt("thinkingBudget") == 0 && !budget.has("thinkingLevel"), "2.5 Flash-Lite needs a token budget.");
        JSONObject level = ((JSONObject) reasoningBody.invoke(null, "gemini-3.1-flash-lite", "High", "Fixture"))
                .getJSONObject("generationConfig").getJSONObject("thinkingConfig");
        expect("HIGH".equals(level.getString("thinkingLevel")) && !level.has("thinkingBudget"), "Gemini 3 needs thinking level.");
        catalog(test.getTargetContext().getClassLoader());
        out.putBoolean("gemini_model_catalog_fixture", true);
        JSONArray parts = new JSONArray().put(new JSONObject().put("text", "Café costs 4. "))
                .put(new JSONObject().put("text", "Second fact."))
                .put(new JSONObject().put("text", "Hidden reasoning").put("thought", true));
        JSONArray chunks = new JSONArray().put(source("https://source.example/article", "First source"))
                .put(source("https://source.example/article", "Duplicate"))
                .put(source("https://other.example/second", "Second source"))
                .put(source("javascript:alert(1)", "Invalid"))
                .put(source("https://user@source.example/private", "Invalid"))
                .put(source("https://127.0.0.1/admin", "Invalid"));
        String widget = "<div><a href=\"https://www.google.com/search?q=fixture\">fixture</a></div>";
        JSONObject grounding = new JSONObject().put("groundingChunks", chunks)
                .put("groundingSupports", new JSONArray().put(support(0, "Café", 0, 1, 3))
                        .put(support(1, "Second fact.", 2, 4, 5, 99)))
                .put("searchEntryPoint", new JSONObject().put("renderedContent", widget));
        Object parsed = parseSearch.invoke(null, candidate(parts, grounding));
        String answer = field(parsed, "text");
        expect(answer.contains("Café[1] costs 4. Second fact.[2]")
                && answer.contains("[1] First source\nhttps://source.example/article")
                && answer.contains("[2] Second source\nhttps://other.example/second"), "Citation attribution was not preserved.");
        expect(!answer.contains("javascript:") && !answer.contains("user@") && !answer.contains("127.0.0.1")
                && !answer.contains("Duplicate") && !answer.contains("Hidden reasoning"), "Invalid or hidden citation data leaked.");
        expect(widget.equals(field(parsed, "suggestions")), "Search Suggestions widget was lost.");
        failures(parseSearch, candidate(parts, null));
        failures(parseSearch, candidate(parts, new JSONObject().put("groundingChunks",
                new JSONArray().put(source("file:///private", "Invalid")))));
        out.putBoolean("google_search_fixture", true);
        expect(search.getJSONArray("tools").length()==1,"Unexpected URL context without a link");
        JSONObject linked=(JSONObject)searchBody.invoke(null,"Read https://source.example/latest");
        expect(linked.getJSONArray("tools").getJSONObject(1).has("urlContext"),"Link retrieval unavailable");
        Method read=method(type,"parseGrounded",JSONObject.class,String.class);
        String url="https://source.example/latest";
        JSONObject page=new JSONObject().put("retrievedUrl",url).put("urlRetrievalStatus","URL_RETRIEVAL_STATUS_SUCCESS");
        JSONObject response=candidate(parts,null);
        response.getJSONArray("candidates").getJSONObject(0).put("urlContextMetadata",
                new JSONObject().put("urlMetadata",new JSONArray().put(page)));
        Object direct=read.invoke(null,response,"Read "+url);
        expect(field(direct,"text").contains(url),"Verified URL was omitted");
        page.put("urlRetrievalStatus","URL_RETRIEVAL_STATUS_ERROR");
        response.getJSONArray("candidates").getJSONObject(0).put("groundingMetadata",grounding);
        try{
            read.invoke(null,response,"Read "+url);
            throw new AssertionError("Search results substituted for failed page access.");
        } catch(InvocationTargetException e){expect(e.getCause() instanceof java.io.IOException,"URL failure");}
        Class<?> client=test.getTargetContext().getClassLoader().loadClass("dev.pico.assistant.CloudClient");
        Method valid=method(client,"validSearch",JSONArray.class);
        JSONObject web=new JSONObject().put("name","verify_on_web").put("arguments","{}");
        JSONArray calls=new JSONArray().put(new JSONObject().put("function",web).put("type","function"));
        expect((boolean)valid.invoke(null,calls),"Web tool unavailable");
        web.put("arguments","{\"query\":\"latest stable Android WorkManager release version date\"}");
        expect((boolean)valid.invoke(null,calls),"Nemotron web tool query rejected");
        for(String bad:new String[]{"{\"query\":false}","{\"url\":\"https://source.example\"}","{} {}","{\"query\":\"q\",\"action\":\"run\"}"}){
            web.put("arguments",bad);
            expect(!(boolean)valid.invoke(null,calls),"Invalid web arguments accepted");
        }
        web.put("arguments","{}");
        expect(!(boolean)valid.invoke(null,calls.put(new JSONObject())),"Mixed search and phone actions accepted");
        out.putBoolean("web_check_fixture",true);
        Class<?> exa=test.getTargetContext().getClassLoader().loadClass("dev.pico.assistant.ExaSearch");
        Method parse=method(exa,"parse",JSONObject.class,java.util.Set.class);
        Method decode=method(exa,"readReply",java.io.InputStream.class);
        String item="Title: Example\nURL: "+url+"\nHighlights:\nA test excerpt";
        JSONObject part=new JSONObject().put("type","text").put("text",item+"\n\n---\n\n"+item);
        JSONObject data=new JSONObject().put("content",new JSONArray().put(part));
        JSONObject rpc=new JSONObject().put("id",1).put("result",data);
        for(String wire:new String[]{rpc.toString(),"event: message\r\ndata: "+rpc+"\r\n\r\n"}){
            Object decoded=decode.invoke(null,new java.io.ByteArrayInputStream(wire.getBytes(StandardCharsets.UTF_8)));
            Object found=parse.invoke(null,decoded,java.util.Collections.emptySet());
            String citations=RouteCheck.field(found,"sources").toString();
            expect(citations.contains("[1] Example") && !citations.contains("[2]"),"Exa duplicate sources");
            JSONObject body=new JSONObject().put("tools",calls).put("tool_choice","auto").put("messages","prior");
            method(client,"provideEvidence",JSONObject.class,String.class,found.getClass()).invoke(null,body,"Q",found);
            expect(!body.has("tools") && !body.has("tool_choice") && body.toString().contains("A test excerpt")
                    && !body.toString().contains("prior"),"Exa synthesis isolation");
        }
        part.put("text","# Page title\nURL: "+url+"\n\nPage content");
        parse.invoke(null,rpc,java.util.Collections.singleton(url));
        part.put("text",part.getString("text")+"\n\n# Second\nURL: "+url+"/2\n\nSecond page");
        parse.invoke(null,rpc,new java.util.HashSet<>(Arrays.asList(url,url+"/2")));
        for(String invalid:new String[]{"wrong link","unsafe","limit","no results"}){
            if(invalid.equals("unsafe"))part.put("text","Title: Unsafe\nURL: https://127.0.0.1/private\n\nBody");
            if(invalid.equals("limit"))data.put("_meta",new JSONObject().put("ai.exa/rateLimited",true));
            if(invalid.equals("no results")){data.remove("_meta");part.put("text","No results");}
            try{
                parse.invoke(null,rpc,invalid.equals("wrong link")?java.util.Collections.singleton(url+"/other"):java.util.Collections.emptySet());
                throw new AssertionError("Accepted "+invalid);
            }catch(InvocationTargetException e){expect(e.getCause() instanceof java.io.IOException,"Exa failure");}
        }
        out.putBoolean("exa_fixture",true);

        byte[] image = image();
        String base64 = Base64.encodeToString(image, Base64.NO_WRAP);
        JSONObject create = (JSONObject) imageBody.invoke(null, "Draw a blue square", null);
        expect(create.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0).equals("IMAGE")
                && create.getJSONArray("contents").getJSONObject(0).getJSONArray("parts").length() == 1,
                "Image generation request invalid.");
        Method imageEffort = method(type,"imageBody",String.class,String.class,String.class,String.class);
        JSONObject high = (JSONObject) imageEffort.invoke(null,"gemini-3.1-flash-lite-image","High","Fixture",null);
        expect("HIGH".equals(high.getJSONObject("generationConfig").getJSONObject("thinkingConfig").getString("thinkingLevel")), "Image reasoning level missing");
        try {
            imageEffort.invoke(null,"gemini-3.1-flash-lite-image","Medium","Fixture",null);
            throw new AssertionError("Invalid image level accepted");
        } catch (InvocationTargetException invalid) {
            if (!(invalid.getCause() instanceof IllegalArgumentException)) throw invalid;
        }
        out.putBoolean("image_effort", true);
        JSONObject legacyImage = (JSONObject) method(type, "imageBody", String.class, String.class, String.class)
                .invoke(null, "gemini-2.5-flash-image", "Fixture", null);
        expect(!legacyImage.getJSONObject("generationConfig").has("imageConfig"), "Legacy image model does not support imageSize.");
        JSONObject edit = (JSONObject) imageBody.invoke(null, "Make it red", "data:image/png;base64," + base64);
        JSONObject attachment = edit.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
                .getJSONObject(1).getJSONObject("inlineData");
        expect("image/png".equals(attachment.getString("mimeType")) && base64.equals(attachment.getString("data")),
                "Image editing attachment did not preserve the fixture.");

        JSONObject good = new JSONObject().put("inlineData", new JSONObject()
                .put("mimeType", "image/png").put("data", base64));
        JSONObject bad = new JSONObject().put("inlineData", new JSONObject()
                .put("mimeType", "image/png").put("data", "bm90IGFuIGltYWdl"));
        JSONArray imageParts = new JSONArray().put(new JSONObject(bad.toString()).put("thought", true))
                .put(new JSONObject().put("text", "Generated image follows.")).put(good);
        byte[] decoded = (byte[]) parseImage.invoke(null, candidate(imageParts, null));
        expect(Arrays.equals(image, decoded), "Image response changed the generated bytes.");
        failures(parseImage, candidate(new JSONArray().put(bad), null));
        failures(parseImage, candidate(new JSONArray().put(new JSONObject().put("text", "No image")), null));
        out.putBoolean("google_image_fixture", true);
    }
}
