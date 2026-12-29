package dev.nonit0.orilla;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Versiones nuevas: mira la última publicada en GitHub y la instala. Desde Android 12, y con el permiso
 * «Instalar apps desconocidas», no hace falta confirmar. Android solo acepta un APK firmado con la misma clave.
 */
public class Version extends BroadcastReceiver {
    static final String REPO = "https://github.com/Nonit0/orilla/releases";
    private static final Pattern ETIQUETA = Pattern.compile("https://github\\.com/Nonit0/orilla/releases/tag/v(\\d{1,6}(?:\\.\\d{1,6}){0,4})");
    private static final int TOPE = 30 << 20, SALTOS = 5;
    private static final String OTRA_FIRMA = "firma distinta";

    /** Pantallas de la app a la vista: con alguna abierta no se instala nada por sorpresa. */
    static volatile int delante = 0;
    /** Lo pone la pantalla que esté a la vista; se llama en el hilo principal. */
    static volatile Runnable oyente;
    static volatile String error = "";
    private static volatile boolean instalando;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("version", Context.MODE_PRIVATE); }

    static String mia(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
    }
    /** Número de la versión publicada si es más nueva que esta, o null. */
    static String nueva(Context c) {
        String v = prefs(c).getString("ultima", null);
        return v != null && compara(v, mia(c)) > 0 ? v : null;
    }
    static int compara(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int d = Integer.compare(i < x.length ? Integer.parseInt(x[i]) : 0, i < y.length ? Integer.parseInt(y[i]) : 0);
            if (d != 0) return d;
        }
        return 0;
    }

    static boolean puedeSola() { return Build.VERSION.SDK_INT >= 31; }
    static boolean permiso(Context c) { return c.getPackageManager().canRequestPackageInstalls(); }
    static boolean quiereSola(Context c) { return puedeSola() && buscaAuto(c) && prefs(c).getBoolean("sola", false); }
    static boolean sola(Context c) { return quiereSola(c) && permiso(c); }

    /** Versión de la que ya se ha dicho «Ahora no» desde que se abrió la app. */
    static String pospuesta;
    /** Si al abrir la app hay que sacar la ventana. Si se va a instalar sola, no hace falta molestar. */
    static boolean avisa(Context c) {
        String v = nueva(c);
        if (v == null || v.equals(pospuesta) || v.equals(prefs(c).getString("callada", ""))) return false;
        return !sola(c) || v.equals(prefs(c).getString("fallida", ""));
    }
    static void calla(Context c) { prefs(c).edit().putString("callada", nueva(c)).commit(); }

    /** Si el usuario permite buscar versiones nuevas en GitHub automáticamente. */
    static boolean buscaAuto(Context c) { return prefs(c).getBoolean("auto", true); }
    static void ponBuscaAuto(Context c, boolean si) { prefs(c).edit().putBoolean("auto", si).commit(); }

    /** Al abrir la app se mira como mucho una vez por hora, si está activado. */
    static boolean tocaMirar(Context c) {
        if (!buscaAuto(c)) return false;
        long hace = System.currentTimeMillis() - prefs(c).getLong("mirado", 0);
        return hace < 0 || hace > Tiempo.HORA;
    }

    /** Pregunta a GitHub cuál es la última versión. Usa la redirección de la web, que no tiene el límite por IP de la API. */
    static boolean mira(Context c) {
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(REPO + "/latest").openConnection();
            h.setInstanceFollowRedirects(false);
            h.setRequestMethod("HEAD");
            h.setConnectTimeout(6000); h.setReadTimeout(6000);
            try {
                String a = h.getHeaderField("Location");
                Matcher m = ETIQUETA.matcher(a == null ? "" : a);
                if (!m.matches()) return false;
                prefs(c).edit().putString("ultima", m.group(1)).putLong("mirado", System.currentTimeMillis()).commit();
                return true;
            } finally { h.disconnect(); }
        } catch (IOException e) { return false; }
    }

    /** Baja la versión nueva y se la pasa a Android. El resultado llega a onReceive. */
    static void instala(Context c, boolean aMano) throws IOException {
        String v = nueva(c);
        if (v == null) return;
        synchronized (Version.class) { if (instalando) return; instalando = true; }
        File f = new File(c.getCacheDir(), "nueva.apk");
        boolean entregada = false;
        try {
            baja(REPO + "/download/v" + v + "/orilla.apk", f);
            PackageManager pm = c.getPackageManager();
            int flagFirma = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo i = pm.getPackageArchiveInfo(f.getPath(), flagFirma);
            try {
                PackageInfo esta = pm.getPackageInfo(c.getPackageName(), flagFirma);
                if (i == null || !c.getPackageName().equals(i.packageName) || i.versionCode <= esta.versionCode)
                    throw new IOException("el archivo no es una versión más nueva");
                // Android lo vuelve a mirar al instalar; aquí es para avisar bien. Si no se puede leer, decide él
                if (!mismaFirma(i, esta)) throw new IOException(OTRA_FIRMA);
            } catch (PackageManager.NameNotFoundException e) { throw new IOException(e); }

            PackageInstaller pi = pm.getPackageInstaller();
            for (PackageInstaller.SessionInfo s : pi.getMySessions()) {
                try { pi.abandonSession(s.getSessionId()); } catch (SecurityException e) { /* ya estaba cerrada */ }
            }
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(c.getPackageName());
            p.setSize(f.length());
            if (puedeSola()) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            int id = pi.createSession(p);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                try (InputStream in = new FileInputStream(f); OutputStream o = s.openWrite("orilla.apk", 0, f.length())) {
                    copia(in, o);
                    s.fsync(o);
                }
                // Android rellena el resultado en este aviso, por eso tiene que ser modificable
                PendingIntent r = PendingIntent.getBroadcast(c, 900, new Intent(c, Version.class).putExtra("aMano", aMano).putExtra("version", v),
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
                s.commit(r.getIntentSender());
                entregada = true;
            } finally { if (!entregada) pi.abandonSession(id); }
        } finally {
            f.delete();
            if (!entregada) instalando = false;
        }
    }

    /** Comprueba si el APK descargado tiene la misma firma (usa SigningInfo en Android 9+). */
    @SuppressWarnings("deprecation")
    private static boolean mismaFirma(PackageInfo nuevo, PackageInfo actual) {
        if (Build.VERSION.SDK_INT >= 28) {
            if (nuevo.signingInfo == null || actual.signingInfo == null) return true;
            android.content.pm.Signature[] a = nuevo.signingInfo.getApkContentsSigners();
            android.content.pm.Signature[] b = actual.signingInfo.getApkContentsSigners();
            return a == null || b == null || a.length == 0 || b.length == 0 || Arrays.equals(a, b);
        }
        return nuevo.signatures == null || nuevo.signatures.length == 0 || Arrays.equals(nuevo.signatures, actual.signatures);
    }

    /** Qué decir cuando no se ha podido bajar o no vale lo bajado. */
    static String motivo(IOException e) {
        return OTRA_FIRMA.equals(e.getMessage()) ? Idioma.t("El archivo no lleva la firma de Orilla. No lo instalo.", "The file is not signed by Orilla. Not installing it.")
            : Idioma.t("No he podido bajarla. Mira la conexión.", "Could not download it. Check your connection.");
    }
    /** Solo HTTPS y solo de GitHub, también en cada salto. */
    private static boolean deGitHub(URL u) {
        String h = u.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(u.getProtocol()) && (h.equals("github.com") || h.endsWith(".github.com") || h.endsWith(".githubusercontent.com"));
    }
    private static void baja(String url, File f) throws IOException {
        URL u = new URL(url);
        for (int i = 0; i <= SALTOS; i++) {
            if (!deGitHub(u)) throw new IOException("no es de GitHub");
            HttpURLConnection h = (HttpURLConnection) u.openConnection();
            h.setInstanceFollowRedirects(false);
            h.setConnectTimeout(8000); h.setReadTimeout(15000);
            try {
                int r = h.getResponseCode();
                String a = h.getHeaderField("Location");
                if (r >= 300 && r < 400 && a != null) { u = new URL(u, a); continue; }
                if (r != 200) throw new IOException("http " + r);
                try (InputStream in = h.getInputStream(); OutputStream o = new FileOutputStream(f)) { copia(in, o); }
                return;
            } finally { h.disconnect(); }
        }
        throw new IOException("demasiados saltos");
    }
    private static void copia(InputStream in, OutputStream o) throws IOException {
        byte[] b = new byte[16384];
        int total = 0;
        for (int n; (n = in.read(b)) > 0; ) {
            if ((total += n) > TOPE) throw new IOException("demasiado grande");
            o.write(b, 0, n);
        }
    }

    /** Resultado de la instalación, o aviso de que esta ya es la versión nueva. */
    @Override public void onReceive(Context c, Intent i) {
        // Al cambiar el idioma del móvil, los widgets se repintan en el nuevo
        if (Intent.ACTION_LOCALE_CHANGED.equals(i.getAction())) { Widget.aparte(this, c, false); return; }
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) {
            Tarea.programaVersion(c);
            Widget.aparte(this, c, true);
            return;
        }
        if (!i.hasExtra(PackageInstaller.EXTRA_STATUS)) return;
        int e = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        instalando = false;
        error = "";
        // Si no ha podido instalarse sola (o la han rechazado), esa versión no se vuelve a intentar: queda el botón
        if (e != PackageInstaller.STATUS_SUCCESS && !i.getBooleanExtra("aMano", false))
            prefs(c).edit().putString("fallida", i.getStringExtra("version")).commit();
        if (e == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent pide = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (i.getBooleanExtra("aMano", false) && delante > 0 && pide != null) {
                try { c.startActivity(pide.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (RuntimeException x) { error = Idioma.t("No se ha podido abrir el instalador.", "Could not open the installer."); }
            } else {
                // Nadie delante para confirmar: se deja para el botón de la app
                try { c.getPackageManager().getPackageInstaller().abandonSession(i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)); }
                catch (SecurityException x) { /* ya estaba cerrada */ }
            }
        } else if (e == PackageInstaller.STATUS_FAILURE_STORAGE) error = Idioma.t("No hay sitio en el móvil para instalarla.", "Not enough space on the phone to install it.");
        else if (e == PackageInstaller.STATUS_FAILURE_ABORTED) error = Idioma.t("Instalación cancelada.", "Installation cancelled.");
        else if (e != PackageInstaller.STATUS_SUCCESS) error = Idioma.t("Android no ha dejado instalarla.", "Android did not allow the installation.");
        Runnable o = oyente;
        if (o != null) o.run();
    }
}
