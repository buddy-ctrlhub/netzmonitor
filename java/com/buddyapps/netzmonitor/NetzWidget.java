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
        // Ohne laufenden Dienst bleiben die Prefs stehen: nach 10 Minuten sind
        // die Werte veraltet und werden nicht mehr als aktuell dargestellt.
        boolean fresh = System.currentTimeMillis() - p.getLong("wAt", 0) < 10 * 60 * 1000L;

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_netz);
        v.setTextViewText(R.id.widget_value, fresh && speed != null ? speed + " Mbps" : "–");
        v.setTextViewText(R.id.widget_sub, fresh && block != null ? block + " MB Block" : c.getString(R.string.widget_stale));

        PendingIntent open = PendingIntent.getActivity(c, 0,
                new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE
                        | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.widget_value, open);

        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, NetzWidget.class));
        if (ids != null && ids.length > 0) m.updateAppWidget(ids, v);
        // Kachel nur anfassen, wenn sich die Geschwindigkeit geaendert hat -
        // der Blockwert allein braucht keinen Tile-Dienst-Start.
        String speedNow = p.getString("wSpeed", null);
        if (!java.util.Objects.equals(p.getString("wTileSpeed", null), speedNow)) {
            p.edit().putString("wTileSpeed", speedNow).apply();
            try {
                android.service.quicksettings.TileService.requestListeningState(c,
                        new ComponentName(c, NetzTile.class));
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        update(c);
    }
}
