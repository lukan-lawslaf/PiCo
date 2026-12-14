package dev.pico.assistant;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.text.format.DateFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Handles explicit local questions and Android actions before model inference. */
public final class DeviceActions {
    private static final String PLEASE = "(?:please,?\\s+)?";
    private static final String POLITE_REQUEST = PLEASE + "(?:(?:can|could|would|will)\\s+you\\s+"
            + PLEASE + ")?";
    private static final Pattern ALARM = english(POLITE_REQUEST
            + "set\\s+(?:me\\s+)?(?:an?\\s+)?alarm(?:\\s+(?:for|at)\\s+(.+?))?"
            + "(?:,?\\s+please)?[.!?]?");
    private static final List<String> HOUR_WORDS = Arrays.asList(
            "zero", "one", "two", "three", "four", "five", "six", "seven",
            "eight", "nine", "ten", "eleven", "twelve");
    private static final Pattern ALARM_TIME = english("([0-9]{1,2}|" + String.join("|", HOUR_WORDS)
            + ")(?::([0-9]{2}))?(?:\\s*([ap])\\.?\\s*m\\.?)?");
    private static final Pattern OPEN = english(POLITE_REQUEST + "open\\s+(.+)");
    private static final Pattern OPEN_SUFFIX = english("(?:,?\\s+please[.!?]?|[.!?])$");
    private static final Pattern TIME = english(PLEASE
            + "(?:what time is it|what(?:['’]s| is) the time|tell me the time)(?:\\s+(?:right\\s+)?now)?[.!?]?");
    private static final Pattern DATE = english(PLEASE
            + "(?:what day(?: of the week)? is it(?: today)?|what(?:['’]s| is) (?:the date(?: today)?|today['’]s date)"
            + "|tell me (?:the date|today['’]s date))[.!?]?");

    private DeviceActions() {}

    /** Returns a reply for a device command, or null for other input. */
    public static String handle(Activity activity, String command) {
        if (command == null) {
            return null;
        }
        String text = command.trim();
        if (TIME.matcher(text).matches()) {
            return "It's " + DateFormat.getTimeFormat(activity).format(new Date()) + ".";
        }
        if (DATE.matcher(text).matches()) {
            return "Today is " + LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) + ".";
        }
        Matcher alarm = ALARM.matcher(text);
        if (alarm.matches()) {
            LocalTime time = alarmTime(alarm.group(1));
            return time == null ? "Include AM or PM, like “Set an alarm for 7 AM”." : openAlarm(activity, time);
        }
        Matcher open = OPEN.matcher(text);
        return open.matches() ? openApp(activity, open.group(1)) : null;
    }

    private static Pattern english(String expression) {
        return Pattern.compile(expression, Pattern.CASE_INSENSITIVE);
    }

    private static LocalTime alarmTime(String text) {
        if (text == null) {
            return null;
        }
        if (text.equalsIgnoreCase("noon")) {
            return LocalTime.NOON;
        }
        if (text.equalsIgnoreCase("midnight")) {
            return LocalTime.MIDNIGHT;
        }
        Matcher match = ALARM_TIME.matcher(text);
        if (!match.matches()) {
            return null;
        }
        String hours = match.group(1);
        boolean numeric = Character.isDigit(hours.charAt(0));
        int hour = numeric ? Integer.parseInt(hours) : HOUR_WORDS.indexOf(hours.toLowerCase(Locale.ROOT));
        String minutes = match.group(2);
        int minute = minutes == null ? 0 : Integer.parseInt(minutes);
        String meridiem = match.group(3);
        if (hour > 23 || minute > 59) {
            return null;
        }
        if (meridiem != null) {
            if (hour == 0 || hour > 12) {
                return null;
            }
            hour = hour % 12 + (meridiem.equalsIgnoreCase("p") ? 12 : 0);
        } else if (!numeric || minutes == null || (hour <= 12 && !hours.startsWith("0"))) {
            // An unqualified 7:30 can mean either morning or evening.
            return null;
        }
        return LocalTime.of(hour, minute);
    }

    private static String openAlarm(Activity activity, LocalTime time) {
        Intent alarm = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, time.getHour())
                .putExtra(AlarmClock.EXTRA_MINUTES, time.getMinute())
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false);
        String pattern = DateFormat.is24HourFormat(activity) ? "HH:mm" : "h:mm a";
        String displayed = time.format(DateTimeFormatter.ofPattern(pattern));
        return launch(activity, alarm) ? "Check the " + displayed + " alarm in Clock."
                : "I couldn't open Clock to set that alarm.";
    }

    @SuppressWarnings("deprecation") // The int flags overload also works on Android 8.
    private static String openApp(Activity activity, String label) {
        // Prefer the exact launcher label, including its punctuation.
        String bare = OPEN_SUFFIX.matcher(label).replaceFirst("").trim();
        boolean camera = bare.equalsIgnoreCase("Camera") || bare.equalsIgnoreCase("the camera");
        if (camera && launch(activity, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) {
            return "Opening Camera.";
        }

        PackageManager packages = activity.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<ComponentName> exact = new HashSet<>();
        Set<ComponentName> withoutPunctuation = new HashSet<>();
        for (ResolveInfo candidate : packages.queryIntentActivities(launcher, 0)) {
            ActivityInfo info = candidate.activityInfo;
            if (info == null || !info.exported) {
                continue;
            }
            CharSequence name = candidate.loadLabel(packages);
            if (name == null) {
                continue;
            }
            String launcherLabel = name.toString();
            if (label.equalsIgnoreCase(launcherLabel)) {
                exact.add(new ComponentName(info.packageName, info.name));
            } else if (bare.equalsIgnoreCase(launcherLabel) || (camera && "Camera".equalsIgnoreCase(launcherLabel))) {
                withoutPunctuation.add(new ComponentName(info.packageName, info.name));
            }
        }
        Set<ComponentName> matches = exact.isEmpty() ? withoutPunctuation : exact;
        if (matches.isEmpty()) {
            return camera ? "I couldn't find a Camera app." : "I couldn't find an app named " + bare + ".";
        }
        if (matches.size() > 1) {
            return "More than one app is named " + bare + ". Open the one you want from the home screen.";
        }
        return launch(activity, Intent.makeMainActivity(matches.iterator().next())) ? "Opening " + bare + "."
                : "I couldn't open " + bare + ".";
    }

    private static boolean launch(Activity activity, Intent intent) {
        try {
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }
}
