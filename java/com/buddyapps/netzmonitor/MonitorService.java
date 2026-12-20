package com.buddyapps.netzmonitor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.TrafficStats;
import android.os.IBinder;
import android.telephony.SmsManager;
import android.telephony.TelephonyManager;
import android.widget.Toast;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Locale;

/** Runs the speed checks in the background; MainActivity only displays its values. */
public class MonitorService extends Service {

    static final String SMS_NUMBER = "80112";
    static final String SMS_TEXT = "Weiter";
    static final long AUTO_COOLDOWN_MS = 15 * 60 * 1000L;
    static final double SLOW_MBPS = 1.5;
    private static final long RESEND_AFTER_MS = 3 * 60 * 1000L;
    private static final int MAX_SENDS_PER_HOUR = 4;
    private static final String CHANNEL = "monitor";
    private static final int NOTIF_ID = 1;

    public static volatile long ping = -1;
    public static volatile double medianSpeed = -1;
    public static volatile double upSpeed = -1;
    public static volatile double gb = -1;
    public static volatile String net = "…";

    private volatile boolean running = true;
    private Thread worker;
    private final ArrayDeque<Double> speeds = new ArrayDeque<>();
    private SharedPreferences prefs;
    private int lowStreak = 0;
    private long sentAt = 0;              // letzter Auto-Versand
    private int activationsAtSend = -1;   // GB-Bestätigungen als wir sendeten
    private boolean resendDone = false;

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("netzmonitor", MODE_PRIVATE);
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_LOW));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIF_ID, notification(getString(R.string.notif_measuring)));
        if (worker == null) {
            worker = new Thread(this::loop);
            worker.start();
        }
        return START_STICKY;
    }

    private Notification notification(String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    private void loop() {
        int tick = 0;
        while (running) {
            try {
                long p = measurePing();
                double s = measureSpeed();
                // Upload test every other round only: it costs extra data.
                if (tick++ % 2 == 0) upSpeed = measureUpload();
                if (s >= 0) {
                    speeds.addLast(s);
                    if (speeds.size() > 3) speeds.removeFirst();
                }
                Double[] a = speeds.toArray(new Double[0]);
                Arrays.sort(a);
                double med = a.length == 0 ? -1 : a[a.length / 2];
                long rx = TrafficStats.getMobileRxBytes();
                long tx = TrafficStats.getMobileTxBytes();
                ping = p;
                medianSpeed = med;
                gb = ((rx < 0 ? 0 : rx) + (tx < 0 ? 0 : tx)) / 1073741824.0;
                net = networkType();
                String text = med < 0 ? getString(R.string.notif_measuring)
                        : getString(R.string.notif_stats,
                                String.format(Locale.GERMANY, "%.2f", med), String.valueOf(p),
                                String.format(Locale.GERMANY, "%.2f", gb));
                if (prefs.getBoolean("auto", false) && sentAt > 0
                        && System.currentTimeMillis() - sentAt < RESEND_AFTER_MS) {
                    text += getString(R.string.notif_waiting);
                }
                ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE))
                        .notify(NOTIF_ID, notification(text));
                autoRule(s);
            } catch (Throwable t) {
                // Eine kaputte Runde darf die Überwachung nie beenden.
            }
            try {
                // Bildschirm aus: seltener messen, das spart Akku.
                boolean interactive = ((android.os.PowerManager) getSystemService(POWER_SERVICE)).isInteractive();
                Thread.sleep(interactive ? 30000 : 300000);
            } catch (InterruptedException e) { return; }
        }
    }

    // Regeln: erst nach zwei langsamen Messungen senden, bei ausbleibender
    // o2-Bestätigung einmal erneut, höchstens MAX_SENDS_PER_HOUR pro Stunde.
    private void autoRule(double s) {
        if (!prefs.getBoolean("auto", false)) return;
        long now = System.currentTimeMillis();
        lowStreak = (s >= 0 && s < SLOW_MBPS) ? lowStreak + 1 : 0;

        if (sentAt > 0 && !resendDone && now - sentAt > RESEND_AFTER_MS) {
            resendDone = true;
            if (activationCount(this) <= activationsAtSend) autoSend(now);
        }
        if (lowStreak >= 2 && now - sentAt > AUTO_COOLDOWN_MS) {
            resendDone = false;
            autoSend(now);
        }
    }

    private void autoSend(long now) {
        long hourStart = prefs.getLong("hourStart", 0);
        int hourCount = prefs.getInt("hourCount", 0);
        if (now - hourStart > 3600000L) {
            hourStart = now;
            hourCount = 0;
        }
        if (hourCount >= MAX_SENDS_PER_HOUR) return;
        prefs.edit().putLong("hourStart", hourStart).putInt("hourCount", hourCount + 1).apply();
        sentAt = now;
        activationsAtSend = activationCount(this);
        prefs.edit().putLong("lastAuto", now).apply();
        sendWeiter(this, true);
    }

    // Zählt o2s "Zusatzvolumen aktiviert"-Bestätigungen seit Mitternacht: je 1 GB.
    // Für den Vergleich „kam eine Bestätigung?" reicht das, außer genau um Mitternacht.
    static int activationCount(Context ctx) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        try (android.database.Cursor cur = ctx.getContentResolver().query(
                android.provider.Telephony.Sms.CONTENT_URI, null,
                "address = ? AND body LIKE ? AND date >= ?",
                new String[]{"80112", "%Zusatzvolumen wurde erfolgreich aktiviert%",
                        String.valueOf(c.getTimeInMillis())}, null)) {
            return cur == null ? -1 : cur.getCount();
        } catch (Exception e) {
            return -1;
        }
    }

    private String networkType() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            if (ni == null || !ni.isConnected()) return getString(R.string.net_offline);
            if (ni.getType() != ConnectivityManager.TYPE_MOBILE) return getString(R.string.net_wlan);
            TelephonyManager tm = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
            switch (tm.getDataNetworkType()) {
                case TelephonyManager.NETWORK_TYPE_NR: return "5G";
                case TelephonyManager.NETWORK_TYPE_LTE: return "4G";
                case TelephonyManager.NETWORK_TYPE_HSPAP:
                case TelephonyManager.NETWORK_TYPE_HSPA:
                case TelephonyManager.NETWORK_TYPE_UMTS: return "3G";
                default: return getString(R.string.net_mobile);
            }
        } catch (Exception e) {
            return getString(R.string.net_mobile);
        }
    }

    private long measurePing() {
        try (Socket s = new Socket()) {
            long t0 = System.nanoTime();
            s.connect(new InetSocketAddress("1.1.1.1", 443), 5000);
            return (System.nanoTime() - t0) / 1000000L;
        } catch (Exception e) {
            return -1;
        }
    }

    private double measureSpeed() {
        HttpURLConnection c = null;
        try {
            URL url = new URL("https://speed.cloudflare.com/__down?bytes=1000000");
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(15000);
            long t0 = System.nanoTime();
            long bytes = 0;
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) bytes += n;
            }
            double sec = (System.nanoTime() - t0) / 1e9;
            if (sec <= 0 || bytes <= 0) return -1;
            return bytes * 8.0 / sec / 1e6;
        } catch (Exception e) {
            return -1;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private double measureUpload() {
        HttpURLConnection c = null;
        try {
            URL url = new URL("https://speed.cloudflare.com/__up");
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(5000);
            c.setReadTimeout(15000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(262144);
            byte[] buf = new byte[16384];
            long t0 = System.nanoTime();
            try (java.io.OutputStream out = c.getOutputStream()) {
                for (int sent = 0; sent < 262144; sent += buf.length) out.write(buf);
            }
            double sec = (System.nanoTime() - t0) / 1e9;
            if (sec <= 0) return -1;
            return 262144 * 8.0 / sec / 1e6;
        } catch (Exception e) {
            return -1;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // SmsManager.getDefault() uses the phone's default SMS SIM (SIM 1).
    static void sendWeiter(Context ctx, boolean automatic) {
        String msg;
        try {
            if (!automatic) {
                // Spam-Schutz: höchstens eine manuelle SMS pro Minute.
                SharedPreferences p = ctx.getSharedPreferences("netzmonitor", Context.MODE_PRIVATE);
                long now = System.currentTimeMillis();
                if (now - p.getLong("lastManual", 0) < 60000L) {
                    postToast(ctx, "Bitte kurz warten – gerade wurde schon gesendet");
                    return;
                }
                p.edit().putLong("lastManual", now).apply();
            }
            SmsManager.getDefault().sendTextMessage(SMS_NUMBER, null, SMS_TEXT, null, null);
            msg = ctx.getString(automatic ? R.string.toast_sent_auto : R.string.toast_sent);
        } catch (Exception e) {
            msg = ctx.getString(R.string.toast_send_failed, e.getMessage());
        }
        // Der Dienst läuft in einem eigenen Thread: Toasts nur über den Haupt-Thread zeigen.
        postToast(ctx, msg);
    }

    private static void postToast(Context ctx, String msg) {
        new android.os.Handler(android.os.Looper.getMainLooper())
                .post(() -> Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show());
    }

    @Override
    public void onDestroy() {
        running = false;
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
