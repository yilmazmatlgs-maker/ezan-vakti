package com.ezanvakti.turkiye;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.core.app.NotificationCompat;

public class PrayerAlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        PrayerAlarmPlugin.createChannels(context);

        int id = intent.getIntExtra("id", 1001);
        String title = intent.getStringExtra("title");
        String body = intent.getStringExtra("body");
        String bigBody = intent.getStringExtra("bigBody");
        boolean isExact = intent.getBooleanExtra("isExact", false);

        String channelId = isExact ? PrayerAlarmPlugin.CH_EXACT : PrayerAlarmPlugin.CH_PRE;
        Uri soundUri = Uri.parse("android.resource://" + context.getPackageName() + "/raw/" + (isExact ? "exact_alert" : "pre_alert"));

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
            context, id, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title != null ? title : "Ezan Vakti")
            .setContentText(body != null ? body : "")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(soundUri)
            .setAutoCancel(true)
            .setContentIntent(pi);

        if (bigBody != null && !bigBody.isEmpty()) {
            builder.setStyle(new NotificationCompat.BigTextStyle().bigText(bigBody));
        }

        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.notify(id, builder.build());
        }
    }
}
