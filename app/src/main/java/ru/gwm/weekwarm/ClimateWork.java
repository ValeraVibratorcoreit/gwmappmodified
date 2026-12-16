package ru.gwm.weekwarm;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

public final class ClimateWork extends Worker {
    public ClimateWork(@NonNull Context context, @NonNull WorkerParameters parameters) { super(context, parameters); }

    @NonNull @Override public Result doWork() {
        try {
            ClimateCommandRunner.Result result = ClimateCommandRunner.run(getApplicationContext(), getInputData().getString("fingerprint"), getInputData().getLong("scheduledAt", 0L));
            ClimateCommandService.notifyResult(getApplicationContext(), result.success, result.message);
            return result.success ? Result.success() : Result.failure();
        } catch (Exception e) {
            String message = e.getMessage() == null ? "Не удалось выполнить запуск" : e.getMessage();
            ClimateCommandService.notifyResult(getApplicationContext(), false, message);
            return Result.failure();
        }
    }
}
