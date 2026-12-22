package com.pocomonitor.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import java.util.List;

/** Temperatura de las ultimas 6 horas. Amarillo: pantalla encendida. Azul: apagada. */
final class ChartView extends View {
    private static final long SPAN = 6 * 3600000L;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;

    ChartView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
    }

    @Override protected void onDraw(Canvas g) {
        super.onDraw(g);
        float left = 34 * dp, w = getWidth() - left, h = getHeight() - 18 * dp;
        p.setTextSize(11 * dp);
        p.setStrokeWidth(dp);
        for (int t = 25; t <= 50; t += 5) {
            p.setColor(0xFF2A313C);
            g.drawLine(left, y(t, h), left + w, y(t, h), p);
            p.setColor(0xFF8D98A8);
            g.drawText(t + "°", 4 * dp, y(t, h) + 4 * dp, p);
        }
        g.drawText("hace 6 h", left, getHeight() - 3 * dp, p);
        g.drawText("ahora", getWidth() - p.measureText("ahora"), getHeight() - 3 * dp, p);
        long now = System.currentTimeMillis();
        long[] prev = null;
        p.setStrokeWidth(2 * dp);
        List<long[]> d = History.get(getContext());
        for (long[] v : d) {
            if (v[0] < now - SPAN) continue;
            if (prev != null && v[0] - prev[0] < 20 * 60000L) {
                p.setColor(v[2] == 1 ? 0xFFFFD400 : 0xFF5AA9FF);
                g.drawLine(left + x(prev[0], now, w), y(prev[1] / 10f, h), left + x(v[0], now, w), y(v[1] / 10f, h), p);
            }
            prev = v;
        }
    }

    private static float x(long t, long now, float w) { return w * (1f - (now - t) / (float) SPAN); }
    private float y(float t, float h) { return 8 * dp + (h - 8 * dp) * (1f - (Math.max(23, Math.min(52, t)) - 23) / 29f); }
}
