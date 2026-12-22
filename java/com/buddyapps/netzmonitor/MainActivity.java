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
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {

    private static final int BG = 0xFFF7F7F4;
    private static final int CARD = 0xFFFFFFFF;
    private static final int INK = 0xFF16161A;
    private static final int MUTED = 0xFF6E6E68; // 4.6:1 auf Weiß - der alte Grauton lag unter WCAG 4.5:1
    private static final int ACCENT = 0xFF0019A5;
    private static final int LINE = 0xFFE8E8E3;

    private TextView speedValue;
    private TextView pingValue;
    private TextView dataValue;
    private TextView netChip;
    private TextView addedValue;
    private TextView addedCaption;
    private TextView blockValue;
    private TextView lastValue;
    private TextView unknownValue;
    private TextView upValue;
    private Button notifyBtn;
    private CheckBox autoBox;
    private SharedPreferences prefs;
    private NetzChart chart;
    private String lastHistory;
    private TextView blockMeta;
    private TextView sendLog;
    private TextView serviceState;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            set(netChip, MonitorService.net);
            set(pingValue, MonitorService.ping < 0 ? "…" : MonitorService.ping + " ms");
            set(speedValue, MonitorService.medianSpeed < 0 ? "…"
                    : String.format(uiLocale(), "%.2f", MonitorService.medianSpeed));
            set(upValue, getString(R.string.fmt_up, MonitorService.upSpeed < 0 ? "…"
                    : String.format(uiLocale(), "%.2f", MonitorService.upSpeed)));
            String hist = prefs.getString("speedHistory", "");
            if (chart != null && !hist.equals(lastHistory)) { lastHistory = hist; chart.setHistory(hist); }
            set(dataValue, MonitorService.gb < 0 ? "…"
                    : getString(R.string.data_fmt, String.format(uiLocale(), "%.2f", MonitorService.gb)));
            set(blockValue, MonitorService.blockMb < 0 ? "…"
                    : getString(R.string.block_fmt,
                    String.format(uiLocale(), "%.0f", MonitorService.blockMb)));
            // Nur frische Aktionen zeigen - sonst steht der letzte Zustand ewig da.
            String action = System.currentTimeMillis() - MonitorService.lastActionAt < 120000
                    ? MonitorService.lastAction : "";
            // Alte SMS-Rückmeldung nicht ewig neben dem aktuellen Zustand zeigen.
            String sms = System.currentTimeMillis() - prefs.getLong("smsResultAt", 0) < 120000
                    ? prefs.getString("smsResult", "") : "";
            set(lastValue, action + (sms.isEmpty() ? "" : " · " + sms));
            String unknown = prefs.getString("lastUnknown", "");
            set(unknownValue, unknown.isEmpty() ? ""
                    : getString(R.string.unknown_fmt, unknown));
            unknownValue.setVisibility(unknown.isEmpty() ? ViewGroup.GONE : ViewGroup.VISIBLE);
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
            set(sendLog, prefs.getString("sendHistory", "").replace('|', '\n'));
            long started = MonitorService.startedAt;
            set(serviceState, started > 0
                    ? getString(R.string.service_running, tf.format(new java.util.Date(started)))
                    : getString(R.string.service_off));
            handler.postDelayed(this, 1000);
        }
    };

    // Only touch a TextView when the text really changed: each setText relayouts otherwise.
    // Einstellungen: alles, was die App kann, in einem Dialog - sofort wirksam.
    private void showSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), dp(8));

        TextView head = new TextView(this);
        head.setText(R.string.settings_general);
        head.setTextSize(12);
        head.setTextColor(ACCENT);
        head.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        head.setPadding(0, dp(8), 0, dp(4));
        box.addView(head);
        // Automatik direkt hier umschaltbar - gleicher Schalter wie auf dem Hauptbildschirm.
        addSetting(box, "auto", getString(R.string.auto_check), false);

        TextView lbl = new TextView(this);
        lbl.setText(R.string.settings_speed_interval);
        lbl.setTextSize(15);
        lbl.setTextColor(INK);
        box.addView(lbl);

        String[] names = {getString(R.string.speed_default), getString(R.string.speed_off), getString(R.string.speed_1min), getString(R.string.speed_5min), getString(R.string.speed_15min)};
        long[] vals = {-1L, 0L, 60000L, 300000L, 900000L};
        long cur = prefs.getLong("speedEvery", -1);
        android.widget.Spinner sp = new android.widget.Spinner(this);
        android.widget.ArrayAdapter<String> ad = new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, names);
        sp.setAdapter(ad);
        int sel = 0;
        for (int i = 0; i < vals.length; i++) if (cur == vals[i]) sel = i;
        sp.setSelection(sel);
        // Der erste Callback kommt vom Aufbau selbst - er darf die Einstellung nicht überschreiben.
        final boolean[] initialCallback = {true};
        sp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, android.view.View v, int pos, long id) {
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
        box.addView(sp);

        addSection(box, "Hinweis");
        TextView info = new TextView(this);
        info.setText("Bei 789 MB im laufenden 1-GB-Block schickt die App automatisch \u201eWeiter\u201c an 80112. Ein Speedtest kostet ca. 400 KB Daten.");
        info.setTextSize(12);
        info.setTextColor(MUTED);
        info.setLineSpacing(0, 1.3f);
        box.addView(info);

        // Eigener Dialog statt Standard-AlertDialog: runde Karte unten, wie die App.
        android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(20), dp(16), dp(20), dp(20));
        sheet.setBackground(rounded(CARD, 24, false));

        TextView title = new TextView(this);
        title.setText(R.string.settings_title);
        title.setTextSize(20);
        title.setTextColor(INK);
        title.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        sheet.addView(title);

        android.widget.ScrollView sc = new android.widget.ScrollView(this);
        sc.addView(box);
        LinearLayout.LayoutParams scParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scParams.topMargin = dp(8);
        sheet.addView(sc, scParams);

        android.widget.Button done = new android.widget.Button(this);
        done.setText(R.string.settings_done);
        done.setTextSize(16);
        done.setTextColor(android.graphics.Color.WHITE);
        done.setAllCaps(false);
        done.setStateListAnimator(null);
        done.setBackground(rounded(ACCENT, 16, false));
        done.setOnClickListener(v -> d.dismiss());
        sheet.addView(done, matchWrap(dp(12)));

        d.setContentView(sheet);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
        }
        d.show();
    }

    private void addSection(LinearLayout box, String title) {
        TextView t = new TextView(this);
        t.setText(title.toUpperCase());
        t.setTextSize(12);
        t.setTextColor(ACCENT);
        t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        t.setPadding(0, dp(12), 0, dp(4));
        box.addView(t);
    }

    // Zeile mit Schalter im o2-Blau statt Kasten.
    private void addSetting(LinearLayout box, String key, String label, boolean def) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(48));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15);
        t.setTextColor(INK);
        row.addView(t, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.Switch sw = new android.widget.Switch(this);
        boolean on = prefs.getBoolean(key, def);
        sw.setChecked(on);
        tintSwitch(sw, on);
        sw.setOnCheckedChangeListener((b, c) -> {
            prefs.edit().putBoolean(key, c).apply();
            tintSwitch(sw, c);
            if ("auto".equals(key)) {
                Intent svc = new Intent(this, MonitorService.class);
                if (c) startForegroundService(svc);
                else stopService(svc);
            }
            if (autoBox != null && !"auto".equals(key)) autoBox.setChecked(c);
        });
        row.addView(sw);
        box.addView(row);
    }

    private void tintSwitch(android.widget.Switch sw, boolean on) {
        sw.setThumbTintList(ColorStateList.valueOf(on ? ACCENT : 0xFFBDBDBD));
        sw.setTrackTintList(ColorStateList.valueOf(on ? 0x330019A5 : 0x30808080));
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("netzmonitor", MODE_PRIVATE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        // Ab Android 15 wird randlos gezeichnet: Systemleisten selbst einrechnen
        // und ihre Symbole dunkel halten - die App ist immer hell.
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(28), dp(20), dp(28));
        scroll.addView(root);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(getString(R.string.app_name));
        title.setTextSize(24);
        title.setTextColor(INK);
        title.setLetterSpacing(-0.01f);
        title.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        netChip = new TextView(this);
        netChip.setText("…");
        netChip.setTextSize(13);
        netChip.setTextColor(ACCENT);
        netChip.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        netChip.setPadding(dp(12), dp(6), dp(12), dp(6));
        netChip.setBackground(rounded(0x140019A5, 100, false));
        header.addView(netChip);
        // Zahnrad: Einstellungen.
        TextView gear = new TextView(this);
        gear.setText("⚙");
        gear.setTextSize(22);
        gear.setTextColor(INK);
        gear.setGravity(Gravity.CENTER);
        gear.setMinWidth(dp(48));
        gear.setMinHeight(dp(48));
        gear.setContentDescription(getString(R.string.settings_title));
        gear.setOnClickListener(v -> showSettings());
        header.addView(gear);
        root.addView(header, matchWrap(dp(0)));

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(18), dp(20), dp(18));
        hero.setBackground(rounded(ACCENT, 20, false));
        TextView heroLabel = label(getString(R.string.label_speed));
        heroLabel.setTextColor(0x99FFFFFF);
        hero.addView(heroLabel);
        LinearLayout speedRow = new LinearLayout(this);
        speedRow.setOrientation(LinearLayout.HORIZONTAL);
        speedRow.setGravity(Gravity.BOTTOM);
        speedValue = new TextView(this);
        speedValue.setText("–");
        speedValue.setTextSize(52);
        speedValue.setTextColor(Color.WHITE);
        speedValue.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        speedRow.addView(speedValue);
        TextView unit = new TextView(this);
        unit.setText(getString(R.string.unit_down));
        unit.setTextSize(16);
        unit.setTextColor(0xCCFFFFFF);
        unit.setPadding(0, 0, 0, dp(10));
        speedRow.addView(unit);
        hero.addView(speedRow);
        upValue = new TextView(this);
        upValue.setText(getString(R.string.fmt_up, "–"));
        upValue.setTextSize(16);
        upValue.setTextColor(0xCCFFFFFF);
        upValue.setTypeface(Typeface.MONOSPACE);
        upValue.setPadding(0, dp(2), 0, 0);
        hero.addView(upValue);
        chart = new NetzChart(this);
        hero.addView(chart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(90)));
        root.addView(hero, matchWrap(dp(16)));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout pingCard = card(getString(R.string.label_ping));
        pingValue = (TextView) pingCard.getChildAt(1);
        LinearLayout dataCard = card(getString(R.string.label_data));
        dataValue = (TextView) dataCard.getChildAt(1);
        TextView since = new TextView(this);
        since.setText(getString(R.string.caption_since_reboot));
        since.setTextSize(11);
        since.setTextColor(MUTED);
        dataCard.addView(since);
        row.addView(pingCard, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        gap.setMarginStart(dp(12));
        row.addView(dataCard, gap);
        root.addView(row, matchWrap(dp(16)));

        LinearLayout addedCard = card(getString(R.string.label_added));
        addedValue = (TextView) addedCard.getChildAt(1);
        addedCaption = new TextView(this);
        addedCaption.setTextSize(11);
        addedCaption.setTextColor(MUTED);
        addedCard.addView(addedCaption);
        root.addView(addedCard, matchWrap(dp(16)));

        LinearLayout blockCard = card(getString(R.string.label_block));
        blockValue = (TextView) blockCard.getChildAt(1);
        TextView blockHint = new TextView(this);
        blockHint.setText(getString(R.string.block_hint));
        blockHint.setTextSize(11);
        blockHint.setTextColor(MUTED);
        blockCard.addView(blockHint);
        blockMeta = new TextView(this);
        blockMeta.setTextSize(11);
        blockMeta.setTextColor(MUTED);
        blockMeta.setPadding(0, dp(4), 0, 0);
        blockCard.addView(blockMeta);
        sendLog = new TextView(this);
        sendLog.setTextSize(11);
        sendLog.setTextColor(MUTED);
        sendLog.setLineSpacing(0, 1.3f);
        sendLog.setPadding(0, dp(8), 0, 0);
        blockCard.addView(sendLog);
        lastValue = new TextView(this);
        lastValue.setText("–");
        lastValue.setTextSize(13);
        lastValue.setTextColor(ACCENT);
        lastValue.setPadding(0, dp(8), 0, 0);
        blockCard.addView(lastValue);
        unknownValue = new TextView(this);
        unknownValue.setTextSize(13);
        unknownValue.setTextColor(0xFFB3261E);
        unknownValue.setLineSpacing(0, 1.3f);
        unknownValue.setPadding(0, dp(8), 0, 0);
        unknownValue.setVisibility(ViewGroup.GONE);
        blockCard.addView(unknownValue);
        root.addView(blockCard, matchWrap(dp(16)));

        Button sendBtn = new Button(this);
        sendBtn.setText(getString(R.string.btn_send_weiter));
        sendBtn.setTextSize(17);
        sendBtn.setTextColor(Color.WHITE);
        sendBtn.setAllCaps(false);
        sendBtn.setStateListAnimator(null);
        GradientDrawable btnShape = rounded(ACCENT, 16, false);
        sendBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), btnShape, null));
        sendBtn.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().scaleX(0.97f).scaleY(0.97f).setDuration(110).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160).start();
                    break;
            }
            return false;
        });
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
        root.addView(sendBtn, matchWrap(dp(24)));

        LinearLayout autoCard = new LinearLayout(this);
        autoCard.setOrientation(LinearLayout.VERTICAL);
        autoCard.setPadding(dp(20), dp(14), dp(20), dp(14));
        autoCard.setBackground(rounded(CARD, 20, true));
        autoBox = new CheckBox(this);
        autoBox.setText(getString(R.string.auto_check));
        autoBox.setTextSize(16);
        autoBox.setTextColor(INK);
        autoBox.setButtonTintList(ColorStateList.valueOf(ACCENT));
        autoBox.setChecked(prefs.getBoolean("auto", false));
        autoBox.setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean("auto", checked).apply();
            Intent svc = new Intent(this, MonitorService.class);
            if (checked) {
                startForegroundService(svc);
            } else {
                MonitorService.lastAction = "";
                stopService(svc);
            }
        });
        autoCard.addView(autoBox);
        TextView hint = new TextView(this);
        hint.setText(getString(R.string.auto_hint));
        hint.setTextSize(13);
        hint.setTextColor(MUTED);
        hint.setLineSpacing(0, 1.4f);
        hint.setPaddingRelative(dp(4), 0, 0, dp(4));
        autoCard.addView(hint);
        serviceState = new TextView(this);
        serviceState.setTextSize(13);
        serviceState.setTextColor(MUTED);
        serviceState.setPaddingRelative(dp(4), dp(6), 0, 0);
        autoCard.addView(serviceState);
        root.addView(autoCard, matchWrap(dp(16)));

        // Ohne diesen Zugriff kann die App die 80112-Popups nicht wegräumen.
        notifyBtn = new Button(this);
        notifyBtn.setTextSize(15);
        notifyBtn.setTextColor(ACCENT);
        notifyBtn.setAllCaps(false);
        notifyBtn.setStateListAnimator(null);
        notifyBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x220019A5),
                rounded(CARD, 16, true), null));
        notifyBtn.setOnClickListener(v -> {
            if (SmsNotifyListener.enabled(this)) {
                Toast.makeText(this, R.string.notify_toast_on, Toast.LENGTH_SHORT).show();
            } else {
                startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
            }
        });
        root.addView(notifyBtn, matchWrap(dp(8)));
        refreshNotifyBtn();

        // Damit Samsung den Hintergrunddienst nicht im Akku-Sparmodus beendet.
        Button battery = new Button(this);
        battery.setText(R.string.battery_btn);
        battery.setTextSize(15);
        battery.setTextColor(ACCENT);
        battery.setAllCaps(false);
        battery.setStateListAnimator(null);
        battery.setBackground(new RippleDrawable(ColorStateList.valueOf(0x220019A5),
                rounded(CARD, 16, true), null));
        battery.setOnClickListener(v -> {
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
        root.addView(battery, matchWrap(dp(8)));

        setContentView(scroll);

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
        // Der Einstellungen-Dialog kann "auto" umgestellt haben - Schalter nachziehen.
        if (autoBox != null && autoBox.isChecked() != prefs.getBoolean("auto", false)) {
            autoBox.setChecked(prefs.getBoolean("auto", false));
        }
        handler.post(refresh);
        updateAdded();
    }

    // Zeigt am Knopf, ob die 80112-Popups schon weggeräumt werden dürfen.
    private void refreshNotifyBtn() {
        if (notifyBtn == null) return;
        notifyBtn.setText(SmsNotifyListener.enabled(this)
                ? R.string.notify_btn_on : R.string.notify_btn_off);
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
        t.setText(s);
        t.setTextSize(12);
        t.setTextColor(MUTED);
        // Buchstabenabstand hilft nur lateinischen Schriftzeichen; Arabisch wird dadurch zerrissen.
        if (getResources().getConfiguration().getLayoutDirection() != View.LAYOUT_DIRECTION_RTL) {
            t.setLetterSpacing(0.05f);
        }
        t.setTypeface(Typeface.MONOSPACE);
        return t;
    }

    private LinearLayout card(String labelText) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(20), dp(16), dp(20), dp(16));
        c.setBackground(rounded(CARD, 20, true));
        c.setMinimumHeight(dp(96));
        c.addView(label(labelText));
        TextView value = new TextView(this);
        value.setText("–");
        value.setTextSize(24);
        value.setTextColor(INK);
        value.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        value.setPadding(0, dp(6), 0, 0);
        c.addView(value);
        return c;
    }
}
