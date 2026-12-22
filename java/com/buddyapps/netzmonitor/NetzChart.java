package com.buddyapps.netzmonitor;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * Kleine Verlaufs-Kurve der gemessenen Download-Geschwindigkeit
 * (weiß auf der blauen Hero-Karte).
 */
public class NetzChart extends View {

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float[] values = new float[0];

    public NetzChart(Context c) {
        super(c);
        line.setColor(0xFFFFFFFF);
        line.setStrokeWidth(4);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        grid.setColor(0x33FFFFFF);
        grid.setStrokeWidth(2);
        text.setColor(0xCCFFFFFF);
        text.setTextSize(26);
        setBackgroundColor(0x00000000);
    }

    // Format: "zeit:speed;zeit:speed;…"
    void setHistory(String hist) {
        if (hist == null || hist.isEmpty()) {
            values = new float[0];
            invalidate();
            return;
        }
        String[] parts = hist.split(";");
        float[] v = new float[parts.length];
        int n = 0;
        for (String p : parts) {
            int i = p.indexOf(':');
            if (i < 0) continue;
            try {
                v[n++] = Float.parseFloat(p.substring(i + 1));
            } catch (Exception ignored) {
            }
        }
        values = java.util.Arrays.copyOf(v, n);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        for (int i = 1; i <= 3; i++) c.drawLine(0, h * i / 4f, w, h * i / 4f, grid);
        if (values.length < 2) {
            c.drawText(getContext().getString(R.string.chart_empty), 10, h / 2f, text);
            return;
        }
        float max = 1f;
        float min = values[0];
        for (float v : values) { max = Math.max(max, v); min = Math.min(min, v); }
        Path path = new Path();
        for (int i = 0; i < values.length; i++) {
            float x = w * i / (values.length - 1f);
            float y = h - (h * values[i] / max);
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        c.drawPath(path, line);
        c.drawText(getContext().getString(R.string.chart_max,
                String.format(java.util.Locale.getDefault(), "%.1f", max)), 10, 30, text);
        c.drawText(getContext().getString(R.string.chart_min,
                String.format(java.util.Locale.getDefault(), "%.1f", min)), 10, h - 8, text);
    }
}
