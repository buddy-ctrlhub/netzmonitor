package com.buddyapps.netzmonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/**
 * Ruhige Verlaufs-Kurve der gemessenen Download-Geschwindigkeit
 * (helle Linie auf der blauen Karte, darunter Minimum und Maximum).
 */
public class NetzChart extends View {

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private float[] values = new float[0];

    public NetzChart(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        line.setColor(0xFFFFFFFF);
        line.setStrokeWidth(3f * density);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        grid.setColor(0x26FFFFFF);
        grid.setStrokeWidth(1f * density);
        text.setColor(0xD9FFFFFF);
        text.setTextSize(11.5f * density);
        text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        setBackgroundColor(0x00000000);
    }

    // Format: "zeit:speed;zeit:speed;…"
    void setHistory(String hist) {
        if (hist == null || hist.isEmpty()) {
            if (values.length != 0) {
                values = new float[0];
                invalidate();
            }
            return;
        }
        String[] parts = hist.split(";");
        float[] v = new float[parts.length];
        int n = 0;
        for (String p : parts) {
            int i = p.indexOf(':');
            if (i < 0) continue;
            try {
                float val = Float.parseFloat(p.substring(i + 1));
                if (Float.isFinite(val) && val >= 0f) v[n++] = val;
            } catch (Exception ignored) {
            }
        }
        float[] next = java.util.Arrays.copyOf(v, n);
        // Nur neu zeichnen, wenn sich wirklich etwas geändert hat (kein Flackern).
        if (!java.util.Arrays.equals(next, values)) {
            values = next;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float top = 6f * density;
        float plotH = Math.max(1f, h - top - 22f * density);
        float plotW = w;
        for (int i = 1; i <= 3; i++) {
            float y = top + plotH * i / 4f;
            c.drawLine(0, y, w, y, grid);
        }
        if (values.length < 2) {
            c.drawText(getContext().getString(R.string.chart_empty), 2f * density,
                    top + plotH / 2f + 4f * density, text);
            return;
        }
        float max = 1f;
        float min = values[0];
        for (float v : values) {
            max = Math.max(max, v);
            min = Math.min(min, v);
        }
        Path path = new Path();
        for (int i = 0; i < values.length; i++) {
            float x = plotW * i / (values.length - 1f);
            float y = top + plotH - (plotH * values[i] / max);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        c.drawPath(path, line);

        String minStr = String.format(Locale.getDefault(), "%.1f", min);
        String maxStr = String.format(Locale.getDefault(), "%.1f", max);
        String caption = getContext().getString(R.string.chart_min, minStr)
                + " · " + getContext().getString(R.string.chart_max, maxStr);
        c.drawText(caption, 2f * density, h - 3f * density, text);
    }
}
