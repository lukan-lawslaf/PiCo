package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;

import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.security.SecureRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

import static dev.pico.assistant.check.RouteCheck.field;
import static dev.pico.assistant.check.RouteCheck.method;

/** Opt-in network check. Uses only generated fixtures and the saved provider key. */
final class OnlineCheck {
    private static final String BASE = "https://openrouter.ai/api/v1";
    private static final String MODEL = "nvidia/nemotron-3.5-super-vl:free";
    private static final Pattern DEVANAGARI = Pattern.compile("[\\u0900-\\u097f]");
    private static final Pattern AREA = Pattern.compile("(?<!\\p{Nd})(?:91|९१)(?!\\p{Nd})");
    private static final Pattern REASONING_TOKENS = Pattern.compile(" · reasoning tokens ([0-9]+)");
    private static final Pattern THOUGHT_MARKUP = Pattern.compile(
            "(?i)<\\s*/?\\s*(?:think|thinking|analysis|reasoning)\\b");

    static void run(Instrumentation test, Bundle out) throws Exception {
        Context context = test.getTargetContext();
        ClassLoader loader = context.getClassLoader();
        Class<?> settingsType = loader.loadClass("dev.pico.assistant.CloudSettings");
        Constructor<?> settingsConstructor = settingsType.getDeclaredConstructor(Context.class);
        settingsConstructor.setAccessible(true);
        Object settings = settingsConstructor.newInstance(context);
        check((Boolean) field(settings, "saved") && BASE.equals(field(settings, "base"))
                && MODEL.equals(field(settings, "model")), "Saved OpenRouter Nemotron settings required");
        String key = (String) invoke(method(settingsType, "key"), settings, "Read saved provider key");
        check(key != null && !key.isEmpty(), "Saved provider key is empty");

        Class<?> clientType = loader.loadClass("dev.pico.assistant.CloudClient");
        Constructor<?> clientConstructor = clientType.getDeclaredConstructor(Context.class,
                String.class, String.class, boolean.class, boolean.class, boolean.class);
        clientConstructor.setAccessible(true);
        Object client = clientConstructor.newInstance(context, BASE, MODEL, false, false, true);
        Method request = method(clientType, "request", String.class, boolean.class, JSONArray.class, String.class);
        JSONObject dryRun = (JSONObject) invoke(request, client, "Prepare reasoning options",
                "Synthetic instrumentation check", false, null, "text");
        JSONObject reasoning = dryRun.getJSONObject("reasoning");
        check(reasoning.getBoolean("enabled") && reasoning.getBoolean("exclude"),
                "Cloud request must enable reasoning and exclude its text");
        Method attachment = method(clientType, "attachment", Uri.class, int.class, String.class, String.class);
        Method route = method(clientType, "route", String.class, String.class, boolean.class);
        Class<?> captureType = loader.loadClass("dev.pico.assistant.PhotoCapture");
        Method create = method(captureType, "create", Context.class);
        Method discard = method(captureType, "discard", Context.class, Uri.class);

        SecureRandom random = new SecureRandom();
        String imageCode = "IMG-" + randomCode(random);
        String pdfCode = "PDF-" + randomCode(random);
        out.putString("online_model", MODEL);

        Uri png = (Uri) create.invoke(null, context);
        Object image;
        try {
            try (OutputStream stream = context.getContentResolver().openOutputStream(png, "w")) {
                check(stream != null, "PNG fixture stream unavailable");
                writePng(stream, imageCode);
            }
            image = invoke(attachment, client, "Read synthetic PNG", png, 0,
                    "Photo mein sawal number 3 solve karo. Area kaise nikala, ek line mein batao. "
                    + "Saath mein photo par likha worksheet code jaisa hai waisa likho. "
                    + "Jawab chhota aur Roman Hinglish mein do.", key);
        } finally {
            discard.invoke(null, context, png);
        }
        String imageAnswer = record(out, "image", image, key);
        check(AREA.matcher(imageAnswer).find() && hasToken(imageAnswer, imageCode), "PNG math or code mismatch");
        check(!DEVANAGARI.matcher(imageAnswer).find(), "PNG answer used Devanagari instead of Roman script");

        Object followup = invoke(route, client, "Follow up on PNG", "पिछले सवाल का क्षेत्रफल और चित्र वाला "
                + "वर्कशीट कोड फिर से लिखो। क्षेत्रफल का सूत्र हिंदी में एक छोटे वाक्य में बताओ।", key, false);
        String followupAnswer = record(out, "followup", followup, key);
        check(AREA.matcher(followupAnswer).find() && hasToken(followupAnswer, imageCode),
                "Text follow-up lost the PNG answer or code");
        check(DEVANAGARI.matcher(followupAnswer).find(), "Hindi follow-up did not answer in Devanagari");
        check(((String) field(followup, "trace")).contains(" · history 1"), "Follow-up did not use prior chat");

        Uri pdf = (Uri) create.invoke(null, context);
        Object document;
        try {
            try (OutputStream stream = context.getContentResolver().openOutputStream(pdf, "w")) {
                check(stream != null, "PDF fixture stream unavailable");
                writePdf(stream, pdfCode);
            }
            document = invoke(attachment, client, "Read synthetic PDF", pdf, 1,
                    "PDF ke pehle page par likha release tag jaisa hai waisa likho. Sirf tag do.", key);
        } finally {
            discard.invoke(null, context, pdf);
        }
        String pdfAnswer = record(out, "pdf", document, key);
        check(hasToken(pdfAnswer, pdfCode), "PDF release tag mismatch");
        boolean reportedTokens = out.containsKey("image_reasoning_tokens")
                || out.containsKey("followup_reasoning_tokens") || out.containsKey("pdf_reasoning_tokens");
        boolean usedReasoning = out.getInt("image_reasoning_tokens") > 0
                || out.getInt("followup_reasoning_tokens") > 0 || out.getInt("pdf_reasoning_tokens") > 0;
        out.putString("online_reasoning", usedReasoning ? "Positive token count reported"
                : reportedTokens ? "Only zero token counts reported" : "Token counts unavailable");
        out.putString("online", "Synthetic PNG, Hindi history and PDF passed");
    }

    private static String randomCode(SecureRandom random) {
        String alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 5; i++) code.append(alphabet.charAt(random.nextInt(alphabet.length())));
        return code.toString();
    }

    static void policy(Context c,Bundle out) throws Exception {
        Class<?> type=c.getClassLoader().loadClass("dev.pico.assistant.CloudClient");
        Constructor<?> ctor=type.getDeclaredConstructor(Context.class,String.class,String.class,boolean.class,boolean.class,boolean.class);
        ctor.setAccessible(true);
        Object online=ctor.newInstance(c,BASE,MODEL,true,true,true);
        Method remember=method(type,"remember",String.class,String.class);
        Method req=method(type,"request",String.class,boolean.class,JSONArray.class,String.class);
        Method failure=method(type,"rememberFailure",String.class,String.class);
        failure.invoke(online,"Start the track then switch apps","Decider blocked both actions.");
        String saved=(String)method(type,"snapshot").invoke(online);
        method(type,"restore",String.class).invoke(online,saved);
        JSONArray retry=((JSONObject)req.invoke(online,"What issue came?",false,null,"text")).getJSONArray("messages");
        check(retry.length()==3 && retry.getJSONObject(1).getString("content").contains("Decider blocked both actions.") && "assistant".equals(retry.getJSONObject(1).getString("role")),"lost failed turn");
        Object document=ctor.newInstance(c,BASE,MODEL,true,true,true);
        method(type,"document",String.class).invoke(document,"Summarize");
        failure.invoke(document,"Summarize SECRET_BODY","Timeout");
        String safe=(String)method(type,"snapshot").invoke(document);
        check(safe.contains("Summarize") && !safe.contains("SECRET_BODY"),"document leaked through failed turn");
        out.putBoolean("failed_turn_restored",true);
        for(int i=0;i<27;i++) remember.invoke(online,"question"+i,"answer"+i);
        JSONObject body=(JSONObject)req.invoke(online,"hello",false,null,"text");
        JSONArray messages=body.getJSONArray("messages");
        check(messages.length()==42 && "question7".equals(messages.getJSONObject(1).getString("content"))
                && "answer26".equals(messages.getJSONObject(40).getString("content")),"20 complete exchanges");
        boolean web=c.getSharedPreferences("exa",0).getBoolean("automatic",true);
        check(body.getInt("max_tokens")==8192 && body.getJSONArray("tools").length()==(web?55:54),"text tools and budget");
        JSONObject voice=(JSONObject)req.invoke(online,"hello",true,null,"text");
        check(voice.getJSONArray("tools").length()==54,"manual speech unexpectedly offered web checks");
        JSONArray images=new JSONArray().put("data:image/png;base64,AAAA");
        JSONObject visual=(JSONObject)req.invoke(online,"hello",false,images,"image");
        check(!visual.has("tools") && !visual.has("tool_choice"),"attachment offered phone actions");
        check(visual.getJSONArray("messages").getJSONObject(41).getJSONArray("content")
                .getJSONObject(1).getJSONObject("image_url").getString("url").equals(images.getString(0)),"missing pixels");
        JSONObject after=(JSONObject)req.invoke(online,"hello",false,null,"text");
        check(!after.toString().contains("base64"),"reused image payload");
        char[] large=new char[39000];
        java.util.Arrays.fill(large,'x');
        for(int i=0;i<3;i++) remember.invoke(online,"q",new String(large));
        check(((JSONObject)req.invoke(online,"hi",false,null,"text")).getJSONArray("messages").length()==6,"history size cap");
        Object custom=ctor.newInstance(c,"https://example.invalid/v1","test",false,false,true);
        check(!((JSONObject)req.invoke(custom,"hi",false,null,"text")).has("reasoning"),"provider override");
        Constructor<?> levels=type.getDeclaredConstructor(Context.class,String.class,String.class,boolean.class,boolean.class,String.class);
        levels.setAccessible(true);
        for(String mode:new String[]{"auto","off","low","medium","high"}){
            Object selected=levels.newInstance(c,BASE,MODEL,false,false,mode);
            JSONObject reasoning=((JSONObject)req.invoke(selected,"hello",false,null,"text")).getJSONObject("reasoning");
            check(reasoning.getBoolean("exclude"),"reasoning disclosure");
            if(mode.equals("auto")||mode.equals("off"))
                check(reasoning.getBoolean("enabled")==mode.equals("auto"),"reasoning enabled");
            else check(mode.equals(reasoning.getString("effort")),"reasoning effort");
            selected=levels.newInstance(c,"https://example.invalid/v1",MODEL,false,false,mode);
            check(!((JSONObject)req.invoke(selected,"hi",false,null,"text")).has("reasoning"),"custom effort");
        }
        out.putString("effort","5 OpenRouter levels, custom API isolation passed");
        out.putString("context","20 turns and character cap, tool isolation and custom endpoint passed");
    }

    private static <T> T main(Instrumentation test,java.util.concurrent.Callable<T> call) throws Exception {
        java.util.concurrent.FutureTask<T> task=new java.util.concurrent.FutureTask<>(call);
        test.runOnMainSync(task);
        return task.get();
    }

    /** Actual composer, negative and positive disclosure buttons and response view. No external photo. */
    static void ui(Instrumentation test,Bundle out) throws Exception {
        Context c=test.getTargetContext();
        Class<?> capture=c.getClassLoader().loadClass("dev.pico.assistant.PhotoCapture");
        String code="IMG-"+randomCode(new SecureRandom());
        Uri uri=(Uri)method(capture,"create",Context.class).invoke(null,c);
        android.app.Activity a=test.startActivitySync(new android.content.Intent().setClassName(c,"dev.pico.assistant.MainActivity")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            try(OutputStream stream=c.getContentResolver().openOutputStream(uri,"w")) { writePng(stream,code); }
            main(test,()->{
                Object settings=field(a,"provider");
                check((Boolean)field(settings,"enabled") && BASE.equals(field(settings,"base"))
                        && MODEL.equals(field(settings,"model")),"Requires enabled free OpenRouter Nemotron");
                check((Boolean)field(a,"resumed"),"Unlock the test phone");
                java.lang.reflect.Field sound=a.getClass().getDeclaredField("sound");
                sound.setAccessible(true);
                sound.setBoolean(a,false);
                java.lang.reflect.Field thread=a.getClass().getDeclaredField("threadId");
                thread.setAccessible(true);thread.setLong(a,-1);
                method(a.getClass(),"attach",Uri.class).invoke(a,uri);
                method(a.getClass(),"edit",String.class,boolean.class).invoke(a,
                        "Is photo ka teesra sawaal solve karo aur worksheet code bhi do. Short Hinglish answer.",false);
                ((android.view.View)field(a,"sendButton")).performClick();
                android.app.AlertDialog d=(android.app.AlertDialog)field(a,"attachmentReview");
                check(d!=null && d.isShowing() && field(a,"inFlight")==null,"missing attachment disclosure");
                d.getButton(-2).performClick();
                return null;
            });
            test.waitForIdleSync();
            main(test,()->{
                check(uri.equals(field(a,"photo")) && field(a,"inFlight")==null,"cancel lost attachment");
                ((android.view.View)field(a,"sendButton")).performClick();
                ((android.app.AlertDialog)field(a,"attachmentReview")).getButton(-1).performClick();
                return null;
            });
            test.waitForIdleSync();
            for(int n=0;n<600 && main(test,()->(Boolean)field(a,"busy"));n++) android.os.SystemClock.sleep(250);
            main(test,()->{
                String trace=(String)field(a,"lastRoute");
                out.putString("ui_trace",trace);
                String answer=((android.widget.TextView)RouteCheck.method(a.getClass(),"currentAnswer").invoke(a)).getText().toString();
                java.util.List<?> badges=(java.util.List<?>)field(a,"sources");
                String badge=badges.get(badges.size()-1).toString();
                out.putString("ui_badge",badge);
                out.putString("ui_synthetic_result",answer.substring(0,Math.min(220,answer.length())));
                check(trace.contains(" → image") && !trace.contains("Mirage"),"wrong model route");
                check(badge.contains("Vision") && hasToken(answer,code) && AREA.matcher(answer).find(),"missing code, area or badge");
                out.putString("ui","Cancel preserved draft, Send delivered image, correct on-screen code, area and vision label");
                return null;
            });
        } finally {
            test.runOnMainSync(a::finish);
            method(capture,"discard",Context.class,Uri.class).invoke(null,c,uri);
        }
    }

    private static void writePng(OutputStream stream, String code) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(1040, 340, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.WHITE);
            Paint paint = blackText(44);
            canvas.drawText("Math worksheet", 40, 62, paint);
            paint.setTextSize(36);
            canvas.drawText("2. What is 14 + 6?", 40, 128, paint);
            canvas.drawText("3. A rectangle is 13 cm long and 7 cm wide.", 40, 184, paint);
            canvas.drawText("    What is its area?", 40, 232, paint);
            canvas.drawText("Worksheet code: " + code, 40, 294, paint);
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream), "Could not encode PNG fixture");
        } finally {
            bitmap.recycle();
        }
    }

    private static void writePdf(OutputStream stream, String code) throws Exception {
        PdfDocument pdf = new PdfDocument();
        try {
            PdfDocument.Page page = pdf.startPage(new PdfDocument.PageInfo.Builder(420, 300, 1).create());
            Canvas canvas = page.getCanvas();
            canvas.drawColor(Color.WHITE);
            Paint paint = blackText(28);
            canvas.drawText("Sample release note", 24, 62, paint);
            paint.setTextSize(23);
            canvas.drawText("Release tag: " + code, 24, 124, paint);
            pdf.finishPage(page);
            pdf.writeTo(stream);
        } finally {
            pdf.close();
        }
    }

    private static Paint blackText(int size) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);
        paint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        paint.setTextSize(size);
        return paint;
    }

    private static String record(Bundle out, String name, Object result, String key) throws Exception {
        String trace = (String) field(result, "trace");
        out.putString(name + "_trace", snippet(trace, key));
        String answer = (String) field(result, "message");
        if (!(Boolean) field(result, "chat")) {
            out.putString(name + "_error", snippet(answer, key));
            throw new AssertionError(name + " cloud request did not return chat");
        }
        check(field(result, "call") == null && !(Boolean) field(result, "confirm"), name + " proposed an action");
        check(trace.contains(" · reasoning requested"), name + " did not request reasoning");
        check(answer != null && !answer.trim().isEmpty(), name + " visible answer is empty");
        check(!THOUGHT_MARKUP.matcher(answer).find(), name + " visible answer contained reasoning markup");
        Matcher tokens = REASONING_TOKENS.matcher(trace);
        if (tokens.find()) out.putInt(name + "_reasoning_tokens", Integer.parseInt(tokens.group(1)));
        out.putString(name + "_answer", snippet(answer, key));
        return answer;
    }

    private static String snippet(String text, String key) {
        if (text == null) return "";
        String clean = text.replace(key, "[redacted]").replaceAll("[\\p{Cc}\\p{Cf}]+", " ").trim();
        return clean.substring(0, clean.offsetByCodePoints(0, Math.min(240, clean.codePointCount(0, clean.length()))));
    }

    private static boolean hasToken(String answer, String token) {
        return Pattern.compile("(?<![A-Za-z0-9])" + Pattern.quote(token) + "(?![A-Za-z0-9])")
                .matcher(answer).find();
    }

    private static Object invoke(Method method, Object receiver, String operation, Object... args) throws Exception {
        try {
            return method.invoke(receiver, args);
        } catch (InvocationTargetException failure) {
            throw new AssertionError(operation + " failed");
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
