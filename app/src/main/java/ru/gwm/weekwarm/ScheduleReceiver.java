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
        if (!schedule.enabled || schedule.vin.isEmpty() || !schedule.runsOn(now)
                || fingerprint == null || !fingerprint.equals(schedule.fingerprint())
                || scheduledAt == 0L || due.get(Calendar.YEAR) != now.get(Calendar.YEAR)
                || due.get(Calendar.DAY_OF_YEAR) != now.get(Calendar.DAY_OF_YEAR)) return;
        if (!ScheduleManager.hasExactAlarmAccess(context)) {
            Constraints constraints = new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
            Data input = new Data.Builder().putString("fingerprint", fingerprint).putLong("scheduledAt", scheduledAt).build();
            OneTimeWorkRequest work = new OneTimeWorkRequest.Builder(ClimateWork.class)
                    .setConstraints(constraints).setInputData(input).build();
            WorkManager.getInstance(context).enqueueUniqueWork("weekly-climate-fire", ExistingWorkPolicy.KEEP, work);
            return;
        }
        Intent service = new Intent(context, ClimateCommandService.class).putExtra("fingerprint", fingerprint).putExtra("scheduledAt", scheduledAt);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(service);
            else context.startService(service);
        } catch (Exception e) {
            ClimateCommandService.notifyResult(context, false, "Не удалось запустить фоновую отправку команды");
        }
    }
}
