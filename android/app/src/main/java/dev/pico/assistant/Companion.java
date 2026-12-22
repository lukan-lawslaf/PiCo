package dev.pico.assistant;

import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import java.util.EnumMap;
import java.util.concurrent.*;
import java.util.function.Consumer;

import static dev.pico.assistant.Scene.Avatar;

/** Each model builds its own materials once. All poses are drawn on the UI thread. */
abstract class Companion {
    private static final ExecutorService BUILDER=Executors.newSingleThreadExecutor();
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    // The UI owns the map. Picker chips, preview and Home subscribe to the same in-flight build.
    private static final EnumMap<Avatar,CompletableFuture<Companion>> MODELS=new EnumMap<>(Avatar.class);

    static void warmPicker(){
        for(Avatar avatar:Avatar.values())if(avatar!=Avatar.ORIGINAL)model(avatar);
    }

    private static CompletableFuture<Companion> model(Avatar avatar){
        return MODELS.computeIfAbsent(avatar,id->CompletableFuture.supplyAsync(()->{
            switch(id){
                case EARTH: return new Earth();
                case NOVA: return new BlackHole();
                case GHOST: return new Ghost();
                case MYSTIC: return new Mystic();
                default: throw new IllegalArgumentException(id.name());
            }
        },BUILDER));
    }

    static void prepare(Avatar avatar,Consumer<Companion> ready){
        CompletableFuture<Companion> build=model(avatar);
        if(build.isDone())ready.accept(build.join());
        else build.thenAcceptAsync(ready,MAIN::post);
    }

    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Path star=new Path();
    private final float x,y,spacing,radius;
    private final int color;
    private final Shader bloom;
    private final Shader starlight=light(0,0,2,0x99ffb559,0x00ff9223);

    Companion(float x,float y,float spacing,float radius,int color,int glow){
        this.x=x;
        this.y=y;
        this.spacing=spacing;
        this.radius=radius;
        this.color=color;
        bloom=glow==0?null:light(0,0,4*radius,glow,glow&0xffffff);
        star.moveTo(0,-1);
        star.quadTo(.09f,-.12f,.82f,0);
        star.quadTo(.09f,.12f,0,1);
        star.quadTo(-.09f,.12f,-.82f,0);
        star.quadTo(-.09f,-.12f,0,-1);
        star.close();
    }

    abstract void body(Canvas canvas,double t,float level,float beat,boolean thinking);

    final void draw(Canvas c,double t,float open,float level,float beat,boolean thinking,boolean speaking){
        solid(Color.WHITE);
        body(c,t,level,beat,thinking);
        float look=thinking?3*sin(t*3):.65f*sin(t*.84);
        for(int side=-1;side<=1;side+=2){
            c.save();
            c.translate(x+spacing*side+look,y+(speaking?1.5f*sin(t*11+side):0)-beat);
            float half=radius*(.38f+open*(2.05f+level*.64f+beat*.48f));
            if(bloom!=null){
                c.save();
                c.scale(1,.6f+open);
                c.drawCircle(0,0,4*radius,fill(bloom));
                c.restore();
            }
            c.drawRoundRect(-radius,-half,radius,half,radius,radius,solid(color));
            c.restore();
        }
    }

    final void shine(Canvas c,float x,float y,float r){
        c.save();
        c.translate(x,y);
        c.scale(r,r);
        c.drawCircle(0,0,2,fill(starlight));
        c.drawPath(star,solid(0xffffefa9));
        c.scale(.58f,.72f);
        c.drawPath(star,solid(Color.WHITE));
        c.restore();
    }

    final Paint solid(int color){
        ink.setStyle(Paint.Style.FILL);
        ink.setShader(null);
        ink.setColor(color);
        return ink;
    }
    final Paint fill(Shader shader){
        solid(Color.WHITE);
        ink.setShader(shader);
        return ink;
    }
    final Paint stroke(float width,int color){
        solid(color);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(width);
        return ink;
    }
    static RadialGradient light(float x,float y,float r,int... colors){
        return new RadialGradient(x,y,r,colors,null,Shader.TileMode.CLAMP);
    }
    static LinearGradient ramp(float x,float y,float u,float v,int... colors){
        return new LinearGradient(x,y,u,v,colors,null,Shader.TileMode.CLAMP);
    }
    static Bitmap layer(int w,int h){return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);}
    static float sin(double angle){return (float)Math.sin(angle);}
    static float cos(double angle){return (float)Math.cos(angle);}
    static float clamp(float x){return Math.max(0,Math.min(1,x));}
    static Path curve(float x,float y,float... points){
        Path path=new Path();
        path.moveTo(x,y);
        for(int i=0;i<points.length;i+=6)
            path.cubicTo(points[i],points[i+1],points[i+2],points[i+3],points[i+4],points[i+5]);
        return path;
    }
}
