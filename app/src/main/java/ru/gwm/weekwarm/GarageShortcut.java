package ru.gwm.weekwarm;

import org.json.JSONArray;
import org.json.JSONObject;

enum GarageShortcut {
    ENGINE("Двигатель", R.drawable.control_power, "2016001", "2", "0", "Работает", "Остановлен", "engine_start", "engine_stop"),
    LOCK("Замок дверей", R.drawable.control_lock, "2208001", "0", "1", "Заперт", "Отперт", "lock_vehicle", "unlock_vehicle"),
    WHEEL("Обогрев руля", R.drawable.control_wheel, "2060016", "1", "0", "Включён", "Выключен", "steering_wheel_heat_on", "steering_wheel_heat_off"),
    GLASS("Заднее стекло", R.drawable.control_heat, "2210032", "1", "0", "Обогрев включён", "Обогрев выключен", "rear_defrost_on", "rear_defrost_off");

    final String title, code, on, off, active, inactive, start, stop;
    final int icon;

    GarageShortcut(String title, int icon, String code, String on, String off, String active,
                   String inactive, String start, String stop) {
        this.title = title;
        this.icon = icon;
        this.code = code;
        this.on = on;
        this.off = off;
        this.active = active;
        this.inactive = inactive;
        this.start = start;
        this.stop = stop;
    }

    Boolean read(JSONObject status) {
        if (status == null) return null;
        JSONArray items = status.optJSONArray("items");
        if (items != null) for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && code.equals(item.optString("code"))) {
                String value = item.optString("value");
                if (on.equals(value)) return true;
                if (off.equals(value)) return false;
                return null;
            }
        }
        if (this == ENGINE) {
            String legacy = status.optString("hyEngSts");
            if ("1".equals(legacy)) return true;
            if ("0".equals(legacy)) return false;
        }
        return null;
    }
}
