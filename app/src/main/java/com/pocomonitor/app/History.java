package com.pocomonitor.app;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

/** Una muestra por minuto: {hora, decimas de grado, pantalla encendida}. */
final class History {
    private static final int MAX = 1440;
    private static List<long[]> data;

    static synchronized List<long[]> get(Context c) {
        if (data == null) {
            data = new ArrayList<>();
            try (BufferedReader r = new BufferedReader(new FileReader(file(c)))) {
                String l;
                while ((l = r.readLine()) != null) {
                    String[] p = l.split(",");
                    if (p.length == 3) data.add(new long[]{Long.parseLong(p[0]), Long.parseLong(p[1]), Long.parseLong(p[2])});
                }
            } catch (Exception ignored) { }
        }
        return new ArrayList<>(data);
    }

    static synchronized void add(Context c, float temp, boolean on) {
        get(c);
        long[] v = {System.currentTimeMillis(), Math.round(temp * 10), on ? 1 : 0};
        data.add(v);
        boolean trim = data.size() > MAX + 200;
        if (trim) data = new ArrayList<>(data.subList(data.size() - MAX, data.size()));
        try (FileWriter w = new FileWriter(file(c), !trim)) {
            for (long[] d : trim ? data : List.of(v)) w.write(d[0] + "," + d[1] + "," + d[2] + "\n");
        } catch (Exception ignored) { }
    }

    private static File file(Context c) { return new File(c.getFilesDir(), "historial.csv"); }
    private History() {}
}
