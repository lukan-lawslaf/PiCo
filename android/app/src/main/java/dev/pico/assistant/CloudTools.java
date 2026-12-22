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

    CloudTools(Context c) throws Exception {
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
            if(name.equals("send_message")) f.put("description","Open a text draft only. The user must send it.");
            if(name.equals("emergency_sos")) f.put("description","Show a prompt to open an empty dialer. Cannot make a call or alert emergency services.");
            if(name.equals("take_screenshot")) f.put("description","Save a screenshot of the Pico window only.");
            if(name.equals("set_brightness")) f.put("description","Set brightness for this Pico window, 1 to 100 percent.");
            if(name.equals("dial_contact")) f.put("description","Open the dialer for a contact. Only the user can place the call.");
            add(f);
        }
        extra("create_pdf","Draft a PDF document for the user to review and save. Include full body as plain text.","title","text");
        extra("get_storage","Read free and total device storage. No file names.");
        extra("get_volume","Read current media volume as a percentage.");
        extra("get_network","Read connectivity type and whether internet is available. No network identifiers.");
        extra("get_power_mode","Read battery saver status.");
        extra("get_brightness","Read the effective screen brightness setting for Pico.");
        extra("show_map","Open a named place or search in the user's map app. Requires Android handoff.","place");
        extra("navigate_to","Show directions to a named destination in the map app. User starts navigation.","place");
        extra("draft_email","Open an email draft. Never sends. Use a single explicit email address.","recipient","subject","text");
        extra("create_document","Create a document, spreadsheet or slides for the user to save. Use Markdown headings for sections and a table for spreadsheets.","format","title","text");
    }
    private void extra(String name,String description,String... keys) throws JSONException {
        JSONObject props=new JSONObject();
        for(String key:keys) {
            JSONObject type=new JSONObject().put("type","string");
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
        return out;
    }
}
