package dev.pico.assistant;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.*;
import android.net.Uri;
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
    private TextView heading, note, caption, liveButton, cancel, offline;
    private Icon speaker, action, sendButton;
    private Scene scene;
    private EditText input;
    private boolean editing, analyzing;
    private static final int GALLERY=12730, CAMERA=12731;
    private Uri capture, photo;
    private String pendingQuestion;
    private boolean pendingOcr;
    private LinearLayout attachment;
    private ImageView preview;
    private int total;
    private Dialog log;
    private TextView nextAction;
    private AlertDialog planReview;
    private ToolCall[] pendingSteps;
    private String batchRequest;
    private int stepIndex;
    private StringBuilder combined;
    private SpeechIO speech;
    private LiveVoice liveVoice;
    private static final int LIVE_MIC_PERMISSION = 411;
    private boolean sound, listening, checkingMic, busy, resumed;
    private String lastRoute = "";
    private long deadline;
    private final Runnable tick = this::refreshTimer;
    private final Runnable releaseChat = () -> model.execute(Lfm::release);
    private Lfm chat;
    private String activeToolRequest;
    private boolean generating, chatReply;
    private boolean needleEnabled;
    private static final String NEEDLE_PREF="needle_enabled";
    private View photoShortcut;
    private CloudSettings provider;
    private CloudClient online;
    private boolean onlineTurn;
    private static final int SAVE_PDF=12732;
    private String pdfBody;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        provider=new CloudSettings(this);
        speech = new SpeechIO(this, this);
        liveVoice = new LiveVoice(ui,speech,this::canUseLiveVoice,this::submitTextRequest,this::toast,this::showStatus);
        needleEnabled=getPreferences(0).getBoolean(NEEDLE_PREF,true);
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
        if(getPreferences(0).contains("accent")) tintAccent(getPreferences(0).getInt("accent",GOLD));
        setContentView(root);
        root.requestFocus();
        if (state != null) {

            capture=state.getParcelable("capture");
            pdfBody=state.getString("pdfBody");
            pendingQuestion=state.getString("photoQuestion");
            pendingOcr=state.getBoolean("photoOcr");
            attach(state.getParcelable("photo"));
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
            if(!sound && !liveVoice.stop())speech.stopSpeaking();
            updateSpeaker();
            toast(sound ? "Voice replies on" : "Voice replies off");
        });
        updateSpeaker();
        bar.addView(speaker,dp(48),dp(48));
        Icon gear=new Icon(this,"settings",INK,21);
        button(gear,surface(0,24,0),"Settings",this::openSettings);
        bar.addView(gear,dp(48),dp(48));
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
            detail=liveVoice.isActive()?"Speak when you’re ready":"Tap stop when you’re done";
        } else if(busy) {
            title=analyzing ? "Looking…" : generating ? "Thinking…" : "One moment…";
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
        offline.setText(provider.enabled ? "Online mode" : needleEnabled?"Offline":"Chat only");
        offline.setContentDescription(provider.enabled?"Online mode, "+provider.model:
                needleEnabled?"Offline, Needle on":"Offline, LFM chat only");
        for(int i=0;i<shortcuts.getChildCount();i++) {
            View shortcut=shortcuts.getChildAt(i);
            shortcut.setVisibility((needleEnabled && (!provider.enabled || provider.tools)) || shortcut==photoShortcut?View.VISIBLE:View.GONE);
        }
        scene.state(listening,busy,deadline>0 ? Math.min(1,remaining()/(float)Math.max(1,total)) : -1);
        shortcuts.setVisibility(editing || deadline>0 || listening || busy ? View.GONE : View.VISIBLE);
        cancel.setVisibility(!editing && deadline>0 && !listening ? View.VISIBLE : View.GONE);
        boolean live = liveVoice.isActive();
        boolean activeMic = listening || checkingMic || live;
        updateCaption();
        action.setIcon(activeMic ? "stop":"mic");
        action.setContentDescription(live ? "Stop live voice" : activeMic ? "Stop listening" : "Speak");
        action.setEnabled(live || !busy);
        action.setAlpha(action.isEnabled()?1f:.5f);
    }

    private void updateCaption() {
        if (caption == null) return;
        boolean live=liveVoice.isActive();
        String status=live ? (listening ? "Listening…" : checkingMic ? "Checking microphone…" : liveVoice.status())
                : listening || checkingMic ? "Tap to stop" : busy ? "Working…" : "Tap to talk";
        if (!status.contentEquals(caption.getText())) caption.setText(status);
        String command=live ? "Stop live" : "Live voice";
        if (!command.contentEquals(liveButton.getText())) liveButton.setText(command);
        liveButton.setContentDescription(live ? "Stop live voice" : "Start live voice");
        liveButton.setEnabled(live || (!busy && !listening && !checkingMic));
        liveButton.setAlpha(liveButton.isEnabled()?1f:.5f);
    }

    void applyAccent(int color) {
        getPreferences(0).edit().putInt("accent",color).apply();
        tintAccent(color);
    }

    private void tintAccent(int color) {
        // Keep the dark mic glyph legible over deep colors.
        int tint=Color.luminance(color)<0.32f ? Color.rgb(110+Color.red(color)*145/255,
                110+Color.green(color)*145/255,110+Color.blue(color)*145/255) : color;
        android.content.res.ColorStateList list=android.content.res.ColorStateList.valueOf(tint);
        action.setBackgroundTintList(list);
        sendButton.setBackgroundTintList(list);
        ((TextView)shortcuts.getChildAt(0)).setTextColor(tint);
    }

    private void buildDock() {
        nextAction=label("",15,GOLD,true);
        nextAction.setGravity(Gravity.CENTER);
        nextAction.setVisibility(View.GONE);
        button(nextAction,surface(SURFACE,22,STROKE),"Review remaining actions",this::reviewSteps);
        root.addView(nextAction,MATCH,dp(48));
        HorizontalScrollView shelf = new HorizontalScrollView(this);
        shelf.setHorizontalScrollBarEnabled(false);
        shelf.setFillViewport(true);
        shortcuts=box(true);
        shortcuts.setGravity(Gravity.CENTER);
        shortcuts.setPadding(dp(10),0,dp(10),0);
        shelf.addView(shortcuts,WRAP,WRAP);
        TextView tools=label("✦  Tools",14,GOLD,true);
        tools.setPadding(dp(13),0,dp(13),0);
        button(tools,surface(0xff211f30,24,0xff4b4137),"Explore tested commands",this::openTools);
        shortcuts.addView(tools,WRAP,dp(48));
        Icon photoKey=new Icon(this,"camera",0xff9edfff,23);
        photoShortcut=photoKey;
        button(photoKey,surface(0xff14162a,24,0xff292b44),"Add a photo",()->choosePhoto(null));
        shortcuts.addView(new Space(this),dp(7),1);
        shortcuts.addView(photoKey,dp(48),dp(48));
        shortcut("timer","10s","Set a timer for 10 seconds",GOLD);

        root.addView(shelf,MATCH,WRAP);
        cancel=label("Cancel timer",16,INK,true);
        cancel.setGravity(Gravity.CENTER);
        button(cancel,surface(SURFACE,26,STROKE),"Cancel timer",()->{
            liveVoice.stop();
            cancelTimer();
        });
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
            if(!liveVoice.stop() && !busy) speech.toggleListening();
        });
        halo.addView(action,new FrameLayout.LayoutParams(dp(74),dp(74),Gravity.CENTER));
        row.addView(halo,dp(88),dp(88));
        row.addView(new Space(this),dp(gap),1);
        Icon historyKey=new Icon(this,"history",INK,24);
        button(historyKey,surface(0xff16182e,32,0xff2d2f48),"Conversation history",this::openHistory);
        row.addView(historyKey,dp(54),dp(54));
        controls.addView(row,MATCH,WRAP);
        LinearLayout voiceControls=box(true);
        voiceControls.setGravity(Gravity.CENTER);
        caption=label("Tap to talk",13,0xffacafcd,false);
        caption.setGravity(Gravity.CENTER);
        caption.setPadding(dp(10),0,dp(10),0);
        voiceControls.addView(caption,WRAP,dp(48));
        liveButton=label("Live voice",13,GOLD,true);
        liveButton.setGravity(Gravity.CENTER);
        liveButton.setPadding(dp(12),0,dp(12),0);
        button(liveButton,surface(SURFACE,24,STROKE),"Start live voice",this::toggleLiveVoice);
        voiceControls.addView(liveButton,WRAP,dp(48));
        controls.addView(voiceControls,MATCH,WRAP);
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
        attachment=box(true);
        attachment.setPadding(dp(24),dp(4),dp(16),dp(4));
        preview=new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        preview.setBackground(surface(SURFACE,10,STROKE));
        preview.setClipToOutline(true);
        attachment.addView(preview,dp(48),dp(48));
        TextView attached=label("Photo attached",15,INK,true);
        attached.setPadding(dp(12),0,0,0);
        attachment.addView(attached,new LinearLayout.LayoutParams(0,WRAP,1));
        Icon remove=new Icon(this,"close",MUTED,19);
        button(remove,surface(SURFACE,24,STROKE),"Remove photo",()->attach(null));
        attachment.addView(remove,dp(48),dp(48));
        attachment.setVisibility(View.GONE);
        root.addView(attachment,MATCH,WRAP);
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
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(provider.enabled?4000:280)});
        input.setBackground(null);
        input.setPadding(0,0,dp(8),0);
        composer.addView(input,new LinearLayout.LayoutParams(0,dp(50),1));
        Icon camera=new Icon(this,"camera",MUTED,22);
        button(camera,surface(0,24,0),"Add or replace photo",()->choosePhoto(null));
        composer.addView(camera,dp(48),dp(48));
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
        if(!liveVoice.stop())speech.stopListening();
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
        attach(null);
        editing=false;
        draft("");
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        root.requestFocus();
        composer.setVisibility(View.GONE);
        controls.setVisibility(View.VISIBLE);
        showStatus();
    }
    private void updateSend(){
        sendButton.setEnabled((photo!=null || !command().isEmpty()) && !busy);
        sendButton.setAlpha(sendButton.isEnabled()?1f:.45f);
    }
    @Override public void onBackPressed() {
        if(liveVoice.stop())return;
        if(editing)closeEditor();
        else if(listening || checkingMic)speech.stopListening();
        else super.onBackPressed();
    }
    private boolean canUseLiveVoice() {
        return resumed && hasWindowFocus() && sound && !editing && !busy && !isFinishing();
    }

    private void toggleLiveVoice() {
        if (liveVoice.stop() || busy || editing || !resumed || !hasWindowFocus()) return;
        if (!sound) {
            toast("Turn on voice replies to use live voice.");
            return;
        }
        if (!SpeechIO.hasOnDeviceRecognition(this)) {
            toast("Live voice needs an on-device speech recognizer.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},LIVE_MIC_PERMISSION);
            return;
        }
        liveVoice.start();
    }

    @Override public void onTranscript(String value) {
        if(!liveVoice.acceptTranscript(value) && !editing)edit(value,false);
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
    @Override public void onPlaybackComplete() { liveVoice.onPlaybackComplete(); }
    @Override public void onNoSpeech(String error) {
        if(!liveVoice.retryAfterSilence())onSpeechError(error);
    }
    @Override public void onSpeechError(String error) {
        boolean wasLive=liveVoice.stop();
        toast(error);
        if(!wasLive && !editing && !busy && error.contains("keyboard"))edit("",true);
    }
    private void toast(String message) { Toast.makeText(this,message,Toast.LENGTH_LONG).show(); }

    private LinearLayout sheet(String title) {
        if(!liveVoice.stop())speech.stopListening();
        log=new Dialog(this);
        log.requestWindowFeature(Window.FEATURE_NO_TITLE);
        scene.active(false);
        log.setOnDismissListener(dialog -> scene.active(resumed));
        LinearLayout panel=box(false), head=box(true);
        panel.setBackground(surface(0xff111226,26,STROKE));
        panel.setPadding(dp(20),dp(14),dp(20),dp(24));
        head.addView(label(title,23,INK,true),new LinearLayout.LayoutParams(0,WRAP,1));
        Icon close=new Icon(this,"close",INK,20);
        button(close,surface(SURFACE,28,0),"Close",log::dismiss);
        head.addView(close,dp(48),dp(48));
        panel.addView(head,MATCH,WRAP);
        space(panel,12);
        ScrollView scroll=new ScrollView(this);
        scroll.addView(panel,MATCH,WRAP);
        log.setContentView(scroll);
        Window window=log.getWindow();
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        log.show();
        window.setLayout(Math.min(dp(540),root.getWidth()),WRAP);
        return panel;
    }

    private Switch setting(LinearLayout panel,String name,boolean checked) {
        Switch confirm=new Switch(this);
        confirm.setText(name);
        confirm.setTextColor(INK);
        confirm.setTextSize(17);
        confirm.setSwitchPadding(dp(12));
        confirm.setPadding(dp(16),dp(12),dp(16),dp(12));
        confirm.setMinHeight(dp(60));
        confirm.setBackground(surface(SURFACE,18,STROKE));
        confirm.setChecked(checked);
        panel.addView(confirm,MATCH,WRAP);
        return confirm;
    }

    private void openSettings() {
        LinearLayout panel=sheet("Settings");
        TextView cloud=label(provider.enabled?"Online mode   ·   On     ›":"Online mode   ·   Off     ›",17,GOLD,true);
        cloud.setGravity(Gravity.CENTER);
        button(cloud,surface(SURFACE,18,STROKE),"Configure online mode",()->{log.dismiss();openProvider();});
        cloud.setEnabled(!busy);
        panel.addView(cloud,MATCH,dp(56));
        space(panel,10);
        panel.addView(label(provider.enabled?provider.model:"Optional cloud chat and tools. Offline by default.",15,MUTED,false));
        space(panel,18);
        Switch mode=setting(panel,"Device actions · Needle offline",needleEnabled);
        mode.setEnabled(!busy);
        space(panel,10);
        panel.addView(label(busy ? "Finish the current request before changing modes." :
                "Turn off for chat only in both modes. Photo attachments always stay on this phone.",15,MUTED,false));
        space(panel,20);
        Switch confirm=setting(panel,"Review uncertain actions",getPreferences(0).getBoolean("confirm",true));
        confirm.setEnabled(needleEnabled);
        confirm.setOnCheckedChangeListener((v,on)->getPreferences(0).edit().putBoolean("confirm",on).apply());
        mode.setOnCheckedChangeListener((v,on)->{
            needleEnabled=on;
            online=null;
            getPreferences(0).edit().putBoolean(NEEDLE_PREF,on).apply();
            if(!on) clearSteps();
            confirm.setEnabled(on);
            showStatus();
        });
        space(panel,10);
        panel.addView(label("Review local retries, recovered low scores and actions without arguments. Online actions and pairs always require review. Two actions maximum.",15,MUTED,false));
    }

    private EditText providerField(LinearLayout panel,String name,String value,boolean secret) {
        space(panel,12);
        panel.addView(label(name,14,MUTED,true));
        EditText field=new EditText(this);
        field.setSingleLine();
        field.setTextColor(INK);
        field.setHintTextColor(MUTED);
        field.setTextSize(15);
        field.setMinHeight(dp(48));
        field.setInputType(InputType.TYPE_CLASS_TEXT | (secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_NEXT);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setSaveEnabled(false);
        field.setText(value);
        field.setSelection(0);
        panel.addView(field,MATCH,WRAP);
        return field;
    }

    private void openProvider() {
        LinearLayout panel=sheet("Online mode");
        Dialog dialog=log;
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        Switch enable=setting(panel,"Use when connected",provider.enabled);
        space(panel,10);
        panel.addView(label("Sends typed or spoken text and up to four recent online chat turns to your provider. Keep personal data out of free models. Providers may log requests or charge fees. Offline requests stay local.",14,MUTED,false));
        EditText base=providerField(panel,"HTTPS API base · OpenAI compatible",provider.base,false);
        EditText modelId=providerField(panel,"Chat model ID",provider.model,false);
        EditText token=providerField(panel,"API key · encrypted on this device","",true);
        token.setHint(provider.saved?"Saved · leave blank to keep":"Paste your provider key");
        space(panel,10);
        Switch tools=setting(panel,"Allow tool proposals",provider.tools);
        space(panel,8);
        Switch review=setting(panel,"Double-check with Decider",provider.review);
        review.setEnabled(tools.isChecked());
        tools.setOnCheckedChangeListener((v,on)->review.setEnabled(on));
        space(panel,10);
        panel.addView(label("Tools need Device actions and a compatible model. Decider sends the request and proposed action to Perplexity via OpenRouter for a second check. Every online action needs your approval.",14,MUTED,false));
        space(panel,16);
        TextView save=label("Save settings",16,Valley.NIGHT,true);
        save.setGravity(Gravity.CENTER);
        button(save,surface(GOLD,26,0),"Save online settings",()->{
            String url=base.getText().toString().trim(),id=modelId.getText().toString().trim();
            String key=token.getText().toString().trim();
            boolean on=enable.isChecked(),actions=tools.isChecked(),check=review.isChecked();
            if(!on && !provider.saved && key.isEmpty()) { dialog.dismiss();return; }
            if(on && command().length()>0) {
                toast("Close the current draft before enabling online mode.");
                return;
            }
            try { CloudSettings.validBase(url); }
            catch(IllegalArgumentException invalid) { toast("Enter a valid HTTPS API base.");return; }
            saveProvider(dialog,()->provider.save(url,id,key,on,actions,check));
        });
        panel.addView(save,MATCH,dp(50));
        if(provider.saved) {
            TextView remove=label("Remove saved key",15,MUTED,true);
            remove.setGravity(Gravity.CENTER);
            button(remove,surface(0,22,0),"Remove saved key",()->saveProvider(dialog,provider::clear));
            panel.addView(remove,MATCH,dp(48));
        }
    }

    private interface ProviderEdit { void run() throws Exception; }
    private void saveProvider(Dialog dialog,ProviderEdit edit) {
        if(busy) return;
        busy=true;
        dialog.setCancelable(false);
        model.execute(()->{
            String problem=null;
            try { edit.run(); }
            catch(IllegalArgumentException invalid) { problem=invalid.getMessage(); }
            catch(Exception failed) { problem="Couldn’t save provider settings. Check Android Keystore."; }
            String error=problem;
            ui.post(()->{
                if(isDestroyed() || isFinishing()) return;
                busy=false;
                dialog.setCancelable(true);
                if(error!=null) { toast(error);showStatus();return; }
                provider=new CloudSettings(this);
                input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(provider.enabled?4000:280)});
                online=null;
                clearSteps();
                showStatus();
                dialog.dismiss();
                toast(provider.enabled?"Online mode enabled":"Offline mode enabled");
            });
        });
    }

    private void exportPdf(String title,String content) {
        if(busy || !resumed || content==null || content.trim().isEmpty()) return;
        liveVoice.stop();
        pdfBody=content;
        try { startActivityForResult(PdfExport.createDocumentIntent(title),SAVE_PDF); }
        catch(RuntimeException unavailable) { pdfBody=null;reply("No document picker is available."); }
    }

    private void writePdf(Uri destination) {
        String content=pdfBody;
        pdfBody=null;
        if(destination==null || content==null || getPackageName().concat(".capture").equals(destination.getAuthority())) {
            reply("PDF export canceled.");
            return;
        }
        busy=true;
        showStatus();
        model.execute(()->{
            boolean written=false;
            try { PdfExport.write(getContentResolver(),destination,content);written=true; }
            catch(java.io.IOException | RuntimeException failed) { /* Report failure below. */ }
            boolean success=written;
            ui.post(()->{
                if(isFinishing() || isDestroyed()) return;
                busy=false;
                reply(success?"PDF saved.":"Couldn’t save the PDF. Choose another location.");
            });
        });
    }

    private void choosePhoto(String question) {
        if (busy || listening || checkingMic) return;
        LinearLayout panel=sheet("Add a photo");
        panel.addView(label("Ask about a photo or leave the question blank for a description.",15,MUTED,false));
        String[] labels={"Camera","Gallery"};
        for (int i=0;i<2;i++) {
            boolean camera=i==0;
            LinearLayout row=box(true);
            row.setPadding(dp(16),0,dp(16),0);
            row.addView(new Icon(this,camera?"camera":"gallery",GOLD,24),dp(28),dp(48));
            TextView name=label(labels[i],17,INK,true);
            name.setPadding(dp(12),0,0,0);
            row.addView(name);
            button(row,surface(SURFACE,18,STROKE),labels[i],()->{
                log.dismiss();
                launchPhoto(camera,question);
            });
            space(panel,10);
            panel.addView(row,MATCH,dp(58));
        }
    }

    private void launchPhoto(boolean camera,String question) {
        pendingQuestion=question;
        try {
            if (camera) {
                capture=PhotoCapture.create(this);
                startActivityForResult(PhotoCapture.intent(capture),CAMERA);
                return;
            }
            if (Build.VERSION.SDK_INT>=33) {
                try {
                    startActivityForResult(new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES)
                            .setType("image/*"),GALLERY);
                    return;
                } catch (ActivityNotFoundException ignored) { /* Fall back to documents. */ }
            }
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),GALLERY);
        } catch (java.io.IOException | RuntimeException unavailable) {
            PhotoCapture.discard(this,capture);
            capture=null;
            pendingQuestion=null;
            toast(camera?"Couldn’t open the camera. Try Gallery.":"Couldn’t open the gallery.");
        }
    }

    private void attach(Uri uri) {
        if (photo!=null && !photo.equals(uri)) PhotoCapture.discard(this,photo);
        photo=uri;
        preview.setImageDrawable(null);
        attachment.setVisibility(uri==null ? View.GONE : View.VISIBLE);
        input.setHint(uri==null ? "Message Pico" : "Ask about this photo");
        updateSend();
        if (uri==null) return;
        Context app=getApplicationContext();
        model.execute(()->{
            Bitmap thumb=VisionTools.preview(app,uri);
            ui.post(()->{
                if (!isDestroyed() && uri.equals(photo)) preview.setImageBitmap(thumb);
            });
        });
    }

    private void analyzePhoto(Uri image,String question,boolean ocr) {
        busy=generating=true;
        analyzing=true;
        speech.stopSpeaking();
        ui.removeCallbacks(releaseChat);
        showStatus();
        Context app=getApplicationContext();
        model.execute(()->{
            String answer;
            try { answer=ocr ? VisionTools.readText(app,image) : VisionTools.answer(app,image,question); }
            catch (RuntimeException | LinkageError e) { answer="I couldn’t analyze this photo."; }
            finally { PhotoCapture.discard(app,image); }
            String response=answer;
            ui.post(()->{
                if (isDestroyed() || isFinishing()) return;
                analyzing=busy=generating=false;
                lastRoute=ocr?"Mirage OCR":"Mirage → LFM image answer";
                if (resumed) ui.postDelayed(releaseChat,60000);
                reply(response,true);
            });
        });
    }

    private void openTools() {
        if (busy || listening) return;
        liveVoice.stop();
        String[][] examples={
            {"Time","Set a timer for 10 seconds","Stop the timer","Timer status","What time is it?","What is today's date?"},
            {"Device","Open WhatsApp app","Set volume to 42 percent","Turn on the flashlight","Check battery level",
                    "Set brightness to 50 percent","Set the accent color to blue","Open Bluetooth settings"},
            {"Calls and messages","Draft a message to Sam saying hello","Call Kunal"},
            {"Photos","Take a photo","Create an album called Weekend","Move beach photos into the Summer album"},
            {"Notes","Create a note: red bag","Search notes for bag"},
            {"Two actions  ·  Review together","Check battery, then tell me the time",
                    "Set brightness to 50 percent, then set volume to 42 percent",
                    "Set volume to 42 percent, then open WhatsApp",
                    "Create a note saying red bag, then search notes for bag",
                    "Set volume to 25 percent and set a timer for 30 seconds"}
        };
        log=new Dialog(this);
        log.requestWindowFeature(Window.FEATURE_NO_TITLE);
        scene.active(false);
        log.setOnDismissListener(dialog -> scene.active(resumed));
        LinearLayout panel=box(false);
        panel.setBackground(surface(0xff111226,26,STROKE));
        panel.setPadding(dp(20),dp(14),dp(20),dp(18));
        LinearLayout head=box(true);
        head.addView(label("Tested commands",23,INK,true),new LinearLayout.LayoutParams(0,WRAP,1));
        Icon close=new Icon(this,"close",INK,20);
        button(close,surface(SURFACE,28,0),"Close",log::dismiss);
        head.addView(close,dp(48),dp(48));
        panel.addView(head,MATCH,WRAP);
        panel.addView(label("Try one or two actions. Tap an example to edit it.",15,MUTED,false));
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
        if (busy) return;
        if(!liveVoice.stop())speech.stopListening();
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
            for(int i=history.size()-1;i>=0;i--) {
                String turn=history.get(i);
                if(!turn.startsWith("P")) continue;
                TextView pdf=label("Save latest reply as PDF",15,GOLD,true);
                pdf.setGravity(Gravity.CENTER);
                button(pdf,surface(SURFACE,24,STROKE),"Save latest reply as PDF",()->{
                    log.dismiss();
                    exportPdf("Pico response",turn.substring(1));
                });
                space(panel,8);
                panel.addView(pdf,MATCH,dp(48));
                break;
            }
            TextView clear=label("Clear activity",15,INK,true);
            clear.setGravity(Gravity.CENTER);
            button(clear,surface(SURFACE,24,STROKE),"Clear activity",()->{

                history.clear();
                online=null;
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
        int chars=0;
        for(String event:history) chars+=event.length();
        while(chars>100000 && history.size()>1) chars-=history.remove(0).length();
    }
    boolean isActive() { return resumed; }
    void reply(String text) {
        reply(text, false);
    }
    private void reply(String text, boolean fromChat) {
        if(combined!=null) {
            if(combined.length()>0) combined.append("\n");
            combined.append(text);
            return;
        }
        if (activeToolRequest!=null && chat!=null && !fromChat)
            chat.rememberTurn(activeToolRequest,text);
        activeToolRequest=null;
        chatReply=fromChat;
        append(text,false);
        showStatus();
        if(!liveVoice.playReply(text) && sound && resumed)speech.speak(text);
    }
    private void send() {
        if (busy || (command().isEmpty() && photo==null)) return;
        clearSteps();
        activeToolRequest=null;
        if (photo!=null) {
            Uri selected=photo;
            photo=null; // Worker owns the file until analysis is complete.
            String question=command().isEmpty()?"Describe this photo.":command();
            closeEditor();
            append("Photo · "+question,true);
            analyzePhoto(selected,question,false);
            return;
        }
        speech.stopListening();
        speech.stopSpeaking();
        String text = command();
        closeEditor();
        submitTextRequest(text);
    }

    private void submitTextRequest(String text) {
        if(busy || text.trim().isEmpty()) { liveVoice.stop();return; }
        clearSteps();
        activeToolRequest=null;
        append(text,true);
        final boolean live=liveVoice.isActive();
        onlineTurn=provider.enabled && CloudSettings.connected(this);
        if(onlineTurn) {
            if(online==null) online=new CloudClient(this,provider.base,provider.model,
                    needleEnabled && provider.tools,provider.review);
            CloudClient client=online;
            CloudSettings config=provider;
            busy=generating=true;
            showStatus();
            model.execute(()->{
                Router.Result result;
                try { result=client.route(text,config.key(),live); }
                catch(Exception unavailable) {
                    result=new Router.Result(null,"Couldn’t unlock the API key. Save it again in Settings.",
                            "Keystore unavailable",false,false);
                }
                Router.Result decision=result;
                ui.post(()->completeTurn(text,decision,live));
            });
            return;
        }
        if(provider.enabled) {
            online=null;
            toast("No connection. Using offline Pico for this request.");
        }

        ui.removeCallbacks(releaseChat);
        if (chat==null) chat=new Lfm(this);
        Router router=new Router(needleEnabled && (!provider.enabled || provider.tools)?new Needle(this):null,chat);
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
            ui.post(() -> completeTurn(text,decision,live));
        });
    }

    private void completeTurn(String text,Router.Result result,boolean live) {
        if(isDestroyed() || isFinishing()) return;
        if(live && !liveVoice.isActive()) {
            busy=generating=false;
            online=null;
            lastRoute="Live stopped · result discarded";
            showStatus();
            return;
        }
        if(!result.chat) liveVoice.stop();
        finishRouting(text,result);
    }

    private void finishRouting(String text, Router.Result result) {
        if (isDestroyed() || isFinishing()) return;
        busy=generating=false;
        lastRoute=(provider.enabled && !onlineTurn?"No connection → local → ":"")+result.trace;
        showStatus();
        if (resumed) ui.postDelayed(releaseChat,60000);
        if (result.steps.length==0) {
            reply(result.message,result.chat);
        } else if (!needleEnabled || result.steps.length>Needle.MAX_ACTIONS) {
            reply("No actions were run.");
        } else if (!resumed) {
            reply("Pico was in the background. Please repeat the request.");
        } else if (result.steps.length>1) {
            pendingSteps=result.steps;
            batchRequest=text;
            stepIndex=0;
            reviewSteps();
        } else if (onlineTurn || (result.confirm && needsReview(text,result.call))) {
            boolean pdf="create_pdf".equals(result.call.name);
            reply("Please confirm this action.");
            planReview=new AlertDialog.Builder(this).setTitle(pdf?"Review PDF":onlineTurn?"Review online action":"Did I understand correctly?")
                .setMessage(pdf?result.call.args.optString("title")+"\n\n"+result.call.args.optString("text"):result.call.prompt)
                .setPositiveButton(pdf?"Choose location":"Continue",(dialog,which)->execute(text,result.call))
                .setNegativeButton("Cancel",(dialog,which)->cancelReview())
                .setOnCancelListener(dialog->cancelReview()).show();
            planReview.setOnDismissListener(dialog->planReview=null);
        } else execute(text,result.call);
    }

    private void cancelReview() {
        clearSteps();
        lastRoute+=" → canceled";
        reply("Canceled.");
    }

    private void clearSteps() {
        pendingSteps=null;
        batchRequest=null;
        nextAction.setVisibility(View.GONE);
    }

    private void reviewSteps() {
        if(pendingSteps==null || !resumed || busy || listening || editing) return;
        if(planReview!=null && planReview.isShowing()) return;
        StringBuilder preview=new StringBuilder();
        for(int i=stepIndex;i<pendingSteps.length;i++) {
            ToolCall step=pendingSteps[i];
            preview.append(i+1).append(". ").append(step.name.replace('_',' '));
            for(java.util.Iterator<String> keys=step.args.keys();keys.hasNext();) {
                String key=keys.next();
                preview.append("\n    ").append(key.replace('_',' ')).append("  ·  ").append(step.args.optString(key));
            }
            preview.append("\n\n");
        }
        planReview=new AlertDialog.Builder(this).setTitle("Review actions")
            .setMessage(preview+"After an app or permission opens, return to Pico to continue. A new request clears remaining steps.")
            .setPositiveButton("Continue",(d,w)->runSteps())
            .setNegativeButton("Cancel",(d,w)->cancelReview())
            .setOnCancelListener(d->cancelReview()).show();
        planReview.setOnDismissListener(d->planReview=null);
    }

    private void runSteps() {
        if(!needleEnabled || !resumed || isFinishing() || isDestroyed() || pendingSteps==null || pendingSteps.length>Needle.MAX_ACTIONS) return;
        // Only actions that return their result inline may run back to back.
        // Never launch a second picker, dialog or activity over the first.
        nextAction.setVisibility(View.GONE);
        combined=new StringBuilder();
        while(stepIndex<pendingSteps.length) {
            ToolCall step=pendingSteps[stepIndex];
            switch(step.name) {
                case "get_time": case "get_date": case "get_battery": case "get_timer_status":
                case "set_volume": case "set_theme": case "set_brightness":
                    stepIndex++;
                    execute(batchRequest,step);
                    continue;
            }
            break;
        }
        String results=combined.toString();
        combined=null;
        if(!results.isEmpty()) reply(results);
        if(stepIndex<pendingSteps.length) execute(batchRequest,pendingSteps[stepIndex++]);
        if(stepIndex==pendingSteps.length) clearSteps();
        else {
            nextAction.setText("Review next  ·  "+(stepIndex+1)+" of "+pendingSteps.length);
            nextAction.setVisibility(View.VISIBLE);
        }
    }

    void galleryReply(String message) {
        if("Canceled.".equals(message)) clearSteps();
        reply(message);
    }

    private boolean needsReview(String original,ToolCall call) {
        if (getPreferences(0).getBoolean("confirm",true)) return true;
        return !call.argumentsIn(original) || ToolCall.blocked(original);
    }

    private void execute(String original, ToolCall call) {
        if (!needleEnabled || !resumed || isFinishing() || isDestroyed()) return;
        activeToolRequest=onlineTurn?null:original;
        if(onlineTurn) lastRoute+=" → dispatched "+call.name;
        try {
            switch (call.name) {
                case "create_pdf":
                    exportPdf(call.args.getString("title"),call.args.getString("title")+"\n\n"+call.args.getString("text"));
                    break;
                case "set_timer": startTimer(call.args.getInt("seconds")); break;
                case "cancel_timer":
                    CancelRequest removal=CancelRequest.parse(original);
                    if (deadline>0 && removal!=null && removal.seconds>0 && removal.seconds!=total)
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
                    String time=call.args.optString("time","");
                    boolean next="next".equalsIgnoreCase(time);
                    CancelRequest alarm=new CancelRequest(next?CancelRequest.Target.NEXT_ALARM:CancelRequest.Target.ALARM,
                            0,time.isEmpty() || next ? null : CancelRequest.alarmTime(time));
                    reply(DeviceActions.dismissAlarm(this,alarm));
                    break;
                case "get_time": reply(DeviceActions.time(this)); break;
                case "get_date": reply(DeviceActions.date()); break;
                case "open_app":
                    AppRequest app=new AppRequest(call.args.getString("app"),false);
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
                case "create_album": case "move_photos": case "delete_photos":
                case "search_documents": case "take_screenshot": {
                    String result=GalleryActions.run(this,call);
                    if(result!=null) reply(result);
                    break;
                }
                case "set_theme": case "set_brightness": case "adjust_setting": case "toggle_setting":
                case "open_website": case "play_music": case "control_music": {
                    String result=ExtraControls.run(this,call);
                    if(result!=null) reply(result);
                    break;
                }
                case "send_message":
                    PhoneTools.execute(this,"draft_message",new org.json.JSONObject()
                        .put("contact",call.args.getString("recipient")).put("text",call.args.getString("text")));
                    break;
                case "speak":
                    reply(sound?call.args.getString("text"):"Voice replies are muted. Turn on the speaker to read aloud.");
                    break;
                case "emergency_sos":
                    new AlertDialog.Builder(this).setTitle("Open your dialer?")
                        .setMessage("Pico cannot contact emergency services. Dial the local emergency number yourself.")
                        .setNegativeButton("Cancel",null)
                        .setPositiveButton("Open dialer",(dialog,which)->{
                            try { startActivity(new Intent(Intent.ACTION_DIAL)); }
                            catch(RuntimeException unavailable) { reply("Dialer unavailable. No call was made."); }
                        }).show();
                    break;
                case "take_photo": reply(DeviceActions.takePhoto(this)); break;
                case "describe_image": case "describe_screen": case "extract_text":
                    activeToolRequest=null; // Never replay OCR or photo data into routing.
                    releaseChat.run();
                    if ("describe_screen".equals(call.name)) { pendingOcr=false; launchPhoto(false,original); }
                    else {
                        pendingOcr="extract_text".equals(call.name);
                        choosePhoto(original);
                    }
                    break;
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
        if(!liveVoice.stop())speech.stopListening();
        scene.cheer();
        if(log!=null) log.dismiss();
        reply("Time’s up! Your timer has finished.");
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] grants) {
        super.onRequestPermissionsResult(code,names,grants);
        PhoneTools.onRequestPermissionsResult(this,code,grants);
        StorageTools.onRequestPermissionsResult(this,code,grants);
        speech.onRequestPermissionsResult(code,grants);
        if (code==LIVE_MIC_PERMISSION) {
            toast(grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED
                    ? "Tap Live voice to start."
                    : "Allow microphone access in Android settings to use live voice.");
        }
        if (code==102 && (grants.length==0 || grants[0]!=PackageManager.PERMISSION_GRANTED))
            toast("Keep Pico open to get timer alerts.");
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code==SAVE_PDF) {
            writePdf(result==RESULT_OK && data!=null?data.getData():null);
            return;
        }
        if(GalleryActions.result(this,code,result,data)) return;
        if (code!=CAMERA && code!=GALLERY) return;
        Uri selected=code==CAMERA ? capture : data==null ? null : data.getData();
        String question=pendingQuestion;
        capture=null;
        pendingQuestion=null;
        if (result!=RESULT_OK || selected==null || !"content".equals(selected.getScheme())) {
            if (code==CAMERA) PhotoCapture.discard(this,selected);
            if (question!=null) reply("No image selected.");
            return;
        }
        if (question!=null) analyzePhoto(selected,question,pendingOcr);
        else {
            attach(selected);
            edit(command(),true);
        }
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
        if(!liveVoice.stop())speech.stopListening();
        scene.active(false);
        if (TimerAlarm.visible == this) TimerAlarm.visible = null;
        ui.removeCallbacks(tick);
        super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && liveVoice!=null) liveVoice.stop();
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

        state.putParcelable("capture",capture);
        state.putString("pdfBody",pdfBody);
        state.putParcelable("photo",photo);
        state.putString("photoQuestion",pendingQuestion);
        state.putBoolean("photoOcr",pendingOcr);
        state.putBoolean("chatReply",chatReply);
        state.putBoolean("editing",editing);
        state.putString("draft",input.getText().toString());
    }
    @Override protected void onDestroy() {
        if(planReview!=null) planReview.dismiss();
        if(log!=null)log.dismiss();

        if (isFinishing()) {
            PhotoCapture.discard(this,photo);
            PhotoCapture.discard(this,capture);
        }
        PhoneTools.onDestroy(this);
        liveVoice.stop();
        speech.close();
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
