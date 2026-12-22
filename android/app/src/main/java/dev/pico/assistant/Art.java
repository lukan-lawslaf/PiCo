package dev.pico.assistant;

import android.content.Context;
import android.graphics.*;

import android.view.View;

/** Native controls and pixel wordmark. */
final class Art {
    static final int INK = 0xfffffaf2, GOLD = 0xffffdb68;
    static final class Icon extends View {
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private String name;
        private final float size;
        Icon(Context context, String name, int color, float dp) {
            super(context);
            size = getResources().getDisplayMetrics().density * dp;
            pen.setColor(color);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setStrokeJoin(Paint.Join.ROUND);
            setIcon(name);
        }

        void setIcon(String value) {
            name = value;
            invalidate();
        }
        void line(Canvas c, float... xy) {
            path.rewind();
            path.moveTo(xy[0],xy[1]);
            for (int i=2; i<xy.length; i+=2) path.lineTo(xy[i],xy[i+1]);
            c.drawPath(path,pen);
        }
        @Override protected void onDraw(Canvas c) {
            float unit = size/24f;
            c.translate((getWidth()-size)/2,(getHeight()-size)/2);
            c.scale(unit,unit);
            pen.setStrokeWidth(1.8f);
            switch (name) {
                case "insert":
                    line(c,5,19,19,5);line(c,6,5,19,5,19,18);break;
                case "search":
                    c.drawCircle(10,10,7,pen);line(c,15,15,21,21);break;
                case "screen":
                    c.drawRoundRect(2,4,22,18,3,3,pen);line(c,12,18,12,21);line(c,8,21,16,21);break;
                case "chevron":line(c,9,5,16,12,9,19);break;
                case "check":line(c,4,12,10,18,21,6);break;
                case "spark":
                    path.rewind();path.moveTo(12,2);path.quadTo(13,11,22,12);path.quadTo(13,13,12,22);
                    path.quadTo(11,13,2,12);path.quadTo(11,11,12,2);c.drawPath(path,pen);break;
                case "globe":
                    c.drawCircle(12,12,10,pen);c.drawOval(8,2,16,22,pen);line(c,2,12,22,12);break;
                case "layers":
                    line(c,2,8,12,3,22,8,12,13,2,8);line(c,2,12,12,17,22,12);line(c,2,16,12,21,22,16);break;
                case "play":
                    c.drawCircle(12,12,9.5f,pen);
                    line(c,10,8,16,12,10,16,10,8);break;
                case "live":
                    c.drawRoundRect(2,5,15,19,3,3,pen);
                    line(c,15,10,22,6,22,18,15,14);break;
                case "menu":
                    line(c,3,6,21,6);line(c,3,12,16,12);line(c,3,18,19,18);break;
                case "compose":
                    line(c,12,4,5,4,3,6,3,19,5,21,18,21,20,19,20,12);
                    line(c,9,15,10,11,19,2,22,5,13,14,9,15);break;
                case "waveform":
                    pen.setStrokeWidth(2.5f);
                    for(int i=0;i<5;i++){
                        int h=i==1?9:i==2?5:i==3?7:2;
                        line(c,3+i*4.5f,12-h,3+i*4.5f,12+h);
                    } break;
                case "studio":
                    c.drawRoundRect(3,6,18,21,3,3,pen);
                    line(c,4,18,8,14,11,17,15,12,18,15);
                    line(c,18,1,18,7);line(c,15,4,21,4);break;
                case "tools":
                    for(int y=5;y<=19;y+=7){
                        int x=y==12?15:8;
                        line(c,2,y,x-2,y);line(c,x+2,y,22,y);c.drawCircle(x,y,2,pen);
                    }break;
                case "shelf":
                    c.drawRoundRect(2,3,22,18,5,5,pen);
                    line(c,7,8,17,8);line(c,7,12,13,12);line(c,6,18,5,22,11,18);break;
                case "keyboard":
                    c.drawRoundRect(1,5,23,19,3,3,pen);
                    for(int i=0;i<5;i++){
                        c.drawPoint(5+3.5f*i,9,pen);
                        c.drawPoint(5+3.5f*i,12.2f,pen);
                    }
                    line(c,8,15.5f,16,15.5f); break;
                case "history":
                    c.drawArc(3,3,21,21,-145,310,false,pen);
                    line(c,2,3,2,9,8,9); line(c,12,7,12,12,15,14); break;
                case "close":
                    line(c,6,6,18,18); line(c,18,6,6,18); break;
                case "timer":
                    c.drawCircle(12,14,8,pen); line(c,10,2,14,2); line(c,18,8,20,6);
                    line(c,12,14,15,11); break;
                case "alarm":
                    c.drawCircle(12,13,8,pen); line(c,12,9,12,13,15,15);
                    line(c,3,6,6,3); line(c,18,3,21,6);
                    line(c,7,19.5f,5,22); line(c,17,19.5f,19,22); break;
                case "settings":
                    c.drawCircle(12,12,3,pen);
                    c.drawCircle(12,12,7.5f,pen);
                    c.save();
                    pen.setStrokeWidth(3.2f);
                    for (int i=0;i<8;i++) {
                        line(c,12,4,12,2);
                        c.rotate(45,12,12);
                    }
                    c.restore(); break;
                case "gallery":
                    c.drawRoundRect(2,3,22,21,4,4,pen);
                    c.drawCircle(8,9,1.6f,pen);
                    line(c,3,18,9,13,12,16,17,10,22,15); break;
                case "camera":
                    line(c,3,7,8,7,10,4,14,4,16,7,21,7,21,20,3,20,3,7);
                    c.drawCircle(12,13,3.5f,pen); break;
                case "clock":
                    c.drawCircle(12,12,9,pen); line(c,12,6,12,12,16,14); break;
                case "mic":
                    c.drawRoundRect(8.5f,2,15.5f,14,4,4,pen);
                    c.drawArc(5,4,19,18,0,180,false,pen); line(c,12,18,12,22); break;
                case "stop":
                    pen.setStyle(Paint.Style.FILL);
                    c.drawRoundRect(5,5,19,19,3,3,pen); pen.setStyle(Paint.Style.STROKE); break;
                case "send":
                    pen.setStrokeWidth(2.3f); line(c,5,11,12,4,19,11); line(c,12,4,12,20); break;
                case "new":
                    line(c,4,12,20,12); line(c,12,4,12,20); break;
                case "muted": case "sound":
                    line(c,3,9,7,9,12,5,12,19,7,15,3,15,3,9);
                    if (name.equals("sound")) {
                        c.drawArc(7,6,17,18,-38,76,false,pen);
                        c.drawArc(3,2,21,22,-40,80,false,pen);
                    } else {
                        line(c,16,10,21,15); line(c,21,10,16,15);
                    }
            }
        }
    }

    static final class Wordmark extends View {
        private final Paint ink = new Paint();
        private final String[] glyph={
                "        **                ",
                "        **                ",
                "******      *****   ***** ",
                "**   ** ** **   ** **   **",
                "**   ** ** **      **   **",
                "**   ** ** **   ** **   **",
                "******  **  *****   ***** ",
                "**                        ",
                "**                        "};
        Wordmark(Context c){super(c);setContentDescription("Pico");}
        @Override protected void onDraw(Canvas c){
            float u=getWidth()/26f;
            c.translate(0,(getHeight()-9*u)*.5f);
            for(int y=0;y<glyph.length;y++){
                ink.setColor(y<2?GOLD:INK);
                for(int x=0;x<glyph[y].length();x++)
                    if(glyph[y].charAt(x)=='*')c.drawRect(x*u,y*u,(x+1)*u,(y+1)*u,ink);
            }
        }
    }
}
