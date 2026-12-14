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
    private TextView heading, note, caption, cancel;
    private Icon speaker, action, sendButton;
    private Scene scene;
    private EditText input;
    private boolean editing;
    private int total;
    private Dialog log;
    private SpeechIO speech;
    private boolean sound, listening, busy, resumed;
    private int pending;
    private long deadline;
    private final Runnable tick = this::refreshTimer;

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
            pending = state.getInt("pending");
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

    private void buildStage() {
        LinearLayout bar = box(true);
        copy = box(false);
        copy.setGravity(Gravity.CENTER);
        stage = new FrameLayout(this) {
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
                super.onLayout(changed,l,t,r,b);
                int headerY = safeTop + dp(8);
                bar.offsetTopAndBottom(headerY);
                int top=headerY+bar.getHeight()+dp(5);
                int y=Math.max(top,(int)(getHeight()*.267f)-copy.getMeasuredHeight()/2);
                copy.offsetTopAndBottom(y);
                // Preserve an editable composer on compact screens with a large IME.
                boolean compact=getHeight()<dp(285);
                bar.setAlpha(getHeight()<dp(104)?0:1);
                copy.setAlpha(compact && !busy && !listening ? 0 : 1);
                if(y+copy.getHeight()>getHeight()*.431f && copy.getAlpha()>0){
                    scene.setAlpha(.32f);
                } else scene.setAlpha(1);
            }
        };
        root.addView(stage,new LinearLayout.LayoutParams(MATCH,0,1));
        scene = new Scene(this);
        stage.addView(scene,MATCH,MATCH);
        View buddy = new View(this);
        buddy.setContentDescription("Play with Pico");
        buddy.setOnClickListener(v -> {
            if (!busy && !listening) scene.cheer();
        });
        stage.addView(buddy,new FrameLayout.LayoutParams(dp(132),dp(120),Gravity.CENTER));
        bar.setPadding(dp(23),0,dp(18),0);
        bar.addView(new Wordmark(this),dp(76),dp(48));
        bar.addView(new Space(this),new LinearLayout.LayoutParams(0,1,1));
        View dot = new View(this);
        dot.setBackground(surface(0xff76f5c4,5,0));
        bar.addView(dot,dp(7),dp(7));
        TextView offline=label("Offline",14,0xffd5dcf5,true);
        offline.setPadding(dp(8),0,dp(16),0);
        bar.addView(offline);
        speaker = new Icon(this,"sound",INK,21);
        button(speaker,surface(0x88262b4c,26,0x36494977),"Voice replies",() -> {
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
        heading.setMaxLines(2);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        heading.setFontFeatureSettings("tnum");
        note=label("",17,MUTED,false);
        note.setGravity(Gravity.CENTER);
        note.setLineSpacing(dp(2),1);
        note.setMaxLines(3);
        note.setEllipsize(TextUtils.TruncateAt.END);
        note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        copy.setPadding(dp(18),0,dp(18),0);
        copy.addView(heading);
        space(copy,9);
        copy.addView(note);
        stage.addView(copy,MATCH,WRAP);
    }

    private void updateSpeaker() {
        speaker.setIcon(sound ? "sound" : "muted");
        speaker.setContentDescription(sound ? "Mute voice replies" : "Enable voice replies");
    }
    private void showStatus() {
        int h=java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String title=h<5?"Hey, night owl":h<12?"Good morning":h<17?"Good afternoon":"Good evening";
        String detail="What can I do for you?";
        int size=36;
        String last=history.isEmpty()?"":history.get(history.size()-1);
        if(listening){
            title="Listening…";
            detail="Tap stop when you’re done";
        } else if(busy) {
            title="One moment…";
            detail="Checking your timer";
        } else if(deadline>0) {
            int s=remaining();
            title=s>=3600 ? String.format(Locale.US,"%d:%02d:%02d",s/3600,s/60%60,s%60)
                    : String.format(Locale.US,"%02d:%02d",s/60,s%60);
            size=s>=3600?46:56;
            detail=last.startsWith("P") && !last.startsWith("PTimer started") ? last.substring(1)
                    : "Timer set for "+duration(total);
        } else if(last.startsWith("P")){
            String reply=last.substring(1);
            if(reply.startsWith("Time’s up")) {
                title="Time’s up!";
                detail="Your timer has finished.";
            } else if(reply.length()<34) {
                title=reply;
                size=reply.length()>19?26:32;
                detail="What’s next?";
            } else {
                title=pending>0?"Start timer?":"Here to help";
                size=27;
                detail=reply;
            }
        }
        heading.setTextSize(size);
        heading.setText(title);
        note.setText(detail);
        scene.state(listening,busy,deadline>0 ? Math.min(1,remaining()/(float)Math.max(1,total)) : -1);
        shortcuts.setVisibility(editing || deadline>0 || listening || busy ? View.GONE : View.VISIBLE);
        cancel.setVisibility(!editing && deadline>0 && !listening ? View.VISIBLE : View.GONE);
        caption.setText(listening ? "Tap to stop" : busy ? "Working…" : "Tap to talk");
        action.setIcon(listening ? "stop":"mic");
        action.setContentDescription(listening ? "Stop listening" : "Speak");
        action.setEnabled(!busy);
        action.setAlpha(busy?.5f:1f);
    }

    private void buildDock() {
        HorizontalScrollView shelf = new HorizontalScrollView(this);
        shelf.setHorizontalScrollBarEnabled(false);
        shelf.setFillViewport(true);
        shortcuts=box(true);
        shortcuts.setGravity(Gravity.CENTER);
        shortcuts.setPadding(dp(10),0,dp(10),0);
        shelf.addView(shortcuts,WRAP,WRAP);
        shortcut("timer","10s","Set a timer for 10 seconds",GOLD);
        shortcut("alarm","7 AM","Set an alarm for 7 AM",0xffffa49e);
        shortcut("camera","Camera","Open Camera",0xffacaaff);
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
        controls.setPadding(0,dp(22),0,dp(15));
        LinearLayout row=box(true);
        row.setGravity(Gravity.CENTER);
        Icon keyboard=new Icon(this,"keyboard",INK,24);
        button(keyboard,surface(SURFACE,32,STROKE),"Type or use keyboard dictation",()->edit(command(),true));
        row.addView(keyboard,dp(54),dp(54));
        int gap=Math.min(36, Math.max(12,(getResources().getConfiguration().screenWidthDp-258)/4));
        row.addView(new Space(this),dp(gap),1);
        FrameLayout halo=new FrameLayout(this);
        halo.setBackground(surface(0x19ffdb68,54,0x45ffdc74));
        action=new Icon(this,"mic",0xff201626,33);
        GradientDrawable gold = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xffffe78f,0xffffcf4d});
        gold.setCornerRadius(dp(45));
        button(action,gold,"Speak",()->{
            if(!busy) speech.toggleListening();
        });
        halo.addView(action,new FrameLayout.LayoutParams(dp(80),dp(80),Gravity.CENTER));
        row.addView(halo,dp(98),dp(98));
        row.addView(new Space(this),dp(gap),1);
        Icon historyKey=new Icon(this,"history",INK,24);
        button(historyKey,surface(SURFACE,32,STROKE),"Conversation history",this::openHistory);
        row.addView(historyKey,dp(54),dp(54));
        controls.addView(row,MATCH,WRAP);
        caption=label("Tap to talk",14,MUTED,true);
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
        key.addView(label("  "+text,14,INK,true));
        button(key,surface(0xff17192e,24,STROKE),command,()->edit(command,false));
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
        else if(listening)speech.stopListening();
        else super.onBackPressed();
    }
    @Override public void onTranscript(String value) {
        if(!editing)edit(value,false);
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
        Icon close=new Icon(this,"close",INK,20);
        button(close,surface(SURFACE,28,0),"Close activity",()->log.dismiss());
        head.addView(close,dp(48),dp(48));
        panel.addView(head,MATCH,WRAP);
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
            TextView author=label(user?"YOU":"PICO",11,user?MUTED:GOLD,true);
            author.setLetterSpacing(.16f);
            author.setPadding(0,dp(16),0,dp(4));
            entries.addView(author);
            entries.addView(label(event.substring(1),17,INK,false));
        }
        panel.addView(sc,new LinearLayout.LayoutParams(MATCH,0,1));
        if(!history.isEmpty() && !busy) {
            TextView clear=label("Clear activity",15,INK,true);
            clear.setGravity(Gravity.CENTER);
            button(clear,surface(SURFACE,24,STROKE),"Clear activity",()->{
                history.clear();
                pending=0;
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
        sc.post(()->sc.fullScroll(View.FOCUS_DOWN));
    }
    private void append(String text,boolean user) {
        history.add((user?"U":"P")+text);
        if(history.size()>60)history.remove(0);
    }
    private void reply(String text) {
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
        String norm = text.toLowerCase(Locale.ROOT).replaceAll("[.!?]+$","").trim();
        int previous = pending;
        pending = 0;
        if (previous > 0 && norm.matches("yes|confirm|start|ok|haan")) {
            startTimer(previous);
        } else if (previous > 0 && norm.matches("no|cancel|nope")) {
            reply("Okay, I didn’t start a timer.");
        } else if (norm.matches("(cancel|stop|clear)( the| my)? timer|timer cancel karo")) {
            cancelTimer();
        } else if (norm.matches("how much time is left|time left|timer status")) {
            reply(deadline == 0 ? "No timer is running." : duration(remaining())+" left.");
        } else {
            int seconds = TimerParser.seconds(text);
            if (seconds > 0) checkTimer(seconds);
            else if (seconds == 0) reply("How long? Try “ten seconds” or “five minutes”.");
            else {
                String response = DeviceActions.handle(this,text);
                reply(response != null ? response :
                        "I can set a timer, send an alarm to Clock, open an app, or tell you the time and date.");
            }
        }
    }
    private void checkTimer(int seconds) {
        if (deadline > 0) {
            reply("A timer is already running. Cancel it first to start another.");
            return;
        }
        if (!Needle.isAvailable()) {
            startTimer(seconds);
            return;
        }
        busy = true;
        showStatus();
        Needle needle = new Needle(getApplicationContext());
        model.execute(() -> {
            boolean matched;
            try { matched = needle.proposeTimer(seconds); }
            catch (RuntimeException | LinkageError error) { matched = false; }
            boolean verified = matched;
            ui.post(() -> {
                if (isDestroyed() || isFinishing()) return;
                busy = false;
                showStatus();
                if (verified && resumed) startTimer(seconds);
                else {
                    pending = seconds;
                    reply("Start a timer for "+duration(seconds)+"? Reply yes or no.");
                }
            });
        });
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
        speech.onRequestPermissionsResult(code,grants);
        if (code==102 && (grants.length==0 || grants[0]!=PackageManager.PERMISSION_GRANTED))
            toast("Keep Pico open to get timer alerts.");
    }
    @Override protected void onResume() {
        super.onResume();
        resumed = true;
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
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putStringArrayList("chat",new ArrayList<>(history));
        state.putInt("pending",pending);
        state.putBoolean("editing",editing);
        state.putString("draft",input.getText().toString());
    }
    @Override protected void onDestroy() {
        if(log!=null)log.dismiss();
        speech.close();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
