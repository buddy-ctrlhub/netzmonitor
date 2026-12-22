package com.buddyapps.netzmonitor;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.widget.RemoteViews;

/**
 * Startbildschirm-Widget: Geschwindigkeit und laufender 1-GB-Block.
 * Wird vom MonitorService aktualisiert.
 */
public class NetzWidget extends AppWidgetProvider {

    static void update(Context c) {
        SharedPreferences p = c.getSharedPreferences("netzmonitor", Context.MODE_PRIVATE);
        String speed = p.getString("wSpeed", null);
        String block = p.getString("wBlock", null);

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_netz);
        v.setTextViewText(R.id.widget_value, speed != null ? speed + " Mbps" : "–");
        v.setTextViewText(R.id.widget_sub, block != null ? block + " MB Block" : "o2");

        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE
                        | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.widget_value, open);

        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, NetzWidget.class));
        if (ids != null && ids.length > 0) m.updateAppWidget(ids, v);
        try {
            android.service.quicksettings.TileService.requestListeningState(c,
                    new ComponentName(c, NetzTile.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        update(c);
    }
}
