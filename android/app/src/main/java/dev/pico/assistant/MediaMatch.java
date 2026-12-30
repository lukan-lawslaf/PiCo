package dev.pico.assistant;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/** Local-only evidence for a model-requested track. No screen strings leave the service. */
final class MediaMatch {
    private static final Pattern UNSAFE=Pattern.compile("\\b(share|send|buy|subscribe|download|install|premium|sponsored|advertisement|remove|delete|save|more options|menu|add to|shuffle|radio|sign in|pay|cancel|queue|artist profile|dislike|like button|upgrade)\\b");
    private static final Pattern SEPARATORS=Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern VARIANT=Pattern.compile("\\b(remix|cover|karaoke|instrumental|slowed|sped up|tribute|nightcore|reaction|tutorial|playlist|podcast|shorts|live version)\\b");
    private static boolean variant(String label,String title){
        java.util.regex.Matcher m=VARIANT.matcher(label);
        while(m.find())if(!within(title,m.group()))return true;
        return false;
    }
    private static String words(String text){
        return SEPARATORS.matcher(Normalizer.normalize(text,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }
    private static boolean within(String label,String title){
        return !title.isEmpty() && (" "+label+" ").contains(" "+title+" ");
    }
    private static boolean matches(String label,String title){
        if(variant(label,title))return false;
        if(label.equals(title) || label.equals("play "+title))return true;
        if(label.startsWith("song ") || label.startsWith("track ") || label.startsWith("video "))
            label=label.substring(label.indexOf(' ')+1);
        if(title.length()<3)return false;
        if(label.startsWith(title+" ") || label.startsWith("play "+title+" "))return true;
        String[] parts=title.split(" by ",2);
        return parts.length==2 && within(label,parts[0]) && within(label,parts[1]);
    }
    private static boolean under(String path,String parent){
        return path.equals(parent) || path.startsWith(parent+".");
    }
    private static String group(OperatorScreen screen,OperatorScreen.Item row){
        StringBuilder text=new StringBuilder(row.label);
        for(OperatorScreen.Item item:screen.items){
            if(item==row || item.tap || item.search || !under(item.path,row.path) || item.label.isEmpty())continue;
            if(text.length()<280 && !text.toString().equals(item.label))text.append(' ').append(item.label);
        }
        return words(text.toString());
    }
    OperatorScreen.Item target;
    boolean playing,ambiguous,playButton,reveal;
    String key="",observation="no match";
    MediaMatch(OperatorScreen screen,String query,boolean selected){
        String title=words(query);
        if(title.isEmpty())return;
        boolean playerTitle=false,pause=false,exactPause=false,otherPlayer=false;
        StringBuilder metadata=new StringBuilder();
        boolean detailTitle=false;
        boolean youtube=screen.pkg.equals("com.google.android.youtube");
        boolean watch=false,ad=false;
        OperatorScreen.Item overlay=null,transport=null;
        List<String> playerContainers=new ArrayList<>();
        List<OperatorScreen.Item> rows=new ArrayList<>(),buttons=new ArrayList<>();
        for(OperatorScreen.Item item:screen.items){
            if(item.search)continue;
            String label=words(item.label),id=words(item.id);
            if(youtube){
                switch(item.id){
                    case "com.google.android.youtube:id/watch_player":watch=true;break;
                    case "com.google.android.youtube:id/player_overlays":
                        if(item.tap && !UNSAFE.matcher(words(item.nativeLabel)).find() && (overlay==null || item.path.startsWith("video.")))overlay=item;
                        break;
                    case "com.google.android.youtube:id/player_control_play_pause_replay_button":transport=item;break;
                }
                if(id.contains("ad skip") || label.startsWith("skip ad") || id.contains("ad overlay"))ad=true;
            }
            boolean player=id.contains("mini player") || id.contains("miniplayer") || id.contains("now playing")
                    || id.contains("player bar") || id.contains("player title") || id.contains("player control")
                    || id.contains("player track") || id.contains("player artist");
            if(id.contains("now playing view container") || id.contains("mini player container"))playerContainers.add(item.path);
            for(String parent:playerContainers)if(under(item.path,parent)){player=true;break;}
            if(player && !label.isEmpty() && (id.contains("title") || id.contains("artist") || id.contains("track"))){
                metadata.append(label).append(' ');
                if(id.contains("title") || id.endsWith("track name"))otherPlayer=true;
            }
            if(!item.tap && !player && !id.contains("search") && label.equals(title))detailTitle=true;
            if(player && !variant(label,title) && (matches(label,title) || within(label,title)))playerTitle=true;
            if(label.equals("pause") || label.equals("pause video") || label.equals("pause playback")
                    || label.equals("pause song") || label.startsWith("pause ") && matches(label.substring(6),title)
                    || label.isEmpty() && id.endsWith("pause button") && !id.contains("play pause")){
                pause=true;
                if(label.startsWith("pause ") && matches(label.substring(6),title))exactPause=true;
            }
            if(!item.tap || item.scroll || item.bounds.isEmpty())continue;
            if(UNSAFE.matcher(label+" "+id).find() || id.contains("suggestion") || id.contains("search history"))continue;
            if(label.equals("play") || label.equals("play video") || label.equals("play song") || label.equals("resume playback")){
                buttons.add(item);continue;
            }
            if(player || label.startsWith("pause ") || label.equals("pause"))continue;
            // Spotify exposes the literal query as a clickable, unlabelled-ID header.
            // Its play targets are song rows. Never select the header, add button or overflow.
            boolean spotify=screen.pkg.equals("com.spotify.music");
            if(spotify && !id.endsWith("row root") && !label.startsWith("play "))continue;
            if(youtube &&
                    !(label.contains("play video") || label.contains("views") || id.contains("video renderer")))continue;
            String row=group(screen,item);
            if(spotify && id.endsWith("row root") && !within(row,"song") && !within(row,"track"))continue;
            boolean videoTitle=youtube && label.contains("play video") && within(label,title) && !variant(label,title);
            if((!matches(row,title) && !videoTitle) || UNSAFE.matcher(row).find() || row.contains("playlist") || row.contains("search for")
                    || id.contains("search suggestion") || id.contains("search field") || id.contains("history item")
                    || id.contains("search query") || id.contains("search box") || id.contains("search edit"))continue;
            if(!label.equals(title) && !label.startsWith("play ") && !row.contains("song") && !row.contains("official audio") &&
                    !row.contains("track") && !row.contains("video") && !row.contains("views") &&
                    !id.contains("result") && !id.contains("track") && !id.contains("song"))continue;
            // Prefer the enclosing track over a nested duplicate accessibility action.
            boolean nested=false;
            for(OperatorScreen.Item parent:rows)if(under(item.path,parent.path)){nested=true;break;}
            if(!nested)rows.add(item);
        }
        // The YouTube watch page hides its transport until the player overlay is opened.
        // Only follow a result just selected in this task. Never tap suggestions below it.
        if(youtube && selected){
            observation=ad?"ad controls":transport!=null?"transport exposed":overlay!=null?"overlay exposed":watch?"watch page":"waiting for video";
            if(ad || !watch && overlay==null && transport==null)return;
            if(transport==null && overlay!=null){
                target=overlay;reveal=true;
            }else if(transport!=null){
                String control=words(transport.label);
                boolean videoPaused=control.equals("play video") || control.equals("play");
                if(transport.tap && videoPaused){target=transport;playButton=true;}
            }
            if(target!=null)key=screen.window+"|"+target.id+"|"+target.bounds.flattenToString()+"|"+target.nativeLabel;
            return;
        }
        if(matches(metadata.toString().trim(),title))playerTitle=true;
        boolean details=selected && detailTitle && rows.isEmpty() && !otherPlayer;
        playing=exactPause || (pause && (playerTitle || details));
        if(playing)return;
        if(selected || playerTitle){
            if(buttons.size()==1 && !pause && (playerTitle || details)){
                target=buttons.get(0);playButton=true;
            }else ambiguous=buttons.size()>1;
        }else{
            ambiguous=rows.size()>1;
            if(rows.size()==1){
                OperatorScreen.Item row=rows.get(0);
                target=row;
                for(OperatorScreen.Item button:buttons)if(under(button.path,row.path)){
                    if(playButton){target=null;ambiguous=true;break;}
                    target=button;playButton=true;
                }
            }
        }
        if(target!=null)key=screen.window+"|"+target.key()+"|"+group(screen,target);
    }
}
