package com.ezanvakti.turkiye;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

@CapacitorPlugin(name = "PrayerAlarm")
public class PrayerAlarmPlugin extends Plugin {

    public static final String CH_PRE = "ezan_pre_v5";
    public static final String CH_EXACT = "ezan_exact_v5";

    @Override
    public void load() {
        createChannels(getContext());
    }

    public static void createChannels(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);

        AudioAttributes aa = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build();

        NotificationChannel preCh = new NotificationChannel(
            CH_PRE, "Vakit Öncesi Hatırlatma (15/30/45 dk)", NotificationManager.IMPORTANCE_HIGH
        );
        preCh.setSound(Uri.parse("android.resource://" + ctx.getPackageName() + "/raw/pre_alert"), aa);
        preCh.enableVibration(true);
        preCh.setVibrationPattern(new long[]{0, 200, 120, 200});
        nm.createNotificationChannel(preCh);

        NotificationChannel exactCh = new NotificationChannel(
            CH_EXACT, "Tam Vakit Bildirimi (Ezan Duası)", NotificationManager.IMPORTANCE_HIGH
        );
        exactCh.setSound(Uri.parse("android.resource://" + ctx.getPackageName() + "/raw/exact_alert"), aa);
        exactCh.enableVibration(true);
        exactCh.setVibrationPattern(new long[]{0, 350, 150, 350, 150, 450});
        nm.createNotificationChannel(exactCh);
    }

    @PluginMethod
    public void checkPermissions(PluginCall call) {
        Context ctx = getContext();
        boolean notif = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        boolean loc = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
        boolean batteryOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
        boolean exactOk = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            exactOk = am.canScheduleExactAlarms();
        }
        JSObject ret = new JSObject();
        ret.put("notifications", notif);
        ret.put("location", loc);
        ret.put("batteryOptimizationIgnored", batteryOk);
        ret.put("exactAlarm", exactOk);
        call.resolve(ret);
    }

    @PluginMethod
    public void requestStartupPermissions(PluginCall call) {
        Context ctx = getContext();
        createChannels(ctx);
        List<String> toRequest = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            toRequest.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            toRequest.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            toRequest.add(Manifest.permission.CAMERA);
        }
        if (!toRequest.isEmpty() && getActivity() != null) {
            ActivityCompat.requestPermissions(getActivity(), toRequest.toArray(new String[0]), 7001);
        }
        call.resolve();
    }

    @PluginMethod
    public void requestBatteryExemption(PluginCall call) {
        Context ctx = getContext();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (!pm.isIgnoringBatteryOptimizations(ctx.getPackageName())) {
                try {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    i.setData(Uri.parse("package:" + ctx.getPackageName()));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(i);
                } catch (Exception ignored) {}
            }
        }
        call.resolve();
    }

    @PluginMethod
    public void scheduleAlarms(PluginCall call) {
        JSArray alarms = call.getArray("alarms");
        if (alarms == null) {
            call.reject("alarms dizisi gerekli");
            return;
        }
        Context ctx = getContext();
        createChannels(ctx);
        cancelAllInternal(ctx);

        try {
            SharedPreferences prefs = ctx.getSharedPreferences("ezan_alarms_v5", Context.MODE_PRIVATE);
            prefs.edit().putString("saved_alarms_json", alarms.toString()).apply();
            scheduleFromJson(ctx, alarms.toString());
            JSObject ret = new JSObject();
            ret.put("count", alarms.length());
            call.resolve(ret);
        } catch (Exception e) {
            call.reject("Alarm kurulamadi: " + e.getMessage());
        }
    }

    public static void scheduleFromJson(Context ctx, String jsonStr) {
        if (jsonStr == null || jsonStr.isEmpty()) return;
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        long now = System.currentTimeMillis();
        try {
            JSONArray arr = new JSONArray(jsonStr);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                int id = obj.getInt("id");
                long triggerAt = obj.getLong("at");
                if (triggerAt <= now) continue;

                String title = obj.optString("title", "Ezan Vakti");
                String body = obj.optString("body", "");
                String bigBody = obj.optString("bigBody", "");
                boolean isExact = obj.optBoolean("isExact", false);

                Intent intent = new Intent(ctx, PrayerAlarmReceiver.class);
                intent.setAction("com.ezanvakti.turkiye.PRAYER_ALARM_" + id);
                intent.putExtra("id", id);
                intent.putExtra("title", title);
                intent.putExtra("body", body);
                intent.putExtra("bigBody", bigBody);
                intent.putExtra("isExact", isExact);

                PendingIntent pi = PendingIntent.getBroadcast(
                    ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                // setAlarmClock guarantees exact delivery even in deep Doze / MIUI / HyperOS!
                Intent showIntent = new Intent(ctx, MainActivity.class);
                PendingIntent showPi = PendingIntent.getActivity(
                    ctx, id + 5000, showIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    AlarmManager.AlarmClockInfo info = new AlarmManager.AlarmClockInfo(triggerAt, showPi);
                    am.setAlarmClock(info, pi);
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }
            }
        } catch (Exception ignored) {}
    }

    private static void cancelAllInternal(Context ctx) {
        SharedPreferences prefs = ctx.getSharedPreferences("ezan_alarms_v5", Context.MODE_PRIVATE);
        String old = prefs.getString("saved_alarms_json", "");
        if (old.isEmpty()) return;
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        try {
            JSONArray arr = new JSONArray(old);
            for (int i = 0; i < arr.length(); i++) {
                int id = arr.getJSONObject(i).getInt("id");
                Intent intent = new Intent(ctx, PrayerAlarmReceiver.class);
                intent.setAction("com.ezanvakti.turkiye.PRAYER_ALARM_" + id);
                PendingIntent pi = PendingIntent.getBroadcast(
                    ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                );
                am.cancel(pi);
            }
        } catch (Exception ignored) {}
    }
}
