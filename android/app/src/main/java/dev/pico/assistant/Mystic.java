package dev.pico.assistant;

import android.graphics.*;
import java.util.Random;

/** Woven hood and scarf with a moving tail, gilded trim and a suspended compass star. */
final class Mystic extends Companion {
    private final Bitmap cloak=layer(348,320),tail=layer(208,152);
    private final Shader gold=ramp(116,125,310,273,0xffad6830,0xffffe8b9,0xffcb9258,0xffffe3a7,0xff79532b);
    private final Shader halo=ramp(-32,-65,24,0,0xffffcc65,0xfffff1bc,0xffab621c,0xfff8aa37);
    private final Shader pulse=light(213,330,36,0xdffff2aa,0x77ffb432,0x00ffb432);

    Mystic(){
        super(-8,10,8.5f,2.37f,0xffa1ffc1,0x6038ec84);
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setStrokeCap(Paint.Cap.ROUND);
        Canvas tip=new Canvas(tail);
        tip.translate(-216,-87);
        Path flap=curve(228,104,271,63,291,140,335,147,355,151,353,196,390,174,
                402,168,417,178,421,193,380,171,399,274,310,214,265,192,258,136,228,104);
        tip.drawPath(flap,fill(ramp(338,144,313,217,0xffb1ac63,0xff50552b,0xff202711,0xff121609,0xff505224)));
        tip.drawPath(flap,stroke(1.3f,0xc6d1b368));
        tip.drawPath(curve(254,105,314,150,312,237,390,180,331,213,331,134,254,105),
                fill(ramp(298,124,313,197,0x083b451e,0x98101705,0x55242b0b)));
        tip.drawPath(curve(264,103,314,186,322,231,396,180),stroke(2,0x546e7138));
        seam(tip,curve(416,188,382,167,392,263,310,208));

        Canvas c=new Canvas(cloak);
        c.translate(-70,-83);
        Path hood=curve(83,272,121,199,169,146,232,97,263,73,255,138,299,181,
                322,205,335,241,345,278,357,335,79,335,83,272);
        c.drawPath(hood,fill(ramp(151,134,306,236,0xffebe6b1,0xff828852,0xff485737,0xff24301b,0xff575d30)));
        c.drawPath(hood,stroke(1.3f,0xffcfb977));
        c.save();
        c.clipPath(hood);
        c.drawPath(curve(247,94,224,122,252,145,316,222,309,160,266,116,247,94),
                fill(ramp(274,128,241,157,0x061a200c,0x62353818,0x040d170d)));
        c.drawPath(curve(239,93,194,111,157,207,106,214,173,207,200,129,239,93),
                fill(ramp(177,137,191,165,0x00fff6be,0x5deee6b1,0x00e5de91)));
        Path crown=curve(247,94,226,108,227,136,214,161);
        c.drawPath(crown,stroke(2.1f,0x8b1f2b10));
        c.translate(-2,0);
        seam(c,crown);
        c.restore();
        Path inner=curve(83,272,89,248,165,191,213,191,263,191,337,254,345,278,
                353,328,259,331,197,332,134,332,75,308,83,272);
        c.drawPath(inner,fill(light(216,250,144,0xff010604,0xff060904,0xff0a0f02,0xff68612d)));
        c.drawPath(inner,stroke(1.6f,0xffae884a));
        c.drawCircle(213,246,75,fill(light(186,225,97,0xff212621,0xff111512,0xff030504)));
        Path trim=curve(84,285,83,281,82,276,83,272,89,248,165,191,213,191,
                263,191,337,254,345,278,346,281,346,286,344,290);
        Path braid=curve(83,272,113,212,169,166,213,167,263,167,319,221,345,278);
        gild(c,braid,2.5f);
        braid.cubicTo(337,254,263,191,213,191);
        braid.cubicTo(165,191,89,248,83,272);
        c.drawPath(braid,fill(ramp(126,193,322,249,0xff867746,0xff374020,0xff484726)));
        embroider(c,curve(111,233,155,195,184,178,213,178,252,178,288,212,319,239));
        Path cape=curve(141,214,131,268,82,340,148,346,131,378,182,385,202,381,
                236,399,272,388,302,369,337,352,384,312,405,361,416,295,369,307,339,324,
                309,337,270,302,276,286,258,304,237,319,210,322,153,306,129,287,146,214);
        c.drawPath(cape,fill(ramp(211,289,214,391,0xff111505,0xff545830,0xff191c0b,0xff5e5b2c,0xff171a09)));
        c.drawPath(cape,stroke(1.5f,0xff868048));
        fold(c,curve(144,214,134,266,91,326,138,343,106,322,139,267,144,214),118,285,135,294);
        fold(c,curve(136,252,131,295,177,305,211,325,165,318,127,302,136,252),165,295,156,317);
        fold(c,curve(142,299,153,314,183,316,207,329,168,340,137,330,142,299),171,313,164,344);
        fold(c,curve(211,325,243,307,290,284,285,219,309,286,271,317,211,325),262,285,275,310);
        fold(c,curve(215,327,268,309,294,287,297,275,297,313,260,335,215,327),259,303,270,332);
        fold(c,curve(211,329,179,332,139,366,169,387,179,363,202,357,211,329),166,338,197,365);
        Path end=curve(213,334,262,349,301,414,342,362,287,458,251,348,213,334);
        fold(c,end,262,350,246,379);
        c.save();
        c.clipPath(end);
        seam(c,curve(237,347,272,374,300,417,344,361));
        c.restore();
        Path scarf=curve(212,330,282,320,294,361,335,327,366,299,402,318,403,356,
                393,327,366,322,341,349,290,406,274,336,212,330);
        c.drawPath(scarf,fill(ramp(287,315,292,369,0xff2d3617,0xff696937,0xff94904a,0xff524e21)));
        c.drawPath(scarf,stroke(1.6f,0xffac8d47));
        c.drawPath(curve(221,330,274,323,310,357,341,325,364,305,395,309,403,352),
                stroke(1.9f,0x85ffe39a));
        seam(c,curve(167,382,168,362,183,350,209,331));
        seam(c,curve(213,330,266,331,296,394,341,344,370,311,390,330,398,337));
        // Tuck the scarf ends under the brim, with the same trim over both joins.
        gild(c,trim,5);
        diamond(c,213,171,24);
        weave(cloak,true);
        weave(tail,false);
        c.drawCircle(213,332,21,solid(0xff160f04));
        c.drawCircle(213,330,19.5f,fill(gold));
        c.drawCircle(213,330,16.5f,fill(light(205,320,28,0xffffd87a,0xffa15a19,0xff441e0b)));
        c.drawCircle(213,330,16.5f,stroke(1.3f,0xff4f2908));
        c.drawArc(195,312,231,348,180,95,false,stroke(1.4f,0xffffefbf));
        diamond(c,213,330,14);
    }

    private void fold(Canvas c,Path path,int x,int y,int u,int v){
        c.drawPath(path,fill(ramp(x,y,u,v,0xffc0b761,0xff62692c,0xff303819,0xff161a0a)));
    }
    private void gild(Canvas c,Path path,float w){
        c.drawPath(path,stroke(w+2,0xff503517));
        stroke(w,Color.WHITE).setShader(gold);
        c.drawPath(path,ink);
        c.drawPath(path,stroke(1,0xffffedc4));
    }
    private void seam(Canvas c,Path path){
        stroke(1.3f,0xe7f3c374).setPathEffect(new DashPathEffect(new float[]{4,3},0));
        c.drawPath(path,ink);
        ink.setPathEffect(null);
    }
    private void embroider(Canvas c,Path path){
        c.drawPath(path,stroke(1.1f,0xffe4c484));
        PathMeasure measure=new PathMeasure(path,false);
        float[] xy=new float[2],tan=new float[2];
        for(int i=0;i<26;i++){
            measure.getPosTan(measure.getLength()*(i+.5f)/26,xy,tan);
            c.save();
            c.translate(xy[0],xy[1]);
            c.rotate((float)Math.toDegrees(Math.atan2(tan[1],tan[0]))+(i%2==0?35:-35));
            c.drawOval(-1,-1.6f,7,1.6f,solid(0xffffdfa2));
            c.restore();
        }
    }
    private void diamond(Canvas c,float x,float y,float r){
        c.save();
        c.translate(x,y);
        Path edge=new Path();
        for(int i=0;i<4;i++){
            edge.moveTo(0,-r);
            edge.lineTo(.31f*r,-.31f*r);
            edge.lineTo(r,0);
            c.drawPath(edge,stroke(2.4f,0xff653b11));
            c.drawPath(edge,stroke(1.1f,0xffffe3ae));
            edge.rewind();
            c.rotate(90);
        }
        for(int i=0;i<4;i++){
            Path facet=new Path();
            facet.moveTo(0,0);facet.lineTo(-r*.28f,-r*.28f);facet.lineTo(0,-r);facet.close();
            c.drawPath(facet,solid(i%2==0?0xffffe3a0:0xffb5742e));
            c.scale(-1,1);
            c.drawPath(facet,solid(i%2==1?0xffffecaf:0xff815129));
            c.scale(-1,1);
            c.rotate(90);
        }
        c.restore();
    }
    // Vary the direction of the diagonal twill as it wraps over the folds.
    private static void weave(Bitmap image,boolean hood){
        Random random=new Random(502);
        int w=image.getWidth(),h=image.getHeight();
        int[] pixels=new int[w*h];
        image.getPixels(pixels,0,w,0,0,w,h);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int k=y*w+x,value=pixels[k];
            int red=Color.red(value),green=Color.green(value),blue=Color.blue(value);
            if(Color.alpha(value)<200 || green<30 || red>green+12 || blue>green-10)continue;
            float bend=5*sin(x*.036+y*.018)+6*sin(.069*y);
            float u=x+bend,v=y+2*sin(.06*x);
            float twill=sin(1.41*u+(hood && y<135?1.06:-1.06)*v);
            float grain=(random.nextFloat()-.5f)*.27f+.105f*twill+.045f*sin(2.3*v-u)
                    +.04f*sin(.51*u+.12*v);
            float scale=1+grain;
            pixels[k]=Color.argb(Color.alpha(value),Math.min(255,(int)(red*scale)),
                    Math.min(255,(int)(green*scale)),Math.min(255,(int)(blue*scale)));
        }
        image.setPixels(pixels,0,w,0,0,w,h);
    }

    @Override void body(Canvas c,double t,float level,float beat,boolean thinking){
        c.save();
        c.translate(0,-5);
        stroke(.73f,Color.WHITE).setShader(halo);
        for(int i=0;i<4;i++)
            c.drawArc(-36,-47,36,22,168+i*49,42,false,ink);
        shine(c,0,-47,7+level*2+beat*2);
        c.restore();
        c.save();
        c.scale(.315f,.315f);
        c.translate(-239,-219);
        c.save();
        c.rotate(3*sin(1.7*t)-5*beat,242,110);
        c.drawBitmap(tail,216,87,solid(Color.WHITE));
        c.restore();
        c.drawBitmap(cloak,70,83,ink);
        fill(pulse).setAlpha((int)(45+28*sin(2*t)+90*beat+60*level+(thinking?32:0)));
        c.drawCircle(213,330,36,ink);
        c.restore();
    }
}
