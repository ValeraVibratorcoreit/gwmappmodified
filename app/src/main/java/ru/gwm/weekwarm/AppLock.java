package ru.gwm.weekwarm;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class AppLock {
    private static final String CODE = "app_lock_pin";
    private final SecureStore store;
    private final SharedPreferences settings;

    AppLock(Context context, SecureStore store) {
        this.store = store;
        settings = context.getSharedPreferences("app_lock", Context.MODE_PRIVATE);
    }

    boolean configured() {
        // A temporary Keystore error must never allow replacing an existing PIN.
        return store.contains(CODE);
    }

    boolean biometrics() { return settings.getBoolean("biometric", false); }

    void setBiometrics(boolean enabled) {
        settings.edit().putBoolean("biometric", enabled).apply();
    }

    String submit(String code, String confirmation) {
        if (!code.matches("[0-9]{4}")) return "Введи ровно 4 цифры";
        if (!configured()) {
            if (!code.equals(confirmation)) return "Коды не совпадают";
            try {
                store.put(CODE, code);
            } catch (Exception e) {
                return "Не удалось сохранить код. Попробуй ещё раз";
            }
        } else {
            long remaining = settings.getLong("until", 0) - System.currentTimeMillis();
            if (remaining > 0) return "Повтори через " + ((remaining + 999) / 1000) + " с";
            String expected = store.get(CODE);
            if (expected.isEmpty()) return "Не удалось прочитать код. Разблокируй телефон и повтори вход";
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    code.getBytes(StandardCharsets.UTF_8))) {
                int failures = settings.getInt("failures", 0) + 1;
                if (failures >= 5) {
                    settings.edit().putInt("failures", 0)
                            .putLong("until", System.currentTimeMillis() + 30000).apply();
                    return "Неверный код. Повтори через 30 с";
                }
                settings.edit().putInt("failures", failures).apply();
                return "Неверный код";
            }
        }
        return null;
    }

    void resetFailures() {
        settings.edit().remove("until").remove("failures").apply();
    }
}
