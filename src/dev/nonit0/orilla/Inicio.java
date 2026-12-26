package dev.nonit0.orilla;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/** La app: el lago arriba, que se recorre con el dedo, y debajo los datos de la hora elegida. */
public class Inicio extends Activity {
    private final Handler hilo = new Handler(Looper.getMainLooper());
    private Tiempo.Datos o;
    private int sitio;
    /** Widget desde el que se ha abierto la app, o 0. */
    private int deWidget;
    /** Se ha salido a los ajustes y se vuelve. */
    private boolean vuelve;
    /** Se está en la pantalla del «+», que va detrás del último sitio y delante del primero. */
    private boolean enMas;
    private List<Integer> sitios;
    /** Día elegido en la lista de Datos (-1, hoy) y minuto del día (-1, ahora). */
    private int dia = -1, minuto = -1;
    private int latido = 0, techoPx = 0, diaPintado = -9, horaPintada = -9;
    private int[] palPintada;
    private boolean visible;
    /** Sitio que se está bajando, o -1. */
    private int bajando = -1;
    private int pase = -1;

    private Paisaje paisaje;
    private ScrollView sc;
    private View velo, zonaCiudad;
    private LinearLayout contenido, tiraHoras, semana, mandos;
    private HorizontalScrollView tira;
    private TextView ahoraBoton, tituloDia, consejoT, consejoD, avisoT, solT, lunaT, estado, actualizar, comparte, vacio;
    private TextView mapaEstado, mapaPlay, mapaModo, mapaCarga;
    private LinearLayout mapaCaja, mapaMandos, mapaLeyenda;
    private MapaView mapaVista;
    private Tiempo.MapaDatos mapaDatos;
    private int mapaSitio = -1, mapaHora = 0, mapaPaso = 0, mapaBajando = -1;
    private boolean mapaEnProb = false, mapaJugando = false;
    private int ultimaPal = -1;
    private Pixel.Dibu gato, puntos, play, solD, lunaD;
    private Consejo consejo = new Consejo();
    private final List<View> celdas = new ArrayList<>();
    private final List<View> filas = new ArrayList<>();
    private final TextView[] medT = new TextView[6], medD = new TextView[6];
    private final Pixel.Dibu[] med = new Pixel.Dibu[6];
    private View[] conDatos;
    private LinearLayout nueva, mas, aviso;
    private Pixel.Dibu avisoD;
    private TextView nuevaT, nuevaB;
    /** Ventana de versión nueva, o null si no está a la vista. */
    private Dialog ventana;
    private TextView ventanaT, ventanaB;

    private final Runnable late = new Runnable() {
        @Override public void run() {
            if (isDestroyed() || isFinishing()) return;
            latido++;
            gato.invalidate();
            med[1].invalidate();
            if (mapaDatos != null && mapaVista != null && !mapaDatos.caducado(System.currentTimeMillis()) && latido % 2 == 0) {
                mapaPaso++;
                if (mapaJugando) mapaHora = (mapaHora + 1) % Mapa.HORAS;
                pintaMapa();
            }
            hilo.postDelayed(this, 600);
        }
    };
    private final Runnable avanza = new Runnable() {
        @Override public void run() {
            pase += 20;
            if (pase >= 1440) { para(); minuto = -1; if (dia != hoy()) minuto = 12 * 60; pinta(); return; }
            minuto = pase;
            pinta();
            hilo.postDelayed(this, 110);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) { dia = b.getInt("dia", -1); minuto = b.getInt("minuto", -1); enMas = b.getBoolean("mas"); deWidget = b.getInt("widget"); }
        if (b == null) delWidget(getIntent());
        sitios = Sitio.todos(this);
        sitio = Sitio.visto(this);
        int an = getResources().getDisplayMetrics().widthPixels, al = getResources().getDisplayMetrics().heightPixels;
        boolean ancho = an > al || an / getResources().getDisplayMetrics().density >= 700;
        int columna = ancho ? an * 9 / 20 : an;
        Pixel.s = Math.max(1, Math.round(Math.min(columna, dp(480)) / 195f));
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        contenido = new LinearLayout(this);
        contenido.setOrientation(LinearLayout.VERTICAL);
        contenido.setClipToPadding(false);
        contenido.setPadding(dp(16), dp(8), dp(16), dp(24));
        FrameLayout escena = escena();
        montaContenido();
        sc = new ScrollView(this);
        sc.setVerticalScrollBarEnabled(false);
        velo = new View(this);
        FrameLayout raiz = new FrameLayout(this);
        if (ancho) {
            sc.addView(contenido);
            LinearLayout l = new LinearLayout(this);
            l.addView(escena, new LinearLayout.LayoutParams(0, -1, 9));
            l.addView(sc, new LinearLayout.LayoutParams(0, -1, 11));
            raiz.addView(l);
        } else {
            LinearLayout l = new LinearLayout(this);
            l.setOrientation(LinearLayout.VERTICAL);
            // Se deja asomar lo de abajo para que se vea que hay más
            l.addView(escena, new LinearLayout.LayoutParams(-1, Math.round(al * .6f)));
            l.addView(contenido);
            sc.addView(l);
            raiz.addView(sc);
            raiz.addView(velo, new FrameLayout.LayoutParams(-1, 0));
            velo.setVisibility(View.INVISIBLE);
            sc.setOnScrollChangeListener((v, x, y, ox, oy) -> velo.setVisibility(y > escena.getHeight() - techoPx ? View.VISIBLE : View.INVISIBLE));
        }
        raiz.setOnApplyWindowInsetsListener((v, in) -> {
            techoPx = in.getSystemWindowInsetTop();
            // En horizontal no hay velo: el paisaje no pasa por debajo de la barra de estado
            if (!ancho) { velo.getLayoutParams().height = techoPx; velo.requestLayout(); }
            contenido.setPadding(dp(16), dp(8) + (ancho ? techoPx : 0), dp(16) + (ancho ? in.getSystemWindowInsetRight() : 0), dp(24) + in.getSystemWindowInsetBottom());
            ((FrameLayout.LayoutParams) zonaCiudad.getLayoutParams()).topMargin = techoPx;
            escena.requestLayout();
            pinta();
            return in;
        });
        setContentView(raiz);
        o = Tiempo.datos(this, sitio);
        pinta();
    }
    private void delWidget(Intent i) {
        deWidget = i.getIntExtra("widget", 0);
        if (i.hasExtra("sitio")) Sitio.mira(this, i.getIntExtra("sitio", 0));
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("dia", dia); b.putInt("minuto", minuto); b.putBoolean("mas", enMas); b.putInt("widget", deWidget); }
    @Override protected void onActivityResult(int q, int r, Intent i) { if (r == RESULT_OK) { enMas = false; dia = minuto = -1; sc.scrollTo(0, 0); } }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); delWidget(i); para(); enMas = false; dia = minuto = -1; sc.scrollTo(0, 0); }
    @Override protected void onResume() {
        super.onResume();
        visible = true;
        vuelve = false;
        sitios = Sitio.todos(this);
        if (!cabeMas()) enMas = false;
        if (sitio != Sitio.visto(this)) { enMas = false; sitio = Sitio.visto(this); dia = minuto = -1; sc.scrollTo(0, 0); }
        o = Tiempo.datos(this, sitio);
        diaPintado = -9;
        pinta();
        paisaje.anima(true);
        hilo.post(late);
        actualiza(10 * Tiempo.MINUTO);
        new Thread(() -> {
            if (!Sitio.sigueme(getApplicationContext())) return;
            int s = Sitio.aqui(this);
            runOnUiThread(() -> { if (visible && sitio == s) { o = null; dia = minuto = -1; diaPintado = -9; bajando = -1; pinta(); actualiza(0); } });
        }).start();
        Version.oyente = this::pintaNueva;
        pintaNueva();
        if (Version.tocaMirar(this)) new Thread(() -> { Version.mira(getApplicationContext()); runOnUiThread(this::pintaNueva); }).start();
    }
    @Override protected void onStart() { super.onStart(); Version.delante++; }
    @Override protected void onStop() { super.onStop(); Version.delante--; if (!vuelve && !isChangingConfigurations()) deWidget = 0; }

    private void pintaNueva() {
        String v = Version.nueva(this);
        nueva.setVisibility(v == null ? View.GONE : View.VISIBLE);
        if (v == null) return;
        nuevaT.setText(Idioma.t("Hay una versión nueva de Orilla, la ", "There is a new version of Orilla, ") + v + "." + (Version.error.isEmpty() ? "" : " " + Version.error));
        nuevaB.setText(Idioma.t("Instalar la ", "Install ") + v);
        nuevaB.setEnabled(true);
        if (ventana == null && visible && Version.avisa(this)) abreVentana();
        if (ventana == null) return;
        ventanaT.setText(Version.error.isEmpty() ? Idioma.t("Ya está la ", "Version ") + v + Idioma.t(" y tú tienes la ", " is out and you have ") + Version.mia(this) + Idioma.t(". Tus sitios y tus widgets se quedan como están.", ". Your places and widgets stay as they are.") : Version.error);
        ventanaB.setText(Idioma.t("Actualizar", "Update"));
        ventanaB.setEnabled(true);
    }
    /** Se queda abierta mientras baja, para que se vea que está en ello y si falla. */
    private void abreVentana() {
        ventana = new Dialog(this);
        ventana.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout l = tabla(LinearLayout.VERTICAL);
        LinearLayout fila = new LinearLayout(this);
        fila.setGravity(Gravity.CENTER_VERTICAL);
        fila.addView(new Pixel.Dibu(this, w -> Dibujo.gato(consejo.cosa, false, 0)));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
        tp.leftMargin = dp(12);
        fila.addView(titulo(Idioma.t("Hay una Orilla nueva", "There is a new Orilla")), tp);
        l.addView(fila);
        ventanaT = Pixel.texto(this, "", 20, Pixel.CLARO);
        ventanaT.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(ventanaT, mide(14));
        ventanaB = Pixel.boton(this, "", true, v -> instala());
        l.addView(ventanaB, mide(18));
        l.addView(Pixel.boton(this, Idioma.t("Ahora no", "Not now"), false, v -> ventana.cancel()), mide(8));
        l.addView(Pixel.boton(this, Idioma.t("No avisar más de esta", "Skip this version"), false, v -> { Version.calla(this); ventana.cancel(); }), mide(8));
        ScrollView caja = new ScrollView(this);
        caja.addView(l);
        ventana.setContentView(caja);
        // Tocar fuera o ir atrás cuenta como «Ahora no»
        ventana.setOnCancelListener(d -> { Version.pospuesta = Version.nueva(this); ventana = null; });
        Window w = ventana.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.setDimAmount(.6f);
        ventana.show();
        w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(420)), -2);
    }
    private void instala() {
        for (TextView b : new TextView[]{nuevaB, ventanaB}) if (b != null) { b.setEnabled(false); b.setText(Idioma.t("Bajando…", "Downloading…")); }
        Version.error = "";
        new Thread(() -> {
            try { Version.instala(getApplicationContext(), true); }
            catch (java.io.IOException e) { runOnUiThread(() -> { Version.error = Version.motivo(e); pintaNueva(); }); }
        }).start();
    }
    @Override protected void onPause() {
        super.onPause();
        visible = false;
        android.content.Context c = getApplicationContext();
        int w = deWidget, s = sitio;
        if (sitios.contains(s)) new Thread(() -> Widget.sigue(c, w, s)).start();
        Version.oyente = null;
        para();
        hilo.removeCallbacks(late);
        paisaje.anima(false);
    }
    @Override protected void onDestroy() {
        if (mapaVista != null) mapaVista.cierra();
        if (paisaje != null) paisaje.cierra();
        if (ventana != null) { ventana.dismiss(); ventana = null; }
        super.onDestroy();
    }

    private void actualiza(long caduca) {
        if (bajando == sitio) return;
        int mio = bajando = sitio;
        actualizar.setText(Idioma.t("Actualizando…", "Updating…"));
        new Thread(() -> {
            boolean bien = Widget.refresca(getApplicationContext(), Collections.singleton(mio), true, caduca);
            Tiempo.Datos n = Tiempo.datos(this, mio);
            runOnUiThread(() -> {
                if (bajando == mio) bajando = -1;
                if (sitio != mio) return;
                o = n; diaPintado = -9;
                actualizar.setText(Idioma.t("Actualizar", "Update"));
                pinta();
                if (!bien && !enMas) estado.setText(Idioma.t("No he podido bajar los datos. Mira la conexión y vuelve a probar.", "Could not download the data. Check your connection and try again."));
            });
        }).start();
    }

    private boolean cabeMas() { return sitios.size() < Sitio.TOPE; }
    /** Las pantallas van en círculo: los sitios y, si cabe otro, la del «+». */
    private int cual() { return enMas ? sitios.size() : sitios.indexOf(sitio); }
    private int junto(int paso) {
        int i = Math.floorMod(cual() + paso, sitios.size() + (cabeMas() ? 1 : 0));
        return i == sitios.size() ? Paisaje.MAS : sitios.get(i);
    }
    private void cambia(int paso) {
        int va = junto(paso);
        para();
        dia = minuto = -1; diaPintado = -9;
        enMas = va == Paisaje.MAS;
        if (enMas) {
            pinta();
            paisaje.announceForAccessibility(Idioma.t("Añadir un sitio", "Add a place"));
            return;
        }
        sitio = va;
        Sitio.mira(this, sitio);
        o = Tiempo.datos(this, sitio);
        pinta();
        actualizar.setText(Idioma.t("Actualizar", "Update"));
        paisaje.announceForAccessibility(Tiempo.lugar(this, sitio));
        actualiza(10 * Tiempo.MINUTO);
    }

    // ---------- montaje ----------
    private FrameLayout escena() {
        FrameLayout f = new FrameLayout(this);
        paisaje = new Paisaje(this, new Paisaje.Oyente() {
            @Override public void elige(int m) { para(); minuto = m; pinta(); }
            @Override public void otro(int paso) { cambia(paso); }
            @Override public void agrega() { anade(); }
        });
        f.addView(paisaje, new FrameLayout.LayoutParams(-1, -1));
        // El nombre de la ciudad lo escribe el paisaje; encima va su zona de toque
        View ciudad = new View(this);
        zonaCiudad = ciudad;
        ciudad.setContentDescription(Idioma.t("Tus sitios", "Your places"));
        ciudad.setAccessibilityDelegate(Pixel.COMO_BOTON);
        ciudad.setOnClickListener(v -> ciudad());
        f.addView(ciudad, new FrameLayout.LayoutParams(columna(95), Math.max(dp(48), 30 * Pixel.s)));

        mandos = new LinearLayout(this);
        mandos.setGravity(Gravity.CENTER_VERTICAL);
        ahoraBoton = Pixel.boton(this, Idioma.t("Ahora", "Now"), false, v -> { para(); dia = minuto = -1; pinta(); });
        ahoraBoton.setMinHeight(dp(48));
        mandos.addView(ahoraBoton);
        mandos.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        puntos = new Pixel.Dibu(this, w -> Dibujo.puntos(sitios.size(), cual(), cabeMas()));
        FrameLayout pb = new FrameLayout(this);
        pb.setBackground(new Pixel.Marco(Pixel.Marco.BOTON));
        pb.setContentDescription(Idioma.t("Pasar el día entero", "Play the whole day"));
        pb.setAccessibilityDelegate(Pixel.COMO_BOTON);
        pb.setOnClickListener(v -> {
            if (pase >= 0) { para(); pinta(); return; }
            if (o == null) return;
            pase = -20;
            hilo.post(avanza);
        });
        play = new Pixel.Dibu(this, w -> pase >= 0 ? Dibujo.pausa(5) : Dibujo.play(5));
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        pb.addView(play, pp);
        mandos.addView(pb, new LinearLayout.LayoutParams(dp(56), dp(48)));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        p.leftMargin = p.rightMargin = 12 * Pixel.s;
        p.bottomMargin = 46 * Pixel.s;
        f.addView(mandos, p);
        // Los puntos van centrados en la pantalla, a la altura de los mandos
        FrameLayout.LayoutParams pu = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        pu.bottomMargin = 46 * Pixel.s + dp(24) - 3 * Pixel.s;
        f.addView(puntos, pu);
        return f;
    }

    private void montaContenido() {
        nueva = tabla(LinearLayout.VERTICAL);
        nuevaT = Pixel.texto(this, "", 20, Pixel.CLARO);
        nuevaT.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        nuevaB = Pixel.boton(this, "", true, v -> instala());
        nueva.addView(nuevaT); nueva.addView(nuevaB, mide(12));
        contenido.addView(nueva, mide(8));

        vacio = Pixel.texto(this, Idioma.t("Todavía no hay datos. En cuanto haya conexión aparecerá aquí el tiempo.", "No data yet. The weather will show up here once you are online."), 20, Pixel.CLARO);
        contenido.addView(vacio, mide(12));

        mas = new LinearLayout(this);
        mas.setOrientation(LinearLayout.VERTICAL);
        TextView mt = Pixel.texto(this, Idioma.t("Busca una ciudad o un pueblo y tendrá aquí su propio paisaje.", "Search for a city or town and it will have its own landscape here."), 20, Pixel.CLARO);
        mas.addView(mt);
        mas.addView(Pixel.boton(this, Idioma.t("Buscar un sitio", "Find a place"), true, v -> anade()), mide(14));
        mas.addView(new Pixel.Dibu(this, w -> Dibujo.huecos(w == 0 ? 60 : w)), mide(20));
        contenido.addView(mas, mide(8));

        aviso = tabla(LinearLayout.HORIZONTAL);
        aviso.setGravity(Gravity.CENTER_VERTICAL);
        avisoD = new Pixel.Dibu(this, w -> new Cuadro(17, 14));
        aviso.addView(avisoD);
        avisoT = Pixel.texto(this, "", 20, Pixel.CALIDO);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, -2, 1);
        ap.leftMargin = dp(12);
        aviso.addView(avisoT, ap);
        contenido.addView(aviso, mide(8));

        tituloDia = titulo("");
        contenido.addView(tituloDia, mide(8));
        tira = new HorizontalScrollView(this);
        tira.setHorizontalScrollBarEnabled(false);
        tira.setClipToPadding(false);
        tira.setPadding(dp(16), 0, dp(16), 0);
        tiraHoras = new LinearLayout(this);
        tira.addView(tiraHoras);
        LinearLayout.LayoutParams t = mide(8);
        t.leftMargin = t.rightMargin = -dp(16);
        contenido.addView(tira, t);
        for (int h = 0; h < 24; h++) {
            int hora = h;
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.setPadding(0, dp(10), 0, dp(12));
            c.setBackground(new Pixel.Marco(Pixel.Marco.TABLA));
            c.addView(Pixel.texto(this, "", 18, Pixel.SUAVE));
            c.addView(new Pixel.Dibu(this, w -> new Cuadro(17, 14)), arriba(-2, 8));
            c.addView(Pixel.texto(this, "", 22, Pixel.CLARO), arriba(-2, 6));
            c.addView(Pixel.texto(this, "", 16, Pixel.FRIO), arriba(-2, 4));
            c.setAccessibilityDelegate(Pixel.COMO_BOTON);
            c.setOnClickListener(v -> { para(); minuto = hora * 60; pinta(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Math.max(dp(58), 21 * Pixel.s), -2);
            if (h > 0) p.leftMargin = dp(4);
            for (int k : new int[]{0, 2, 3}) ((TextView) c.getChildAt(k)).setGravity(Gravity.CENTER);
            tiraHoras.addView(c, p);
            celdas.add(c);
        }

        // El gato
        LinearLayout g = tabla(LinearLayout.HORIZONTAL);
        g.setGravity(Gravity.CENTER_VERTICAL);
        gato = new Pixel.Dibu(this, w -> Dibujo.gato(consejo.cosa, consejo.duerme, latido % 9 == 8 ? 3 : latido / 3 % 2 * 2));
        g.addView(gato);
        LinearLayout gt = new LinearLayout(this);
        gt.setOrientation(LinearLayout.VERTICAL);
        consejoT = Pixel.texto(this, "", 24, Pixel.CLARO);
        consejoD = Pixel.texto(this, "", 18, Pixel.SUAVE);
        gt.addView(consejoT); gt.addView(consejoD, mide(6));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(0, -2, 1);
        gp.leftMargin = dp(12);
        g.addView(gt, gp);
        contenido.addView(g, mide(16));

        TextView ts = titulo(Idioma.t("La semana", "The week"));
        contenido.addView(ts, mide(28));
        semana = new LinearLayout(this);
        semana.setOrientation(LinearLayout.VERTICAL);
        contenido.addView(semana, mide(8));

        TextView tc = titulo(Idioma.t("Sol y luna", "Sun and moon"));
        contenido.addView(tc, mide(28));
        LinearLayout cielo = tabla(LinearLayout.VERTICAL);
        solD = new Pixel.Dibu(this, w -> new Cuadro(w, 40));
        cielo.addView(solD, new LinearLayout.LayoutParams(-1, -2));
        solT = Pixel.texto(this, "", 18, Pixel.CLARO);
        cielo.addView(solT, mide(10));
        LinearLayout lu = new LinearLayout(this);
        lu.setGravity(Gravity.CENTER_VERTICAL);
        lunaD = new Pixel.Dibu(this, w -> Dibujo.luna(.5f));
        lu.addView(lunaD);
        lunaT = Pixel.texto(this, "", 18, Pixel.CLARO);
        lunaT.setLineSpacing(dp(4), 1);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = dp(16);
        lu.addView(lunaT, lp);
        cielo.addView(lu, mide(18));
        contenido.addView(cielo, mide(8));

        TextView tm = titulo(Idioma.t("El aire a esa hora", "The air at that hour"));
        contenido.addView(tm, mide(28));
        LinearLayout medidas = new LinearLayout(this);
        medidas.setOrientation(LinearLayout.VERTICAL);
        LinearLayout fila = null;
        for (int i = 0; i < 6; i++) {
            if (i % 2 == 0) {
                fila = new LinearLayout(this);
                medidas.addView(fila, mide(i == 0 ? 0 : 8));
            }
            LinearLayout c = tabla(LinearLayout.VERTICAL);
            med[i] = new Pixel.Dibu(this, w -> new Cuadro(46, 26));
            medT[i] = Pixel.texto(this, "", 22, Pixel.CLARO);
            medD[i] = Pixel.texto(this, "", 17, Pixel.SUAVE);
            c.addView(med[i], new LinearLayout.LayoutParams(-2, -2));
            c.addView(medT[i], mide(12)); c.addView(medD[i], mide(4));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            if (i % 2 == 1) p.leftMargin = dp(8);
            fila.addView(c, p);
        }
        contenido.addView(medidas, mide(8));

        TextView tmap = titulo(Idioma.t("Mapa de lluvia", "Rain map"));
        contenido.addView(tmap, mide(28));
        mapaCaja = tabla(LinearLayout.VERTICAL);
        mapaVista = new MapaView(this);
        mapaVista.setVisibility(View.GONE);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
        mp.gravity = Gravity.CENTER_HORIZONTAL;
        mapaCaja.addView(mapaVista, mp);
        mapaEstado = Pixel.texto(this, Idioma.t("Rejilla regional de unos 200 × 200 km con previsión de las próximas 12 horas.", "Regional grid around 200 × 200 km with the next 12 hours forecast."), 17, Pixel.SUAVE);
        mapaCaja.addView(mapaEstado, mide(8));
        mapaLeyenda = new LinearLayout(this);
        mapaLeyenda.setGravity(Gravity.CENTER_VERTICAL);
        mapaLeyenda.setVisibility(View.GONE);
        mapaLeyenda.addView(muestraLeyenda(Escena.LLUEVE, Idioma.t("ligera", "light")));
        mapaLeyenda.addView(muestraLeyenda(Escena.SOL, Idioma.t("moderada", "moderate")));
        mapaLeyenda.addView(muestraLeyenda(Escena.ROJO, Idioma.t("fuerte", "heavy")));
        mapaCaja.addView(mapaLeyenda, mide(8));
        mapaMandos = new LinearLayout(this);
        mapaMandos.setVisibility(View.GONE);
        mapaPlay = Pixel.boton(this, Idioma.t("Pasar 12 h", "Play 12 h"), false, v -> {
            mapaJugando = !mapaJugando;
            mapaPlay.setText(mapaJugando ? Idioma.t("Pausa", "Pause") : Idioma.t("Pasar 12 h", "Play 12 h"));
        });
        mapaMandos.addView(mapaPlay, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams mmq = new LinearLayout.LayoutParams(0, -2, 1);
        mmq.leftMargin = dp(8);
        mapaModo = Pixel.boton(this, "mm", false, v -> {
            mapaEnProb = !mapaEnProb;
            mapaModo.setText(mapaEnProb ? "%" : "mm");
            pintaMapa();
        });
        mapaMandos.addView(mapaModo, mmq);
        mapaCaja.addView(mapaMandos, mide(10));
        mapaCarga = Pixel.boton(this, Idioma.t("Cargar mapa de lluvia", "Load rain map"), false, v -> cargaMapa(true));
        mapaCaja.addView(mapaCarga, mide(10));
        contenido.addView(mapaCaja, mide(8));

        conDatos = new View[]{tituloDia, tira, g, ts, semana, tc, cielo, tm, medidas, tmap, mapaCaja, mandos};

        estado = Pixel.texto(this, "", 17, Pixel.SUAVE);
        contenido.addView(estado, mide(28));
        LinearLayout pie = new LinearLayout(this);
        actualizar = Pixel.boton(this, Idioma.t("Actualizar", "Update"), false, v -> actualiza(0));
        pie.addView(actualizar, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, -2, 1);
        q.leftMargin = dp(8);
        pie.addView(Pixel.boton(this, Idioma.t("Sitios y ajustes", "Places and settings"), false, v -> ciudad()), q);
        contenido.addView(pie, mide(12));
        comparte = Pixel.boton(this, Idioma.t("Compartir el tiempo", "Share the weather"), false, v -> comparte());
        contenido.addView(comparte, mide(8));
        TextView cred = Pixel.texto(this, Idioma.t("Datos de Open-Meteo.com (CC BY 4.0) y CAMS", "Data from Open-Meteo.com (CC BY 4.0) and CAMS"), 17, Pixel.SUAVE);
        cred.setGravity(Gravity.CENTER_VERTICAL);
        cred.setMinHeight(dp(48));
        cred.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/"))); } catch (android.content.ActivityNotFoundException e) { /* sin navegador */ }
        });
        contenido.addView(cred, mide(8));
    }

    // ---------- pintado ----------
    private int hoy() { return o == null ? -1 : o.dia(System.currentTimeMillis()); }
    private void para() { hilo.removeCallbacks(avanza); if (pase >= 0) { pase = -1; } play.invalidate(); }

    private void pinta() {
        long ahora = System.currentTimeMillis();
        int hoy = hoy(), d = dia >= 0 && o != null && o.vale(dia) ? dia : hoy;
        if (o != null && d != hoy && minuto < 0) minuto = 12 * 60;
        Tiempo.Foto f = Tiempo.foto(this, sitio, o, d, minuto, ahora);
        Pixel.pal = Escena.pal(f.estado);
        if (enMas) f = Tiempo.fotoMas(f.estado);
        paisaje.pon(f, techoPx);
        paisaje.vecinos(junto(-1), junto(1));
        zonaCiudad.setVisibility(enMas ? View.GONE : View.VISIBLE);
        mas.setVisibility(enMas ? View.VISIBLE : View.GONE);
        for (View v : new View[]{estado, actualizar}) v.setVisibility(enMas ? View.GONE : View.VISIBLE);
        puntos.requestLayout(); puntos.invalidate();
        play.invalidate();
        boolean hay = f.estado.hayDatos;
        for (View v : conDatos) v.setVisibility(hay ? View.VISIBLE : View.GONE);
        comparte.setVisibility(hay ? View.VISIBLE : View.GONE);
        // El aviso habla de lo que viene desde ahora, así que solo sale mirando el día de hoy
        Consejo.Aviso av = hay && d == hoy ? Consejo.aviso(o, ahora) : null;
        aviso.setVisibility(av == null ? View.GONE : View.VISIBLE);
        if (av != null) { avisoT.setText(av.texto); avisoD.pon(av.dibujo); }
        vacio.setVisibility(hay || enMas ? View.GONE : View.VISIBLE);
        boolean cambia = Pixel.pal != palPintada;
        if (hay) {
            int h = f.estado.hora;
            ahoraBoton.setVisibility(minuto >= 0 || d != hoy ? View.VISIBLE : View.INVISIBLE);
            boolean otroDia = d != diaPintado;
            if (otroDia) { pintaTira(d, hoy); pintaSemana(d, hoy); }
            if (otroDia || h != horaPintada) { pintaHora(d, h, f, ahora); cambia = true; }
            pintaSol(d, minuto < 0 ? o.minuto(ahora) : minuto);
            if (mapaSitio != sitio) {
                mapaSitio = sitio;
                mapaJugando = false;
                mapaDatos = Tiempo.mapa(this, sitio);
                mapaHora = mapaDatos != null ? Math.max(0, mapaDatos.horaActual(ahora)) : 0;
                mapaCarga.setEnabled(mapaBajando != sitio);
                if (mapaDatos != null && Tiempo.mapaCaducado(this, sitio)) cargaMapa(false);
            }
            pintaMapa();
            diaPintado = d; horaPintada = h;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(o.bajado);
            estado.setText(Idioma.t("Actualizado a las ", "Updated at ") + Tiempo.reloj(o.bajado, c.getTimeZone()) + (ahora - o.bajado > 20 * Tiempo.HORA ? Idioma.t(" del ", " on ") + Tiempo.fecha(o.bajado, c.getTimeZone(), true) : ""));
        } else estado.setText(f.texto);
        if (cambia) {
            palPintada = Pixel.pal;
            ultimaPal = Escena.paleta(f.estado);
            View r = (View) sc.getParent();
            r.getRootView().setBackgroundColor(Pixel.color(0));
            velo.setBackgroundColor(Pixel.color(0));
            Pixel.tinta(sc); Pixel.tinta(mandos);
            if (ventana != null) Pixel.tinta(ventana.getWindow().getDecorView());
            pintaMapa();
        }
    }

    private void pintaTira(int d, int hoy) {
        tituloDia.setText(nombreDia(d, hoy, true) + ", " + grados(o.dv("temperature_2m_min", d)) + Idioma.t(" a ", " to ") + grados(o.dv("temperature_2m_max", d)));
        boolean moja = false;
        for (int h = 0; h < 24; h++) moja |= o.v("precipitation_probability", o.pos(d, h)) >= 5;
        for (int h = 0; h < 24; h++) {
            int i = o.pos(d, h), cod = (int) o.v("weather_code", i);
            boolean noche = o.noche(o.momento(d, h * 60));
            LinearLayout c = (LinearLayout) celdas.get(h);
            double p = o.v("precipitation_probability", i);
            ((TextView) c.getChildAt(0)).setText(Tiempo.hora(h));
            ((Pixel.Dibu) c.getChildAt(1)).pon(w -> Dibujo.tiempo(cod, noche));
            ((TextView) c.getChildAt(2)).setText(grados(o.v("temperature_2m", i)));
            ((TextView) c.getChildAt(3)).setText(p >= 5 ? Math.round(p) + " %" : " ");
            c.getChildAt(3).setVisibility(moja ? View.VISIBLE : View.GONE);
            c.setContentDescription(Tiempo.hora(h) + ", " + Tiempo.nombre(cod, noche) + ", " + grados(o.v("temperature_2m", i)) + (p >= 5 ? Idioma.t(", lluvia ", ", rain ") + Math.round(p) + " %" : ""));
        }
    }

    private void pintaSemana(int d, int hoy) {
        semana.removeAllViews();
        filas.clear();
        double mn = 99, mx = -99;
        for (int i = 0; i < o.cuantos(); i++) if (o.vale(i)) { mn = Math.min(mn, o.dv("temperature_2m_min", i)); mx = Math.max(mx, o.dv("temperature_2m_max", i)); }
        double base = mn, rango = Math.max(1, mx - mn);
        for (int i = 0; i < o.cuantos(); i++) {
            if (!o.vale(i)) continue;
            int cual = i, cod = (int) o.dv("weather_code", i);
            double a = o.dv("temperature_2m_min", i), b = o.dv("temperature_2m_max", i), p = o.dv("precipitation_probability_max", i);
            LinearLayout l = new LinearLayout(this);
            l.setGravity(Gravity.CENTER_VERTICAL);
            l.setPadding(dp(12), dp(6), dp(12), dp(8));
            l.setMinimumHeight(dp(52));
            boolean elegido = i == d;
            l.setBackground(new Pixel.Marco(elegido ? Pixel.Marco.BOTON : Pixel.Marco.TABLA));
            l.addView(Pixel.texto(this, nombreDia(i, hoy, false), 20, i < hoy ? Pixel.SUAVE : Pixel.CLARO), new LinearLayout.LayoutParams(0, -2, Idioma.es() ? 1.1f : 1.5f));
            l.addView(new Pixel.Dibu(this, w -> Dibujo.tiempo(cod, false)));
            TextView ll = Pixel.texto(this, p >= 5 ? Math.round(p) + " %" : "", 17, Pixel.FRIO);
            ll.setGravity(Gravity.CENTER);
            l.addView(ll, new LinearLayout.LayoutParams(0, -2, .9f));
            TextView ta = Pixel.texto(this, grados(a), 20, Pixel.FRIO), tb = Pixel.texto(this, grados(b), 20, Pixel.CALIDO);
            ta.setGravity(Gravity.END); tb.setGravity(Gravity.END);
            l.addView(ta, new LinearLayout.LayoutParams(0, -2, .6f));
            float x = (float) ((a - base) / rango), y = (float) ((b - base) / rango);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, Idioma.es() ? 1.5f : 1.1f);
            tp.leftMargin = tp.rightMargin = dp(8);
            l.addView(new Pixel.Dibu(this, w -> Dibujo.tramo(w == 0 ? 20 : w, x, y, -1)), tp);
            l.addView(tb, new LinearLayout.LayoutParams(0, -2, .6f));
            l.setContentDescription(nombreDia(i, hoy, true) + ", " + Tiempo.nombre(cod, false) + Idioma.t(", de ", ", ") + grados(a) + Idioma.t(" a ", " to ") + grados(b) + (p >= 5 ? Idioma.t(", lluvia ", ", rain ") + Math.round(p) + " %" : ""));
            l.setSelected(elegido);
            l.setAccessibilityDelegate(Pixel.COMO_BOTON);
            l.setOnClickListener(v -> {
                para();
                dia = cual; minuto = cual == hoy() ? -1 : 12 * 60;
                pinta();
                sc.smoothScrollTo(0, 0);
            });
            semana.addView(l, mide(i == 0 ? 0 : 4));
            filas.add(l);
        }
    }

    private void pintaSol(int d, int min) {
        float a = o.minuto(o.sale(d)) / 1440f, b = o.minuto(o.pone(d)) / 1440f, f = min / 1440f;
        solD.pon(w -> Dibujo.recorridoSol(w, a, b, f));
    }

    private void pintaHora(int d, int h, Tiempo.Foto f, long ahora) {
        for (int k = 0; k < 24; k++) {
            LinearLayout c = (LinearLayout) celdas.get(k);
            boolean si = k == h;
            c.setBackground(new Pixel.Marco(si ? Pixel.Marco.BOTON : Pixel.Marco.TABLA));
            c.setSelected(si);
            c.getChildAt(0).setTag(si ? Pixel.CLARO : Pixel.SUAVE);
        }
        View c = celdas.get(h);
        tira.post(() -> { if (pase >= 0) tira.scrollTo(c.getLeft() - (tira.getWidth() - c.getWidth()) / 2, 0); else tira.smoothScrollTo(c.getLeft() - (tira.getWidth() - c.getWidth()) / 2, 0); });

        long momento = o.momento(d, h * 60);
        boolean noche = o.noche(momento);
        consejo = Consejo.para(o, d, h, noche, ahora);
        gato.requestLayout();
        consejoT.setText(consejo.titulo); consejoD.setText(consejo.detalle);

        long sale = o.sale(d), pone = o.pone(d), luz = (pone - sale) / Tiempo.MINUTO;
        solT.setText(pone > sale ? Idioma.t("Sale a las ", "Rises at ") + Tiempo.reloj(sale, o.zona) + Idioma.t(" y se pone a las ", " and sets at ") + Tiempo.reloj(pone, o.zona) + Idioma.t(". Son ", ". That is ") + luz / 60 + " h " + luz % 60 + Idioma.t(" min de luz.", " min of daylight.")
            : Idioma.t("Hoy el sol no sale o no se pone.", "The sun does not rise or does not set today."));
        float fase = Astro.fase(o.momento(d, 12 * 60));
        long[] l = Astro.luna(o.inicio(d), o.inicio(d + 1), o.lat, o.lon);
        lunaD.pon(w -> Dibujo.luna(fase));
        String s1 = l[0] == 0 ? "" : Idioma.t("Sale a las ", "Rises at ") + redondo(l[0]), s2 = l[1] == 0 ? "" : Idioma.t("Se pone a las ", "Sets at ") + redondo(l[1]);
        lunaT.setText(Astro.nombre(fase) + (s1.isEmpty() || !s2.isEmpty() && l[1] < l[0] ? linea(s2) + linea(s1) : linea(s1) + linea(s2)));

        int i = o.pos(d, h);
        double uv = o.v("uv_index", i), hum = o.v("relative_humidity_2m", i), roc = o.v("dew_point_2m", i), vi = o.v("wind_speed_10m", i),
            ra = o.v("wind_gusts_10m", i), di = o.v("wind_direction_10m", i), pr = o.v("pressure_msl", i), pa = o.v("pressure_msl", i - 3), km = o.v("visibility", i) / 1000,
            aqi = o.aire("european_aqi", momento), p25 = o.aire("pm2_5", momento), p10 = o.aire("pm10", momento);
        medida(0, vi, Idioma.t("Viento ", "Wind ") + Tiempo.viento(vi), rumbo(di) + Idioma.t(". Rachas de ", ". Gusts of ") + Tiempo.racha(ra), w -> Dibujo.brujula((float) di + 180));
        medida(1, hum, Idioma.t("Humedad ", "Humidity ") + Math.round(hum) + " %", Idioma.t("Rocío a ", "Dew point ") + grados(roc), w -> Dibujo.tarro((float) hum / 100, latido));
        int u = (int) Math.round(uv);
        medida(2, uv, "UV " + u + ", " + (u < 3 ? Idioma.t("bajo", "low") : u < 6 ? Idioma.t("moderado", "moderate") : u < 8 ? Idioma.t("alto", "high") : u < 11 ? Idioma.t("muy alto", "very high") : Idioma.t("extremo", "extreme")),
            u < 3 ? Idioma.t("No hace falta crema", "No sunscreen needed") : u < 8 ? Idioma.t("Ponte crema", "Wear sunscreen") : Idioma.t("Evita el sol directo", "Avoid direct sun"), w -> Dibujo.escalera(11, u));
        int na = aqi <= 20 ? 1 : aqi <= 40 ? 2 : aqi <= 60 ? 3 : aqi <= 80 ? 4 : aqi <= 100 ? 5 : 6;
        String[] nombres = {"", Idioma.t("bueno", "good"), Idioma.t("aceptable", "fair"), Idioma.t("moderado", "moderate"), Idioma.t("malo", "poor"), Idioma.t("muy malo", "very poor"), Idioma.t("pésimo", "extremely poor")};
        medida(3, aqi, Idioma.t("Aire ", "Air: ") + nombres[na], Idioma.t("PM2,5: ", "PM2.5: ") + Math.round(p25) + ", PM10: " + Math.round(p10), w -> Dibujo.escalera(6, na));
        double dif = pr - pa;
        medida(4, pr, Math.round(pr) + " hPa", Double.isNaN(dif) || Math.abs(dif) < 1 ? Idioma.t("Presión estable", "Pressure steady") : dif > 0 ? Idioma.t("Presión subiendo", "Pressure rising") : Idioma.t("Presión bajando", "Pressure falling"), w -> Dibujo.barometro((float) (pr - 980) / 65));
        medida(5, km, Idioma.t("Se ve a ", "Visible to ") + Tiempo.distancia(km), km >= 20 ? Idioma.t("Hasta la sierra", "All the way to the hills") : km >= 8 ? Idioma.t("Algo de bruma", "A bit of haze") : km >= 2 ? Idioma.t("Poca visibilidad", "Poor visibility") : Idioma.t("Niebla cerrada", "Thick fog"), w -> Dibujo.sierras(km));
    }
    private void medida(int i, double v, String t, String d, Pixel.Fuente f) {
        boolean hay = !Double.isNaN(v);
        medT[i].setText(hay ? t : new String[]{Idioma.t("Viento", "Wind"), Idioma.t("Humedad", "Humidity"), "UV", Idioma.t("Aire", "Air"), Idioma.t("Presión", "Pressure"), Idioma.t("Visibilidad", "Visibility")}[i]);
        medD[i].setText(hay ? d : Idioma.t("Sin datos para esta hora", "No data for this hour"));
        med[i].setVisibility(hay ? View.VISIBLE : View.INVISIBLE);
        if (hay) med[i].pon(f);
    }

    // ---------- mapa de lluvia ----------
    private LinearLayout muestraLeyenda(int tono, String texto) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.addView(new Pixel.Dibu(this, w -> new Cuadro(4, 4).rect(0, 0, 4, 4, tono)));
        TextView t = Pixel.texto(this, " " + texto, 15, Pixel.SUAVE);
        l.addView(t);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        l.setLayoutParams(p);
        return l;
    }
    private void cargaMapa(boolean forzar) {
        if (mapaBajando == sitio || (!forzar && !Tiempo.mapaCaducado(this, sitio))) return;
        int mio = mapaBajando = sitio;
        mapaCarga.setEnabled(false);
        mapaCarga.setText(Idioma.t("Bajando mapa…", "Loading map…"));
        new Thread(() -> {
            boolean ok = Tiempo.bajaMapa(getApplicationContext(), mio);
            Tiempo.MapaDatos md = ok ? Tiempo.mapa(getApplicationContext(), mio) : null;
            runOnUiThread(() -> {
                if (mapaBajando == mio) mapaBajando = -1;
                if (isDestroyed() || isFinishing()) return;
                mapaCarga.setEnabled(mapaBajando != sitio);
                if (sitio != mio) { pintaMapa(); return; }
                if (md != null) {
                    mapaDatos = md;
                    mapaHora = Math.max(0, md.horaActual(System.currentTimeMillis()));
                    pintaMapa();
                } else {
                    mapaCarga.setText(mapaDatos != null ? Idioma.t("Actualizar mapa", "Refresh map") : Idioma.t("Cargar mapa de lluvia", "Load rain map"));
                    mapaEstado.setText(Idioma.t("No he podido bajar el mapa. Mira la conexión.", "Could not download the map. Check your connection."));
                }
            });
        }).start();
    }
    private void pintaMapa() {
        if (mapaVista == null) return;
        long ahora = System.currentTimeMillis();
        boolean hay = mapaDatos != null;
        boolean viejo = hay && mapaDatos.caducado(ahora);
        boolean mostrar = hay && !viejo;
        mapaVista.setVisibility(mostrar ? View.VISIBLE : View.GONE);
        mapaMandos.setVisibility(mostrar ? View.VISIBLE : View.GONE);
        mapaLeyenda.setVisibility(mostrar ? View.VISIBLE : View.GONE);
        if (mapaBajando != sitio) {
            mapaCarga.setEnabled(true);
            mapaCarga.setText(mostrar ? Idioma.t("Actualizar mapa", "Refresh map") : Idioma.t("Cargar mapa de lluvia", "Load rain map"));
        }
        if (!hay) return;
        if (viejo) {
            mapaJugando = false;
            String fechaTx = Tiempo.fecha(mapaDatos.bajado, mapaDatos.zona, true) + " " + Tiempo.reloj(mapaDatos.bajado, mapaDatos.zona);
            mapaEstado.setText(Idioma.t("El mapa guardado es del ", "The saved map is from ") + fechaTx + Idioma.t(" y ya ha pasado. Actualízalo cuando haya conexión.", " and has expired. Refresh it when you are online."));
            return;
        }
        int h = Math.max(0, Math.min(Mapa.HORAS - 1, mapaHora));
        int pIdx = ultimaPal >= 0 ? ultimaPal : 3;
        boolean noche = pIdx == 0 || pIdx == 6;
        int[] px = Mapa.pinta(MapaView.W, MapaView.H, mapaDatos.relieve, mapaDatos.mm[h], mapaDatos.prob[h],
            mapaEnProb, Pixel.pal, Escena.rampas(pIdx), noche, mapaPaso);
        mapaVista.pon(px);
        long ms = mapaDatos.horas[h];
        String horaTx = ms > 0 ? Tiempo.reloj(ms, mapaDatos.zona) : "+" + h + " h";
        if (ms > 0 && ms - ahora > 12 * Tiempo.HORA) horaTx += " (" + Tiempo.fecha(ms, mapaDatos.zona, false) + ")";
        float mx = Mapa.max(mapaEnProb ? mapaDatos.prob[h] : mapaDatos.mm[h]);
        int centro = Mapa.PUNTOS / 2;
        float aqui = mapaEnProb ? mapaDatos.prob[h][centro] : mapaDatos.mm[h][centro];
        String aquiTx = Float.isNaN(aqui) ? Idioma.t("sin datos", "no data")
            : mapaEnProb ? Math.round(aqui) + " %" : Tiempo.lluvia(aqui);
        String mxTx = Float.isNaN(mx) ? Idioma.t("sin datos", "no data")
            : mapaEnProb ? Math.round(mx) + " %" : Tiempo.lluvia(mx);
        String edadTx = ahora - mapaDatos.bajado > 3 * Tiempo.HORA
            ? Idioma.t(" · datos de hace ", " · data age: ") + ((ahora - mapaDatos.bajado) / Tiempo.HORA) + " h"
            : "";
        mapaEstado.setText(horaTx + " · " + Idioma.t("Aquí ", "Here ") + aquiTx + " · " + Idioma.t("Máx. en 100 km: ", "Max in 100 km: ") + mxTx
            + (mapaDatos.relieve == null ? "" : Idioma.t(" · Relieve real", " · Real relief")) + edadTx);
        mapaPlay.setText(mapaJugando ? Idioma.t("Pausa", "Pause") : Idioma.t("Pasar 12 h", "Play 12 h"));
    }
    /** Lienzo cuadrado 1:1 para el mapa de lluvia en pixel art (misma escala en ambos ejes). */
    private final class MapaView extends View {
        static final int W = 96, H = 96;
        private final android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(W, H, android.graphics.Bitmap.Config.ARGB_8888);
        private final android.graphics.Paint paint = new android.graphics.Paint();
        private final android.graphics.Rect dst = new android.graphics.Rect();
        private final int slop;
        private float toqueX, toqueY;
        private boolean arrastrando;
        MapaView(android.content.Context c) {
            super(c);
            paint.setFilterBitmap(false);
            slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
            setContentDescription(Idioma.t("Mapa regional de lluvia para las próximas 12 horas. Toca o desliza en horizontal para cambiar de hora.", "Regional rain map for the next 12 hours. Tap or drag horizontally to change the hour."));
        }
        void pon(int[] px) { bmp.setPixels(px, 0, W, 0, 0, W, H); invalidate(); }
        void cierra() { if (!bmp.isRecycled()) bmp.recycle(); }
        @Override protected void onMeasure(int wSpec, int hSpec) {
            int ancho = MeasureSpec.getSize(wSpec);
            int lado = Math.max(dp(120), Math.min(ancho, dp(300)));
            setMeasuredDimension(lado, lado);
        }
        @Override protected void onDraw(android.graphics.Canvas c) {
            if (bmp.isRecycled()) return;
            dst.set(0, 0, getWidth(), getHeight());
            c.drawBitmap(bmp, null, dst, paint);
        }
        private void eligeEn(float x) {
            int nh = Math.max(0, Math.min(Mapa.HORAS - 1, (int) (x / getWidth() * Mapa.HORAS)));
            if (nh != mapaHora) { mapaHora = nh; pintaMapa(); }
        }
        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (mapaDatos == null || getWidth() <= 0 || mapaDatos.caducado(System.currentTimeMillis())) return super.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    toqueX = e.getX(); toqueY = e.getY();
                    arrastrando = false;
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    float dx = Math.abs(e.getX() - toqueX), dy = Math.abs(e.getY() - toqueY);
                    if (!arrastrando) {
                        if (dx > slop || dy > slop) {
                            if (dx > dy * 1.15f) {
                                arrastrando = true;
                                getParent().requestDisallowInterceptTouchEvent(true);
                            } else {
                                return false;
                            }
                        } else {
                            return true;
                        }
                    }
                    mapaJugando = false;
                    eligeEn(e.getX());
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                    getParent().requestDisallowInterceptTouchEvent(false);
                    if (!arrastrando) { mapaJugando = false; eligeEn(e.getX()); performClick(); }
                    arrastrando = false;
                    return true;
                case android.view.MotionEvent.ACTION_CANCEL:
                    getParent().requestDisallowInterceptTouchEvent(false);
                    arrastrando = false;
                    return true;
                default:
                    return super.onTouchEvent(e);
            }
        }
        @Override public boolean performClick() { return super.performClick(); }
    }

    // ---------- textos ----------
    private static String grados(double g) { return Double.isNaN(g) ? "–" : Tiempo.grados(g) + "°"; }
    private static String linea(String s) { return s.isEmpty() ? "" : "\n" + s; }
    /** La luna está calculada con unos minutos de error: se da de 5 en 5. */
    private String redondo(long ms) { return Tiempo.reloj((ms + 150_000) / 300_000 * 300_000, o.zona); }
    private static String rumbo(double g) {
        return new String[]{Idioma.t("Del norte", "From the north"), Idioma.t("Del nordeste", "From the northeast"), Idioma.t("Del este", "From the east"), Idioma.t("Del sureste", "From the southeast"), Idioma.t("Del sur", "From the south"), Idioma.t("Del suroeste", "From the southwest"), Idioma.t("Del oeste", "From the west"), Idioma.t("Del noroeste", "From the northwest")}[(int) Math.floorMod(Math.round(g / 45), 8L)];
    }
    private String nombreDia(int d, int hoy, boolean largo) {
        String s = d == hoy ? Idioma.t("Hoy", "Today") : d == hoy - 1 ? Idioma.t("Ayer", "Yesterday") : d == hoy + 1 ? Idioma.t("Mañana", "Tomorrow") : null;
        if (s != null && !largo) return s;
        String f = Tiempo.fecha(o.inicio(d) + 6 * Tiempo.HORA, o.zona, largo);
        return s != null ? s + ", " + f : f.substring(0, 1).toUpperCase() + f.substring(1);
    }

    /** Lo que se está viendo, en texto, para la app que se elija. */
    private void comparte() {
        long ahora = System.currentTimeMillis();
        int d = dia >= 0 && o != null && o.vale(dia) ? dia : hoy();
        if (o == null || !o.vale(d)) return;
        Tiempo.Foto f = Tiempo.foto(this, sitio, o, d, minuto, ahora);
        double p = o.dv("precipitation_probability_max", d);
        String t = f.lugar + ", " + f.reloj + ": " + f.estado.grados + (Tiempo.enFahrenheit(this) ? " °F. " : " °C. ") + f.texto + "."
            + "\n" + Idioma.t("Mínima ", "Low ") + grados(o.dv("temperature_2m_min", d)) + Idioma.t(", máxima ", ", high ") + grados(o.dv("temperature_2m_max", d))
            + (Double.isNaN(p) ? "" : Idioma.t(", lluvia ", ", rain ") + Math.round(p) + " %") + "."
            + "\n" + consejo.titulo + ".";
        startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null));
    }

    // ---------- piezas ----------
    private void ciudad() { vuelve = true; startActivityForResult(new Intent(this, Ajustes.class), 1); }
    private void anade() { vuelve = true; startActivityForResult(new Intent(this, Ajustes.class).putExtra("buscar", true), 1); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private int columna(int celdas) { return celdas * Pixel.s; }
    private LinearLayout.LayoutParams mide(int arriba) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(arriba); return p; }
    private LinearLayout.LayoutParams arriba(int an, int arriba) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(an, -2); p.topMargin = dp(arriba); return p; }
    private TextView titulo(String s) {
        TextView t = Pixel.texto(this, s, 24, Pixel.CLARO);
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }
    private LinearLayout tabla(int orientacion) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(orientacion);
        l.setPadding(dp(14), dp(14), dp(14), dp(18));
        l.setBackground(new Pixel.Marco(Pixel.Marco.TABLA));
        return l;
    }
}
