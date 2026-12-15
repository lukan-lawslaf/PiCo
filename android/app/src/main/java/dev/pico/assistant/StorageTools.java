package dev.pico.assistant;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.CalendarContract;
import android.util.Log;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.json.JSONObject;

final class StorageTools {
    static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private static final int NOTIFICATION_REQUEST = 103;
    private static final WeakHashMap<MainActivity, ReminderRequest> PERMISSIONS = new WeakHashMap<>();
    private static final String TAG = "PicoStorage";

    private StorageTools() {}

    static void execute(MainActivity activity, String name, JSONObject args) {
        String text = argument(args, "text");
        String query = argument(args, "query");
        switch (name) {
            case "create_note":
                if (text.isEmpty()) activity.reply("What should the note say?");
                else save(activity, StorageDb.NOTE, text);
                break;
            case "search_notes":
                if (query.isEmpty()) activity.reply("What should I search for in your notes?");
                else search(activity, StorageDb.NOTE, query);
                break;
            case "remember":
                if (text.isEmpty()) activity.reply("What should I remember?");
                else save(activity, StorageDb.MEMORY, text);
                break;
            case "recall":
                if (query.isEmpty()) activity.reply("What should I recall?");
                else search(activity, StorageDb.MEMORY, query);
                break;
            case "forget":
                if (query.isEmpty()) activity.reply("Which saved memory should I forget?");
                else forget(activity, query);
                break;
            case "set_reminder":
            case "create_event":
                timed(activity, name, text, argument(args, "when"));
                break;
            default:
                activity.reply("That local tool is unavailable.");
        }
    }

    private static String argument(JSONObject args, String key) {
        Object value = args == null ? null : args.opt(key);
        return value instanceof String ? ((String) value).trim() : "";
    }

    private static void save(MainActivity activity, int kind, String text) {
        access(activity, db -> {
            if (kind == StorageDb.MEMORY && !db.findEntries(kind, text, true).isEmpty()) {
                reply(activity, "That memory is already saved.");
                return;
            }
            db.addEntry(kind, text);
            reply(activity, kind == StorageDb.NOTE ? "Note saved on this device." : "Memory saved on this device.");
        });
    }

    private static void search(MainActivity activity, int kind, String query) {
        access(activity, db -> {
            List<StorageDb.Entry> matches = db.findEntries(kind, query, false);
            String type = kind == StorageDb.NOTE ? "notes" : "memories";
            if (matches.isEmpty()) {
                reply(activity, "No " + type + " matched “" + query + "”.");
            } else {
                reply(activity, "Matching " + type + ":\n" + results(matches));
            }
        });
    }

    private static void forget(MainActivity activity, String query) {
        access(activity, db -> {
            List<StorageDb.Entry> matches = db.findEntries(StorageDb.MEMORY, query, true);
            if (matches.isEmpty()) matches = db.findEntries(StorageDb.MEMORY, query, false);
            if (matches.isEmpty()) {
                reply(activity, "No saved memory matched “" + query + "”.");
            } else if (matches.size() == 1) {
                StorageDb.Entry entry = matches.get(0);
                withActivity(activity, () -> confirmForget(activity, entry));
            } else {
                reply(activity, "Several memories match. Say “forget” followed by the exact memory text.\n"
                        + results(matches));
            }
        });
    }

    private static String results(List<StorageDb.Entry> entries) {
        StringBuilder result = new StringBuilder();
        int count = Math.min(entries.size(), StorageDb.MATCH_LIMIT);
        for (int i = 0; i < count; i++) {
            if (i > 0) result.append('\n');
            if (count > 1) result.append(i + 1).append(". ");
            result.append(entries.get(i).text);
        }
        if (entries.size() > count) result.append("\nUse a more specific search for more matches.");
        return result.toString();
    }

    private static void confirmForget(MainActivity activity, StorageDb.Entry entry) {
        new AlertDialog.Builder(activity)
                .setTitle("Forget this memory?")
                .setMessage(entry.text)
                .setNegativeButton("Keep", null)
                .setPositiveButton("Forget", (dialog, button) -> access(activity, db -> {
                    boolean deleted = db.deleteMemory(entry.id);
                    reply(activity, deleted ? "Memory deleted." : "That memory is already gone.");
                }))
                .show();
    }

    private static void timed(MainActivity activity, String tool, String text, String when) {
        boolean reminder = "set_reminder".equals(tool);
        if (text.isEmpty()) {
            activity.reply(reminder ? "What should I remind you about? Include the time."
                    : "What is the event called? Include the start time.");
            return;
        }
        ZonedDateTime time = LocalWhen.parse(when, ZonedDateTime.now());
        if (time == null) {
            activity.reply(reminder ? "Give me a future time, like “in 5 minutes” or “tomorrow at 7 PM”."
                    : "Give me a future start time, like “tomorrow at 7 PM” or “2027-01-05T19:00”.");
            return;
        }
        if (reminder) prepareReminder(activity, new ReminderRequest(text, time));
        else openCalendar(activity, text, time);
    }

    private static void openCalendar(MainActivity activity, String text, ZonedDateTime start) {
        Intent draft = new Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, text)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start.toInstant().toEpochMilli())
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start.plusHours(1).toInstant().toEpochMilli());
        try {
            activity.startActivity(draft);
            activity.reply("Calendar draft opened for " + LocalWhen.display(start) + ". Tap Save in Calendar.");
        } catch (ActivityNotFoundException | SecurityException error) {
            activity.reply("I couldn’t open an event draft. Check that a calendar app is installed and enabled.");
        }
    }

    private static void prepareReminder(MainActivity activity, ReminderRequest request) {
        if (!ReminderAlarm.hasPermission(activity)) {
            if (PERMISSIONS.containsKey(activity)) {
                activity.reply("Allow notifications to finish setting the first reminder.");
                return;
            }
            PERMISSIONS.put(activity, request);
            activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_REQUEST);
            return;
        }
        scheduleReminder(activity, request);
    }

    static void onRequestPermissionsResult(MainActivity activity, int code, int[] grants) {
        if (code != NOTIFICATION_REQUEST) return;
        ReminderRequest request = PERMISSIONS.remove(activity);
        if (request == null) return;
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
            scheduleReminder(activity, request);
        } else {
            activity.reply("Allow Pico notifications in Android settings, then ask me to set the reminder again.");
        }
    }

    static void onResume(MainActivity activity) {
        Context context = activity.getApplicationContext();
        WORK.execute(() -> {
            try {
                ReminderAlarm.reconcile(context);
            } catch (RuntimeException error) {
                Log.w(TAG, "Could not restore reminders", error);
            }
        });
    }

    private static void scheduleReminder(MainActivity activity, ReminderRequest request) {
        Context context = activity.getApplicationContext();
        access(activity, db -> {
            if (!ReminderAlarm.notificationsEnabled(context)) {
                reply(activity, "Enable Pico reminders in Android notification settings, then ask again.");
                return;
            }
            long dueAt = request.time.toInstant().toEpochMilli();
            if (dueAt <= System.currentTimeMillis()) {
                reply(activity, "That reminder time has passed. Give me a new time.");
                return;
            }
            long id = db.addReminder(request.text, dueAt);
            try {
                ReminderAlarm.schedule(context, db, 0);
            } catch (RuntimeException unavailable) {
                db.deleteReminder(id);
                Log.w(TAG, "Could not schedule reminder", unavailable);
                reply(activity, "Android couldn’t schedule this reminder. Try again.");
                return;
            }
            reply(activity, "Reminder set for " + LocalWhen.display(request.time)
                    + ". Android may deliver it late.");
        });
    }

    private static void access(MainActivity activity, Consumer<StorageDb> action) {
        Context context = activity.getApplicationContext();
        WORK.execute(() -> {
            try {
                action.accept(StorageDb.get(context));
            } catch (RuntimeException error) {
                Log.w(TAG, "Local toolkit operation failed", error);
                reply(activity, "Pico couldn’t access local storage. Try again.");
            }
        });
    }

    private static void reply(MainActivity activity, String message) {
        withActivity(activity, () -> activity.reply(message));
    }

    private static void withActivity(MainActivity activity, Runnable action) {
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) action.run();
        });
    }

    private static final class ReminderRequest {
        final String text;
        final ZonedDateTime time;

        ReminderRequest(String text, ZonedDateTime time) {
            this.text = text;
            this.time = time;
        }
    }
}
