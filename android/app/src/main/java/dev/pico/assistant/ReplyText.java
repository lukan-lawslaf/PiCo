package dev.pico.assistant;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.*;
import android.text.method.LinkMovementMethod;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import java.util.*;
import java.util.regex.*;

/** Non-HTML renderer. Only an explicit tap on a validated public web link opens a browser. */
final class ReplyText {
    private static final int FLAGS=Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
    private static final Pattern SOURCE=Pattern.compile("^\\[([0-9]{1,3})\\]\\s+(.+)$");
    private static final Pattern LINK=Pattern.compile("(?i)"+
            "`[^`\\n]*`|\\[([^\\]\\n]{1,512})\\]\\((https://[^\\s<>]+)\\)|\\[([0-9]{1,3})\\]|(?<![\\w@/])(?:https://|www\\.)[^\\s<>\"`]+");
    static void bind(TextView view,String value,boolean markdown){
        CharSequence content=render(value,markdown);
        view.setText(content);
        view.setTextIsSelectable(true);
        view.setLinkTextColor(Panels.BLUE);
        view.setHighlightColor(0x554693f8);
        if(content instanceof Spanned && ((Spanned)content).getSpans(0,content.length(),ClickableSpan.class).length>0)
            view.setMovementMethod(LinkMovementMethod.getInstance());
    }
    private static final class WebLink extends ClickableSpan {
        final String url;
        WebLink(String url){this.url=url;}
        @Override public void onClick(View view){
            String safe=GoogleStudio.safeWebUrl(url);
            if(safe==null)return;
            try{
                view.getContext().startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(safe)).addCategory(Intent.CATEGORY_BROWSABLE));
            }catch(RuntimeException noBrowser){
                Toast.makeText(view.getContext(),"No browser available to open this link.",Toast.LENGTH_SHORT).show();
            }
        }
    }
    private static String bare(String raw){
        int end=raw.length(), balance=0;
        for(int i=0;i<end;i++) balance+=raw.charAt(i)=='('?1:raw.charAt(i)==')'?-1:0;
        while(end>0){
            char ch=raw.charAt(end-1);
            if(ch==')' && balance<0)balance++;
            else if(".,;:!?]}’”".indexOf(ch)<0)break;
            end--;
        }
        return raw.substring(0,end);
    }
    private static void links(SpannableStringBuilder out,int start,Map<String,String> sources,boolean markdown){
        String line=out.subSequence(start,out.length()).toString();
        Matcher m=LINK.matcher(line);
        int shift=0;
        while(m.find()){
            String raw=m.group(),label=raw,url;
            int left=start+m.start()+shift,right=start+m.end()+shift;
            if(raw.charAt(0)==96){
                if(markdown && right-left>2){
                    out.delete(right-1,right);out.delete(left,left+1);shift-=2;
                    out.setSpan(new TypefaceSpan("monospace"),left,right-2,FLAGS);
                }
                continue;
            }
            if(m.group(2)!=null){label=m.group(1);url=m.group(2);}
            else if(m.group(3)!=null){url=sources.get(m.group(3));}
            else{
                label=bare(raw);right=left+label.length();
                url=label.regionMatches(true,0,"www.",0,4)?"https://"+label:label;
            }
            String safe=GoogleStudio.safeWebUrl(url);
            if(safe==null || label.trim().isEmpty())continue;
            if(m.group(2)!=null){
                if(!markdown){left+=raw.indexOf('(')+1;right--;}
                else{
                    out.replace(left,right,label);shift+=label.length()-(right-left);right=left+label.length();
                }
            }
            out.setSpan(new WebLink(safe),left,right,FLAGS);
        }
    }
    static CharSequence format(String value) {
        return render(value,true);
    }
    private static CharSequence render(String value,boolean markdown){
        if(value.length()>110000)return value;
        String[] lines=value.split("\n",-1);
        Map<String,String> sources=new HashMap<>();
        int firstSource=lines.length;
        if(markdown)for(int i=lines.length-1;i>=0;i--){
            if(!"Sources".equals(lines[i]) || i==0 || !lines[i-1].isEmpty())continue;
            firstSource=i;
            for(int j=i+1;j+1<lines.length;j++){
                Matcher source=SOURCE.matcher(lines[j]);
                if(!source.matches())continue;
                String url=GoogleStudio.safeWebUrl(lines[j+1]);
                if(url!=null)sources.put(source.group(1),url);
            }
            break;
        }
        SpannableStringBuilder out=new SpannableStringBuilder();
        boolean code=false;
        int marks=0;
        for(int index=0;index<lines.length;index++) {
            String line=lines[index];
            if(line.trim().startsWith("```")){
                code=!code;
                if(!markdown){if(index>0)out.append('\n');out.append(line);}
                continue;
            }
            if(out.length()>0)out.append('\n');
            int start=out.length();
            if(code){
                out.append(line);
                if(!line.isEmpty() && marks++<800)out.setSpan(new TypefaceSpan("monospace"),start,out.length(),FLAGS);
                continue;
            }
            if(!markdown){out.append(line);links(out,start,sources,false);continue;}
            if(index>firstSource && index+1<lines.length){
                Matcher source=SOURCE.matcher(line);
                if(source.matches() && lines[index+1].equals(sources.get(source.group(1)))){
                    String url=lines[++index];
                    out.append(line);
                    out.setSpan(new WebLink(url),start,out.length(),FLAGS);
                    int pos=out.length();
                    out.append("\n").append(Uri.parse(url).getHost());
                    out.setSpan(new RelativeSizeSpan(.82f),pos,out.length(),FLAGS);
                    out.setSpan(new ForegroundColorSpan(Panels.SUB),pos,out.length(),FLAGS);
                    continue;
                }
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
            links(out,start,sources,true);
            if((heading || index==firstSource) && out.length()>start && marks++<800) {
                out.setSpan(new StyleSpan(Typeface.BOLD),start,out.length(),FLAGS);
                out.setSpan(new RelativeSizeSpan(1.12f),start,out.length(),FLAGS);
            }
        }
        return out;
    }
}
