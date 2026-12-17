package ru.gwm.weekwarm;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.content.pm.PackageManager;
import android.Manifest;
import android.os.IBinder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ClimateCommandService extends Service {
    private static final String CHANNEL = "climate_schedule";
    static final String RESULTS = "climate_schedule_results";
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
            ClimateCommandRunner.run(this, fingerprint, scheduledAt);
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

    static boolean resultsEnabled(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return false;
        NotificationChannel channel = manager.getNotificationChannel(RESULTS);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    static void notifyResult(Context context, boolean success, String message) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return;
        try {
            if (!resultsEnabled(context)) return;
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(RESULTS,
                    "Результаты автозапуска", NotificationManager.IMPORTANCE_DEFAULT));
            String title = success ? "Автозапуск по расписанию выполнен"
                    : "Автозапуск по расписанию не подтверждён";
            manager.notify(Long.toString(System.currentTimeMillis()), NOTIFICATION_ID + 1,
                    buildNotification(context, title, message, false));
        } catch (SecurityException ignored) {
            // Revoking notifications must not change the recorded GWM result.
        }
    }

    private static Notification buildNotification(Context context, String title, String text, boolean ongoing) {
        Intent openSchedule = new Intent(context, MainActivity.class)
                .setAction("ru.gwm.weekwarm.OPEN_SCHEDULE")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open = PendingIntent.getActivity(context, NOTIFICATION_ID, openSchedule,
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(context, ongoing ? CHANNEL : RESULTS)
                .setSmallIcon(R.drawable.ic_schedule_status)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(ongoing)
                .setOnlyAlertOnce(ongoing)
                .setAutoCancel(!ongoing)
                .build();
    }

    private void createChannel() {
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                "Отправка команды климату", NotificationManager.IMPORTANCE_LOW));
    }

}
