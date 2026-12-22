package dev.pico.assistant;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.*;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.LinearInterpolator;
import android.widget.*;

/** A short motion sequence using the same printed landscape and companion as home. */
final class Welcome extends FrameLayout {
    private static final String[] TITLES={"Meet Pico.","Think out loud.","Take Pico anywhere."};
    private static final String[] LINES={"Your pocket assistant","Talk, write or share a photo","Even when you’re offline"};
    private final Sky sky;
    private final Scene orbit;
    private final TextView title, line;
    private final View tint;
    private final ValueAnimator clock=ValueAnimator.ofFloat(0,3);
    private final Runnable done;
    private final boolean still;
    private final float density;
    private final String[] wallpapers=new String[3];
    private int page=-1;
    private boolean ending;

    Welcome(Context context,Runnable done) {
        this(context,done,Sky.WALLPAPER_IDS[0],true);
    }

    Welcome(Context context,Runnable done,String wallpaper,boolean rotate) {
        super(context);
        this.done=done;
        density=getResources().getDisplayMetrics().density;
        AccessibilityManager accessibility=context.getSystemService(AccessibilityManager.class);
        still=!ValueAnimator.areAnimatorsEnabled() || (accessibility!=null && accessibility.isTouchExplorationEnabled());
        wallpapers[0]=Sky.normalizeWallpaper(wallpaper);
        for(int i=1;i<wallpapers.length;i++)wallpapers[i]=rotate && !still?
                Sky.nextWallpaper(wallpapers[i-1]):wallpapers[0];
        setBackgroundColor(Valley.NIGHT);
        setClickable(true);
        setClipToPadding(false);
        sky=new Sky(context);
        addView(sky,-1,-1);
        tint=new View(context);
        tint.setBackgroundColor(0);
        addView(tint,-1,-1);
        orbit=new Scene(context);
        orbit.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        orbit.setClickable(false);
        orbit.setFocusable(false);
        addView(orbit,new LayoutParams(dp(244),dp(202),Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        LinearLayout captions=new LinearLayout(context);
        captions.setOrientation(LinearLayout.VERTICAL);
        captions.setGravity(Gravity.CENTER);
        captions.setPadding(dp(14),0,dp(14),0);
        title=label(37,Art.INK);
        title.setTypeface(Typeface.SERIF);
        title.setLetterSpacing(-.04f);
        title.setSingleLine(true);
        title.setAutoSizeTextTypeUniformWithConfiguration(17,37,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        captions.addView(title,-1,dp(58));
        line=label(16,0xffdcdbed);
        captions.addView(line,-1,-2);
        LayoutParams copy=new LayoutParams(-1,-2,Gravity.BOTTOM);
        copy.bottomMargin=dp(78);
        addView(captions,copy);
        TextView skip=label(15,Art.INK);
        skip.setText(still?"Continue":"Skip");
        skip.setOnClickListener(v->finish());
        skip.setFocusable(true);
        GradientDrawable pill=new GradientDrawable();
        pill.setColor(0x682f304a);
        pill.setStroke(dp(1),0x3dffffff);
        pill.setCornerRadius(dp(25));
        skip.setBackground(pill);
        LayoutParams control=new LayoutParams(dp(still?108:76),dp(48),Gravity.END|Gravity.TOP);
        control.topMargin=dp(8);
        control.setMarginEnd(dp(18));
        addView(skip,control);
        if(Build.VERSION.SDK_INT>=30) setOnApplyWindowInsetsListener((v,insets)->{
            Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            // Let the panorama bleed under the status bar, keeping controls inset.
            setPadding(bars.left,0,bars.right,bars.bottom);
            control.topMargin=bars.top+dp(8);
            skip.requestLayout();
            return insets;
        });
        else setFitsSystemWindows(true);
        clock.setDuration(5700);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(a->frame((float)a.getAnimatedValue()));
        frame(still?.5f:0);
    }

    private TextView label(int sp,int color) {
        TextView v=new TextView(getContext());
        v.setGravity(Gravity.CENTER);
        v.setTextColor(color);
        v.setTextSize(sp);
        return v;
    }
    private int dp(int x){return Math.round(x*density);}

    @Override protected void onMeasure(int w,int h) {
        super.onMeasure(w,h);
        int height=getMeasuredHeight()-getPaddingTop()-getPaddingBottom();
        int size=Math.max(0,Math.min(dp(206),(height-dp(180))/2));
        orbit.measure(MeasureSpec.makeMeasureSpec(size*200/166,MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(size,MeasureSpec.EXACTLY));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b) {
        super.onLayout(changed,l,t,r,b);
        int height=sky.getHeight();
        sky.shadeThrough(0,0,(int)(height*.87f));
        orbit.offsetTopAndBottom(Math.max(dp(38),(int)(height*.35f)-orbit.getHeight()/2));
        frame(still?.5f:clock.getAnimatedFraction()*3);
    }
    private void frame(float time) {
        int step=Math.min(2,(int)time);
        float f=time-step;
        if(step!=page){
            page=step;
            sky.setWallpaper(wallpapers[step]);
            title.setText(TITLES[step]);
            line.setText(LINES[step]);
            if(!still) {
                orbit.state(false,step==1,-1);
                if(step==2)orbit.cheer();
            }
        }
        if(still)return;
        float reveal=Math.min(1,f*5);
        float opacity=Math.min(reveal,Math.max(0,(1-f)*6));
        title.setAlpha(opacity);
        line.setAlpha(opacity*opacity);
        title.setTranslationY(dp(14)*(1-reveal));
        line.setTranslationY(dp(22)*(1-reveal));
        float scale=1.10f-.032f*time;
        sky.setScaleX(scale);
        sky.setScaleY(scale);
        sky.setTranslationY(-dp(6)*(3-time));
        tint.setAlpha(.55f+.24f*(float)Math.cos(time*3.14));
        // A subtle color wash connects the three prints with the companion's own palette.
        float night=Math.max(0,1-time*.85f);
        float dawn=Math.max(0,1-Math.abs(time-1.55f));
        tint.setBackgroundColor(Color.argb((int)(night*54+dawn*22),
                (int)(36+204*dawn),36,(int)(111+45*night)));
        float arrive=Math.min(1,time*2.7f);
        float zoom=1-(1-arrive)*(1-arrive)*.74f;
        orbit.setScaleX(zoom);
        orbit.setScaleY(zoom);
        orbit.setAlpha(arrive);
        orbit.setRotation(-38*(1-arrive));
        if(time>=3 && !ending)post(this::finish);
    }
    void play(){
        if(still || ending)return;
        sky.setActive(true);
        orbit.active(true);
        if(clock.isPaused())clock.resume();
        else if(!clock.isStarted())clock.start();
    }
    void pause(){
        sky.setActive(false);
        orbit.active(false);
        if(clock.isRunning())clock.pause();
    }
    private void finish(){
        if(!ending && isAttachedToWindow()){
            ending=true;
            done.run();
        }
    }
    @Override protected void onDetachedFromWindow(){
        ending=true;
        clock.cancel();
        sky.setActive(false);
        orbit.active(false);
        super.onDetachedFromWindow();
    }
}
