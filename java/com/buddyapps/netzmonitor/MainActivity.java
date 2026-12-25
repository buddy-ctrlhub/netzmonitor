package com.buddyapps.netzmonitor;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {

    // Ruhige, helle Fläche wie beim ALDI-Nachbucher; Blau bleibt die o2-Farbe.
    private static final int BG = 0xFFF4F5F7;
    private static final int CARD = 0xFFFFFFFF;
    private static final int SURFACE = 0xFFF7F8FC;
    private static final int INK = 0xFF16161A;
    private static final int MUTED = 0xFF565C6E;
    private static final int ACCENT = 0xFF0019A5;
    private static final int ACCENT_SOFT = 0xFFE8ECFF;
    private static final int LINE = 0xFFE3E6EF;
    private static final int GREEN = 0xFF166534;
    private static final int DANGER = 0xFFB3261E;

    private TextView speedValue;
    private TextView pingValue;
    private TextView dataValue;
    private TextView netChip;
    private TextView addedValue;
    private TextView addedCaption;
    private TextView blockValue;
    private TextView blockOf;
    private TextView lastValue;
    private TextView unknownValue;
    private TextView notifyStatus;
    private SharedPreferences prefs;
    private NetzChart chart;
    private String lastHistory;
    private TextView blockMeta;
    private TextView sendLog;
    private TextView serviceState;
    private TextView serviceStatus;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            set(netChip, MonitorService.net);
            set(pingValue, MonitorService.ping < 0 ? "…" : MonitorService.ping + " ms");
            set(speedValue, MonitorService.medianSpeed < 0 ? "…"
                    : String.format(uiLocale(), "%.2f", MonitorService.medianSpeed));
            String hist = prefs.getString("speedHistory", "");
            if (chart != null && !hist.equals(lastHistory)) { lastHistory = hist; chart.setHistory(hist); }
            set(dataValue, MonitorService.gb < 0 ? "…"
                    : getString(R.string.data_fmt, String.format(uiLocale(), "%.2f", MonitorService.gb)));
            set(blockValue, MonitorService.blockMb < 0 ? "…"
                    : getString(R.string.block_mb_fmt,
                    String.format(uiLocale(), "%.0f", MonitorService.blockMb)));
            set(blockOf, MonitorService.blockMb < 0 ? "" : getString(R.string.block_of_fmt));

            // Nur frische Aktionen zeigen - sonst steht der letzte Zustand ewig da.
            String action = System.currentTimeMillis() - MonitorService.lastActionAt < 120000
                    ? MonitorService.lastAction : "";
            // Alte SMS-Rückmeldung nicht ewig neben dem aktuellen Zustand zeigen.
            String sms = System.currentTimeMillis() - prefs.getLong("smsResultAt", 0) < 120000
                    ? prefs.getString("smsResult", "") : "";
            String status = action;
            if (!sms.isEmpty()) status = status.isEmpty() ? sms : status + " · " + sms;
            set(lastValue, status);
            lastValue.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
            lastValue.setTextColor(action.equals(getString(R.string.action_ok)) ? GREEN : ACCENT);

            String unknown = prefs.getString("lastUnknown", "");
            set(unknownValue, unknown.isEmpty() ? ""
                    : getString(R.string.unknown_fmt, unknown));
            unknownValue.setVisibility(unknown.isEmpty() ? View.GONE : View.VISIBLE);

            java.text.DateFormat tf = android.text.format.DateFormat.getTimeFormat(MainActivity.this);
            long blockAt = prefs.getLong("blockAt", 0);
            long lastConfirm = prefs.getLong("lastConfirm", 0);
            StringBuilder meta = new StringBuilder();
            if (blockAt > 0) meta.append(getString(R.string.block_started, tf.format(new java.util.Date(blockAt))));
            if (lastConfirm > 0) {
                if (meta.length() > 0) meta.append(" · ");
                meta.append(getString(R.string.last_confirm, tf.format(new java.util.Date(lastConfirm))));
            }
            set(blockMeta, meta.toString());

            // Nur den letzten Sende-Eintrag zeigen - kein dreifach wiederholter Verlauf.
            String sendHist = prefs.getString("sendHistory", "");
            int cut = sendHist.lastIndexOf('|');
            String lastSend = cut >= 0 ? sendHist.substring(cut + 1) : sendHist;
            lastSend = lastSend.isEmpty() ? "" : getString(R.string.last_send_fmt, lastSend);
            set(sendLog, lastSend);
            sendLog.setVisibility(lastSend.isEmpty() ? View.GONE : View.VISIBLE);

            long started = MonitorService.startedAt;
            if (serviceState != null) {
                boolean running = started > 0;
                set(serviceState, running
                        ? getString(R.string.service_running, tf.format(new java.util.Date(started)))
                        : getString(R.string.service_off));
                serviceState.setTextColor(MUTED);
                if (serviceStatus != null) {
                    serviceStatus.setText(running ? getString(R.string.state_on) : getString(R.string.state_off));
                    serviceStatus.setTextColor(running ? GREEN : MUTED);
                }
            }
            handler.postDelayed(this, 1000);
        }
    };

    // Only touch a TextView when the text really changed: each setText relayouts otherwise.
    // Einstellungen: ruhiges Blatt von unten, jeder Schalter wirkt sofort.
    private void showSettings() {
        android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(20), dp(10), dp(20), dp(18));
        sheet.setBackground(rounded(CARD, 28, false));

        View handle = new View(this);
        handle.setBackground(rounded(0xFFD4D8E3, 100, false));
        LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(dp(40), dp(4));
        handleParams.gravity = Gravity.CENTER_HORIZONTAL;
        sheet.addView(handle, handleParams);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams headParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        headParams.topMargin = dp(8);
        TextView title = new TextView(this);
        title.setText(R.string.settings_title);
        title.setTextSize(22);
        title.setTextColor(ACCENT);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        title.setLetterSpacing(-0.01f);
        heading(title);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextSize(18);
        close.setTextColor(MUTED);
        close.setGravity(Gravity.CENTER);
        close.setMinWidth(dp(48));
        close.setMinHeight(dp(48));
        close.setFocusable(true);
        close.setContentDescription(getString(R.string.settings_done));
        close.setBackground(circleRipple());
        close.setOnClickListener(v -> d.dismiss());
        head.addView(close);
        sheet.addView(head, headParams);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, 0, 0, dp(4));

        // Allgemein
        addSection(box, getString(R.string.settings_general));
        LinearLayout general = group();
        addSwitch(general, "auto", getString(R.string.auto_check),
                getString(R.string.auto_check_sub), false);
        divider(general);

        LinearLayout speedBox = new LinearLayout(this);
        speedBox.setOrientation(LinearLayout.VERTICAL);
        speedBox.setPadding(0, dp(8), 0, dp(10));
        TextView lbl = new TextView(this);
        lbl.setText(R.string.settings_speed_interval);
        lbl.setTextSize(15);
        lbl.setTextColor(INK);
        speedBox.addView(lbl);

        String[] names = {getString(R.string.speed_default), getString(R.string.speed_off),
                getString(R.string.speed_5min), getString(R.string.speed_15min), getString(R.string.speed_30min)};
        long[] vals = {-1L, 0L, 300000L, 900000L, 1800000L};
        long cur = prefs.getLong("speedEvery", -1);
        Spinner sp = new Spinner(this);
        // Eigene Zeilen mit festen Farben: die Standard-Spinner-Zeile war je nach
        // Geräte-Theme weiß auf weiß und zeigte die Auswahl nicht an.
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this, 0, names) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView t = convertView instanceof TextView ? (TextView) convertView : new TextView(MainActivity.this);
                t.setText(getItem(position));
                t.setTextSize(15);
                t.setTextColor(INK);
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setPadding(dp(12), 0, dp(40), 0);
                t.setMinHeight(dp(48));
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setBackground(null);
                return t;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView t = convertView instanceof TextView ? (TextView) convertView : new TextView(MainActivity.this);
                t.setText(getItem(position));
                t.setTextSize(15);
                t.setTextColor(INK);
                t.setGravity(Gravity.CENTER_VERTICAL);
                t.setPadding(dp(14), 0, dp(14), 0);
                t.setMinHeight(dp(48));
                t.setBackgroundColor(CARD);
                return t;
            }
        };
        sp.setAdapter(ad);
        int sel = 0;
        for (int i = 0; i < vals.length; i++) if (cur == vals[i]) sel = i;
        sp.setSelection(sel);
        // Der erste Callback kommt vom Aufbau selbst - er darf die Einstellung nicht überschreiben.
        final boolean[] initialCallback = {true};
        sp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View v, int pos, long id) {
                if (initialCallback[0]) {
                    initialCallback[0] = false;
                    return;
                }
                if (vals[pos] < 0) prefs.edit().remove("speedEvery").apply();
                else prefs.edit().putLong("speedEvery", vals[pos]).apply();
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });
        sp.setPopupBackgroundDrawable(rounded(CARD, 14, true));
        sp.setDropDownVerticalOffset(dp(4));
        // Eigener Rahmen um Spinner samt Pfeil: sonst liegt der Standardpfeil
        // außerhalb des abgerundeten Feldes.
        sp.setBackground(null);
        FrameLayout field = new FrameLayout(this);
        field.setBackground(rounded(SURFACE, 12, true));
        field.addView(sp, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView arrow = new TextView(this);
        arrow.setText("▾");
        arrow.setTextSize(16);
        arrow.setTextColor(MUTED);
        arrow.setGravity(Gravity.CENTER);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams arrowParams = new FrameLayout.LayoutParams(
                dp(40), ViewGroup.LayoutParams.MATCH_PARENT);
        arrowParams.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        field.addView(arrow, arrowParams);
        LinearLayout.LayoutParams spParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        spParams.topMargin = dp(8);
        speedBox.addView(field, spParams);
        TextView speedNote = new TextView(this);
        speedNote.setText(R.string.speed_interval_note);
        speedNote.setTextSize(12);
        speedNote.setTextColor(MUTED);
        speedNote.setPadding(0, dp(6), 0, 0);
        speedBox.addView(speedNote);
        general.addView(speedBox);
        box.addView(general, matchWrap(dp(2)));

        // Datenhinweis direkt unter der Gruppe statt als eigene Sektion.
        TextView dataNote = new TextView(this);
        dataNote.setText(R.string.settings_note);
        dataNote.setTextSize(12);
        dataNote.setTextColor(MUTED);
        dataNote.setLineSpacing(0, 1.3f);
        dataNote.setPadding(dp(4), dp(8), dp(4), 0);
        box.addView(dataNote);

        // Hintergrund
        addSection(box, getString(R.string.section_background));
        LinearLayout background = group();

        // Dienststatus als ruhige Zeile mit Zustand rechts.
        LinearLayout serviceRow = new LinearLayout(this);
        serviceRow.setOrientation(LinearLayout.HORIZONTAL);
        serviceRow.setGravity(Gravity.CENTER_VERTICAL);
        serviceRow.setMinimumHeight(dp(56));
        serviceRow.setPadding(0, dp(6), 0, dp(6));
        LinearLayout serviceText = new LinearLayout(this);
        serviceText.setOrientation(LinearLayout.VERTICAL);
        TextView serviceTitle = new TextView(this);
        serviceTitle.setText(R.string.service_row);
        serviceTitle.setTextSize(15);
        serviceTitle.setTextColor(INK);
        serviceText.addView(serviceTitle);
        serviceState = new TextView(this);
        serviceState.setTextSize(12);
        serviceState.setTextColor(MUTED);
        serviceState.setPadding(0, dp(2), 0, 0);
        java.text.DateFormat tf = android.text.format.DateFormat.getTimeFormat(this);
        long started = MonitorService.startedAt;
        serviceState.setText(started > 0
                ? getString(R.string.service_running, tf.format(new java.util.Date(started)))
                : getString(R.string.service_off));
        serviceText.addView(serviceState);
        serviceRow.addView(serviceText, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        serviceStatus = new TextView(this);
        serviceStatus.setText(started > 0 ? getString(R.string.state_on) : getString(R.string.state_off));
        serviceStatus.setTextColor(started > 0 ? GREEN : MUTED);
        serviceStatus.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        serviceStatus.setGravity(Gravity.CENTER);
        serviceStatus.setTextSize(13);
        LinearLayout.LayoutParams serviceTrailParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        serviceTrailParams.setMarginStart(dp(8));
        serviceRow.addView(serviceStatus, serviceTrailParams);
        background.addView(serviceRow);
        divider(background);

        notifyStatus = addAction(background, getString(R.string.notify_row),
                getString(R.string.notify_row_sub), "›", MUTED, () -> {
                    if (SmsNotifyListener.enabled(this)) {
                        Toast.makeText(this, R.string.notify_toast_on, Toast.LENGTH_SHORT).show();
                    } else {
                        startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                    }
                });
        refreshNotifyBtn();
        divider(background);

        final boolean batteryOk = ((android.os.PowerManager) getSystemService(POWER_SERVICE))
                .isIgnoringBatteryOptimizations(getPackageName());
        addAction(background, getString(R.string.battery_row), getString(R.string.battery_row_sub),
                batteryOk ? getString(R.string.state_on) : "›", batteryOk ? GREEN : MUTED, () -> {
                    android.os.PowerManager pm =
                            (android.os.PowerManager) getSystemService(POWER_SERVICE);
                    if (pm.isIgnoringBatteryOptimizations(getPackageName())) {
                        Toast.makeText(this, R.string.battery_toast_on, Toast.LENGTH_SHORT).show();
                    } else {
                        startActivity(new Intent(
                                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                android.net.Uri.parse("package:" + getPackageName())));
                    }
                });
        box.addView(background, matchWrap(dp(2)));

        ScrollView sc = new ScrollView(this);
        sc.setFillViewport(false);
        sc.setClipToPadding(false);
        sc.addView(box);
        LinearLayout.LayoutParams scParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scParams.topMargin = dp(2);
        sheet.addView(sc, scParams);

        View footLine = new View(this);
        footLine.setBackgroundColor(LINE);
        LinearLayout.LayoutParams footLineParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        footLineParams.topMargin = dp(12);
        sheet.addView(footLine, footLineParams);

        Button done = new Button(this);
        done.setText(R.string.settings_done);
        done.setTextSize(16);
        done.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        done.setGravity(Gravity.CENTER);
        done.setTextColor(Color.WHITE);
        done.setAllCaps(false);
        done.setStateListAnimator(null);
        done.setMinHeight(dp(52));
        done.setMinimumHeight(dp(52));
        done.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF),
                rounded(ACCENT, 16, false), null));
        pressFeedback(done);
        done.setOnClickListener(v -> d.dismiss());
        sheet.addView(done, matchWrap(dp(10)));

        d.setContentView(sheet, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.setDimAmount(0.45f);
            w.setGravity(Gravity.BOTTOM);
        }
        // Kompakte Höhe: so hoch wie der Inhalt, höchstens 90 % des Bildschirms.
        // Der ScrollView mit Gewicht 1 bleibt dabei scrollbar, wenn es doch länger wird.
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        box.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1, screenW - dp(40)),
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int desired = dp(10) + dp(4) + dp(8) + dp(48) + dp(2)
                + box.getMeasuredHeight() + dp(12) + dp(1) + dp(10) + dp(52) + dp(18) + dp(8);
        int h = Math.min(desired, (int) (screenH * 0.9f));
        if (w != null) w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, h);
        d.setOnDismissListener(x -> {
            serviceState = null;
            serviceStatus = null;
            notifyStatus = null;
        });
        d.show();
    }

    private void addSection(LinearLayout box, String title) {
        TextView t = new TextView(this);
        t.setText(title.toUpperCase(uiLocale()));
        t.setTextSize(11);
        t.setTextColor(ACCENT);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        if (getResources().getConfiguration().getLayoutDirection() != View.LAYOUT_DIRECTION_RTL) {
            t.setLetterSpacing(0.08f);
        }
        t.setPadding(dp(4), dp(18), dp(4), dp(6));
        heading(t);
        box.addView(t);
    }

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setPadding(dp(14), dp(2), dp(14), dp(2));
        g.setBackground(rounded(SURFACE, 16, true));
        return g;
    }

    private void divider(LinearLayout group) {
        View line = new View(this);
        line.setBackgroundColor(LINE);
        group.addView(line, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
    }

    // Schalter-Zeile in einer ruhigen Gruppe, optional mit kurzer Erklaerung.
    private void addSwitch(LinearLayout group, String key, String label, String subtitle, boolean def) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(0, dp(6), 0, dp(6));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15);
        t.setTextColor(INK);
        text.addView(t);
        if (subtitle != null) {
            TextView sub = new TextView(this);
            sub.setText(subtitle);
            sub.setTextSize(12);
            sub.setTextColor(MUTED);
            sub.setPadding(0, dp(2), 0, 0);
            text.addView(sub);
        }
        row.addView(text, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.Switch sw = new android.widget.Switch(this);
        boolean on = prefs.getBoolean(key, def);
        sw.setChecked(on);
        sw.setContentDescription(label + (subtitle == null ? "" : ", " + subtitle));
        tintSwitch(sw, on);
        sw.setOnCheckedChangeListener((b, c) -> {
            prefs.edit().putBoolean(key, c).apply();
            tintSwitch(sw, c);
            if ("auto".equals(key)) {
                Intent svc = new Intent(this, MonitorService.class);
                if (c) startForegroundService(svc);
                else stopService(svc);
            }
        });
        row.addView(sw);
        group.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    // Antippbare Zeile mit Titel, Erklärung und Zustand rechts.
    private TextView addAction(LinearLayout group, String title, String subtitle,
                               String trailingText, int trailingColor, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(0, dp(6), 0, dp(6));
        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(INK);
        text.addView(t);
        if (subtitle != null) {
            TextView sub = new TextView(this);
            sub.setText(subtitle);
            sub.setTextSize(12);
            sub.setTextColor(MUTED);
            sub.setPadding(0, dp(2), 0, 0);
            text.addView(sub);
        }
        row.addView(text, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView trail = new TextView(this);
        trail.setText(trailingText);
        trail.setTextColor(trailingColor);
        trail.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        trail.setGravity(Gravity.CENTER);
        trail.setTextSize(trailingText != null && trailingText.startsWith("✓") ? 13 : 20);
        LinearLayout.LayoutParams trailParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trailParams.setMarginStart(dp(8));
        row.addView(trail, trailParams);
        if (action != null) {
            row.setFocusable(true);
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x140019A5), null,
                    rounded(ACCENT, 12, false)));
            row.setOnClickListener(v -> action.run());
        }
        group.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return trail;
    }

    private void tintSwitch(android.widget.Switch sw, boolean on) {
        sw.setThumbTintList(ColorStateList.valueOf(on ? ACCENT : 0xFFBDBDBD));
        sw.setTrackTintList(ColorStateList.valueOf(on ? 0x4D0019A5 : 0x30808080));
    }

    private static void set(TextView v, String s) {
        if (!s.contentEquals(v.getText())) v.setText(s);
    }

    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Zahlen im selben Format wie die gerade angezeigte Sprache. */
    private Locale uiLocale() {
        return getResources().getConfiguration().getLocales().get(0);
    }

    private GradientDrawable rounded(int color, float radiusDp, boolean stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        if (stroke) d.setStroke(dp(1), LINE);
        return d;
    }

    // Überschriften auch für TalkBack als solche markieren (ab Android 9).
    private static void heading(TextView t) {
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
    }

    // Bei abgeschalteten Animationen bleibt auch das Ankippen der Knöpfe aus.
    private boolean motionEnabled() {
        return android.provider.Settings.Global.getFloat(getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f;
    }

    private void pressFeedback(Button b) {
        b.setOnTouchListener((v, e) -> {
            if (!motionEnabled()) return false;
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(110).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                    break;
            }
            return false;
        });
    }

    private RippleDrawable circleRipple() {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(0x220019A5), null, mask);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("netzmonitor", MODE_PRIVATE);
        MonitorService.migratePrefs(prefs);

        // Feste Fußleiste: „Weiter“ bleibt immer erreichbar.
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        // Ab Android 15 wird randlos gezeichnet: Systemleisten selbst einrechnen
        // und ihre Symbole dunkel halten - die App ist immer hell.
        page.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            v.setPadding(0, top, 0, bottom);
            return insets;
        });
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));
        scroll.addView(root);
        page.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Kopfzeile: Titel, Netz-Chip, Zahnrad.
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(getString(R.string.app_name));
        title.setTextSize(26);
        title.setTextColor(ACCENT);
        title.setLetterSpacing(-0.02f);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        heading(title);
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        netChip = new TextView(this);
        netChip.setText("…");
        netChip.setTextSize(12);
        netChip.setTextColor(ACCENT);
        netChip.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        if (getResources().getConfiguration().getLayoutDirection() != View.LAYOUT_DIRECTION_RTL) {
            netChip.setLetterSpacing(0.04f);
        }
        netChip.setGravity(Gravity.CENTER);
        netChip.setPadding(dp(12), dp(6), dp(12), dp(6));
        netChip.setMinHeight(dp(34));
        netChip.setBackground(rounded(ACCENT_SOFT, 100, false));
        netChip.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        header.addView(netChip);
        // Zahnrad: Einstellungen.
        TextView gear = new TextView(this);
        gear.setText("⚙");
        gear.setTextSize(22);
        gear.setTextColor(ACCENT);
        gear.setGravity(Gravity.CENTER);
        gear.setMinWidth(dp(48));
        gear.setMinHeight(dp(48));
        gear.setFocusable(true);
        gear.setContentDescription(getString(R.string.settings_title));
        gear.setBackground(circleRipple());
        gear.setOnClickListener(v -> showSettings());
        LinearLayout.LayoutParams gearParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gearParams.setMarginStart(dp(4));
        header.addView(gear, gearParams);
        root.addView(header, matchWrap(0));

        // Blaue Karte: aktuelle Download-Geschwindigkeit und Verlauf.
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(20), dp(20), dp(16));
        hero.setBackground(rounded(ACCENT, 24, false));
        TextView heroLabel = label(getString(R.string.label_speed));
        heroLabel.setTextColor(0xB3FFFFFF);
        hero.addView(heroLabel);
        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        speedRow.setGravity(Gravity.BOTTOM);
        speedValue = new TextView(this);
        speedValue.setText("–");
        speedValue.setTextSize(50);
        speedValue.setTextColor(Color.WHITE);
        speedValue.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        speedValue.setFontFeatureSettings("tnum");
        speedValue.setLetterSpacing(-0.03f);
        speedValue.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        speedRow.addView(speedValue);
        TextView unit = new TextView(this);
        unit.setText(getString(R.string.unit_down));
        unit.setTextSize(15);
        unit.setTextColor(0xCCFFFFFF);
        unit.setPadding(0, 0, 0, dp(10));
        speedRow.addView(unit);
        LinearLayout.LayoutParams speedRowParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        speedRowParams.topMargin = dp(4);
        hero.addView(speedRow, speedRowParams);
        chart = new NetzChart(this);
        LinearLayout.LayoutParams chartParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(88));
        chartParams.topMargin = dp(8);
        hero.addView(chart, chartParams);
        root.addView(hero, matchWrap(dp(16)));

        // Ping und Verbrauch nebeneinander.
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout pingCard = card(getString(R.string.label_ping));
        pingValue = (TextView) pingCard.getChildAt(1);
        LinearLayout dataCard = card(getString(R.string.label_data));
        dataValue = (TextView) dataCard.getChildAt(1);
        TextView since = new TextView(this);
        since.setText(getString(R.string.caption_since_reboot));
        since.setTextSize(12);
        since.setTextColor(MUTED);
        since.setPadding(0, dp(2), 0, 0);
        dataCard.addView(since);
        row.addView(pingCard, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        gap.setMarginStart(dp(12));
        row.addView(dataCard, gap);
        root.addView(row, matchWrap(dp(16)));

        // Heute nachgebucht.
        LinearLayout addedCard = card(getString(R.string.label_added));
        addedValue = (TextView) addedCard.getChildAt(1);
        addedCaption = new TextView(this);
        addedCaption.setTextSize(12);
        addedCaption.setTextColor(MUTED);
        addedCaption.setPadding(0, dp(2), 0, 0);
        addedCard.addView(addedCaption);
        root.addView(addedCard, matchWrap(dp(16)));

        // Aktueller 1-GB-Block.
        LinearLayout blockCard = card(getString(R.string.label_block));
        blockValue = (TextView) blockCard.getChildAt(1);
        blockOf = new TextView(this);
        blockOf.setTextSize(13);
        blockOf.setTextColor(MUTED);
        blockOf.setFontFeatureSettings("tnum");
        blockOf.setPadding(0, dp(2), 0, 0);
        blockCard.addView(blockOf);
        TextView blockHint = new TextView(this);
        blockHint.setText(getString(R.string.block_hint));
        blockHint.setTextSize(12);
        blockHint.setTextColor(MUTED);
        blockHint.setLineSpacing(0, 1.3f);
        blockHint.setPadding(0, dp(10), 0, 0);
        blockCard.addView(blockHint);
        blockMeta = new TextView(this);
        blockMeta.setTextSize(12);
        blockMeta.setTextColor(MUTED);
        blockMeta.setPadding(0, dp(6), 0, 0);
        blockCard.addView(blockMeta);
        sendLog = new TextView(this);
        sendLog.setTextSize(12);
        sendLog.setTextColor(MUTED);
        sendLog.setLineSpacing(0, 1.3f);
        sendLog.setPadding(0, dp(6), 0, 0);
        sendLog.setVisibility(View.GONE);
        blockCard.addView(sendLog);
        lastValue = new TextView(this);
        lastValue.setText("–");
        lastValue.setTextSize(13);
        lastValue.setTextColor(ACCENT);
        lastValue.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        lastValue.setPadding(0, dp(8), 0, 0);
        blockCard.addView(lastValue);
        unknownValue = new TextView(this);
        unknownValue.setTextSize(13);
        unknownValue.setTextColor(DANGER);
        unknownValue.setLineSpacing(0, 1.3f);
        unknownValue.setPadding(0, dp(8), 0, 0);
        unknownValue.setVisibility(View.GONE);
        blockCard.addView(unknownValue);
        root.addView(blockCard, matchWrap(dp(16)));

        // Fußleiste: die eine Hauptaktion.
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setBackgroundColor(BG);
        View footLine = new View(this);
        footLine.setBackgroundColor(LINE);
        footer.addView(footLine, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setPadding(dp(20), dp(12), dp(20), dp(12));

        Button sendBtn = new Button(this);
        sendBtn.setText(getString(R.string.btn_send_weiter));
        sendBtn.setTextSize(17);
        sendBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        sendBtn.setGravity(Gravity.CENTER);
        sendBtn.setTextColor(Color.WHITE);
        sendBtn.setAllCaps(false);
        sendBtn.setStateListAnimator(null);
        sendBtn.setMinHeight(dp(56));
        sendBtn.setMinimumHeight(dp(56));
        sendBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF),
                rounded(ACCENT, 16, false), null));
        pressFeedback(sendBtn);
        sendBtn.setOnClickListener(v -> {
            if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, R.string.err_sms_permission, Toast.LENGTH_LONG).show();
                // Fragt Android nicht mehr, führt nur der Weg über die App-Einstellungen weiter.
                if (shouldShowRequestPermissionRationale(Manifest.permission.SEND_SMS)) {
                    requestPermissions(new String[]{Manifest.permission.SEND_SMS}, 1);
                } else {
                    startActivity(new android.content.Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:" + getPackageName())));
                }
                return;
            }
            MonitorService.sendWeiter(this, false);
            handler.postDelayed(this::updateAdded, 3000);
        });
        actions.addView(sendBtn, matchWrap(0));
        footer.addView(actions);
        page.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(page);

        java.util.ArrayList<String> missing = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.SEND_SMS);
        }
        if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.READ_SMS);
        }
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.READ_PHONE_STATE);
        }
        // Ohne Benachrichtigungs-Erlaubnis bleibt der Dienst ab Android 13 unsichtbar.
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!missing.isEmpty()) {
            requestPermissions(missing.toArray(new String[0]), 1);
        }
        if (prefs.getBoolean("auto", false)) {
            startForegroundService(new Intent(this, MonitorService.class));
        }
        checkUpdate();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        boolean denied = false;
        for (int r : results) if (r != PackageManager.PERMISSION_GRANTED) denied = true;
        if (denied) {
            Toast.makeText(this, R.string.err_sms_permission, Toast.LENGTH_LONG).show();
            // Dauerhaft verweigert: Android zeigt dann keinen Dialog mehr - nur die Einstellungen helfen.
            if (!shouldShowRequestPermissionRationale(Manifest.permission.SEND_SMS)) {
                Toast.makeText(this, R.string.err_permission_settings, Toast.LENGTH_LONG).show();
            }
        }
        // Vorher blieb die UI nach einer Ablehnung bis zum nächsten Start stale.
        refreshNotifyBtn();
        updateAdded();
    }

    // Fragt nach, wenn im Repo eine neuere versionCode steht als die installierte.
    private void checkUpdate() {
        // Ein Netzabruf pro Start ist zu viel: höchstens einmal pro Tag nachsehen.
        long lastCheck = prefs.getLong("updateCheckedAt", 0);
        if (System.currentTimeMillis() - lastCheck < 24 * 3600 * 1000L) return;
        prefs.edit().putLong("updateCheckedAt", System.currentTimeMillis()).apply();
        new Thread(() -> {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(
                        "https://raw.githubusercontent.com/buddy-ctrlhub/netzmonitor/main/app.properties").openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                StringBuilder sb = new StringBuilder();
                try (java.io.BufferedReader r = new java.io.BufferedReader(
                        new java.io.InputStreamReader(c.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line).append('\n');
                }
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("versionCode=(\\d+)").matcher(sb);
                if (!m.find()) return;
                int remote = Integer.parseInt(m.group(1));
                android.content.pm.PackageInfo pi = getPackageManager()
                        .getPackageInfo(getPackageName(), 0);
                int local = android.os.Build.VERSION.SDK_INT >= 28
                        ? (int) pi.getLongVersionCode() : pi.versionCode;
                if (remote > local) {
                    if (prefs.getInt("updateSkip", -1) == remote) return;
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        new android.app.AlertDialog.Builder(this)
                                .setTitle(R.string.update_title)
                                .setMessage(getString(R.string.update_msg, remote, local))
                                .setPositiveButton(R.string.update_open, (d, w) -> startActivity(
                                        new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                                                "https://github.com/buddy-ctrlhub/netzmonitor/releases"))))
                                .setNegativeButton(R.string.update_later, null)
                                .setNeutralButton(R.string.update_never,
                                        (d, w) -> prefs.edit().putInt("updateSkip", remote).apply())
                                .show();
                    });
                }
            } catch (Exception e) {
                android.util.Log.w("NetzMonitor", "Update-Check fehlgeschlagen", e);
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshNotifyBtn();
        handler.post(refresh);
        updateAdded();
    }

    // Zeigt in der Einstellungszeile, ob der 80112-Zugriff schon erlaubt ist.
    private void refreshNotifyBtn() {
        if (notifyStatus == null) return;
        boolean on = SmsNotifyListener.enabled(this);
        notifyStatus.setText(on ? getString(R.string.state_on) : "›");
        notifyStatus.setTextColor(on ? GREEN : MUTED);
    }

    private void updateAdded() {
        if (checkSelfPermission(Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            addedValue.setText(R.string.err_sms_permission);
            addedCaption.setText("");
            return;
        }
        int n = MonitorService.activationCount(this);
        addedValue.setText(n < 0 ? "…" : getString(R.string.added_gb, n));
        addedCaption.setText(n < 0 ? "" : n == 0
                ? getString(R.string.added_none) : getString(R.string.added_count, String.valueOf(n)));
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private LinearLayout.LayoutParams matchWrap(int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = topMargin;
        return p;
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s.toUpperCase(uiLocale()));
        t.setTextSize(11);
        t.setTextColor(MUTED);
        // Buchstabenabstand hilft nur lateinischen Schriftzeichen; Arabisch wird dadurch zerrissen.
        if (getResources().getConfiguration().getLayoutDirection() != View.LAYOUT_DIRECTION_RTL) {
            t.setLetterSpacing(0.08f);
        }
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }

    private LinearLayout card(String labelText) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(16), dp(20), dp(16));
        c.setBackground(rounded(CARD, 22, true));
        c.setMinimumHeight(dp(96));
        c.addView(label(labelText));
        TextView value = new TextView(this);
        value.setText("–");
        value.setTextSize(24);
        value.setTextColor(INK);
        value.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        value.setFontFeatureSettings("tnum");
        value.setLetterSpacing(-0.02f);
        value.setPadding(0, dp(6), 0, 0);
        c.addView(value);
        return c;
    }
}
