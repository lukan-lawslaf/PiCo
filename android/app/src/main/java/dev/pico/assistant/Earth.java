package dev.pico.assistant;

import android.graphics.*;
import java.util.Random;

/** Orthographic globe centred on the Atlantic. Land and cloud fields share the same sphere normals. */
final class Earth extends Companion {
    private static final int SIZE=352;
    private static final float R=52;
    private final Bitmap globe=layer(SIZE,SIZE), weather=layer(SIZE,SIZE), moon=layer(80,80);
    private final RectF disc=new RectF(-R,-R,R,R);
    private final Shader air=new RadialGradient(0,0,64,new int[]{0,0,0x8870dfff,0x282089ff,0x00044aff},
            new float[]{0,.75f,.807f,.87f,1},Shader.TileMode.CLAMP);

    Earth(){
        super(-2,-6,9.6f,3.1f,0xffffefc4,0x62ffb56c);
        surface();
        satellite();
    }

    // Longitude/latitude outlines. Smaller bays and surface relief come from fractal noise.
    private static void land(Canvas c,Paint p,int... coords){
        Path shape=new Path();
        shape.moveTo(coords[0],coords[1]);
        for(int i=2;i<coords.length;i+=2)shape.lineTo(coords[i],coords[i+1]);
        shape.close();
        c.drawPath(shape,p);
    }
    private static int[] atlas(){
        Bitmap map=layer(720,360);
        Canvas c=new Canvas(map);
        c.translate(360,180);
        c.scale(2,-2);
        Paint p=new Paint();
        land(c,p,-165,72,-142,70,-124,71,-95,72,-84,69,-95,64,-94,57,-84,55,-77,61,-79,63,
                -66,60,-58,53,-65,50,-60,46,-70,43,-74,40,-76,35,-81,31,-80,25,-83,26,-84,30,
                -91,29,-97,27,-97,21,-92,18,-90,21,-87,21,-89,16,-83,15,-83,10,-77,8,-78,6,
                -85,9,-93,15,-104,20,-116,31,-123,38,-125,49,-132,54,-140,59,-160,55);
        land(c,p,-80,9,-73,12,-68,11,-62,10,-59,7,-51,4,-50,0,-45,-2,-35,-6,-35,-11,-40,-17,
                -41,-22,-48,-25,-50,-29,-57,-36,-62,-40,-67,-47,-65,-54,-72,-55,-75,-45,-72,-34,
                -70,-21,-76,-14,-81,-5,-78,1);
        land(c,p,-73,78,-51,83,-19,81,-20,72,-24,68,-41,59,-50,63,-55,72);
        land(c,p,-89,72,-80,74,-62,66,-68,62,-77,67);
        land(c,p,-84,23,-76,21,-74,20,-81,21);
        land(c,p,-74,20,-68,19,-72,18);
        land(c,p,-59,51,-54,50,-53,47,-58,48);
        land(c,p,-17,15,-16,22,-10,29,-5,36,10,37,11,33,22,32,32,31,40,12,51,12,43,-1,40,-15,
                35,-23,27,-34,18,-35,12,-21,13,-10,9,3,3,6,-4,5,-11,6);
        land(c,p,-9,37,-9,44,-2,44,-5,49,2,51,10,55,18,55,26,61,23,69,50,70,66,73,138,71,
                159,53,140,28,95,18,80,8,68,24,57,26,51,15,43,14,35,31,26,37,21,36,17,44,
                11,45,16,39,13,38,7,44,1,43,-1,38);
        land(c,p,5,58,5,63,17,69,29,71,22,65,15,56);
        land(c,p,-6,50,-3,54,-6,58,-2,59,2,52,1,51);
        land(c,p,-11,51,-9,55,-6,55,-6,52);
        land(c,p,-24,64,-20,67,-13,66,-15,63);
        int[] mask=new int[720*360];
        map.getPixels(mask,0,720,0,0,720,360);
        map.recycle();
        return mask;
    }

    private static float hash(int x,int y){
        int h=x*374761393+y*668265263;
        h=(h^(h>>>13))*1274126177;
        return ((h^(h>>>16))&65535)/65535f;
    }
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    private static float noise(float x,float y){
        int i=(int)Math.floor(x),j=(int)Math.floor(y);
        x-=i;y-=j;
        x*=x*(3-2*x);y*=y*(3-2*y);
        return mix(mix(hash(i,j),hash(i+1,j),x),mix(hash(i,j+1),hash(i+1,j+1),x),y);
    }
    private static float terrain(float x,float y){
        float n=0,weight=.52f;
        for(int k=0;k<5;k++){
            n+=weight*noise(x,y);
            float nx=1.68f*x-1.32f*y;
            y=1.32f*x+1.68f*y;
            x=nx;
            weight*=.51f;
        }
        return n;
    }
    private static int rgb(float r,float g,float b){
        return Color.rgb((int)Math.min(255,r),(int)Math.min(255,g),(int)Math.min(255,b));
    }
    private void surface(){
        int[] mask=atlas(),pixels=new int[SIZE*SIZE],clouds=new int[SIZE*SIZE];
        float tilt=.19f,ct=cos(tilt),st=sin(tilt);
        for(int j=0;j<SIZE;j++)for(int i=0;i<SIZE;i++){
            float x=(2*i+1f)/SIZE-1,y=(2*j+1f)/SIZE-1;
            float d=x*x+y*y;
            if(d>=1)continue;
            float z=(float)Math.sqrt(1-d);
            float lon=(float)Math.toDegrees(Math.atan2(x,z*ct+y*st))-38;
            float lat=(float)Math.toDegrees(Math.asin(Math.min(1,z*st-y*ct)));
            float n=terrain(14*x,14*y), rock=terrain(60*x,60*y);
            int u=Math.round(360+lon*2+7*(n-.5f)),v=Math.round(180-lat*2+6*(rock-.5f));
            int idx=Math.min(mask.length-722,Math.max(721,v*720+u));
            float daylight=clamp(.64f*z-.48f*x-.6f*y);
            float lit=.23f+.83f*daylight;
            float r,g,b;
            if(mask[idx]!=0){
                float sand=clamp(1.65f-Math.abs(lat-23)*.125f+2*(n-.5f))*clamp((lon+30)*.06f);
                float snow=clamp((lat-57)*.09f+1.9f*(rock-.45f));
                float relief=.71f+.43f*rock+.24f*n;
                r=mix((54+158*sand+22*n)*relief,243,snow);
                g=mix((131+46*sand+35*n)*relief,252,snow);
                b=mix((54+49*sand)*relief,255,snow);
            }else{
                float coast=mask[idx+1]!=0||mask[idx-1]!=0||mask[idx-720]!=0||mask[idx+720]!=0?1:0;
                float spec=(float)Math.pow(clamp(-.34f*x-.48f*y+.808f*z),62);
                r=5+spec*129;
                g=49+45*n+spec*125+coast*72;
                b=127+66*n+spec*116+coast*50;
            }
            float haze=d*d*(.17f+.75f*d*d*d*d);
            int k=i+SIZE*j;
            pixels[k]=rgb(r*lit+52*haze,g*lit+155*haze+5,b*lit+195*haze+19);
            // Bend a bank of thin clouds around a low pressure centre, fading over the eyes.
            float dx=x+.46f,dy=y-.43f,turn=3.8f/(1+42*(dx*dx+dy*dy));
            float a=dx*cos(turn)-dy*sin(turn),h=dy*cos(turn)+dx*sin(turn);
            float field=terrain(4*a+1.1f*n,11*h+2*n+1.7f*x*x);
            float cover=clamp((field+.16f*rock-.56f)*4.4f)*clamp((d-.19f)*3.6f);
            float white=131+124*daylight;
            clouds[k]=Color.argb((int)(cover*226),(int)(white*.93f),(int)white,(int)(183+72*daylight));
        }
        globe.setPixels(pixels,0,SIZE,0,0,SIZE,SIZE);
        weather.setPixels(clouds,0,SIZE,0,0,SIZE,SIZE);
    }

    private void satellite(){
        Canvas c=new Canvas(moon);
        c.drawCircle(40,40,39,fill(light(14,13,73,0xfffff7e3,0xffb6b3b3,0xff555870,0xff26283e)));
        Random seed=new Random(29);
        for(int i=0;i<36;i++){
            float x=7+seed.nextFloat()*66,y=7+seed.nextFloat()*66,r=1+seed.nextFloat()*6;
            if(Math.hypot(x-40,y-40)+r>38)continue;
            c.drawCircle(x+.7f,y+1,r,solid(0x4afff4e3));
            c.drawCircle(x,y,r,fill(ramp(x-r,y-r,x+r,y+r,0x97090922,0x29515565)));
        }
    }

    private void drawMoon(Canvas c,float x,float y,float depth){
        c.save();
        c.translate(x,y);
        float scale=.222f+.038f*depth;
        c.scale(scale,scale);
        Paint stone=solid(Color.WHITE);
        stone.setAlpha((int)(230+25*depth));
        c.drawBitmap(moon,-40,-40,stone);
        c.restore();
    }

    @Override void body(Canvas c,double t,float level,float beat,boolean thinking){
        c.save();
        c.translate(-2,2);
        // Project a tilted circular orbit. Draw the far half first so the planet eclipses the moon.
        double phase=t*Math.PI/6-.5;
        float depth=sin(phase);
        float along=68*cos(phase),across=36*depth;
        float x=.8660254f*along+.5f*across, y=-.5f*along+.8660254f*across;
        if(depth<0)drawMoon(c,x,y,depth);
        c.drawCircle(0,0,64,fill(air));
        c.drawBitmap(globe,null,disc,solid(Color.WHITE));
        c.save();
        c.rotate(6*sin(.23*t)+beat*5*sin(beat*Math.PI));
        c.drawBitmap(weather,null,disc,ink);
        c.restore();
        c.drawCircle(0,0,R-.35f,stroke(.74f,0xcc93eaff));
        if(depth>=0)drawMoon(c,x,y,depth);
        c.restore();
    }
}
