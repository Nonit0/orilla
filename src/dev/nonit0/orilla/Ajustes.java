package dev.nonit0.orilla;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/** Sitios, widget y versión. También es la pantalla de configuración del widget. */
public class Ajustes extends Activity {
    private EditText busca;
    private LinearLayout lista, cuadros, paisajes, botones, unidades, distancias, reloj, fuentes;
    /** Tamaño elegido para el widget nuevo: posición en Widget.TAMANOS. */
    private int tamano = 2;
    private TextView titulo, otro, paisajeT, paisajeD, widgetT, fuenteD, radarB, radarD, marB, marD;
    /** Lo que se ve en cada sitio de la lista, con sus fotogramas. */
    private final Map<ImageView, Bitmap[]> vistas = new LinkedHashMap<>();
    private final ExecutorService taller = Executors.newSingleThreadExecutor();
    private View[] paraBuscar;
    private ScrollView fondo;
    private TextView aviso, versionT, buscaAutoB, solaB, miraB;
    private int widgetId;
    private final Handler hilo = new Handler(Looper.getMainLooper());
    private int paso = 0;
    private final Runnable anima = new Runnable() {
        @Override public void run() {
            paso++;
            for (Map.Entry<ImageView, Bitmap[]> v : vistas.entrySet()) if (v.getValue() != null) v.getKey().setImageBitmap(v.getValue()[paso % v.getValue().length]);
            hilo.postDelayed(this, 420);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        // Cualquiera puede abrir esta pantalla: solo vale el número de un widget de Orilla que exista
        if (widgetId != 0 && !Widget.existe(this, widgetId)) widgetId = 0;
        if (widgetId != 0) setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));

        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        int an = Math.min(getResources().getDisplayMetrics().widthPixels, dp(480));
        Pixel.s = Math.max(1, Math.round(an / 195f));
        Pixel.pal = Escena.pal(Tiempo.foto(this, Sitio.visto(this), System.currentTimeMillis()).estado);
        ScrollView sc = fondo = new ScrollView(this);
        sc.setFillViewport(true);
        sc.setBackgroundColor(Pixel.color(0));
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(16), dp(16), dp(24));
        sc.addView(l);
        sc.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(0, in.getSystemWindowInsetTop(), 0, in.getSystemWindowInsetBottom());
            return in;
        });

        titulo = Pixel.texto(this, widgetId == 0 ? Idioma.t("Tus sitios", "Your places") : Idioma.t("¿Qué sitio pongo en este widget?", "Which place goes in this widget?"), 28, Pixel.CLARO);
        l.addView(titulo, medida(8));
        cuadros = new LinearLayout(this);
        cuadros.setOrientation(LinearLayout.VERTICAL);
        l.addView(cuadros, medida(4));
        otro = Pixel.texto(this, "", 24, Pixel.CLARO);
        l.addView(otro, medida(28));
        busca = campo();
        busca.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        busca.setHint(Idioma.t("Busca una ciudad o un pueblo", "Search for a city or town"));
        busca.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        busca.setOnEditorActionListener((v, a, e) -> { buscar(); return true; });
        l.addView(busca, medida(10));
        LinearLayout fila = new LinearLayout(this);
        fila.addView(Pixel.boton(this, Idioma.t("Buscar", "Search"), true, v -> buscar()), new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, -2, 1);
        q.leftMargin = dp(8);
        fila.addView(Pixel.boton(this, Idioma.t("Usar mi ubicación", "Use my location"), false, v -> ubicar()), q);
        l.addView(fila, medida(8));
        aviso = Pixel.texto(this, "", 18, Pixel.SUAVE);
        aviso.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(aviso, medida(14));
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        l.addView(lista, medida(0));

        paraBuscar = new View[]{busca, fila};

        if (widgetId == 0) {
            paisajeT = Pixel.texto(this, "", 24, Pixel.CLARO);
            l.addView(paisajeT, medida(32));
            paisajeD = Pixel.texto(this, "", 18, Pixel.SUAVE);
            l.addView(paisajeD, medida(10));
            paisajes = new LinearLayout(this);
            paisajes.setOrientation(LinearLayout.VERTICAL);
            l.addView(paisajes, medida(6));

            l.addView(Pixel.texto(this, Idioma.t("El widget", "The widget"), 24, Pixel.CLARO), medida(32));
            widgetT = Pixel.texto(this, "", 18, Pixel.SUAVE);
            l.addView(widgetT, medida(10));
            botones = new LinearLayout(this);
            botones.setOrientation(LinearLayout.VERTICAL);
            l.addView(botones, medida(6));

            l.addView(Pixel.texto(this, Idioma.t("Unidades", "Units"), 24, Pixel.CLARO), medida(32));
            unidades = new LinearLayout(this);
            l.addView(unidades, medida(10));
            distancias = new LinearLayout(this);
            l.addView(distancias, medida(8));
            reloj = new LinearLayout(this);
            l.addView(reloj, medida(8));
            montaUnidades();

            // Selector de APIs con explicación súper breve y clara (nunca duplica consumo en segundo plano!)
            l.addView(Pixel.texto(this, Idioma.t("Fuentes de datos", "Data sources"), 24, Pixel.CLARO), medida(32));
            l.addView(Pixel.texto(this, Idioma.t("Elige un proveedor principal (nunca se llaman dos a la vez) y extras que solo cargan cuando los miras.", "Pick one main provider (never called at the same time) and on-demand extras that use zero background battery."), 17, Pixel.SUAVE), medida(8));
            fuentes = new LinearLayout(this);
            l.addView(fuentes, medida(10));
            fuenteD = Pixel.texto(this, "", 17, Pixel.SUAVE);
            l.addView(fuenteD, medida(8));

            radarB = Pixel.boton(this, "", false, v -> { Tiempo.ponUsarRadarReal(this, !Tiempo.usarRadarReal(this)); montaFuentes(); });
            l.addView(radarB, medida(14));
            radarD = Pixel.texto(this, Idioma.t("Mapa cartográfico pixel art (Esri) + radar Doppler (-2 h, RainViewer) con lluvia, nieve, hielo y mixto. Solo baja datos al mirar el radar; apágalo para usar el relieve offline.", "Pixel-art map (Esri) + Doppler radar (-2 h, RainViewer) for rain, snow, ice and mix. Only loads when viewing radar; turn off for offline relief map."), 16, Pixel.SUAVE);
            l.addView(radarD, medida(6));

            marB = Pixel.boton(this, "", false, v -> { Tiempo.ponUsarMar(this, !Tiempo.usarMar(this)); montaFuentes(); });
            l.addView(marB, medida(12));
            marD = Pixel.texto(this, Idioma.t("Open-Meteo Marine: altura de olas y temperatura del agua. Solo en sitios de costa (caché 3 h).", "Open-Meteo Marine: wave height and sea temperature. Only for coastal places (3 h cache)."), 16, Pixel.SUAVE);
            l.addView(marD, medida(6));
            montaFuentes();
        }

        l.addView(Pixel.texto(this, Idioma.t("Versiones nuevas", "New versions"), 24, Pixel.CLARO), medida(32));
        versionT = Pixel.texto(this, "", 18, Pixel.SUAVE);
        versionT.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(versionT, medida(10));
        buscaAutoB = Pixel.boton(this, "", false, v -> cambiaBuscaAuto());
        l.addView(buscaAutoB, medida(14));
        solaB = Pixel.boton(this, "", false, v -> cambiaSola());
        if (Version.puedeSola()) l.addView(solaB, medida(8));
        miraB = Pixel.boton(this, "", false, v -> version());
        l.addView(miraB, medida(8));
        if (getIntent().getBooleanExtra("buscar", false)) {
            // Se viene del «+»: solo el buscador, con el teclado listo
            titulo.setText(Idioma.t("Añadir un sitio", "Add a place"));
            for (int i = 0; i < l.getChildCount(); i++) {
                View v = l.getChildAt(i);
                if (v != titulo && v != busca && v != fila && v != aviso && v != lista) v.setVisibility(View.GONE);
            }
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            busca.requestFocus();
        }
        setContentView(sc);
        monta();
        refresca(10 * Tiempo.MINUTO);
    }

    @Override protected void onStart() { super.onStart(); Version.delante++; }
    @Override protected void onStop() { super.onStop(); Version.delante--; if (oye != null) { paraUbicacion(); aviso.setText(""); } }
    @Override protected void onResume() {
        super.onResume();
        hilo.post(anima);
        if (unidades != null) montaUnidades();
        if (fuentes != null) montaFuentes();
        Version.oyente = () -> runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) pintaVersion(""); });
        Tarea.programaVersion(this);
        pintaVersion("");
    }
    @Override protected void onPause() { super.onPause(); if (oye != null) { paraUbicacion(); aviso.setText(""); } hilo.removeCallbacks(anima); Version.oyente = null; }
    @Override protected void onDestroy() { super.onDestroy(); paraUbicacion(); taller.shutdownNow(); }

    // ---------- versiones ----------
    private void pintaVersion(String nota) {
        boolean auto = Version.buscaAuto(this);
        String v = Version.nueva(this), t = Idioma.t("Tienes la ", "You have ") + Version.mia(this) + (v == null ? "." : Idioma.t(" y ya está la ", " and there is a new one, ") + v + ".");
        boolean quiere = Version.quiereSola(this), sola = Version.sola(this);
        if (!auto) t += Idioma.t(" La búsqueda automática está apagada.", " Automatic update checks are off.");
        else if (sola) t += Idioma.t(" Orilla mira una vez al día si hay otra y la instala sola cuando no la estás usando.", " Orilla checks once a day and installs new ones by itself while you are not using it.");
        else if (quiere) t += Idioma.t(" Para que se instale sola, falta que dejes a Orilla instalar apps.", " To install them by itself, Orilla still needs permission to install apps.");
        else if (Version.puedeSola()) t += Idioma.t(" Orilla puede instalar las nuevas sola. Android te pedirá una vez que la dejes instalar apps.", " Orilla can install new ones by itself. Android will ask you once to let it install apps.");
        if (!Version.error.isEmpty()) nota = Version.error;
        versionT.setText(nota.isEmpty() ? t : t + "\n" + nota);
        buscaAutoB.setText(auto ? Idioma.t("Buscar al abrir: sí", "Check on open: on") : Idioma.t("Buscar al abrir: no", "Check on open: off"));
        solaB.setVisibility(auto && Version.puedeSola() ? View.VISIBLE : View.GONE);
        solaB.setText(sola ? Idioma.t("Dejar de instalarlas solas", "Stop installing them automatically") : quiere ? Idioma.t("Dar el permiso", "Give permission") : Idioma.t("Instalarlas solas", "Install them automatically"));
        miraB.setText(v == null ? Idioma.t("Buscar versión nueva", "Check for a new version") : Idioma.t("Instalar la ", "Install ") + v);
        miraB.setEnabled(true);
    }
    private void cambiaBuscaAuto() {
        Version.ponBuscaAuto(this, !Version.buscaAuto(this));
        Tarea.programaVersion(this);
        pintaVersion("");
    }
    private void cambiaSola() {
        boolean quiere = !Version.sola(this);
        // Se guarda antes de pedir el permiso: al darlo, Android puede cerrar la app
        Version.prefs(this).edit().putBoolean("sola", quiere).commit();
        Tarea.programaVersion(this);
        if (quiere && !Version.permiso(this)) {
            try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); }
            catch (android.content.ActivityNotFoundException e) { pintaVersion(Idioma.t("Búscalo en los ajustes del móvil: «Instalar apps desconocidas».", "Look for “Install unknown apps” in your phone settings.")); return; }
        }
        pintaVersion("");
    }
    private void version() {
        boolean hay = Version.nueva(this) != null;
        Version.error = "";
        miraB.setEnabled(false);
        miraB.setText(hay ? Idioma.t("Bajando…", "Downloading…") : Idioma.t("Buscando…", "Searching…"));
        new Thread(() -> {
            String nota = "";
            if (hay) {
                try { Version.instala(getApplicationContext(), true); return; }
                catch (java.io.IOException e) { nota = Version.motivo(e); }
            } else if (!Version.mira(getApplicationContext())) nota = Idioma.t("No he podido mirarlo. Prueba en un rato.", "Could not check. Try again in a while.");
            else if (Version.nueva(this) == null) nota = Idioma.t("Es la última.", "You have the latest one.");
            String n = nota;
            runOnUiThread(() -> pintaVersion(n));
        }).start();
    }

    // ---------- sitios ----------
    private void monta() {
        List<Integer> sitios = Sitio.todos(this);
        int s = Pixel.s, an = getResources().getDisplayMetrics().widthPixels - dp(32), al = 74 * s;
        cuadros.removeAllViews();
        vistas.clear();
        for (int idx = 0; idx < sitios.size(); idx++) {
            int sitio = sitios.get(idx);
            FrameLayout f = new FrameLayout(this);
            ImageView v = new ImageView(this);
            v.setScaleType(ImageView.ScaleType.FIT_XY);
            v.setAccessibilityDelegate(Pixel.COMO_BOTON);
            v.setOnClickListener(x -> toca(sitio));
            f.addView(v, new FrameLayout.LayoutParams(-1, al));
            if (widgetId == 0) {
                LinearLayout b = new LinearLayout(this);
                if (sitios.size() > 1) chico(b, Idioma.t("Quitar", "Remove"), sitio, () -> quita(sitio));
                chico(b, Idioma.t("Renombrar", "Rename"), sitio, () -> renombra(sitio));
                if (idx > 0) chico(b, Idioma.t("Primero", "First"), sitio, () -> primero(sitio));
                FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
                p.leftMargin = p.bottomMargin = dp(10);
                f.addView(b, p);
            }
            cuadros.addView(f, medida(8));
            vistas.put(v, null);
            dibuja(v, sitio, an, al);
        }
        boolean caben = sitios.size() < Sitio.TOPE;
        otro.setText(caben ? Idioma.t("Añadir otro", "Add another") : Idioma.t("Ya tienes ", "You already have ") + Sitio.TOPE + Idioma.t(" sitios. Quita uno para añadir otro.", " places. Remove one to add another."));
        for (View v : paraBuscar) v.setVisibility(caben ? View.VISIBLE : View.GONE);
        if (botones == null) return;
        widgetT.setText(Idioma.t("Toca el paisaje para abrir la app, una barra para ver esa hora y el triángulo para pasar el día entero.", "Tap the landscape to open the app, a bar to see that hour and the triangle to play the whole day.")
            + (sitios.size() > 1 ? Idioma.t(" Puedes poner uno por cada sitio.", " You can add one for each place.") : Idioma.t(" Con más sitios puedes poner varios a la vez.", " With more places you can have several at once.")));
        montaBotones(sitios);
        montaPaisajes(sitios.size() > 1);
    }
    /** Una miniatura por paisaje, con la luz que hay ahora en el sitio que se estaba viendo. */
    private void montaPaisajes(boolean varios) {
        int sitio = Sitio.visto(this), suyo = Tiempo.automatico(this, sitio), mano = Tiempo.aMano(this, sitio);
        paisajeT.setText(Idioma.t("El paisaje de ", "The landscape for ") + Tiempo.lugar(this, sitio));
        paisajeD.setText(Idioma.t("En automático sale según cómo es el sitio: ", "On automatic it depends on the place: ") + Paraje.nombre(suyo).toLowerCase(Locale.ROOT) + "."
            + (varios ? Idioma.t(" Para cambiar el de otro, ábrelo antes en la app.", " To change another one, open it in the app first.") : ""));
        paisajes.removeAllViews();
        int an = (getResources().getDisplayMetrics().widthPixels - dp(48)) / 3, px = Math.max(1, an / 125);
        LinearLayout fila = null;
        for (int i = -1; i < Paraje.CUANTOS; i++) {
            int cual = i;
            if ((i + 1) % 3 == 0) { fila = new LinearLayout(this); paisajes.addView(fila, medida(8)); }
            LinearLayout celda = new LinearLayout(this);
            celda.setOrientation(LinearLayout.VERTICAL);
            ImageView v = new ImageView(this);
            v.setScaleType(ImageView.ScaleType.FIT_XY);
            v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            v.setOnClickListener(x -> ponPaisaje(sitio, cual));
            celda.addView(v, new LinearLayout.LayoutParams(-1, an * 5 / 9));
            LinearLayout nombre = new LinearLayout(this);
            opcion(nombre, i < 0 ? "Auto" : Paraje.nombre(i), i < 0 ? Idioma.t("Automático", "Automatic") : Paraje.nombre(i), i == mano, () -> ponPaisaje(sitio, cual));
            TextView t = (TextView) nombre.getChildAt(0);
            t.setPadding(dp(4), t.getPaddingTop(), dp(4), t.getPaddingBottom());
            celda.addView(nombre, medida(2));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            if (fila.getChildCount() > 0) p.leftMargin = dp(8);
            fila.addView(celda, p);
            if (taller.isShutdown()) return;
            taller.execute(() -> {
                Tiempo.Foto f = Tiempo.foto(this, sitio, System.currentTimeMillis());
                f.estado.paisaje = cual < 0 ? suyo : cual;
                f.estado.hayDatos = false;
                Escena e = new Escena(an / px, an * 5 / 9 / px, f.estado);
                Bitmap crudo = Bitmap.createBitmap(e.pinta(1), e.w, e.h, Bitmap.Config.ARGB_8888);
                Bitmap b = Bitmap.createScaledBitmap(crudo, e.w * px, e.h * px, false);
                if (b != crudo) crudo.recycle();
                runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) v.setImageBitmap(b); });
            });
        }
    }
    private void ponPaisaje(int sitio, int cual) {
        Tiempo.ponPaisaje(this, sitio, cual);
        monta();
        Context c = getApplicationContext();
        new Thread(() -> Widget.pintaTodos(c)).start();
    }
    private void montaBotones(List<Integer> sitios) {
        botones.removeAllViews();
        LinearLayout t = new LinearLayout(this);
        String[] n = {"2×2", "4×2", "4×4"};
        for (int i = 0; i < n.length; i++) {
            int cual = i;
            opcion(t, n[i], Idioma.t("Tamaño ", "Size ") + n[i], i == tamano, () -> { tamano = cual; montaBotones(sitios); });
        }
        botones.addView(t, medida(8));
        for (int sitio : sitios) botones.addView(Pixel.boton(this, sitios.size() == 1 ? Idioma.t("Poner en la pantalla de inicio", "Add to home screen") : Idioma.t("Poner el de ", "Add the one for ") + Tiempo.lugar(this, sitio), false, v -> ponWidget(sitio)), medida(8));
    }
    private void montaUnidades() {
        unidades.removeAllViews();
        boolean f = Tiempo.enFahrenheit(this);
        opcion(unidades, "°C", "Celsius", !f, () -> ponUnidad(false));
        opcion(unidades, "°F", "Fahrenheit", f, () -> ponUnidad(true));
        distancias.removeAllViews();
        boolean mi = Tiempo.enMillas(this);
        opcion(distancias, "km/h", Idioma.t("Kilómetros", "Kilometers"), !mi, () -> { Tiempo.ponMillas(this, false); montaUnidades(); });
        opcion(distancias, "mph", Idioma.t("Millas", "Miles"), mi, () -> { Tiempo.ponMillas(this, true); montaUnidades(); });
        reloj.removeAllViews();
        boolean en24 = Tiempo.en24(this);
        opcion(reloj, "24 h", Idioma.t("Reloj de 24 horas", "24-hour clock"), en24, () -> ponHora(true));
        opcion(reloj, "12 h", Idioma.t("Reloj de 12 horas", "12-hour clock"), !en24, () -> ponHora(false));
    }
    private void montaFuentes() {
        fuentes.removeAllViews();
        int p = Tiempo.proveedor(this);
        opcion(fuentes, "Open-Meteo", "Open-Meteo", p == Tiempo.PROV_OPEN_METEO, () -> cambiaProveedor(Tiempo.PROV_OPEN_METEO));
        opcion(fuentes, "MET Norway", "MET Norway", p == Tiempo.PROV_MET_NO, () -> cambiaProveedor(Tiempo.PROV_MET_NO));
        fuenteD.setText(p == Tiempo.PROV_MET_NO
            ? Idioma.t("MET Norway (Yr.no): instituto noruego, muy preciso en Europa y ahorra datos con caché HTTP 304. No trae lluvia cada 15 min.", "MET Norway (Yr.no): very accurate in Europe and saves data via HTTP 304 cache. No 15-min rain.")
            : Idioma.t("Open-Meteo (recomendada): completa y sin clave; incluye lluvia cada 15 min, modelos locales, UV y aire cacheado cada 2 h.", "Open-Meteo (recommended): complete and keyless; includes 15-min rain, local models, UV and 2 h cached air quality."));
        boolean rr = Tiempo.usarRadarReal(this);
        radarB.setText(rr ? Idioma.t("Mapa real + Radar (-2 h): sí", "Real map + Radar (-2 h): on") : Idioma.t("Mapa real + Radar (-2 h): no", "Real map + Radar (-2 h): off"));
        boolean mar = Tiempo.usarMar(this);
        marB.setText(mar ? Idioma.t("Datos del mar en costa: sí", "Coastal sea data: on") : Idioma.t("Datos del mar en costa: no", "Coastal sea data: off"));
    }
    private void cambiaProveedor(int prov) {
        if (Tiempo.proveedor(this) == prov) return;
        Tiempo.ponProveedor(this, prov);
        montaFuentes();
        aviso.setText(Idioma.t("Cambiado a ", "Switched to ") + (prov == Tiempo.PROV_MET_NO ? "MET Norway" : "Open-Meteo") + Idioma.t(". Bajando datos…", ". Downloading data…"));
        refresca(0);
    }
    private void ponHora(boolean en24) {
        Tiempo.pon24(this, en24);
        montaUnidades();
        monta();
        Context c = getApplicationContext();
        new Thread(() -> Widget.pintaTodos(c)).start();
    }
    private void ponUnidad(boolean f) {
        Tiempo.ponFahrenheit(this, f);
        montaUnidades();
        monta();
        Context c = getApplicationContext();
        new Thread(() -> Widget.pintaTodos(c)).start();
    }
    /** Una de varias opciones en fila; la elegida va en claro. */
    private void opcion(LinearLayout fila, String texto, String voz, boolean elegida, Runnable al) {
        TextView b = Pixel.boton(this, texto, elegida, v -> al.run());
        b.setContentDescription(voz);
        b.setSelected(elegida);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        if (fila.getChildCount() > 0) p.leftMargin = dp(8);
        fila.addView(b, p);
    }
    private void dibuja(ImageView v, int sitio, int an, int al) {
        if (taller.isShutdown()) return;
        taller.execute(() -> {
            Tiempo.Foto f = Tiempo.foto(this, sitio, System.currentTimeMillis());
            Bitmap[] b = Pintor.pinta(this, f, an, al, Escena.FOTOGRAMAS, false).fotos;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing() || !vistas.containsKey(v)) return;
                vistas.put(v, b);
                v.setImageBitmap(b[0]);
                if (sitio == Sitio.visto(this)) {
                    // La pantalla toma los colores del sitio que se estaba viendo
                    Pixel.pal = Escena.pal(f.estado);
                    fondo.setBackgroundColor(Pixel.color(0));
                    busca.setTextColor(Pixel.color(5)); busca.setHintTextColor(Pixel.color(4));
                    Pixel.tinta(fondo);
                }
                v.setContentDescription(f.lugar + ", " + (f.estado.hayDatos ? f.estado.grados + Idioma.t(" grados, ", " degrees, ") : "") + f.texto);
            });
        });
    }
    private void refresca(long caduca) {
        new Thread(() -> {
            boolean bien = Widget.refresca(getApplicationContext(), Sitio.todos(this), true, caduca);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                monta();
                if (!bien) aviso.setText(Idioma.t("No he podido bajar todos los datos. Mira la conexión.", "Could not download all the data. Check your connection."));
            });
        }).start();
    }
    /** En la app abre ese sitio; al configurar un widget, se lo pone. */
    private void toca(int sitio) {
        if (widgetId == 0) { Sitio.mira(this, sitio); setResult(RESULT_OK); }
        else {
            Sitio.ponWidget(this, widgetId, sitio);
            Sitio.mira(this, sitio);
            Context c = getApplicationContext();
            new Thread(() -> Widget.pintaTodos(c)).start();
        }
        finish();
    }
    private void primero(int sitio) {
        Sitio.primero(this, sitio);
        monta();
        aviso.setText(Tiempo.lugar(this, sitio) + Idioma.t(" ahora va primero.", " is now first."));
    }
    private void quita(int sitio) {
        String n = Tiempo.lugar(this, sitio);
        Sitio.quita(this, sitio);
        monta();
        aviso.setText(Idioma.t("He quitado ", "Removed ") + n + Idioma.t(". Si tenía widget, ahora enseña otro sitio.", ". If it had a widget, it now shows another place."));
        Context c = getApplicationContext();
        new Thread(() -> Widget.pintaTodos(c)).start();
    }

    /** Botón pequeño encima del paisaje de un sitio. */
    private void chico(LinearLayout fila, String texto, int sitio, Runnable al) {
        TextView b = Pixel.boton(this, texto, false, v -> al.run());
        b.setTextSize(17);
        b.setMinHeight(dp(48));
        b.setContentDescription(texto + " " + Tiempo.lugar(this, sitio));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        if (fila.getChildCount() > 0) p.leftMargin = dp(8);
        fila.addView(b, p);
    }
    private void renombra(int sitio) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(16), dp(16), dp(20));
        l.setBackground(new Pixel.Marco(Pixel.Marco.TABLA));
        l.addView(Pixel.texto(this, Idioma.t("¿Cómo lo llamas?", "What do you call it?"), 24, Pixel.CLARO));
        EditText e = campo();
        e.setText(Tiempo.lugar(this, sitio));
        e.setSelection(e.length());
        e.setHint(Tiempo.prefs(this, sitio).getString("lugar", "Madrid"));
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
        Runnable guarda = () -> {
            Tiempo.renombra(this, sitio, e.getText().toString());
            d.dismiss();
            monta();
            Context c = getApplicationContext();
            new Thread(() -> Widget.pintaTodos(c)).start();
        };
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        e.setOnEditorActionListener((v, a, k) -> { guarda.run(); return true; });
        l.addView(e, medida(12));
        l.addView(Pixel.texto(this, Idioma.t("Déjalo vacío para volver al nombre de siempre.", "Leave it empty to go back to the original name."), 17, Pixel.SUAVE), medida(8));
        l.addView(Pixel.boton(this, Idioma.t("Guardar", "Save"), true, v -> guarda.run()), medida(14));
        l.addView(Pixel.boton(this, Idioma.t("Cancelar", "Cancel"), false, v -> d.dismiss()), medida(8));
        d.setContentView(l);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(0));
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.show();
        d.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(380)), -2);
        e.requestFocus();
    }
    private EditText campo() {
        EditText e = new EditText(this);
        e.setTypeface(Pintor.letra(this));
        e.setTextSize(20);
        e.setHintTextColor(Pixel.color(4));
        e.setTextColor(Pixel.color(5));
        e.setSingleLine();
        e.setBackground(new Pixel.Marco(Pixel.Marco.TABLA));
        e.setPadding(dp(16), dp(14), dp(16), dp(18));
        return e;
    }

    private void buscar() {
        String q = busca.getText().toString().trim();
        if (q.length() < 2) { aviso.setText(Idioma.t("Escribe al menos dos letras.", "Type at least two letters.")); return; }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(busca.getWindowToken(), 0);
        aviso.setText(Idioma.t("Buscando…", "Searching…"));
        lista.removeAllViews();
        new Thread(() -> {
            try {
                JSONArray r = new JSONObject(Tiempo.baja("https://geocoding-api.open-meteo.com/v1/search?count=6&language=" + Idioma.codigo() + "&name=" + Uri.encode(q))).optJSONArray("results");
                runOnUiThread(() -> resultados(r, q));
            } catch (Exception e) {
                runOnUiThread(() -> aviso.setText(Idioma.t("No he podido buscar. Mira la conexión.", "Could not search. Check your connection.")));
            }
        }).start();
    }

    private void resultados(JSONArray r, String q) {
        lista.removeAllViews();
        if (r == null || r.length() == 0) { aviso.setText(Idioma.t("No encuentro «", "Nothing found for “") + q + Idioma.t("».", "”.")); return; }
        aviso.setText(Idioma.t("Elige una:", "Choose one:"));
        for (int i = 0; i < r.length(); i++) {
            JSONObject o = r.optJSONObject(i);
            if (o == null) continue;
            double lat = o.optDouble("latitude"), lon = o.optDouble("longitude");
            if (!(Math.abs(lat) <= 90 && Math.abs(lon) <= 180)) continue;
            String nombre = o.optString("name"), zona = o.optString("admin1"), pais = o.optString("country");
            TextView b = Pixel.boton(this, nombre + (zona.isEmpty() ? "" : ", " + zona) + (pais.isEmpty() ? "" : " (" + pais + ")"), false,
                v -> elige(nombre, lat, lon, false));
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            lista.addView(b, medida(8));
        }
    }

    private void elige(String nombre, double lat, double lon, boolean aqui) {
        int ya = aqui ? Sitio.aqui(this) : -1, s = ya >= 0 && Sitio.cerca(this, ya, lat, lon) ? ya : Sitio.agrega(this, nombre, lat, lon);
        if (aqui) Sitio.ponAqui(this, s);
        lista.removeAllViews();
        busca.setText("");
        aviso.setText(Idioma.t("Bajando los datos de ", "Downloading data for ") + nombre + "…");
        new Thread(() -> {
            boolean bien = Widget.refresca(getApplicationContext(), Collections.singleton(s), true, 10 * Tiempo.MINUTO);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                if (bien) toca(s);
                else { monta(); aviso.setText(Idioma.t("He añadido ", "Added ") + nombre + Idioma.t(", pero no he podido bajar sus datos. Mira la conexión.", ", but could not download its data. Check your connection.")); }
            });
        }).start();
    }

    /** Mientras se busca la ubicación, o null. */
    private LocationListener oye;
    private void paraUbicacion() {
        hilo.removeCallbacksAndMessages("ubi");
        if (oye != null) getSystemService(LocationManager.class).removeUpdates(oye);
        oye = null;
    }
    private void ubicar() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            return;
        }
        LocationManager m = getSystemService(LocationManager.class);
        Location mejor = Donde.ultima(this, 2 * Tiempo.HORA);
        if (mejor != null) { ponUbicacion(mejor); return; }
        if (!m.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) { aviso.setText(Idioma.t("Activa la ubicación del móvil o busca la ciudad.", "Turn on location or search for the city.")); return; }
        aviso.setText(Idioma.t("Buscando dónde estás…", "Finding where you are…"));
        paraUbicacion();
        oye = new LocationListener() {
            @Override public void onLocationChanged(Location x) { paraUbicacion(); ponUbicacion(x); }
            @Override public void onStatusChanged(String p, int s, Bundle e) { }
            @Override public void onProviderEnabled(String p) { }
            @Override public void onProviderDisabled(String p) { }
        };
        m.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0, 0, oye);
        hilo.postAtTime(() -> { paraUbicacion(); aviso.setText(Idioma.t("No doy con tu ubicación. Busca la ciudad.", "Could not find your location. Search for the city.")); }, "ubi", android.os.SystemClock.uptimeMillis() + 15000);
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) ubicar();
        else aviso.setText(Idioma.t("Sin permiso de ubicación. Busca la ciudad por su nombre.", "No location permission. Search for the city by name."));
    }
    private void ponUbicacion(Location x) {
        new Thread(() -> {
            String nombre = Donde.nombre(this, x);
            runOnUiThread(() -> { if (!isDestroyed()) elige(nombre, x.getLatitude(), x.getLongitude(), true); });
        }).start();
    }

    private void ponWidget(int sitio) {
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        // Android añade el número del widget a este aviso, por eso tiene que ser modificable
        PendingIntent p = PendingIntent.getBroadcast(this, 200_000 + sitio * 4 + tamano, new Intent(this, Toque.class).putExtra("sitio", sitio).putExtra("hora", Toque.PUESTO),
            PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
        if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(new ComponentName(this, Widget.TAMANOS[tamano]), null, p))
            widgetT.setText(Idioma.t("Tu pantalla de inicio no deja ponerlo desde aquí. Mantén pulsado un hueco, entra en Widgets y busca Orilla.", "Your home screen does not allow adding it from here. Long-press an empty spot, open Widgets and look for Orilla."));
    }
    // ---------- piezas ----------
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams medida(int arriba) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(arriba);
        return p;
    }
}
