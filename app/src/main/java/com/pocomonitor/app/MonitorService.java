package com.pocomonitor.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;
import android.widget.TextView;
import java.util.Locale;

public final class MonitorService extends Service {
    static volatile boolean running;
    private final Handler h = new Handler(Looper.getMainLooper());
    private NotificationManager nm;
    private SharedPreferences sp;
    private TextView bubble;
    private boolean screenOn = true, offCharged;
    private long lastLog = -60000, lastAlert = -600000, offUp, offReal;
    private int offLevel;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            sample();
            // El Handler no despierta al telefono: con la pantalla apagada solo mide si ya estaba despierto.
            h.postDelayed(this, !screenOn ? 60000 : bubble != null ? 2000 : 10000);
        }
    };

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            Sensors s = Sensors.read(MonitorService.this);
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) {
                screenOn = false;
                offUp = SystemClock.uptimeMillis();
                offReal = SystemClock.elapsedRealtime();
                offLevel = s.level;
                offCharged = s.charging;
            } else if (Intent.ACTION_POWER_CONNECTED.equals(i.getAction())) {
                offCharged = true;
            } else {
                screenOn = true;
                long real = SystemClock.elapsedRealtime() - offReal;
                if (offReal > 0 && real >= 20 * 60000L)
                    sp.edit().putLong("idleMs", real)
                            .putInt("idleAwake", Diag.awakePercent(SystemClock.uptimeMillis() - offUp, real))
                            .putInt("idleDrop", Math.max(0, offLevel - s.level))
                            .putBoolean("idleCharged", offCharged || s.charging).apply();
            }
            h.removeCallbacks(tick);
            h.post(tick);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        sp = getSharedPreferences("cfg", MODE_PRIVATE);
        nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("mon", "Monitor activo", NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel("hot", "Alerta de calor", NotificationManager.IMPORTANCE_HIGH));
        screenOn = getSystemService(PowerManager.class).isInteractive();
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        registerReceiver(screen, f);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        Notification n = note("mon", "Midiendo temperatura", "Toca para ver los detalles");
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);
        running = true;
        if (sp.getBoolean("bubble", false) && Settings.canDrawOverlays(this)) showBubble();
        else hideBubble();
        h.removeCallbacks(tick);
        h.post(tick);
        return START_STICKY;
    }

    private void sample() {
        Sensors s = Sensors.read(this);
        long now = SystemClock.elapsedRealtime();
        if (now - lastLog >= 60000) {
            lastLog = now;
            History.add(this, s.temp, screenOn);
            nm.notify(1, note("mon", String.format(Locale.US, "Batería a %.1f °C", s.temp), "Estado térmico: " + Diag.thermalName(s.thermal)));
        }
        int limit = sp.getInt("limit", 43);
        if (s.temp >= limit && now - lastAlert >= 5 * 60000L) {
            lastAlert = now;
            nm.notify(2, note("hot", String.format(Locale.US, "Teléfono caliente: %.1f °C", s.temp),
                    s.charging ? "Desenchúfalo y haz una pausa." : "Baja los gráficos o haz una pausa."));
        }
        if (bubble != null) {
            String t = String.format(Locale.US, "%.1f°  RAM %d%%", s.temp, 100 - s.ramFreePct());
            if (s.cpuPct >= 0) t += "  CPU " + s.cpuPct + "%";
            if (s.gpuPct >= 0) t += "  GPU " + s.gpuPct + "%";
            bubble.setText(t);
            bubble.setTextColor(s.temp >= limit ? 0xFFFF6B6B : s.temp >= limit - 3 ? 0xFFFFD400 : 0xFFFFFFFF);
        }
    }

    private Notification note(String ch, String title, String text) {
        PendingIntent p = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, ch).setSmallIcon(R.drawable.ic_stat).setContentTitle(title)
                .setContentText(text).setContentIntent(p).setOnlyAlertOnce("mon".equals(ch)).setOngoing("mon".equals(ch)).build();
    }

    private void showBubble() {
        if (bubble != null) return;
        final float dp = getResources().getDisplayMetrics().density;
        final WindowManager wm = getSystemService(WindowManager.class);
        final TextView v = new TextView(this);
        v.setTextSize(12);
        v.setBackgroundColor(0xB0000000);
        v.setPadding((int) (8 * dp), (int) (4 * dp), (int) (8 * dp), (int) (4 * dp));
        final WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.x = (int) (16 * dp);
        lp.y = (int) (16 * dp);
        final float[] o = new float[4];
        v.setOnTouchListener((w, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                o[0] = lp.x; o[1] = lp.y; o[2] = e.getRawX(); o[3] = e.getRawY();
            } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                lp.x = (int) (o[0] + e.getRawX() - o[2]);
                lp.y = (int) (o[1] + e.getRawY() - o[3]);
                wm.updateViewLayout(v, lp);
            }
            return true;
        });
        wm.addView(v, lp);
        bubble = v;
    }

    private void hideBubble() {
        if (bubble == null) return;
        getSystemService(WindowManager.class).removeView(bubble);
        bubble = null;
    }

    @Override public void onDestroy() {
        running = false;
        h.removeCallbacks(tick);
        unregisterReceiver(screen);
        hideBubble();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
