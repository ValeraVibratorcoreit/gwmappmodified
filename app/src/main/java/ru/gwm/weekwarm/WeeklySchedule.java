package ru.gwm.weekwarm;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

final class WeeklySchedule {
    private static final String PREFS = "schedule";
    static final String KEY = "weekly";
    boolean enabled = false;
    int daysMask = 31; // Monday-Friday
    int hour = 7;
    int minute = 0;
    int temperature = 22;
    int duration = 15;
    String vin = "";
    String vehicleName = "";

    static WeeklySchedule load(Context context) {
        WeeklySchedule s = new WeeklySchedule();
        String raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null);
        if (raw == null) return s;
        try {
            JSONObject o = new JSONObject(raw);
            s.enabled = o.optBoolean("enabled", false);
            s.daysMask = o.optInt("daysMask", 31) & 127;
            s.hour = Math.max(0, Math.min(23, o.optInt("hour", 7)));
            s.minute = Math.max(0, Math.min(59, o.optInt("minute", 0)));
            s.temperature = Math.max(16, Math.min(32, o.optInt("temperature", 22)));
            s.duration = Math.max(5, Math.min(30, o.optInt("duration", 15)));
            s.vin = o.optString("vin", "");
            s.vehicleName = o.optString("vehicleName", "");
        } catch (Exception ignored) { }
        return s;
    }

    void save(Context context) {
        try {
            JSONObject o = new JSONObject();
            o.put("enabled", enabled); o.put("daysMask", daysMask);
            o.put("hour", hour); o.put("minute", minute);
            o.put("temperature", temperature); o.put("duration", duration);
            o.put("vin", vin); o.put("vehicleName", vehicleName);
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, o.toString()).apply();
        } catch (Exception ignored) { }
    }

    boolean runsOn(Calendar calendar) {
        int index = calendar.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY;
        if (index < 0) index = 6;
        return (daysMask & (1 << index)) != 0;
    }

    String fingerprint() {
        return enabled + "|" + daysMask + "|" + hour + "|" + minute + "|" + temperature + "|" + duration + "|" + vin;
    }
}
