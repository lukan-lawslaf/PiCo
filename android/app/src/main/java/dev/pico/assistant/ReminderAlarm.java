package dev.pico.assistant;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

/** Holds one inexact system alarm for all pending reminders in the local database. */
public final class ReminderAlarm extends BroadcastReceiver {
    private static final String ACTION = "dev.pico.assistant.REMINDERS_DUE";
    private static final String CHANNEL = "pico_reminders";
    private static final int ALARM_ID = 104;
    private static final int NOTIFICATION_ID = 105;

    static boolean hasPermission(Context context) {
        return Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(
                Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean notificationsEnabled(Context context) {
        if (!hasPermission(context)) return false;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
                CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH));
        return manager.areNotificationsEnabled()
                && manager.getNotificationChannel(CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static void schedule(Context context, StorageDb db, long after) {
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        PendingIntent operation = PendingIntent.getBroadcast(context, ALARM_ID,
                new Intent(context, ReminderAlarm.class).setAction(ACTION), PendingIntent.FLAG_IMMUTABLE);
        long next = db.nextReminder(after);
        if (next == 0) {
            alarms.cancel(operation);
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, operation);
        }
    }

    static void reconcile(Context context) {
        StorageDb db = StorageDb.get(context);
        long now = System.currentTimeMillis();
        boolean enabled = notificationsEnabled(context);
        if (enabled) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            for (StorageDb.Entry entry : db.dueReminders(now)) {
                notify(context, manager, entry);
                db.deleteReminder(entry.id);
            }
        }
        schedule(context, db, now);
    }

    private static void notify(Context context, NotificationManager manager, StorageDb.Entry entry) {
        PendingIntent open = PendingIntent.getActivity(context, NOTIFICATION_ID,
                new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        manager.notify(Long.toString(entry.id), NOTIFICATION_ID,
                new Notification.Builder(context, CHANNEL)
                        .setSmallIcon(R.drawable.wave)
                        .setContentTitle("Pico reminder")
                        .setContentText(entry.text)
                        .setStyle(new Notification.BigTextStyle().bigText(entry.text))
                        .setContentIntent(open)
                        .setCategory(Notification.CATEGORY_REMINDER)
                        .setVisibility(Notification.VISIBILITY_PRIVATE)
                        .setAutoCancel(true)
                        .build());
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (!ACTION.equals(intent.getAction()) && !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        Context app = context.getApplicationContext();
        PendingResult result = goAsync();
        StorageTools.WORK.execute(() -> {
            try {
                reconcile(app);
            } catch (RuntimeException error) {
                Log.w("PicoReminders", "Could not deliver or reschedule reminders", error);
            } finally {
                result.finish();
            }
        });
    }
}
