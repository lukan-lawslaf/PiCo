package dev.pico.assistant;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.widget.*;

/** Shared native sheet components. Sizing arguments use dp unless marked as pixels. */
final class Panels {
    static final int BG=0xff141416, CARD=0xff222225, TEXT=0xfff7f7fa, SUB=0xffb4b4be,
            LINE=0x26ffffff, ACCENT=0xffb7caff, DANGER=0xffff8686;
    static final int BLUE=0xffa9d5ff, MINT=0xff8ae3ca, LILAC=0xffd2bdff, PEACH=0xffffc99d;
    private Panels(){}
    static int dp(Context c,int n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
    static LinearLayout box(Context c,boolean horizontal){
        LinearLayout layout=new LinearLayout(c);
        layout.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        layout.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.TOP);
        return layout;
    }
    static TextView label(Context c,String text,int sp,int color,boolean medium){
        TextView t=new TextView(c);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(medium?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    static GradientDrawable rounded(Context c,int color,int radius){
        GradientDrawable g=new GradientDrawable();
        g.setCornerRadius(dp(c,radius));
        g.setColor(color);
        return g;
    }
    static void press(View v,int color,int radius,String title,Runnable action){
        Context c=v.getContext();
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33b7caff),rounded(c,color,radius),rounded(c,Color.WHITE,radius)));
        if(title!=null)v.setContentDescription(title);
        v.setOnClickListener(unused->action.run());
        v.setFocusable(true);
    }
    static View close(Context c,Runnable action){
        FrameLayout hit=new FrameLayout(c);
        View glyph=new Art.Icon(c,"close",TEXT,17);
        glyph.setBackground(rounded(c,0xff303033,20));
        hit.addView(glyph,new FrameLayout.LayoutParams(dp(c,34),dp(c,34),Gravity.CENTER));
        press(hit,0,24,"Close",action);
        return hit;
    }
    static LinearLayout head(Context c,String title,Runnable dismiss){
        LinearLayout row=box(c,true);
        TextView t=label(c,title,27,TEXT,true);
        t.setLetterSpacing(-.028f);
        if(Build.VERSION.SDK_INT>=28)t.setAccessibilityHeading(true);
        row.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(close(c,dismiss),dp(c,48),dp(c,48));
        return row;
    }
    static View handle(Context c){
        FrameLayout frame=new FrameLayout(c);
        frame.setTag("pico.handle");
        View line=new View(c);
        line.setBackground(rounded(c,0xff555559,3));
        frame.addView(line,new FrameLayout.LayoutParams(dp(c,36),dp(c,4),Gravity.CENTER));
        return frame;
    }
    static void divider(LinearLayout parent,int left){
        Context c=parent.getContext();
        View line=new View(c);
        line.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Math.max(1,dp(c,1)/2));
        lp.setMarginStart(dp(c,left));
        parent.addView(line,lp);
    }
    static View icon(Context c,String glyph,int ink,int bg){
        Art.Icon v=new Art.Icon(c,glyph,ink,18);
        v.setBackground(rounded(c,bg,10));
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }
    static void show(Dialog dialog,Activity a,int heightPx){
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        window.setDimAmount(.55f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        int w=a.getWindow().getDecorView().getWidth(),h=a.getWindow().getDecorView().getHeight();
        dialog.show();
        window.setLayout(w>0?Math.min(dp(a,560),w):-1,heightPx>0 && h>0?Math.min(heightPx,(int)(h*.92f)):heightPx);
        View content=dialog.findViewById(android.R.id.content);
        if(content==null)return;
        if(ValueAnimator.areAnimatorsEnabled()){
            content.setTranslationY(dp(a,30));
            content.animate().translationY(0).setDuration(210).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
        }
        View grip=content.findViewWithTag("pico.handle");
        if(grip!=null)grip.setOnTouchListener(new View.OnTouchListener(){
            float start;
            public boolean onTouch(View v,MotionEvent event){
                switch(event.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        start=event.getRawY();
                        content.animate().cancel();
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        content.setTranslationY(Math.max(0,event.getRawY()-start));
                        return true;
                    case MotionEvent.ACTION_UP:
                        if(content.getTranslationY()>dp(a,90)){dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK));
                            dialog.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BACK));}
                        // An intercepted back press can keep a review open.
                    case MotionEvent.ACTION_CANCEL:
                        content.setTranslationY(0);
                        return true;
                    default:return false;
                }
            }
        });
    }

    static LinearLayout group(LinearLayout parent,String title){
        Context c=parent.getContext();
        if(title!=null){
            TextView text=label(c,title,14,SUB,true);
            text.setPadding(dp(c,12),dp(c,20),0,dp(c,8));
            if(Build.VERSION.SDK_INT>=28)text.setAccessibilityHeading(true);
            parent.addView(text,-1,-2);
        }
        LinearLayout group=box(c,false);
        group.setBackground(rounded(c,CARD,18));
        group.setClipToOutline(true);
        parent.addView(group,-1,-2);
        return group;
    }

    static LinearLayout link(LinearLayout parent,String glyph,int color,String title,String detail,Runnable action){
        Context c=parent.getContext();
        if(parent.getChildCount()>0)divider(parent,glyph==null?16:60);
        LinearLayout row=box(c,true);
        row.setPadding(dp(c,14),dp(c,10),dp(c,12),dp(c,10));
        row.setMinimumHeight(dp(c,56));
        if(glyph!=null)row.addView(icon(c,glyph,color,(color&0xffffff)|0x20_000000),dp(c,32),dp(c,32));
        LinearLayout labels=box(c,false);
        labels.setPadding(glyph==null?0:dp(c,13),0,dp(c,8),0);
        labels.addView(label(c,title,16,TEXT,false),-1,-2);
        if(detail!=null && !detail.isEmpty()){
            TextView summary=label(c,detail,14,SUB,false);
            summary.setPadding(0,dp(c,2),0,0);
            labels.addView(summary,-1,-2);
        }
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(new Art.Icon(c,"chevron",SUB,16),dp(c,18),dp(c,24));
        press(row,0,0,detail==null?title:title+", "+detail,action);
        parent.addView(row,-1,-2);
        return row;
    }
}
