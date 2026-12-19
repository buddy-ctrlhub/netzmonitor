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

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("netzmonitor", MODE_PRIVATE);
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Geschwindigkeits-Überwachung",
                NotificationManager.IMPORTANCE_LOW));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(NOTIF_ID, notification("Messung läuft…"));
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
                .setContentTitle("NetzMonitor")
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    private void loop() {
        int tick = 0;
        while (running) {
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
            String text = (med < 0 ? "Messung läuft…"
                    : String.format(Locale.GERMANY, "%.2f Mbps · Ping %d ms · %.2f GB", med, p, gb));
            ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE))
                    .notify(NOTIF_ID, notification(text));
            if (s >= 0 && prefs.getBoolean("auto", false) && s < SLOW_MBPS) {
                long last = prefs.getLong("lastAuto", 0);
                if (System.currentTimeMillis() - last > AUTO_COOLDOWN_MS) {
                    prefs.edit().putLong("lastAuto", System.currentTimeMillis()).apply();
                    sendWeiter(this, true);
                }
            }
            try { Thread.sleep(30000); } catch (InterruptedException e) { return; }
        }
    }

    private String networkType() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            if (ni == null || !ni.isConnected()) return "OFFLINE";
            if (ni.getType() != ConnectivityManager.TYPE_MOBILE) return "WLAN";
            TelephonyManager tm = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
            switch (tm.getDataNetworkType()) {
                case TelephonyManager.NETWORK_TYPE_NR: return "5G";
                case TelephonyManager.NETWORK_TYPE_LTE: return "4G";
                case TelephonyManager.NETWORK_TYPE_HSPAP:
                case TelephonyManager.NETWORK_TYPE_HSPA:
                case TelephonyManager.NETWORK_TYPE_UMTS: return "3G";
                default: return "MOBIL";
            }
        } catch (Exception e) {
            return "MOBIL";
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
        try {
            SmsManager.getDefault().sendTextMessage(SMS_NUMBER, null, SMS_TEXT, null, null);
            Toast.makeText(ctx, (automatic ? "Automatisch: " : "") + "„Weiter“ an "
                    + SMS_NUMBER + " gesendet", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(ctx, "Senden fehlgeschlagen: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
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
