package ru.gwm.weekwarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ClimateCommandService extends Service {
    private static final String CHANNEL = "climate_schedule";
    private static final int NOTIFICATION_ID = 7301;
    private ExecutorService executor;

    @Override public void onCreate() {
        super.onCreate();
        executor = Executors.newSingleThreadExecutor();
        createChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIFICATION_ID, buildNotification(this, "Запуск по расписанию", "Отправляю команду климату…", true));
        executor.execute(() -> {
            String fingerprint = intent == null ? "" : intent.getStringExtra("fingerprint");
            long scheduledAt = intent == null ? 0L : intent.getLongExtra("scheduledAt", 0L);
            ClimateCommandRunner.Result result = ClimateCommandRunner.run(this, fingerprint, scheduledAt);
            notifyResult(this, result.success, result.message);
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf(startId);
        });
        return START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        if (executor != null) executor.shutdownNow();
        super.onDestroy();
    }

    static void notifyResult(Context context, boolean success, String message) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Расписание климата", NotificationManager.IMPORTANCE_DEFAULT));
        }
        manager.notify(NOTIFICATION_ID + 1, buildNotification(context, success ? "Климат запущен" : "Климат: запуск не подтверждён", message, false));
    }

    private static Notification buildNotification(Context context, String title, String text, boolean ongoing) {
        Intent openSchedule = new Intent(context, MainActivity.class)
                .setAction("ru.gwm.weekwarm.OPEN_SCHEDULE")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open = PendingIntent.getActivity(context, NOTIFICATION_ID, openSchedule,
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_schedule_status)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(ongoing)
                .setOnlyAlertOnce(true)
                .setAutoCancel(!ongoing)
                .build();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Расписание климата", NotificationManager.IMPORTANCE_DEFAULT));
        }
    }

}
