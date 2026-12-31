package dev.pico.assistant;

import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.Window;
import android.view.WindowManager;

import org.json.JSONObject;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Pattern;

/** Executes model-selected website, display, music and device settings actions. */
final class ExtraControls {
    private static final Pattern URI_SCHEME = Pattern.compile("^[a-z][a-z0-9+.-]*:", Pattern.CASE_INSENSITIVE);
    private static final Pattern HOST_WITH_PORT = Pattern.compile(
            "^(?:localhost|[a-z0-9-]+(?:\\.[a-z0-9-]+)+):[0-9]+(?:[/?#].*)?$", Pattern.CASE_INSENSITIVE);

    private ExtraControls() {}

    // PhoneTools sends its own reply for volume and flashlight actions.
    static String run(MainActivity activity, ToolCall call) {
        JSONObject args = call.args;
        switch (call.name) {
            case "open_website":
                return openWebsite(activity, args.optString("url").trim());
            case "set_brightness":
                return setBrightness(activity, args.optInt("percent", -1));
            case "set_theme":
                return setTheme(activity, args.optString("accent_color").trim());
            case "play_music":
                return musicRequest(activity, args, "").message;
            case "control_music":
                return controlMusic(activity, args.optString("action")).message;
            case "toggle_setting":
                return toggleSetting(activity, args);
            case "adjust_setting":
                return adjustSetting(activity, args);
            default:
                return "That phone action isn’t available.";
        }
    }

    private static String openWebsite(MainActivity activity, String value) {
        if (value.startsWith("//")) {
            value = "https:" + value;
        } else if (!URI_SCHEME.matcher(value).find() || HOST_WITH_PORT.matcher(value).matches()) {
            value = "https://" + value;
        }
        try {
            URI url = new URI(value);
            String scheme = url.getScheme().toLowerCase(Locale.ROOT);
            if ((!scheme.equals("https") && !scheme.equals("http")) || url.getHost() == null
                    || url.getRawUserInfo() != null || url.getPort() > 65535) {
                return "Enter a valid HTTP or HTTPS web address.";
            }
            Intent open = new Intent(Intent.ACTION_VIEW, Uri.parse(url.toASCIIString()).normalizeScheme())
                    .addCategory(Intent.CATEGORY_BROWSABLE);
            return launch(activity, open) ? "Opening " + url.getHost() + "."
                    : "I couldn’t find an app to open that web address.";
        } catch (URISyntaxException invalidUrl) {
            return "Enter a valid HTTP or HTTPS web address.";
        }
    }

    private static String setBrightness(MainActivity activity, int percent) {
        if (percent < 1 || percent > 100) return "Choose a brightness from 1 to 100 percent.";
        Window window = activity.getWindow();
        WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.screenBrightness = percent / 100f;
        window.setAttributes(attributes);
        return "Pico’s brightness is set to " + percent + "%.";
    }

    private static String setTheme(MainActivity activity, String name) {
        int color;
        try {
            color = accentColor(name.toLowerCase(Locale.ROOT));
        } catch (IllegalArgumentException invalidColor) {
            return "Choose a color name or a hex color such as #37B87C.";
        }
        activity.applyAccent(color);
        return "Pico’s accent color is now " + name + ".";
    }

    private static int accentColor(String value) {
        if (value.matches("#[0-9a-f]{3}")) {
            value = "#" + value.substring(1).replaceAll("(.)", "$1$1");
        } else if (value.matches("[0-9a-f]{6}")) {
            value = "#" + value;
        }
        switch (value) {
            case "brown": return 0xffa52a2a;
            case "coral": return 0xffff7f50;
            case "gold": return 0xffffd700;
            case "indigo": return 0xff4b0082;
            case "orange": return 0xffffa500;
            case "pink": return 0xffffc0cb;
            case "violet": return 0xffee82ee;
            default:
                return Color.parseColor(value) | 0xff000000;
        }
    }

    static Intent musicIntent(String query){
        return new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                .putExtra(SearchManager.QUERY, query);
    }
    static DeviceStep.Outcome musicRequest(android.content.Context activity, JSONObject args,String launchTarget) {
        String query=args.optString("query").trim(), app=args.optString("app",launchTarget).trim();
        if (query.isEmpty()) return DeviceStep.Outcome.fail("Which song, artist, or genre would you like?");
        Intent play=musicIntent(query);
        if (app.isEmpty()){
            String preferred=OperatorApps.mediaPackage(activity);
            if(!preferred.isEmpty()){
                app=OperatorApps.title(activity,preferred);
                play.setPackage(preferred);
            }
        }else{
            java.util.List<DeviceActions.Match> matches=DeviceActions.matches(activity.getPackageManager(),new AppRequest(app,false));
            if(matches.size()!=1 || matches.get(0).score>=AppRequest.SUGGEST)
                return DeviceStep.Outcome.fail("Couldn’t identify a single installed app named "+app+".");
            play.setPackage(matches.get(0).component.getPackageName());
        }
        String target=app.isEmpty()?"your music app":app;
        return launch(activity, play) ? DeviceStep.Outcome.done("Requested “"+query+"” in "+target+". Playback unverified.")
                : DeviceStep.Outcome.fail("Couldn’t start a music search in "+target+".");
    }

    static DeviceStep.Outcome reels(android.content.Context activity){
        Intent open=new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.instagram.com/reels/"))
                .setPackage("com.instagram.android").addCategory(Intent.CATEGORY_BROWSABLE);
        return launch(activity,open)?DeviceStep.Outcome.done("Requested Instagram Reels. Playback unverified."):
                DeviceStep.Outcome.fail("Instagram could not open the Reels link.");
    }

    static DeviceStep.Outcome controlMusic(android.content.Context activity, String action) {
        int key;
        String command;
        switch (action) {
            case "pause": key = KeyEvent.KEYCODE_MEDIA_PAUSE; command = "pause"; break;
            case "resume": key = KeyEvent.KEYCODE_MEDIA_PLAY; command = "resume playback"; break;
            case "next":
            case "skip": key = KeyEvent.KEYCODE_MEDIA_NEXT; command = "skip to the next track"; break;
            case "previous": key = KeyEvent.KEYCODE_MEDIA_PREVIOUS; command = "go to the previous track"; break;
            default: return DeviceStep.Outcome.fail("Choose pause, resume, next, skip, or previous.");
        }
        AudioManager audio = activity.getSystemService(AudioManager.class);
        if (audio == null) return DeviceStep.Outcome.fail("Media controls are unavailable on this device.");
        long now = SystemClock.uptimeMillis();
        try {
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, key, 0));
            audio.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, key, 0));
            return DeviceStep.Outcome.done("Sent Android a request to " + command + ".");
        } catch (SecurityException unavailable) {
            return DeviceStep.Outcome.fail("Android blocked the media control.");
        }
    }

    private static String toggleSetting(MainActivity activity, JSONObject args) {
        String setting = args.optString("setting");
        String state = args.optString("state");
        if (!state.equals("on") && !state.equals("off")) return "Choose on or off for that setting.";
        String primary;
        String fallback;
        switch (setting) {
            case "wifi":
                setting = "Wi-Fi";
                primary = Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_WIFI : Settings.ACTION_WIFI_SETTINGS;
                fallback = Settings.ACTION_WIFI_SETTINGS;
                break;
            case "bluetooth":
                setting = "Bluetooth";
                primary = Settings.ACTION_BLUETOOTH_SETTINGS;
                fallback = Settings.ACTION_WIRELESS_SETTINGS;
                break;
            case "airplane mode":
                primary = Settings.ACTION_AIRPLANE_MODE_SETTINGS;
                fallback = Settings.ACTION_WIRELESS_SETTINGS;
                break;
            case "do not disturb":
                setting = "Do Not Disturb";
                primary = "android.settings.ZEN_MODE_SETTINGS";
                fallback = Settings.ACTION_SOUND_SETTINGS;
                break;
            case "dark mode":
                primary = Settings.ACTION_DISPLAY_SETTINGS;
                fallback = Settings.ACTION_SETTINGS;
                break;
            case "flashlight":
                PhoneTools.execute(activity, "toggle_flashlight", args);
                return null;
            default:
                return "That setting isn’t available.";
        }
        boolean opened = launch(activity, new Intent(primary))
                || (!fallback.equals(primary) && launch(activity, new Intent(fallback)));
        return opened ? "Turn " + setting + " " + state + " in Android Settings."
                : "I couldn’t open the Android controls for " + setting + ".";
    }

    private static String adjustSetting(MainActivity activity, JSONObject args) {
        String direction = args.optString("direction");
        if (!direction.equals("up") && !direction.equals("down")) return "Choose up or down for that setting.";
        int step = args.optInt("step", 20);
        if (step < 0) return "Choose a nonnegative step in percentage points.";
        long change = direction.equals("up") ? step : -(long) step;
        switch (args.optString("setting")) {
            case "brightness":
                float brightness = activity.getWindow().getAttributes().screenBrightness;
                if (brightness < 0) {
                    int systemBrightness = Settings.System.getInt(activity.getContentResolver(),
                            Settings.System.SCREEN_BRIGHTNESS, -1);
                    if (systemBrightness < 0) return "Choose a specific Pico brightness from 1 to 100 percent.";
                    brightness = systemBrightness / 255f;
                }
                return setBrightness(activity, adjustedPercent(brightness * 100, change, 1));
            case "volume":
                return adjustVolume(activity, change);
            default:
                return "Choose volume or brightness.";
        }
    }

    private static String adjustVolume(MainActivity activity, long change) {
        AudioManager audio = activity.getSystemService(AudioManager.class);
        if (audio == null || audio.isVolumeFixed()) return "Media volume can’t be changed on this device.";
        int stream = AudioManager.STREAM_MUSIC;
        int min = Build.VERSION.SDK_INT >= 28 ? audio.getStreamMinVolume(stream) : 0;
        int max = audio.getStreamMaxVolume(stream);
        if (max <= min) return "Media volume can’t be changed on this device.";
        double current = 100.0 * (audio.getStreamVolume(stream) - min) / (max - min);
        int percent = adjustedPercent(current, change, 0);
        PhoneTools.execute(activity, "set_volume", new JSONObject(Collections.singletonMap("percent", percent)));
        return null;
    }

    private static int adjustedPercent(double current, long change, int minimum) {
        return (int) Math.round(Math.max(minimum, Math.min(100, current + change)));
    }

    private static boolean launch(android.content.Context activity, Intent intent) {
        try {
            if(!(activity instanceof android.app.Activity))intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }
}
