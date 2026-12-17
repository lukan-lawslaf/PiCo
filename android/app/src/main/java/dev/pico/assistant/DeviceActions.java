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
import java.util.Date;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import android.app.AlertDialog;

/** Android integrations called only after routing and validation. */
public final class DeviceActions {
    private DeviceActions() {}

    static String time(Activity activity) {
        return "It's " + DateFormat.getTimeFormat(activity).format(new Date()) + ".";
    }

    static String date() {
        return "Today is " + LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)) + ".";
    }

    static String dismissAlarm(Activity activity, CancelRequest request) {
        if (request.target != CancelRequest.Target.SHOW_ALARMS) {
            Intent dismiss = new Intent(AlarmClock.ACTION_DISMISS_ALARM);
            String target = "an alarm";
            if (request.time != null) {
                int hour = request.time.getHour();
                dismiss.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_TIME)
                        .putExtra(AlarmClock.EXTRA_HOUR, hour)
                        .putExtra(AlarmClock.EXTRA_MINUTES, request.time.getMinute())
                        .putExtra(AlarmClock.EXTRA_IS_PM, hour >= 12);
                target = "the " + displayTime(activity, request.time) + " alarm";
            } else if (request.target == CancelRequest.Target.NEXT_ALARM) {
                dismiss.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT);
                target = "the next alarm";
            }
            // Clock owns the alarms. With no filters it can offer a choice.
            // A successful launch doesn't tell us whether any alarm matched.
            if (launch(activity, dismiss)) return "Asked Clock to dismiss " + target + ".";
        }
        return showAlarms(activity);
    }

    static String showAlarms(Activity activity) {
        return launch(activity, new Intent(AlarmClock.ACTION_SHOW_ALARMS))
                ? "Choose an alarm in Clock to turn it off or delete it."
                : "Open Clock to manage your alarms.";
    }

    private static String displayTime(Activity activity, LocalTime time) {
        String pattern = DateFormat.is24HourFormat(activity) ? "HH:mm" : "h:mm a";
        return time.format(DateTimeFormatter.ofPattern(pattern));
    }

    static String openAlarm(Activity activity, LocalTime time) {
        Intent alarm = new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, time.getHour())
                .putExtra(AlarmClock.EXTRA_MINUTES, time.getMinute())
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false);
        String displayed = displayTime(activity, time);
        return launch(activity, alarm) ? "Check the " + displayed + " alarm in Clock."
                : "I couldn't open Clock to set that alarm.";
    }

    static final class Match {
        final ComponentName component;
        final String label;
        final int score;
        Match(ComponentName component, String label, int score) {
            this.component=component;
            this.label=label;
            this.score=score;
        }
    }

    @SuppressWarnings("deprecation")
    static List<Match> matches(PackageManager packages, AppRequest request) {
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Map<ComponentName, Match> found = new LinkedHashMap<>();
        for (ResolveInfo candidate : packages.queryIntentActivities(launcher, 0)) {
            ActivityInfo info = candidate.activityInfo;
            if (info == null || !info.exported || !info.enabled) continue;
            CharSequence title = candidate.loadLabel(packages);
            if (title == null) continue;
            String label = title.toString().trim();
            int score = request.score(label, info.packageName);
            if (score >= AppRequest.SUGGEST && info.applicationInfo != null) {
                // Some launchers display the application's name instead of the activity's.
                String alt = packages.getApplicationLabel(info.applicationInfo).toString();
                int altScore = request.score(alt, info.packageName);
                if (altScore < score) score = Math.max(altScore, AppRequest.SUGGEST);
            }
            if (score == AppRequest.NONE) continue;
            ComponentName id = new ComponentName(info.packageName, info.name);
            found.put(id, new Match(id, label, score));
        }
        List<Match> choices = new ArrayList<>(found.values());
        choices.sort(Comparator.comparingInt((Match m) -> m.score).thenComparing(m -> m.label));
        if (!choices.isEmpty() && choices.get(0).score < AppRequest.SUGGEST) {
            int best = choices.get(0).score;
            choices.removeIf(m -> m.score != best);
        }
        return choices;
    }

    static String takePhoto(Activity activity) {
        return launch(activity,new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                ? "Camera opened. Tap the shutter to take your photo." : "I couldn't open a camera.";
    }

    static String openApp(MainActivity activity, AppRequest request) {
        boolean camera = request.name.equalsIgnoreCase("Camera") || request.name.equalsIgnoreCase("the camera");
        if (camera && !request.extraAction && launch(activity, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))) {
            return "Opening Camera.";
        }
        List<Match> choices = matches(activity.getPackageManager(), request);
        if (choices.isEmpty()) {
            return camera ? "I couldn't find a Camera app." : "I couldn't find an app named " + request.name + ".";
        }
        Match first = choices.get(0);
        if (choices.size()==1 && first.score < AppRequest.SUGGEST && !request.extraAction) {
            return openMatch(activity, first);
        }
        String[] labels = new String[choices.size()];
        for (int i=0; i<labels.length; i++) {
            Match item = choices.get(i);
            boolean duplicate=false;
            for (Match other : choices) {
                if (other!=item && item.label.equalsIgnoreCase(other.label)) duplicate=true;
            }
            labels[i] = duplicate ? item.label + " (" + item.component.getPackageName() + ")" : item.label;
        }
        String explanation = request.extraAction
                ? "I can open the app. You’ll need to finish the next step yourself."
                : "Which app did you mean?";
        new AlertDialog.Builder(activity)
                .setTitle(request.extraAction ? "Open app only?" : "Choose an app")
                .setItems(labels, (dialog, position) ->
                        activity.reply(openMatch(activity, choices.get(position))))
                .setNegativeButton("Cancel", null)
                .show();
        return explanation;
    }

    private static String openMatch(Activity activity, Match match) {
        return launch(activity, Intent.makeMainActivity(match.component))
                ? "Opening " + match.label + "." : "I couldn't open " + match.label + ".";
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
