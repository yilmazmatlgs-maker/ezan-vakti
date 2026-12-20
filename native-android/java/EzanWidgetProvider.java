package com.ezanvakti.turkiye;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

import java.util.Calendar;

public class EzanWidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int appWidgetId : appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId);
        }
    }

    public static void updateAppWidget(Context context, AppWidgetManager appWidgetManager, int appWidgetId) {
        SharedPreferences prefs = context.getSharedPreferences("ezan_widget_prefs", Context.MODE_PRIVATE);
        String city = prefs.getString("city", "Ezan Vakti");
        String[] labels = {"İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı"};
        String[] times = {
            prefs.getString("fajr", "05:30"),
            prefs.getString("sunrise", "07:00"),
            prefs.getString("dhuhr", "12:30"),
            prefs.getString("asr", "15:15"),
            prefs.getString("maghrib", "17:45"),
            prefs.getString("isha", "19:15")
        };

        Calendar now = Calendar.getInstance();
        if (now.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) {
            labels[2] = "Cuma";
        }
        int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);

        String nextLabel = labels[0];
        String nextTime = times[0];
        int diffMin = 0;
        boolean found = false;

        for (int i = 0; i < times.length; i++) {
            int tMin = parseMinutes(times[i]);
            if (tMin > nowMin) {
                nextLabel = labels[i];
                nextTime = times[i];
                diffMin = tMin - nowMin;
                found = true;
                break;
            }
        }
        if (!found) {
            int tMin = parseMinutes(times[0]);
            diffMin = (24 * 60 - nowMin) + tMin;
        }

        int h = diffMin / 60;
        int m = diffMin % 60;
        String remain = (h > 0 ? h + " sa " : "") + m + " dk kaldı";

        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_ezan);
        views.setTextViewText(R.id.widget_city, "📍 " + city);
        views.setTextViewText(R.id.widget_next, nextLabel + " • " + nextTime);
        views.setTextViewText(R.id.widget_remain, remain);
        views.setTextViewText(R.id.widget_row,
            "İ:" + times[0] + "  Ö:" + times[2] + "  İk:" + times[3] + "  A:" + times[4] + "  Y:" + times[5]
        );

        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, pi);

        appWidgetManager.updateAppWidget(appWidgetId, views);
    }

    private static int parseMinutes(String hhmm) {
        try {
            String[] p = hhmm.split(":");
            return Integer.parseInt(p[0].trim()) * 60 + Integer.parseInt(p[1].trim());
        } catch (Exception e) {
            return 0;
        }
    }
}
