package dev.pico.assistant;

import android.app.*;
import android.content.*;
import android.os.SystemClock;
import android.provider.Settings;

/** A single monotonic countdown. Receiver and foreground tick run on the main thread. */
public final class TimerAlarm extends BroadcastReceiver {
    static final String CHANNEL = "timer_expiry";
    static final int ID = 101;
    static MainActivity visible;

    private static SharedPreferences state(Context c) {
        return c.getSharedPreferences("timer", Context.MODE_PRIVATE);
    }

    private static int boot(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    static long deadline(Context c) {
        SharedPreferences p = state(c);
        return p.getInt("boot", -2) == boot(c) ? p.getLong("end", 0) : 0;
    }

    private static PendingIntent broadcast(Context c) {
        return PendingIntent.getBroadcast(c, ID, new Intent(c, TimerAlarm.class),
                PendingIntent.FLAG_IMMUTABLE);
    }

    static void start(Context c, int seconds) {
        long end = SystemClock.elapsedRealtime() + 1000L * seconds;
        c.getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Timer alerts", NotificationManager.IMPORTANCE_HIGH));
        c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP, end, broadcast(c));
        state(c).edit().clear().putLong("end", end).putInt("boot", boot(c))
                .putInt("seconds", seconds).apply();
    }

    static int duration(Context c) { return state(c).getInt("seconds", 0); }

    static void cancel(Context c) {
        c.getSystemService(AlarmManager.class).cancel(broadcast(c));
        state(c).edit().clear().apply();
    }

    static boolean consumeAlert(Context c) {
        if (!state(c).getBoolean("finished", false)) return false;
        state(c).edit().remove("finished").apply();
        c.getSystemService(NotificationManager.class).cancel(ID);
        return true;
    }

    @Override public void onReceive(Context c, Intent intent) {
        long end = deadline(c);
        if (end == 0 || end > SystemClock.elapsedRealtime()) return;
        cancel(c);
        if (visible != null) {
            visible.timerFinished();
            return;
        }
        state(c).edit().putBoolean("finished", true).apply();
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.areNotificationsEnabled()) {
            PendingIntent open = PendingIntent.getActivity(c, ID, new Intent(c, MainActivity.class),
                    PendingIntent.FLAG_IMMUTABLE);
            nm.notify(ID, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.wave)
                    .setContentTitle("Time’s up!").setContentText("Your Pico timer has finished.")
                    .setContentIntent(open).setCategory(Notification.CATEGORY_ALARM)
                    .setAutoCancel(true).build());
        }
    }
}
