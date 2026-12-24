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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Versiones nuevas: mira la última publicada en GitHub y la instala. Desde Android 12, y con el permiso
 * «Instalar apps desconocidas», no hace falta confirmar. Android solo acepta un APK firmado con la misma clave.
 */
public class Version extends BroadcastReceiver {
    static final String REPO = "https://github.com/Nonit0/orilla/releases";
    private static final Pattern ETIQUETA = Pattern.compile("^https://github\\.com/Nonit0/orilla/releases/tag/v(\\d+(?:\\.\\d+){0,4})$");
    private static final int TOPE = 30 << 20;
    private static final int MAX_SALTOS = 5;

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
        if (a == null || b == null) return 0;
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            long vx = 0, vy = 0;
            try { if (i < x.length) vx = Long.parseLong(x[i]); } catch (NumberFormatException e) { return 0; }
            try { if (i < y.length) vy = Long.parseLong(y[i]); } catch (NumberFormatException e) { return 0; }
            int d = Long.compare(vx, vy);
            if (d != 0) return d;
        }
        return 0;
    }

    static boolean puedeSola() { return Build.VERSION.SDK_INT >= 31; }
    static boolean permiso(Context c) { return c.getPackageManager().canRequestPackageInstalls(); }
    static boolean quiereSola(Context c) { return puedeSola() && prefs(c).getBoolean("sola", false); }
    static boolean sola(Context c) { return quiereSola(c) && permiso(c); }

    /** Versión de la que ya se ha dicho «Ahora no» desde que se abrió la app. */
    static volatile String pospuesta;
    /** Si al abrir la app hay que sacar la ventana. Si se va a instalar sola, no hace falta molestar. */
    static boolean avisa(Context c) {
        String v = nueva(c);
        if (v == null || v.equals(pospuesta) || v.equals(prefs(c).getString("callada", ""))) return false;
        return !sola(c) || v.equals(prefs(c).getString("fallida", ""));
    }
    static void calla(Context c) { prefs(c).edit().putString("callada", nueva(c)).commit(); }

    /** Al abrir la app se mira como mucho una vez por hora, si el usuario lo permite. */
    static boolean tocaMirar(Context c) {
        if (!Opciones.buscaVersion(c)) return false;
        long hace = System.currentTimeMillis() - prefs(c).getLong("mirado", 0);
        return hace < 0 || hace > Tiempo.HORA;
    }

    /** Pregunta a GitHub cuál es la última versión. Usa la redirección de la web, que no tiene el límite por IP de la API. */
    static boolean mira(Context c) {
        try {
            HttpURLConnection h = (HttpURLConnection) new URL(REPO + "/latest").openConnection();
            h.setInstanceFollowRedirects(false);
            h.setRequestMethod("HEAD");
            h.setRequestProperty("User-Agent", "Orilla/1.8");
            h.setConnectTimeout(6000); h.setReadTimeout(6000);
            try {
                int code = h.getResponseCode();
                if (code != 301 && code != 302 && code != 303 && code != 307 && code != 308) return false;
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
            int flagsFirma = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
            PackageInfo i = pm.getPackageArchiveInfo(f.getPath(), flagsFirma);
            try {
                PackageInfo miaInfo = pm.getPackageInfo(c.getPackageName(), flagsFirma);
                long vNueva = i == null ? -1 : (Build.VERSION.SDK_INT >= 28 ? i.getLongVersionCode() : i.versionCode);
                long vMia = Build.VERSION.SDK_INT >= 28 ? miaInfo.getLongVersionCode() : miaInfo.versionCode;
                if (i == null || !c.getPackageName().equals(i.packageName) || vNueva <= vMia)
                    throw new IOException("el archivo no es una versión más nueva");
                if (!mismaFirma(i, miaInfo))
                    throw new IOException("firma distinta");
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

    private static boolean mismaFirma(PackageInfo a, PackageInfo b) {
        if (Build.VERSION.SDK_INT >= 28) {
            if (a.signingInfo == null || b.signingInfo == null) return false;
            android.content.pm.Signature[] sa = a.signingInfo.hasMultipleSigners() ? a.signingInfo.getApkContentsSigners() : a.signingInfo.getSigningCertificateHistory();
            android.content.pm.Signature[] sb = b.signingInfo.hasMultipleSigners() ? b.signingInfo.getApkContentsSigners() : b.signingInfo.getSigningCertificateHistory();
            if (sa == null || sb == null || sa.length == 0 || sb.length == 0 || sa.length != sb.length) return false;
            for (android.content.pm.Signature x : sa) {
                boolean ok = false;
                for (android.content.pm.Signature y : sb) if (x.equals(y)) { ok = true; break; }
                if (!ok) return false;
            }
            return true;
        }
        if (a.signatures == null || b.signatures == null || a.signatures.length == 0 || a.signatures.length != b.signatures.length) return false;
        for (int k = 0; k < a.signatures.length; k++) if (!a.signatures[k].equals(b.signatures[k])) return false;
        return true;
    }

    private static boolean hostPermitido(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(java.util.Locale.ROOT);
        return h.equals("github.com") || h.endsWith(".github.com") || h.endsWith(".githubusercontent.com");
    }

    private static void baja(String url, File f) throws IOException {
        URL actual = new URL(url);
        for (int salto = 0; salto <= MAX_SALTOS; salto++) {
            if (!"https".equalsIgnoreCase(actual.getProtocol()) || !hostPermitido(actual.getHost()))
                throw new IOException("origen no permitido");
            HttpURLConnection h = (HttpURLConnection) actual.openConnection();
            h.setInstanceFollowRedirects(false);
            h.setRequestProperty("User-Agent", "Orilla/1.8");
            h.setConnectTimeout(8000); h.setReadTimeout(15000);
            try {
                int code = h.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = h.getHeaderField("Location");
                    if (loc == null || loc.isEmpty()) throw new IOException("redireccion vacia");
                    actual = new URL(actual, loc);
                    continue;
                }
                if (code != 200) throw new IOException("http " + code);
                try (InputStream in = h.getInputStream(); OutputStream o = new FileOutputStream(f)) { copia(in, o); }
                return;
            } finally { h.disconnect(); }
        }
        throw new IOException("demasiadas redirecciones");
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
        String acc = i == null ? null : i.getAction();
        // Al cambiar el idioma del móvil, los widgets se repintan en el nuevo
        if (Intent.ACTION_LOCALE_CHANGED.equals(acc)) { Widget.aparte(this, c, false); return; }
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(acc)) {
            Tarea.programaVersion(c);
            Widget.aparte(this, c, true);
            return;
        }
        if (i == null || !i.hasExtra(PackageInstaller.EXTRA_STATUS)) return;
        int e = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        instalando = false;
        error = "";
        // Si no ha podido instalarse sola (o la han rechazado), esa versión no se vuelve a intentar: queda el botón
        if (e != PackageInstaller.STATUS_SUCCESS && !i.getBooleanExtra("aMano", false))
            prefs(c).edit().putString("fallida", i.getStringExtra("version")).commit();
        if (e == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent pide = Build.VERSION.SDK_INT >= 33 ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class) : i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (i.getBooleanExtra("aMano", false) && delante > 0 && pide != null) {
                try { c.startActivity(pide.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (RuntimeException x) { error = Idioma.t("No se pudo abrir el instalador.", "Could not open the installer."); }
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
