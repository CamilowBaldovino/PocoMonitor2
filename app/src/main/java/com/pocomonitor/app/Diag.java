package com.pocomonitor.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reglas de diagnostico, sin dependencias de Android. */
final class Diag {
    private Diag() {}

    /** Porcentaje del tiempo con pantalla apagada en que el procesador siguio despierto. */
    static int awakePercent(long uptimeMs, long elapsedMs) {
        if (elapsedMs <= 0) return 0;
        return (int) Math.max(0, Math.min(100, uptimeMs * 100 / elapsedMs));
    }

    static String idleReport(long elapsedMs, int awake, int drop, boolean charged) {
        if (elapsedMs < 20 * 60000L)
            return "Aún sin datos. Deja el monitor activo y la pantalla apagada al menos 20 minutos, sin cargar.";
        String s = String.format(Locale.US, "Último reposo: %d h %02d min. Procesador despierto: %d%%.",
                elapsedMs / 3600000, elapsedMs / 60000 % 60, awake);
        if (charged) return s + " Estuvo cargando, así que este dato no sirve: repite la prueba desenchufado.";
        s += String.format(Locale.US, " Batería: -%d%% (%.1f%% por hora).", drop, drop * 3600000.0 / elapsedMs);
        if (awake >= 40) return s + "\nAlgo no deja dormir al teléfono. Toca «Consumo de batería» y busca la app culpable.";
        return s + "\nEl teléfono duerme bien; en reposo no parece haber una app trabajando de más.";
    }

    static List<String> tips(float temp, boolean charging, int brightnessPct, float hz, int ramFreePct,
                             boolean powerSave, int thermal) {
        List<String> t = new ArrayList<>();
        if (thermal >= 2) t.add("El sistema ya está bajando el rendimiento por calor: haz una pausa.");
        if (charging) t.add("Está cargando: desenchúfalo antes de jugar.");
        if (temp >= 40) t.add("La batería ya está caliente: deja que baje de 38 °C antes de jugar.");
        if (brightnessPct > 70) t.add("Brillo alto: bájalo un poco.");
        if (hz > 90) t.add("Pantalla a " + Math.round(hz) + " Hz: prueba 60 Hz.");
        if (ramFreePct < 15) t.add("Queda poca RAM: cierra apps recientes o reinicia.");
        if (powerSave) t.add("El ahorro de batería está activo: enfría, pero limita los FPS.");
        if (t.isEmpty()) t.add("Todo en orden para jugar.");
        return t;
    }

    static String thermalName(int s) {
        String[] n = {"Normal", "Leve", "Moderado", "Severo", "Crítico", "Emergencia", "Apagado"};
        return s >= 0 && s < n.length ? n[s] : "?";
    }
}
