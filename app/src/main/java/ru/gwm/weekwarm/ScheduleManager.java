package ru.gwm.weekwarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.text.SimpleDateFormat;
import java.util.Locale;

final class ScheduleManager {
    static final String ACTION_FIRE = "ru.gwm.weekwarm.FIRE_CLIMATE";
    private static final int REQUEST_CODE = 52014;

    static boolean hasExactAlarmAccess(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true;
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return manager != null && manager.canScheduleExactAlarms();
    }

    static void scheduleNext(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        Calendar next = nextCalendar(context);
        WeeklySchedule s = WeeklySchedule.load(context);
        PendingIntent pending = pendingIntent(context, s.fingerprint(), next == null ? 0L : next.getTimeInMillis());
        manager.cancel(pending);
        if (next == null) return;
        long at = next.getTimeInMillis();
        try {
            if (hasExactAlarmAccess(context)) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
            else manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
        } catch (SecurityException ignored) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending);
        }
    }

    static void cancel(Context context) {
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager != null) manager.cancel(pendingIntent(context, "", 0L));
    }

    static String nextDescription(Context context) {
        Calendar next = nextCalendar(context);
        return next == null ? "не задан" : new SimpleDateFormat("EEE d MMM, HH:mm", new Locale("ru")).format(next.getTime());
    }

    private static Calendar nextCalendar(Context context) {
        WeeklySchedule s = WeeklySchedule.load(context);
        if (!s.enabled || s.daysMask == 0 || s.vin.isEmpty()) return null;
        Calendar now = Calendar.getInstance();
        for (int offset = 0; offset <= 7; offset++) {
            Calendar candidate = (Calendar) now.clone();
            candidate.add(Calendar.DAY_OF_YEAR, offset);
            candidate.set(Calendar.HOUR_OF_DAY, s.hour);
            candidate.set(Calendar.MINUTE, s.minute);
            candidate.set(Calendar.SECOND, 0);
            candidate.set(Calendar.MILLISECOND, 0);
            if (s.runsOn(candidate) && candidate.getTimeInMillis() > now.getTimeInMillis()) return candidate;
        }
        return null;
    }

    private static PendingIntent pendingIntent(Context context, String fingerprint, long scheduledAt) {
        Intent intent = new Intent(context, ScheduleReceiver.class).setAction(ACTION_FIRE)
                .putExtra("fingerprint", fingerprint).putExtra("scheduledAt", scheduledAt);
        return PendingIntent.getBroadcast(context, REQUEST_CODE, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
