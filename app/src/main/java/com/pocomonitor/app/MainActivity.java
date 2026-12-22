package com.pocomonitor.app;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;

public final class MainActivity extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private SharedPreferences sp;
    private LinearLayout box;
    private TextView big, info, tips, idle, limit;
    private Button power, bubble;
    private ChartView chart;
    private float dp;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            h.postDelayed(this, 2000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        sp = getSharedPreferences("cfg", MODE_PRIVATE);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int m = (int) (20 * dp);
        box.setPadding(m, m, m, m);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF14181F);
        sv.setFitsSystemWindows(true);
        sv.addView(box);
        setContentView(sv);

        big = text(44, 0xFFFFFFFF);
        info = text(15, 0xFFD5DBE5);
        power = button("", v -> toggle());
        bubble = button("", v -> toggleBubble());

        title("Antes de jugar");
        tips = text(15, 0xFFD5DBE5);

        title("Calor sin jugar");
        idle = text(15, 0xFFD5DBE5);
        button("Consumo de batería", v -> open(Intent.ACTION_POWER_USAGE_SUMMARY));

        title("Últimas 6 horas");
        chart = new ChartView(this);
        box.addView(chart, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (int) (180 * dp)));
        TextView key = text(13, 0xFF8D98A8);
        key.setText("Amarillo: pantalla encendida. Azul: apagada.");

        title("Alerta de calor");
        limit = text(15, 0xFFD5DBE5);
        button("Avisar 1 °C antes", v -> setLimit(-1));
        button("Avisar 1 °C después", v -> setLimit(1));

        title("Accesos directos");
        button("Pantalla (Hz y brillo)", v -> open(Settings.ACTION_DISPLAY_SETTINGS));
        button("Apps instaladas", v -> open(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS));
        button("Almacenamiento", v -> open(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { super.onPause(); h.removeCallbacks(tick); }

    private void refresh() {
        Sensors s = Sensors.read(this);
        big.setText(String.format(Locale.US, "%.1f °C", s.temp));
        big.setTextColor(s.temp >= sp.getInt("limit", 43) ? 0xFFFF6B6B : 0xFFFFFFFF);
        String gpu = s.gpuPct < 0 && s.gpuMhz < 0 ? "bloqueada por el sistema"
                : (s.gpuPct < 0 ? "" : s.gpuPct + "%  ") + (s.gpuMhz < 0 ? "" : s.gpuMhz + " MHz");
        info.setText(String.format(Locale.US,
                "Temperatura de la batería\n\nEstado térmico: %s\nBatería: %d%%, %s %.1f W\nRAM libre: %.1f de %.1f GB\nCPU (frecuencia): %s\nGPU: %s",
                Diag.thermalName(s.thermal), s.level, s.charging ? "cargando," : "gastando", s.watts,
                s.ramFreeMb / 1024f, s.ramTotalMb / 1024f,
                s.cpuPct < 0 ? "bloqueada por el sistema" : s.cpuPct + "%, hasta " + s.cpuMhz + " MHz", gpu));
        int br = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 0) * 100 / 255;
        float hz = getDisplay() == null ? 60 : getDisplay().getRefreshRate();
        boolean save = getSystemService(PowerManager.class).isPowerSaveMode();
        tips.setText("• " + String.join("\n• ", Diag.tips(s.temp, s.charging, br, hz, s.ramFreePct(), save, s.thermal)));
        idle.setText(Diag.idleReport(sp.getLong("idleMs", 0), sp.getInt("idleAwake", 0), sp.getInt("idleDrop", 0), sp.getBoolean("idleCharged", false)));
        limit.setText("Te aviso al llegar a " + sp.getInt("limit", 43) + " °C, con el monitor activo.");
        power.setText(MonitorService.running ? "Detener monitor" : "Iniciar monitor");
        bubble.setText(sp.getBoolean("bubble", false) ? "Quitar burbuja" : "Mostrar burbuja sobre los juegos");
        chart.invalidate();
    }

    private void toggle() {
        Intent i = new Intent(this, MonitorService.class);
        if (MonitorService.running) stopService(i); else startForegroundService(i);
        h.postDelayed(this::refresh, 300);
    }

    private void toggleBubble() {
        boolean on = !sp.getBoolean("bubble", false);
        if (on && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Permite «mostrar sobre otras apps» y vuelve a tocar el botón", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        sp.edit().putBoolean("bubble", on).apply();
        if (on || MonitorService.running) startForegroundService(new Intent(this, MonitorService.class));
        h.postDelayed(this::refresh, 300);
    }

    private void setLimit(int d) {
        sp.edit().putInt("limit", Math.max(36, Math.min(48, sp.getInt("limit", 43) + d))).apply();
        refresh();
    }

    private void open(String action) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void title(String s) {
        TextView t = text(18, 0xFFFFD400);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, (int) (24 * dp), 0, (int) (6 * dp));
        t.setText(s);
    }

    private TextView text(int size, int color) {
        TextView t = new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        box.addView(t);
        return t;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(s);
        b.setOnClickListener(l);
        box.addView(b);
        return b;
    }
}
