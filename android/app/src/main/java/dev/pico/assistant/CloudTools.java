package dev.pico.assistant;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import org.json.*;

/** Cloud function definitions. Always validate against the original local schema. */
final class CloudTools {
    static final int LIMIT=6;
    final JSONArray definitions=new JSONArray();
    final HashMap<String,JSONObject> schemas=new HashMap<>();
    final String operator,player;
    final boolean chatRows,reels,localPlayback,navigation;
    final JSONArray screenTools=new JSONArray();

    CloudTools(Context c) throws Exception {
        chatRows=OperatorApps.rowsEnabled(c);
        localPlayback=OperatorApps.localPlayback(c);
        navigation=PhoneOperator.connected();
        player=OperatorApps.defaultPlayer(c);
        reels=c.getPackageManager().getLaunchIntentForPackage("com.instagram.android")!=null;
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(InputStream s=c.getAssets().open("tools.json")) {
            byte[] tmp=new byte[4096];
            int n;
            while((n=s.read(tmp))!=-1) buffer.write(tmp,0,n);
        }
        JSONArray raw=new JSONArray(buffer.toString("UTF-8"));
        for(int i=0;i<raw.length();i++) {
            JSONObject f=raw.getJSONObject(i);
            f.remove("family"); f.remove("triggers");
            String name=f.getString("name");
            if(name.equals("open_app"))f.put("description","Launch an app only. For a task inside an app use the relevant dedicated tool instead.");
            if(name.equals("open_whatsapp_chat")){
                f.put("description","Open a named WhatsApp contact. Include text for a message draft. User reviews and sends.");
                f.getJSONObject("parameters").getJSONObject("properties").put("text",new JSONObject().put("type","string"));
            }
            if(name.equals("open_settings"))f.put("description","Open Android settings. Use section alarms to view alarms in Clock.");
            if(name.equals("set_alarm"))f.put("description","Request an alarm in Clock. Use one unambiguous local time. Ask if AM or PM is unclear.");
            if(name.equals("play_music")) {
                f.put("description","Request a song, artist or genre in a music app. Include app when named. This opens the app itself. Do not also launch the player separately. For a request to then open a DIFFERENT app, submit both calls together in order."+
                        (player.isEmpty()?"":" Default player: "+player+(localPlayback?". Checks stay on the phone.":". Pico can return visible playback or search controls.")));
                f.getJSONObject("parameters").getJSONObject("properties").put("app",new JSONObject()
                        .put("type","string").put("description","Explicitly requested music app name, if any."));
            }
            if(name.equals("send_message")) f.put("description","Open a text draft only. The user must send it.");
            if(name.equals("emergency_sos")) f.put("description","Show a prompt to open an empty dialer. Cannot make a call or alert emergency services.");
            if(name.equals("take_screenshot")) f.put("description","Save a screenshot of the Pico window only.");
            if(name.equals("set_brightness")) f.put("description","Set brightness for this Pico window, 1 to 100 percent.");
            if(name.equals("dial_contact")) f.put("description","Open the dialer for a contact. Only the user can place the call.");
            add(f);
        }
        extra("create_pdf","Draft a PDF document for the user to review and save. Include full body as plain text.","title","text");
        extra("review_gmail","Open Gmail's important unread search for the user to review. No access to message contents or account data.");
        extra("search_browser","Show Google results in Chrome or the default browser. For explicit searches in a browser only. Do not launch the browser separately.","query","browser");
        schemas.get("search_browser").getJSONObject("properties").getJSONObject("browser")
                .put("enum",new JSONArray(new String[]{"Chrome","default"}));
        extra("get_storage","Read free and total device storage. No file names.");
        extra("get_volume","Read current media volume as a percentage.");
        extra("get_network","Read connectivity type and whether internet is available. No network identifiers.");
        extra("get_power_mode","Read battery saver status.");
        extra("get_brightness","Read the effective screen brightness setting for Pico.");
        extra("show_map","Open a named place or search in the user's map app. Requires Android handoff.","place");
        extra("navigate_to","Show directions to a named destination in the map app. User starts navigation.","place");
        extra("draft_email","Open an email draft. Never sends. Use a single explicit email address.","recipient","subject","text");
        extra("create_document","Create a document, spreadsheet or slides for the user to save. Use Markdown headings for sections and a table for spreadsheets.","format","title","text");
        operator=OperatorApps.enabled(c);
        if(navigation){
            extra("navigate_phone","Navigate Android on explicit request. Home, Back or Recents work across apps. Scroll the active app up or down. Use alone.","action");
            schemas.get("navigate_phone").getJSONObject("properties").getJSONObject("action")
                    .put("enum",new JSONArray(new String[]{"home","back","recents","scroll_up","scroll_down"}));
        }
        if(reels)extra("open_instagram_reels","Open the Instagram Reels viewer directly in the installed Instagram app. Use alone for viewing a reel.");
        if(chatRows)add(rowDefinition());
        if(!operator.isEmpty()){
            int start=definitions.length();
            extra(OperatorScreen.OPEN,"Open or refresh "+operator+" and return its visible controls. Call alone first.","app");
            extra(OperatorScreen.TAP,"Tap one labeled navigation or playback control by latest target ID. Call alone.","target");
            extra(OperatorScreen.SCROLL,"Scroll a listed scroll target up or down. Call alone.","target","direction");
            extra(OperatorScreen.SEARCH,"Fill one listed search box with the user's search text. Does not submit.","target","text");
            for(int i=start;i<definitions.length();i++)screenTools.put(definitions.get(i));
        }
    }
    static JSONObject rowDefinition()throws JSONException{
        JSONObject position=new JSONObject().put("type","integer").put("minimum",1).put("maximum",20)
                .put("description","The requested visible chat position, starting at 1, excluding Archived and filters.");
        return new JSONObject().put("name",ChatRows.TOOL)
                .put("description","Tap one visible WhatsApp conversation by position. Use alone for a direct request to open a visible chat or number. Opening may mark messages read. Cannot send or read chat text.")
                .put("parameters",new JSONObject().put("type","object")
                    .put("properties",new JSONObject().put("position",position))
                    .put("required",new JSONArray().put("position")));
    }
    static String launchInstructions(){
        return "You have Android tools. For an explicit request to launch an app, call open_app. For an explicit request to check important emails use review_gmail alone. It only opens Gmail results for the user. Do not claim to have read messages. For an explicit search in Chrome or the browser, call search_browser alone with only the requested search terms and browser Chrome or default. For a named WhatsApp message, call open_whatsapp_chat alone with contact and exact text. Never substitute an app launch for a search or draft. For an explicit song request call play_music with query and the requested app. For pause, resume, next or previous on the active player, use control_music. Use full official app names. Keep YouTube distinct from YouTube Music. Keep the track title and artist in query, with no extra instructions. Never substitute manual instructions or a claim that you lack access for a supported tool call. "+
            "When asked to play music in a named player and then open a different app, return BOTH calls together in one response, play_music first and open_app second. Wait for the result before claiming playback. Never add an unrequested launch. ";
    }
    static String rowInstructions(){
        return "You can tap a visible WhatsApp chat by position using open_whatsapp_row. For an explicit follow-up to open a visible chat or number, use the requested 1-based position. The tool works when WhatsApp is already in front. Use it alone. Do not ask for a contact name when the position is clear. Never send a message. ";
    }
    boolean musicScreen(ToolCall step){return !localPlayback && OperatorApps.scopedMusic(player,step);}
    String navigationInstructions(){
        return (navigation?"Use navigate_phone alone for Home, Back, Recents or scrolling. A launch can be followed by a new request in Live. ":"")+
                (chatRows?rowInstructions():"")+
                (localPlayback?"Use play_music to play a song, track or video in the requested app. The phone handles result selection and Play locally. Do not open the player first. Wait for the outcome. ":player.isEmpty()?"":"For a standalone music request in "+player+" or without a named app, use play_music alone first. It returns screen controls if available. If it shows results without playback, tap the matching track or its play control. Use only the returned target IDs. Never repeat play_music. Only report playback if there is clear evidence for that track. ")+
                (reels?"Use open_instagram_reels alone to open the Reels viewer. Opening Instagram alone does not open Reels. ":"");
    }
    private void extra(String name,String description,String... keys) throws JSONException {
        JSONObject props=new JSONObject();
        for(String key:keys) {
            JSONObject type=new JSONObject().put("type","string");
            if("direction".equals(key)) type.put("enum",new JSONArray().put("up").put("down"));
            if(OperatorScreen.OPEN.equals(name))type.put("enum",new JSONArray().put(operator));
            if("format".equals(key)) type.put("enum",new JSONArray().put("docx").put("xlsx").put("pptx").put("txt"));
            props.put(key,type);
        }
        JSONObject schema=new JSONObject().put("type","object").put("properties",props).put("required",new JSONArray(keys));
        add(new JSONObject().put("name",name).put("description",description).put("parameters",schema));
    }
    private void add(JSONObject f) throws JSONException {
        schemas.put(f.getString("name"),f.getJSONObject("parameters"));
        definitions.put(new JSONObject().put("type","function").put("function",f));
    }
    ToolCall validate(String name,JSONObject args) throws JSONException {
        ToolCall call=ToolCall.validate(name,args,schemas.get(name));
        if(call==null) return null;
        if(OperatorScreen.tool(name) && !OperatorApps.valid(call))return null;
        if("create_pdf".equals(name) || "create_document".equals(name)) {
            if(args.getString("title").length()>100 || args.getString("text").length()>24000) return null;
        } else if(args.toString().length()>2000) return null;
        if("draft_email".equals(name) &&
                (!android.util.Patterns.EMAIL_ADDRESS.matcher(args.getString("recipient")).matches()
                || args.getString("subject").matches("(?s).*[\\r\\n].*"))) return null;
        if("set_brightness".equals(name) && args.optInt("percent")<1) return null;
        return call;
    }
    // Gemini accepts a subset of JSON Schema. Do not weaken local validation.
    JSONArray liveFunctions() throws JSONException {
        JSONArray out=new JSONArray();
        for(int i=0;i<definitions.length();i++) {
            JSONObject f=new JSONObject(definitions.getJSONObject(i).getJSONObject("function").toString());
            String name=f.getString("name");
            if(!DeviceStep.liveSupported(name)) continue;
            JSONObject schema=(JSONObject)f.remove("parameters");
            if(schema!=null && schema.getJSONObject("properties").length()>0)
                f.put("parameters",new JSONObject(schema.toString()));
            out.put(f);
        }
        out.put(new JSONObject().put("name","set_live_output")
            .put("description","Route Pico's own Live voice to the built-in speaker or restore Android automatic media routing. Does not change system volume.")
            .put("parameters",outputSchema()));
        return out;
    }

    static JSONObject outputSchema() throws JSONException {
        return new JSONObject().put("type","object").put("required",new JSONArray().put("output"))
            .put("properties",new JSONObject().put("output",new JSONObject().put("type","string")
                .put("enum",new JSONArray(new String[]{"speaker","auto"}))));
    }
}
