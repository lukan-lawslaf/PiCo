package dev.pico.assistant;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.*;

/** Small, non-HTML renderer. Markdown cannot create executable links or launch intents. */
final class ReplyText {
    private static final int FLAGS=Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
    static CharSequence format(String value) {
        if(value.length()>60000)return value;
        SpannableStringBuilder out=new SpannableStringBuilder();
        boolean code=false;
        int marks=0;
        for(String line:value.split("\n",-1)) {
            if(line.trim().startsWith("```")){code=!code;continue;}
            if(out.length()>0)out.append('\n');
            int start=out.length();
            if(code){
                out.append(line);
                if(!line.isEmpty() && marks++<800)out.setSpan(new TypefaceSpan("monospace"),start,out.length(),FLAGS);
                continue;
            }
            boolean heading=line.startsWith("# ") || line.startsWith("## ") || line.startsWith("### ");
            if(heading)line=line.substring(line.indexOf(' ')+1);
            if(line.startsWith("- ") || line.startsWith("* "))line="•  "+line.substring(2);
            int offset=0;
            while(offset<line.length() && marks<800) {
                int left=line.indexOf("**",offset);
                if(left<0)break;
                int right=line.indexOf("**",left+2);
                if(right<0)break;
                out.append(line,offset,left);
                int pos=out.length();
                out.append(line,left+2,right);
                if(out.length()>pos)out.setSpan(new StyleSpan(Typeface.BOLD),pos,out.length(),FLAGS);
                marks++;offset=right+2;
            }
            out.append(line,offset,line.length());
            if(heading && out.length()>start && marks++<800) {
                out.setSpan(new StyleSpan(Typeface.BOLD),start,out.length(),FLAGS);
                out.setSpan(new RelativeSizeSpan(1.12f),start,out.length(),FLAGS);
            }
        }
        return out;
    }
}
