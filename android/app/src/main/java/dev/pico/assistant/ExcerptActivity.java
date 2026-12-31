package dev.pico.assistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Untrusted text stays outside the chat library, device router, web tools and speech. */
public final class ExcerptActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private int dp(int n){return Panels.dp(this,n);}
    private TextView label(LinearLayout box,String text,int size,int color){
        TextView view=Panels.label(this,text,size,color,false);
        view.setPadding(0,dp(10),0,dp(10));
        box.addView(view,-1,-2);
        return view;
    }
    static String excerpt(Intent intent){
        if(!"text/plain".equals(intent.getType()))return "";
        String action=intent.getAction();
        String field=Intent.ACTION_SEND.equals(action)?Intent.EXTRA_TEXT:
                Intent.ACTION_PROCESS_TEXT.equals(action)?Intent.EXTRA_PROCESS_TEXT:null;
        if(field==null)return "";
        try{
            CharSequence value=intent.getCharSequenceExtra(field);
            return value==null || value.length()>1600?"":value.toString().trim();
        }catch(RuntimeException malformed){return "";}
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(Panels.BG);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        LinearLayout panel=Panels.box(this,false);
        panel.setPadding(dp(20),dp(24),dp(20),dp(28));
        scroll.addView(panel,-1,-2);
        panel.addView(Panels.head(this,"Review text",this::finish),-1,-2);
        label(panel,"On this phone  ·  No chat history",14,Panels.MINT);
        label(panel,"Share selected text from another app or paste up to 1,600 characters. Check names, dates and requests against the original.",15,Panels.SUB);
        EditText editor=new EditText(this);
        editor.setGravity(Gravity.TOP);editor.setMinLines(5);editor.setMaxLines(10);
        editor.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1600)});
        editor.setTextColor(Panels.TEXT);editor.setTextSize(16);editor.setHintTextColor(Panels.SUB);
        editor.setHint("Paste a message or email excerpt");
        editor.setBackground(Panels.rounded(this,Panels.CARD,16));
        editor.setPadding(dp(14),dp(14),dp(14),dp(14));
        editor.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        editor.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        String initial=excerpt(getIntent());
        editor.setText(initial);
        if(initial.isEmpty() && getIntent().getAction()!=null)
            label(panel,"Select a shorter plain-text passage or paste it below.",14,Panels.PEACH);
        panel.addView(editor,-1,-2);
        TextView answer=label(panel,"",16,Panels.TEXT);
        answer.setTextIsSelectable(true);
        answer.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        TextView run=label(panel,"Summarize offline",16,Panels.BG);
        run.setGravity(Gravity.CENTER);run.setMinHeight(dp(50));
        Panels.press(run,Panels.ACCENT,24,"Summarize offline",()->{
            String data=editor.getText().toString().trim();
            if(data.isEmpty()){editor.setError("Enter a passage first.");return;}
            run.setEnabled(false);editor.setEnabled(false);
            answer.setText("Reading on device…");
            worker.execute(()->{
                String result;
                try{
                    result=new Lfm(this,false).summarize(data);
                }catch(Exception | LinkageError failure){
                    result="Couldn’t summarize this passage locally. Try a shorter selection.";
                }
                String text=result;
                runOnUiThread(()->{
                    if(isDestroyed() || isFinishing())return;
                    answer.setText(text);run.setEnabled(true);editor.setEnabled(true);
                });
            });
        });
        LinearLayout gmail=Panels.group(panel,"Gmail");
        Panels.link(gmail,"globe",Panels.BLUE,"Review important unread mail","Open Gmail in your default web account",()->{
            DeviceStep.Outcome o=AndroidHandoff.dispatch(this,new ToolCall("review_gmail",new org.json.JSONObject()));
            if(!o.ok)Toast.makeText(this,o.message,Toast.LENGTH_SHORT).show();
        });
        label(panel,"Pico has no mailbox access. In another Gmail account, search for",14,Panels.SUB);
        label(panel,"is:important is:unread",16,Panels.ACCENT).setTextIsSelectable(true);
        setContentView(scroll);
    }
    @Override protected void onDestroy(){
        worker.shutdownNow();
        super.onDestroy();
    }
}
