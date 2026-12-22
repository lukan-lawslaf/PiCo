package dev.pico.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.*;
import android.provider.Settings;
import android.text.format.DateFormat;
import org.json.JSONObject;
import java.util.Date;

/**
 * Explicit capability policy, independent of prompt wording. Only these synchronous
 * handlers return bounded observations to a remote model. All other tools end at
 * the existing reviewed Android UI. Never infer success from an intent dispatch.
 */
final class DeviceStep {
    static final int READ=0, ROUTINE=1, REVIEW=2, HANDOFF=3;
    static final String PREFS="agent";
    static final String REVIEW_ALL="review_all", EXTRA="review_extra";
    static int kind(String name) {
        switch(name) {
            case "get_time": case "get_date": case "get_timer_status": case "get_battery":
            case "get_volume": case "get_brightness": case "get_storage": case "get_network":
            case "get_power_mode": return READ;
            case "set_timer": case "create_note": case "set_brightness": return ROUTINE;
            case "set_volume": case "cancel_timer": return REVIEW;
            default: return HANDOFF;
        }
    }
    static boolean liveSupported(String name) {
        if(kind(name)!=HANDOFF) return true;
        switch(name) {
            case "open_app": case "open_settings": case "set_alarm": case "open_whatsapp_chat":
            case "dial_contact": case "draft_message": case "draft_email": case "show_map":
            case "navigate_to": case "set_reminder": case "create_event": case "open_website":
            case "play_music": case "control_music": case "toggle_flashlight": return true;
            default:return false;
        }
    }
    static boolean review(ToolCall call,boolean visual,boolean reviewAll,boolean extra) {
        int kind=kind(call.name);
        if(reviewAll) return true;
        if(kind==READ) return false;
        if(visual) return true;
        if(kind==ROUTINE) return false;
        if("set_volume".equals(call.name)) return extra || call.args.optInt("percent")>65;
        switch(call.name) {
            case "open_app": case "open_settings": case "show_map": case "set_theme":
            case "control_music": case "play_music": case "toggle_flashlight": return extra;
            default: return true;
        }
    }
    static boolean needsReview(Context c,ToolCall[] calls,boolean visual) {
        SharedPreferences p=c.getSharedPreferences(PREFS,0);
        for(ToolCall call:calls)
            if(review(call,visual,p.getBoolean(REVIEW_ALL,false),p.getBoolean(EXTRA,true))) return true;
        return false;
    }
    static String preview(ToolCall[] calls) {
        StringBuilder message=new StringBuilder();
        for(int i=0;i<calls.length;i++) {
            ToolCall call=calls[i];
            message.append(i+1).append(". ").append(call.name.replace('_',' '));
            java.util.Iterator<String> keys=call.args.keys();
            while(keys.hasNext()) {
                String key=keys.next();
                message.append("\n    ").append(key.replace('_',' ')).append(" · ").append(call.args.optString(key));
            }
            message.append("\n\n");
        }
        return message.toString();
    }

    static final class Outcome {
        final boolean ok;
        final String message;
        Outcome(boolean ok,String message) { this.ok=ok;this.message=message; }
        static Outcome done(String value){ return new Outcome(true,value); }
        static Outcome fail(String value){ return new Outcome(false,value); }
        JSONObject json() {
            try { return new JSONObject().put("status",ok?"completed":"failed").put("result",message); }
            catch(Exception impossible) { throw new AssertionError(impossible); }
        }
    }
    // Main-thread only. Serial with existing Android timer and window handlers.
    static Outcome run(Context c,ToolCall call) {
        try {
            JSONObject args=call.args;
            switch(call.name) {
                case "get_time": return Outcome.done(DateFormat.getTimeFormat(c).format(new Date()));
                case "get_date": return Outcome.done(DeviceActions.date());
                case "get_timer_status": {
                    long left=TimerAlarm.deadline(c)-SystemClock.elapsedRealtime();
                    return Outcome.done(left>0?((left+999)/1000)+" seconds left.":"No active timer.");
                }
                case "get_battery": {
                    BatteryManager bm=c.getSystemService(BatteryManager.class);
                    int value=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                    if(value<0 || value>100) return Outcome.fail("Battery reading unavailable.");
                    return Outcome.done(value+"%"+(bm.isCharging()?" and charging.":" remaining."));
                }
                case "get_network": {
                    ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
                    NetworkCapabilities nc=cm.getNetworkCapabilities(cm.getActiveNetwork());
                    String type=nc==null?"Disconnected":nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":
                            nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"Mobile data":"Other network";
                    return Outcome.done(type+(CloudSettings.connected(c)?", internet available.":", internet not validated."));
                }
                case "get_storage": {
                    StatFs fs=new StatFs(c.getFilesDir().getAbsolutePath());
                    return Outcome.done(android.text.format.Formatter.formatFileSize(c,fs.getAvailableBytes())+
                            " available of "+android.text.format.Formatter.formatFileSize(c,fs.getTotalBytes())+" on the data volume.");
                }
                case "get_power_mode": return Outcome.done(c.getSystemService(PowerManager.class).isPowerSaveMode()?
                        "Battery saver on.":"Battery saver off.");
                case "get_volume": case "set_volume": {
                    AudioManager am=c.getSystemService(AudioManager.class);
                    int stream=AudioManager.STREAM_MUSIC, max=am.getStreamMaxVolume(stream);
                    int min=Build.VERSION.SDK_INT>=28?am.getStreamMinVolume(stream):0;
                    if(max<=min) return Outcome.fail("No adjustable media volume.");
                    if("set_volume".equals(call.name)) {
                        if(am.isVolumeFixed()) return Outcome.fail("Media volume is fixed.");
                        am.setStreamVolume(stream,min+Math.round((max-min)*args.getInt("percent")/100f),0);
                    }
                    int actual=Math.round((am.getStreamVolume(stream)-min)*100f/(max-min));
                    return Outcome.done("Media volume is "+actual+"%.");
                }
                case "get_brightness": case "set_brightness": {
                    if(!(c instanceof Activity)) return Outcome.fail("Open Pico to access its window brightness.");
                    android.view.Window w=((Activity)c).getWindow();
                    android.view.WindowManager.LayoutParams p=w.getAttributes();
                    if("set_brightness".equals(call.name)) {
                        p.screenBrightness=args.getInt("percent")/100f;
                        w.setAttributes(p);
                    }
                    float value=w.getAttributes().screenBrightness;
                    if(value<0) return Outcome.done("Pico follows the system brightness setting.");
                    return Outcome.done("Pico window brightness is "+Math.round(100*value)+"%.");
                }
                case "set_timer": {
                    if(TimerAlarm.deadline(c)>SystemClock.elapsedRealtime()) return Outcome.fail("A timer already exists.");
                    int seconds=args.getInt("seconds");
                    TimerAlarm.start(c,seconds);
                    if(TimerAlarm.deadline(c)<=SystemClock.elapsedRealtime()) return Outcome.fail("Timer did not start.");
                    boolean alerts=c.getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
                    return Outcome.done("Timer started for "+seconds+" seconds."+(alerts?"":" Keep Pico open for alerts."));
                }
                case "cancel_timer": {
                    if(TimerAlarm.deadline(c)<=SystemClock.elapsedRealtime()) return Outcome.fail("No active timer.");
                    TimerAlarm.cancel(c);
                    return Outcome.done("Pico timer canceled.");
                }
                case "create_note": {
                    String text=args.getString("text").trim();
                    if(text.length()>1600) return Outcome.fail("Note too long.");
                    StorageDb.get(c).addEntry(StorageDb.NOTE,text);
                    return Outcome.done("Note saved in Pico.");
                }
                default: return Outcome.fail("This action needs the phone interface.");
            }
        } catch(Exception unavailable) { return Outcome.fail("Android could not complete this step."); }
    }
}
