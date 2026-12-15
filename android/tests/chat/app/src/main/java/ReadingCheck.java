package dev.pico.assistant.check;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.util.Base64;
import android.view.*;
import android.widget.*;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.*;
import java.util.concurrent.FutureTask;

/** Render only Pico's own view tree with synthetic text, never the user's screen. */
final class ReadingCheck {
    private final Instrumentation test;
    private final Activity activity;
    private final Bundle results;
    private final ScrollView reader;
    private final TextView note;
    private final View scene;
    private final Method reply;
    private static final String SAMPLE = "Hello! I can help you with a wide range of tasks, from answering questions and providing information to assisting with creative projects, answering general queries, and offering support in various fields. What do you need help with today?";

    ReadingCheck(Instrumentation test, Bundle results) throws Exception {
        this.test=test;
        this.results=results;
        Context c=test.getTargetContext();
        activity=test.startActivitySync(new Intent().setClassName(c,"dev.pico.assistant.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        reader=(ScrollView)field("reader").get(activity);
        note=(TextView)field("note").get(activity);
        scene=(View)field("scene").get(activity);
        reply=activity.getClass().getDeclaredMethod("reply",String.class,boolean.class);
        reply.setAccessible(true);
    }

    private Field field(String name) throws Exception {
        Field f=activity.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    void run() throws Exception {
        try {
            onUi(() -> {
                if(field("deadline").getLong(activity)!=0) throw new AssertionError("Timer running");
                field("sound").setBoolean(activity,false);
            });
            read("home",null);
            float before=scene.getY();
            onUi(()->{
                Method append=activity.getClass().getDeclaredMethod("append",String.class,boolean.class);
                append.setAccessible(true);
                append.invoke(activity,"Hello, how are you? What can you do for me?",true);
                field("lastRoute").set(activity,"Needle [] 0.44 → LFM chat");
            });
            read("reply",SAMPLE);
            onUi(()->{
                Method open=activity.getClass().getDeclaredMethod("openHistory");
                open.setAccessible(true);
                open.invoke(activity);
            });
            read("activity",null);
            onUi(()->((Dialog)field("log").get(activity)).dismiss());
            if (scene.getY()<=before) throw new AssertionError("Companion did not move down");
            StringBuilder longText=new StringBuilder();
            for(int i=1;i<=14;i++) longText.append(i).append(". ").append(SAMPLE).append("\n");
            read("overflow",longText.toString());
            onUi(() -> {
                if (!reader.canScrollVertically(1)) throw new AssertionError("Missing scroll range");
                reader.scrollTo(0,Integer.MAX_VALUE/2);
                if(reader.canScrollVertically(1) || !reader.canScrollVertically(-1)) throw new AssertionError("End unreachable");
            });
            read("short","Happy to help.");
            if(reader.getScrollY()!=0) throw new AssertionError("Scroll not reset");
        } finally { test.runOnMainSync(activity::finish); }
    }

    private interface Job { void run() throws Exception; }
    private void onUi(Job job) throws Exception {
        FutureTask<Void> t=new FutureTask<>(()->{job.run();return null;});
        test.runOnMainSync(t);
        t.get();
    }

    private void read(String key,String text) throws Exception {
        if(text!=null) onUi(()->reply.invoke(activity,text,true));
        SystemClock.sleep(670);
        Bitmap[] capture=new Bitmap[1];
        onUi(()->{
            results.putString(key,"lines="+note.getLineCount()+" viewport="+reader.getHeight()+" avatarY="+scene.getY());
            if (text!=null && (!text.contentEquals(note.getText()) || note.getEllipsize()!=null))
                throw new AssertionError("Reply cut");
            if(reader.getBottom()>scene.getY()+1 && scene.getHeight()>0) throw new AssertionError("Overlap");
            View root=key.equals("activity") ? ((Dialog)field("log").get(activity)).findViewById(android.R.id.content) : activity.findViewById(android.R.id.content);
            float scale=Math.min(1f,540f/root.getWidth());
            Bitmap frame=Bitmap.createBitmap(Math.round(root.getWidth()*scale),Math.round(root.getHeight()*scale),Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(frame);
            c.scale(scale,scale);
            root.draw(c);
            capture[0]=frame;
        });
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        capture[0].compress(Bitmap.CompressFormat.PNG,100,out);
        capture[0].recycle();
        String data=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
        for(int i=0;i<data.length();i+=8192) {
            Bundle chunk=new Bundle();
            chunk.putString("frame_"+key,data.substring(i,Math.min(i+8192,data.length())));
            test.sendStatus(1,chunk);
        }
    }
}
