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

    private Dialog preview;
    private static Object call(Object o,String name,Class<?>[] types,Object... args) throws Exception {
        Method m=o.getClass().getDeclaredMethod(name,types);
        m.setAccessible(true);
        return m.invoke(o,args);
    }
    private static TextView find(View v,String title) {
        if(v.getVisibility()!=View.VISIBLE)return null;
        if(v instanceof TextView && (title==null?v instanceof EditText:title.contentEquals(((TextView)v).getText())))return (TextView)v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                TextView item=find(g.getChildAt(i),title);
                if(item!=null)return item;
            }
        }
        return null;
    }
    private View described(View root,String label){
        if(label.contentEquals(String.valueOf(root.getContentDescription())))return root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                View child=described(group.getChildAt(i),label);
                if(child!=null)return child;
            }
        }
        return null;
    }

    private boolean recordMotion;
    void avatarPreviews(boolean record) throws Exception {
        recordMotion=record;
        try { avatars(); }
        finally { onUi(()->{if(preview!=null)preview.dismiss();activity.finish();}); }
    }

    private Bitmap pose(View chip,long elapsed,float beat) throws Exception {
        Method draw=chip.getClass().getDeclaredMethod("drawPose",Canvas.class,long.class,float.class,boolean.class);
        draw.setAccessible(true);
        Bitmap bitmap=Bitmap.createBitmap(400,332,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bitmap);
        c.drawColor(0xff090b20);
        c.translate(200,166);
        c.scale(2,2);
        draw.invoke(chip,c,elapsed,beat,true);
        return bitmap;
    }

    private int changed(Bitmap a,Bitmap b,int x,int y,int w,int h){
        int n=0;
        for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++)
            if(a.getPixel(i,j)!=b.getPixel(i,j))n++;
        return n;
    }

    private void verifyMotion(View chip,String name) throws Exception {
        Bitmap idle=pose(chip,0,0),later=pose(chip,1000,0);
        // Look outside the eyes. Eye movement alone must never pass this test.
        int movement=changed(idle,later,30,207,340,95);
        if(movement<80)throw new AssertionError(name+" missing body motion "+movement);
        if("Ghost".equals(name) && changed(idle,later,170,66,60,25)!=0)
            throw new AssertionError("Ghost crown moved");
        if("Earth".equals(name)){
            Bitmap orbit=pose(chip,12000,0);
            if(changed(idle,later,276,62,38,34)<100 || changed(idle,orbit,276,62,38,34)>0)
                throw new AssertionError("Moon must move and complete an orbit");
            orbit.recycle();
        }
        call(chip,"state",new Class[]{boolean.class,boolean.class,float.class},false,true,-1f);
        // At 1.22s the old glint crossed the empty upper left, clear of Mystic's fixed crest.
        Bitmap busy=pose(chip,1220,.55f);
        if(changed(idle,busy,82,86,12,10)>0)
            throw new AssertionError(name+" unexpected orbiting effect");
        call(chip,"state",new Class[]{boolean.class,boolean.class,float.class},false,false,-1f);
        Bitmap blink=pose(chip,3745,0),open=pose(chip,3500,0);
        int eyeY="Ghost".equals(name)?124:"Mystic".equals(name)?186:"Earth".equals(name)?154:161;
        if(changed(blink,open,149,eyeY-15,92,30)<100)throw new AssertionError(name+" missing blink");
        idle.recycle();later.recycle();busy.recycle();blink.recycle();open.recycle();
    }

    // Optional deterministic sample at 24 fps. Only the avatar canvas is recorded.
    private void sampleMotion(View chip,String name) throws Exception {
        int count="Earth".equals(name)?288:144;
        Bitmap[] frame=new Bitmap[1];
        for(int i=0;i<count;i++){
            long elapsed=Math.round(i*1000d/24);
            onUi(()->{
                boolean thinking=elapsed>=2000 && elapsed<4000;
                call(chip,"state",new Class[]{boolean.class,boolean.class,float.class},false,thinking,-1f);
                float tap=elapsed<4500?0:Math.max(0,1-(elapsed-4500)/1100f);
                frame[0]=pose(chip,elapsed,tap);
            });
            sendFrame(name.replace(" ","")+i,frame[0]);
        }
    }

    private void avatars() throws Exception {
        SharedPreferences prefs=activity.getSharedPreferences("appearance",0);
        String original=prefs.getString("avatar",null);
        Object current=call(scene,"avatar",new Class[0]);
        try {
            onUi(()->{
                call(activity,"avatars",new Class[0]);
                preview=(Dialog)field("log").get(activity);
            });
            for(String name:new String[]{"Black Hole","Ghost","Mystic","Original","Earth"}){
                onUi(()->{
                    View root=preview.findViewById(android.R.id.content);
                    View chip=described(root,name);
                    if(chip==null || !chip.performClick() || !chip.isSelected() || find(root,name)==null)
                        throw new AssertionError("Avatar preview "+name);
                    if(current!=call(scene,"avatar",new Class[0]))throw new AssertionError("Preview changed Home");
                });
                if("Original".equals(name))continue;
                SystemClock.sleep(600);
                read("Earth".equals(name)?"avatars":name.replace(" ",""),null);
                View[] selected=new View[1];
                onUi(()->{
                    View chip=selected[0]=described(preview.findViewById(android.R.id.content),name);
                    Field f=chip.getClass().getDeclaredField("companion");
                    f.setAccessible(true);
                    Object model=f.get(chip);
                    if(model==null)throw new AssertionError(name+" missing");
                    verifyMotion(chip,name);
                });
                if(recordMotion)sampleMotion(selected[0],name);
            }
            onUi(()->{
                find(preview.findViewById(android.R.id.content),"Use avatar").performClick();
                if(!"EARTH".equals(prefs.getString("avatar",null)))throw new AssertionError("Avatar not saved");
                if(!"EARTH".equals(call(scene,"avatar",new Class[0]).toString()))throw new AssertionError("Home avatar");
                Field model=scene.getClass().getDeclaredField("companion");
                model.setAccessible(true);
                if(model.get(scene)==null)throw new AssertionError("Missing Earth model");
                preview=null;
            });
            results.putString("avatars_checked","Five previews, four live models with blinks, Earth saved and applied");
        } finally {
            prefs.edit().putString("avatar",original).commit();
            onUi(()->call(scene,"setAvatar",new Class[]{current.getClass()},current));
        }
    }

    /** Focused offline emulator check without screenshots or API credentials. */
    void webPanels() throws Exception {
        if(activity.getSharedPreferences("gemini",0).contains("ciphertext"))
            throw new AssertionError("Run web panels on the unconfigured emulator only.");
        onUi(()->{
            try {
                call(activity,"openSettings",new Class[0]);
                Dialog settings=(Dialog)field("log").get(activity);
                View root=settings.findViewById(android.R.id.content);
                if(find(root,"Automatic web checks in chat")==null || find(root,"Exa web search")==null)
                    throw new AssertionError("Exa settings missing");
                settings.dismiss();
                call(activity,"exaKey",new Class[0]);
                Dialog key=(Dialog)field("log").get(activity);
                View form=key.findViewById(android.R.id.content);
                if(find(form,"Save key")==null || find(form,null).isSaveEnabled())
                    throw new AssertionError("Exa key field");
                key.dismiss();
                Object studio=field("studio").get(activity);
                call(studio,"showForm",new Class[]{int.class},0);
                Dialog google=(Dialog)RouteCheck.field(RouteCheck.field(studio,"form"),"dialog");
                View panel=google.findViewById(android.R.id.content);
                if(find(panel,"Open Google in browser")==null || find(panel,"Search with Google")==null)
                    throw new AssertionError("Studio search options missing");
                google.dismiss();
                results.putBoolean("web_panels",true);
            } finally {activity.finish();}
        });
    }

    void panels() throws Exception {
        onUi(()->activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));
        ClassLoader cl=activity.getClassLoader();
        Class<?> dbType=cl.loadClass("dev.pico.assistant.ChatLibrary");
        Constructor<?> ctor=dbType.getDeclaredConstructor(Context.class,String.class);
        ctor.setAccessible(true);
        try(android.database.sqlite.SQLiteOpenHelper db=(android.database.sqlite.SQLiteOpenHelper)ctor.newInstance(activity,null)){
            Class<?> shelf=cl.loadClass("dev.pico.assistant.ChatShelf");
            for(String[] row:new String[][]{{"UPlan a weekend in Jaipur","PStart with the City Palace and walk to Hawa Mahal."},
                    {"UWhy is the sky blue?","PShort wavelengths of visible light scatter more."},
                    {"UOrganize my notes","PHere are the three main topics from your draft."}}){
                call(db,"save",new Class[]{long.class,java.util.List.class,java.util.List.class,String.class,String.class,String.class},
                        0L,java.util.Arrays.asList(row),java.util.Arrays.asList("","Pico"),"","","[]");
            }
            onUi(()->{
                field("sound").setBoolean(activity,false);
                field("threadId").setLong(activity,-1);
                Method show=shelf.getDeclaredMethod("show",Activity.class,dbType,long.class,cl.loadClass("dev.pico.assistant.ChatShelf$Listener"));
                show.setAccessible(true);
                preview=(Dialog)show.invoke(null,activity,db,3L,null);
            });
            read("chats",null);
            onUi(()->preview.dismiss());
            for(String sheet:new String[]{"openSettings","appearance","openTools","live"}){
                onUi(()->{
                    if(sheet.equals("live")){
                        Object live=field("livePanel").get(activity);
                        call(live,"show",new Class[0]);
                        Field d=live.getClass().getDeclaredField("dialog");
                        d.setAccessible(true);
                        preview=(Dialog)d.get(live);
                    }else{
                        call(activity,sheet,new Class[0]);
                        preview=(Dialog)field("log").get(activity);
                    }
                });
                read(sheet,null);
                if(sheet.equals("openTools")){
                    onUi(()->find(preview.findViewById(android.R.id.content),null).setText("battery"));
                    read("filtered",null);
                    onUi(()->{
                        View root=preview.findViewById(android.R.id.content);
                        if(find(root,"Check battery level")==null||find(root,"Timer status")!=null)
                            throw new AssertionError("Tool filter");
                    });
                }
                onUi(()->preview.dismiss());
            }
            preview=null;
            avatars();
            onUi(()->{
                call(activity,"openProvider",new Class[0]);
                Dialog provider=(Dialog)field("log").get(activity);
                try {
                    View root=provider.findViewById(android.R.id.content);
                    TextView high=find(root,"High");
                    if(high!=null && high.isShown()){
                        high.performClick();
                        if(!high.isSelected()||find(root,"Low").isSelected())throw new AssertionError("Effort selection");
                        results.putString("effort_ui","High selected locally, dismissed without saving");
                    }
                } finally {provider.dismiss();}
            });
            Object sky=field("sky").get(activity);
            if(android.animation.ValueAnimator.areAnimatorsEnabled() &&
                    !activity.getSystemService(android.view.accessibility.AccessibilityManager.class).isTouchExplorationEnabled()){
                ViewGroup content=activity.findViewById(android.R.id.content);
                View[] intro=new View[1];
                java.util.Set<Object> printed=new java.util.HashSet<>();
                onUi(()->{
                    Constructor<?> welcome=cl.loadClass("dev.pico.assistant.Welcome").getDeclaredConstructor(Context.class,Runnable.class,String.class,boolean.class);
                    welcome.setAccessible(true);
                    intro[0]=(View)welcome.newInstance(activity,(Runnable)()->{},"valley",true);
                    content.addView(intro[0],-1,-1);
                });
                for(int step=0;step<3;step++){
                    final float time=step+.58f;
                    onUi(()->{
                        Field animator=intro[0].getClass().getDeclaredField("clock");
                        animator.setAccessible(true);
                        ((android.animation.ValueAnimator)animator.get(intro[0])).setCurrentFraction(time/3);
                    });
                    read("intro"+step,null);
                    onUi(()->printed.add(call(((ViewGroup)intro[0]).getChildAt(0),"visibleWallpaper",new Class[0])));
                }
                if(printed.size()!=3)throw new AssertionError("Welcome rotation "+printed);
                results.putString("welcome_scenes","3 distinct prints rendered");
                // Test a separate attached Sky so changing the user's pinned background cannot
                // affect the 16-second measurement and the test never writes their preferences.
                Constructor<?> ctorSky=sky.getClass().getDeclaredConstructor(Context.class);
                ctorSky.setAccessible(true);
                View[] timer=new View[1];
                onUi(()->{
                    content.removeView(intro[0]);
                    timer[0]=(View)ctorSky.newInstance(activity);
                    content.addView(timer[0],1,1);
                    call(timer[0],"setWallpaper",new Class[]{String.class},"valley");
                    call(timer[0],"setRotating",new Class[]{boolean.class},true);
                    call(timer[0],"setActive",new Class[]{boolean.class},true);
                });
                SystemClock.sleep(1400);
                onUi(()->{
                    Object first=call(timer[0],"visibleWallpaper",new Class[0]);
                    results.putString("home_first",first+" focus="+activity.hasWindowFocus());
                    if(!"valley".equals(first))throw new AssertionError("First scene "+first);
                });
                long start=SystemClock.uptimeMillis();
                long[] focusedSince={start};
                boolean[] advanced={false};
                while(!advanced[0] && SystemClock.uptimeMillis()-start<55000){
                    SystemClock.sleep(400);
                    onUi(()->{
                        if(!(Boolean)call(timer[0],"canAnimate",new Class[0]))focusedSince[0]=SystemClock.uptimeMillis();
                        Object displayed=call(timer[0],"visibleWallpaper",new Class[0]);
                        advanced[0]="afterglow".equals(displayed);
                    });
                    if(SystemClock.uptimeMillis()-focusedSince[0]>19500)break;
                }
                onUi(()->content.removeView(timer[0]));
                results.putString("rotation",advanced[0]?"Idle Sky advanced from Valley to Pixel":
                        "No advance, foreground ms="+(SystemClock.uptimeMillis()-focusedSince[0]));
            }
            onUi(()->call(sky,"setRotating",new Class[]{boolean.class},false));
            Object initial=call(scene,"avatar",new Class[0]);
            Object[] avatars=initial.getClass().getEnumConstants();
            int index=0;
            for(String id:new String[]{"afterglow","moonprint","wildflowers","halftone","amber_tide","stones","loki","eclipse"}){
                Object avatar=avatars[++index%avatars.length];
                onUi(()->{
                    call(scene,"setAvatar",new Class[]{initial.getClass()},avatar);
                    call(sky,"setWallpaper",new Class[]{String.class},id);
                });
                SystemClock.sleep(1150);
                onUi(()->{ if(!id.equals(call(sky,"visibleWallpaper",new Class[0])))throw new AssertionError("Missing "+id); });
                read(id,null);
                read(id+"_text",SAMPLE);
                onUi(()->{
                    ((java.util.List<?>)field("history").get(activity)).clear();
                    ((java.util.List<?>)field("sources").get(activity)).clear();
                    call(activity,"showStatus",new Class[0]);
                });

            }
            if(results.getString("rotation","").startsWith("No advance"))
                throw new AssertionError(results.getString("rotation"));
        } finally {
            onUi(()->{if(preview!=null)preview.dismiss();activity.finish();});
        }
    }

    void run() throws Exception {
        try {
            onUi(() -> {
                call(field("sky").get(activity),"setWallpaper",new Class[]{String.class},"valley");
                if(field("deadline").getLong(activity)!=0) throw new AssertionError("Timer running");
                field("sound").setBoolean(activity,false);
                field("threadId").setLong(activity,-1);
            });
            boolean seen=activity.getPreferences(0).getBoolean("welcome_seen",false);
            try {
                onUi(()->{
                    Method m=activity.getClass().getDeclaredMethod("showWelcome");
                    m.setAccessible(true);
                    m.invoke(activity);
                });
                read("intro",null);
                onUi(()->{
                    View welcome=(View)field("welcome").get(activity);
                    if(welcome==null || !welcome.isShown())throw new AssertionError("Intro missing");
                    activity.onBackPressed();
                    if(field("welcome").get(activity)!=null || !activity.getPreferences(0).getBoolean("welcome_seen",false))
                        throw new AssertionError("Skip did not persist");
                });
            } finally {
                if(!seen)activity.getPreferences(0).edit().remove("welcome_seen").commit();
            }
            read("home",null);
            float before=scene.getY();
            onUi(()->{
                Method edit=activity.getClass().getDeclaredMethod("edit",String.class,boolean.class);
                edit.setAccessible(true);
                edit.invoke(activity,"Compare these two designs and suggest a simpler layout for the home page.",false);
            });
            read("editor",null);
            onUi(()->{
                View input=(View)field("input").get(activity);
                if(!input.isShown() || input.getWidth()<activity.findViewById(android.R.id.content).getWidth()*.72f)
                    throw new AssertionError("Draft too narrow");
                activity.onBackPressed();
            });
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
            if(reader.canScrollVertically(1)) throw new AssertionError("Latest short response hidden");
            if(!reader.canScrollVertically(-1))throw new AssertionError("Lost previous turns");
        } finally { test.runOnMainSync(activity::finish); }
        test.waitForIdleSync();
        launcher();
    }

    // Exercise a real launcher intent twice. Restore only the welcome flag.
    private void launcher() throws Exception {
        SharedPreferences prefs=activity.getPreferences(0);
        boolean exists=prefs.contains("welcome_seen"), seen=prefs.getBoolean("welcome_seen",false);
        Context c=test.getTargetContext();
        Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(c,"dev.pico.assistant.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        prefs.edit().remove("welcome_seen").commit();
        try {
            for(int i=0;i<2;i++) {
                Activity a=test.startActivitySync(intent);
                try {
                    if((field("welcome").get(a)!=null)!=(i==0))throw new AssertionError("Unexpected launch intro "+i);
                    if(i==0){
                        if(!android.animation.ValueAnimator.areAnimatorsEnabled() ||
                                c.getSystemService(android.view.accessibility.AccessibilityManager.class).isTouchExplorationEnabled())
                            test.runOnMainSync(a::onBackPressed);
                        long limit=SystemClock.uptimeMillis()+10000;
                        while(!prefs.getBoolean("welcome_seen",false) && SystemClock.uptimeMillis()<limit)
                            SystemClock.sleep(100);
                        if(!prefs.getBoolean("welcome_seen",false))throw new AssertionError("Intro never finished");
                    }
                } finally { test.runOnMainSync(a::finish);test.waitForIdleSync(); }
            }
            results.putString("launcher","First launch intro completed, second launch went straight home");
        } finally {
            if(exists)prefs.edit().putBoolean("welcome_seen",seen).commit();
            else prefs.edit().remove("welcome_seen").commit();
        }
    }

    void conversation() throws Exception {
        String question="What are the latest Android developer updates?";
        String body="See [Android Developers](https://developer.android.com/) and the release notes [1].\n\n"
                +"**Platform changes**\n- Browse https://developer.android.com/about/versions.\n"
                +"- Keep `https://code.example/path` as code.\n\nSources\n[1] Android releases\nhttps://developer.android.com/about/versions";
        Class<?> type=field("library").getType();
        java.lang.reflect.Constructor<?> ctor=type.getDeclaredConstructor(Context.class,String.class);
        ctor.setAccessible(true);
        Object memory=ctor.newInstance(activity,null);
        Object original=field("library").get(activity);
        IntentFilter browser=new IntentFilter(Intent.ACTION_VIEW);
        browser.addDataScheme("https");
        browser.addCategory(Intent.CATEGORY_BROWSABLE);
        Instrumentation.ActivityMonitor monitor=test.addMonitor(browser,null,true);
        SharedPreferences prefs=activity.getPreferences(0);
        boolean keep=prefs.getBoolean("keep_chats",true);
        try {
            onUi(()->{
                if(field("welcome").get(activity)!=null)activity.onBackPressed();
                field("sound").setBoolean(activity,false);
                field("library").set(activity,memory);
                field("threadId").setLong(activity,0);
                call(activity,"append",new Class[]{String.class,boolean.class},question,true);
                field("busy").setBoolean(activity,true);
                call(activity,"beginWork",new Class[]{String.class},"Waiting for Nemotron");
                call(activity,"showStatus",new Class[0]);
                call(activity,"workResult",new Class[]{String.class},"Model requested a web check");
                call(activity,"workResult",new Class[]{String.class},"Exa returned 1 source");
                call(activity,"workStage",new Class[]{String.class},"Writing a sourced answer");
            });
            read("progress",null);
            onUi(()->{
                if(find(reader,question)==null || find(reader,"Writing a sourced answer")==null || find(reader,"Exa returned 1 source")==null)
                    throw new AssertionError("Missing user prompt or step events");
                call(activity,"workPreview",new Class[]{String.class},"A partial reply");
                if(find(reader,"A partial reply")==null)throw new AssertionError("No streaming preview");
                field("busy").setBoolean(activity,false);
                field("responseSource").set(activity,"Nemotron 3.5 VL · Exa");
                reply.invoke(activity,body,true);
            });
            read("links",null);
            onUi(()->{
                if(find(reader,question)==null || find(reader,"A partial reply")!=null)throw new AssertionError("Wrong final state");
                TextView answer=(TextView)call(activity,"currentAnswer",new Class[0]);
                android.text.Spanned text=(android.text.Spanned)answer.getText();
                android.text.style.ClickableSpan[] links=text.getSpans(0,text.length(),android.text.style.ClickableSpan.class);
                if(links.length!=4 || !(answer.getMovementMethod() instanceof android.text.method.LinkMovementMethod))
                    throw new AssertionError("Link count "+links.length);
                int offset=text.toString().indexOf("Android Developers")+2;
                android.text.Layout layout=answer.getLayout();
                float x=layout.getPrimaryHorizontal(offset)+answer.getTotalPaddingLeft()-answer.getScrollX();
                float y=layout.getLineBaseline(layout.getLineForOffset(offset))+answer.getTotalPaddingTop()-answer.getScrollY();
                long now=SystemClock.uptimeMillis();
                for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
                    MotionEvent event=MotionEvent.obtain(now,now,action,x,y,0);
                    try{answer.dispatchTouchEvent(event);}finally{event.recycle();}
                }
                if(monitor.getHits()!=1)throw new AssertionError("Tap opened "+monitor.getHits()+" browser intents");
                results.putBoolean("single_link_tap",true);
                if(!text.toString().contains("Android Developers") || text.toString().contains("]("))throw new AssertionError("Markdown");
                Class<?> cls=activity.getClassLoader().loadClass("dev.pico.assistant.ReplyText");
                CharSequence inert=(CharSequence)RouteCheck.method(cls,"format",String.class).invoke(null,
                        "[tap](javascript:alert) [bad](intent://other) https://127.0.0.1/ https://a@host.example/\n```\nhttps://code.example\n```");
                if(((android.text.Spanned)inert).getSpans(0,inert.length(),android.text.style.ClickableSpan.class).length!=0)
                    throw new AssertionError("Unsafe links");
                if(keep){
                    long id=field("threadId").getLong(activity);
                    Object e=call(memory,"get",new Class[]{long.class},id);
                    if(e==null)throw new AssertionError("Missing stored conversation");
                    call(activity,"switchChat",new Class[]{e.getClass()},new Object[]{null});
                    call(activity,"switchChat",new Class[]{e.getClass()},e);
                    if(find(reader,question)==null || find(reader,text.toString())==null)throw new AssertionError("Lost saved turn");
                    results.putBoolean("reopened",true);
                }
                call(activity,"append",new Class[]{String.class,boolean.class},"Which release came first?",true);
                reply.invoke(activity,"Look at the first entry in the release notes.",true);
            });
            read("thread",null);
            onUi(()->{
                if(find(reader,question)==null || find(reader,"Which release came first?")==null || reader.canScrollVertically(1))
                    throw new AssertionError("Conversation order or scroll failed");
            });
            results.putBoolean("links_and_progress",true);
        }finally{
            test.removeMonitor(monitor);
            onUi(()->{field("library").set(activity,original);activity.finish();});
            ((android.database.sqlite.SQLiteOpenHelper)memory).close();
        }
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
            TextView shown=(TextView)call(activity,"currentAnswer",new Class[0]);
            results.putString(key,"lines="+(shown==null?0:shown.getLineCount())+" viewport="+reader.getHeight()+" avatarY="+scene.getY());
            if (text!=null && (shown==null || !shown.isShown() || !text.contentEquals(shown.getText()) || shown.getEllipsize()!=null))
                throw new AssertionError("Reply cut");
            if(!key.equals("intro") && scene.getHeight()>0 &&
                    reader.getBottom()>scene.getY()+1 && reader.getTop()<scene.getY()+scene.getHeight()-1)
                throw new AssertionError("Overlap");
            View root=preview!=null ? preview.findViewById(android.R.id.content) : key.equals("activity") ? ((Dialog)field("log").get(activity)).findViewById(android.R.id.content) : activity.findViewById(android.R.id.content);
            float scale=Math.min(1f,540f/root.getWidth());
            Bitmap frame=Bitmap.createBitmap(Math.round(root.getWidth()*scale),Math.round(root.getHeight()*scale),Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(frame);
            c.scale(scale,scale);
            root.draw(c);
            capture[0]=frame;
        });
        sendFrame(key,capture[0]);
    }

    private void sendFrame(String key,Bitmap frame){
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        frame.compress(Bitmap.CompressFormat.PNG,100,out);
        frame.recycle();
        String data=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
        for(int i=0;i<data.length();i+=8192) {
            Bundle chunk=new Bundle();
            chunk.putString("frame_"+key,data.substring(i,Math.min(i+8192,data.length())));
            test.sendStatus(1,chunk);
        }
    }
}
