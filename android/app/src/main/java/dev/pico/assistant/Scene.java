package dev.pico.assistant;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Voice input drives the side bars. The timer and speaker events drive Pico's pose. */
final class Scene extends View {
    private static final int CREAM=0xfffff6bc, GOLD=0xffffd753, CORAL=0xffff9562,
            DARK=0xff321c39, EDGE=0xff9d4f42, ORANGE=0xffffb238;
    private final Paint pen=new Paint();
    private final Bitmap valley=new Valley().paint();
    private final Rect area=new Rect();
    private final Shader light=new RadialGradient(0,0,26,new int[]{0xbbffb347,0x56ffbc57,0x00ffa34e},
            new float[]{0,.52f,1},Shader.TileMode.CLAMP);
    private static final int[][] STARS={{20,94,2},{186,139,3},{57,170,2},{218,124,1},
            {35,61,1},{227,52,2},{104,51,1},{77,146,1},{166,67,1},{19,193,1},
            {66,327,1},{195,352,1},{53,298,1},{212,294,1},{31,349,1},{221,307,1}};
    // Half-width in pixels for each scanline of the sprite.
    private static final int[] BODY={5,8,10,11,12,13,13,14,14,14,15,15,15,15,15,15,14,14,13,12,11,9,7};
    private boolean listening, thinking, speaking, awake, finished;
    private float power, level, timer = -1;
    private long celebrate;
    Scene(Context context) { super(context); }

    void active(boolean active) { awake=active; invalidate(); }
    void audio(float rms) { power=Math.min(1,Math.max(0,(rms+2)/12)); }
    void speaking(boolean active) { speaking=active; invalidate(); }
    void state(boolean mic, boolean busy, float progress) {
        listening=mic;
        if(!mic) power=0;
        thinking=busy;
        timer=progress;
        invalidate();
    }
    void cheer() {
        finished=true;
        celebrate=SystemClock.uptimeMillis();
        invalidate();
    }
    private void pixel(Canvas c,int x,int y,int w,int h,int color){
        pen.setColor(color);
        c.drawRect(x,y,x+w,y+h,pen);
    }
    private void star(Canvas c,int x,int y,int size,int color) {
        pixel(c,x-size,y,2*size+1,1,color);
        pixel(c,x,y-size,1,2*size+1,color);
        if(size>2)pixel(c,x-1,y-1,3,3,color);
    }
    @Override protected void onDraw(Canvas c) {
        int w=getWidth(), h=getHeight();
        if(h<1 || w<1)return;
        boolean animate=awake && ValueAnimator.areAnimatorsEnabled();
        long now=SystemClock.uptimeMillis();
        float t=animate ? (now%120000)/1000f : 0;
        if(now-celebrate>2600)finished=false;
        area.set(0,0,w,h);
        pen.setColor(Color.WHITE);
        c.drawBitmap(valley,null,area,pen);
        float unit=Math.min(w/256f,h/370f);
        for(int i=0;i<STARS.length;i++){
            int[] s=STARS[i];
            float f=(float)Math.sin(1.9*t+i*3.7);
            c.save();
            c.translate(w*s[0]/256f,h*s[1]/400f+(s[1]>260?unit*3*f:0));
            c.scale(unit,unit);
            star(c,0,0,s[2],((int)(165+80*f)<<24)|(s[1]>260?0xffdb72:0xfff7d1));
            c.restore();
        }
        c.save();
        c.translate(w*.5f,h*.536f);
        float scale=Math.max(1,Math.round(Math.min(w/103f,h/158f)));
        c.scale(scale,scale);
        level+=(power-level)*.32f;
        if(timer>=0 || thinking) {
            pen.setAntiAlias(true);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setStrokeWidth(.65f);
            pen.setColor(0x60fff5ff);
            c.drawCircle(0,0,24,pen);
            pen.setColor(CREAM);
            pen.setStrokeWidth(1.15f);
            c.drawArc(-24,-24,24,24,thinking?t*220:-90,thinking?92:360*timer,false,pen);
            pen.setStyle(Paint.Style.FILL);
            pen.setAntiAlias(false);
        }
        if(listening || speaking) {
            for(int side=-1;side<=1;side+=2)for(int i=0;i<7;i++){
                float v=speaking?.64f:level;
                int size=1+(int)((1+v*10)*(.5+.5*Math.cos(t*11+i*1.24))*(1-i*.09));
                pixel(c,side*(27+3*i)-1,-size,2,2*size,CREAM);
            }
        }
        if(finished)for(int i=0;i<20;i++){
            double a=i*2.4;
            float d=18+(now-celebrate)%1200/55f;
            star(c,(int)(Math.sin(a)*d),(int)(Math.cos(a)*d),1,i%2==0?CREAM:GOLD);
        }
        float jump=finished && animate ? 3f*(float)Math.abs(Math.sin((now-celebrate)*.006)) : 0;
        c.translate(0,((float)Math.sin(t*2.3))*1.1f-level*1.2f-jump);
        pen.setShader(light);
        pen.setAlpha(255);
        c.drawCircle(0,0,26,pen);
        pen.setShader(null);
        boolean blink=animate && now%4400<145;
        drawPico(c,t,blink);
        if(timer<0 && !thinking && !speaking && !listening){
            star(c,19,-12,2,CREAM);
            star(c,-20,-5,1,0xfffff5cd);
            star(c,17,12,1,GOLD);
            if(Math.sin(t*2)>.1)pixel(c,23,-16,1,1,GOLD);
        }
        c.restore();
        if(animate && isShown())postInvalidateDelayed(listening || speaking || thinking || finished?50:92);
    }
    private void drawPico(Canvas c,float t,boolean blink) {
        // A tiny sprout aerial and two paddling feet.
        pixel(c,-1,-16,2,6,EDGE);
        pixel(c,0,-16,1,5,ORANGE);
        pixel(c,0,-17,6,3,GOLD);
        pixel(c,2,-18,5,2,CREAM);
        pixel(c,-5,-16,5,2,GOLD);
        pixel(c,-6,-17,4,2,CREAM);
        int step=(int)Math.round(Math.sin(3*t));
        for(int side=-1;side<=1;side+=2){
            int x=side<0?-10:4;
            int y=9+side*step;
            pixel(c,x,y,6,4,EDGE);
            pixel(c,x+1,y+2,4,2,ORANGE);
            pixel(c,x+1,y+4,4,1,EDGE);
            int a=side<0?-18:13;
            int b= (finished || listening) ? -5 : 1+side*step;
            pixel(c,a,b,5,5,EDGE);
            pixel(c,a-1,b+1,7,3,ORANGE);
            pixel(c,a,b,5,3,GOLD);
            pixel(c,a+1,b,3,1,CREAM);
        }
        for(int i=0;i<BODY.length;i++){
            int r=BODY[i],y=i-12;
            pixel(c,-r,y,2*r,1,EDGE);
            if(i==BODY.length-1 || i==0)continue;
            pixel(c,-r+1,y,2*r-2,1,i>20?CORAL:i>18?ORANGE:GOLD);
            if(i<19){
                pixel(c,r-3,y,2,1,ORANGE);
                pixel(c,-r+1,y,2*r-5,1,i<3?CREAM:0xffffe76a);
                if(i>3 && i<12) pixel(c,-r+1,y,1,1,CREAM);
            }
        }
        pixel(c,-10,-8,4,2,0xfffffacf);
        pixel(c,-12,-6,2,2,CREAM);
        int gaze=thinking?1:0;
        for(int side=-1;side<=1;side+=2){
            int x=(side<0?-8:5)+gaze, y=thinking?-5:-3;
            if(finished){
                pixel(c,x,y,3,1,DARK);
                pixel(c,x-1,y+1,1,2,DARK);
                pixel(c,x+3,y+1,1,2,DARK);
            } else if(blink)pixel(c,x,y+3,3,1,DARK);
            else {
                pixel(c,x,y,3,5,DARK);
                pixel(c,x+1,y,1,1,CREAM);
            }
            pixel(c,side<0?-11:7,3,4,2,0xffff9266);
        }
        if(speaking || listening){
            int open=speaking?(int)Math.round(1.5+Math.sin(t*19)):Math.round(level*3);
            pixel(c,-2,2,4,2+open,DARK);
            pixel(c,-1,3+open,2,1,CORAL);
        } else {
            pixel(c,-3,2,1,1,DARK);
            pixel(c,-2,3,4,1,DARK);
            pixel(c,2,2,1,1,DARK);
        }
    }
}
