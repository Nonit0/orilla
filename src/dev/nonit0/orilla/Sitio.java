package dev.nonit0.orilla;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Los sitios guardados, por número, y cuál enseña cada widget. El 0 es el de siempre: conserva los datos de versiones anteriores. */
final class Sitio {
    static final int TOPE = 8;

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("sitios", Context.MODE_PRIVATE); }

    static List<Integer> todos(Context c) {
        List<Integer> r = new ArrayList<>();
        String raw = p(c).getString("lista", "0");
        if (raw != null && !raw.isEmpty()) {
            for (String s : raw.split(",")) {
                try {
                    int id = Integer.parseInt(s.trim());
                    if (id >= 0 && !r.contains(id)) r.add(id);
                } catch (NumberFormatException e) { /* entrada inválida ignorada */ }
            }
        }
        if (r.isEmpty()) r.add(0);
        return r;
    }
    private static void guarda(Context c, List<Integer> l) {
        StringBuilder s = new StringBuilder();
        for (int i : l) s.append(s.length() == 0 ? "" : ",").append(i);
        p(c).edit().putString("lista", s.toString()).commit();
    }

    /** El último que se ha mirado en la app. */
    static int visto(Context c) {
        List<Integer> l = todos(c);
        int s = p(c).getInt("visto", l.get(0));
        return l.contains(s) ? s : l.get(0);
    }
    static void mira(Context c, int s) { p(c).edit().putInt("visto", s).commit(); }

    static synchronized int agrega(Context c, String nombre, double lat, double lon) {
        List<Integer> l = todos(c);
        for (int s : l) if (Tiempo.esAqui(c, s, lat, lon)) return s;
        // Madrid sale mientras no se elige nada: lo primero que se elige ocupa su lugar
        int s = 0;
        if (l.size() > 1 || l.get(0) != 0 || Tiempo.prefs(c, 0).contains("lugar")) {
            s = p(c).getInt("siguiente", 1);
            p(c).edit().putInt("siguiente", s + 1).commit();
            l.add(s);
        }
        Tiempo.guardaLugar(c, s, nombre, lat, lon);
        guarda(c, l);
        return s;
    }
    static synchronized void quita(Context c, int s) {
        List<Integer> l = todos(c);
        if (l.size() < 2 || !l.remove((Integer) s)) return;
        guarda(c, l);
        Tiempo.prefs(c, s).edit().clear().commit();
    }
    static synchronized void primero(Context c, int s) {
        List<Integer> l = todos(c);
        if (!l.remove((Integer) s)) return;
        l.add(0, s);
        guarda(c, l);
    }
    static synchronized void renombra(Context c, int s, String nombre) {
        if (!todos(c).contains(s)) return;
        String limpio = nombre == null ? "" : nombre.replaceAll("[\\p{Cntrl}]", " ").trim();
        if (limpio.isEmpty()) return;
        if (limpio.length() > 40) limpio = limpio.substring(0, 40).trim();
        Tiempo.prefs(c, s).edit().putString("lugar", limpio).commit();
    }

    /** Un widget nuevo coge el primer sitio que no tenga ya otro widget. */
    static synchronized int deWidget(Context c, int widget, int[] puestos) {
        List<Integer> l = todos(c);
        int s = p(c).getInt("w" + widget, -1);
        if (l.contains(s)) return s;
        List<Integer> libres = new ArrayList<>(l);
        for (int w : puestos) libres.remove((Integer) p(c).getInt("w" + w, -1));
        s = libres.isEmpty() ? l.get(0) : libres.get(0);
        ponWidget(c, widget, s);
        return s;
    }
    static void ponWidget(Context c, int widget, int s) { p(c).edit().putInt("w" + widget, s).commit(); }
    static void quitaWidget(Context c, int widget) { p(c).edit().remove("w" + widget).commit(); }
}
