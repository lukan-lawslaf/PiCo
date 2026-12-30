package dev.pico.assistant;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.*;
import android.graphics.PixelFormat;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;
import org.json.*;

/** Main-looper only. One foreground application, one owner, one operation at a time.
 * Never forward an accessibility event, screenshot or node handle to a model. */
public final class PhoneOperator extends AccessibilityService {
    private static volatile PhoneOperator service;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Session session;
    private View bar;
    private int revision;
    // Last local check only. No package, query, labels or user data in the service diagnostic.
    private String playbackStatus="idle";
    @Override protected void dump(java.io.FileDescriptor fd,java.io.PrintWriter out,String[] args){
        out.println("Playback check: "+playbackStatus);
    }
    private static final class Session {
        final Object owner;
        final String pkg;
        final Runnable stop;
        BooleanSupplier allowed;
        final Set<String> attempted=new HashSet<>();
        int window=-1, generation, actions;
        boolean waiting;
        boolean chatRow,playback,audioBeforeTap;
        int activeSamples;
        ChatRows.Target candidate;
        String progress="";
        final Map<String,String> targets=new HashMap<>();
        Session(Object owner,String pkg,Runnable stop,BooleanSupplier allowed){
            this.owner=owner;this.pkg=pkg;this.stop=stop;this.allowed=allowed;
        }
    }
    static boolean connected(){return service!=null;}
    // For a requested launch, check only the expected package. Never enumerate foreground labels.
    static boolean canVerify(Context c,String pkg){
        return service!=null && !pkg.isEmpty() && !c.getSystemService(KeyguardManager.class).isDeviceLocked()
                && c.getSystemService(PowerManager.class).isInteractive();
    }
    static String verifyFocus(String pkg){
        PhoneOperator op=service;
        if(op==null || !canVerify(op,pkg))return "";
        AccessibilityNodeInfo root=null;
        try{
            root=op.foreground();
            if(root==null || !pkg.contentEquals(String.valueOf(root.getPackageName())) || !root.isVisibleToUser())return "";
            if(pkg.equals(OperatorApps.rowsPackage(op)) && OperatorApps.rowsEnabled(op) && ChatRows.list(root))
                return "WhatsApp chat list is in front.";
            String title=OperatorApps.title(op,pkg);
            return (title.isEmpty()?"The requested app":title)+" is in front.";
        }catch(RuntimeException unavailable){return "";}
        finally{if(root!=null)root.recycle();}
    }
    static boolean owns(Object owner){return service!=null && service.session!=null && service.session.owner==owner;}
    static void close(Object owner){if(owns(owner))service.clear(false);}
    static void stop(){if(service!=null)service.clear(true);}
    static void disable(){stop();if(service!=null)service.disableSelf();}
    static void local(MainActivity a,String goal,String query){
        String name=OperatorApps.title(a,OperatorApps.selected(a));
        new Local(a,goal,query).send(OperatorScreen.OPEN,"app",name);
    }
    /** The user directly chooses a visible node. This path never constructs an online client. */
    private static final class Local {
        final MainActivity a;
        final String goal,query;
        Local(MainActivity a,String goal,String query){this.a=a;this.goal=goal;this.query=query;}
        void send(String action,String... pairs){
            try{
                JSONObject args=new JSONObject();
                for(int i=0;i<pairs.length;i+=2)args.put(pairs[i],pairs[i+1]);
                dispatch(this,new ToolCall(action,args),false,
                        ()->!a.isDestroyed() && !a.isFinishing() && a.getPreferences(0).getBoolean("needle_enabled",true),
                        ()->{},outcome->{
                            if(!outcome.ok || !owns(this)){Toast.makeText(a,outcome.message,Toast.LENGTH_SHORT).show();return;}
                            service.localPanel(this,outcome.json().optJSONArray("controls"));
                        });
            }catch(JSONException invalid){close(this);}
        }
    }
    private void localPanel(Local local,JSONArray rows){
        Session s=session;
        LinearLayout panel=Panels.box(this,false),list=Panels.box(this,false);
        panel.addView(controls(s));
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);
            String target=row.optString("target"),actions=row.optString("actions");
            if(actions.contains("tap"))list.addView(button(row.optString("label"),Panels.TEXT,
                    ()->local.send(OperatorScreen.TAP,"target",target)));
            if(actions.contains("scroll"))for(String direction:new String[]{"down","up"})
                list.addView(button("Scroll "+direction,Panels.ACCENT,
                        ()->local.send(OperatorScreen.SCROLL,"target",target,"direction",direction)));
            if(actions.contains("search") && !local.query.isEmpty())list.addView(button("Fill search",Panels.ACCENT,
                    ()->local.send(OperatorScreen.SEARCH,"target",target,"text",local.query)));
        }
        if(!local.goal.isEmpty() && list.getChildCount()>0) suggest(s,local.goal,list);
        list.addView(button("Refresh controls",Panels.ACCENT,()->local.send(OperatorScreen.OPEN,"app",OperatorApps.title(this,s.pkg))));
        ScrollView scroll=new ScrollView(this);scroll.addView(list);
        panel.addView(scroll,Panels.dp(this,238),Math.min(Panels.dp(this,275),getResources().getDisplayMetrics().heightPixels/2));
        show(panel);
    }
    private void suggest(Session s,String goal,LinearLayout list){
        int generation=s.generation;
        JSONArray labels=new JSONArray();
        for(int i=0;i<Math.min(list.getChildCount(),14);i++)
            labels.put((i+1)+". "+((TextView)list.getChildAt(i)).getText());
        new Thread(()->{
            try{
                int i=new Lfm(this,false).suggestControl(goal,labels);
                if(i>=0)main.post(()->{
                    if(session!=s || generation!=s.generation || s.waiting)return;
                    TextView pick=(TextView)list.getChildAt(i);
                    pick.setText("Suggested · "+pick.getText());
                    pick.setTextColor(Panels.MINT);
                    pick.requestRectangleOnScreen(new android.graphics.Rect(0,0,pick.getWidth(),pick.getHeight()));
                });
            }catch(Exception | LinkageError unavailable){/* Manual local controls remain usable. */}
        },"Pico-local-suggestion").start();
    }
    @Override protected void onServiceConnected(){service=this;}
    // A non-focusable accessibility overlay can briefly be Android's active window.
    // Only inspect the focused application. Never walk other apps or the keyboard.
    private AccessibilityNodeInfo foreground(){
        if(Build.VERSION.SDK_INT>=33)clearCache();
        List<AccessibilityWindowInfo> windows=getWindows();
        try{
            for(AccessibilityWindowInfo window:windows){
                if(window.isFocused()){
                    if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)return null;
                    return window.getRoot();
                }
            }
        }finally{for(AccessibilityWindowInfo window:windows)window.recycle();}
        return getRootInActiveWindow();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        // Never collect ambient screen contents. Stop promptly on a switch to a different app.
        Session s=session;
        if(s!=null && s.window>=0 && event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && !s.pkg.equals(String.valueOf(event.getPackageName()))){
            main.postDelayed(()->{
                if(session!=s)return;
                AccessibilityNodeInfo n=foreground();
                if(n==null || !s.pkg.equals(String.valueOf(n.getPackageName())))clear(true);
                if(n!=null)n.recycle();
            },300);
        }
    }
    @Override public void onInterrupt(){clear(true);}
    @Override public boolean onUnbind(Intent intent){disconnect();return super.onUnbind(intent);}
    @Override public void onDestroy(){disconnect();super.onDestroy();}
    private void disconnect(){if(service==this)service=null;clear(true);}
    private void clear(boolean abort){
        Session s=session;session=null;
        if(s!=null && s.candidate!=null){s.candidate.release();s.candidate=null;}
        main.removeCallbacksAndMessages(null);
        if(bar!=null){
            try{getSystemService(WindowManager.class).removeViewImmediate(bar);}catch(RuntimeException ignored){}
            bar=null;
        }
        if(abort && s!=null){if(s.playback)playbackStatus="interrupted";s.stop.run();}
    }

    private TextView button(String text,int color,Runnable run){
        TextView view=Panels.label(this,text,15,color,true);
        int d=Panels.dp(this,12);
        view.setGravity(Gravity.CENTER);
        view.setPadding(d,d, d,d);
        view.setMinHeight(d*4);
        view.setOnClickListener(v->run.run());
        return view;
    }
    private void show(LinearLayout panel){
        WindowManager wm=getSystemService(WindowManager.class);
        if(bar!=null)wm.removeViewImmediate(bar);
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(-2,-2,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.END;p.y=Panels.dp(this,12);p.x=Panels.dp(this,10);
        panel.setBackground(Panels.rounded(this,0xff161929,22));
        bar=panel;wm.addView(panel,p);
    }
    private LinearLayout controls(Session s){
        LinearLayout line=new LinearLayout(this);
        line.addView(button("Pico · "+OperatorApps.title(this,s.pkg)+(s.progress.isEmpty()?"":"\n"+s.progress),Panels.ACCENT,()->{
            if(session==s && bar!=null){
                WindowManager.LayoutParams p=(WindowManager.LayoutParams)bar.getLayoutParams();
                p.gravity=Gravity.END|((p.gravity&Gravity.VERTICAL_GRAVITY_MASK)==Gravity.TOP?Gravity.BOTTOM:Gravity.TOP);
                getSystemService(WindowManager.class).updateViewLayout(bar,p);
            }
        }));
        line.addView(button("Stop",0xffff9090,()->{if(session==s)clear(true);}));
        return line;
    }

    static void dispatch(Object owner,ToolCall step,boolean review,BooleanSupplier allowed,Runnable stop,
                         Consumer<DeviceStep.Outcome> result){
        dispatch(owner,step,review,allowed,stop,result,false);
    }
    static void dispatch(Object owner,ToolCall step,boolean review,BooleanSupplier allowed,Runnable stop,
                         Consumer<DeviceStep.Outcome> result,boolean attachOnly){
        PhoneOperator op=service;
        if(op==null){result.accept(DeviceStep.Outcome.fail("Enable Pico phone operator in Android Accessibility."));return;}
        try{op.begin(owner,step,review,allowed,stop,result,attachOnly);}
        catch(RuntimeException error){
            if(owns(owner))op.clear(false);
            result.accept(DeviceStep.Outcome.fail("Android blocked the operator. Check the selected app and permissions."));
        }
    }
    private boolean valid(Session s){
        return session==s && service==this && s.allowed.getAsBoolean()
                && (s.playback?OperatorApps.localPlayback(this):s.chatRow?OperatorApps.rowsEnabled(this) && s.pkg.equals(OperatorApps.rowsPackage(this)):s.pkg.equals(OperatorApps.selected(this)))
                && getSystemService(PowerManager.class).isInteractive()
                && !getSystemService(KeyguardManager.class).isDeviceLocked();
    }
    static DeviceStep.Outcome navigate(String action){
        PhoneOperator op=service;
        if(op==null || op.session!=null || op.getSystemService(KeyguardManager.class).isDeviceLocked()
                || !op.getSystemService(PowerManager.class).isInteractive())
            return DeviceStep.Outcome.fail("Navigation unavailable. Check the phone operator and unlock the phone.");
        boolean ok=false;
        try{
            switch(action){
                case "home":ok=op.performGlobalAction(GLOBAL_ACTION_HOME);break;
                case "recents":ok=op.performGlobalAction(GLOBAL_ACTION_RECENTS);break;
                case "back":ok=op.performGlobalAction(GLOBAL_ACTION_BACK);break;
                case "scroll_up":case "scroll_down":{
                    AccessibilityNodeInfo root=op.foreground();
                    if(root==null)break;
                    String pkg=String.valueOf(root.getPackageName());
                    if(pkg.equals("com.android.systemui") || pkg.endsWith(".permissioncontroller")){root.recycle();break;}
                    OperatorScreen screen=OperatorScreen.read(root,pkg);
                    if(screen==null)break;
                    try{
                        OperatorScreen.Item largest=null;
                        for(OperatorScreen.Item item:screen.items)
                            if(item.scroll && (largest==null || item.bounds.height()>largest.bounds.height()))largest=item;
                        if(largest!=null)ok=largest.perform(new ToolCall(OperatorScreen.SCROLL,new JSONObject()
                                .put("direction",action.equals("scroll_up")?"up":"down")));
                    }finally{screen.release();}
                    break;
                }
            }
        }catch(Exception ignored){return DeviceStep.Outcome.fail("Android interrupted navigation.");}
        return ok?DeviceStep.Outcome.done("Android accepted "+action.replace('_',' ')+"."):
                DeviceStep.Outcome.fail("No available navigation control. Nothing else was attempted.");
    }

    static void play(Object owner,String pkg,String query,BooleanSupplier allowed,Consumer<DeviceStep.Outcome> result){
        PhoneOperator op=service;
        if(op==null || op.session!=null || !OperatorApps.localPlayback(op) || !OperatorApps.isPlayer(pkg)
                || !OperatorApps.choices(op).containsKey(pkg) || query.trim().isEmpty() || query.length()>500){
            result.accept(DeviceStep.Outcome.fail("Local playback unavailable. Check the phone operator."));return;
        }
        Session s=new Session(owner,pkg,()->result.accept(DeviceStep.Outcome.fail("Playback check stopped.")),allowed);
        s.playback=true;
        op.playbackStatus="launch requested";
        op.session=s;
        if(!op.valid(s)){op.clear(true);return;}
        try{
            s.progress="Finding your track";op.show(op.controls(s));
            Intent intent=ExtraControls.musicIntent(query).setPackage(pkg);
            // These players advertise MEDIA_PLAY_FROM_SEARCH but may only resume their home page.
            // ACTION_SEARCH brings up their actual result controls on the tested versions.
            boolean youtube=pkg.equals("com.google.android.youtube") || pkg.equals("com.google.android.apps.youtube.music");
            if(youtube || intent.resolveActivity(op.getPackageManager())==null){
                Intent search=new Intent(Intent.ACTION_SEARCH).putExtra(android.app.SearchManager.QUERY,query).setPackage(pkg);
                if(search.resolveActivity(op.getPackageManager())!=null)intent=search;
            }
            op.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            op.main.postDelayed(()->op.checkPlayer(s,query,result,0,0,""),550);
        }catch(RuntimeException error){op.fail(s,result,"The player could not start this search.");}
    }
    // 0 search, 1 selected, 3 revealed hidden video controls, 2 pressed Play (observe only).
    private void checkPlayer(Session s,String query,Consumer<DeviceStep.Outcome> result,int round,int stage,String previous){
        if(session!=s)return;
        if(!valid(s)){clear(true);return;}
        OperatorScreen screen=null;
        try{
            AccessibilityNodeInfo root=foreground();
            if(root!=null && s.pkg.contentEquals(String.valueOf(root.getPackageName()))){
                s.window=root.getWindowId();
                screen=OperatorScreen.read(root,s.pkg,true);
            }else if(root!=null)root.recycle();
            String key="";
            boolean ambiguous=false;
            playbackStatus=stage+(root==null?" / no application":s.window<0?" / different app":" / no usable view");
            if(screen!=null){
                if(stage==0 && round==0){s.progress="Checking results";updateBar(s);}
                MediaMatch match=new MediaMatch(screen,query,stage>0);
                ambiguous=match.ambiguous;
                playbackStatus=stage+" / "+(ambiguous?"ambiguous":match.playing?"player active":
                        match.target==null?match.observation:match.playButton?"play button":match.reveal?"player overlay":"matching row");
                boolean audio=getSystemService(android.media.AudioManager.class).isMusicActive();
                // Some video players hide transport controls immediately. A transition to
                // sustained audio is evidence of a start, but cannot identify the recording.
                if(stage>0 && !s.audioBeforeTap && audio)s.activeSamples++;else s.activeSamples=0;
                if(!match.playing && s.activeSamples>=3){
                    playbackStatus=stage+" / audio started after selection";
                    clear(false);
                    result.accept(DeviceStep.Outcome.done("Selected “"+query+"”. Audio started. The player didn’t confirm the title."));
                    return;
                }
                if(match.playing){
                    if(!"Confirming playback".equals(s.progress)){s.progress="Confirming playback";updateBar(s);}
                    if(audio || round>=15){
                        playbackStatus=stage+" / "+(audio?"player and audio active":"player active, audio unverified");
                        clear(false);
                        result.accept(DeviceStep.Outcome.done("The player shows “"+query+"” playing."+
                                (audio?" Audio is active.":" Audio output unverified.")));return;
                    }
                }else if(match.target!=null && !match.ambiguous && (stage==0 ||
                        (match.playButton && (stage==1 || stage==3)) ||
                        (match.reveal && stage==1 && round>=4 && !audio))){
                    key=match.key;
                    if(key.equals(previous) && valid(s) && focused(s.pkg)){
                        s.audioBeforeTap=audio;s.activeSamples=0;
                        boolean accepted=match.target.perform(new ToolCall(OperatorScreen.TAP,new JSONObject()));
                        if(!accepted && match.reveal)accepted=revealVideoControls(s,match.target);
                        if(!accepted){
                            playbackStatus=stage+" / control rejected";
                            fail(s,result,"The control changed or declined the action. Playback unverified.");return;
                        }
                        s.progress=match.reveal?"Checking player controls":match.playButton?"Checking playback":"Track selected · Checking playback";
                        updateBar(s);
                        int next=match.reveal?3:match.playButton?2:1;
                        main.postDelayed(()->checkPlayer(s,query,result,0,next,""),650);return;
                    }
                }
            }
            if(round>=16){
                playbackStatus+=" / timed out";
                fail(s,result,stage>0?
                        "Selected the track. I couldn’t verify playback.":ambiguous?
                        "Several results match. No selection was made.":screen==null?
                        "The player did not expose usable controls. Playback unverified.":
                        "No single playable match. Try the exact title and artist.");return;
            }
            String candidate=key;
            main.postDelayed(()->checkPlayer(s,query,result,round+1,stage,candidate),320);
        }catch(RuntimeException unavailable){fail(s,result,"The player view changed. Playback unverified.");}
        finally{if(screen!=null)screen.release();}
    }
    // YouTube exposes a clickable overlay that rejects ACTION_CLICK on some versions.
    // No coordinates from tools. Reacquire this exact overlay and reveal its controls once.
    private boolean revealVideoControls(Session s,OperatorScreen.Item expected){
        if(!valid(s) || !s.playback || !"com.google.android.youtube".equals(s.pkg)
                || !"com.google.android.youtube:id/player_overlays".equals(expected.id)
                || getSystemService(android.media.AudioManager.class).isMusicActive())return false;
        AccessibilityNodeInfo root=foreground();
        if(root==null)return false;
        try{
            if(root.getWindowId()!=s.window || !s.pkg.contentEquals(String.valueOf(root.getPackageName())))return false;
            List<AccessibilityNodeInfo> views=root.findAccessibilityNodeInfosByViewId(expected.id);
            try{
                if(views.size()!=1)return false;
                AccessibilityNodeInfo overlay=views.get(0);
                android.graphics.Rect rect=new android.graphics.Rect();
                overlay.getBoundsInScreen(rect);
                if(!rect.equals(expected.bounds) || rect.width()<Panels.dp(this,180) || rect.height()<Panels.dp(this,100)
                        || !overlay.isVisibleToUser() || !overlay.isEnabled() || !overlay.isClickable()
                        || !s.pkg.contentEquals(String.valueOf(overlay.getPackageName())) || overlay.getWindowId()!=s.window
                        || OperatorScreen.privateNode(overlay) || !expected.nativeLabel.equals(OperatorScreen.label(overlay,false)))return false;
                android.graphics.Path point=new android.graphics.Path();
                point.moveTo(rect.exactCenterX(),rect.top+rect.height()*.30f);
                android.accessibilityservice.GestureDescription gesture=new android.accessibilityservice.GestureDescription.Builder()
                        .addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(point,0,65)).build();
                return dispatchGesture(gesture,null,null);
            }finally{for(AccessibilityNodeInfo view:views)view.recycle();}
        }finally{root.recycle();}
    }

    private boolean focused(String pkg){
        AccessibilityNodeInfo root=foreground();
        if(root==null)return false;
        try{return pkg.equals(String.valueOf(root.getPackageName()));}finally{root.recycle();}
    }
    private void begin(Object owner,ToolCall step,boolean review,BooleanSupplier allowed,Runnable stop,Consumer<DeviceStep.Outcome> result,boolean attachOnly){
        boolean chatRow=ChatRows.TOOL.equals(step.name);
        String pkg=chatRow?OperatorApps.rowsPackage(this):OperatorApps.selected(this);
        boolean inspect=OperatorScreen.OPEN.equals(step.name);
        boolean player="play_music".equals(step.name);
        if(pkg.isEmpty() || !OperatorApps.valid(step) || (player && !OperatorApps.scopedMusic(this,step))
                || (inspect && !OperatorApps.title(this,pkg).equals(step.args.optString("app")))){
            result.accept(DeviceStep.Outcome.fail("Choose a supported app in Pico's phone operator settings."));return;
        }
        boolean fresh=session==null;
        if(fresh && !OperatorScreen.first(step.name) && !player){result.accept(DeviceStep.Outcome.fail("Inspect the selected app first."));return;}
        if(!fresh && player){result.accept(DeviceStep.Outcome.fail("Playback can only start a new operator task."));return;}
        if(attachOnly && !focused(pkg)){
            if(owns(owner))clear(false);
            result.accept(DeviceStep.Outcome.fail("The requested app is not in front. No control was tapped."));return;
        }
        if(fresh){
            session=new Session(owner,pkg,stop,allowed);
            session.chatRow=chatRow;
            main.postDelayed(()->clear(true),120000);
        }
        Session s=session;
        if(s.owner!=owner || s.waiting || s.chatRow!=chatRow || !s.pkg.equals(pkg)){
            result.accept(DeviceStep.Outcome.fail("Another operation is active."));return;
        }
        // Each call has its own cancellation token even though the turn owns the same screen.
        s.allowed=allowed;
        if(!valid(s) || ++s.actions>12){clear(false);result.accept(DeviceStep.Outcome.fail("Operator access expired."));return;}
        s.waiting=true;
        if(!(owner instanceof Local))s.progress="Step "+s.actions+" · "+(chatRow?"Chat "+step.args.optInt("position"):inspect?"Reading controls":DeviceStep.title(step));
        Runnable run=()->{
            if(session!=s || !s.waiting)return;
            if(!valid(s)){clear(true);return;}
            try{
                if(attachOnly && !focused(pkg)){fail(s,result,"The requested app lost focus. Stopped.");return;}
                if(fresh || review || s.owner instanceof Local)show(controls(s));
                else updateBar(s);
                if(player){
                    Intent music=ExtraControls.musicIntent(step.args.optString("query").trim()).setPackage(pkg);
                    startActivity(music.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    main.postDelayed(()->observe(s,result,"music_requested_playback_unverified",12,null,null),850);
                    return;
                }
                if(fresh && !attachOnly && !focused(pkg)){
                    Intent launch=getPackageManager().getLaunchIntentForPackage(pkg);
                    if(launch==null){fail(s,result,"Selected app unavailable.");return;}
                    startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                }
                if(chatRow)main.postDelayed(()->openRow(s,result,step.args.optInt("position"),10,false),attachOnly?0:450);
                else if(fresh)main.postDelayed(()->observe(s,result,"inspected",12,null,null),attachOnly?0:450);
                else if(inspect)observe(s,result,"inspected",4,null,null);
                else act(s,step,result);
            }catch(RuntimeException error){fail(s,result,"Android interrupted the task. Outcome unknown.");}
        };
        if(!review){run.run();return;}
        LinearLayout panel=Panels.box(this,false);
        panel.addView(controls(s));
        String preview=DeviceStep.preview(new ToolCall[]{step});
        if(chatRow)preview+="\nOpening the chat may mark messages as read.";
        else if(!inspect)preview+="Target · "+s.targets.getOrDefault(step.args.optString("target"),"Unavailable").split("\n",2)[0];
        TextView summary=Panels.label(this,preview,14,Panels.TEXT,false);
        summary.setMaxWidth(Panels.dp(this,290));summary.setMaxLines(8);
        summary.setPadding(24,12,24,12);panel.addView(summary);
        panel.addView(button("Allow this step",Panels.ACCENT,run));
        show(panel);
    }
    private void updateBar(Session s){
        if(bar instanceof LinearLayout && ((LinearLayout)bar).getChildAt(0) instanceof TextView){
            ((TextView)((LinearLayout)bar).getChildAt(0)).setText("Pico · "+OperatorApps.title(this,s.pkg)+"\n"+s.progress);
        }
    }
    /** Two matching observations before one tap. Post-action polling can only observe. */
    private void openRow(Session s,Consumer<DeviceStep.Outcome> result,int position,int retries,boolean tapped){
        if(session!=s)return;
        if(!valid(s)){clear(true);return;}
        AccessibilityNodeInfo root=null;
        try{
            root=foreground();
            if(root!=null && s.pkg.equals(String.valueOf(root.getPackageName()))){
                s.window=root.getWindowId();
                if(tapped){
                    if(ChatRows.conversation(root)){
                        clear(false);
                        result.accept(DeviceStep.Outcome.done("Tapped visible chat "+position+". Conversation view detected."));return;
                    }
                }else{
                    ChatRows.Target next=ChatRows.find(root,s.pkg,position);
                    if(next!=null){
                        if(s.candidate!=null){
                            try{
                                if(!next.same(s.candidate)){fail(s,result,"The chat list moved. No chat was opened.");return;}
                                if(!valid(s) || !next.open(s.pkg)){fail(s,result,"The chat is no longer available. No second tap was attempted.");return;}
                            }finally{next.release();}
                            s.progress="Checking chat view";updateBar(s);
                            main.postDelayed(()->openRow(s,result,position,6,true),350);return;
                        }
                        s.candidate=next;
                    }else if(s.candidate!=null){
                        fail(s,result,"The chat list changed. No chat was opened.");return;
                    }
                }
            }else if(s.window>=0){
                fail(s,result,tapped?"Tap accepted. The app changed before verification.":"WhatsApp lost focus before the tap.");return;
            }
            if(retries>0)main.postDelayed(()->openRow(s,result,position,retries-1,tapped),250);
            else fail(s,result,tapped?"Tap accepted. Could not confirm the conversation. Do not repeat it.":
                    "That chat position is not visible on the WhatsApp chat list. No tap was made.");
        }catch(RuntimeException exception){fail(s,result,"Could not verify WhatsApp navigation. Check the screen before retrying.");}
        finally{if(root!=null)root.recycle();}
    }
    private void fail(Session s,Consumer<DeviceStep.Outcome> result,String reason){
        if(session!=s)return;
        clear(false);result.accept(DeviceStep.Outcome.fail(reason));
    }
    private void act(Session s,ToolCall step,Consumer<DeviceStep.Outcome> result){
        String target=step.args.optString("target");
        String signature=s.targets.get(target);
        OperatorScreen screen=OperatorScreen.read(foreground(),s.pkg);
        if(screen==null){fail(s,result,"The app changed or contains protected fields. Stopped.");return;}
        try {
            OperatorScreen.Item match=null;
            if(s.window==screen.window && signature!=null){
                for(OperatorScreen.Item item:screen.items)
                    if(signature.equals(item.label+"\n"+item.key())){match=item;break;}
            }
            s.targets.clear();
            if(match==null){
                deliver(s,screen,result,"stale_target_not_run");return;
            }
            String before=screen.describe(0).toString();
            String attempt=step.name+"\n"+signature+"\n"+before+"\n"+step.args.optString("direction");
            if(!(s.owner instanceof Local) && !s.attempted.add(attempt)){
                fail(s,result,"The same action was already attempted on this screen. Check the app before retrying.");return;
            }
            boolean accepted=match.perform(step);
            if(!accepted){deliver(s,screen,result,"rejected_not_run");return;}
            main.postDelayed(()->observe(s,result,"accepted",5,before,null),450);
        }catch(Exception invalid){fail(s,result,"Could not verify the action. Do not repeat it.");}
        finally{screen.release();}
    }
    private void observe(Session s,Consumer<DeviceStep.Outcome> result,String status,int retries,String before,String prior){
        if(session!=s)return;
        if(!valid(s)){clear(true);return;}
        OperatorScreen screen=null;
        try{
            screen=OperatorScreen.read(foreground(),s.pkg);
            String current=screen==null?null:screen.describe(0).toString();
            boolean empty=current==null || "[]".equals(current);
            boolean unchanged=!empty && current.equals(before);
            // During an activity transition Android can expose just the heading.
            // Poll the observation only. Never repeat the action to settle the UI.
            // Labels can remain identical while the launch animation moves targets.
            String layout=empty?null:screen.layout();
            boolean stable=!empty && layout.equals(prior);
            if((!stable || unchanged || (before==null && screen.items.stream().noneMatch(i->i.tap||i.scroll||i.search))) && retries>0){
                main.postDelayed(()->observe(s,result,status,retries-1,before,layout),300);return;
            }
            if(!stable){fail(s,result,"No stable view of the selected app. Completion unverified.");return;}
            deliver(s,screen,result,before==null?status:unchanged?"accepted_no_visible_change":"accepted_screen_changed");
        }catch(Exception unavailable){fail(s,result,"No reliable screen observation. Completion unverified.");}
        finally{if(screen!=null)screen.release();}
    }
    private void deliver(Session s,OperatorScreen screen,Consumer<DeviceStep.Outcome> result,String status)throws JSONException{
        if(!valid(s)){clear(true);return;}
        s.window=screen.window;s.generation=++revision;s.targets.clear();
        for(int i=0;i<screen.items.size();i++){
            OperatorScreen.Item item=screen.items.get(i);
            if(!item.actions().isEmpty() && (!item.label.isEmpty() || item.scroll))
                s.targets.put(revision+"."+(i+1),item.label+"\n"+item.key());
        }
        JSONArray rows=screen.describe(revision);
        s.waiting=false;
        if(!(s.owner instanceof Local)){s.progress="Step "+s.actions+" · "+rows.length()+" items";updateBar(s);}
        result.accept(DeviceStep.Outcome.screen(status,rows));
    }
}
