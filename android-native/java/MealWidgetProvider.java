package com.noor.adhkar;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Calendar;
import java.util.List;

/**
 * Suhoor / Iftar widget: both times for today, a live countdown to the next one and an authentic dua for it.
 * The duas shown are the ones chosen in the app (Widget Studio); tapping the dua shows the next chosen one.
 */
public class MealWidgetProvider extends AppWidgetProvider {
    static final String ACTION_NEXT_DUA = "com.noor.adhkar.MEAL_NEXT_DUA";

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] appWidgetIds) {
        updateAll(context);
        PrayerMath.scheduleRefresh(context);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int appWidgetId, Bundle newOptions) {
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions);
        updateOne(context, manager, appWidgetId);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        if (intent != null && ACTION_NEXT_DUA.equals(intent.getAction())) {
            synchronized (NoorWidgetStore.LOCK) {
                SharedPreferences p = NoorWidgetStore.prefs(context);
                p.edit().putInt(NoorWidgetStore.MEAL_OFFSET, p.getInt(NoorWidgetStore.MEAL_OFFSET, 0) + 1).apply();
            }
            updateAll(context);
        }
    }

    @Override
    public void onDisabled(Context context) {
        PrayerMath.scheduleRefresh(context);
    }

    static void refreshAll(Context context) {
        updateAll(context);
    }

    static void updateAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, MealWidgetProvider.class));
        if (ids == null) return;
        for (int id : ids) updateOne(context, manager, id);
    }

    private static void updateOne(Context context, AppWidgetManager manager, int id) {
        try {
            manager.updateAppWidget(id, build(context, manager, id));
        } catch (Exception ignored) { }
    }

    /** Trims text at a word boundary so it fits the space without relying on remote max-lines. */
    private static String fit(String text, int budget) {
        if (text.length() <= budget) return text;
        int cut = text.lastIndexOf(' ', budget);
        if (cut < budget / 2) cut = budget;
        return text.substring(0, cut).trim() + "…";
    }

    private static RemoteViews build(Context c, AppWidgetManager m, int id) {
        int[] sz = NoorWidgetStore.sizeDp(m, id, 250, 110);
        WidgetArt.Style s = WidgetArt.style(c, WidgetArt.K_MEAL);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_meal);
        boolean tall = sz[1] >= 140;

        int[] today = PrayerMath.readMinutes(c, 0);
        long now = System.currentTimeMillis();
        int fajr = today[0];
        int maghrib = today[3];
        String chosenSuhoor, chosenIftar;
        int offset;
        synchronized (NoorWidgetStore.LOCK) {
            SharedPreferences p = NoorWidgetStore.prefs(c);
            chosenSuhoor = p.getString(NoorWidgetStore.MEAL_SUHOOR_IDS, "");
            chosenIftar = p.getString(NoorWidgetStore.MEAL_IFTAR_IDS, "");
            offset = p.getInt(NoorWidgetStore.MEAL_OFFSET, 0);
        }

        boolean hasTimes = fajr >= 0 && maghrib >= 0;
        boolean suhoorNext = true;
        long at = 0;
        int nextMinutes = -1;
        if (hasTimes) {
            if (now < PrayerMath.millisFor(fajr, 0)) {
                suhoorNext = true; at = PrayerMath.millisFor(fajr, 0); nextMinutes = fajr;
            } else if (now < PrayerMath.millisFor(maghrib, 0)) {
                suhoorNext = false; at = PrayerMath.millisFor(maghrib, 0); nextMinutes = maghrib;
            } else {
                int[] tomorrow = PrayerMath.readMinutes(c, 1);
                suhoorNext = true;
                nextMinutes = tomorrow[0];
                at = nextMinutes >= 0 ? PrayerMath.millisFor(nextMinutes, 1) : 0;
            }
        }

        v.setImageViewBitmap(R.id.ml_bg, WidgetArt.card(c, sz[0], sz[1], s, WidgetArt.ART_GLOW, 0f));
        NoorWidgetStore.applyDensity(c, v, R.id.ml_content, 22, 16);
        NoorWidgetStore.bindOpenApp(c, v, R.id.ml_head, 51);
        v.setTextColor(R.id.ml_kicker, s.muted);
        v.setTextColor(R.id.ml_title, s.fg);
        v.setTextColor(R.id.ml_timer, s.bright);
        v.setTextColor(R.id.ml_time, s.muted);
        v.setTextColor(R.id.ml_ar, s.fg);
        v.setTextColor(R.id.ml_en, s.muted);
        v.setTextColor(R.id.ml_src, s.muted);

        v.setTextViewText(R.id.ml_kicker, !hasTimes ? "SUHOOR & IFTAR"
            : (suhoorNext ? "IFTAR " + PrayerMath.fmt(maghrib) : "SUHOOR " + PrayerMath.fmt(fajr)));
        if (!hasTimes || at <= now) {
            v.setTextViewText(R.id.ml_title, "Suhoor & Iftar");
            v.setViewVisibility(R.id.ml_timer, View.GONE);
            v.setViewVisibility(R.id.ml_time, View.GONE);
            v.setTextViewText(R.id.ml_ar, "");
            v.setTextViewText(R.id.ml_en, "Open Naseem to set prayer times");
            v.setViewVisibility(R.id.ml_en, View.VISIBLE);
            v.setViewVisibility(R.id.ml_src, View.GONE);
            return v;
        }

        v.setTextViewText(R.id.ml_title, suhoorNext ? "Suhoor ends" : "Iftar");
        v.setTextViewText(R.id.ml_time, PrayerMath.fmt(nextMinutes));
        v.setViewVisibility(R.id.ml_timer, View.VISIBLE);
        v.setViewVisibility(R.id.ml_time, View.VISIBLE);
        v.setChronometerCountDown(R.id.ml_timer, true);
        v.setChronometer(R.id.ml_timer, SystemClock.elapsedRealtime() + (at - now), null, true);

        List<String[]> duas = WidgetData.duas(c, suhoorNext ? "suhoor" : "iftar", suhoorNext ? chosenSuhoor : chosenIftar);
        if (duas.isEmpty()) {
            v.setTextViewText(R.id.ml_ar, "");
            v.setViewVisibility(R.id.ml_en, View.GONE);
            v.setViewVisibility(R.id.ml_src, View.GONE);
        } else {
            int day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
            String[] d = duas.get(((day + offset) % duas.size() + duas.size()) % duas.size());
            v.setTextViewText(R.id.ml_ar, fit(d[0], tall ? 120 : 70));
            v.setViewVisibility(R.id.ml_en, tall ? View.VISIBLE : View.GONE);
            v.setTextViewText(R.id.ml_en, fit(d[2], 110));
            v.setViewVisibility(R.id.ml_src, View.VISIBLE);
            v.setTextViewText(R.id.ml_src, d[3] + (d[4].isEmpty() ? "" : " · " + d[4]));
        }
        Intent next = new Intent(c, MealWidgetProvider.class).setAction(ACTION_NEXT_DUA);
        v.setOnClickPendingIntent(R.id.ml_dua_area,
            PendingIntent.getBroadcast(c, 52, next, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        return v;
    }
}
