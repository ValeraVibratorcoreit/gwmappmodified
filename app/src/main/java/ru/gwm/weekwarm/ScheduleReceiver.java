package ru.gwm.weekwarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Data;

import java.util.Calendar;

public final class ScheduleReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        WeeklySchedule schedule = WeeklySchedule.load(context);
        // Put the next weekly alarm in place before starting network work, so a failed request
        // cannot silently delete the following occurrence.
        ScheduleManager.scheduleNext(context);
        Calendar now = Calendar.getInstance();
        String fingerprint = intent == null ? "" : intent.getStringExtra("fingerprint");
        long scheduledAt = intent == null ? 0L : intent.getLongExtra("scheduledAt", 0L);
        Calendar due = Calendar.getInstance(); due.setTimeInMillis(scheduledAt);
        if (!schedule.enabled || schedule.vin.isEmpty() || !schedule.runsOn(due)
                || fingerprint == null || !fingerprint.equals(schedule.fingerprint())
                || scheduledAt <= 0L) return;
        if (now.getTimeInMillis() - scheduledAt > 300_000L
                || due.get(Calendar.YEAR) != now.get(Calendar.YEAR)
                || due.get(Calendar.DAY_OF_YEAR) != now.get(Calendar.DAY_OF_YEAR)) {
            ClimateCommandRunner.finish(context, false, "Запуск пропущен: время расписания прошло");
            return;
        }
        if (!ScheduleManager.hasExactAlarmAccess(context)) {
            Constraints constraints = new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
            Data input = new Data.Builder().putString("fingerprint", fingerprint).putLong("scheduledAt", scheduledAt).build();
            OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(ClimateWork.class)
                    .setConstraints(constraints).setInputData(input).build();
            try {
                WorkManager.getInstance(context).enqueueUniqueWork("weekly-climate-fire-" + scheduledAt,
                        ExistingWorkPolicy.KEEP, work);
            } catch (IllegalStateException e) {
                ClimateCommandRunner.finish(context, false, "Не удалось поставить запуск в очередь");
            }
            return;
        }
        Intent service = new Intent(context, ClimateCommandService.class).putExtra("fingerprint", fingerprint).putExtra("scheduledAt", scheduledAt);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service);
            else context.startService(service);
        } catch (Exception e) {
            ClimateCommandRunner.finish(context, false, "Не удалось запустить фоновую отправку команды");
        }
    }
}
