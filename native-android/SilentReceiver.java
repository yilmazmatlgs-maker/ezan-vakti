package com.ezanvakti.turkiye;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.os.Build;

public class SilentReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !nm.isNotificationPolicyAccessGranted()) {
            return;
        }
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        SharedPreferences prefs = context.getSharedPreferences("ezan_silent_prefs", Context.MODE_PRIVATE);

        if ("com.ezanvakti.turkiye.ACTION_SILENCE".equals(intent.getAction())) {
            int currentMode = am.getRingerMode();
            prefs.edit().putInt("prev_ringer_mode", currentMode).apply();
            am.setRingerMode(AudioManager.RINGER_MODE_SILENT);
        } else if ("com.ezanvakti.turkiye.ACTION_RESTORE".equals(intent.getAction())) {
            int prevMode = prefs.getInt("prev_ringer_mode", AudioManager.RINGER_MODE_NORMAL);
            am.setRingerMode(prevMode);
        }
    }
}
