package ru.gwm.weekwarm;

import android.content.Context;

import java.util.Calendar;

final class ClimateCommandRunner {
    static Result run(Context context, String expectedFingerprint, long scheduledAt) {
        try {
            WeeklySchedule s = WeeklySchedule.load(context);
            Calendar now = Calendar.getInstance();
            long delay = now.getTimeInMillis() - scheduledAt;
            if (scheduledAt <= 0 || delay < 0 || delay > 300_000L) {
                return finish(context, false, "Запуск пропущен: время расписания прошло");
            }
            Calendar due = Calendar.getInstance(); due.setTimeInMillis(scheduledAt);
            if (expectedFingerprint != null && !expectedFingerprint.isEmpty()
                    && !expectedFingerprint.equals(s.fingerprint())) return finish(context, false, "Расписание изменилось; старый запуск отменён");
            if (scheduledAt != 0L && (due.get(Calendar.YEAR) != now.get(Calendar.YEAR)
                    || due.get(Calendar.DAY_OF_YEAR) != now.get(Calendar.DAY_OF_YEAR))) return finish(context, false, "Время запуска уже прошло; пропускаю устаревшую команду");
            if (!s.enabled || !s.runsOn(now) || s.vin.isEmpty()) return finish(context, false, "Расписание уже изменено; запуск пропущен");
            SecureStore secure = new SecureStore(context);
            String phone = secure.get("phone"), password = secure.get("password"), pin = secure.get("pin");
            if (phone.isEmpty() || password.isEmpty() || pin.isEmpty()) return finish(context, false, "Сохрани данные GWM и PIN в приложении");
            String deviceId = context.getSharedPreferences("device", Context.MODE_PRIVATE).getString("id", "");
            GwmApiClient api = new GwmApiClient(context, phone, password, deviceId);
            org.json.JSONArray vehicles = api.loginAndListVehicles();
            boolean linked = false;
            for (int i = 0; i < vehicles.length(); i++) {
                org.json.JSONObject vehicle = vehicles.optJSONObject(i);
                if (vehicle != null && s.vin.equals(vehicle.optString("vin"))) {
                    linked = true;
                    break;
                }
            }
            if (!linked) return finish(context, false, "Автомобиль больше не доступен в аккаунте GWM");
            if (!s.fingerprint().equals(WeeklySchedule.load(context).fingerprint())
                    || System.currentTimeMillis() - scheduledAt > 300_000L) {
                return finish(context, false, "Запуск отменён: изменилось расписание или прошло время");
            }
            api.startClimate(s.vin, pin, s.temperature, s.duration);
            return finish(context, true, "GWM подтвердил запуск климата");
        } catch (Exception e) {
            String message = e.getMessage();
            if (message == null || message.trim().isEmpty()) message = "Сетевая ошибка GWM";
            if (message.length() > 150) message = message.substring(0, 150);
            return finish(context, false, message);
        }
    }

    static Result finish(Context context, boolean success, String message) {
        context.getSharedPreferences("schedule", Context.MODE_PRIVATE).edit()
                .putString("last_run", System.currentTimeMillis() + "|" + (success ? "ok" : "error") + "|" + message).apply();
        ClimateCommandService.notifyResult(context, success, message);
        return new Result(success, message);
    }

    static final class Result {
        final boolean success; final String message;
        Result(boolean success, String message) { this.success = success; this.message = message; }
    }
}
