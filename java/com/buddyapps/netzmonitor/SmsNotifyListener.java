package com.buddyapps.netzmonitor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Settings;
import android.provider.Telephony;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.Locale;

/**
 * Räumt die SMS-Benachrichtigungen von 80112 weg, damit beim Nachbuchen kein
 * Popup über den Bildschirm läuft. Die bekannte o2-Bestätigung verschwindet
 * still; alles andere von 80112 ist unbekannt und wird als Warnung der App
 * gemeldet. Gespeichert wird nur der Text der unbekannten Nachricht.
 */
public class SmsNotifyListener extends NotificationListenerService {

    static final String CONFIRM_MARK = SmsRules.CONFIRM_MARK;
    static final String PREFS = "netzmonitor";
    private static final String ALERT_CHANNEL = "alert";
    private static final int ALERT_ID = 80112;

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            handle(sbn);
        } catch (Throwable ignored) {
            // Eine ungewöhnliche Benachrichtigung darf den Dienst nicht stören.
        }
    }

    private void handle(StatusBarNotification sbn) {
        if (sbn == null) return;
        if (getPackageName().equals(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        // Gruppenzusammenfassungen tragen keinen Absender.
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        if (!isSmsApp(sbn.getPackageName(), n)) return;

        Bundle x = n.extras;
        String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
        String text = str(x.getCharSequence(Notification.EXTRA_TEXT));
        String big = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
        StringBuilder all = new StringBuilder();
        append(all, title);
        append(all, text);
        append(all, big);
        CharSequence[] lines = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if (lines != null) for (CharSequence c : lines) append(all, c);

        // Auf manchen Geräten steht der Absender im Titel, auf anderen im Text.
        boolean from80112 = from80112(title, !big.isEmpty() ? big : text, all.toString());
        if (!from80112) return;

        // SMS-Popup sofort wegnehmen - die Nachricht bleibt in der SMS-App.
        cancelNotification(sbn.getKey());

        if (all.indexOf(CONFIRM_MARK) >= 0) {
            // Bekannt: still verwerfen, der Dienst liest sie aus der SMS-Datenbank.
            return;
        }

        // Unbekannt: die App soll es dem Nutzer sagen.
        String body = !big.isEmpty() ? big : !text.isEmpty() ? text : all.toString().trim();
        if (body.length() > 400) body = body.substring(0, 400) + "…";
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        p.edit().putString("lastUnknown", body)
                .putLong("lastUnknownAt", System.currentTimeMillis()).apply();
        alert(body);
    }

    private void alert(String body) {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(ALERT_CHANNEL,
                getString(R.string.alert_channel), NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(getString(R.string.alert_channel_desc));
        nm.createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification alert = new Notification.Builder(this, ALERT_CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(getString(R.string.alert_title))
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        nm.notify(ALERT_ID, alert);
    }

    static boolean from80112(String title, String body, String all) {
        return SmsRules.from80112(title, body, all);
    }

    /**
     * Nur die Standard-SMS-App darf hier Popups verlieren. Ohne gesetzte
     * Standard-App (selten) zählt zusätzlich die Nachrichten-Kategorie –
     * eine fremde App mit „80112" im Text reicht nie.
     */
    private boolean isSmsApp(String pkg, Notification n) {
        String def = Telephony.Sms.getDefaultSmsPackage(this);
        if (def != null) return def.equals(pkg);
        String p = pkg.toLowerCase(Locale.ROOT);
        boolean looksLikeMessaging = p.contains("messag") || p.contains("sms") || p.contains("mms");
        return looksLikeMessaging && Notification.CATEGORY_MESSAGE.equals(n.category);
    }

    /** Ist der Benachrichtigungszugriff in den Android-Einstellungen aktiv? */
    static boolean enabled(Context ctx) {
        String flat = Settings.Secure.getString(ctx.getContentResolver(),
                "enabled_notification_listeners");
        return flat != null && flat.contains(ctx.getPackageName());
    }

    private static String str(CharSequence c) {
        return c == null ? "" : c.toString();
    }

    private static void append(StringBuilder sb, CharSequence c) {
        if (c != null) sb.append(c).append(' ');
    }
}
