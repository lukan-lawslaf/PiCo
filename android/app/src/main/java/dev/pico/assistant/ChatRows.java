package dev.pico.assistant;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

/** Positional navigation only. No text, descriptions, contact names or message snippets. */
final class ChatRows {
    static final String TOOL="open_whatsapp_row", PACKAGE="com.whatsapp";
    static final String FIXTURE="dev.pico.fixture";
    static boolean valid(ToolCall call){
        return call.args.length()==1 && call.args.opt("position") instanceof Integer
                && call.args.optInt("position")>=1 && call.args.optInt("position")<=20;
    }
    private static boolean match(AccessibilityNodeInfo node,String pkg,int window){
        return node!=null && pkg.contentEquals(String.valueOf(node.getPackageName())) && node.getWindowId()==window
                && node.isVisibleToUser() && node.isEnabled() && !node.isEditable() && !OperatorScreen.privateNode(node);
    }
    private static boolean present(AccessibilityNodeInfo root,String id){
        List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByViewId(root.getPackageName()+":id/"+id);
        boolean visible=false;
        for(AccessibilityNodeInfo n:nodes){
            if(n.getWindowId()==root.getWindowId() && n.isVisibleToUser())visible=true;
            n.recycle();
        }
        return visible;
    }
    static boolean conversation(AccessibilityNodeInfo root){
        return !present(root,"contact_row_container") && (present(root,"entry") || present(root,"conversation_contact_name"));
    }
    static boolean list(AccessibilityNodeInfo root){
        return present(root,"conversation_list_view_host") && present(root,"contact_row_container");
    }
    static final class Target {
        final AccessibilityNodeInfo node;
        final Rect bounds=new Rect();
        Target(AccessibilityNodeInfo n){node=n;n.getBoundsInScreen(bounds);}
        void release(){node.recycle();}
        boolean same(Target previous){
            return node.equals(previous.node) && previous.bounds.equals(bounds) && node.getWindowId()==previous.node.getWindowId();
        }
        boolean open(String pkg){
            if(!node.refresh() || !match(node,pkg,node.getWindowId()) || !node.isClickable()
                    || !(pkg+":id/contact_row_container").equals(node.getViewIdResourceName()))return false;
            Rect now=new Rect();node.getBoundsInScreen(now);
            return bounds.equals(now) && node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
    }
    static Target find(AccessibilityNodeInfo root,String pkg,int position){
        if(!match(root,pkg,root.getWindowId()) || !present(root,"conversation_list_view_host"))return null;
        List<AccessibilityNodeInfo> nodes=root.findAccessibilityNodeInfosByViewId(pkg+":id/contact_row_container");
        ArrayList<Target> rows=new ArrayList<>();
        Target selected=null;
        try{
            for(AccessibilityNodeInfo n:nodes){
                if(!match(n,pkg,root.getWindowId()) || !n.isClickable())continue;
                Target row=new Target(n);
                if(!row.bounds.isEmpty())rows.add(row);
            }
            rows.sort(Comparator.comparingInt(row->row.bounds.top));
            if(position<1 || position>rows.size())return null;
            for(int i=1;i<rows.size();i++)if(rows.get(i).bounds.top<=rows.get(i-1).bounds.top)return null;
            selected=rows.get(position-1);
            return selected;
        }finally{
            for(AccessibilityNodeInfo n:nodes)if(selected==null || selected.node!=n)n.recycle();
        }
    }
}
