package dev.pico.assistant;

import android.graphics.Rect;
import android.os.Bundle;
import android.text.InputType;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;
import org.json.*;

/** One bounded snapshot. Only short labels and opaque IDs cross the model boundary.
 * Android nodes are reacquired for every command and never stored in chat history. */
final class OperatorScreen {
    static final String OPEN="inspect_app", TAP="tap_control", SCROLL="scroll_controls", SEARCH="fill_search";
    static boolean tool(String name){
        return OPEN.equals(name)||TAP.equals(name)||SCROLL.equals(name)||SEARCH.equals(name)||ChatRows.TOOL.equals(name);
    }
    static boolean first(String name){return OPEN.equals(name)||ChatRows.TOOL.equals(name);}
    static final class Item {
        final String path,id,label,role,nativeLabel;
        final Rect bounds=new Rect();
        final boolean tap,scroll,search;
        final AccessibilityNodeInfo node;
        Item(AccessibilityNodeInfo n,String path,String label,boolean tap,boolean scroll,boolean search){
            nativeLabel=label(n,search);this.path=path;this.label=label;this.tap=tap;this.scroll=scroll;this.search=search;
            node=n;id=String.valueOf(n.getViewIdResourceName());role=String.valueOf(n.getClassName());
            n.getBoundsInScreen(bounds);
        }
        String actions(){return (tap?"tap ":"")+(scroll?"scroll ":"")+(search?"search":"");}
        String key(){return new JSONArray(Arrays.asList(path,id,label,role,bounds.flattenToString(),actions())).toString();}
        boolean perform(ToolCall call){
            if(!node.refresh() || !node.isEnabled() || !node.isVisibleToUser() || privateNode(node))return false;
            Rect now=new Rect();node.getBoundsInScreen(now);
            if(!bounds.equals(now) || !id.equals(String.valueOf(node.getViewIdResourceName()))
                    || !nativeLabel.equals(label(node,search)))return false;
            switch(call.name){
                case TAP: return tap && node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                case SCROLL: return scroll && node.performAction("down".equals(call.args.optString("direction"))?
                        AccessibilityNodeInfo.ACTION_SCROLL_FORWARD:AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD);
                case SEARCH:
                    if(!search)return false;
                    Bundle arguments=new Bundle();
                    arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,call.args.optString("text"));
                    return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,arguments);
                default:return false;
            }
        }
    }
    final int window;
    final String pkg;
    final ArrayList<Item> items=new ArrayList<>();
    private int visited;
    private boolean playbackOnly;
    private final ArrayList<AccessibilityNodeInfo> nodes=new ArrayList<>();
    private OperatorScreen(int window,String pkg){this.window=window;this.pkg=pkg;}
    static OperatorScreen read(AccessibilityNodeInfo root,String pkg){
        return read(root,pkg,false);
    }
    static OperatorScreen read(AccessibilityNodeInfo root,String pkg,boolean playbackOnly){
        if(root==null)return null;
        OperatorScreen screen=new OperatorScreen(root.getWindowId(),pkg);
        screen.playbackOnly=playbackOnly;
        try {
            if(playbackOnly && "com.google.android.youtube".equals(pkg)){
                // A watch page can have non-visible layout ancestors above its controls.
                // Ask Android for only the native player controls in this same window.
                for(String control:new String[]{"watch_player","player_overlays","player_control_play_pause_replay_button"}){
                    String id=pkg+":id/"+control;
                    for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByViewId(id)){
                        screen.nodes.add(n);
                        if(n.getWindowId()!=screen.window || !pkg.contentEquals(String.valueOf(n.getPackageName()))
                                || !id.equals(n.getViewIdResourceName()) || privateNode(n) || !n.isVisibleToUser())continue;
                        screen.items.add(new Item(n,"video."+control,label(n,false),n.isEnabled() && n.isClickable(),false,false));
                    }
                }
            }
            screen.visit(root,"0",0);
            return screen;
        } catch(RuntimeException unsafe){screen.release();return null;}
    }
    void release(){for(AccessibilityNodeInfo n:nodes)n.recycle();nodes.clear();}
    static boolean privateNode(AccessibilityNodeInfo n){
        if(n.isPassword() || (android.os.Build.VERSION.SDK_INT>=34 && n.isAccessibilityDataSensitive()))return true;
        int type=n.getInputType(),v=type&InputType.TYPE_MASK_VARIATION;
        switch(type&InputType.TYPE_MASK_CLASS){
            case InputType.TYPE_CLASS_TEXT:return v==InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || v==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;
            case InputType.TYPE_CLASS_NUMBER:return v==InputType.TYPE_NUMBER_VARIATION_PASSWORD;
            default:return false;
        }
    }
    private static String clean(CharSequence s){
        if(s==null)return "";
        return s.subSequence(0,Math.min(s.length(),96)).toString().replaceAll("[\\p{Cc}\\p{Cf}\\s]+"," ").trim();
    }
    static String label(AccessibilityNodeInfo n,boolean search){
        if(search)return "Search field";
        String name=clean(n.getContentDescription());
        if(name.isEmpty())name=clean(n.getText());
        return name;
    }
    private void visit(AccessibilityNodeInfo n,String path,int depth){
        nodes.add(n);visited++;
        boolean visible=n.isVisibleToUser();
        if(!visible && depth>0 && !playbackOnly)return;
        if(!pkg.contentEquals(String.valueOf(n.getPackageName())) || n.getWindowId()!=window || privateNode(n)){
            // A local media pass never reads an embedded view or a sensitive subtree.
            // Password inputs still veto the entire operation.
            if(playbackOnly && depth>0 && !n.isEditable() && !n.isPassword())return;
            throw new SecurityException();
        }
        if(!visible && playbackOnly){
            visitChildren(n,path,depth);
            return;
        }
        boolean edit=n.isEditable();
        // Some players expose their query header as an editor with no search ID.
        // Do not read the query, consider it a result or send it to the model.
        if(playbackOnly && edit)return;
        String resource=String.valueOf(n.getViewIdResourceName()).toLowerCase(Locale.ROOT);
        boolean search=edit && n.isEnabled() && (resource.contains("search") || resource.endsWith("/query")
                || clean(n.getHintText()).toLowerCase(Locale.ROOT).startsWith("search"))
                && n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT);
        if(edit && !search)throw new SecurityException();
        String label=label(n,search);
        boolean tap=!edit && n.isEnabled() && (n.isClickable() ||
                n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK));
        boolean scroll=n.isEnabled() && n.isScrollable();
        int before=items.size();
        if(!label.isEmpty() || scroll || tap || resource.contains("now_playing_view_container") || resource.contains("mini_player_container")
                    || playbackOnly && resource.endsWith("/watch_player"))
            items.add(new Item(n,path,label,tap,scroll,search));
        visitChildren(n,path,depth);
        // Many Android row containers expose the click only on a parent and text only on a child.
        if(tap && label.isEmpty() && !scroll){
            for(int j=before+1;j<items.size();j++){
                Item child=items.get(j);
                if(!child.label.isEmpty() && !child.tap && !child.search){
                    items.set(before,new Item(n,path,child.label,true,false,false));
                    break;
                }
            }
        }
    }
    private void visitChildren(AccessibilityNodeInfo n,String path,int depth){
        for(int i=0;i<n.getChildCount() && depth<(playbackOnly?40:24) && visited<320 && items.size()<84;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)visit(child,path+"."+i,depth+1);
        }
    }
    String layout(){
        JSONArray keys=new JSONArray().put(window);
        for(Item item:items)keys.put(item.key());
        return keys.toString();
    }
    JSONArray describe(int revision)throws JSONException{
        JSONArray list=new JSONArray();
        for(int i=0;i<items.size();i++){
            Item item=items.get(i);
            if(item.label.isEmpty() && !item.scroll)continue;
            JSONObject row=new JSONObject().put("label",item.label);
            if(!item.actions().isEmpty())row.put("target",revision+"."+(i+1)).put("actions",item.actions().trim());
            list.put(row);
        }
        return list;
    }
}
