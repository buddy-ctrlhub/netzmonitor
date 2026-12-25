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
import android.telephony.SubscriptionManager;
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

/**
 * Läuft im Hintergrund und hält das o2-Datenvolumen am Leben: sobald im
 * aktuellen 1-GB-Block 789 MB verbraucht sind, geht „Weiter“ an 80112.
 * Als Sicherheitsnetz zusätzlich: wird das Netz plötzlich sehr langsam,
 * wird ebenfalls gesendet. Der 1-GB-Block startet neu, sobald o2 die
 * Bestätigung („Das Zusatzvolumen wurde erfolgreich aktiviert“) schickt.
 *
 * Der Verbrauch und die Bestätigung werden alle 15 Sekunden geprüft (im
 * Standby jede Minute); der Speed-Test läuft seltener, weil er Daten kostet.
 */
public class MonitorService extends Service {

    static final String SMS_NUMBER = "80112";
    static final String SMS_TEXT = "Weiter";
    // o2 drosselt auf 32 kbit/s (0,032 Mbps). 1,5 Mbps war zu hoch: ein normal
    // langsames 4G-Netz löste so schon „Weiter“ aus, obwohl der Block halb leer war.
    static final double SLOW_MBPS = 0.25;
    /** Ab so viel Verbrauch im Block wird nachgebucht (789 MB von 1 GB). */
    static final long BLOCK_BYTES = 789L * 1024 * 1024;
    private static final long RESEND_AFTER_MS = 3 * 60 * 1000L;
    private static final String CHANNEL = "monitor";
    private static final int NOTIF_ID = 1;

    public static volatile long ping = -1;
    public static volatile double medianSpeed = -1;
    public static volatile double gb = -1;
    public static volatile double blockMb = -1;
    public static volatile String lastAction = "";
    public static volatile long lastActionAt = 0;
    public static volatile long startedAt = 0;
    public static volatile String net = "…";

    /** Aktion + Zeitstempel zusammen setzen, damit die UI alte Meldungen ausblenden kann. */
    private static void setAction(String s) {
        lastAction = s;
        lastActionAt = System.currentTimeMillis();
    }

    private volatile boolean running = true;
    private Thread worker;
    private final ArrayDeque<Double> speeds = new ArrayDeque<>();
    private SharedPreferences prefs;
    private int lowStreak = 0;
    private long lastErrorLog = 0;

    /**
     * Alte Versionen hanno den Speedtest standardmaessig jede Minute laufen
     * lassen - das kostet rund 600 MB Mobilfunk pro Tag. Wer noch so einen
     * alten Wert gespeichert hat, bekommt einmalig den neuen Standard.
     */
    static void migratePrefs(SharedPreferences p) {
        if (p.getBoolean("speedMigrated", false)) return;
        long cur = p.getLong("speedEvery", -1);
        SharedPreferences.Editor e = p.edit().putBoolean("speedMigrated", true);
        if (cur > 0 && cur < 300000L) e.remove("speedEvery");
        e.apply();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("netzmonitor", MODE_PRIVATE);
        migratePrefs(prefs);
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_LOW));
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = notification(getString(R.string.notif_measuring));
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
        if (startedAt == 0) startedAt = System.currentTimeMillis();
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
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .build();
    }

    private void loop() {
        long lastMeasure = 0;
        double lastSpeed = -1;
        String lastNotifText = "";
        long lastNotifAt = 0;
        long lastBytes = -1;
        long activeUntil = 0;
        while (running) {
            boolean fresh = false;
            try {
                android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
                boolean interactive = pm != null && pm.isInteractive();
                long now = System.currentTimeMillis();
                // Läuft gerade Datenverkehr? Dann öfter nachsehen, damit ein
                // schneller Download nicht zwischen zwei Prüfungen über 1 GB
                // schiesst und gedrosselt wird.
                long bytesNow = mobileBytes();
                if (bytesNow != lastBytes) {
                    lastBytes = bytesNow;
                    activeUntil = now + 15000L;
                }
                // Der Speed-Test ist nur das Sicherheitsnetz und kostet Daten.
                // Standard: 15 Min bei Benutzung, 60 Min im Standby (~20 MB/Tag).
                long speedEvery = prefs.getLong("speedEvery", -1);
                if (speedEvery < 0) speedEvery = interactive ? 15 * 60 * 1000L : 60 * 60 * 1000L;
                if (speedEvery == 0) speedEvery = Long.MAX_VALUE / 2;
                long measureEvery = speedEvery;
                if (lastMeasure == 0 || now - lastMeasure >= measureEvery) {
                    long p = measurePing();
                    double s = measureSpeed();
                    if (s >= 0) {
                        speeds.addLast(s);
                        if (speeds.size() > 3) speeds.removeFirst();
                    }
                    Double[] a = speeds.toArray(new Double[0]);
                    Arrays.sort(a);
                    ping = p;
                    medianSpeed = a.length == 0 ? -1 : a[a.length / 2];
                    // Verlauf für die Kurve in der App (begrenzt, damit die Prefs klein bleiben).
                    // Read-Modify-Write: gegen parallele Schreiber (manueller Versand) sperren.
                    if (medianSpeed >= 0) {
                        synchronized (prefs) {
                            String h = prefs.getString("speedHistory", "");
                            String[] parts = h.split(";");
                            StringBuilder sb = new StringBuilder();
                            for (int k = Math.max(0, parts.length - 119); k < parts.length; k++) {
                                if (!parts[k].isEmpty()) sb.append(parts[k]).append(';');
                            }
                            sb.append(System.currentTimeMillis()).append(':')
                                    .append(String.format(java.util.Locale.US, "%.2f", medianSpeed));
                            prefs.edit().putString("speedHistory", sb.toString()).apply();
                        }
                    }
                    lastSpeed = s;
                    lastMeasure = System.currentTimeMillis();
                    fresh = true;
                }
                gb = mobileBytes() / 1073741824.0;
                net = networkType();
                autoRule(fresh, lastSpeed);
                String text = medianSpeed < 0 ? getString(R.string.notif_measuring)
                        : getString(R.string.notif_stats,
                                String.format(uiLocale(), "%.2f", medianSpeed),
                                ping < 0 ? "…" : String.valueOf(ping),
                                String.format(uiLocale(), "%.2f", gb));
                if (blockMb >= 0) {
                    text += getString(R.string.notif_block,
                            String.format(uiLocale(), "%.0f", blockMb));
                }
                // Für Widget und Kachel: Werte auch außerhalb des Prozesses verfügbar.
                publishWidgetValues();
                // Die laufende Benachrichtigung nur bei echter Aenderung und
                // hoechstens alle 30 Sekunden neu setzen - das spart Akku.
                if (!text.equals(lastNotifText)
                        && (lastNotifAt == 0 || now - lastNotifAt >= 30000L)) {
                    lastNotifText = text;
                    lastNotifAt = now;
                    ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE))
                            .notify(NOTIF_ID, notification(text));
                }
            } catch (Throwable t) {
                // Eine kaputte Runde darf die Überwachung nie beenden - aber
                // ein dauerhaft scheiternder Loop soll nicht unsichtbar sein.
                long nowLog = System.currentTimeMillis();
                if (nowLog - lastErrorLog > 300000L) {
                    lastErrorLog = nowLog;
                    android.util.Log.w("netzmonitor", "Messrunde fehlgeschlagen", t);
                }
            }
            try {
                long now = System.currentTimeMillis();
                android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
                boolean interactive = pm != null && pm.isInteractive();
                boolean pendingRecent = prefs.getLong("pendingSend", 0) > 0
                        && now - prefs.getLong("pendingSend", 0) < 5 * 60 * 1000L;
                boolean mobileAuto = prefs.getBoolean("auto", false) && isMobile();
                long wait = SendBudget.pollDelayMs(interactive, now < activeUntil,
                        pendingRecent, mobileAuto);
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    /**
     * Zwei Regeln, in dieser Reihenfolge:
     * 1. Volumen: 789 MB im laufenden Block verbraucht -> „Weiter“.
     * 2. Sicherheitsnetz: Netz zweimal hintereinander unter 1,5 Mbps -> „Weiter“.
     * Die Volumen-Prüfung läuft bei jedem Durchgang, die Geschwindigkeitsregel
     * nur, wenn gerade wirklich gemessen wurde.
     */
    private void autoRule(boolean freshSpeed, double s) {
        long now = System.currentTimeMillis();
        long bytes = mobileBytes();
        long storedBlockStart = prefs.getLong("blockStart", 0);
        long blockStart = SendBudget.effectiveBlockStart(storedBlockStart, bytes);
        if (blockStart != storedBlockStart) {
            // Neustart: Der Zähler war weg. Die Korrektur muss in die Prefs,
            // sonst rechnet jede folgende Runde wieder mit dem alten Stand.
            prefs.edit().putLong("blockStart", blockStart).putLong("blockAt", now).apply();
        }

        // Ohne bekannten Block-Start (erster Start) ab jetzt zählen.
        if (blockStart == 0) {
            blockStart = bytes;
            prefs.edit().putLong("blockStart", blockStart).putLong("blockAt", now).apply();
        }
        // Die Block-Anzeige läuft auch ohne Automatik; gesendet wird nur mit ihr.
        boolean auto = prefs.getBoolean("auto", false);
        if (!auto || !isMobile()) {
            blockMb = (bytes - blockStart) / 1048576.0;
            if (auto) setAction(getString(R.string.action_wlan));
            return;
        }

        // 1) Hat o2 unsere letzte SMS bestätigt? Dann läuft ein neuer 1-GB-Block.
        // Der Blockstart wurde schon beim Senden gesetzt; hier nur bestätigen,
        // damit die Bestätigung keinen Verbrauch verschluckt.
        long pending = prefs.getLong("pendingSend", 0);
        if (pending > 0) {
            if (confirmedSince(pending)) {
                prefs.edit().putLong("pendingSend", 0).putLong("lastConfirm", now)
                        .putLong("resendFor", 0)
                        .putInt("blocks", prefs.getInt("blocks", 0) + 1).apply();
                blockStart = prefs.getLong("blockStart", bytes);
                setAction(getString(R.string.action_confirmed));
            } else if (now - pending > RESEND_AFTER_MS
                    && prefs.getLong("resendFor", 0) != pending) {
                // Keine Bestätigung: einmal erneut senden.
                if (canSend(now, true)) {
                    send(now, getString(R.string.reason_no_confirm), true);
                    return;
                }
                prefs.edit().putLong("resendFor", pending).apply();
            }
        }

        long used = bytes - blockStart;
        blockMb = used / 1048576.0;

        // 2) Volumen-Regel: 789 MB erreicht.
        if (used >= BLOCK_BYTES) {
            if (canSend(now, false)) {
                send(now, getString(R.string.reason_volume), false);
                return;
            }
            setAction(getString(R.string.action_wait));
            return;
        }

        // 3) Sicherheitsnetz Geschwindigkeit.
        if (freshSpeed) {
            // Die Langsam-Regel gilt fürs Mobilfunknetz - WLAN-Messungen zählen nicht.
            // Auch eine fehlgeschlagene Messung (s < 0) ist im Mobilfunk ein
            // Warnsignal: gedrosselt oder gar kein Datenfluss mehr.
            lowStreak = (isMobile() && (s < 0 || s < SLOW_MBPS)) ? lowStreak + 1 : 0;
        }
        if (lowStreak >= 2) {
            if (canSend(now, false)) {
                send(now, getString(R.string.reason_slow), false);
            } else {
                setAction(getString(R.string.action_wait));
            }
        } else {
            // Immer den aktuellen Zustand zeigen statt des letzten Ereignisses.
            setAction(getString(R.string.action_ok));
        }
    }

    /**
     * Höchstens alle 15 Minuten und höchstens 8-mal pro Stunde. Ist seit der
     * letzten SMS eine o2-Bestätigung gekommen, ist der neue Block voll und
     * darf sofort nachgebucht werden - auch früher als nach 15 Minuten.
     * Der eine Wiederholungsversuch (3 Minuten) umgeht den Mindestabstand.
     */
    private boolean canSend(long now, boolean resend) {
        return SendBudget.canSend(now, prefs.getLong("lastSend", 0), prefs.getLong("lastConfirm", 0),
                prefs.getLong("hourStart", 0), prefs.getInt("hourCount", 0), resend);
    }

    private void send(long now, String reason, boolean resend) {
        boolean ok = sendWeiter(this, true);
        if (!ok) {
            // Nicht gesendet: Blockstart bleibt stehen, aber 15 Minuten Pause,
            // damit die App bei fehlendem Netz nicht im Sekundentakt scheitert.
            synchronized (prefs) {
                SharedPreferences.Editor edit = prefs.edit().putLong("lastSend", now);
                if (resend) {
                    long pending = prefs.getLong("pendingSend", 0);
                    edit.putLong("resendFor", pending > 0 ? pending : now);
                }
                edit.apply();
            }
            rememberSend(getString(R.string.action_send_failed));
            setAction(getString(R.string.action_send_failed));
            return;
        }
        long[] win = SendBudget.rollWindow(now, prefs.getLong("hourStart", 0), prefs.getInt("hourCount", 0));
        long hourStart = win[0];
        int hourCount = (int) win[1];
        lowStreak = 0;
        synchronized (prefs) {
            SharedPreferences.Editor edit = prefs.edit()
                    .putLong("hourStart", hourStart).putInt("hourCount", hourCount + 1)
                    .putLong("lastSend", now).putLong("lastAuto", now);
            // Der neue 1-GB-Block zählt ab dem Sendezeitpunkt. Das gilt auch,
            // wenn die o2-Bestätigung nie erkannt wird - sonst würde die App
            // endlos alle 15 Minuten nachsendern.
            if (!resend) edit.putLong("blockStart", mobileBytes()).putLong("blockAt", now);
            // Die Wiederholung hält am ursprünglichen Sendezeitpunkt fest, damit
            // eine verspätete Bestätigung noch als Bestätigung erkannt wird.
            long pending = prefs.getLong("pendingSend", 0);
            if (!resend || pending == 0) edit.putLong("pendingSend", now);
            if (resend) edit.putLong("resendFor", pending > 0 ? pending : now);
            edit.apply();
        }
        rememberSend(reason);
        setAction(reason);
    }

    /** Kurzer Verlauf der letzten Sends (max. 3) für die Startseite. */
    private void rememberSend(String reason) {
        synchronized (prefs) {
            String h = prefs.getString("sendHistory", "");
            String[] parts = h.isEmpty() ? new String[0] : h.split("\\|");
            StringBuilder sb = new StringBuilder();
            for (int i = Math.max(0, parts.length - 2); i < parts.length; i++) {
                if (!parts[i].isEmpty()) sb.append(parts[i]).append('|');
            }
            String time = android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date());
            sb.append(time).append(' ').append(reason);
            prefs.edit().putString("sendHistory", sb.toString()).apply();
        }
    }

    private long mobileBytes() {
        long rx = TrafficStats.getMobileRxBytes();
        long tx = TrafficStats.getMobileTxBytes();
        return (rx < 0 ? 0 : rx) + (tx < 0 ? 0 : tx);
    }

    /** Zahlen im selben Format wie die gerade angezeigte Sprache. */
    private Locale uiLocale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    /** Widget/Kachel nur bei echter Wertänderung neu schreiben und wecken. */
    private void publishWidgetValues() {
        String speed = medianSpeed < 0 ? null : String.format(uiLocale(), "%.1f", medianSpeed);
        String block = blockMb < 0 ? null : String.format(uiLocale(), "%.0f", blockMb);
        if (java.util.Objects.equals(prefs.getString("wSpeed", null), speed)
                && java.util.Objects.equals(prefs.getString("wBlock", null), block)) return;
        long now = System.currentTimeMillis();
        boolean speedChanged = !java.util.Objects.equals(prefs.getString("wSpeed", null), speed);
        // Der Block ändert sich bei Downloads im Sekundentakt - das Widget
        // braucht das nicht oefter als einmal pro Minute.
        if (!speedChanged && now - prefs.getLong("wAt", 0) < 60000L) return;
        prefs.edit().putString("wSpeed", speed).putString("wBlock", block)
                .putLong("wAt", now).apply();
        NetzWidget.update(this);
    }

    private boolean isMobile() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected() && ni.getType() == ConnectivityManager.TYPE_MOBILE;
        } catch (Exception e) {
            return false;
        }
    }

    /** Kam seit {@code since} eine o2-Bestätigung? */
    private boolean confirmedSince(long since) {
        try (android.database.Cursor cur = getContentResolver().query(
                android.provider.Telephony.Sms.CONTENT_URI, new String[]{"_id"},
                "address LIKE ? AND body LIKE ? AND date > ?",
                new String[]{"%" + SMS_NUMBER + "%", "%Zusatzvolumen wurde erfolgreich aktiviert%",
                        String.valueOf(since)}, null)) {
            return cur != null && cur.getCount() > 0;
        } catch (Exception e) {
            return false;
        }
    }

    // Zählt o2s „Zusatzvolumen aktiviert“-Bestätigungen seit Mitternacht: je 1 GB.
    static int activationCount(Context ctx) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.set(java.util.Calendar.HOUR_OF_DAY, 0);
        c.set(java.util.Calendar.MINUTE, 0);
        c.set(java.util.Calendar.SECOND, 0);
        c.set(java.util.Calendar.MILLISECOND, 0);
        try (android.database.Cursor cur = ctx.getContentResolver().query(
                android.provider.Telephony.Sms.CONTENT_URI, new String[]{"_id"},
                "address LIKE ? AND body LIKE ? AND date >= ?",
                new String[]{"%" + SMS_NUMBER + "%", "%Zusatzvolumen wurde erfolgreich aktiviert%",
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
            TelephonyManager tm = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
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

    /**
     * Kleine Messung (200 KB). Läuft sie in die Zeitüberschreitung, wird aus
     * den schon empfangenen Bytes gerechnet - ein gedrosseltes Netz liefert
     * eben genau das: wenige Bytes in viel Zeit. Vorher galt so eine Messung
     * als „unbekannt“ und die Automatik hat nie ausgelöst.
     */
    private double measureSpeed() {
        HttpURLConnection c = null;
        long t0 = 0;
        long bytes = 0;
        try {
            URL url = new URL("https://speed.cloudflare.com/__down?bytes=200000");
            c = (HttpURLConnection) url.openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(5000);
            try (InputStream in = c.getInputStream()) {
                byte[] buf = new byte[16384];
                // Erster Block inkl. Verbindung/TLS holen - erst danach die Zeit
                // starten. Sonst drueckt der Handshake (bei 4G gern 100-400 ms)
                // die angezeigte Geschwindigkeit kuenstlich nach unten.
                int n = in.read(buf);
                if (n <= 0) return -1;
                bytes += n;
                t0 = System.nanoTime();
                long deadline = t0 + 6000000000L;
                while ((n = in.read(buf)) > 0) {
                    bytes += n;
                    // Harte Obergrenze: im gedrosselten Netz würde der Download sonst
                    // die ganze Messschleife blockieren. Was bis dahin kam, zählt.
                    if (System.nanoTime() > deadline) break;
                }
            }
            if (t0 == 0) return -1;
            double sec = (System.nanoTime() - t0) / 1e9;
            if (sec <= 0 || bytes <= 0) return -1;
            return bytes * 8.0 / sec / 1e6;
        } catch (Exception e) {
            // Zeitüberschreitung nach ein paar Bytes ist eine gültige, sehr
            // langsame Messung - genau der gedrosselte Zustand.
            if (t0 > 0) {
                double sec = (System.nanoTime() - t0) / 1e9;
                if (bytes > 20000 && sec > 0) return bytes * 8.0 / sec / 1e6;
            }
            return -1;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** SMS geht über die SIM, die auch die Daten hat - nicht blind über SIM 1. */
    private static SmsManager smsManager(Context ctx) {
        try {
            int sub = SubscriptionManager.getDefaultDataSubscriptionId();
            if (sub != SubscriptionManager.INVALID_SUBSCRIPTION_ID && sub > 0) {
                SmsManager sm = SmsManager.getSmsManagerForSubscriptionId(sub);
                if (sm != null) return sm;
            }
        } catch (Throwable ignored) {
        }
        return SmsManager.getDefault();
    }

    static boolean sendWeiter(Context ctx, boolean automatic) {
        boolean ok = false;
        String msg;
        try {
            SharedPreferences p = ctx.getSharedPreferences("netzmonitor", Context.MODE_PRIVATE);
            long now = System.currentTimeMillis();
            if (!automatic) {
                // Spam-Schutz: höchstens eine manuelle SMS pro Minute.
                long since = now - p.getLong("lastManual", 0);
                if (since < 60000L) {
                    postToast(ctx, ctx.getString(R.string.manual_wait_in, (60000L - since + 999) / 1000));
                    return false;
                }
                // Manuelle Sends laufen über dieselbe Buchführung wie automatische -
                // sonst kennt der Dienst sie nicht und schickt doppelt.
                synchronized (p) {
                    long[] win = SendBudget.rollWindow(now, p.getLong("hourStart", 0), p.getInt("hourCount", 0));
                    long hourStart = win[0];
                    int hourCount = (int) win[1];
                    if (hourCount >= SendBudget.MAX_PER_HOUR) {
                        postToast(ctx, ctx.getString(R.string.manual_wait));
                        return false;
                    }
                    long mb = 0;
                    try {
                        long rx = TrafficStats.getMobileRxBytes();
                        long tx = TrafficStats.getMobileTxBytes();
                        mb = (rx < 0 ? 0 : rx) + (tx < 0 ? 0 : tx);
                    } catch (Throwable ignored) {
                    }
                    p.edit().putLong("lastManual", now).putLong("hourStart", hourStart)
                            .putInt("hourCount", hourCount + 1)
                            .putLong("lastSend", now).putLong("pendingSend", now)
                            .putLong("blockStart", mb).putLong("blockAt", now).apply();
                }
            }
            PendingIntent sent = PendingIntent.getBroadcast(ctx, 0,
                    new Intent(ctx, SmsStatusReceiver.class), PendingIntent.FLAG_IMMUTABLE);
            smsManager(ctx).sendTextMessage(SMS_NUMBER, null, SMS_TEXT, sent, null);
            ok = true;
            msg = ctx.getString(automatic ? R.string.toast_sent_auto : R.string.toast_sent);
        } catch (Exception e) {
            // Rohe Exception-Texte sind für Nutzer nichts - ins Log damit.
            android.util.Log.w("netzmonitor", "SMS-Versand fehlgeschlagen", e);
            msg = ctx.getString(R.string.action_send_failed);
        }
        // Der Dienst läuft in einem eigenen Thread: Toasts nur über den Haupt-Thread zeigen.
        postToast(ctx, msg);
        return ok;
    }

    private static void postToast(Context ctx, String msg) {
        new android.os.Handler(android.os.Looper.getMainLooper())
                .post(() -> Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show());
    }

    @Override
    public void onDestroy() {
        running = false;
        startedAt = 0;
        if (worker != null) worker.interrupt();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
