package dev.pico.assistant;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** Static panorama and a feathered reading shade. No per-frame wallpaper redraws. */
final class Sky extends View {
    private final Bitmap valley=new Valley().paint();
    private final Rect area=new Rect();
    private final Paint shade=new Paint();
    private int edge=-1, fade;
    Sky(Context context) { super(context); }

    void shadeThrough(int bottom, int feather) {
        if (edge==bottom && fade==feather) return;
        edge=bottom;
        fade=feather;
        // More coverage as text approaches the bright horizon.
        float factor=Math.max(0,Math.min(1,(bottom/(float)Math.max(1,getHeight())-.24f)*3.4f));
        int dark=Color.argb((int)(86+factor*141),9,11,34);
        shade.setShader(new LinearGradient(0,0,0,bottom+feather,
                new int[]{0x34090b22,dark,dark,0x00090b22},
                new float[]{0,bottom*.75f/(bottom+feather),bottom/(float)(bottom+feather),1},
                Shader.TileMode.CLAMP));
        invalidate();
    }
    @Override protected void onDraw(Canvas c) {
        area.set(0,0,getWidth(),getHeight());
        c.drawBitmap(valley,null,area,null);
        if (edge>0) c.drawRect(0,0,getWidth(),edge+fade,shade);
    }
}

/** Pico's companion. A stippled night sky in a tilted orbit, with a travelling north star. */
final class Scene extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF bounds=new RectF(-49,-49,49,49);
    private final Bitmap globe=makeGlobe();
    private final Shader halo=new RadialGradient(0,0,81,
            new int[]{0x77fcdda7,0x58aeb4ff,0x00ddd2ff},new float[]{0,.54f,1},Shader.TileMode.CLAMP);
    private final Path spark=new Path();
    private boolean listening,thinking,speaking,awake;
    private float power,level,timer=-1;
    private long celebrate=-5000;

    Scene(Context context) {
        super(context);
        spark.moveTo(0,-1);
        spark.quadTo(.10f,-.12f,.82f,0);
        spark.quadTo(.10f,.12f,0,1);
        spark.quadTo(-.10f,.12f,-.82f,0);
        spark.quadTo(-.10f,-.12f,0,-1);
        spark.close();
        setContentDescription("Play with Pico");
        setOnClickListener(v -> { if(!thinking && !listening) cheer(); });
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
        double t=animate ? now*.001 : 0;
        float beat=animate ? Math.max(0,1-(now-celebrate)/1100f) : 0;
        level+=(power-level)*.36f;
        float u=Math.min(getWidth()/200f,getHeight()/166f);
        c.translate(getWidth()/2f,getHeight()/2f);
        c.scale(u,u);
        c.translate(0,(float)Math.sin(t*1.5)*3-10*beat*(float)Math.sin(beat*Math.PI));
        pen.setShader(halo);
        pen.setAlpha(255);
        c.drawCircle(0,0,81,pen);
        pen.setShader(null);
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
        boolean blink=animate && now%4850<145;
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
        if (timer>=0) {
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setStrokeWidth(2.2f);
            pen.setColor(0xffffda7c);
            c.drawArc(-54,-54,54,54,-90,timer*360,false,pen);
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
        if (animate && isShown()) postInvalidateDelayed(listening || thinking || speaking || beat>0 ? 42 : 80);
    }
}
