package dev.nonit0.orilla;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** La app: el paisaje arriba, que se recorre con el dedo, y debajo los datos de la hora elegida. */
public class Inicio extends Activity {
    private final Handler hilo = new Handler(Looper.getMainLooper());
    private Tiempo.Datos o;
    private int sitio;
    private int deWidget;
    private boolean vuelve;
    private boolean enMas;
    private List<Integer> sitios;
    /** Día elegido (-1, hoy) y minuto del día (-1, ahora). */
    private int dia = -1, minuto = -1;
    private int diaDesplegado = -1;
    /** Modo de la tira horaria 24 h: 0=Temp, 1=Lluvia, 2=Viento. */
    private int tiraModo = 0;
    private int latido = 0, techoPx = 0, diaPintado = -9, horaPintada = -9;
    private int[] palPintada;
    private boolean visible;
    private int bajando = -1;
    private int pase = -1;
    private final Rect rectVis = new Rect();

    private Paisaje paisaje;
    private ScrollView sc;
    private View zonaCiudad;
    /** Cabecera contextual fija al hacer scroll: muestra Ciudad · Temp · Día/Hora + botón Ahora. */
    private LinearLayout barraContexto;
    private TextView contextoT, contextoAhora;
    private View contextoLinea;

    private LinearLayout contenido, tiraHoras, tiraTabs, semana, mandos;
    private HorizontalScrollView tira;
    private TextView ahoraBoton, tituloDia, consejoT, consejoD, avisoT, solT, lunaT, estado, actualizar, comparte, vacio;

    /** Tarjeta automática de lluvia en los próximos 90-120 min (minutely_15). */
    private LinearLayout lluvia15Caja;
    private TextView lluvia15T, lluvia15D;
    private Pixel.Dibu lluvia15G;

    /** Tarjeta marina contextual (solo en Paraje.COSTA cuando está activada). */
    private LinearLayout marCaja;
    private TextView marT, marD;
    private Pixel.Dibu marDibu;
    private Tiempo.MarDatos marDatos;
    private int marSitio = -1, marBajando = -1;

    /** Radar cartográfico en pixel art (tarjeta + modal pantalla completa). */
    private LinearLayout mapaCabecera, mapaCaja, mapaTabs, mapaTimeline, mapaLeyendaYahoo, mapaLeyendaProb;
    private TextView mapaEstado, mapaFocoT, mapaCarga, mapaEjeIzq, mapaEjeMed, mapaEjeDer;
    private FrameLayout mapaPlayBtn, mapaZoomBtn, mapaRecargaBtn;
    private Pixel.Dibu mapaPlayDibu;
    private SeekBar mapaBarra;
    private MapaView mapaVista;
    private Tiempo.MapaDatos mapaDatos;
    private final ExecutorService tileExec = Executors.newFixedThreadPool(4);
    private final Set<String> tilesEnCurso = new HashSet<>();
    private final Map<String, Long> tilesFallidos = new HashMap<>();
    private int mapaSitio = -1, mapaHora = 0, radarPaso = 0, mapaPaso = 0, mapaBajando = -1;
    private boolean radarMetaPedido = false;
    /** 0 = Radar Doppler real (-2 h, si está activo), 1 = Previsión mm/h (+12 h), 2 = Probabilidad % (+12 h). */
    private int mapaModoIdx = 0;
    private double mapaRadioKm = Mapa.RADIO_KM;
    private double mapaFocoLat = Double.NaN, mapaFocoLon = Double.NaN;
    private boolean mapaJugando = false, actualizandoBarra = false;

    /** Modal a pantalla completa del Radar (null si cerrado). */
    private Dialog mapaDlg;
    private MapaView mapaDlgVista;
    private TextView mapaDlgTituloHora, mapaDlgEstado, mapaDlgFoco;
    private Pixel.Dibu mapaDlgPlayDibu;
    private SeekBar mapaDlgBarra;
    private LinearLayout mapaDlgTabs, mapaDlgLeyendaYahoo, mapaDlgLeyendaProb;

    private int ultimaPal = -1;
    private Pixel.Dibu gato, puntos, play, solD, lunaD;
    private Consejo consejo = new Consejo();
    private final List<View> celdas = new ArrayList<>();
    private final List<View> filas = new ArrayList<>();
    private final TextView[] medT = new TextView[8], medD = new TextView[8];
    private final Pixel.Dibu[] med = new Pixel.Dibu[8];
    private View[] conDatos;
    private LinearLayout nueva, mas, aviso;
    private Pixel.Dibu avisoD;
    private TextView nuevaT, nuevaB;
    private Dialog ventana;
    private TextView ventanaT, ventanaB;

    private final Runnable late = new Runnable() {
        @Override public void run() {
            if (isDestroyed() || isFinishing()) return;
            latido++;
            if (gato != null) gato.invalidate();
            if (med[1] != null) med[1].invalidate();
            if (med[6] != null) med[6].invalidate();
            if (marDibu != null && marCaja != null && marCaja.getVisibility() == View.VISIBLE) marDibu.invalidate();

            // Optimización CPU/batería: solo repinta el mapa si está visible en pantalla o abierto en modal!
            boolean mapaEnPantalla = (mapaDlg != null && mapaDlg.isShowing())
                || (mapaVista != null && mapaVista.getVisibility() == View.VISIBLE && mapaVista.getGlobalVisibleRect(rectVis));
            if (mapaEnPantalla && latido % 2 == 0) {
                mapaPaso++;
                if (mapaJugando) {
                    if (enModoRadar()) {
                        int nR = Tiempo.radarCuantos();
                        if (nR > 0) radarPaso = (radarPaso + 1) % nR;
                    } else if (mapaDatos != null && !mapaDatos.caducado(System.currentTimeMillis())) {
                        mapaHora = (mapaHora + 1) % Mapa.HORAS;
                    }
                }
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
        if (b != null) {
            dia = b.getInt("dia", -1);
            minuto = b.getInt("minuto", -1);
            enMas = b.getBoolean("mas");
            deWidget = b.getInt("widget");
            tiraModo = b.getInt("tiraModo", 0);
        }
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

        // Cabecera fija contextual (sustituye al velo vacío para no perder ciudad/día/hora al bajar!)
        barraContexto = new LinearLayout(this);
        barraContexto.setOrientation(LinearLayout.VERTICAL);
        LinearLayout ctxFila = new LinearLayout(this);
        ctxFila.setGravity(Gravity.CENTER_VERTICAL);
        ctxFila.setPadding(dp(16), dp(6), dp(16), dp(8));
        contextoT = Pixel.texto(this, "", 19, Pixel.CLARO);
        contextoT.setSingleLine(true);
        contextoT.setEllipsize(android.text.TextUtils.TruncateAt.END);
        contextoT.setOnClickListener(v -> sc.smoothScrollTo(0, 0));
        ctxFila.addView(contextoT, new LinearLayout.LayoutParams(0, -2, 1));
        contextoAhora = Pixel.boton(this, Idioma.t("Ahora", "Now"), false, v -> { para(); dia = minuto = -1; pinta(); });
        contextoAhora.setTextSize(16);
        contextoAhora.setMinHeight(dp(36));
        contextoAhora.setPadding(dp(10), dp(4), dp(10), dp(6));
        LinearLayout.LayoutParams calp = new LinearLayout.LayoutParams(-2, -2);
        calp.leftMargin = dp(8);
        ctxFila.addView(contextoAhora, calp);
        barraContexto.addView(ctxFila);
        contextoLinea = new View(this);
        barraContexto.addView(contextoLinea, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));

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
            l.addView(escena, new LinearLayout.LayoutParams(-1, Math.round(al * .6f)));
            l.addView(contenido);
            sc.addView(l);
            raiz.addView(sc);
            raiz.addView(barraContexto, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
            barraContexto.setAlpha(0f);
            barraContexto.setVisibility(View.GONE);
            sc.setOnScrollChangeListener((v, x, y, ox, oy) -> {
                int umbral = Math.max(dp(120), escena.getHeight() - techoPx - dp(36));
                float a = Math.max(0f, Math.min(1f, (y - umbral) / (float) dp(48)));
                barraContexto.setAlpha(a);
                barraContexto.setVisibility(a > 0.02f && !enMas ? View.VISIBLE : View.GONE);
            });
        }
        raiz.setOnApplyWindowInsetsListener((v, in) -> {
            techoPx = in.getSystemWindowInsetTop();
            if (!ancho) barraContexto.setPadding(0, techoPx, 0, 0);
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

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("dia", dia); b.putInt("minuto", minuto);
        b.putBoolean("mas", enMas); b.putInt("widget", deWidget);
        b.putInt("tiraModo", tiraModo);
    }
    @Override protected void onActivityResult(int q, int r, Intent i) {
        if (r == RESULT_OK) { enMas = false; dia = minuto = -1; diaDesplegado = -1; sc.scrollTo(0, 0); }
    }
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i); delWidget(i); para(); enMas = false; dia = minuto = -1; diaDesplegado = -1; sc.scrollTo(0, 0);
    }
    @Override protected void onResume() {
        super.onResume();
        visible = true;
        vuelve = false;
        sitios = Sitio.todos(this);
        if (!cabeMas()) enMas = false;
        if (sitio != Sitio.visto(this)) { enMas = false; sitio = Sitio.visto(this); dia = minuto = -1; diaDesplegado = -1; sc.scrollTo(0, 0); }
        if (!Tiempo.usarRadarReal(this) && mapaModoIdx == 0) mapaModoIdx = 1;
        o = Tiempo.datos(this, sitio);
        diaPintado = -9;
        pinta();
        paisaje.anima(true);
        hilo.post(late);
        actualiza(10 * Tiempo.MINUTO);
        new Thread(() -> {
            if (!Sitio.sigueme(getApplicationContext())) return;
            int s = Sitio.aqui(this);
            runOnUiThread(() -> { if (visible && !isDestroyed() && !isFinishing() && sitio == s) { o = null; dia = minuto = -1; diaPintado = -9; bajando = -1; pinta(); actualiza(0); } });
        }).start();
        Version.oyente = () -> runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) pintaNueva(); });
        pintaNueva();
        if (Version.tocaMirar(this)) new Thread(() -> {
            Version.mira(getApplicationContext());
            runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) pintaNueva(); });
        }).start();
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
        ventana.setOnCancelListener(d -> { Version.pospuesta = Version.nueva(this); ventana = null; });
        Window w = ventana.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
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
            catch (java.io.IOException e) { runOnUiThread(() -> { if (isDestroyed() || isFinishing()) return; Version.error = Version.motivo(e); pintaNueva(); }); }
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
        hilo.removeCallbacksAndMessages(null);
        tileExec.shutdownNow();
        if (mapaVista != null) mapaVista.cierra();
        if (mapaDlgVista != null) mapaDlgVista.cierra();
        if (mapaDlg != null) { mapaDlg.dismiss(); mapaDlg = null; }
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
                if (isDestroyed() || isFinishing() || sitio != mio) return;
                o = n; diaPintado = -9;
                actualizar.setText(Idioma.t("Actualizar", "Update"));
                pinta();
                if (!bien && !enMas) estado.setText(Idioma.t("No he podido bajar los datos. Mira la conexión y vuelve a probar.", "Could not download the data. Check your connection and try again."));
            });
        }).start();
    }

    private boolean cabeMas() { return sitios.size() < Sitio.TOPE; }
    private int cual() { return enMas ? sitios.size() : sitios.indexOf(sitio); }
    private int junto(int paso) {
        int i = Math.floorMod(cual() + paso, sitios.size() + (cabeMas() ? 1 : 0));
        return i == sitios.size() ? Paisaje.MAS : sitios.get(i);
    }
    private void cambia(int paso) {
        int va = junto(paso);
        para();
        dia = minuto = -1; diaDesplegado = -1; diaPintado = -9;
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
            @Override public void reintenta() { actualiza(0); }
        });
        f.addView(paisaje, new FrameLayout.LayoutParams(-1, -1));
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

        // Tarjeta automática: lluvia en los próximos 90-120 min (minutely_15, sin llamadas extra!)
        lluvia15Caja = tabla(LinearLayout.VERTICAL);
        lluvia15Caja.setVisibility(View.GONE);
        lluvia15T = Pixel.texto(this, "", 21, Pixel.FRIO);
        lluvia15D = Pixel.texto(this, "", 17, Pixel.SUAVE);
        lluvia15G = new Pixel.Dibu(this, w -> Dibujo.barraLluvia15(w == 0 ? 60 : w, null));
        lluvia15Caja.addView(lluvia15T);
        lluvia15Caja.addView(lluvia15D, mide(4));
        lluvia15Caja.addView(lluvia15G, mide(8));
        LinearLayout l15Eje = new LinearLayout(this);
        for (String tx : new String[]{Idioma.t("Ahora", "Now"), "+30 m", "+1 h", "+2 h"}) {
            TextView tv = Pixel.texto(this, tx, 14, Pixel.SUAVE);
            tv.setGravity(tx.equals("+2 h") ? Gravity.END : tx.equals(Idioma.t("Ahora", "Now")) ? Gravity.START : Gravity.CENTER);
            l15Eje.addView(tv, new LinearLayout.LayoutParams(0, -2, 1));
        }
        lluvia15Caja.addView(l15Eje, mide(4));
        contenido.addView(lluvia15Caja, mide(8));

        tituloDia = titulo("");
        contenido.addView(tituloDia, mide(8));

        // Selector segmentado 24 h: Temp | Lluvia | Viento
        tiraTabs = new LinearLayout(this);
        contenido.addView(tiraTabs, mide(8));
        montaTiraTabs();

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
            c.addView(Pixel.texto(this, "", 20, Pixel.CLARO), arriba(-2, 6));
            c.addView(Pixel.texto(this, "", 15, Pixel.FRIO), arriba(-2, 4));
            c.setAccessibilityDelegate(Pixel.COMO_BOTON);
            c.setOnClickListener(v -> { para(); minuto = hora * 60; pinta(); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Math.max(dp(64), 23 * Pixel.s), -2);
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
        for (int i = 0; i < 8; i++) {
            if (i % 2 == 0) {
                fila = new LinearLayout(this);
                medidas.addView(fila, mide(i == 0 ? 0 : 8));
            }
            LinearLayout c = tabla(LinearLayout.VERTICAL);
            med[i] = new Pixel.Dibu(this, w -> new Cuadro(46, 26));
            medT[i] = Pixel.texto(this, "", 21, Pixel.CLARO);
            medD[i] = Pixel.texto(this, "", 17, Pixel.SUAVE);
            c.addView(med[i], new LinearLayout.LayoutParams(-2, -2));
            c.addView(medT[i], mide(12)); c.addView(medD[i], mide(4));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1);
            if (i % 2 == 1) p.leftMargin = dp(8);
            fila.addView(c, p);
        }
        contenido.addView(medidas, mide(8));

        // Tarjeta marina contextual (solo en Paraje.COSTA con caché de 3 h)
        marCaja = tabla(LinearLayout.HORIZONTAL);
        marCaja.setGravity(Gravity.CENTER_VERTICAL);
        marCaja.setVisibility(View.GONE);
        marDibu = new Pixel.Dibu(this, w -> Dibujo.oleaje(marDatos != null ? marDatos.olaM : 1.0, latido));
        marCaja.addView(marDibu);
        LinearLayout marTxt = new LinearLayout(this);
        marTxt.setOrientation(LinearLayout.VERTICAL);
        marT = Pixel.texto(this, "", 21, Pixel.CLARO);
        marD = Pixel.texto(this, "", 17, Pixel.SUAVE);
        marTxt.addView(marT); marTxt.addView(marD, mide(4));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, -2, 1);
        mlp.leftMargin = dp(12);
        marCaja.addView(marTxt, mlp);
        contenido.addView(marCaja, mide(8));

        // ---------- Radar cartográfico en pixel art (Lluvia, Nieve, Hielo y Mixto) ----------
        mapaCabecera = new LinearLayout(this);
        mapaCabecera.setGravity(Gravity.CENTER_VERTICAL);
        mapaCabecera.addView(titulo(Idioma.t("Radar", "Radar")), new LinearLayout.LayoutParams(0, -2, 1));
        mapaRecargaBtn = iconoBotonMapa(w -> Dibujo.refrescar(5), Idioma.t("Actualizar radar", "Refresh radar"), v -> {
            synchronized (tilesEnCurso) { tilesFallidos.clear(); }
            if (enModoRadar()) pideMetaRadarAsync(true); else cargaMapa(true);
            if (mapaVista != null) mapaVista.invalidate();
            if (mapaDlgVista != null) mapaDlgVista.invalidate();
        });
        mapaZoomBtn = iconoBotonMapa(w -> Dibujo.ampliar(5), Idioma.t("Ampliar radar", "Full screen radar"), v -> abreMapaGrande());
        mapaCabecera.addView(mapaRecargaBtn, new LinearLayout.LayoutParams(dp(42), dp(42)));
        LinearLayout.LayoutParams zlp = new LinearLayout.LayoutParams(dp(42), dp(42)); zlp.leftMargin = dp(6);
        mapaCabecera.addView(mapaZoomBtn, zlp);
        contenido.addView(mapaCabecera, mide(28));

        mapaCaja = tabla(LinearLayout.VERTICAL);
        mapaTabs = new LinearLayout(this);
        mapaCaja.addView(mapaTabs, mide(0));

        mapaVista = new MapaView(this, false);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
        mp.gravity = Gravity.CENTER_HORIZONTAL;
        mp.topMargin = dp(10);
        mapaCaja.addView(mapaVista, mp);

        mapaFocoT = Pixel.texto(this, "", 16, Pixel.CALIDO);
        mapaFocoT.setVisibility(View.GONE);
        mapaCaja.addView(mapaFocoT, mide(6));

        mapaEstado = Pixel.texto(this, Idioma.t("Cargando mapa y radar…", "Loading map and radar…"), 17, Pixel.SUAVE);
        mapaCaja.addView(mapaEstado, mide(8));

        mapaLeyendaYahoo = creaLeyendaYahoo(mapaCaja);
        mapaLeyendaProb = creaLeyendaProb(mapaCaja);

        // Línea de tiempo clara debajo del mapa (Play/Pausa pixel + < + SeekBar + >)
        mapaTimeline = new LinearLayout(this);
        mapaTimeline.setOrientation(LinearLayout.VERTICAL);
        LinearLayout tlFila = new LinearLayout(this);
        tlFila.setGravity(Gravity.CENTER_VERTICAL);
        mapaPlayDibu = new Pixel.Dibu(this, w -> mapaJugando ? Dibujo.pausa(5) : Dibujo.play(5));
        mapaPlayBtn = envuelveIconoBoton(mapaPlayDibu, Idioma.t("Reproducir", "Play"), v -> toggleMapaPlay());
        tlFila.addView(mapaPlayBtn, new LinearLayout.LayoutParams(dp(44), dp(42)));
        TextView prevB = miniBotonMapa("<", Idioma.t("Paso anterior", "Previous step"), v -> mueveMapaPaso(-1));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(40), dp(42)); plp.leftMargin = dp(6);
        tlFila.addView(prevB, plp);
        mapaBarra = new SeekBar(this);
        mapaBarra.setMax(Mapa.HORAS - 1);
        mapaBarra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean user) {
                if (!user || actualizandoBarra) return;
                mapaJugando = false;
                if (enModoRadar()) radarPaso = p; else mapaHora = p;
                pintaMapa();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { mapaJugando = false; }
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        tlFila.addView(mapaBarra, new LinearLayout.LayoutParams(0, -2, 1));
        TextView nextB = miniBotonMapa(">", Idioma.t("Siguiente paso", "Next step"), v -> mueveMapaPaso(+1));
        tlFila.addView(nextB, new LinearLayout.LayoutParams(dp(40), dp(42)));
        mapaTimeline.addView(tlFila);

        LinearLayout ejeFila = new LinearLayout(this);
        mapaEjeIzq = Pixel.texto(this, "-2 h", 14, Pixel.SUAVE);
        mapaEjeMed = Pixel.texto(this, "-1 h", 14, Pixel.SUAVE); mapaEjeMed.setGravity(Gravity.CENTER);
        mapaEjeDer = Pixel.texto(this, Idioma.t("Ahora", "Now"), 14, Pixel.SUAVE); mapaEjeDer.setGravity(Gravity.END);
        ejeFila.addView(mapaEjeIzq, new LinearLayout.LayoutParams(0, -2, 1));
        ejeFila.addView(mapaEjeMed, new LinearLayout.LayoutParams(0, -2, 1));
        ejeFila.addView(mapaEjeDer, new LinearLayout.LayoutParams(0, -2, 1));
        mapaTimeline.addView(ejeFila, mide(2));
        mapaCaja.addView(mapaTimeline, mide(10));

        mapaCarga = Pixel.boton(this, Idioma.t("Cargar previsión (+12 h)", "Load forecast (+12 h)"), false, v -> cargaMapa(true));
        mapaCarga.setVisibility(View.GONE);
        mapaCaja.addView(mapaCarga, mide(10));
        contenido.addView(mapaCaja, mide(8));

        conDatos = new View[]{tituloDia, tiraTabs, tira, g, ts, semana, tc, cielo, tm, medidas, mapaCabecera, mapaCaja, mandos};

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
        TextView cred = Pixel.texto(this, Idioma.t("Datos: Open-Meteo (CC BY 4.0), CAMS · Mapas: Esri · Radar: RainViewer", "Data: Open-Meteo (CC BY 4.0), CAMS · Maps: Esri · Radar: RainViewer"), 15, Pixel.SUAVE);
        cred.setGravity(Gravity.CENTER_VERTICAL);
        cred.setMinHeight(dp(48));
        cred.setOnClickListener(v -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/"))); } catch (android.content.ActivityNotFoundException e) { /* sin navegador */ }
        });
        contenido.addView(cred, mide(8));
    }

    private TextView miniBotonMapa(String txt, String desc, View.OnClickListener al) {
        TextView b = Pixel.boton(this, txt, false, al);
        b.setSingleLine(true);
        b.setTextSize(16);
        b.setMinHeight(dp(42));
        b.setPadding(dp(10), 0, dp(10), dp(2));
        b.setContentDescription(desc);
        return b;
    }

    private FrameLayout iconoBotonMapa(Pixel.Fuente f, String desc, View.OnClickListener al) {
        return envuelveIconoBoton(new Pixel.Dibu(this, f), desc, al);
    }

    private FrameLayout envuelveIconoBoton(Pixel.Dibu dibu, String desc, View.OnClickListener al) {
        FrameLayout fb = new FrameLayout(this);
        fb.setBackground(new Pixel.Marco(Pixel.Marco.BOTON));
        fb.setContentDescription(desc);
        fb.setAccessibilityDelegate(Pixel.COMO_BOTON);
        fb.setOnClickListener(al);
        fb.addView(dibu, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        return fb;
    }

    private void montaTiraTabs() {
        tiraTabs.removeAllViews();
        String[] n = {Idioma.t("Temp", "Temp"), Idioma.t("Lluvia", "Rain"), Idioma.t("Viento", "Wind")};
        for (int i = 0; i < n.length; i++) {
            int modo = i;
            boolean sel = tiraModo == i;
            TextView b = Pixel.boton(this, n[i], sel, v -> {
                if (tiraModo == modo) return;
                tiraModo = modo;
                montaTiraTabs();
                if (o != null) pintaTira(dia >= 0 && o.vale(dia) ? dia : hoy(), hoy());
            });
            b.setTextSize(17);
            b.setMinHeight(dp(40));
            b.setPadding(dp(10), dp(4), dp(10), dp(6));
            b.setSelected(sel);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.leftMargin = dp(6);
            tiraTabs.addView(b, lp);
        }
    }

    private boolean enModoRadar() {
        return mapaModoIdx == 0 && Tiempo.usarRadarReal(this);
    }

    private void montaMapaTabs(LinearLayout cont) {
        if (cont == null) return;
        cont.removeAllViews();
        boolean conReal = Tiempo.usarRadarReal(this);
        int[] modos = conReal ? new int[]{0, 1, 2} : new int[]{1, 2};
        String[] n = conReal
            ? new String[]{Idioma.t("Radar", "Radar"), "mm/h", "%"}
            : new String[]{"mm/h", "%"};
        if (!conReal && mapaModoIdx == 0) mapaModoIdx = 1;
        for (int i = 0; i < n.length; i++) {
            int modo = modos[i];
            boolean sel = mapaModoIdx == modo;
            TextView b = Pixel.boton(this, n[i], sel, v -> {
                mapaModoIdx = modo;
                mapaJugando = false;
                mapaFocoLat = mapaFocoLon = Double.NaN;
                montaMapaTabs(mapaTabs);
                if (mapaDlgTabs != null) montaMapaTabs(mapaDlgTabs);
                if (modo == 0) pideMetaRadarAsync(false);
                else if (mapaDatos == null || mapaDatos.caducado(System.currentTimeMillis())) cargaMapa(true);
                pintaMapa();
            });
            b.setSingleLine(true);
            b.setTextSize(16);
            b.setMinHeight(dp(42));
            b.setPadding(dp(6), 0, dp(6), dp(2));
            b.setSelected(sel);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1);
            if (i > 0) lp.leftMargin = dp(6);
            cont.addView(b, lp);
        }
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
        Consejo.Aviso av = hay && d == hoy ? Consejo.aviso(o, ahora) : null;
        aviso.setVisibility(av == null ? View.GONE : View.VISIBLE);
        if (av != null) { avisoT.setText(av.texto); avisoD.pon(av.dibujo); }
        vacio.setVisibility(hay || enMas ? View.GONE : View.VISIBLE);

        // Actualizar cabecera contextual fija
        if (hay) {
            boolean fueraAhora = minuto >= 0 || d != hoy;
            String diaCorto = nombreDia(d, hoy, false);
            contextoT.setText(f.lugar + " · " + f.estado.grados + "° · " + diaCorto + " " + f.reloj);
            contextoAhora.setVisibility(fueraAhora ? View.VISIBLE : View.GONE);
        }

        // Lluvia próxima (próximos 90-120 min, automática solo cuando viene agua hoy!)
        pintaLluvia15(hay && d == hoy, ahora);

        boolean cambia = Pixel.pal != palPintada;
        if (hay) {
            int h = f.estado.hora;
            ahoraBoton.setVisibility(minuto >= 0 || d != hoy ? View.VISIBLE : View.INVISIBLE);
            boolean otroDia = d != diaPintado;
            if (otroDia) { pintaTira(d, hoy); pintaSemana(d, hoy); }
            if (otroDia || h != horaPintada) {
                pintaHora(d, h, f, ahora);
                cambia = true;
                // Sincroniza el mapa con la hora elegida si cae dentro de las 12 h del mapa
                if (mapaDatos != null && !enModoRadar() && !mapaJugando && d == hoy) {
                    int idxM = mapaDatos.indiceHora(o.momento(d, h * 60));
                    if (idxM >= 0) mapaHora = idxM;
                }
            }
            pintaSol(d, minuto < 0 ? o.minuto(ahora) : minuto);
            pintaMar();
            if (mapaSitio != sitio) {
                mapaSitio = sitio;
                mapaJugando = false;
                mapaFocoLat = mapaFocoLon = Double.NaN;
                mapaDatos = Tiempo.mapa(this, sitio);
                mapaRadioKm = mapaDatos != null ? mapaDatos.radioKm : Mapa.RADIO_KM;
                mapaHora = mapaDatos != null ? Math.max(0, mapaDatos.horaActual(ahora)) : 0;
                if (mapaVista != null && o != null) mapaVista.centraEnCiudad(o.lat, o.lon);
                if (Tiempo.usarRadarReal(this)) pideMetaRadarAsync(false);
                if (mapaDatos == null || Tiempo.mapaCaducado(this, sitio)) cargaMapa(false);
            }
            if (enModoRadar() && Tiempo.radarCuantos() == 0) pideMetaRadarAsync(false);
            montaMapaTabs(mapaTabs);
            pintaMapa();
            diaPintado = d; horaPintada = h;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(o.bajado);
            String provTag = Tiempo.proveedor(this) == Tiempo.PROV_MET_NO ? " · MET Norway" : "";
            estado.setText(Idioma.t("Actualizado a las ", "Updated at ") + Tiempo.reloj(o.bajado, c.getTimeZone())
                + (ahora - o.bajado > 20 * Tiempo.HORA ? Idioma.t(" del ", " on ") + Tiempo.fecha(o.bajado, c.getTimeZone(), true) : "") + provTag);
        } else {
            marCaja.setVisibility(View.GONE);
            estado.setText(f.texto);
        }
        if (cambia) {
            palPintada = Pixel.pal;
            ultimaPal = Escena.paleta(f.estado);
            View r = (View) sc.getParent();
            r.getRootView().setBackgroundColor(Pixel.color(0));
            barraContexto.setBackgroundColor(Pixel.color(0));
            contextoLinea.setBackgroundColor(Pixel.mezcla(Pixel.pal[0], Pixel.pal[4], .22f));
            Pixel.tinta(sc); Pixel.tinta(mandos); Pixel.tinta(barraContexto);
            if (ventana != null) Pixel.tinta(ventana.getWindow().getDecorView());
            if (mapaDlg != null && mapaDlg.isShowing()) Pixel.tinta(mapaDlg.getWindow().getDecorView());
            pintaMapa();
        }
    }

    /** Tarjeta automática de lluvia en los próximos 90-120 min (minutely_15). */
    private void pintaLluvia15(boolean mostrarSiHay, long ahora) {
        float[] mm15 = mostrarSiHay && o != null ? o.lluviaProxima15(ahora) : null;
        lluvia15Caja.setVisibility(mm15 == null ? View.GONE : View.VISIBLE);
        if (mm15 == null) return;
        int primero = -1, fin = -1;
        float pico = 0f;
        for (int i = 0; i < mm15.length; i++) {
            if (mm15[i] >= 0.15f) {
                if (primero < 0) primero = i;
                fin = i;
                if (mm15[i] > pico) pico = mm15[i];
            }
        }
        String inten = pico < 1.5f ? Idioma.t("débil", "light")
            : pico < 4f ? Idioma.t("moderada", "moderate")
            : Idioma.t("fuerte", "heavy");
        String tit;
        if (primero == 0) {
            int minFin = (fin + 1) * 15;
            tit = fin >= mm15.length - 1
                ? Idioma.t("Lloviendo ahora · sigue al menos 2 h", "Raining now · continues for 2 h")
                : Idioma.t("Lloviendo ahora · amaina en ~", "Raining now · eases in ~") + minFin + " min";
        } else {
            tit = Idioma.t("Empieza a llover en ~", "Rain starts in ~") + (primero * 15) + " min";
        }
        lluvia15T.setText(tit);
        lluvia15D.setText(Idioma.t("Intensidad ", "Intensity: ") + inten + " (" + Tiempo.lluvia(pico) + "/h)");
        lluvia15G.pon(w -> Dibujo.barraLluvia15(w == 0 ? 60 : w, mm15));
    }

    /** Tarjeta marina contextual (solo sitios de costa, bajo demanda y caché 3 h). */
    private void pintaMar() {
        boolean esCosta = Tiempo.usarMar(this) && Tiempo.paisaje(this, sitio) == Paraje.COSTA;
        if (!esCosta) { marCaja.setVisibility(View.GONE); return; }
        if (marSitio != sitio) {
            marSitio = sitio;
            marDatos = Tiempo.mar(this, sitio);
        }
        if (Tiempo.marCaducado(this, sitio) && marBajando != sitio) {
            int mio = marBajando = sitio;
            new Thread(() -> {
                boolean ok = Tiempo.bajaMar(getApplicationContext(), mio);
                Tiempo.MarDatos md = ok ? Tiempo.mar(getApplicationContext(), mio) : null;
                runOnUiThread(() -> {
                    if (marBajando == mio) marBajando = -1;
                    if (isDestroyed() || isFinishing() || sitio != mio || md == null) return;
                    marDatos = md;
                    pintaMar();
                });
            }).start();
        }
        if (marDatos == null) { marCaja.setVisibility(View.GONE); return; }
        marCaja.setVisibility(View.VISIBLE);
        String ola = Double.isNaN(marDatos.olaM) ? "–" : String.format(java.util.Locale.ROOT, "%.1f m", marDatos.olaM).replace(".", Idioma.t(",", "."));
        String agua = Double.isNaN(marDatos.aguaC) ? "" : Idioma.t(" · Agua ", " · Sea ") + grados(marDatos.aguaC);
        String per = Double.isNaN(marDatos.periodoS) ? "" : Idioma.t("Periodo ", "Period ") + Math.round(marDatos.periodoS) + " s";
        marT.setText(Idioma.t("Mar: olas ", "Sea: waves ") + ola + agua);
        marD.setText(per.isEmpty() ? Idioma.t("Estado costero (Open-Meteo Marine)", "Coastal state (Open-Meteo Marine)") : per + " · Open-Meteo Marine");
        marDibu.pon(w -> Dibujo.oleaje(marDatos.olaM, latido));
    }

    private void pintaTira(int d, int hoy) {
        tituloDia.setText(nombreDia(d, hoy, true) + ", " + grados(o.dv("temperature_2m_min", d)) + Idioma.t(" a ", " to ") + grados(o.dv("temperature_2m_max", d)));
        boolean moja = false;
        boolean enMi = Tiempo.enMillas(this);
        for (int h = 0; h < 24; h++) moja |= o.v("precipitation_probability", o.pos(d, h)) >= 5;
        for (int h = 0; h < 24; h++) {
            int i = o.pos(d, h), cod = (int) o.v("weather_code", i);
            boolean noche = o.noche(o.momento(d, h * 60));
            LinearLayout c = (LinearLayout) celdas.get(h);
            TextView tvHora = (TextView) c.getChildAt(0);
            Pixel.Dibu dibu = (Pixel.Dibu) c.getChildAt(1);
            TextView tvMain = (TextView) c.getChildAt(2);
            TextView tvSub = (TextView) c.getChildAt(3);

            tvHora.setText(Tiempo.hora(h));
            double p = o.v("precipitation_probability", i);
            double mm = o.v("precipitation", i);
            double vi = o.v("wind_speed_10m", i);
            double ra = o.v("wind_gusts_10m", i);
            double di = o.v("wind_direction_10m", i);

            if (tiraModo == 1) {
                dibu.pon(w -> Dibujo.tiempo(cod, noche));
                tvMain.setText(Double.isNaN(mm) || mm < 0.05 ? "0 mm" : Tiempo.lluvia(mm));
                tvSub.setText(Double.isNaN(p) ? " " : Math.round(p) + " %");
                tvSub.setVisibility(View.VISIBLE);
                c.setContentDescription(Tiempo.hora(h) + ", " + Idioma.t("lluvia ", "rain ") + Tiempo.lluvia(mm) + ", " + Math.round(p) + " %");
            } else if (tiraModo == 2) {
                dibu.pon(w -> Dibujo.flechaViento((float) (Double.isNaN(di) ? 0 : di) + 180f));
                tvMain.setText(Double.isNaN(vi) ? "–" : Tiempo.viento(vi));
                tvSub.setText(Double.isNaN(ra) ? " " : Idioma.t("r ", "g ") + Math.round(enMi ? ra / 1.609344 : ra));
                tvSub.setVisibility(View.VISIBLE);
                c.setContentDescription(Tiempo.hora(h) + ", " + Idioma.t("viento ", "wind ") + Tiempo.viento(vi));
            } else {
                dibu.pon(w -> Dibujo.tiempo(cod, noche));
                tvMain.setText(grados(o.v("temperature_2m", i)));
                tvSub.setText(p >= 5 ? Math.round(p) + " %" : " ");
                tvSub.setVisibility(moja ? View.VISIBLE : View.GONE);
                c.setContentDescription(Tiempo.hora(h) + ", " + Tiempo.nombre(cod, noche) + ", " + grados(o.v("temperature_2m", i)) + (p >= 5 ? Idioma.t(", lluvia ", ", rain ") + Math.round(p) + " %" : ""));
            }
        }
    }

    /** La semana: al pulsar un día despliega su resumen inline sin saltar bruscamente arriba! */
    private void pintaSemana(int d, int hoy) {
        semana.removeAllViews();
        filas.clear();
        double mn = 99, mx = -99;
        for (int i = 0; i < o.cuantos(); i++) if (o.vale(i)) {
            mn = Math.min(mn, o.dv("temperature_2m_min", i));
            mx = Math.max(mx, o.dv("temperature_2m_max", i));
        }
        double base = mn, rango = Math.max(1, mx - mn);
        long ahora = System.currentTimeMillis();
        double tempHoy = (o.ya != null && !Double.isNaN(o.ya.optDouble("temperature_2m")))
            ? o.ya.optDouble("temperature_2m")
            : (o.vale(hoy) ? o.v("temperature_2m", o.pos(hoy, o.hora(ahora))) : Double.NaN);

        for (int i = 0; i < o.cuantos(); i++) {
            if (!o.vale(i)) continue;
            int cual = i, cod = (int) o.dv("weather_code", i);
            double a = o.dv("temperature_2m_min", i), b = o.dv("temperature_2m_max", i), p = o.dv("precipitation_probability_max", i);
            boolean abierto = i == diaDesplegado;
            boolean elegido = i == d;

            LinearLayout env = new LinearLayout(this);
            env.setOrientation(LinearLayout.VERTICAL);
            env.setBackground(new Pixel.Marco(elegido ? Pixel.Marco.BOTON : Pixel.Marco.TABLA));

            LinearLayout l = new LinearLayout(this);
            l.setGravity(Gravity.CENTER_VERTICAL);
            l.setPadding(dp(12), dp(6), dp(10), dp(8));
            l.setMinimumHeight(dp(52));
            l.addView(Pixel.texto(this, nombreDia(i, hoy, false), 20, i < hoy ? Pixel.SUAVE : Pixel.CLARO), new LinearLayout.LayoutParams(0, -2, Idioma.es() ? 1.15f : 1.5f));
            l.addView(new Pixel.Dibu(this, w -> Dibujo.tiempo(cod, false)));
            TextView ll = Pixel.texto(this, p >= 5 ? Math.round(p) + " %" : "", 16, Pixel.FRIO);
            ll.setGravity(Gravity.CENTER);
            l.addView(ll, new LinearLayout.LayoutParams(0, -2, .85f));
            TextView ta = Pixel.texto(this, grados(a), 19, Pixel.FRIO), tb = Pixel.texto(this, grados(b), 19, Pixel.CALIDO);
            ta.setGravity(Gravity.END); tb.setGravity(Gravity.END);
            l.addView(ta, new LinearLayout.LayoutParams(0, -2, .58f));
            float x = (float) ((a - base) / rango), y = (float) ((b - base) / rango);
            float puntoHoy = (i == hoy && !Double.isNaN(tempHoy)) ? Math.max(0f, Math.min(1f, (float) ((tempHoy - base) / rango))) : -1f;
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, Idioma.es() ? 1.35f : 1.0f);
            tp.leftMargin = tp.rightMargin = dp(6);
            l.addView(new Pixel.Dibu(this, w -> Dibujo.tramo(w == 0 ? 20 : w, x, y, puntoHoy)), tp);
            l.addView(tb, new LinearLayout.LayoutParams(0, -2, .58f));
            Pixel.Dibu chev = new Pixel.Dibu(this, w -> Dibujo.chevron(4, abierto));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.leftMargin = dp(6);
            l.addView(chev, clp);

            l.setContentDescription(nombreDia(i, hoy, true) + ", " + Tiempo.nombre(cod, false) + Idioma.t(", de ", ", ") + grados(a) + Idioma.t(" a ", " to ") + grados(b) + (p >= 5 ? Idioma.t(", lluvia ", ", rain ") + Math.round(p) + " %" : ""));
            l.setSelected(elegido);
            l.setAccessibilityDelegate(Pixel.COMO_BOTON);
            l.setOnClickListener(v -> {
                diaDesplegado = (diaDesplegado == cual) ? -1 : cual;
                pintaSemana(d, hoy);
            });
            env.addView(l);

            if (abierto) {
                LinearLayout det = new LinearLayout(this);
                det.setOrientation(LinearLayout.VERTICAL);
                det.setPadding(dp(12), dp(2), dp(12), dp(12));
                double mmDia = o.dv("precipitation_sum", cual);
                double wMax = o.dv("wind_speed_10m_max", cual);
                double uvMax = o.dv("uv_index_max", cual);
                if (Double.isNaN(wMax) || Double.isNaN(uvMax)) {
                    double wm = 0, um = 0;
                    for (int h = 0; h < 24; h++) {
                        int idx = o.pos(cual, h);
                        double wv = o.v("wind_speed_10m", idx); if (!Double.isNaN(wv) && wv > wm) wm = wv;
                        double uv = o.v("uv_index", idx); if (!Double.isNaN(uv) && uv > um) um = uv;
                    }
                    if (Double.isNaN(wMax)) wMax = wm;
                    if (Double.isNaN(uvMax)) uvMax = um;
                }
                long sale = o.sale(cual), pone = o.pone(cual);
                String solStr = pone > sale ? Tiempo.reloj(sale, o.zona) + " – " + Tiempo.reloj(pone, o.zona) : "–";
                det.addView(Pixel.texto(this, Tiempo.nombre(cod, false)
                    + (Double.isNaN(mmDia) ? "" : " · " + Idioma.t("Lluvia ", "Rain ") + Tiempo.lluvia(mmDia))
                    + (p >= 5 ? " (" + Math.round(p) + " %)" : ""), 17, Pixel.CLARO));
                det.addView(Pixel.texto(this, Idioma.t("Viento máx. ", "Max wind ") + Tiempo.viento(wMax)
                    + " · UV " + Math.round(uvMax)
                    + " · " + Idioma.t("Sol ", "Sun ") + solStr, 16, Pixel.SUAVE), mide(4));

                TextView verBtn = Pixel.boton(this, Idioma.t("Ver este día en el paisaje", "View this day in landscape"), false, v -> {
                    para();
                    dia = cual; minuto = cual == hoy() ? -1 : 12 * 60;
                    pinta();
                    sc.smoothScrollTo(0, 0);
                });
                verBtn.setTextSize(17);
                verBtn.setMinHeight(dp(42));
                det.addView(verBtn, mide(8));
                env.addView(det);
            }

            semana.addView(env, mide(i == 0 ? 0 : 4));
            filas.add(env);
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
            ra = o.v("wind_gusts_10m", i), di = o.v("wind_direction_10m", i), pr = o.v("pressure_msl", i), pa = i >= 3 ? o.v("pressure_msl", i - 3) : Double.NaN, km = o.v("visibility", i) / 1000,
            mm = o.v("precipitation", i), prob = o.v("precipitation_probability", i), mmDia = o.dv("precipitation_sum", d), nubes = o.v("cloud_cover", i),
            aqi = o.aire("european_aqi", momento), p25 = o.aire("pm2_5", momento), p10 = o.aire("pm10", momento);

        // Viento: incluye unidad en rachas (km/h o mph) y brújula con N!
        medida(0, vi, Idioma.t("Viento ", "Wind ") + Tiempo.viento(vi),
            rumbo(di) + (Double.isNaN(ra) ? "" : Idioma.t(". Rachas de ", ". Gusts ") + Tiempo.racha(ra)),
            w -> Dibujo.brujula((float) di + 180));
        medida(1, hum, Idioma.t("Humedad ", "Humidity ") + Math.round(hum) + " %", Idioma.t("Rocío a ", "Dew point ") + grados(roc), w -> Dibujo.tarro((float) hum / 100, latido));
        int u = (int) Math.round(uv);
        medida(2, uv, "UV " + u + ", " + (u < 3 ? Idioma.t("bajo", "low") : u < 6 ? Idioma.t("moderado", "moderate") : u < 8 ? Idioma.t("alto", "high") : u < 11 ? Idioma.t("muy alto", "very high") : Idioma.t("extremo", "extreme")),
            u < 3 ? Idioma.t("No hace falta crema", "No sunscreen needed") : u < 8 ? Idioma.t("Ponte crema", "Wear sunscreen") : Idioma.t("Evita el sol directo", "Avoid direct sun"), w -> Dibujo.escalera(11, u));

        // Calidad del aire: valor numérico explícito EAQI + categoría semántica
        int na = aqi <= 20 ? 1 : aqi <= 40 ? 2 : aqi <= 60 ? 3 : aqi <= 80 ? 4 : aqi <= 100 ? 5 : 6;
        String[] nombres = {"", Idioma.t("bueno", "good"), Idioma.t("aceptable", "fair"), Idioma.t("moderado", "moderate"), Idioma.t("malo", "poor"), Idioma.t("muy malo", "very poor"), Idioma.t("pésimo", "extremely poor")};
        medida(3, aqi, "EAQI " + Math.round(aqi) + " · " + nombres[na], Idioma.t("PM2,5: ", "PM2.5: ") + Math.round(p25) + ", PM10: " + Math.round(p10), w -> Dibujo.escalera(6, na));

        double dif = pr - pa;
        medida(4, pr, Math.round(pr) + " hPa", Double.isNaN(dif) || Math.abs(dif) < 1 ? Idioma.t("Presión estable", "Pressure steady") : dif > 0 ? Idioma.t("Presión subiendo", "Pressure rising") : Idioma.t("Presión bajando", "Pressure falling"), w -> Dibujo.barometro((float) (pr - 980) / 65));

        // Visibilidad universal (sin "Hasta la sierra" hardcodeado!)
        medida(5, km, Idioma.t("Se ve a ", "Visible to ") + Tiempo.distancia(km),
            km >= 20 ? Idioma.t("Visibilidad excelente", "Excellent visibility") : km >= 8 ? Idioma.t("Algo de bruma", "A bit of haze") : km >= 2 ? Idioma.t("Poca visibilidad", "Poor visibility") : Idioma.t("Niebla cerrada", "Thick fog"),
            w -> Dibujo.sierras(km));

        double mmVal = Double.isNaN(mm) ? 0 : mm, probVal = Double.isNaN(prob) ? 0 : prob;
        String diaTx = Double.isNaN(mmDia) ? "" : Idioma.t("Día: ", "Day: ") + Tiempo.lluvia(mmDia);
        medida(6, Double.isNaN(mm) ? prob : mm,
            Double.isNaN(mm) ? Idioma.t("Lluvia: sin cantidad", "Rain: no amount") : Idioma.t("Lluvia ", "Rain ") + Tiempo.lluvia(mm),
            Double.isNaN(prob) ? diaTx : Math.round(prob) + " %" + (diaTx.isEmpty() ? "" : " · " + diaTx),
            w -> Dibujo.pluviometro(mmVal, probVal, latido));
        long nub = Math.round(nubes);
        float faseNubes = noche ? Astro.fase(momento) : -1;
        medida(7, nubes,
            Idioma.t("Nubes ", "Clouds ") + nub + " %",
            nub < 15 ? Idioma.t("Cielo despejado", "Clear sky") : nub <= 33 ? Idioma.t("Algunas nubes", "A few clouds") : nub <= 66 ? Idioma.t("Medio nublado", "Partly cloudy") : Idioma.t("Nublado", "Cloudy"),
            w -> Dibujo.nubosidad(nubes, faseNubes));
    }
    private void medida(int i, double v, String t, String d, Pixel.Fuente f) {
        boolean hay = !Double.isNaN(v);
        medT[i].setText(hay ? t : new String[]{Idioma.t("Viento", "Wind"), Idioma.t("Humedad", "Humidity"), "UV", Idioma.t("Aire", "Air"), Idioma.t("Presión", "Pressure"), Idioma.t("Visibilidad", "Visibility"), Idioma.t("Lluvia", "Rain"), Idioma.t("Nubes", "Clouds")}[i]);
        medD[i].setText(hay ? d : Idioma.t("Sin datos para esta hora", "No data for this hour"));
        med[i].setVisibility(hay ? View.VISIBLE : View.INVISIBLE);
        if (hay) med[i].pon(f);
    }

    // ---------- Radar (Lluvia, Nieve, Hielo y Mixto) estilo Yahoo Weather en paleta Orilla ----------
    private LinearLayout creaLeyendaYahoo(ViewGroup padre) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(grupoLeyenda(Idioma.t("Lluvia", "Rain"), new int[]{0xFF4ADE80, 0xFFFACC15, 0xFFFB923C, 0xFFEF4444}));
        row.addView(grupoLeyenda(Idioma.t("Nieve", "Snow"), new int[]{0xFF7DD3FC, 0xFF38BDF8, 0xFF0EA5E9}));
        row.addView(grupoLeyenda(Idioma.t("Hielo", "Ice"), new int[]{0xFFF9A8D4, 0xFFC026D3}));
        row.addView(grupoLeyenda(Idioma.t("Mixto", "Mix"), new int[]{0xFFC4B5FD, 0xFF7C3AED}));
        if (padre != null) padre.addView(row, mide(8));
        return row;
    }

    private LinearLayout creaLeyendaProb(ViewGroup padre) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setVisibility(View.GONE);
        row.addView(grupoLeyenda("20%", new int[]{0xFF4ADE80}));
        row.addView(grupoLeyenda("50%", new int[]{0xFFFACC15}));
        row.addView(grupoLeyenda("75%", new int[]{0xFFFB923C}));
        row.addView(grupoLeyenda("90%+", new int[]{0xFFEF4444}));
        if (padre != null) padre.addView(row, mide(8));
        return row;
    }

    private LinearLayout grupoLeyenda(String etiq, int[] colores) {
        LinearLayout g = new LinearLayout(this);
        g.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = Pixel.texto(this, etiq + " ", 13, Pixel.SUAVE);
        t.setSingleLine(true);
        g.addView(t);
        int sz = dp(7);
        for (int i = 0; i < colores.length; i++) {
            View dot = new View(this);
            dot.setBackgroundColor(colores[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(sz, sz);
            if (i > 0) lp.leftMargin = dp(2);
            g.addView(dot, lp);
        }
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, -2, 1);
        glp.rightMargin = dp(4);
        g.setLayoutParams(glp);
        return g;
    }

    private byte tipoPrecipActual() {
        if (o == null) return Tiempo.TIPO_LLUVIA;
        long ahora = System.currentTimeMillis();
        int hoy = hoy();
        if (hoy < 0 || !o.vale(hoy)) return Tiempo.TIPO_LLUVIA;
        int idx = o.pos(hoy, o.hora(ahora));
        int wmo = (int) o.v("weather_code", idx);
        double tc = o.v("temperature_2m", idx);
        if (o.ya != null) {
            if (!Double.isNaN(o.ya.optDouble("temperature_2m"))) tc = o.ya.optDouble("temperature_2m");
            if (o.ya.has("weather_code")) wmo = o.ya.optInt("weather_code", wmo);
        }
        return Tiempo.tipoPrecipDe(wmo, tc);
    }

    private String nombreTipoPrecip(byte tipo) {
        if (tipo == Tiempo.TIPO_NIEVE) return Idioma.t("Nieve", "Snow");
        if (tipo == Tiempo.TIPO_HIELO) return Idioma.t("Hielo", "Ice");
        if (tipo == Tiempo.TIPO_MIXTO) return Idioma.t("Mixto", "Mix");
        return Idioma.t("Lluvia", "Rain");
    }

    private void toggleMapaPlay() {
        mapaJugando = !mapaJugando;
        if (mapaPlayDibu != null) mapaPlayDibu.invalidate();
        if (mapaDlgPlayDibu != null) mapaDlgPlayDibu.invalidate();
    }

    private void mueveMapaPaso(int delta) {
        mapaJugando = false;
        if (enModoRadar()) {
            int n = Tiempo.radarCuantos();
            if (n > 0) radarPaso = Math.floorMod(radarPaso + delta, n);
        } else {
            mapaHora = Math.floorMod(mapaHora + delta, Mapa.HORAS);
        }
        pintaMapa();
    }

    private void pideMetaRadarAsync(boolean forzar) {
        if (!Tiempo.usarRadarReal(this)) return;
        if (!forzar && radarMetaPedido && Tiempo.radarCuantos() > 0) return;
        radarMetaPedido = true;
        tileExec.execute(() -> {
            boolean ok = Tiempo.aseguraMetaRadar();
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                int n = Tiempo.radarCuantos();
                if (ok && n > 0) {
                    radarPaso = n - 1;
                    pintaMapa();
                } else {
                    radarMetaPedido = false;
                }
            });
        });
    }

    private void cargaMapa(boolean forzar) {
        if (mapaBajando == sitio || (!forzar && !Tiempo.mapaCaducado(this, sitio))) return;
        int mio = mapaBajando = sitio;
        double rad = mapaRadioKm;
        new Thread(() -> {
            boolean ok = Tiempo.bajaMapa(getApplicationContext(), mio, rad);
            Tiempo.MapaDatos md = ok ? Tiempo.mapa(getApplicationContext(), mio) : null;
            runOnUiThread(() -> {
                if (mapaBajando == mio) mapaBajando = -1;
                if (isDestroyed() || isFinishing()) return;
                if (sitio != mio) { pintaMapa(); return; }
                if (md != null) {
                    mapaDatos = md;
                    mapaHora = Math.max(0, md.horaActual(System.currentTimeMillis()));
                    pintaMapa();
                } else if (!enModoRadar()) {
                    mapaEstado.setText(Idioma.t("Sin conexión para previsión regional.", "Offline for regional forecast."));
                }
            });
        }).start();
    }

    private void pintaMapa() {
        if (mapaVista == null || o == null) return;
        long ahora = System.currentTimeMillis();
        boolean enRadar = enModoRadar();
        boolean enProb = mapaModoIdx == 2;
        int nRadar = Tiempo.radarCuantos();

        mapaLeyendaYahoo.setVisibility(!enProb ? View.VISIBLE : View.GONE);
        mapaLeyendaProb.setVisibility(enProb ? View.VISIBLE : View.GONE);

        int pIdx = ultimaPal >= 0 ? ultimaPal : 3;
        boolean noche = pIdx == 0 || pIdx == 6;
        byte tipoLocal = tipoPrecipActual();

        String tituloModal;
        String resumen;
        int maxBar, posBar;
        int[] capaLluviaPx = null;
        int[] fallbackPx = null;

        if (enRadar) {
            int f = nRadar > 0 ? Math.max(0, Math.min(nRadar - 1, radarPaso)) : 0;
            long tMs = nRadar > 0 ? Tiempo.radarHora(f) : 0;
            String clk = tMs > 0 ? Tiempo.reloj(tMs, o.zona) : Tiempo.reloj(ahora, o.zona);
            boolean ult = nRadar > 0 && f == nRadar - 1;
            tituloModal = ult ? Idioma.t("Radar ahora · ", "Radar now · ") + clk : Idioma.t("Radar · ", "Radar · ") + clk;
            String tipoTag = tipoLocal == Tiempo.TIPO_LLUVIA ? "" : " · " + nombreTipoPrecip(tipoLocal);
            resumen = nRadar > 0
                ? (clk + (ult ? Idioma.t(" · Radar en vivo", " · Live radar") : Idioma.t(" · Pasado (-2 h)", " · Past (-2 h)")) + tipoTag)
                : Idioma.t("Conectando radar RainViewer…", "Connecting RainViewer radar…");
            maxBar = Math.max(0, nRadar - 1);
            posBar = f;
            mapaEjeIzq.setText("-2 h"); mapaEjeMed.setText("-1 h"); mapaEjeDer.setText(Idioma.t("Ahora", "Now"));
            mapaCarga.setVisibility(View.GONE);
            mapaTimeline.setVisibility(nRadar > 1 ? View.VISIBLE : View.GONE);
            if (!Tiempo.usarRadarReal(this) || mapaDatos != null) {
                int h0 = mapaDatos != null ? Math.max(0, Math.min(Mapa.HORAS - 1, mapaHora)) : 0;
                fallbackPx = mapaDatos != null ? Mapa.pinta(MapaView.W, MapaView.H, mapaDatos.relieve, mapaDatos.mm[h0], mapaDatos.prob[h0], false,
                    Pixel.pal, Escena.rampas(pIdx), noche, mapaPaso, mapaDatos.vientoDir[h0], mapaDatos.vientoVel[h0], mapaDatos.radioKm, null, -1, -1) : null;
            }
        } else {
            boolean hayPrev = mapaDatos != null && !mapaDatos.caducado(ahora);
            mapaCarga.setVisibility(hayPrev ? View.GONE : View.VISIBLE);
            mapaTimeline.setVisibility(hayPrev ? View.VISIBLE : View.GONE);
            int h = Math.max(0, Math.min(Mapa.HORAS - 1, mapaHora));
            if (hayPrev) {
                capaLluviaPx = Mapa.pintaCapaLluvia(MapaView.W, MapaView.H, mapaDatos.mm[h], mapaDatos.prob[h],
                    mapaDatos.tipo[h], enProb, mapaPaso, true);
                fallbackPx = Mapa.pinta(MapaView.W, MapaView.H, mapaDatos.relieve, mapaDatos.mm[h], mapaDatos.prob[h], enProb,
                    Pixel.pal, Escena.rampas(pIdx), noche, mapaPaso,
                    mapaDatos.vientoDir[h], mapaDatos.vientoVel[h], mapaDatos.radioKm, null, -1, -1);
                long ms = mapaDatos.horas[h];
                String horaTx = ms > 0 ? Tiempo.reloj(ms, mapaDatos.zona) : "+" + h + " h";
                if (ms > 0 && ms - ahora > 12 * Tiempo.HORA) horaTx += " (" + Tiempo.fecha(ms, mapaDatos.zona, false) + ")";
                float mx = Mapa.max(enProb ? mapaDatos.prob[h] : mapaDatos.mm[h]);
                int centro = Mapa.PUNTOS / 2;
                float aqui = enProb ? mapaDatos.prob[h][centro] : mapaDatos.mm[h][centro];
                String aquiTx = Float.isNaN(aqui) ? "–" : enProb ? Math.round(aqui) + " %" : Tiempo.lluvia(aqui);
                String mxTx = Float.isNaN(mx) ? "–" : enProb ? Math.round(mx) + " %" : Tiempo.lluvia(mx);
                float vdC = mapaDatos.vientoDir[h][centro];
                String vTx = Float.isNaN(vdC) ? "" : " · " + Idioma.t("Viento ", "Wind ") + rumboCorto(vdC);
                byte tpC = mapaDatos.tipo[h][centro];
                boolean hayAqui = !Float.isNaN(aqui) && (enProb ? aqui >= 5f : aqui >= 0.05f);
                String etiqAqui = hayAqui ? nombreTipoPrecip(tpC) : Idioma.t("Aquí", "Here");
                tituloModal = Idioma.t("Previsión · ", "Forecast · ") + horaTx;
                resumen = horaTx + " · " + etiqAqui + " " + aquiTx + " · " + Idioma.t("Máx. ", "Max ") + mxTx + vTx;
            } else {
                tituloModal = Idioma.t("Previsión (+12 h)", "Forecast (+12 h)");
                resumen = mapaBajando == sitio ? Idioma.t("Bajando previsión regional…", "Downloading regional forecast…")
                    : Idioma.t("Toca para cargar la previsión regional (+12 h).", "Tap to load regional forecast (+12 h).");
            }
            maxBar = Mapa.HORAS - 1;
            posBar = h;
            mapaEjeIzq.setText(Idioma.t("Ahora", "Now")); mapaEjeMed.setText("+6 h"); mapaEjeDer.setText("+12 h");
        }

        mapaVista.actualizaEstado(o.lat, o.lon, enRadar, posBar, tipoLocal, pIdx, noche, capaLluviaPx, fallbackPx, mapaDatos, mapaHora);
        mapaEstado.setText(resumen);
        actualizandoBarra = true;
        mapaBarra.setMax(maxBar);
        mapaBarra.setProgress(posBar);
        actualizandoBarra = false;
        if (mapaPlayDibu != null) mapaPlayDibu.invalidate();

        String focoTxt = textoFocoGeo(enRadar);
        mapaFocoT.setVisibility(focoTxt == null ? View.GONE : View.VISIBLE);
        if (focoTxt != null) mapaFocoT.setText(focoTxt);

        if (mapaDlg != null && mapaDlg.isShowing() && mapaDlgVista != null) {
            mapaDlgVista.actualizaEstado(o.lat, o.lon, enRadar, posBar, tipoLocal, pIdx, noche, capaLluviaPx, fallbackPx, mapaDatos, mapaHora);
            mapaDlgTituloHora.setText(tituloModal);
            mapaDlgEstado.setText(resumen);
            actualizandoBarra = true;
            mapaDlgBarra.setMax(maxBar);
            mapaDlgBarra.setProgress(posBar);
            actualizandoBarra = false;
            if (mapaDlgPlayDibu != null) mapaDlgPlayDibu.invalidate();
            if (mapaDlgLeyendaYahoo != null) mapaDlgLeyendaYahoo.setVisibility(!enProb ? View.VISIBLE : View.GONE);
            if (mapaDlgLeyendaProb != null) mapaDlgLeyendaProb.setVisibility(enProb ? View.VISIBLE : View.GONE);
            mapaDlgFoco.setVisibility(focoTxt == null ? View.GONE : View.VISIBLE);
            if (focoTxt != null) mapaDlgFoco.setText(focoTxt);
        }
    }

    /** Describe el punto geográfico tocado en pantalla completa: distancia, dirección, tipo y lluvia. */
    private String textoFocoGeo(boolean enRadar) {
        if (o == null || Double.isNaN(mapaFocoLat) || Double.isNaN(mapaFocoLon)) return null;
        float[] res = new float[2];
        android.location.Location.distanceBetween(o.lat, o.lon, mapaFocoLat, mapaFocoLon, res);
        double km = res[0] / 1000.0;
        if (km < 2.0) return null;
        double ang = (res[1] + 360.0) % 360.0;
        String base = Idioma.t("A ", "") + Tiempo.distancia(km) + " " + rumboCorto(ang);
        if (!enRadar && mapaDatos != null) {
            double dLat = mapaDatos.radioKm / 111.2;
            double dLon = dLat / Math.max(.2, Math.cos(Math.toRadians(mapaDatos.latCentro)));
            float gx = (float) ((mapaFocoLon - (mapaDatos.lonCentro - dLon)) / (2.0 * dLon) * (Mapa.N - 1));
            float gy = (float) (((mapaDatos.latCentro + dLat) - mapaFocoLat) / (2.0 * dLat) * (Mapa.N - 1));
            if (gx >= 0 && gx <= Mapa.N - 1 && gy >= 0 && gy <= Mapa.N - 1) {
                int h = Math.max(0, Math.min(Mapa.HORAS - 1, mapaHora));
                float mm = Mapa.muestreaSuave(mapaDatos.mm[h], gx, gy);
                float pr = Mapa.muestreaSuave(mapaDatos.prob[h], gx, gy);
                int ix = Math.max(0, Math.min(Mapa.N - 1, Math.round(gx)));
                int iy = Math.max(0, Math.min(Mapa.N - 1, Math.round(gy)));
                byte tp = mapaDatos.tipo[h][iy * Mapa.N + ix];
                return base + " · " + nombreTipoPrecip(tp)
                    + (Float.isNaN(mm) ? "" : " " + Tiempo.lluvia(mm) + "/h")
                    + (Float.isNaN(pr) ? "" : " · " + Math.round(pr) + " %");
            }
        }
        return base + String.format(java.util.Locale.ROOT, " (%.2f°, %.2f°)", mapaFocoLat, mapaFocoLon);
    }

    /** Modal a pantalla completa estilo Yahoo Weather (mapa 100 % full-bleed + pan/pinch-zoom + barra flotante Orilla). */
    private void abreMapaGrande() {
        if (o == null || (mapaDlg != null && mapaDlg.isShowing())) return;
        mapaDlg = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Pixel.color(0));

        // 1. Mapa ocupando el 100 % de la pantalla (escala cómoda ~20-25 km + pan + pinch-to-zoom!)
        mapaDlgVista = new MapaView(this, true);
        mapaDlgVista.centraEnCiudad(o.lat, o.lon);
        root.addView(mapaDlgVista, new FrameLayout.LayoutParams(-1, -1));

        // 2. Barra superior flotante limpia: [X]   [Radar | mm/h | %]   [◎] (todos a 42 dp)
        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        TextView cerrar = miniBotonMapa("X", Idioma.t("Cerrar", "Close"), v -> mapaDlg.dismiss());
        topBar.addView(cerrar, new LinearLayout.LayoutParams(dp(42), dp(42)));

        mapaDlgTabs = new LinearLayout(this);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(42), 1);
        tlp.leftMargin = dp(8); tlp.rightMargin = dp(8);
        topBar.addView(mapaDlgTabs, tlp);
        montaMapaTabs(mapaDlgTabs);

        FrameLayout cenBtn = iconoBotonMapa(w -> Dibujo.chincheta(5), Idioma.t("Centrar en ciudad", "Center on city"), v -> {
            mapaFocoLat = mapaFocoLon = Double.NaN;
            mapaDlgVista.centraEnCiudad(o.lat, o.lon);
            pintaMapa();
        });
        topBar.addView(cenBtn, new LinearLayout.LayoutParams(dp(42), dp(42)));

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        topLp.setMargins(dp(12), techoPx + dp(10), dp(12), 0);
        root.addView(topBar, topLp);

        // 3. Panel flotante inferior estilo Yahoo Weather con marco pixel de Orilla
        LinearLayout botWrap = new LinearLayout(this);
        botWrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout botCard = tabla(LinearLayout.VERTICAL);
        mapaDlgTituloHora = Pixel.texto(this, Idioma.t("Radar ahora", "Radar now"), 20, Pixel.CLARO);
        mapaDlgTituloHora.setGravity(Gravity.CENTER);
        botCard.addView(mapaDlgTituloHora);

        mapaDlgFoco = Pixel.texto(this, "", 16, Pixel.CALIDO);
        mapaDlgFoco.setGravity(Gravity.CENTER);
        mapaDlgFoco.setVisibility(View.GONE);
        botCard.addView(mapaDlgFoco, mide(4));

        LinearLayout tl = new LinearLayout(this);
        tl.setGravity(Gravity.CENTER_VERTICAL);
        mapaDlgPlayDibu = new Pixel.Dibu(this, w -> mapaJugando ? Dibujo.pausa(5) : Dibujo.play(5));
        FrameLayout dlgPlayBtn = envuelveIconoBoton(mapaDlgPlayDibu, Idioma.t("Reproducir", "Play"), v -> toggleMapaPlay());
        tl.addView(dlgPlayBtn, new LinearLayout.LayoutParams(dp(44), dp(42)));
        TextView pB = miniBotonMapa("<", Idioma.t("Anterior", "Prev"), v -> mueveMapaPaso(-1));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(40), dp(42)); plp.leftMargin = dp(6);
        tl.addView(pB, plp);
        mapaDlgBarra = new SeekBar(this);
        mapaDlgBarra.setMax(Mapa.HORAS - 1);
        mapaDlgBarra.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean user) {
                if (!user || actualizandoBarra) return;
                mapaJugando = false;
                if (enModoRadar()) radarPaso = p; else mapaHora = p;
                pintaMapa();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { mapaJugando = false; }
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        tl.addView(mapaDlgBarra, new LinearLayout.LayoutParams(0, -2, 1));
        tl.addView(miniBotonMapa(">", Idioma.t("Siguiente", "Next"), v -> mueveMapaPaso(+1)), new LinearLayout.LayoutParams(dp(40), dp(42)));
        botCard.addView(tl, mide(8));

        mapaDlgEstado = Pixel.texto(this, "", 15, Pixel.SUAVE);
        mapaDlgEstado.setGravity(Gravity.CENTER);
        botCard.addView(mapaDlgEstado, mide(6));

        mapaDlgLeyendaYahoo = creaLeyendaYahoo(botCard);
        mapaDlgLeyendaProb = creaLeyendaProb(botCard);
        botWrap.addView(botCard);

        FrameLayout.LayoutParams botLp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        botLp.setMargins(dp(12), 0, dp(12), dp(18));
        root.addView(botWrap, botLp);

        mapaDlg.setContentView(root, new ViewGroup.LayoutParams(-1, -1));
        Window w = mapaDlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Pixel.color(0)));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setStatusBarColor(android.graphics.Color.TRANSPARENT);
            w.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        }
        mapaDlg.setOnDismissListener(d -> {
            if (mapaDlgVista != null) { mapaDlgVista.cierra(); mapaDlgVista = null; }
            mapaDlgTabs = null;
            mapaDlgLeyendaYahoo = null;
            mapaDlgLeyendaProb = null;
            mapaDlg = null;
        });
        mapaDlg.show();
        pintaMapa();
    }

    /**
     * Radar cartográfico 100 % pixel art en Web Mercator (EPSG:3857) con escala cómoda (~20-25 km):
     * - Capa 1 (terreno): Esri Dark Gray convertido a rejilla pixel art 64×64 teñida con la paleta viva de Orilla.
     * - Capa 2 (precipitación): RainViewer Doppler (-2 h) o Open-Meteo (+12 h) en 64×64 Bayer pixel art (Lluvia/Nieve/Hielo/Mixto).
     * - Capa 3 (etiquetas): nombres de ciudades y regiones en tinta crema/lavanda con sombra pixel dura, siempre legibles sobre la lluvia.
     * - Respaldo automático al mapa offline de relieve si el usuario desactiva el mapa real en Ajustes.
     */
    private final class MapaView extends View {
        static final int W = 64, H = 64;
        private final boolean grande;
        private final Bitmap capaBmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        private final Bitmap offBmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        private boolean hayCapa = false, hayOff = false;

        private double cLat = 40.42, cLon = -3.70, zoom = 8.6;
        private double cityLat = 40.42, cityLon = -3.70;
        private boolean enRadar = true, noche = true;
        private int radarIdx = 0, horaIdx = 0, palIdx = 3;
        private byte tipoLocal = Tiempo.TIPO_LLUVIA;
        private Tiempo.MapaDatos prevDatos;

        private final Paint pxP = new Paint();
        private final Paint vecP = new Paint();
        private final Paint txtP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF dstF = new RectF();
        private final RectF subF = new RectF();
        private final Rect dstR = new Rect();
        private final Rect srcR = new Rect();
        private final ScaleGestureDetector scaleDet;
        private float lastX, lastY, downX, downY;
        private boolean arrastrando = false, fuePinch = false;
        private volatile int visZ = -1, visX0, visX1, visY0, visY1;
        private volatile int visRZ = -1, visRX0, visRX1, visRY0, visRY1, visRIdx;

        MapaView(android.content.Context c, boolean grande) {
            super(c);
            this.grande = grande;
            pxP.setFilterBitmap(false);
            pxP.setAntiAlias(false);
            vecP.setAntiAlias(false);
            txtP.setTypeface(Pintor.letra(c));
            setContentDescription(Idioma.t("Radar meteorológico pixel art de lluvia, nieve, hielo y mixto.", "Pixel-art weather radar for rain, snow, ice and mixed precipitation."));
            scaleDet = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector d) {
                    float f = d.getScaleFactor();
                    if (f > 0.01f && getWidth() > 0 && getHeight() > 0) {
                        double wOld = worldPx();
                        double fxOff = d.getFocusX() - getWidth() * 0.5;
                        double fyOff = d.getFocusY() - getHeight() * 0.5;
                        double fLon = worldToLon(lonToWorld(cLon, wOld) + fxOff, wOld);
                        double fLat = worldToLat(latToWorld(cLat, wOld) + fyOff, wOld);
                        zoom = Math.max(3.0, Math.min(12.2, zoom + Math.log(f) / Math.log(2.0)));
                        double wNew = worldPx();
                        double newCx = lonToWorld(fLon, wNew) - fxOff;
                        double newCy = Math.max(0.0, Math.min(wNew, latToWorld(fLat, wNew) - fyOff));
                        double nl = (worldToLon(newCx, wNew) + 180.0) % 360.0;
                        if (nl < 0) nl += 360.0;
                        cLon = nl - 180.0;
                        cLat = Math.max(-78.0, Math.min(78.0, worldToLat(newCy, wNew)));
                        invalidate();
                    }
                    return true;
                }
            });
        }

        /** Zoom inicial compensado por latitud para abrir siempre a una escala cómoda (~20-25 km en barra). */
        private double zoomInicial(double lat) {
            double anchoPx = Math.max(720.0, getResources().getDisplayMetrics().widthPixels);
            double kmAncho = grande ? 105.0 : 135.0;
            double kmPorPx = kmAncho / anchoPx;
            double cosLat = Math.cos(Math.toRadians(Math.max(-75.0, Math.min(75.0, lat))));
            double wNec = (40075.016 * cosLat) / kmPorPx;
            double z = Math.log(wNec / tileBasePx()) / Math.log(2.0);
            return Math.max(7.2, Math.min(10.5, z));
        }

        void centraEnCiudad(double lat, double lon) {
            this.cLat = this.cityLat = lat;
            this.cLon = this.cityLon = lon;
            this.zoom = zoomInicial(lat);
            invalidate();
        }

        void actualizaEstado(double cLa, double cLo, boolean radar, int rIdx, byte tipo, int pIdx, boolean esNoche,
                             int[] capaPx, int[] fallbackPx, Tiempo.MapaDatos md, int hIdx) {
            boolean ciudadCambio = Math.abs(cityLat - cLa) > 0.02 || Math.abs(cityLon - cLo) > 0.02;
            this.cityLat = cLa; this.cityLon = cLo;
            if (!grande || ciudadCambio) {
                this.cLat = cLa; this.cLon = cLo;
                this.zoom = zoomInicial(cLa);
            }
            this.enRadar = radar;
            this.radarIdx = rIdx;
            this.tipoLocal = tipo;
            this.palIdx = pIdx;
            this.noche = esNoche;
            this.prevDatos = md;
            this.horaIdx = hIdx;
            if (capaPx != null && !capaBmp.isRecycled()) {
                capaBmp.setPixels(capaPx, 0, W, 0, 0, W, H);
                hayCapa = true;
            } else hayCapa = false;
            if (fallbackPx != null && !offBmp.isRecycled()) {
                offBmp.setPixels(fallbackPx, 0, W, 0, 0, W, H);
                hayOff = true;
            } else hayOff = false;
            invalidate();
        }

        void cierra() {
            if (!capaBmp.isRecycled()) capaBmp.recycle();
            if (!offBmp.isRecycled()) offBmp.recycle();
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int ancho = MeasureSpec.getSize(wSpec);
            int alto = MeasureSpec.getSize(hSpec);
            if (grande) {
                setMeasuredDimension(ancho, alto > 0 ? alto : ancho);
            } else {
                int h = Math.max(dp(190), Math.min(dp(250), Math.round(ancho * 0.72f)));
                setMeasuredDimension(ancho, h);
            }
        }

        /** Tamaño en píxeles de una tesela entera adaptado a la densidad (~64 celdas pixel art = ~8 px por celda). */
        private double tileBasePx() { return Math.max(256.0, Math.min(640.0, dp(200))); }
        private double worldPx() { return Math.pow(2.0, zoom) * tileBasePx(); }
        private double lonToWorld(double lon, double worldPx) { return (lon + 180.0) / 360.0 * worldPx; }
        private double latToWorld(double lat, double worldPx) {
            double r = Math.toRadians(Math.max(-85.0511, Math.min(85.0511, lat)));
            return (1.0 - Math.log(Math.tan(r) + 1.0 / Math.cos(r)) / Math.PI) * 0.5 * worldPx;
        }
        private double worldToLon(double x, double worldPx) { return x / worldPx * 360.0 - 180.0; }
        private double worldToLat(double y, double worldPx) {
            double n = Math.PI - 2.0 * Math.PI * y / worldPx;
            return Math.toDegrees(Math.atan(Math.sinh(n)));
        }

        /** Dibuja un recorte del tile pixel art ancestro (z-1..z-3) o hijos (z+1) mientras llega el nítido. */
        private boolean dibujaBaseAlternativa(Canvas cv, int z, int tx, int ty, int n, int[][] rampas) {
            int normTx = Math.floorMod(tx, n);
            for (int dz = 1; dz <= 3 && z - dz >= 2; dz++) {
                int step = 1 << dz;
                Tiempo.TileBase anc = Tiempo.tileMapaBaseCache(z - dz, normTx >> dz, ty >> dz);
                if (anc != null) {
                    Bitmap tb = anc.terreno(Pixel.pal, rampas, noche);
                    int subX = normTx & (step - 1), subY = ty & (step - 1);
                    int cw = tb.getWidth() / step, ch = tb.getHeight() / step;
                    srcR.set(subX * cw, subY * ch, (subX + 1) * cw, (subY + 1) * ch);
                    cv.drawBitmap(tb, srcR, dstF, pxP);
                    return true;
                }
            }
            if (z + 1 <= 11) {
                boolean pinto = false;
                float hw = dstF.width() * 0.5f, hh = dstF.height() * 0.5f;
                for (int dy = 0; dy < 2; dy++) for (int dx = 0; dx < 2; dx++) {
                    Tiempo.TileBase chT = Tiempo.tileMapaBaseCache(z + 1, normTx * 2 + dx, ty * 2 + dy);
                    if (chT != null) {
                        Bitmap chB = chT.terreno(Pixel.pal, rampas, noche);
                        subF.set(dstF.left + dx * hw, dstF.top + dy * hh, dstF.left + (dx + 1) * hw, dstF.top + (dy + 1) * hh);
                        cv.drawBitmap(chB, null, subF, pxP);
                        pinto = true;
                    }
                }
                if (pinto) return true;
            }
            return false;
        }

        private void dibujaRadarAlternativa(Canvas cv, int rZ, int rx, int ry, int rN, int safeIdx) {
            int normRx = Math.floorMod(rx, rN);
            for (int dz = 1; dz <= 2 && rZ - dz >= 2; dz++) {
                int step = 1 << dz;
                Bitmap anc = Tiempo.tileRadarCache(rZ - dz, normRx >> dz, ry >> dz, safeIdx, tipoLocal);
                if (anc != null && !anc.isRecycled()) {
                    int subX = normRx & (step - 1), subY = ry & (step - 1);
                    int cw = anc.getWidth() / step, ch = anc.getHeight() / step;
                    srcR.set(subX * cw, subY * ch, (subX + 1) * cw, (subY + 1) * ch);
                    cv.drawBitmap(anc, srcR, dstF, pxP);
                    return;
                }
            }
        }

        /** Caja pixel art con esquinas escalonadas (como Pixel.Marco) para insignias dentro del mapa. */
        private void cajaPixel(Canvas cv, float l, float t, float r, float b, int col) {
            int e = Math.max(2, Pixel.s / 2);
            vecP.setStyle(Paint.Style.FILL);
            vecP.setColor(col);
            cv.drawRect(l + e, t, r - e, b, vecP);
            cv.drawRect(l, t + e, r, b - e, vecP);
        }

        @Override protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;

            cv.save();
            cv.clipRect(0, 0, w, h);
            cv.drawColor(Pixel.color(0));

            boolean usarReal = Tiempo.usarRadarReal(getContext());
            if (!usarReal) {
                if (hayOff && !offBmp.isRecycled()) {
                    if (grande) {
                        int lado = Math.min(w, Math.max(dp(200), h - techoPx - dp(250)));
                        int ox = (w - lado) / 2;
                        int oy = techoPx + dp(62) + Math.max(0, (h - techoPx - dp(250) - lado) / 2);
                        dstR.set(ox, oy, ox + lado, oy + lado);
                    } else {
                        int lado = Math.min(w, h);
                        dstR.set((w - lado) / 2, (h - lado) / 2, (w + lado) / 2, (h + lado) / 2);
                    }
                    cv.drawBitmap(offBmp, null, dstR, pxP);
                }
                cv.restore();
                return;
            }

            int[][] rampas = Escena.rampas(palIdx);
            int zInt = Math.max(2, Math.min(11, (int) Math.floor(zoom)));
            int n = 1 << zInt;
            double worldPx = worldPx();
            double tilePx = worldPx / n;
            double cxW = lonToWorld(cLon, worldPx);
            double cyW = latToWorld(cLat, worldPx);
            double leftW = cxW - w * 0.5;
            double topW = cyW - h * 0.5;

            int x0 = (int) Math.floor(leftW / tilePx);
            int x1 = (int) Math.floor((leftW + w) / tilePx);
            int y0 = Math.max(0, (int) Math.floor(topW / tilePx));
            int y1 = Math.min(n - 1, (int) Math.floor((topW + h) / tilePx));
            visZ = zInt; visX0 = x0; visX1 = x1; visY0 = y0; visY1 = y1;

            // 1. Capa de terreno pixel art 64×64 (teñida a la paleta viva de Orilla + fallback de ancestros)
            boolean hayBase = false;
            for (int ty = y0; ty <= y1; ty++) {
                for (int tx = x0; tx <= x1; tx++) {
                    float sx = (float) (tx * tilePx - leftW);
                    float sy = (float) (ty * tilePx - topW);
                    dstF.set(sx, sy, sx + (float) tilePx + 0.8f, sy + (float) tilePx + 0.8f);
                    Tiempo.TileBase tb = Tiempo.tileMapaBaseCache(zInt, tx, ty);
                    if (tb != null) {
                        cv.drawBitmap(tb.terreno(Pixel.pal, rampas, noche), null, dstF, pxP);
                        hayBase = true;
                    } else {
                        if (dibujaBaseAlternativa(cv, zInt, tx, ty, n, rampas)) hayBase = true;
                        pideTileBaseAsync(zInt, tx, ty);
                    }
                }
            }

            // Rejilla pixelada discreta solo mientras llegan los primeros tiles del mapa base
            if (!hayBase) {
                vecP.setStyle(Paint.Style.STROKE);
                vecP.setStrokeWidth(Math.max(1f, dpf(1f)));
                vecP.setColor(0x28FFFFFF);
                int gStep = dp(40);
                for (int gx = gStep; gx < w; gx += gStep) cv.drawLine(gx, 0, gx, h, vecP);
                for (int gy = gStep; gy < h; gy += gStep) cv.drawLine(0, gy, w, gy, vecP);
            }

            // 2. Capa de precipitación pixel art 64×64 (RainViewer -2 h o Previsión 4-tipos +12 h)
            if (enRadar) {
                int rCount = Tiempo.radarCuantos();
                if (rCount > 0) {
                    int rZ = Math.max(2, Math.min(zInt, 6));
                    int rN = 1 << rZ;
                    double rTilePx = worldPx / rN;
                    int rx0 = (int) Math.floor(leftW / rTilePx);
                    int rx1 = (int) Math.floor((leftW + w) / rTilePx);
                    int ry0 = Math.max(0, (int) Math.floor(topW / rTilePx));
                    int ry1 = Math.min(rN - 1, (int) Math.floor((topW + h) / rTilePx));
                    int safeIdx = Math.max(0, Math.min(rCount - 1, radarIdx));
                    visRZ = rZ; visRX0 = rx0; visRX1 = rx1; visRY0 = ry0; visRY1 = ry1; visRIdx = safeIdx;
                    for (int ry = ry0; ry <= ry1; ry++) {
                        for (int rx = rx0; rx <= rx1; rx++) {
                            float sx = (float) (rx * rTilePx - leftW);
                            float sy = (float) (ry * rTilePx - topW);
                            dstF.set(sx, sy, sx + (float) rTilePx + 0.8f, sy + (float) rTilePx + 0.8f);
                            Bitmap rbm = Tiempo.tileRadarCache(rZ, rx, ry, safeIdx, tipoLocal);
                            if (rbm != null && !rbm.isRecycled()) {
                                cv.drawBitmap(rbm, null, dstF, pxP);
                            } else {
                                dibujaRadarAlternativa(cv, rZ, rx, ry, rN, safeIdx);
                                pideTileRadarAsync(rZ, rx, ry, safeIdx, tipoLocal);
                            }
                        }
                    }
                }
            } else if (hayCapa && prevDatos != null && !capaBmp.isRecycled()) {
                double dLat = prevDatos.radioKm / 111.2;
                double dLon = dLat / Math.max(.2, Math.cos(Math.toRadians(prevDatos.latCentro)));
                float xL = (float) (lonToWorld(prevDatos.lonCentro - dLon, worldPx) - leftW);
                float xR = (float) (lonToWorld(prevDatos.lonCentro + dLon, worldPx) - leftW);
                float yT = (float) (latToWorld(prevDatos.latCentro + dLat, worldPx) - topW);
                float yB = (float) (latToWorld(prevDatos.latCentro - dLat, worldPx) - topW);
                dstF.set(xL, yT, xR, yB);
                cv.drawBitmap(capaBmp, null, dstF, pxP);
            }

            // 3. Capa superior de etiquetas pixel-estilizadas (ciudades/regiones siempre legibles sobre la lluvia!)
            for (int ty = y0; ty <= y1; ty++) {
                for (int tx = x0; tx <= x1; tx++) {
                    Tiempo.TileBase tb = Tiempo.tileMapaBaseCache(zInt, tx, ty);
                    if (tb != null && tb.etiquetas != null && !tb.etiquetas.isRecycled()) {
                        float sx = (float) (tx * tilePx - leftW);
                        float sy = (float) (ty * tilePx - topW);
                        dstF.set(sx, sy, sx + (float) tilePx + 0.8f, sy + (float) tilePx + 0.8f);
                        cv.drawBitmap(tb.etiquetas, null, dstF, pxP);
                    }
                }
            }

            // 4. Flechas pixeladas de viento sobre el mapa (en previsión +12 h)
            if (!enRadar && prevDatos != null && hayBase) {
                int hh = Math.max(0, Math.min(Mapa.HORAS - 1, horaIdx));
                double dLat = prevDatos.radioKm / 111.2;
                double dLon = dLat / Math.max(.2, Math.cos(Math.toRadians(prevDatos.latCentro)));
                vecP.setStyle(Paint.Style.STROKE);
                vecP.setStrokeCap(Paint.Cap.SQUARE);
                vecP.setStrokeWidth(dpf(2f));
                for (int gy = 1; gy < Mapa.N - 1; gy += 2) for (int gx = 1; gx < Mapa.N - 1; gx += 2) {
                    if (gx == 3 && gy == 3) continue;
                    int idx = gy * Mapa.N + gx;
                    float vel = prevDatos.vientoVel[hh][idx];
                    float dir = prevDatos.vientoDir[hh][idx];
                    if (Float.isNaN(vel) || Float.isNaN(dir) || vel < 6f) continue;
                    double pLat = prevDatos.latCentro + dLat * (1.0 - 2.0 * gy / (Mapa.N - 1));
                    double pLon = prevDatos.lonCentro + dLon * (2.0 * gx / (Mapa.N - 1) - 1.0);
                    float ax = (float) (lonToWorld(pLon, worldPx) - leftW);
                    float ay = (float) (latToWorld(pLat, worldPx) - topW);
                    if (ax < 12 || ax > w - 12 || ay < 12 || ay > h - 12) continue;
                    double rad = Math.toRadians(dir + 180.0);
                    float dx = (float) Math.sin(rad), dy = -(float) Math.cos(rad);
                    float len = dp(7), ala = dpf(3.5f);
                    vecP.setColor(0xAA070B1C);
                    cv.drawLine(ax - dx * len, ay - dy * len + dp(1), ax + dx * len, ay + dy * len + dp(1), vecP);
                    vecP.setColor(0xCCFFF4D6);
                    cv.drawLine(ax - dx * len, ay - dy * len, ax + dx * len, ay + dy * len, vecP);
                    cv.drawLine(ax + dx * len, ay + dy * len, ax + dx * (len * 0.35f) - dy * ala, ay + dy * (len * 0.35f) + dx * ala, vecP);
                    cv.drawLine(ax + dx * len, ay + dy * len, ax + dx * (len * 0.35f) + dy * ala, ay + dy * (len * 0.35f) - dx * ala, vecP);
                }
            }

            // 5. Chincheta pixel art de Orilla con punta exacta sobre la ciudad
            float pxCity = (float) (lonToWorld(cityLon, worldPx) - leftW);
            float pyCity = (float) (latToWorld(cityLat, worldPx) - topW);
            if (pxCity >= -20 && pxCity <= w + 20 && pyCity >= -20 && pyCity <= h + 20) {
                int ps = Math.max(2, Math.round(Pixel.s * 0.65f));
                vecP.setStyle(Paint.Style.FILL);
                vecP.setColor(0xAA070B1C);
                cv.drawRect(pxCity - ps, pyCity - ps / 2f, pxCity + ps, pyCity + ps, vecP);
                vecP.setColor(0xFF000000 | Pixel.pal[5]);
                cv.drawRect(pxCity - ps / 2f, pyCity - ps / 2f, pxCity + ps / 2f, pyCity + ps / 2f, vecP);
                Cuadro pinS = Dibujo.chincheta(0);
                Cuadro pin = Dibujo.chincheta(5);
                cv.save();
                cv.translate(Math.round(pxCity - pin.w * ps * 0.5f), Math.round(pyCity - pin.h * ps - ps));
                Pintor.pega(cv, pinS, Pixel.pal, 0, 1, ps);
                Pintor.pega(cv, pin, Pixel.pal, 0, 0, ps);
                cv.restore();
            }

            // 6. Mira pixel art del punto inspeccionado (en pantalla completa)
            if (!Double.isNaN(mapaFocoLat) && !Double.isNaN(mapaFocoLon)) {
                float fx = Math.round(lonToWorld(mapaFocoLon, worldPx) - leftW);
                float fy = Math.round(latToWorld(mapaFocoLat, worldPx) - topW);
                int g = Math.max(2, dp(2)), r = dp(8);
                vecP.setStyle(Paint.Style.FILL);
                vecP.setColor(0xCC070B1C);
                cv.drawRect(fx - r, fy - g / 2f + g, fx + r, fy + g / 2f + g, vecP);
                cv.drawRect(fx - g / 2f + g, fy - r, fx + g / 2f + g, fy + r, vecP);
                vecP.setColor(0xFF000000 | Pixel.pal[Escena.SOL]);
                cv.drawRect(fx - r, fy - g / 2f, fx - dp(2), fy + g / 2f, vecP);
                cv.drawRect(fx + dp(2), fy - g / 2f, fx + r, fy + g / 2f, vecP);
                cv.drawRect(fx - g / 2f, fy - r, fx + g / 2f, fy - dp(2), vecP);
                cv.drawRect(fx - g / 2f, fy + dp(2), fx + g / 2f, fy + r, vecP);
                vecP.setColor(0xFF000000 | Pixel.pal[5]);
                cv.drawRect(fx - g / 2f, fy - g / 2f, fx + g / 2f, fy + g / 2f, vecP);
            }

            // 7. Barra de escala dinámica pixel art (2..250 km o mi, con caja escalonada Orilla)
            boolean mi = Tiempo.enMillas(getContext());
            double kmPorPx = (40075.016 * Math.cos(Math.toRadians(cLat))) / worldPx;
            double unPorPx = mi ? kmPorPx / 1.609344 : kmPorPx;
            double meta = unPorPx * dp(64);
            int[] pasos = {2, 5, 10, 20, 25, 50, 100, 250};
            int escVal = pasos[pasos.length - 1];
            for (int p : pasos) { if (meta <= p * 1.28) { escVal = p; break; } }
            float escPx = Math.max(dp(34), Math.min(dp(104), (float) (escVal / Math.max(0.0001, unPorPx))));
            float ex = dp(12), ey = grande ? (techoPx + dp(76)) : (h - dp(12));
            if (ey > dp(24) && ey < h - dp(4)) {
                txtP.setTextSize(dp(11));
                String escTxt = escVal + (mi ? " mi" : " km");
                float pillW = Math.max(escPx, txtP.measureText(escTxt)) + dp(12);
                cajaPixel(cv, ex - dp(6), ey - dp(18), ex - dp(6) + pillW, ey + dp(5), 0xCC000000 | Pixel.pal[0]);
                vecP.setStyle(Paint.Style.FILL);
                int g = Math.max(2, dp(2));
                vecP.setColor(0xFF000000 | Pixel.pal[5]);
                cv.drawRect(ex, ey - g, ex + escPx, ey, vecP);
                cv.drawRect(ex, ey - dp(5), ex + g, ey, vecP);
                cv.drawRect(ex + escPx - g, ey - dp(5), ex + escPx, ey, vecP);
                txtP.setColor(0xFF000000 | Pixel.pal[5]);
                txtP.clearShadowLayer();
                cv.drawText(escTxt, ex, ey - dp(5), txtP);
            }

            // 8. Marco pixel fino en tarjeta
            if (!grande) {
                vecP.setStyle(Paint.Style.STROKE);
                vecP.setStrokeWidth(Math.max(2f, dpf(1.5f)));
                vecP.setColor(0x44000000 | Pixel.pal[4]);
                cv.drawRect(1f, 1f, w - 1f, h - 1f, vecP);
            }

            cv.restore();
        }

        private void pideTileBaseAsync(int z, int x, int y) {
            int n = 1 << z;
            int tx = Math.floorMod(x, n);
            String key = "E_" + z + "/" + tx + "/" + y;
            long ahora = System.currentTimeMillis();
            synchronized (tilesEnCurso) {
                Long fail = tilesFallidos.get(key);
                if (fail != null && ahora - fail < 8_000L) return;
                if (!tilesEnCurso.add(key)) return;
            }
            if (tileExec.isShutdown()) { synchronized (tilesEnCurso) { tilesEnCurso.remove(key); } return; }
            tileExec.execute(() -> {
                try {
                    if (z != visZ || x < visX0 - 1 || x > visX1 + 1 || y < visY0 - 1 || y > visY1 + 1) return;
                    Tiempo.TileBase tb = Tiempo.bajaTileMapaBase(z, tx, y);
                    if (tb != null) {
                        synchronized (tilesEnCurso) { tilesFallidos.remove(key); }
                        postInvalidate();
                    } else {
                        synchronized (tilesEnCurso) { tilesFallidos.put(key, System.currentTimeMillis()); }
                    }
                } finally {
                    synchronized (tilesEnCurso) { tilesEnCurso.remove(key); }
                }
            });
        }

        private void pideTileRadarAsync(int z, int x, int y, int fIdx, byte tp) {
            int n = 1 << z;
            int tx = Math.floorMod(x, n);
            String key = "R_" + tp + "_" + fIdx + "_" + z + "/" + tx + "/" + y;
            long ahora = System.currentTimeMillis();
            synchronized (tilesEnCurso) {
                Long fail = tilesFallidos.get(key);
                if (fail != null && ahora - fail < 8_000L) return;
                if (!tilesEnCurso.add(key)) return;
            }
            if (tileExec.isShutdown()) { synchronized (tilesEnCurso) { tilesEnCurso.remove(key); } return; }
            tileExec.execute(() -> {
                try {
                    if (z != visRZ || fIdx != visRIdx || x < visRX0 - 1 || x > visRX1 + 1 || y < visRY0 - 1 || y > visRY1 + 1) return;
                    Bitmap bm = Tiempo.bajaTileRadarYahoo(z, tx, y, fIdx, tp);
                    if (bm != null) {
                        synchronized (tilesEnCurso) { tilesFallidos.remove(key); }
                        postInvalidate();
                    } else {
                        synchronized (tilesEnCurso) { tilesFallidos.put(key, System.currentTimeMillis()); }
                    }
                } finally {
                    synchronized (tilesEnCurso) { tilesEnCurso.remove(key); }
                }
            });
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!grande) {
                // En la tarjeta principal: un toque abre el radar a pantalla completa sin pelear con el scroll!
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
                if (e.getActionMasked() == MotionEvent.ACTION_UP) { abreMapaGrande(); performClick(); return true; }
                return super.onTouchEvent(e);
            }
            if (!Tiempo.usarRadarReal(getContext())) {
                // Modo relieve offline: toque inspecciona punto dentro del cuadro cuadrado
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) return true;
                if (e.getActionMasked() == MotionEvent.ACTION_UP && prevDatos != null && dstR.width() > 0 && dstR.contains((int) e.getX(), (int) e.getY())) {
                    float fx = (e.getX() - dstR.left) / (float) dstR.width();
                    float fy = (e.getY() - dstR.top) / (float) dstR.height();
                    double dLat = prevDatos.radioKm / 111.2;
                    double dLon = dLat / Math.max(.2, Math.cos(Math.toRadians(prevDatos.latCentro)));
                    mapaFocoLat = prevDatos.latCentro + dLat * (1.0 - 2.0 * fy);
                    mapaFocoLon = prevDatos.lonCentro + dLon * (2.0 * fx - 1.0);
                    pintaMapa();
                    performClick();
                }
                return true;
            }
            scaleDet.onTouchEvent(e);
            if (scaleDet.isInProgress()) fuePinch = true;
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                lastX = downX = e.getX();
                lastY = downY = e.getY();
                arrastrando = false;
                fuePinch = false;
                return true;
            } else if (act == MotionEvent.ACTION_POINTER_DOWN) {
                fuePinch = true;
                return true;
            } else if (act == MotionEvent.ACTION_POINTER_UP) {
                int queda = e.getActionIndex() == 0 && e.getPointerCount() > 1 ? 1 : 0;
                lastX = e.getX(queda);
                lastY = e.getY(queda);
                return true;
            } else if (act == MotionEvent.ACTION_MOVE && !scaleDet.isInProgress() && e.getPointerCount() == 1) {
                float dx = e.getX() - lastX, dy = e.getY() - lastY;
                if (Math.hypot(e.getX() - downX, e.getY() - downY) > dp(8)) arrastrando = true;
                if (arrastrando && getWidth() > 0) {
                    double wPx = worldPx();
                    double cx = lonToWorld(cLon, wPx) - dx;
                    double cy = Math.max(0.0, Math.min(wPx, latToWorld(cLat, wPx) - dy));
                    double nl = (worldToLon(cx, wPx) + 180.0) % 360.0;
                    if (nl < 0) nl += 360.0;
                    cLon = nl - 180.0;
                    cLat = Math.max(-78.0, Math.min(78.0, worldToLat(cy, wPx)));
                    invalidate();
                }
                lastX = e.getX(); lastY = e.getY();
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                getParent().requestDisallowInterceptTouchEvent(false);
                if (act == MotionEvent.ACTION_UP && !arrastrando && !fuePinch && getWidth() > 0 && getHeight() > 0) {
                    double wPx = worldPx();
                    double px = lonToWorld(cLon, wPx) + (e.getX() - getWidth() * 0.5);
                    double py = latToWorld(cLat, wPx) + (e.getY() - getHeight() * 0.5);
                    mapaFocoLat = worldToLat(py, wPx);
                    mapaFocoLon = worldToLon(px, wPx);
                    pintaMapa();
                    performClick();
                }
                fuePinch = false;
                return true;
            }
            return true;
        }
        @Override public boolean performClick() { return super.performClick(); }
    }

    // ---------- textos ----------
    private static String grados(double g) { return Double.isNaN(g) ? "–" : Tiempo.grados(g) + "°"; }
    private static String linea(String s) { return s.isEmpty() ? "" : "\n" + s; }
    private String redondo(long ms) { return Tiempo.reloj((ms + 150_000) / 300_000 * 300_000, o.zona); }
    private static String rumbo(double g) {
        return new String[]{Idioma.t("Del norte", "From the north"), Idioma.t("Del nordeste", "From the northeast"), Idioma.t("Del este", "From the east"), Idioma.t("Del sureste", "From the southeast"), Idioma.t("Del sur", "From the south"), Idioma.t("Del suroeste", "From the southwest"), Idioma.t("Del oeste", "From the west"), Idioma.t("Del noroeste", "From the northwest")}[(int) Math.floorMod(Math.round(g / 45), 8L)];
    }
    private static String rumboCorto(double g) {
        return new String[]{"N", "NE", "E", "SE", "S", Idioma.t("SO", "SW"), Idioma.t("O", "W"), Idioma.t("NO", "NW")}[(int) Math.floorMod(Math.round(g / 45), 8L)];
    }
    private String nombreDia(int d, int hoy, boolean largo) {
        String s = d == hoy ? Idioma.t("Hoy", "Today") : d == hoy - 1 ? Idioma.t("Ayer", "Yesterday") : d == hoy + 1 ? Idioma.t("Mañana", "Tomorrow") : null;
        if (s != null && !largo) return s;
        String f = Tiempo.fecha(o.inicio(d) + 6 * Tiempo.HORA, o.zona, largo);
        return s != null ? s + ", " + f : f.substring(0, 1).toUpperCase() + f.substring(1);
    }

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
    private float dpf(float v) { return v * getResources().getDisplayMetrics().density; }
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
