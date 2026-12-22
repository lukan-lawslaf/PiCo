package dev.pico.assistant;

import android.graphics.*;
import java.util.Random;

/** A gathered linen sheet. The crown stays put while the lower folds catch the breeze. */
final class Ghost extends Companion {
    private static final int N=18,S=320;
    private final Bitmap linen=layer(S,S);
    private final float[] mesh=new float[2*(N+1)*(N+1)];

    Ghost(){
        super(-10,-21,6.8f,2.12f,0xff0c0812,0);
        Canvas c=new Canvas(linen);
        c.translate(-80,-80);
        // End each return at its fold, leaving the sleeve and torn openings clear.
        Path lining=curve(96,316,103,326,117,326,122,344,135,355,149,349,163,359,
                178,365,180,375,193,382,195,350,223,391,248,365,266,351,281,358,294,376,
                298,362,312,377,315,365,305,337,328,339,337,318,346,309,360,332,368,323,
                378,314,382,303,381,294,363,277,297,292,279,244,230,206,127,211,96,316);
        lining.addPath(curve(322,233,350,215,368,195,382,220,362,205,360,232,332,244,
                327,242,324,237,322,233));
        c.drawPath(lining,fill(ramp(190,275,205,385,0xff201c2d,0xff463c4c,0xff201c2c,0xff897e75)));
        c.drawPath(lining,stroke(1,0x789d9295));

        Path sheet=curve(96,316,115,261,132,249,140,187,148,129,193,93,245,105,
                301,115,299,210,361,189,375,184,387,201,382,220,373,196,357,214,334,231,
                329,235,330,240,336,247,351,264,377,272,383,293,387,307,375,318,368,323,
                373,302,352,304,347,320,345,326,342,323,337,319,320,306,301,306,294,322,
                286,340,315,340,315,365,308,352,298,366,294,376,
                276,336,258,351,248,364,231,382,218,353,205,358);
        sheet.cubicTo(205,350,202,350,199,350);
        sheet.cubicTo(199,343,204,337,207,332);
        sheet.cubicTo(191,343,186,363,193,382);
        sheet.cubicTo(180,364,171,378,163,359);
        sheet.cubicTo(160,329,127,318,122,344);
        sheet.cubicTo(127,311,99,296,96,316);
        sheet.close();
        sheet.setFillType(Path.FillType.EVEN_ODD);
        Path rip=curve(325,280,333,287,343,286,349,294,340,293,345,305,338,305,
                330,302,339,294,325,280);
        rip.close();
        sheet.addPath(rip);

        // Rows of highlights run down from the dome, then flare out into the scalloped hem.
        int[] pixels=new int[S*S];
        Bitmap cloth=layer(S,S);
        Canvas m=new Canvas(cloth);
        m.translate(-80,-80);
        m.drawPath(sheet,solid(Color.WHITE));
        cloth.getPixels(pixels,0,S,0,0,S,S);
        Random rand=new Random(593);
        for(int j=0;j<S;j++){
            float y=j+80,drop=clamp((y-146)/205),fan=drop*drop;
            for(int i=0;i<S;i++){
                int k=j*S+i;
                if(pixels[k]==0)continue;
                float x=i+80;
                float shade=.88f-.0029f*(x-158)-.00061f*(y-175);
                float folds=wave(x,164-43*fan,10+3*drop)
                        +wave(x,191-31*fan,10+6*drop)
                        +wave(x,218+drop+22*fan,12+7*drop)
                        +wave(x,253+26*drop+43*fan,12+7*drop)
                        +wave(x,277+40*drop+66*fan,10+9*drop);
                shade+=folds*clamp((y-148)/115)*.43f;
                if(x>288 && y<242){
                    float sleeve=204+18*sin((x-304)*.045);
                    shade=mix(shade,.85f-.016f*(y-sleeve+14),clamp((x-288)/47)*clamp((242-y)/24));
                }
                shade+=clamp((180-y)/76)*.29f+(rand.nextFloat()-.5f)*.092f;
                float warm=clamp((210-x)/94);
                shade=clamp(shade);
                int r=(int)(46+198*shade+10*warm),g=(int)(44+195*shade),b=(int)(66+176*shade-12*warm);
                pixels[k]=Color.argb(Color.alpha(pixels[k]),r,g,b);
            }
        }
        // Composite partial edge coverage over the lining, including the inside of the tear.
        cloth.setPixels(pixels,0,S,0,0,S,S);
        c.drawBitmap(cloth,80,80,solid(Color.WHITE));
        cloth.recycle();
        ink.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(sheet,stroke(1.2f,0x87fff4e4));
        // Loose fibres underneath the torn hem.
        PathMeasure hem=new PathMeasure(sheet,false);
        float[] pos=new float[2];
        for(int n=0;n<320;n++){
            hem.getPosTan(rand.nextFloat()*hem.getLength(),pos,null);
            if(pos[1]<284)continue;
            c.drawLine(pos[0],pos[1],pos[0]+rand.nextFloat()*3-1.5f,pos[1]+rand.nextFloat()*3,
                    stroke(.55f,0x70e6d6be));
        }
    }

    private static float mix(float a,float b,float f){return a+(b-a)*f;}
    private static float wave(float x,float centre,float width){
        float f=(x-centre)/width;
        return 1/(1+2*f*f)-.84f/(1+1.8f*(f-.99f)*(f-.99f));
    }

    @Override void body(Canvas c,double t,float level,float beat,boolean thinking){
        c.save();
        c.scale(.36f,.36f);
        int k=0;
        for(int j=0;j<=N;j++){
            float y=j*S/(float)N-160,wind=clamp((y+35)/180)*(1+level+beat+(thinking?.22f:0));
            for(int i=0;i<=N;i++){
                float x=i*S/(float)N-160;
                mesh[k++]=x+wind*13*sin(2.6*t-y*.016+x*.008);
                mesh[k++]=y+wind*8*sin(3.2*t-x*.045)+clamp((x-55)/88)*6*sin(t*3);
            }
        }
        c.drawBitmapMesh(linen,N,N,mesh,0,null,0,ink);
        c.restore();
    }
}
