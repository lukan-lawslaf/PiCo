package dev.pico.assistant;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;

import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.*;

import static dev.pico.assistant.Art.*;

public final class MainActivity extends Activity implements SpeechIO.Listener {
    private static final int MUTED = 0xffcacbe6, SURFACE = 0xff1b1c33, STROKE = 0xff32344b;
    private static final int MATCH = -1, WRAP = -2;
    private static final ExecutorService model = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ArrayList<String> history = new ArrayList<>();
    private LinearLayout root, controls, composer, shortcuts, copy;
    private TextView heading, note, caption, cancel, offline;
    private Icon speaker, action, sendButton;
    private Scene scene;
    private EditText input;
    private boolean editing;
    private int total;
    private Dialog log;
    private SpeechIO speech;
    private boolean sound, listening, checkingMic, busy, resumed;
    private String lastRoute = "";
    private long deadline;
    private final Runnable tick = this::refreshTimer;
    private final Runnable releaseChat = () -> model.execute(Lfm::release);
    private Lfm chat;
    private boolean generating, chatReply;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        speech = new SpeechIO(this, this);
        sound = getPreferences(0).getBoolean("sound", true);
        root = box(false);
        root.setFocusableInTouchMode(true);
        root.setBackgroundColor(Valley.NIGHT);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() |
                        WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                root.setPadding(bars.left, 0, bars.right, bars.bottom);
                safeTop=bars.top;
                stage.requestLayout();
            }
            return insets;
        });
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else root.setFitsSystemWindows(true);
        buildStage();
        buildDock();
        buildComposer();
        setContentView(root);
        root.requestFocus();
        if (state != null) {

            chatReply = state.getBoolean("chatReply");
            ArrayList<String> saved = state.getStringArrayList("chat");
            if (saved != null) for (String msg : saved) append(msg.substring(1), msg.startsWith("U"));
            String savedDraft=state.getString("draft","");
            if (!savedDraft.isEmpty() || state.getBoolean("editing")) edit(savedDraft,false);
        }
    }

    private int dp(int n) {
        return n <= 0 ? n : Math.round(n * getResources().getDisplayMetrics().density);
    }
    private LinearLayout box(boolean horizontal) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER_VERTICAL);
        return b;
    }
    private TextView label(String text, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    private GradientDrawable surface(int color, int radius, int border) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (border != 0) g.setStroke(dp(1),border);
        return g;
    }
    private void button(View v, GradientDrawable bg, String name, Runnable click) {
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x30ffffff),bg,null));
        v.setContentDescription(name);
        v.setOnClickListener(unused -> click.run());
        v.setFocusable(true);
    }
    private void space(LinearLayout parent, int height) {
        parent.addView(new Space(this),dp(1),dp(height));
    }
    private int safeTop;
    private FrameLayout stage;
    private ScrollView reader;
    private Sky sky;
    private boolean showingReply;
    private int avatarTop=-1;

    private void buildStage() {
        LinearLayout bar = box(true);
        copy = box(false);
        copy.setGravity(Gravity.CENTER);
        stage = new FrameLayout(this) {
            private int readingTop;
            @Override protected void onMeasure(int wSpec,int hSpec) {
                super.onMeasure(wSpec,hSpec);
                int h=getMeasuredHeight(), w=getMeasuredWidth();
                int top=safeTop+dp(6)+bar.getMeasuredHeight();
                int free=Math.max(0,h-top);
                boolean tiny=free<dp(180);
                int reserved=tiny ? 0 : Math.min(dp(138),free/3);
                int margin=Math.min(dp(18),free/14);
                int width=Math.min(w,dp(590));
                int limit=Math.max(0,free-reserved-margin);
                reader.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST));
                int textHeight=reader.getMeasuredHeight();
                readingTop=top+Math.min(Math.max(margin,(int)(h*.258f)-textHeight/2-top),
                        free-reserved-textHeight);
                int room=h-readingTop-textHeight;
                int size=tiny ? 0 : Math.min(dp(180),Math.min(room,(int)(w*.48f)));
                scene.measure(MeasureSpec.makeMeasureSpec(size*200/166,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(size,MeasureSpec.EXACTLY));
            }
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
                super.onLayout(changed,l,t,r,b);
                int h=getHeight();
                bar.offsetTopAndBottom(safeTop+dp(6));
                reader.offsetTopAndBottom(readingTop);
                int bottom=readingTop+reader.getMeasuredHeight();
                sky.shadeThrough(bottom,Math.max(dp(42),Math.min(dp(108),h-bottom)));
                int avatarH=scene.getHeight();
                int target=Math.max(bottom,(int)(h*.536f)-avatarH/2);
                if (showingReply) target=Math.max(target,(int)(h*.47f)+reader.getHeight()/2-avatarH/2);
                target=Math.min(h-avatarH,target);
                // Move the actual clickable view so its touch target follows it.
                if (target!=avatarTop) {
                    scene.animate().cancel();
                    if (avatarTop<0 || Math.abs(target-avatarTop)>dp(310) || avatarH==0 || !android.animation.ValueAnimator.areAnimatorsEnabled()) {
                        scene.setTranslationY(target);
                    } else {
                        scene.animate().translationY(target).setDuration(360)
                                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
                    }
                    avatarTop=target;
                }
            }
        };
        root.addView(stage,new LinearLayout.LayoutParams(MATCH,0,1));
        sky=new Sky(this);
        stage.addView(sky,MATCH,MATCH);
        scene=new Scene(this);
        stage.addView(scene,new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        bar.setPadding(dp(23),0,dp(18),0);
        bar.addView(new Wordmark(this),dp(65),dp(48));
        bar.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
        View dot = new View(this);
        dot.setBackground(surface(0xff76f5c4,5,0));
        bar.addView(dot,dp(7),dp(7));
        offline=label("Offline",13,0xffd5dcf5,true);
        offline.setPadding(dp(8),0,dp(16),0);
        bar.addView(offline);
        speaker = new Icon(this,"sound",INK,21);
        button(speaker,surface(0x50262b4c,26,0x23494977),"Voice replies",() -> {
            sound=!sound;
            getPreferences(0).edit().putBoolean("sound",sound).apply();
            if(!sound)speech.stopSpeaking();
            updateSpeaker();
            toast(sound ? "Voice replies on" : "Voice replies off");
        });
        updateSpeaker();
        bar.addView(speaker,dp(48),dp(48));
        stage.addView(bar,MATCH,WRAP);
        heading=label("",36,INK,true);
        heading.setGravity(Gravity.CENTER);
        heading.setLetterSpacing(-.04f);
        heading.setIncludeFontPadding(false);
        heading.setFontFeatureSettings("tnum");
        heading.setShadowLayer(dp(4),0,dp(1),0xb5090b26);
        note=label("",17,MUTED,false);
        note.setGravity(Gravity.CENTER);
        note.setLineSpacing(dp(3),1.06f);
        note.setIncludeFontPadding(false);
        note.setShadowLayer(dp(3),0,dp(1),0xc0090b26);
        note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        copy.setPadding(dp(25),dp(6),dp(25),dp(10));
        copy.addView(heading,MATCH,WRAP);
        copy.addView(note,MATCH,WRAP);
        reader=new ScrollView(this);
        reader.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        reader.setVerticalScrollBarEnabled(true);
        reader.setScrollbarFadingEnabled(false);
        if (Build.VERSION.SDK_INT>=29) {
            reader.setScrollBarSize(dp(2));
            reader.setVerticalScrollbarThumbDrawable(surface(0x99eee7ff,2,0));
        }
        reader.setVerticalFadingEdgeEnabled(true);
        reader.setFadingEdgeLength(dp(12));
        reader.addView(copy,MATCH,WRAP);
        stage.addView(reader,new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
    }

    private void updateSpeaker() {
        speaker.setIcon(sound ? "sound" : "muted");
        speaker.setContentDescription(sound ? "Mute voice replies" : "Enable voice replies");
    }
    private void showStatus() {
        int h=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String title=h<5?"Hey, night owl":h<12?"Good morning":h<17?"Good afternoon":"Good evening";
        String detail="What can I do for you?";
        int size=33;
        String last=history.isEmpty()?"":history.get(history.size()-1);
        if(checkingMic){
            title="Getting ready…";
            detail="Checking offline English";
        } else if(listening){
            title="Listening…";
            detail="Tap stop when you’re done";
        } else if(busy) {
            title=generating ? "Thinking…" : "One moment…";
            detail="";
        } else if(deadline>0) {
            int s=remaining();
            title=s>=3600 ? String.format(Locale.US,"%d:%02d:%02d",s/3600,s/60%60,s%60)
                    : String.format(Locale.US,"%02d:%02d",s/60,s%60);
            size=s>=3600?46:56;
            detail=last.startsWith("P") && !last.startsWith("PTimer started") ? last.substring(1)
                    : "Timer set for "+duration(total);
        } else if(last.startsWith("P")){
            String reply=last.substring(1);
            if(chatReply) {
                title="";
                size=27;
                detail=reply;
            } else if(reply.startsWith("Time’s up")) {
                title="Time’s up!";
                detail="Your timer has finished.";
            } else if(reply.length()<34) {
                title=reply;
                size=reply.length()>19?26:32;
                detail="What’s next?";
            } else {
                title="";
                size=27;
                detail=reply;
            }
        }
        showingReply=last.startsWith("P") && !busy && !listening && !checkingMic;
        boolean expanded=showingReply && (title.isEmpty() || detail.length()>65);
        heading.setVisibility(title.isEmpty()?View.GONE:View.VISIBLE);
        heading.setTextSize(size);
        if (!title.contentEquals(heading.getText())) heading.setText(title);
        note.setVisibility(detail.isEmpty()?View.GONE:View.VISIBLE);
        note.setPadding(0,title.isEmpty()?0:dp(10),0,0);
        note.setTextSize(expanded?19:17);
        note.setTextColor(expanded?INK:0xffd2d4ed);
        note.setGravity(expanded && (detail.length()>70 || detail.contains("\n")) ? Gravity.START:Gravity.CENTER);
        if(!detail.contentEquals(note.getText())) {
            note.setText(detail);
            reader.scrollTo(0,0);
            if(expanded && resumed && android.animation.ValueAnimator.areAnimatorsEnabled()) {
                reader.animate().cancel();
                reader.setAlpha(0);
                reader.animate().alpha(1).setStartDelay(115).setDuration(240).start();
            }
        }
        offline.setText("Offline");
        scene.state(listening,busy,deadline>0 ? Math.min(1,remaining()/(float)Math.max(1,total)) : -1);
        shortcuts.setVisibility(editing || deadline>0 || listening || busy ? View.GONE : View.VISIBLE);
        cancel.setVisibility(!editing && deadline>0 && !listening ? View.VISIBLE : View.GONE);
        boolean activeMic = listening || checkingMic;
        updateCaption();
        action.setIcon(activeMic ? "stop":"mic");
        action.setContentDescription(activeMic ? "Stop listening" : "Speak");
        action.setEnabled(!busy);
        action.setAlpha(busy?.5f:1f);
    }

    private void updateCaption() {
        if (caption == null) return;
        caption.setText(listening || checkingMic ? "Tap to stop" : busy ? "Working…" : "Tap to talk");
    }

    private void buildDock() {
        HorizontalScrollView shelf = new HorizontalScrollView(this);
        shelf.setHorizontalScrollBarEnabled(false);
        shelf.setFillViewport(true);
        shortcuts=box(true);
        shortcuts.setGravity(Gravity.CENTER);
        shortcuts.setPadding(dp(10),0,dp(10),0);
        shelf.addView(shortcuts,WRAP,WRAP);
        TextView tools=label("✦  Tools",14,GOLD,true);
        tools.setPadding(dp(13),0,dp(13),0);
        button(tools,surface(0xff211f30,24,0xff4b4137),"Explore 26 tools",this::openTools);
        shortcuts.addView(tools,WRAP,dp(48));
        shortcut("timer","10s","Set a timer for 10 seconds",GOLD);
        shortcut("alarm","7 AM","Set an alarm for 7 AM",0xffffa49e);
        shortcut("clock","Time","What time is it?",0xff86ddfc);
        root.addView(shelf,MATCH,WRAP);
        cancel=label("Cancel timer",16,INK,true);
        cancel.setGravity(Gravity.CENTER);
        button(cancel,surface(SURFACE,26,STROKE),"Cancel timer",this::cancelTimer);
        LinearLayout.LayoutParams cancelLp=new LinearLayout.LayoutParams(dp(156),dp(48));
        cancelLp.gravity=Gravity.CENTER_HORIZONTAL;
        root.addView(cancel,cancelLp);
        controls=box(false);
        controls.setGravity(Gravity.CENTER_HORIZONTAL);
        controls.setPadding(0,dp(14),0,dp(12));
        LinearLayout row=box(true);
        row.setGravity(Gravity.CENTER);
        Icon keyboard=new Icon(this,"keyboard",INK,24);
        button(keyboard,surface(0xff16182e,32,0xff2d2f48),"Type or use keyboard dictation",()->edit(command(),true));
        row.addView(keyboard,dp(54),dp(54));
        int gap=Math.min(36, Math.max(12,(getResources().getConfiguration().screenWidthDp-258)/4));
        row.addView(new Space(this),dp(gap),1);
        FrameLayout halo=new FrameLayout(this);
        halo.setBackground(surface(0x12ffdb68,54,0x42ffdc74));
        action=new Icon(this,"mic",0xff201626,30);
        GradientDrawable gold = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xffffe78f,0xffffcf4d});
        gold.setCornerRadius(dp(45));
        button(action,gold,"Speak",()->{
            if(!busy) speech.toggleListening();
        });
        halo.addView(action,new FrameLayout.LayoutParams(dp(74),dp(74),Gravity.CENTER));
        row.addView(halo,dp(88),dp(88));
        row.addView(new Space(this),dp(gap),1);
        Icon historyKey=new Icon(this,"history",INK,24);
        button(historyKey,surface(0xff16182e,32,0xff2d2f48),"Conversation history",this::openHistory);
        row.addView(historyKey,dp(54),dp(54));
        controls.addView(row,MATCH,WRAP);
        caption=label("Tap to talk",13,0xffacafcd,false);
        caption.setGravity(Gravity.CENTER);
        caption.setPadding(0,dp(8),0,0);
        controls.addView(caption);
        root.addView(controls,MATCH,WRAP);
    }

    private void shortcut(String icon,String text,String command,int color) {
        LinearLayout key=box(true);
        int padding=getResources().getConfiguration().screenWidthDp<390 ? 9 : 12;
        key.setPadding(dp(padding),0,dp(padding),0);
        key.addView(new Icon(this,icon,color,18),dp(19),dp(22));
        key.addView(label("  "+text,14,INK,false));
        button(key,surface(0xff14162a,24,0xff292b44),command,()->edit(command,false));
        if(shortcuts.getChildCount()>0)shortcuts.addView(new Space(this),dp(7),1);
        shortcuts.addView(key,WRAP,dp(48));
    }

    private void buildComposer() {
        composer=box(true);
        composer.setBackground(surface(SURFACE,31,STROKE));
        composer.setPadding(dp(4),dp(6),dp(6),dp(6));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH,WRAP);
        lp.setMargins(dp(14),dp(6),dp(14),dp(12));
        root.addView(composer,lp);
        Icon close=new Icon(this,"close",MUTED,20);
        button(close,surface(0,24,0),"Dismiss input",this::closeEditor);
        composer.addView(close,dp(48),dp(48));
        composer.setVisibility(View.GONE);
        input = new EditText(this);
        input.setHint("Message Pico");
        input.setHintTextColor(MUTED);
        input.setTextSize(17);
        input.setTextColor(INK);
        input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(280)});
        input.setBackground(null);
        input.setPadding(0,0,dp(8),0);
        composer.addView(input,new LinearLayout.LayoutParams(0,dp(50),1));
        sendButton=new Icon(this,"send",Valley.NIGHT,24);
        button(sendButton,surface(GOLD,26,0),"Send",this::send);
        composer.addView(sendButton,dp(48),dp(48));
        input.setOnEditorActionListener((v,id,key) -> {
            if (id != EditorInfo.IME_ACTION_SEND && !(key != null && key.getKeyCode()==KeyEvent.KEYCODE_ENTER &&
                    key.getAction()==KeyEvent.ACTION_DOWN)) return false;
            send();
            return true;
        });
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable s) { updateSend(); }
        });
    }
    private String command() { return input.getText().toString().trim(); }
    private void draft(String text) {
        input.setText(text);
        input.setSelection(input.length());
    }
    private void edit(String value,boolean showKeyboard) {
        if(busy)return;
        speech.stopListening();
        editing=true;
        controls.setVisibility(View.GONE);
        composer.setVisibility(View.VISIBLE);
        draft(value);
        showStatus();
        if(showKeyboard){
            input.requestFocus();
            input.post(()->getSystemService(InputMethodManager.class).showSoftInput(input,0));
        }
    }
    private void closeEditor() {
        editing=false;
        draft("");
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        root.requestFocus();
        composer.setVisibility(View.GONE);
        controls.setVisibility(View.VISIBLE);
        showStatus();
    }
    private void updateSend(){
        sendButton.setEnabled(!command().isEmpty() && !busy);
        sendButton.setAlpha(sendButton.isEnabled()?1f:.45f);
    }
    @Override public void onBackPressed() {
        if(editing)closeEditor();
        else if(listening || checkingMic)speech.stopListening();
        else super.onBackPressed();
    }
    @Override public void onTranscript(String value) {
        if(!editing)edit(value,false);
    }
    @Override public void onCheckingMic(boolean active) {
        checkingMic=active;
        showStatus();
    }
    @Override public void onListening(boolean active) {
        listening=active;
        showStatus();
    }
    @Override public void onVolume(float rms) { scene.audio(rms); }
    @Override public void onSpeaking(boolean active) { scene.speaking(active); }
    @Override public void onSpeechError(String error) {
        toast(error);
        if(!editing && !busy && error.contains("keyboard"))edit("",true);
    }
    private void toast(String message) { Toast.makeText(this,message,Toast.LENGTH_LONG).show(); }

    private void openTools() {
        if (busy || listening) return;
        String[][] examples={
            {"Time","Set a timer for 10 seconds","Cancel my timer","Timer status","Set an alarm for 7 AM",
                "Cancel my 7:30 PM alarm","What time is it?","What is today's date?"},
            {"Device","Open WhatsApp","Set volume to 42 percent","Turn on the flashlight","Check battery level","Open Wi-Fi settings"},
            {"Communication","Find contact Sam","Draft a message to Sam saying hello","Open WhatsApp chat with Sam","Dial Sam"},
            {"Productivity","Create a note: red bag","Search notes for bag","Remind me to stretch in 10 minutes",
                "Create a calendar event for dentist tomorrow at 7 pm"},
            {"Vision  ·  Choose a photo or screenshot","Describe this image","Describe my screen","Extract text from an image"},
            {"Memory  ·  Saved on this phone","Remember my name is Nakul","Recall name","Forget name"}
        };
        log=new Dialog(this);
        log.requestWindowFeature(Window.FEATURE_NO_TITLE);
        scene.active(false);
        log.setOnDismissListener(dialog -> scene.active(resumed));
        LinearLayout panel=box(false);
        panel.setBackground(surface(0xff111226,26,STROKE));
        panel.setPadding(dp(20),dp(14),dp(20),dp(18));
        LinearLayout head=box(true);
        head.addView(label("Pico tools",23,INK,true),new LinearLayout.LayoutParams(0,WRAP,1));
        Icon close=new Icon(this,"close",INK,20);
        button(close,surface(SURFACE,28,0),"Close",log::dismiss);
        head.addView(close,dp(48),dp(48));
        panel.addView(head,MATCH,WRAP);
        panel.addView(label("Tap an example to edit it before sending.",15,MUTED,false));
        space(panel,10);
        ScrollView scroll=new ScrollView(this);
        LinearLayout rows=box(false);
        for(String[] group:examples) {
            TextView title=label(group[0],15,GOLD,true);
            title.setPadding(0,dp(15),0,dp(9));
            rows.addView(title);
            for(int i=1;i<group.length;i++) {
                String example=group[i];
                TextView row=label(example,16,INK,false);
                row.setMinHeight(dp(48));
                row.setPadding(dp(14),dp(10),dp(14),dp(10));
                button(row,surface(SURFACE,14,STROKE),example,()->{log.dismiss();edit(example,false);});
                rows.addView(row,MATCH,WRAP);
                space(rows,5);
            }
        }
        scroll.addView(rows);
        panel.addView(scroll,new LinearLayout.LayoutParams(MATCH,0,1));
        log.setContentView(panel);
        Window window=log.getWindow();
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        log.show();
        window.setLayout(Math.min(dp(540),root.getWidth()),(int)(root.getHeight()*.78f));
    }

    private void openHistory() {
        speech.stopListening();
        log=new Dialog(this);
        scene.active(false);
        log.setOnDismissListener(dialog -> scene.active(resumed));
        log.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=box(false);
        panel.setPadding(dp(20),dp(14),dp(20),dp(22));
        panel.setBackground(surface(0xff111226,26,STROKE));
        LinearLayout head=box(true);
        head.addView(label("Activity",23,INK,true),new LinearLayout.LayoutParams(0,WRAP,1));
        TextView trace=label(lastRoute,13,MUTED,false);
        trace.setVisibility(View.GONE);
        trace.setPadding(0,dp(6),0,dp(12));
        if (!lastRoute.isEmpty()) {
            TextView route=label("Route",14,MUTED,true);
            route.setGravity(Gravity.CENTER);
            button(route,surface(0,22,0),"Toggle last route",()->{
                boolean show=trace.getVisibility()!=View.VISIBLE;
                trace.setVisibility(show?View.VISIBLE:View.GONE);
                route.setTextColor(show?GOLD:MUTED);
            });
            head.addView(route,dp(68),dp(48));
        }
        Icon close=new Icon(this,"close",INK,20);
        button(close,surface(SURFACE,28,0),"Close activity",()->log.dismiss());
        head.addView(close,dp(48),dp(48));
        panel.addView(head,MATCH,WRAP);
        panel.addView(trace,MATCH,WRAP);
        space(panel,8);
        ScrollView sc=new ScrollView(this);
        LinearLayout entries=box(false);
        sc.addView(entries);
        if(history.isEmpty()) {
            TextView empty=label("Your commands and Pico’s replies will appear here during this session.",16,MUTED,false);
            empty.setPadding(0,dp(32),0,dp(32));
            entries.addView(empty);
        }
        for(String event:history){
            boolean user=event.startsWith("U");
            TextView body=label(event.substring(1),user?16:17,INK,false);
            body.setLineSpacing(dp(2),1.06f);
            body.setTextIsSelectable(true);
            if(user) {
                body.setBackground(surface(0xff262842,18,0));
                body.setPadding(dp(15),dp(10),dp(15),dp(10));
                LinearLayout.LayoutParams message=new LinearLayout.LayoutParams(WRAP,WRAP);
                message.gravity=Gravity.END;
                message.setMarginStart(dp(32));
                space(entries,12);
                entries.addView(body,message);
            } else {
                TextView author=label("✦  Pico",14,GOLD,true);
                author.setPadding(0,dp(17),0,dp(5));
                entries.addView(author);
                body.setPadding(0,0,dp(5),dp(9));
                entries.addView(body,MATCH,WRAP);
            }
        }
        panel.addView(sc,new LinearLayout.LayoutParams(MATCH,0,1));
        if(!history.isEmpty() && !busy) {
            TextView clear=label("Clear activity",15,INK,true);
            clear.setGravity(Gravity.CENTER);
            button(clear,surface(SURFACE,24,STROKE),"Clear activity",()->{
                VisionTools.cancel(this);
                history.clear();
                lastRoute="";
                chatReply=false;
                chat=null;
                releaseChat.run();

                speech.stopSpeaking();
                showStatus();
                log.dismiss();
            });
            space(panel,16);
            panel.addView(clear,MATCH,dp(48));
        }
        log.setContentView(panel);
        Window win=log.getWindow();
        win.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        win.setGravity(Gravity.BOTTOM);
        win.setDimAmount(.50f);
        log.show();
        win.setLayout(Math.min(dp(540),root.getWidth()),(int)(root.getHeight()*.72f));
        sc.post(()->{
            int n=entries.getChildCount();
            if(n>1) sc.scrollTo(0,entries.getChildAt(n-2).getTop());
        });
    }
    private void append(String text,boolean user) {
        history.add((user?"U":"P")+text);
        if(history.size()>60)history.remove(0);
    }
    boolean isActive() { return resumed; }
    void reply(String text) {
        reply(text, false);
    }
    private void reply(String text, boolean fromChat) {
        chatReply=fromChat;
        append(text,false);
        showStatus();
        if(sound && resumed)speech.speak(text);
    }
    private void send() {
        if (busy || command().isEmpty()) return;
        speech.stopListening();
        speech.stopSpeaking();
        String text = command();
        closeEditor();
        append(text,true);
        VisionTools.cancel(this);
        ui.removeCallbacks(releaseChat);
        if (chat==null) chat=new Lfm(this);
        Router router=new Router(new Needle(this),chat);
        busy=true;
        generating=false;
        showStatus();
        model.execute(() -> {
            Router.Result result;
            try {
                result=router.route(text, () -> ui.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    generating=true;
                    showStatus();
                }));
            } catch (RuntimeException | LinkageError error) {
                result=new Router.Result(null,"I couldn’t verify that request. Please try again.","Routing failed",false,false);
            }
            Router.Result decision=result;
            ui.post(() -> finishRouting(text,decision));
        });
    }

    private void finishRouting(String text, Router.Result result) {
        if (isDestroyed() || isFinishing()) return;
        busy=generating=false;
        lastRoute=result.trace;
        showStatus();
        if (resumed) ui.postDelayed(releaseChat,60000);
        if (result.call==null) {
            reply(result.message,result.chat);
        } else if (!resumed) {
            reply("Pico was in the background. Please repeat the request.");
        } else if (result.confirm) {
            reply("Please confirm this action.");
            new AlertDialog.Builder(this).setTitle("Did I understand correctly?")
                .setMessage(result.call.prompt)
                .setPositiveButton("Continue",(dialog,which)->execute(text,result.call))
                .setNegativeButton("Cancel",(dialog,which)->reply("Canceled."))
                .setOnCancelListener(dialog->reply("Canceled.")).show();
        } else execute(text,result.call);
    }

    private void execute(String original, ToolCall call) {
        if (!resumed || isFinishing() || isDestroyed()) return;
        try {
            switch (call.name) {
                case "set_timer": startTimer(call.args.getInt("seconds")); break;
                case "cancel_timer":
                    CancelRequest removal=CancelRequest.parse(original);
                    if (removal==null || removal.target!=CancelRequest.Target.TIMER)
                        reply("Please say “cancel timer”.");
                    else if (deadline>0 && removal.seconds>0 && removal.seconds!=total)
                        reply("Your timer was set for "+duration(total)+". Say “cancel timer” to stop it.");
                    else cancelTimer();
                    break;
                case "get_timer_status":
                    reply(deadline==0?"No timer is running.":duration(remaining())+" left.");
                    break;
                case "set_alarm":
                    reply(DeviceActions.openAlarm(this,CancelRequest.alarmTime(call.args.getString("time"))));
                    break;
                case "dismiss_alarm":
                    CancelRequest alarm=CancelRequest.parse(original);
                    if (alarm==null || (alarm.target!=CancelRequest.Target.ALARM && alarm.target!=CancelRequest.Target.NEXT_ALARM))
                        reply("Which alarm should Clock dismiss?");
                    else reply(DeviceActions.dismissAlarm(this,alarm));
                    break;
                case "get_time": reply(DeviceActions.time(this)); break;
                case "get_date": reply(DeviceActions.date()); break;
                case "open_app":
                    AppRequest app=AppRequest.parse(original);
                    if (app==null) app=AppRequest.parse("Open "+call.args.getString("app"));
                    reply(DeviceActions.openApp(this,app)); break;
                case "open_settings":
                    if ("alarms".equals(call.args.optString("section"))) {
                        reply(DeviceActions.showAlarms(this));
                    } else PhoneTools.execute(this,call.name,call.args);
                    break;
                case "set_volume": case "toggle_flashlight": case "get_battery":
                case "find_contact": case "draft_message": case "open_whatsapp_chat": case "dial_contact":
                    PhoneTools.execute(this,call.name,call.args); break;
                case "create_note": case "search_notes": case "set_reminder": case "create_event":
                case "remember": case "recall": case "forget":
                    StorageTools.execute(this,call.name,call.args); break;
                case "describe_image": case "describe_screen": case "extract_text":
                    releaseChat.run();
                    VisionTools.execute(this,call.name,call.args); break;
                default: reply("Unknown action.");
            }
        } catch (RuntimeException | org.json.JSONException error) {
            reply("I couldn’t complete that action. Please check the details.");
        }
    }

    private void startTimer(int seconds) {
        if (deadline != 0) { reply("A timer is already running."); return; }
        try { TimerAlarm.start(this,seconds); }
        catch (RuntimeException unavailable) { reply("Android couldn’t schedule this timer."); return; }
        deadline = TimerAlarm.deadline(this);
        total = TimerAlarm.duration(this);
        refreshTimer();
        reply("Timer started for "+duration(seconds)+".");
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED &&
                !getPreferences(0).getBoolean("askedAlerts", false)) {
            getPreferences(0).edit().putBoolean("askedAlerts",true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},102);
        }
    }
    private void cancelTimer() {
        if (deadline == 0) { reply("No timer is running."); return; }
        TimerAlarm.cancel(this);
        deadline = 0;
        refreshTimer();
        reply("Timer canceled.");
    }
    private static String duration(int s) {
        StringBuilder text = new StringBuilder();
        String[] units = {"hour","minute","second"};
        int[] values = {s/3600, s/60%60, s%60};
        for (int i=0;i<3;i++) if (values[i]!=0) {
            if (text.length()>0) text.append(" ");
            text.append(values[i]).append(" ").append(units[i]);
            if (values[i]!=1) text.append("s");
        }
        return s==0 ? "0 seconds" : text.toString();
    }
    private int remaining() {
        return (int)Math.max(0,(deadline-SystemClock.elapsedRealtime()+999)/1000);
    }
    private void refreshTimer() {
        ui.removeCallbacks(tick);
        showStatus();
        if (deadline==0 || !resumed) return;
        int s = remaining();
        if (s==0) {
            TimerAlarm.cancel(this);
            timerFinished();
            return;
        }
        ui.postDelayed(tick,Math.max(10,deadline-SystemClock.elapsedRealtime()-(s-1)*1000L));
    }
    void timerFinished() {
        deadline = 0;
        refreshTimer();
        speech.stopListening();
        scene.cheer();
        if(log!=null) log.dismiss();
        reply("Time’s up! Your timer has finished.");
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants) {
        super.onRequestPermissionsResult(code,names,grants);
        PhoneTools.onRequestPermissionsResult(this,code,grants);
        StorageTools.onRequestPermissionsResult(this,code,grants);
        speech.onRequestPermissionsResult(code,grants);
        if (code==102 && (grants.length==0 || grants[0]!=PackageManager.PERMISSION_GRANTED))
            toast("Keep Pico open to get timer alerts.");
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        VisionTools.onActivityResult(this,code,result,data);
    }
    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        StorageTools.onResume(this);
        scene.active(true);
        TimerAlarm.visible = this;
        deadline = TimerAlarm.deadline(this);
        total = TimerAlarm.duration(this);
        if (TimerAlarm.consumeAlert(this)) timerFinished();
        else refreshTimer();
    }
    @Override protected void onPause() {
        resumed = false;
        scene.active(false);
        if (TimerAlarm.visible == this) TimerAlarm.visible = null;
        ui.removeCallbacks(tick);
        speech.stopListening();
        super.onPause();
    }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level>=TRIM_MEMORY_RUNNING_LOW) releaseChat.run();
    }
    @Override protected void onStop() {
        ui.removeCallbacks(releaseChat);
        releaseChat.run();
        super.onStop();
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putStringArrayList("chat",new ArrayList<>(history));

        state.putBoolean("chatReply",chatReply);
        state.putBoolean("editing",editing);
        state.putString("draft",input.getText().toString());
    }
    @Override protected void onDestroy() {
        if(log!=null)log.dismiss();
        VisionTools.cancel(this);
        PhoneTools.onDestroy(this);
        speech.close();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
