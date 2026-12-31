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
        Intent alarm = alarmIntent(time);
        String displayed = displayTime(activity, time);
        return launch(activity, alarm) ? "Check the " + displayed + " alarm in Clock."
                : "I couldn't open Clock to set that alarm.";
    }

    static Intent alarmIntent(LocalTime time) {
        return new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, time.getHour())
                .putExtra(AlarmClock.EXTRA_MINUTES, time.getMinute())
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false);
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
        Map<String, Match> found = new LinkedHashMap<>();
        Map<String,String> canonical=OperatorApps.labels();
        for (ResolveInfo candidate : packages.queryIntentActivities(launcher, 0)) {
            ActivityInfo info = candidate.activityInfo;
            if (info == null || !info.exported || !info.enabled) continue;
            CharSequence title = candidate.loadLabel(packages);
            if (title == null) continue;
            String label = title.toString().trim();
            int score = request.score(label, info.packageName);
            String known=canonical.get(info.packageName);
            if(known!=null && known.equalsIgnoreCase(request.name.trim()))score=0;
            if (score >= AppRequest.SUGGEST && info.applicationInfo != null) {
                // Some launchers display the application's name instead of the activity's.
                String alt = packages.getApplicationLabel(info.applicationInfo).toString();
                int altScore = request.score(alt, info.packageName);
                if (altScore < score) score = Math.max(altScore, AppRequest.SUGGEST);
            }
            if (score == AppRequest.NONE) continue;
            ComponentName id = new ComponentName(info.packageName, info.name);
            Match previous=found.get(info.packageName);
            if(previous==null || score<previous.score)
                found.put(info.packageName,new Match(id,label,score));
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

    static DeviceStep.Outcome launchNamed(android.content.Context activity,String name){
        DeviceStep.Outcome outcome=launchUnique(activity,name);
        return outcome==null?DeviceStep.Outcome.fail("Could not identify one installed app named "+name+"."):outcome;
    }
    // Null leaves ambiguous targets for the activity's app chooser.
    static DeviceStep.Outcome launchUnique(android.content.Context activity,String name){
        List<Match> choices=matches(activity.getPackageManager(),new AppRequest(name,false));
        if(choices.size()!=1 || choices.get(0).score>=AppRequest.SUGGEST)return null;
        Match target=choices.get(0);
        return launch(activity,Intent.makeMainActivity(target.component))
                ?DeviceStep.Outcome.launched(target.component.getPackageName(),"Requested "+target.label+". Its screen has not been verified.")
                :DeviceStep.Outcome.fail("Android could not open "+target.label+".");
    }

    // Both destinations must resolve before the first launch. Never cover a picker with the second app.
    static void musicThenApp(android.content.Context context,ToolCall[] steps,
            java.util.function.BooleanSupplier active,java.util.function.Consumer<DeviceStep.Outcome[]> done){
        DeviceStep.Outcome skipped=DeviceStep.Outcome.fail("Skipped the second launch.");
        DeviceStep.Outcome[] results={DeviceStep.Outcome.fail("No music request sent."),skipped};
        if(!DeviceStep.musicThenApp(steps) || !active.getAsBoolean()){done.accept(results);return;}
        PackageManager pm=context.getPackageManager();
        List<Match> player=matches(pm,new AppRequest(steps[0].args.optString("app"),false));
        List<Match> next=matches(pm,new AppRequest(steps[1].args.optString("app"),false));
        if(player.size()!=1 || player.get(0).score>=AppRequest.SUGGEST){
            results[0]=DeviceStep.Outcome.fail("Couldn’t identify one installed music app for this request.");
            done.accept(results);return;
        }
        String pkg=player.get(0).component.getPackageName();
        if(next.size()!=1 || next.get(0).score>=AppRequest.SUGGEST || pkg.equals(next.get(0).component.getPackageName())){
            results[1]=DeviceStep.Outcome.fail("Couldn’t identify a distinct installed app for the second launch.");
            done.accept(results);return;
        }
        String query=steps[0].args.optString("query").trim();
        if(pkg.equals(OperatorApps.playerPackage(context,steps[0]))){
            Match destination=next.get(0);
            PhoneOperator.play(context,pkg,query,active,outcome->{
                results[0]=outcome;
                if(outcome.ok && active.getAsBoolean() && !context.getSystemService(android.app.KeyguardManager.class).isDeviceLocked()){
                    results[1]=launch(context,Intent.makeMainActivity(destination.component))
                            ?DeviceStep.Outcome.launched(destination.component.getPackageName(),"Requested "+destination.label+".")
                            :DeviceStep.Outcome.fail("Android could not open "+destination.label+".");
                }
                done.accept(results);
            });
            return;
        }
        Intent play=ExtraControls.musicIntent(query).setPackage(pkg);
        List<ResolveInfo> targets=pm.queryIntentActivities(play,PackageManager.MATCH_DEFAULT_ONLY);
        if(query.isEmpty() || targets.size()!=1 || targets.get(0).activityInfo==null || !targets.get(0).activityInfo.exported){
            results[0]=DeviceStep.Outcome.fail(player.get(0).label+" has no unique playback handler. No apps opened.");
            done.accept(results);return;
        }
        ActivityInfo handler=targets.get(0).activityInfo;
        play.setComponent(new ComponentName(pkg,handler.name));
        Match app=next.get(0);
        if(!launch(context,play)){done.accept(results);return;}
        results[0]=DeviceStep.Outcome.done("Requested “"+query+"” in "+player.get(0).label+". Playback unverified.");
        // Starting two activities in one main-loop tick can leave the player uncreated.
        // Wait for a permitted focus observation or a bounded cold start grace period.
        android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
        ui.postDelayed(new Runnable(){
            int remaining=8;
            @Override public void run(){
                if(active.getAsBoolean() && !context.getSystemService(android.app.KeyguardManager.class).isDeviceLocked()){
                    if(remaining-->0 && PhoneOperator.verifyFocus(pkg).isEmpty()){ui.postDelayed(this,200);return;}
                    results[1]=launch(context,Intent.makeMainActivity(app.component))
                            ?DeviceStep.Outcome.launched(app.component.getPackageName(),"Requested "+app.label+". Its screen has not been verified.")
                            :DeviceStep.Outcome.fail("Android could not open "+app.label+".");
                }
                done.accept(results);
            }
        },500);
    }

    private static String openMatch(Activity activity, Match match) {
        return launch(activity, Intent.makeMainActivity(match.component))
                ? "Opening " + match.label + "." : "I couldn't open " + match.label + ".";
    }

    static boolean launch(android.content.Context activity, Intent intent) {
        try {
            if(!(activity instanceof Activity))intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }
}
