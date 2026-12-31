package dev.pico.assistant;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import java.time.LocalTime;

/** Only validated tools without an Activity-owned picker or permission dialog. */
final class AndroidHandoff {
    static Intent browser(String query,String browser) {
        Uri target=Uri.parse("https://www.google.com/search").buildUpon()
                .appendQueryParameter("q",query).build();
        Intent search=new Intent(Intent.ACTION_VIEW,target).addCategory(Intent.CATEGORY_BROWSABLE);
        if("Chrome".equals(browser))search.setPackage("com.android.chrome");
        return search;
    }

    static DeviceStep.Outcome dispatch(Context context,ToolCall step) {
        Intent intent;
        String requested;
        switch(step.name) {
            case "set_alarm":
                LocalTime time=CancelRequest.alarmTime(step.args.optString("time"));
                if(time==null)return DeviceStep.Outcome.fail("Invalid alarm time.");
                intent=DeviceActions.alarmIntent(time);
                requested="Asked Clock to set "+time+". Check Clock for confirmation.";
                break;
            case "open_settings":
                String section=step.args.optString("section");
                String action=PhoneTools.settingsAction(section);
                if(action==null)return DeviceStep.Outcome.fail("That settings page is unavailable.");
                intent=new Intent(action);
                requested="alarms".equalsIgnoreCase(section)?"Requested the alarm list in Clock.":"Requested Android Settings.";
                break;
            case "review_gmail":
                intent=new Intent(Intent.ACTION_VIEW,Uri.parse("https://mail.google.com/mail/u/0/#search/is%3Aimportant+is%3Aunread"))
                        .addCategory(Intent.CATEGORY_BROWSABLE);
                requested="Requested important unread mail in Gmail. Check the account and results there. Pico cannot read your inbox.";
                break;
            case "search_browser":
                String query=step.args.optString("query");
                intent=browser(query,step.args.optString("browser"));
                requested="Requested a browser search for “"+query+"”.";
                break;
            case "show_map": case "navigate_to":
                String place=Uri.encode(step.args.optString("place"));
                intent=new Intent(Intent.ACTION_VIEW,Uri.parse("show_map".equals(step.name)?"geo:0,0?q="+place:
                        "https://www.google.com/maps/dir/?api=1&destination="+place));
                requested="Requested the map. Start navigation yourself.";
                break;
            case "open_instagram_reels":return ExtraControls.reels(context);
            default:return null;
        }
        if(DeviceActions.launch(context,intent))return DeviceStep.Outcome.done(requested);
        if(Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS.equals(intent.getAction()) &&
                DeviceActions.launch(context,new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE,context.getPackageName())))
            return DeviceStep.Outcome.done("Requested Pico notification settings.");
        return DeviceStep.Outcome.fail("Android could not open this request. Check the target app is installed and enabled.");
    }
}
