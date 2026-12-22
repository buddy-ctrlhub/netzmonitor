package com.buddyapps.netzmonitor;

import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Schnell-Einstellungs-Kachel: aktuelle Geschwindigkeit. */
public class NetzTile extends TileService {

    @Override
    public void onStartListening() {
        update(this);
    }

    @Override
    public void onClick() {
        openApp(this);
    }

    /** Kachel-Klick: Panel zuklappen, wenn das geht – sonst einfach starten. */
    private static void openApp(TileService s) {
        android.content.Intent intent = new android.content.Intent(s, MainActivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            s.startActivityAndCollapse(intent);
        } catch (Exception e) {
            s.startActivity(intent);
        }
    }

    static void update(TileService s) {
        Tile t = s.getQsTile();
        if (t == null) return;
        SharedPreferences p = s.getSharedPreferences("netzmonitor", MODE_PRIVATE);
        String speed = p.getString("wSpeed", null);
        t.setLabel(speed != null ? speed + " Mbps" : s.getString(R.string.tile_label));
        t.setIcon(Icon.createWithResource(s, R.mipmap.ic_launcher));
        t.setState(speed != null ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
