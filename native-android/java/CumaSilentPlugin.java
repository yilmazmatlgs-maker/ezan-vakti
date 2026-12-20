package com.ezanvakti.turkiye;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "CumaSilent")
public class CumaSilentPlugin extends Plugin {

    @PluginMethod
    public void hasPermission(PluginCall call) {
        NotificationManager nm = (NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE);
        boolean granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || nm.isNotificationPolicyAccessGranted();
        JSObject ret = new JSObject();
        ret.put("granted", granted);
        call.resolve(ret);
    }

    @PluginMethod
    public void requestPermission(PluginCall call) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent intent = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
        }
        call.resolve();
    }

    @PluginMethod
    public void scheduleCumaSilent(PluginCall call) {
        Long startMs = call.getLong("startMs");
        Long endMs = call.getLong("endMs");
        if (startMs == null || endMs == null) {
            call.reject("startMs ve endMs gerekli");
            return;
        }
        Context ctx = getContext();
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);

        Intent silenceIntent = new Intent(ctx, SilentReceiver.class);
        silenceIntent.setAction("com.ezanvakti.turkiye.ACTION_SILENCE");
        PendingIntent piStart = PendingIntent.getBroadcast(
            ctx, 4501, silenceIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Intent restoreIntent = new Intent(ctx, SilentReceiver.class);
        restoreIntent.setAction("com.ezanvakti.turkiye.ACTION_RESTORE");
        PendingIntent piEnd = PendingIntent.getBroadcast(
            ctx, 4502, restoreIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, startMs, piStart);
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endMs, piEnd);
        } else {
            am.set(AlarmManager.RTC_WAKEUP, startMs, piStart);
            am.set(AlarmManager.RTC_WAKEUP, endMs, piEnd);
        }
        JSObject ret = new JSObject();
        ret.put("scheduled", true);
        call.resolve(ret);
    }

    @PluginMethod
    public void cancelCumaSilent(PluginCall call) {
        Context ctx = getContext();
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        Intent silenceIntent = new Intent(ctx, SilentReceiver.class);
        silenceIntent.setAction("com.ezanvakti.turkiye.ACTION_SILENCE");
        PendingIntent piStart = PendingIntent.getBroadcast(
            ctx, 4501, silenceIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        Intent restoreIntent = new Intent(ctx, SilentReceiver.class);
        restoreIntent.setAction("com.ezanvakti.turkiye.ACTION_RESTORE");
        PendingIntent piEnd = PendingIntent.getBroadcast(
            ctx, 4502, restoreIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        am.cancel(piStart);
        am.cancel(piEnd);
        call.resolve();
    }

    @PluginMethod
    public void updateWidget(PluginCall call) {
        Context ctx = getContext();
        SharedPreferences prefs = ctx.getSharedPreferences("ezan_widget_prefs", Context.MODE_PRIVATE);
        prefs.edit()
            .putString("city", call.getString("city", "Türkiye"))
            .putString("fajr", call.getString("fajr", "--:--"))
            .putString("sunrise", call.getString("sunrise", "--:--"))
            .putString("dhuhr", call.getString("dhuhr", "--:--"))
            .putString("asr", call.getString("asr", "--:--"))
            .putString("maghrib", call.getString("maghrib", "--:--"))
            .putString("isha", call.getString("isha", "--:--"))
            .apply();

        AppWidgetManager awm = AppWidgetManager.getInstance(ctx);
        int[] ids = awm.getAppWidgetIds(new ComponentName(ctx, EzanWidgetProvider.class));
        for (int id : ids) {
            EzanWidgetProvider.updateAppWidget(ctx, awm, id);
        }
        call.resolve();
    }
}
