package dev.pico.assistant;

import android.graphics.*;

/** The disc bends over the dark centre on the far side, and sweeps below the eyes in front. */
final class BlackHole extends Companion {
    private final Bitmap gravity=layer(480,454),disc=layer(480,454);
    private final PathMeasure[] currents=new PathMeasure[11];
    private final Path ribbon=new Path();
    private final Shader comet=ramp(0,0,1,0,0x00ff6931,0x54ff8425,0xc3ffbd4e,0xfffff6b9,0x00ffca64);
    private final Matrix axis=new Matrix();
    private final float[] unit={0,0,1,0},ends=new float[4],position=new float[2];
    private final Path thread=curve(211,128,282,104,339,97,375,103,430,112,445,158,376,198);
    private final Shader threadLight=light(375,103,147,0xffffdf91,0xffffbf5b,0x33ff9c35,0x00ff9c35);

    BlackHole(){
        super(6,-2.4f,11.7f,3,0xffffe9bf,0x7dff9367);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setDither(false);
        Canvas c=new Canvas(gravity);
        c.save();
        c.translate(240,226);
        c.scale(.923f,1);
        // Keep the shadow, rim and falloff on the same ellipse.
        c.drawCircle(0,0,176,fill(new RadialGradient(0,0,176,
                new int[]{0xff07060a,0xff0d090f,0xff180d1b,0xff2f142f,0xff492252,0xf9943d9e,0x56842f91,0x00802f9f},
                new float[]{0,.51f,.68f,.757f,.815f,.835f,.857f,1},Shader.TileMode.CLAMP)));
        Shader reflections=new SweepGradient(0,0,
                new int[]{0x00dd762e,0x00dd762e,0x55dd762e,0xeafa7547,0x93ff7f79,0x00c6679f,0x00c6679f},
                new float[]{0,.25f,.4f,.54f,.68f,.9f,1});
        for(int i=0;i<13;i++){
            stroke(1+i*.19f,Color.WHITE).setShader(reflections);
            ink.setAlpha(i==0?105:40-i*3);
            c.drawCircle(0,0,121+2*i,ink);
        }
        c.restore();
        c.drawCircle(224,295,97,fill(light(224,295,97,0x72bb4a16,0x36a33f20,0x00271224)));

        c=new Canvas(disc);
        // Each offset traces a complete streamline from behind the right limb around to the front.
        Shader fire=ramp(77,200,442,206,0xffff7331,0xffff5622,0xfff8561f,0xffdd455d,0xff932a89);
        Shader core=ramp(80,230,409,206,0xffffcb64,0xffff9438,0xffffda75,0xffff923e,0x32e35b74);
        for(int i=-20;i<=20;i++){
            float k=i/20f;
            stroke(13,Color.WHITE).setShader(fire);
            ink.setAlpha((int)(28*(1-k*k)));
            c.drawPath(stream(k),ink);
        }
        for(int i=-8;i<=8;i++){
            float k=i*.11f;
            stroke(2,Color.WHITE).setShader(core);
            ink.setAlpha((int)(80*(1-Math.abs(k))));
            c.drawPath(stream(k*Math.abs(k)),ink);
        }
        for(float width:new float[]{23,11,5,2}){
            stroke(width,Color.WHITE).setShader(core);
            ink.setAlpha((int)(255/Math.sqrt(width)));
            c.drawPath(stream(0),ink);
        }
        // The far limb disappears gradually behind the lens.
        fill(light(382,139,113,0x00ffffff,0x00ffffff,0xbaffffff,0xffffffff));
        ink.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        c.drawRect(0,0,480,454,ink);
        fill(light(364,208,29,0x00ffffff,0x14ffffff,0xbaffffff,0xffffffff));
        c.drawCircle(364,208,29,ink);
        ink.setXfermode(null);
        for(int i=0;i<currents.length;i++){
            float offset=(i-5)*.173f;
            currents[i]=new PathMeasure(stream(offset),false);
        }
    }

    private static Path stream(float k){
        return curve(376,160-20*k,
                301,69-25*k,179,110-36*k,106-17*k,223-8*k,
                79-20*k,266,12-58*k,292+18*k,136-27*k,297+19*k,
                232,302+15*k,348+27*k,265+7*k,392+24*k,244+4*k,
                433+29*k,224,423+33*k,205-12*k,365,208-10*k);
    }

    // Map the light falloff along each moving segment without allocating a shader per frame.
    private void flow(Canvas c,PathMeasure stream,float phase,float length,float width,float brightness){
        float end=phase*stream.getLength();
        float fade=clamp((phase-.07f)*7)*clamp((1-phase)*10)*brightness;
        float start=Math.max(0,end-length);
        if(end-start<1)return;
        stream.getPosTan(start,position,null);
        ends[0]=position[0];ends[1]=position[1];
        stream.getPosTan(end,position,null);
        ends[2]=position[0];ends[3]=position[1];
        axis.setPolyToPoly(unit,0,ends,0,2);
        comet.setLocalMatrix(axis);
        ribbon.rewind();
        stream.getSegment(start,end,ribbon,true);
        for(int j=0;j<3;j++){
            stroke(width,Color.WHITE).setShader(comet);
            ink.setAlpha((int)(clamp(fade*(j==0?.26f:1))*255));
            c.drawPath(ribbon,ink);
            width*=.43f;
        }
    }

    @Override void body(Canvas c,double t,float level,float beat,boolean thinking){
        c.save();
        c.scale(.347f,.347f);
        c.translate(-240,-227);
        c.drawBitmap(gravity,0,0,ink);
        c.save();
        c.rotate(2.8f*sin(t*.86)+beat*5*sin(beat*Math.PI),240,226);
        float expansion=1+.036f*sin(t*1.9)+.042f*level;
        c.scale(1,expansion,240,220);
        c.drawBitmap(disc,0,0,ink);
        for(int i=0;i<currents.length;i++){
            int offset=Math.abs(i-5);
            double lap=t/(2.7+.31*offset)+i*.381;
            float phase=(float)(lap-Math.floor(lap));
            flow(c,currents[i],phase,136-offset*12,14-offset*2,
                    (1-.15f*offset)*(1+.4f*level+.35f*beat+(thinking?.25f:0)));
        }
        c.restore();
        stroke(1.2f,Color.WHITE).setShader(threadLight);
        c.drawPath(thread,ink);
        shine(c,375,103,24+2*sin(t*2));
        c.restore();
    }
}
