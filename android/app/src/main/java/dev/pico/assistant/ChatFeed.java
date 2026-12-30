package dev.pico.assistant;

import android.os.SystemClock;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Display the stored turns directly. Transient execution events stay out of prompts and SQLite. */
final class ChatFeed extends LinearLayout {
    private static final int MATCH=-1,WRAP=-2;
    private final MainActivity activity;
    private final ArrayList<String> rendered=new ArrayList<>();
    private final LinearLayout messages,events,steps,line;
    private final Chronometer elapsed;
    private final TextView status,draft;
    private final ProgressBar spinner;
    private final ArrayList<String> trail=new ArrayList<>();
    private TextView lastAnswer;
    private int anchor=-1;
    private boolean running,expanded;
    private String current="";
    private int dp(int n){return Panels.dp(getContext(),n);}

    ChatFeed(MainActivity a){
        super(a);activity=a;
        setOrientation(VERTICAL);
        messages=Panels.box(a,false);addView(messages,MATCH,WRAP);
        events=Panels.box(a,false);
        events.setPadding(dp(13),dp(3),dp(13),dp(3));
        events.setBackground(Panels.rounded(a,0xc91b1e32,17));
        line=Panels.box(a,true);
        spinner=new ProgressBar(a,null,android.R.attr.progressBarStyleSmall);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Panels.MINT));
        line.addView(spinner,dp(19),dp(19));
        status=Panels.label(a,"",14,Panels.TEXT,true);
        status.setPadding(dp(9),dp(6),dp(6),dp(6));
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        line.addView(status,new LayoutParams(0,WRAP,1));
        elapsed=new Chronometer(a);
        elapsed.setTextSize(13);elapsed.setTextColor(Panels.SUB);
        elapsed.setFontFeatureSettings("tnum");
        line.addView(elapsed,WRAP,WRAP);
        line.setMinimumHeight(dp(42));
        line.setOnClickListener(v->{expanded=!expanded;update();});
        steps=Panels.box(a,false);
        steps.setPadding(dp(3),0,0,dp(7));
        events.addView(line,MATCH,WRAP);events.addView(steps,MATCH,WRAP);
        events.setVisibility(GONE);
        draft=Panels.label(a,"",17,Panels.TEXT,false);
        draft.setLineSpacing(dp(2),1.075f);
        draft.setTextDirection(TEXT_DIRECTION_FIRST_STRONG);
        draft.setPadding(0,dp(14),0,dp(14));
        draft.setShadowLayer(dp(3),0,1,0xa6000014);
        addView(draft,MATCH,WRAP);
        draft.setVisibility(GONE);
    }
    void reset(){
        clearDraft();
        elapsed.stop();running=false;current="";trail.clear();steps.removeAllViews();
        messages.removeAllViews();rendered.clear();lastAnswer=null;anchor=-1;
    }
    void begin(String text){
        clearDraft();
        if(events.getParent()==messages)messages.removeView(events);
        messages.addView(events,MATCH,WRAP);
        trail.clear();steps.removeAllViews();
        current=text;running=true;expanded=true;
        elapsed.setBase(SystemClock.elapsedRealtime());elapsed.start();elapsed.setVisibility(VISIBLE);
        update();
    }
    void activity(String text){
        if(!running || current.equals(text))return;
        current=text;update();
    }
    private void clearDraft(){
        draft.setVisibility(GONE);draft.setText("");
    }
    void preview(String text){
        if(!running)return;
        if(text.isEmpty()){clearDraft();return;}
        if(draft.getVisibility()!=VISIBLE)activity("Writing reply");
        draft.setText(text);
        draft.setVisibility(VISIBLE);
    }
    void recorded(String text){
        if(!running || text.isEmpty() || trail.size()>=24)return;
        trail.add(text);
        LinearLayout row=Panels.box(activity,true);
        row.addView(new Art.Icon(activity,"chevron",Panels.MINT,14),dp(16),dp(24));
        TextView description=Panels.label(activity,text,14,0xffd9def4,false);
        description.setPadding(dp(9),dp(3),0,dp(3));
        row.addView(description,new LayoutParams(0,WRAP,1));
        steps.addView(row,MATCH,WRAP);
        update();
    }
    void finish(boolean stopped){
        if(!running)return;
        clearDraft();
        elapsed.stop();running=false;expanded=false;
        current=stopped?"Stopped":"";
        update();
    }
    private void update(){
        int count=trail.size();
        events.setVisibility(running || count>0 || !current.isEmpty()?VISIBLE:GONE);
        spinner.setVisibility(running?VISIBLE:GONE);
        steps.setVisibility(expanded && count>0?VISIBLE:GONE);
        line.setEnabled(count>0);
        String details=count+(count==1?" step":" steps")+(expanded?"  ▴":"  ▾");
        String title=running?current:count==0?current:(current.isEmpty()?"Activity":"Stopped")+" · "+details;
        status.setText(title);
        status.setTextColor(running?Panels.TEXT:Panels.ACCENT);
        elapsed.setVisibility(running?VISIBLE:GONE);
        if(!running)elapsed.stop();
    }
    /** Keep existing selectable TextViews and scroll state across status updates. */
    void show(List<String> history,List<String> sources){
        if(rendered.size()>history.size() || (!rendered.isEmpty() && rendered.get(0)!=history.get(0))){
            boolean resume=running;
            if(events.getParent()==messages)messages.removeView(events);
            messages.removeAllViews();rendered.clear();lastAnswer=null;anchor=-1;
            if(!resume)events.setVisibility(GONE);
        }
        for(int i=rendered.size();i<history.size();i++){
            String entry=history.get(i);
            rendered.add(entry);
            if(entry.startsWith("U")){
                anchor=messages.getChildCount();
                lastAnswer=null;
            } else if(i==0 || history.get(i-1).startsWith("P"))anchor=messages.getChildCount();
            TextView body=addMessage(activity,messages,entry,sources.get(i),i);
            if(entry.startsWith("P"))lastAnswer=body;
        }
        if(running && events.getParent()==null)messages.addView(events,MATCH,WRAP);
    }
    TextView answer(){return lastAnswer;}
    int target(int height){
        if(messages.getChildCount()==0)return 0;
        View view=messages.getChildAt(Math.max(0,Math.min(anchor,messages.getChildCount()-1)));
        int top=Math.max(0,view.getTop()-dp(6));
        if(running || lastAnswer==null)return Math.max(0,getHeight()-height+dp(22));
        // Keep the question and first lines of a long reply together when possible.
        int answerTop=lastAnswer.getTop();
        if(answerTop-top>height*0.55f)top=Math.max(0,answerTop-Math.min(height/3,dp(82)));
        return top;
    }
    static TextView addMessage(MainActivity a,LinearLayout parent,String entry,String source,int index){
        boolean user=entry.startsWith("U");
        String body=entry.substring(1);
        TextView text=Panels.label(a,"",user?16:17,Panels.TEXT,false);
        text.setLineSpacing(Panels.dp(a,2),1.075f);
        text.setTextDirection(TEXT_DIRECTION_FIRST_STRONG);
        text.setShadowLayer(Panels.dp(a,3),0,1,0xa6000014);
        ReplyText.bind(text,body,!user);
        if(user){
            text.setBackground(Panels.rounded(a,0xf02e3352,20));
            text.setPadding(Panels.dp(a,16),Panels.dp(a,11),Panels.dp(a,16),Panels.dp(a,11));
            LayoutParams p=new LayoutParams(WRAP,WRAP);
            p.gravity=Gravity.END;p.setMarginStart(Panels.dp(a,38));
            p.topMargin=Panels.dp(a,10);p.bottomMargin=Panels.dp(a,12);
            parent.addView(text,p);
        }else{
            LinearLayout author=Panels.box(a,true);
            author.addView(new Art.Icon(a,"spark",Art.GOLD,18),Panels.dp(a,19),Panels.dp(a,34));
            TextView name=Panels.label(a,"Pico",15,Art.GOLD,true);
            name.setPadding(Panels.dp(a,6),0,Panels.dp(a,10),0);
            author.addView(name,WRAP,WRAP);
            TextView model=Panels.label(a,source,13,0xffc4c9de,false);
            model.setSingleLine(true);model.setEllipsize(TextUtils.TruncateAt.END);
            author.addView(model,new LayoutParams(0,WRAP,1));
            TextView more=Panels.label(a,"•••",15,Panels.SUB,true);
            more.setGravity(Gravity.CENTER);
            author.addView(more,Panels.dp(a,38),Panels.dp(a,44));
            Panels.press(author,0,15,"Pico"+(source.isEmpty()?"":" · "+source)+". Answer options",()->a.answerMenu(body,index));
            parent.addView(author,MATCH,WRAP);
            text.setPadding(0,0,0,Panels.dp(a,14));
            parent.addView(text,MATCH,WRAP);
        }
        return text;
    }
}
