package dev.nonit0.orilla;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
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
    private LinearLayout lista, cuadros, botones;
    private TextView titulo, otro, widgetT;
    /** Lo que se ve en cada sitio de la lista, con sus fotogramas. */
    private final Map<ImageView, Bitmap[]> vistas = new LinkedHashMap<>();
    private final ExecutorService taller = Executors.newSingleThreadExecutor();
    private View[] paraBuscar;
    private ScrollView fondo;
    private TextView aviso, versionT, solaB, miraB, autoB, tempB, vientoB, relojB;
    private LocationManager locMgr;
    private LocationListener locOye;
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
        busca = new EditText(this);
        busca.setTypeface(Pintor.letra(this));
        busca.setTextSize(20);
        busca.setHint(Idioma.t("Busca una ciudad o un pueblo", "Search for a city or town"));
        busca.setHintTextColor(Pixel.color(4));
        busca.setTextColor(Pixel.color(5));
        busca.setSingleLine();
        busca.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        busca.setBackground(new Pixel.Marco(Pixel.Marco.TABLA));
        busca.setPadding(dp(16), dp(14), dp(16), dp(18));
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
            l.addView(Pixel.texto(this, Idioma.t("El widget", "The widget"), 24, Pixel.CLARO), medida(32));
            widgetT = Pixel.texto(this, "", 18, Pixel.SUAVE);
            l.addView(widgetT, medida(10));
            botones = new LinearLayout(this);
            botones.setOrientation(LinearLayout.VERTICAL);
            l.addView(botones, medida(6));
        }

        l.addView(Pixel.texto(this, Idioma.t("Unidades y preferencias", "Units and preferences"), 24, Pixel.CLARO), medida(32));
        LinearLayout uni = new LinearLayout(this);
        tempB = Pixel.boton(this, "", false, v -> { Opciones.ponFahrenheit(this, !Opciones.fahrenheit(this)); pintaOpciones(); repintaTodo(); });
        uni.addView(tempB, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams uq = new LinearLayout.LayoutParams(0, -2, 1);
        uq.leftMargin = dp(8);
        vientoB = Pixel.boton(this, "", false, v -> { Opciones.ponMph(this, !Opciones.mph(this)); pintaOpciones(); repintaTodo(); });
        uni.addView(vientoB, uq);
        l.addView(uni, medida(10));
        relojB = Pixel.boton(this, "", false, v -> { Opciones.ponModoReloj(this, (Opciones.modoReloj(this) + 1) % 3); pintaOpciones(); repintaTodo(); });
        l.addView(relojB, medida(8));

        l.addView(Pixel.texto(this, Idioma.t("Versiones nuevas", "New versions"), 24, Pixel.CLARO), medida(32));
        versionT = Pixel.texto(this, "", 18, Pixel.SUAVE);
        versionT.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(versionT, medida(10));
        autoB = Pixel.boton(this, "", false, v -> {
            Opciones.ponBuscaVersion(this, !Opciones.buscaVersion(this));
            Tarea.programaVersion(this);
            pintaOpciones();
            pintaVersion("");
        });
        l.addView(autoB, medida(12));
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
        pintaOpciones();
        monta();
        refresca(10 * Tiempo.MINUTO);
    }

    @Override protected void onStart() { super.onStart(); Version.delante++; }
    @Override protected void onStop() { super.onStop(); Version.delante--; }
    @Override protected void onResume() {
        super.onResume();
        hilo.post(anima);
        Version.oyente = () -> runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) pintaVersion(""); });
        Tarea.programaVersion(this);
        pintaOpciones();
        pintaVersion("");
    }
    @Override protected void onPause() { super.onPause(); paraUbicacion(); hilo.removeCallbacks(anima); Version.oyente = null; }
    @Override protected void onDestroy() { super.onDestroy(); paraUbicacion(); taller.shutdownNow(); }

    private void paraUbicacion() {
        hilo.removeCallbacksAndMessages("ubi");
        if (locMgr != null && locOye != null) {
            try { locMgr.removeUpdates(locOye); } catch (SecurityException e) { /* ya sin permiso */ }
            locOye = null;
        }
    }
    private void repintaTodo() {
        monta();
        Context c = getApplicationContext();
        new Thread(() -> Widget.pintaTodos(c)).start();
    }
    private void pintaOpciones() {
        tempB.setText(Idioma.t("Temp: ", "Temp: ") + Opciones.unidadTemp(this));
        vientoB.setText(Idioma.t("Viento: ", "Wind: ") + (Opciones.mph(this) ? "mph" : "km/h"));
        int m = Opciones.modoReloj(this);
        relojB.setText(Idioma.t("Reloj: ", "Clock: ") + (m == Opciones.RELOJ_AUTO ? Idioma.t("según el móvil", "system") : m == Opciones.RELOJ_24 ? "24 h" : "12 h"));
        autoB.setText(Opciones.buscaVersion(this) ? Idioma.t("Buscar versiones: sí", "Check updates: on") : Idioma.t("Buscar versiones: no", "Check updates: off"));
    }

    // ---------- versiones ----------
    private void pintaVersion(String nota) {
        String v = Version.nueva(this), t = Idioma.t("Tienes la ", "You have ") + Version.mia(this) + (v == null ? "." : Idioma.t(" y ya está la ", " and there is a new one, ") + v + ".");
        boolean quiere = Version.quiereSola(this), sola = Version.sola(this);
        if (sola) t += Idioma.t(" Orilla mira una vez al día si hay otra y la instala sola cuando no la estás usando.", " Orilla checks once a day and installs new ones by itself while you are not using it.");
        else if (quiere) t += Idioma.t(" Para que se instale sola, falta que dejes a Orilla instalar apps.", " To install them by itself, Orilla still needs permission to install apps.");
        else if (Version.puedeSola()) t += Idioma.t(" Orilla puede instalar las nuevas sola. Android te pedirá una vez que la dejes instalar apps.", " Orilla can install new ones by itself. Android will ask you once to let it install apps.");
        if (!Version.error.isEmpty()) nota = Version.error;
        versionT.setText(nota.isEmpty() ? t : t + "\n" + nota);
        solaB.setText(sola ? Idioma.t("Dejar de instalarlas solas", "Stop installing them automatically") : quiere ? Idioma.t("Dar el permiso", "Give permission") : Idioma.t("Instalarlas solas", "Install them automatically"));
        miraB.setText(v == null ? Idioma.t("Buscar versión nueva", "Check for a new version") : Idioma.t("Instalar la ", "Install ") + v);
        miraB.setEnabled(true);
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
                catch (java.io.IOException e) {
                    nota = "firma distinta".equals(e.getMessage())
                        ? Idioma.t("La firma no coincide con la app instalada.", "Signature does not match the installed app.")
                        : Idioma.t("No he podido bajarla. Mira la conexión.", "Could not download it. Check your connection.");
                }
            } else if (!Version.mira(getApplicationContext())) nota = Idioma.t("No he podido mirarlo. Prueba en un rato.", "Could not check. Try again in a while.");
            else if (Version.nueva(this) == null) nota = Idioma.t("Es la última.", "You have the latest one.");
            String n = nota;
            runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) pintaVersion(n); });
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
                LinearLayout acc = new LinearLayout(this);
                acc.setGravity(Gravity.CENTER_VERTICAL);
                if (sitios.size() > 1) {
                    TextView q = Pixel.boton(this, Idioma.t("Quitar", "Remove"), false, x -> quita(sitio));
                    q.setTextSize(15); q.setMinHeight(dp(44));
                    q.setPadding(dp(10), dp(4), dp(10), dp(8));
                    q.setContentDescription(Idioma.t("Quitar ", "Remove ") + Tiempo.lugar(this, sitio));
                    acc.addView(q);
                }
                TextView ren = Pixel.boton(this, Idioma.t("Nombre", "Rename"), false, x -> renombra(sitio));
                ren.setTextSize(15); ren.setMinHeight(dp(44));
                ren.setPadding(dp(10), dp(4), dp(10), dp(8));
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
                if (sitios.size() > 1) rp.leftMargin = dp(6);
                acc.addView(ren, rp);
                if (idx > 0) {
                    TextView sub = Pixel.boton(this, Idioma.t("Primero", "First"), false, x -> primero(sitio));
                    sub.setTextSize(15); sub.setMinHeight(dp(44));
                    sub.setPadding(dp(10), dp(4), dp(10), dp(8));
                    LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
                    sp.leftMargin = dp(6);
                    acc.addView(sub, sp);
                }
                FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
                p.leftMargin = p.bottomMargin = dp(8);
                f.addView(acc, p);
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
        botones.removeAllViews();
        for (int sitio : sitios) botones.addView(Pixel.boton(this, sitios.size() == 1 ? Idioma.t("Poner en la pantalla de inicio", "Add to home screen") : Idioma.t("Poner el de ", "Add the one for ") + Tiempo.lugar(this, sitio), false, v -> ponWidget(sitio)), medida(8));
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
            Context c = getApplicationContext();
            new Thread(() -> Widget.pintaTodos(c)).start();
        }
        finish();
    }
    private void quita(int sitio) {
        String n = Tiempo.lugar(this, sitio);
        Sitio.quita(this, sitio);
        monta();
        aviso.setText(Idioma.t("He quitado ", "Removed ") + n + Idioma.t(". Si tenía widget, ahora enseña otro sitio.", ". If it had a widget, it now shows another place."));
        Context c = getApplicationContext();
        new Thread(() -> Widget.pintaTodos(c)).start();
    }

    private void primero(int sitio) {
        Sitio.primero(this, sitio);
        monta();
        aviso.setText(Tiempo.lugar(this, sitio) + Idioma.t(" ahora va primero.", " is now first."));
    }
    private void renombra(int sitio) {
        android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(16), dp(16), dp(20));
        l.setBackground(new Pixel.Marco(Pixel.Marco.TABLA));
        l.addView(Pixel.texto(this, Idioma.t("Cambiar nombre", "Rename place"), 22, Pixel.CLARO));
        EditText ed = new EditText(this);
        ed.setTypeface(Pintor.letra(this));
        ed.setTextSize(20);
        ed.setTextColor(Pixel.color(5));
        ed.setHintTextColor(Pixel.color(4));
        ed.setText(Tiempo.lugar(this, sitio));
        ed.setSingleLine();
        ed.setBackground(new Pixel.Marco(Pixel.Marco.BOTON));
        ed.setPadding(dp(12), dp(10), dp(12), dp(14));
        l.addView(ed, medida(12));
        l.addView(Pixel.boton(this, Idioma.t("Guardar", "Save"), true, v -> {
            Sitio.renombra(this, sitio, ed.getText().toString());
            d.dismiss();
            repintaTodo();
        }), medida(14));
        l.addView(Pixel.boton(this, Idioma.t("Cancelar", "Cancel"), false, v -> d.dismiss()), medida(8));
        d.setContentView(l);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(.6f);
            d.show();
            w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(32), dp(380)), -2);
        } else d.show();
    }

    private void buscar() {
        String q = busca.getText().toString().replaceAll("[\\p{Cntrl}]", " ").trim();
        if (q.length() < 2) { aviso.setText(Idioma.t("Escribe al menos dos letras.", "Type at least two letters.")); return; }
        if (q.length() > 100) q = q.substring(0, 100);
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(busca.getWindowToken(), 0);
        aviso.setText(Idioma.t("Buscando…", "Searching…"));
        lista.removeAllViews();
        String query = q;
        new Thread(() -> {
            try {
                JSONArray r = new JSONObject(Tiempo.baja("https://geocoding-api.open-meteo.com/v1/search?count=6&language=" + Idioma.codigo() + "&name=" + Uri.encode(query))).optJSONArray("results");
                runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) resultados(r, query); });
            } catch (Exception e) {
                runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) aviso.setText(Idioma.t("No he podido buscar. Mira la conexión.", "Could not search. Check your connection.")); });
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
            String nombre = o.optString("name"), zona = o.optString("admin1"), pais = o.optString("country");
            double lat = o.optDouble("latitude"), lon = o.optDouble("longitude");
            if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) continue;
            TextView b = Pixel.boton(this, nombre + (zona.isEmpty() ? "" : ", " + zona) + (pais.isEmpty() ? "" : " (" + pais + ")"), false,
                v -> elige(nombre, lat, lon));
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            lista.addView(b, medida(8));
        }
    }

    private void elige(String nombre, double lat, double lon) {
        if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) return;
        int s = Sitio.agrega(this, nombre, lat, lon);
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

    private void ubicar() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            return;
        }
        LocationManager m = locMgr = getSystemService(LocationManager.class);
        if (m == null) { aviso.setText(Idioma.t("Ubicación no disponible.", "Location unavailable.")); return; }
        paraUbicacion();
        Location mejor = null;
        for (String p : m.getProviders(true)) {
            try {
                Location x = m.getLastKnownLocation(p);
                if (x != null && (mejor == null || x.getTime() > mejor.getTime())) mejor = x;
            } catch (SecurityException e) { /* ese proveedor pide ubicación exacta */ }
        }
        if (mejor != null && System.currentTimeMillis() - mejor.getTime() < 2 * Tiempo.HORA) { ponUbicacion(mejor); return; }
        if (!m.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) { aviso.setText(Idioma.t("Activa la ubicación del móvil o busca la ciudad.", "Turn on location or search for the city.")); return; }
        aviso.setText(Idioma.t("Buscando dónde estás…", "Finding where you are…"));
        locOye = new LocationListener() {
            @Override public void onLocationChanged(Location x) { paraUbicacion(); ponUbicacion(x); }
            @Override public void onStatusChanged(String p, int s, Bundle e) { }
            @Override public void onProviderEnabled(String p) { }
            @Override public void onProviderDisabled(String p) { }
        };
        try {
            m.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0, 0, locOye);
            hilo.postAtTime(() -> { paraUbicacion(); if (!isDestroyed() && !isFinishing()) aviso.setText(Idioma.t("No doy con tu ubicación. Busca la ciudad.", "Could not find your location. Search for the city.")); }, "ubi", android.os.SystemClock.uptimeMillis() + 15000);
        } catch (SecurityException e) {
            paraUbicacion();
            aviso.setText(Idioma.t("Sin permiso de ubicación. Busca la ciudad por su nombre.", "No location permission. Search for the city by name."));
        }
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) ubicar();
        else aviso.setText(Idioma.t("Sin permiso de ubicación. Busca la ciudad por su nombre.", "No location permission. Search for the city by name."));
    }
    private void ponUbicacion(Location x) {
        Context app = getApplicationContext();
        new Thread(() -> {
            String n = Idioma.t("Mi ubicación", "My location");
            try {
                List<Address> a = new Geocoder(app, new Locale(Idioma.codigo())).getFromLocation(x.getLatitude(), x.getLongitude(), 1);
                if (a != null && !a.isEmpty() && a.get(0).getLocality() != null) n = a.get(0).getLocality();
            } catch (Exception e) { /* sin nombre, pero las coordenadas valen */ }
            String nombre = n;
            runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) elige(nombre, x.getLatitude(), x.getLongitude()); });
        }).start();
    }

    private void ponWidget(int sitio) {
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        // Android añade el número del widget a este aviso, por eso tiene que ser modificable
        PendingIntent p = PendingIntent.getBroadcast(this, 0x300000 + sitio, new Intent(this, Toque.class).putExtra("sitio", sitio).putExtra("hora", Toque.PUESTO),
            PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
        if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(new ComponentName(this, Widget.class), null, p))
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
