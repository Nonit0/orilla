package dev.nonit0.orilla;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

public class Widget extends AppWidgetProvider {
    static final int[] FOTOS = {R.id.f0, R.id.f1, R.id.f2, R.id.f3};

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        Tarea.programa(c);
        aparte(this, c, true);
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { aparte(this, c, false); }
    @Override public void onDeleted(Context c, int[] ids) { for (int id : ids) Sitio.quitaWidget(c, id); }
    @Override public void onDisabled(Context c) { Tarea.quita(c); }

    /** Repinta fuera del hilo principal y, si toca, baja datos nuevos. */
    static void aparte(BroadcastReceiver r, Context c, boolean bajar) {
        BroadcastReceiver.PendingResult fin = r.goAsync();
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try { refresca(app, conWidget(app), bajar, 20 * Tiempo.MINUTO); } finally { fin.finish(); }
        }).start();
    }

    /** Baja a la vez los sitios caducados y repinta los widgets. Devuelve false si alguno hacía falta y no se ha podido. */
    static boolean refresca(Context c, Collection<Integer> sitios, boolean bajar, long caduca) {
        boolean[] bien = {true};
        List<Thread> hilos = new ArrayList<>();
        if (bajar) for (int s : sitios) {
            if (!Tiempo.caducado(c, s, caduca)) continue;
            if (!Tiempo.prefs(c, s).contains("datos")) pinta(c, s, Tiempo.foto(c, s, System.currentTimeMillis()), Escena.FOTOGRAMAS);
            Thread h = new Thread(() -> {
                boolean si = Tiempo.actualiza(c, s);
                Tiempo.prefs(c, s).edit().putBoolean("fallo", !si).commit();
                if (!si) synchronized (bien) { bien[0] = false; }
            });
            h.start();
            hilos.add(h);
        }
        for (Thread h : hilos) try { h.join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
        pintaTodos(c);
        synchronized (bien) { return bien[0]; }
    }

    private static int[] puestos(Context c) { return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, Widget.class)); }
    /** Sitios que se ven en algún widget. */
    static Collection<Integer> conWidget(Context c) {
        Collection<Integer> r = new TreeSet<>();
        int[] w = puestos(c);
        for (int id : w) r.add(Sitio.deWidget(c, id, w));
        return r;
    }

    static void pintaTodos(Context c) {
        for (int s : conWidget(c)) pinta(c, s, Tiempo.foto(c, s, System.currentTimeMillis()), Escena.FOTOGRAMAS);
    }

    /** Repinta los widgets de un sitio. */
    static synchronized void pinta(Context c, int s, Tiempo.Foto f, int fotogramas) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        float d = c.getResources().getDisplayMetrics().density;
        int[] todos = puestos(c);
        for (int id : todos) {
            if (Sitio.deWidget(c, id, todos) != s) continue;
            Bundle o = m.getAppWidgetOptions(id);
            int an = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0), al = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
            if (an <= 0 || al <= 0) { an = 320; al = 330; }
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
            Pintor.Hoja h = Pintor.pinta(c, f, Math.round(an * d), Math.round(al * d), fotogramas, fotogramas == 1);
            for (int i = 0; i < FOTOS.length; i++) v.setImageViewBitmap(FOTOS[i], h.fotos[i % h.fotos.length]);
            v.setContentDescription(android.R.id.background, f.lugar + ", "
                + (f.estado.hayDatos ? f.estado.grados + Idioma.t(" grados, ", " degrees, ") : "") + f.texto);
            // El paisaje abre la app; las barras y el botón se quedan en el widget
            v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(c, 0x100000 + s,
                new Intent(c, Inicio.class).putExtra("sitio", s).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            boolean barras = h.conBarras && f.estado.temps != null;
            v.setViewVisibility(R.id.horas, barras ? View.VISIBLE : View.INVISIBLE);
            v.setViewVisibility(R.id.play, barras ? View.VISIBLE : View.GONE);
            v.setOnClickPendingIntent(R.id.play, toque(c, s, Toque.PASE));
            int zona = Math.round(al * d * h.zonaBarras);
            v.setViewPadding(R.id.mando, 0, 0, 0, zona);
            for (int i = 0; i < 24; i++) {
                int barra = c.getResources().getIdentifier("h" + i, "id", c.getPackageName());
                v.setViewPadding(barra, 0, zona, 0, 0);
                v.setOnClickPendingIntent(barra, toque(c, s, i));
            }
            m.updateAppWidget(id, v);
        }
    }

    static PendingIntent toque(Context c, int s, int hora) {
        return PendingIntent.getBroadcast(c, 0x200000 + s * 100 + hora + 10, new Intent(c, Toque.class).putExtra("sitio", s).putExtra("hora", hora),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
