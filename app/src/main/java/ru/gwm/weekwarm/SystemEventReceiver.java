package ru.gwm.weekwarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class SystemEventReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        ScheduleManager.scheduleNext(context);
    }
}
