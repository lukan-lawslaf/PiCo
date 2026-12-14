package dev.pico.assistant;

import android.graphics.*;
import java.util.Random;

/** A low-resolution, seeded panorama. The static layers are rasterized just once. */
final class Valley {
    static final int W = 256, H = 400, NIGHT = 0xff0a0b1c;
    private static final int SHORE = 299;
    private final Bitmap image = Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
    private final Canvas c = new Canvas(image);
    private final Paint p = new Paint();
    private final Random rng = new Random(501);

    Bitmap paint() {
        gradient(0,H,new int[]{0xff0c0d26,0xff191c48,0xff373a86,0xff7772ce,0xfff09aca,
                0xffffbb94,0xfff68ea3,0xff5856a2,NIGHT},
                new float[]{0,.27f,.47f,.57f,.655f,.717f,.755f,.82f,1});
        for(int i=0;i<235;i++) {
            int x=rng.nextInt(W), y=rng.nextInt(244);
            if (y<48 || (x>34 && x<222 && y<152)) {
                if(rng.nextFloat()<.75) continue;
            }
            int alpha=36+rng.nextInt(138);
            rect(x,y,1,1,(alpha<<24)|0xe8e8ff);
        }
        streak(37,151,33);
        streak(201,79,19);
        streak(218,174,40);
        glow(128,279,115,0x8effb174);
        // Luminous rims, dark violet bellies and wisps below the cloud banks.
        cloud(-7,204,82,27,0xff5152a1,0xff7771c5,0xffaa85de);
        cloud(260,194,69,20,0xff444899,0xff645dba,0xffa277d3);
        cloud(25,231,102,18,0xff8973cc,0xffa77cd9,0xfffc9fc9);
        cloud(238,224,90,24,0xff7566bc,0xff926ecd,0xffffa4d2);
        cloud(12,258,150,12,0xffee8db7,0xfff69bb9,0xffffccad);
        cloud(243,249,106,13,0xffce83c2,0xffef90bd,0xffffc1ab);
        ridge(new int[]{251,223,257,237,259,269,254,274,278,266,244,259,233,246,221,231,225},
                0xffae73ac,0xffe58cb0,0xffffc1ac);
        ridge(new int[]{235,242,233,255,262,268,276,288,286,282,279,269,254,238,253,230,232},
                0xff665ba3,0xff9369b4,0xffeb98ba);
        ridge(new int[]{251,247,266,267,280,279,285,290,295,291,288,272,262,257,267,251,245},
                0xff414386,0xff655da2,0xffa57cc0);
        coast(0xff242e6c,6,287,35);
        coast(0xff161e4e,10,294,21);
        // Broken reflections of the sky and mountain silhouettes.
        int[] colors=new int[W*SHORE];
        image.getPixels(colors,0,W,0,0,W,SHORE);
        for(int y=SHORE;y<H;y++) {
            int d=y-SHORE;
            for(int x=0;x<W;) {
                int width=1+rng.nextInt(3+d/6);
                int sx=Math.min(W-1,Math.max(0,x+rng.nextInt(9)-4));
                int sy=SHORE-1-(int)(d*1.4)-rng.nextInt(7);
                int color=colors[sy*W+sx];
                rect(x,y,width,1,color);
                if(rng.nextInt(5)==1) rect(x,y,width,1,0x588078ce);
                x+=width;
            }
        }
        gradient(SHORE,H,new int[]{0x40373189,0x90202264,0xee0c102b,NIGHT},new float[]{0,.42f,.8f,1});
        glow(128,300,39,0xaffe8e94);
        for(int i=0;i<180;i++) {
            int d=rng.nextInt(60), x=128+(int)(rng.nextGaussian()*(9+d*.26));
            int a=160-d*2;
            rect(x,SHORE+d,1+rng.nextInt(7),1,(a<<24)|0xffce9c);
        }
        for(int side=0;side<2;side++) {
            c.save();
            if(side==1) { c.translate(W,0); c.scale(-1,1); }
            for(int i=0;i<2;i++) {
                int col=i==0 ? 0xff11193f : 0xff0c0e2a;
                int end=i==0 ? 92 : 64;
                for(int x=0;x<end;x++){
                    int y=289+i*10+(int)(26f*x/end)+rng.nextInt(3);
                    rect(x,y,1,3+(int)((end-x)*.18),col);
                    if(x%3==0) pine(x,y,(int)((end-x)*.28)+rng.nextInt(7)+3,col);
                    if(rng.nextInt(3)==1) rect(x,y+6+rng.nextInt(12),6,1,col);
                }
            }
            for(int x=0;x<88;x++) {
                int y=314+(int)(x*.68)+rng.nextInt(5);
                rect(x,y,1,H-y,NIGHT);
                if(x%6==0) pine(x,y+3,(int)((88-x)*(.46+rng.nextFloat()*.54)),NIGHT);
            }
            pine(side==0?8:14,338,side==0?119:99,NIGHT);
            pine(30,354,side==0?82:92,NIGHT);
            pine(51,361,66,NIGHT);
            for(int i=0;i<70;i++){
                int x=rng.nextInt(77),y=310+rng.nextInt(62);
                if(y>300+x*.72)rect(x,y,1+rng.nextInt(3),1,0x80424087);
            }
            c.restore();
        }
        gradient(345,H,new int[]{0x000a0b1c,NIGHT,NIGHT},new float[]{0,.9f,1});
        return image;
    }
    private void gradient(int top,int bottom,int[] colors,float[] stops) {
        p.setShader(new LinearGradient(0,top,0,bottom,colors,stops,Shader.TileMode.CLAMP));
        p.setAlpha(255);
        c.drawRect(0,top,W,bottom,p);
        p.setShader(null);
    }
    private void glow(float x,float y,float r,int color) {
        p.setShader(new RadialGradient(x,y,r,color,color&0xffffff,Shader.TileMode.CLAMP));
        p.setAlpha(255);
        c.drawCircle(x,y,r,p);
        p.setShader(null);
    }
    private void rect(int x,int y,int w,int h,int color) {
        p.setColor(color);
        c.drawRect(x,y,x+w,y+h,p);
    }
    private void streak(int x,int y,int n) {
        for(int i=0;i<n;i++)rect(x+i,y-(int)(i*.61),2,1,((160-158*i/n)<<24)|0xadcaff);
        rect(x,y,2,1,0xffedecff);
        glow(x,y,6,0x77e1daff);
    }
    private void cloud(int cx,int y,int w,int h,int top,int mid,int rim) {
        for(int i=0;i<24;i++) {
            int x=cx+rng.nextInt(w)-w/2;
            int size=Math.max(1,(int)((1-Math.abs(x-cx)*1.75/w)*h*(.35+rng.nextFloat()*.68)));
            int wide=(int)(size*1.25)+rng.nextInt(10);
            for(int j=0;j<size;j++){
                int dx=(int)(wide*Math.sqrt(1-j*j/(float)(size*size)));
                rect(x-dx,y-j,2*dx,1,j>size*.28?top:mid);
                if(j<2)rect(x+dx/2,y-j,dx/2,1,rim);
            }
        }
        for(int i=0;i<21;i++)
            rect(cx-w/2+rng.nextInt(w),y+rng.nextInt(6)-1,rng.nextInt(13)+3,1,i%3==0?rim:mid);
    }
    private void ridge(int[] peaks,int shade,int light,int ice) {
        int prev=0;
        for(int x=0;x<W;x++){
            int i=x/16;
            float slope=(peaks[i+1]-peaks[i])/16f;
            int y=peaks[i]+Math.round(slope*(x%16)+1.7f*(float)Math.sin(x*.69)+rng.nextFloat()*2);
            rect(x,y,1,SHORE-y,shade);
            if((x<W/2?1:-1)*slope>0) {
                int bright=3+(int)(4+3*Math.sin(.44*x))+rng.nextInt(5);
                rect(x,y,1,bright,light);
                if(y<260)rect(x,y,1,rng.nextInt(4)+1,ice);
            }
            if(y<prev)rect(x,y,1,1,light);
            prev=y;
        }
    }
    private void coast(int color,int max,int base,int lift) {
        for(int x=0;x<W;x++){
            int y=base-(int)(Math.pow(Math.abs(x-128)/128.,1.6)*lift+Math.sin(.11*x)*2);
            rect(x,y,1,SHORE-y,color);
            if(x%2==0)pine(x,y,2+rng.nextInt(max),color);
        }
    }
    private void pine(int x,int y,int height,int color) {
        rect(x,y-height,1,height+2,color);
        for(int i=2;i<height;i++){
            int width=(int)(i*.16*(.48+(i%Math.max(3,height/7))/(height/7.+1)) + rng.nextDouble());
            rect(x-width,y-height+i,width*2+1,1,color);
            if(width>2)rect(x-width-1,y-height+i+1+rng.nextInt(3),width*2+3,1,color);
        }
    }
}
