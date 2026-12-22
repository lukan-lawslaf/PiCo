package dev.pico.assistant;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import java.lang.ref.WeakReference;

/** Rotating printed panoramas. Only cached bitmap opacity changes during a transition. */
final class Sky extends View {
    static final String[] WALLPAPER_IDS={"valley","afterglow","moonprint","wildflowers","halftone","amber_tide",
            "stones","loki","eclipse"};
    static final String[] WALLPAPER_NAMES={"Valley","Pixel","Dither","ASCII","Halftone","Motion Blur",
            "Stonehenge","Loki","Eclipse"};
    private static final long DWELL_MS=16000;
    private static final long FADE_MS=1000;
    private final Paint filtered=new Paint(Paint.FILTER_BITMAP_FLAG);
    private int horizon;
    private final RectF crop=new RectF();
    private final Paint vignette=new Paint();
    private int vignetteHeight;
    private final Paint shade=new Paint();
    private int edge=-1, fade;
    private String selected=WALLPAPER_IDS[0], displayed, priorId, pending;
    private Bitmap current, previous;
    private float opacity=1;
    private ValueAnimator transition;
    private boolean active, rotating;
    private int requestVersion;
    private final AccessibilityManager accessibility;
    private final Runnable advance=()->request(nextWallpaper(displayed==null?selected:displayed),true);

    Sky(Context context) {
        super(context);
        accessibility=context.getSystemService(AccessibilityManager.class);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    static String normalizeWallpaper(String id) {
        if(WallpaperArt.CUSTOM.equals(id))return id;
        for(String candidate:WALLPAPER_IDS) if(candidate.equals(id))return candidate;
        return WALLPAPER_IDS[0];
    }

    static String nextWallpaper(String id) {
        for(int i=0;i<WALLPAPER_IDS.length;i++)
            if(WALLPAPER_IDS[i].equals(id))return WALLPAPER_IDS[(i+1)%WALLPAPER_IDS.length];
        return WALLPAPER_IDS[0];
    }

    String wallpaper(){ return selected; }
    String visibleWallpaper(){ return displayed==null ? selected : displayed; }

    void setWallpaper(String id) {
        String normalized=normalizeWallpaper(id);
        if(normalized.equals(selected) && normalized.equals(displayed) && pending==null
                && !WallpaperArt.CUSTOM.equals(normalized))return;
        selected=normalized;
        request(selected,false);
    }

    void setRotating(boolean enabled){
        if(rotating==enabled)return;
        rotating=enabled;
        if(!rotating && !selected.equals(displayed))request(selected,false);
        updateMotion();
    }

    void setActive(boolean enabled){
        if(active==enabled)return;
        active=enabled;
        updateMotion();
    }

    private boolean motionAllowed(){
        return ValueAnimator.areAnimatorsEnabled() && (accessibility==null || !accessibility.isTouchExplorationEnabled());
    }

    private boolean canAnimate(){
        return active && isAttachedToWindow() && isShown() && hasWindowFocus() &&
                getWindowVisibility()==VISIBLE && motionAllowed();
    }

    private void updateMotion(){
        if(advance==null)return;
        removeCallbacks(advance);
        if(transition!=null && transition.isStarted()){
            if(!motionAllowed())finishTransition();
            else if(canAnimate() && transition.isPaused())transition.resume();
            else if(!canAnimate() && !transition.isPaused())transition.pause();
        }
        if(canAnimate() && rotating && pending==null && transition==null)postDelayed(advance,DWELL_MS);
    }

    private void request(String id,boolean automatic){
        removeCallbacks(advance);
        if(automatic && (!rotating || !canAnimate()))return;
        int version=++requestVersion;
        pending=null;
        if(id.equals(displayed) && current!=null && !WallpaperArt.CUSTOM.equals(id)){updateMotion();return;}
        pending=id;
        // A render may outlive its activity. Hold only a weak view reference in the shared loader.
        WeakReference<Sky> reference=new WeakReference<>(this);
        WallpaperArt.load(getContext(),id,false,bitmap->{
            Sky sky=reference.get();
            if(sky!=null)sky.install(id,version,automatic,bitmap);
        });
    }

    private void install(String id,int version,boolean automatic,Bitmap bitmap){
        if(version!=requestVersion)return;
        pending=null;
        if(bitmap==null && WallpaperArt.CUSTOM.equals(id)){
            setWallpaper("valley");
            return;
        }
        if(bitmap==null || (automatic && (!rotating || !canAnimate()))){updateMotion();return;}
        finishTransition();
        previous=WallpaperArt.CUSTOM.equals(displayed)?null:current;
        priorId=displayed;
        current=bitmap;
        displayed=id;
        if(previous!=null && canAnimate()){
            opacity=0;
            ValueAnimator animator=ValueAnimator.ofFloat(0,1);
            transition=animator;
            animator.setDuration(FADE_MS);
            animator.setInterpolator(new AccelerateDecelerateInterpolator());
            animator.addUpdateListener(frame->{
                opacity=(float)frame.getAnimatedValue();
                invalidate();
                if(opacity>=1 && transition==animator){
                    transition=null;
                    previous=null;
                    updateMotion();
                }
            });
            animator.start();
        } else {
            previous=null;
            opacity=1;
            invalidate();
        }
        updateMotion();
    }

    private void finishTransition(){
        if(transition!=null){
            ValueAnimator animator=transition;
            transition=null;
            animator.removeAllUpdateListeners();
            animator.cancel();
        }
        previous=null;
        opacity=1;
        invalidate();
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        if(current==null && pending==null)request(selected,false);
        updateMotion();
    }

    @Override protected void onDetachedFromWindow(){
        ++requestVersion;
        pending=null;
        removeCallbacks(advance);
        finishTransition();
        super.onDetachedFromWindow();
    }

    @Override protected void onVisibilityChanged(View changedView,int visibility){
        super.onVisibilityChanged(changedView,visibility);
        updateMotion();
    }

    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        updateMotion();
    }

    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        updateMotion();
    }

    void shadeThrough(int bottom, int feather, int landscapeHeight) {
        if (horizon!=landscapeHeight) {
            horizon=landscapeHeight;
            invalidate();
        }
        if(bottom==0) { if(edge!=0) { edge=0; invalidate(); } return; }
        if (edge==bottom && fade==feather) return;
        edge=bottom;
        fade=feather;
        // More coverage as text approaches the bright horizon.
        float factor=Math.max(0,Math.min(1,(bottom/(float)Math.max(1,getHeight())-.24f)*3.4f));
        int dark=Color.argb((int)(170+factor*58),9,11,34);
        shade.setShader(new LinearGradient(0,0,0,bottom+feather,
                new int[]{0xb8090b22,dark,dark,0x00090b22},
                new float[]{0,bottom*.75f/(bottom+feather),bottom/(float)(bottom+feather),1},
                Shader.TileMode.CLAMP));
        invalidate();
    }
    @Override protected void onDraw(Canvas c) {
        c.drawColor(Valley.NIGHT);
        int height=horizon>0?horizon:getHeight();
        if(height!=vignetteHeight){
            vignetteHeight=height;
            vignette.setShader(new LinearGradient(0,0,0,Math.max(1,height-2),
                    new int[]{0xc2090b20,0x00090b20,0x00090b20,0x66090b20,Valley.NIGHT},
                    new float[]{0,.23f,.59f,.8f,1},Shader.TileMode.CLAMP));
        }
        c.save();
        c.clipRect(0,0,getWidth(),height);
        if(previous!=null)drawPrint(c,previous,priorId,height,255);
        if(current!=null)drawPrint(c,current,displayed,height,(int)(255*opacity));
        c.restore();
        c.drawRect(0,0,getWidth(),getHeight(),vignette);
        if (edge>0) c.drawRect(0,0,getWidth(),edge+fade,shade);
    }

    private void drawPrint(Canvas canvas,Bitmap image,String id,int height,int alpha){
        filtered.setAlpha(alpha);
        WallpaperArt.cover(image,getWidth(),height,crop);
        // Keep the walking figure below Pico and the eclipse clear of the Home controls.
        if("loki".equals(id))crop.offset(0,Math.min(-crop.top,.15f*height));
        if("eclipse".equals(id))crop.offset(0,Math.min(-crop.top,.07f*height));
        canvas.drawBitmap(image,null,crop,filtered);
    }
}

/** Shared companion renderer for Home, the intro and previews. */
final class Scene extends View {
    enum Avatar {
        ORIGINAL("Original"), NOVA("Black Hole"), EARTH("Earth"), GHOST("Ghost"), MYSTIC("Mystic");

        final String label;
        Avatar(String label){ this.label=label; }
        static Avatar saved(Context context){
            String name=context.getSharedPreferences("appearance",Context.MODE_PRIVATE).getString("avatar","");
            for(Avatar avatar:values())if(avatar.name().equals(name))return avatar;
            return ORIGINAL;
        }
        void save(Context context){
            context.getSharedPreferences("appearance",Context.MODE_PRIVATE).edit().putString("avatar",name()).apply();
        }
    }
    private Avatar avatar;
    private Companion companion;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds=new RectF(-49,-49,49,49);
    private static final Bitmap globe=makeGlobe();
    private final Shader halo=new RadialGradient(0,0,81,
            new int[]{0x77fcdda7,0x58aeb4ff,0x00ddd2ff},new float[]{0,.54f,1},Shader.TileMode.CLAMP);
    private final Path spark=new Path();
    private boolean listening,thinking,speaking,awake;
    private float power,level,timer=-1;
    private long celebrate=-5000, poseStart;

    Scene(Context context) {
        this(context,Avatar.saved(context));
    }

    Scene(Context context,Avatar initial) {
        super(context);
        setAvatar(initial);
        spark.moveTo(0,-1);
        spark.quadTo(.10f,-.12f,.82f,0);
        spark.quadTo(.10f,.12f,0,1);
        spark.quadTo(-.10f,.12f,-.82f,0);
        spark.quadTo(-.10f,-.12f,0,-1);
        spark.close();
        setContentDescription("Play with Pico");
        setOnClickListener(v -> { if(!thinking && !listening) cheer(); });
    }

    Avatar avatar(){ return avatar; }

    void setAvatar(Avatar next){
        if(avatar==next)return;
        avatar=next;
        poseStart=SystemClock.uptimeMillis();
        companion=null;
        if(next!=Avatar.ORIGINAL)Companion.prepare(next,model->{
            if(avatar!=next)return;
            companion=model;
            invalidate();
        });
        invalidate();
    }

    // Bake the small ASCII texture once. Only the orbit, eyes and pose move.
    private static Bitmap makeGlobe() {
        Bitmap b=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);
        c.translate(128,128);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new RadialGradient(-17,-30,156,
                new int[]{0xff10122c,0xff171a42,0xff35357e,0xff8970ca,0xffffba9d},
                new float[]{0,.45f,.74f,.91f,1},Shader.TileMode.CLAMP));
        c.drawCircle(0,0,125,p);
        p.setShader(null);
        p.setTypeface(Typeface.MONOSPACE);
        p.setTextSize(11);
        p.setTextAlign(Paint.Align.CENTER);
        final String marks=".:+*";
        for(int row=-14;row<=14;row++) {
            for(int col=-15;col<=15;col++) {
                float x=col*8, y=row*8;
                float d=(float)Math.hypot(x,y)/121;
                if (d>.975f) continue;
                double flow=Math.cos(row*.96+Math.sin(col*.29+row*.09)*2.6+col*.25);
                float weight=(float)(.45+.55*flow)*(.3f+.7f*d);
                float brightness=Math.max(0,(d-.53f)*1.7f)+weight*.42f;
                if (brightness<.17f) continue;
                p.setColor(y>62 ? 0xffffe3b2 : y<-56 ? 0xffb4edff : 0xffbfb6ff);
                p.setAlpha(Math.min(245,(int)(brightness*221)));
                if ((col+3*row)%4==0 || weight>.62f) {
                    int i=Math.min(3,(int)(brightness*3.4f));
                    c.drawText(marks,i,i+1,x,y+3,p);
                } else c.drawCircle(x,y,.5f+brightness*1.55f,p);
            }
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3.2f);
        p.setAlpha(255);
        p.setShader(new LinearGradient(-42,-110,42,118,
                new int[]{0xffdbffff,0xff92aaff,0xffbe9dff,0xffffedbb},null,Shader.TileMode.CLAMP));
        c.drawCircle(0,0,124,p);
        return b;
    }

    void active(boolean active) { awake=active; invalidate(); }
    void audio(float rms) { power=Math.min(1,Math.max(0,(rms+2)/12)); }
    void speaking(boolean active) { speaking=active; invalidate(); }
    void state(boolean mic,boolean busy,float progress) {
        listening=mic;
        if (!mic) power=0;
        thinking=busy;
        timer=progress;
        invalidate();
    }
    void cheer() { celebrate=SystemClock.uptimeMillis(); invalidate(); }

    private void glint(Canvas c,float x,float y,float r,int color) {
        c.save();
        c.translate(x,y);
        c.scale(r,r);
        pen.setColor(color);
        c.drawPath(spark,pen);
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        if (getHeight()<1 || getWidth()<1) return;
        boolean animate=awake && ValueAnimator.areAnimatorsEnabled();
        long now=SystemClock.uptimeMillis();
        long elapsed=avatar==Avatar.ORIGINAL ? now : now-poseStart;
        float beat=animate ? Math.max(0,1-(now-celebrate)/1100f) : 0;
        level+=(power-level)*.36f;
        float u=Math.min(getWidth()/200f,getHeight()/166f);
        c.translate(getWidth()/2f,getHeight()/2f);
        c.scale(u,u);
        drawPose(c,animate ? elapsed : 0,beat,animate);
        if (animate && isShown() && getWindowVisibility()==VISIBLE){
            if(avatar==Avatar.ORIGINAL)
                postInvalidateDelayed(listening || thinking || speaking || beat>0 ? 42 : 125);
            else postInvalidateDelayed(27);
        }
    }

    private void drawPose(Canvas c,long elapsed,float beat,boolean animate){
        double t=elapsed*.001;
        if(avatar==Avatar.ORIGINAL)
            c.translate(0,(float)Math.sin(t*1.5)*3-10*beat*(float)Math.sin(beat*Math.PI));
        pen.setShader(halo);
        pen.setAlpha(255);
        c.drawCircle(0,0,81,pen);
        pen.setShader(null);
        if(avatar==Avatar.ORIGINAL)drawOriginal(c,t,beat,animate && elapsed%4850<145);
        else if(companion!=null){
            float open=animate ? Math.min(1,Math.abs((elapsed+1200)%4850-95)/85f) : 1;
            companion.draw(c,t,open,level,beat,thinking,speaking);
        }
        drawFeedback(c,t);
    }

    private void drawOriginal(Canvas c,double t,float beat,boolean blink){
        float tilt=-17+(float)Math.sin(t*.8)*3;
        float radius=75+level*6;
        c.save();
        c.rotate(tilt);
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeWidth(1);
        pen.setColor(0x9adbe0ff);
        c.drawOval(-radius,-22,radius,22,pen);
        c.restore();
        pen.setStyle(Paint.Style.FILL);
        pen.setColor(Color.WHITE);
        c.drawBitmap(globe,null,bounds,pen);
        float eye=blink ? 1.7f : 9+beat*2+level*3;
        for(int i=-1;i<=1;i+=2) {
            float x=12*i+(thinking?4*(float)Math.sin(t*4):0);
            float y=-5+(speaking?2*(float)Math.cos(t*11+i):0);
            pen.setColor(0x3078f2ff);
            c.drawRoundRect(x-5,y-eye-1,x+5,y+eye+1,5,5,pen);
            pen.setColor(0xffe4ffff);
            c.drawRoundRect(x-3.6f,y-eye,x+3.6f,y+eye,4,4,pen);
        }
        c.save();
        c.rotate(tilt);
        pen.setStyle(Paint.Style.STROKE);
        pen.setColor(0x77d2bcff);
        pen.setStrokeWidth(.72f);
        c.drawArc(-radius-4,-26,radius+4,26,21,143,false,pen);
        pen.setStrokeWidth(1.6f);
        pen.setColor(0xffffe4ad);
        c.drawArc(-radius,-22,radius,22,0,180,false,pen);
        pen.setStyle(Paint.Style.FILL);
        double a=thinking ? t*3.1 : .48+.32*Math.sin(t*1.3);
        float sx=(float)Math.cos(a)*radius, sy=(float)Math.sin(a)*22;
        if (sy>0 || Math.abs(sx)>49) {
            pen.setColor(0x42ffce74);
            c.drawCircle(sx,sy,9,pen);
            glint(c,sx,sy,9,0xffffec9d);
        }
        c.restore();
        glint(c,-54,-34,6+beat*3,0xffffedb4);
        glint(c,-63,-23,2.9f,0xffefe6ff);
        glint(c,43,-45,3.8f,0xffdafcff);
    }

    private void drawFeedback(Canvas c,double t){
        if (timer>=0) {
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setStrokeWidth(2.2f);
            pen.setColor(0xffffda7c);
            float r=avatar==Avatar.ORIGINAL?54:73;
            c.drawArc(-r,-r,r,r,-90,timer*360,false,pen);
            pen.setStyle(Paint.Style.FILL);
        }
        if(listening || speaking) {
            pen.setColor(0xfff9f6ff);
            for(int side=-1;side<=1;side+=2)for(int i=0;i<4;i++){
                float x=side*(79+5*i);
                float h=1.5f+(speaking?9:3+level*10)*(.5f+.5f*(float)Math.cos(t*11+i*1.4));
                c.drawRoundRect(x-1.35f,-h,x+1.35f,h,2,2,pen);
            }
        }
    }
}
