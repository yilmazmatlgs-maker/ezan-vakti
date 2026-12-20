package com.ezanvakti.turkiye;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            SharedPreferences prefs = context.getSharedPreferences("ezan_alarms_v5", Context.MODE_PRIVATE);
            String saved = prefs.getString("saved_alarms_json", "");
            PrayerAlarmPlugin.scheduleFromJson(context, saved);
        }
    }
}
