package dev.nonit0.orilla;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

public class Widget extends AppWidgetProvider {
    /** Los tres tamaños del selector de widgets. Todos se pueden estirar después. */
    public static class Chico extends Widget { }
    public static class Ancho extends Widget { }
    static final Class<?>[] TAMANOS = {Chico.class, Ancho.class, Widget.class};

    static final int[] FOTOS = {R.id.f0, R.id.f1, R.id.f2, R.id.f3};
    private static final int[] HORAS = {
        R.id.h0, R.id.h1, R.id.h2, R.id.h3, R.id.h4, R.id.h5, R.id.h6, R.id.h7,
        R.id.h8, R.id.h9, R.id.h10, R.id.h11, R.id.h12, R.id.h13, R.id.h14, R.id.h15,
        R.id.h16, R.id.h17, R.id.h18, R.id.h19, R.id.h20, R.id.h21, R.id.h22, R.id.h23
    };

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        Tarea.programa(c);
        aparte(this, c, true);
    }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { aparte(this, c, false); }
    @Override public void onDeleted(Context c, int[] ids) { for (int id : ids) Sitio.quitaWidget(c, id); }
    @Override public void onDisabled(Context c) { if (puestos(c).length == 0) Tarea.quita(c); }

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

    static boolean existe(Context c, int id) {
        android.appwidget.AppWidgetProviderInfo i = AppWidgetManager.getInstance(c).getAppWidgetInfo(id);
        return i != null && i.provider.getPackageName().equals(c.getPackageName());
    }
    private static int[] puestos(Context c) {
        List<Integer> r = new ArrayList<>();
        for (Class<?> t : TAMANOS) for (int id : AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, t))) r.add(id);
        int[] w = new int[r.size()];
        for (int i = 0; i < w.length; i++) w[i] = r.get(i);
        return w;
    }
    /** Al salir de la app, el widget desde el que se abrió (o el único que haya) se queda con el sitio que se estaba viendo. */
    static void sigue(Context c, int abierto, int s) {
        int[] w = puestos(c);
        int cual = w.length == 1 ? w[0] : 0;
        for (int id : w) if (id == abierto) cual = id;
        if (cual == 0 || Sitio.deWidget(c, cual, w) == s) return;
        Sitio.ponWidget(c, cual, s);
        pintaTodos(c);
    }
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
            v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(c, 100_000 + id,
                new Intent(c, Inicio.class).putExtra("sitio", s).putExtra("widget", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            v.setViewVisibility(R.id.reloj, f.estado.esqueleto ? View.GONE : View.VISIBLE);
            v.setTextViewTextSize(R.id.reloj, TypedValue.COMPLEX_UNIT_PX, al * d * h.letraReloj);
            v.setTextColor(R.id.reloj, h.colorReloj);
            // Sin nada elegido, el reloj sigue al móvil; si no, los dos formatos llevan el elegido
            boolean fijo = Tiempo.horaElegida(c), en24 = Tiempo.en24(c);
            v.setCharSequence(R.id.reloj, "setFormat24Hour", fijo && !en24 ? "h:mm" : "H:mm");
            v.setCharSequence(R.id.reloj, "setFormat12Hour", fijo && en24 ? "H:mm" : "h:mm");
            v.setViewPadding(R.id.cajareloj, Math.round(an * d * h.margenReloj), Math.round(al * d * (h.baseReloj - h.letraReloj * .93f)), 0, 0);
            boolean barras = h.conBarras && f.estado.temps != null;
            v.setViewVisibility(R.id.horas, barras ? View.VISIBLE : View.INVISIBLE);
            v.setViewVisibility(R.id.play, barras ? View.VISIBLE : View.GONE);
            v.setOnClickPendingIntent(R.id.play, toque(c, s, Toque.PASE));
            int zona = Math.round(al * d * h.zonaBarras);
            v.setViewPadding(R.id.mando, 0, 0, 0, zona);
            for (int i = 0; i < 24; i++) {
                v.setViewPadding(HORAS[i], 0, zona, 0, 0);
                v.setOnClickPendingIntent(HORAS[i], toque(c, s, i));
            }
            m.updateAppWidget(id, v);
        }
    }

    static PendingIntent toque(Context c, int s, int hora) {
        return PendingIntent.getBroadcast(c, s * 100 + hora + 10, new Intent(c, Toque.class).putExtra("sitio", s).putExtra("hora", hora),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
