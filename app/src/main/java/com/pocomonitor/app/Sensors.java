package com.pocomonitor.app;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.PowerManager;
import java.io.BufferedReader;
import java.io.FileReader;

/** Una lectura de todo lo que Android deja ver sin root. */
final class Sensors {
    float temp;
    int level;
    boolean charging;
    float watts;
    long ramFreeMb, ramTotalMb;
    int cpuMhz, cpuPct = -1;
    int gpuPct = -1, gpuMhz = -1;
    int thermal;

    static Sensors read(Context c) {
        Sensors s = new Sensors();
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int mv = 0;
        if (b != null) {
            s.temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
            s.level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
            s.charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            mv = b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0);
        }
        BatteryManager bm = c.getSystemService(BatteryManager.class);
        int ua = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
        if (ua != Integer.MIN_VALUE) s.watts = Math.abs((float) ua) * mv / 1e9f;

        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        c.getSystemService(ActivityManager.class).getMemoryInfo(m);
        s.ramFreeMb = m.availMem >> 20;
        s.ramTotalMb = m.totalMem >> 20;

        long cur = 0, max = 0;
        for (int i = 0; i < Runtime.getRuntime().availableProcessors(); i++) {
            String d = "/sys/devices/system/cpu/cpu" + i + "/cpufreq/";
            long f = num(d + "scaling_cur_freq"), x = num(d + "cpuinfo_max_freq");
            if (f <= 0 || x <= 0) continue;
            cur += f;
            max += x;
            s.cpuMhz = Math.max(s.cpuMhz, (int) (f / 1000));
        }
        if (max > 0) s.cpuPct = (int) (cur * 100 / max);

        s.gpuPct = (int) num("/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage");
        long hz = num("/sys/class/kgsl/kgsl-3d0/gpuclk");
        if (hz > 0) s.gpuMhz = (int) (hz / 1000000);
        s.thermal = c.getSystemService(PowerManager.class).getCurrentThermalStatus();
        return s;
    }

    int ramFreePct() { return ramTotalMb == 0 ? 0 : (int) (ramFreeMb * 100 / ramTotalMb); }

    /** Primer numero del archivo, o -1 si el sistema no deja leerlo. */
    static long num(String path) {
        try (BufferedReader r = new BufferedReader(new FileReader(path))) {
            String l = r.readLine();
            return l == null ? -1 : Long.parseLong(l.replaceAll("[^0-9].*$", ""));
        } catch (Exception e) {
            return -1;
        }
    }
}
