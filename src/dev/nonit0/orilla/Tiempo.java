package dev.nonit0.orilla;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Datos de cada sitio: lugar, descarga de Open-Meteo y lectura de los datos guardados. */
final class Tiempo {
    static final long MINUTO = 60_000L, HORA = 60 * MINUTO;
    /** Sube cuando la descarga trae campos nuevos, para no usar datos viejos incompletos. */
    static final int ESQUEMA = 4;

    static boolean caducado(Context c, int s, long caduca) {
        long edad = System.currentTimeMillis() - prefs(c, s).getLong("bajado", 0);
        return edad > caduca || edad < 0 || prefs(c, s).getInt("esquema", 0) != ESQUEMA || !prefs(c, s).contains("paraje");
    }

    static SharedPreferences prefs(Context c, int s) { return c.getSharedPreferences(s == 0 ? "orilla" : "sitio" + s, Context.MODE_PRIVATE); }
    /** El nombre que le ha puesto el usuario o, si no, el del sitio. */
    static String lugar(Context c, int s) { return prefs(c, s).getString("apodo", prefs(c, s).getString("lugar", "Madrid")); }
    /** Va aparte del nombre de verdad, que hace falta para saber cómo es el sitio. Vacío, vuelve al de verdad. */
    static void renombra(Context c, int s, String nombre) {
        String n = nombre.replaceAll("\\p{Cntrl}", " ").trim();
        if (n.length() > 40) n = n.substring(0, n.offsetByCodePoints(0, n.codePointCount(0, 40))).trim();
        SharedPreferences.Editor e = prefs(c, s).edit();
        if (n.isEmpty() || n.equals(prefs(c, s).getString("lugar", "Madrid"))) e.remove("apodo"); else e.putString("apodo", n);
        e.commit();
    }

    static void guardaLugar(Context c, int s, String nombre, double lat, double lon) {
        prefs(c, s).edit().putString("lugar", nombre)
            .putString("lat", dosCifras(lat))
            .putString("lon", dosCifras(lon))
            .remove("apodo").remove("datos").remove("paraje").remove("aire").remove("mapa").remove("mapaEn").remove("relieve").remove("bajado").remove("elegida").remove("elegidaEn").commit();
    }

    private static String dosCifras(double g) { return String.format(Locale.ROOT, "%.2f", g); }
    static boolean esAqui(Context c, int s, double lat, double lon) {
        SharedPreferences p = prefs(c, s);
        return dosCifras(lat).equals(p.getString("lat", "")) && dosCifras(lon).equals(p.getString("lon", ""));
    }

    /** Las respuestas de Open-Meteo no llegan a 100 KB. Sin saltos a otras direcciones: nunca los usa. */
    private static final int TOPE = 2 << 20;
    static String baja(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(4000); h.setReadTimeout(4000);
        try {
            if (h.getResponseCode() != 200) throw new IOException("http " + h.getResponseCode());
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) {
                    if (o.size() + n > TOPE) throw new IOException("demasiado grande");
                    o.write(b, 0, n);
                }
                return o.toString("UTF-8");
            }
        } finally { h.disconnect(); }
    }

    /** Baja la previsión y la guarda. Devuelve false si no se ha podido. */
    static boolean actualiza(Context c, int s) {
        SharedPreferences p = prefs(c, s);
        String lat = p.getString("lat", "40.42"), lon = p.getString("lon", "-3.70"), donde = "latitude=" + lat + "&longitude=" + lon;
        try {
            String t = baja("https://api.open-meteo.com/v1/forecast?" + donde
                + "&current=temperature_2m,weather_code,wind_speed_10m&hourly=temperature_2m,weather_code,apparent_temperature,relative_humidity_2m,"
                + "dew_point_2m,precipitation_probability,precipitation,cloud_cover,wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl,visibility,uv_index"
                + "&daily=sunrise,sunset,temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max,precipitation_sum"
                + "&timezone=auto&timeformat=unixtime&past_days=1&forecast_days=8");
            new JSONObject(t).getJSONObject("hourly").getJSONArray("temperature_2m").getDouble(0);
            String aire = null;
            try {
                aire = baja("https://air-quality-api.open-meteo.com/v1/air-quality?" + donde
                    + "&hourly=european_aqi,pm10,pm2_5&timezone=auto&timeformat=unixtime&past_days=1&forecast_days=5");
                new JSONObject(aire).getJSONObject("hourly");
            } catch (IOException | JSONException e) { aire = null; /* sin aire hoy; el resto vale igual */ }
            // Si han cambiado de ciudad mientras bajaba, estos datos ya no valen
            if (!lat.equals(p.getString("lat", "40.42")) || !lon.equals(p.getString("lon", "-3.70"))) return false;
            SharedPreferences.Editor e = p.edit().putString("datos", t).putLong("bajado", System.currentTimeMillis()).putInt("esquema", ESQUEMA);
            if (aire != null) e.putString("aire", aire);
            e.commit();
            if (!p.contains("paraje")) averigua(p, lat, lon);
            return true;
        } catch (IOException | JSONException e) {
            return false;
        }
    }

    // ---------- el paisaje del sitio ----------
    /** El elegido a mano o, si no, el que le pega al sitio. */
    static int paisaje(Context c, int s) { int p = aMano(c, s); return p >= 0 ? p : automatico(c, s); }
    static int automatico(Context c, int s) { return prefs(c, s).getInt("paraje", Paraje.LAGO); }
    /** Elegido en los ajustes, o -1 si es el automático. */
    static int aMano(Context c, int s) { return prefs(c, s).getInt("paisaje", -1); }
    static void ponPaisaje(Context c, int s, int p) { prefs(c, s).edit().putInt("paisaje", p).commit(); }

    /** Mira una vez por sitio cómo es: mar y montañas cerca, habitantes y lluvia. Si algo falla, se intenta en la próxima descarga. */
    private static void averigua(SharedPreferences p, String lat, String lon) {
        double la = Double.parseDouble(lat), lo = Double.parseDouble(lon), ancho = Math.max(.05, Math.cos(Math.toRadians(la)));
        StringBuilder las = new StringBuilder(lat), los = new StringBuilder(lon);
        for (int km : new int[]{3, 7, 12}) for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4, x = lo + km / 111.2 / ancho * Math.sin(a);
            las.append(',').append(String.format(Locale.ROOT, "%.3f", Math.max(-90, Math.min(90, la + km / 111.2 * Math.cos(a)))));
            los.append(',').append(String.format(Locale.ROOT, "%.3f", x > 180 ? x - 360 : x < -180 ? x + 360 : x));
        }
        try {
            JSONArray e = new JSONObject(baja("https://api.open-meteo.com/v1/elevation?latitude=" + las + "&longitude=" + los)).getJSONArray("elevation");
            double[] alturas = new double[e.length()];
            for (int i = 0; i < alturas.length; i++) alturas[i] = e.optDouble(i);
            double gente = habitantes(p.getString("lugar", "Madrid"), la, lo);
            int r = Paraje.de(alturas, gente, Double.NaN);
            if (r != Paraje.COSTA && r != Paraje.CIUDAD) {
                int ano = Calendar.getInstance().get(Calendar.YEAR) - 1;
                JSONArray d = new JSONObject(baja("https://archive-api.open-meteo.com/v1/archive?latitude=" + lat + "&longitude=" + lon
                    + "&start_date=" + ano + "-01-01&end_date=" + ano + "-12-31&daily=precipitation_sum&timezone=UTC")).getJSONObject("daily").getJSONArray("precipitation_sum");
                double mm = 0;
                int dias = 0;
                for (int i = 0; i < d.length(); i++) if (!d.isNull(i)) { mm += d.optDouble(i); dias++; }
                r = Paraje.de(alturas, gente, dias < 300 ? Double.NaN : mm);
            }
            if (lat.equals(p.getString("lat", "40.42")) && lon.equals(p.getString("lon", "-3.70"))) p.edit().putInt("paraje", r).commit();
        } catch (IOException | JSONException e) { /* sigue el de antes */ }
    }
    /** Habitantes del sitio con ese nombre que esté al lado, o NaN. */
    private static double habitantes(String nombre, double la, double lo) throws IOException, JSONException {
        JSONArray r = new JSONObject(baja("https://geocoding-api.open-meteo.com/v1/search?count=10&language=" + Idioma.codigo() + "&name=" + android.net.Uri.encode(nombre))).optJSONArray("results");
        double mejor = Double.NaN;
        for (int i = 0; r != null && i < r.length(); i++) {
            JSONObject x = r.getJSONObject(i);
            double n = x.optDouble("population");
            float[] m = new float[1];
            android.location.Location.distanceBetween(la, lo, x.getDouble("latitude"), x.getDouble("longitude"), m);
            if (m[0] < 20_000 && !(n <= mejor) && !Double.isNaN(n)) mejor = n;
        }
        return mejor;
    }

    /** Previsión guardada, ya leída. */
    static final class Datos {
        final JSONObject horas, dias, ya, aire;
        final TimeZone zona;
        final JSONArray th, tdia;
        final double lat, lon;
        final long bajado;
        private final int[][] pos;
        private final long[] inicios;
        private final Calendar cal;

        private Datos(SharedPreferences p) throws JSONException {
            JSONObject o = new JSONObject(p.getString("datos", ""));
            zona = TimeZone.getTimeZone(o.getString("timezone"));
            cal = Calendar.getInstance(zona);
            horas = o.getJSONObject("hourly"); dias = o.getJSONObject("daily"); ya = o.optJSONObject("current");
            th = horas.getJSONArray("time"); tdia = dias.getJSONArray("time");
            lat = Double.parseDouble(p.getString("lat", "40.42")); lon = Double.parseDouble(p.getString("lon", "-3.70"));
            bajado = p.getLong("bajado", 0);
            JSONObject a = null;
            try { a = new JSONObject(p.getString("aire", "")).getJSONObject("hourly"); } catch (JSONException e) { /* sin aire */ }
            aire = a;
            int nd = tdia.length();
            inicios = new long[nd + 1];
            for (int d = 0; d < nd; d++) inicios[d] = tdia.optLong(d) * 1000L;
            if (nd > 0) {
                cal.setTimeInMillis(inicios[nd - 1]);
                cal.add(Calendar.DAY_OF_MONTH, 1);
                inicios[nd] = cal.getTimeInMillis();
            }
            pos = new int[nd][];
            JSONArray temps = horas.optJSONArray("temperature_2m"), cods = horas.optJSONArray("weather_code");
            int nh = th.length();
            // Una sola pasada por las horas: evita miles de asignaciones de Calendar y bucles anidados
            int d = 0;
            for (int i = 0; i < nh && d < nd; i++) {
                long ms = th.optLong(i) * 1000L;
                while (d < nd && ms >= inicios[d + 1]) d++;
                if (d >= nd || ms < inicios[d]) continue;
                if (temps == null || cods == null || Double.isNaN(temps.optDouble(i)) || Double.isNaN(cods.optDouble(i))) continue;
                if (pos[d] == null) { pos[d] = new int[24]; java.util.Arrays.fill(pos[d], -1); }
                cal.setTimeInMillis(ms);
                pos[d][cal.get(Calendar.HOUR_OF_DAY)] = i;
            }
            for (int j = 0; j < nd; j++) {
                int[] r = pos[j];
                if (r == null) continue;
                for (int i = 1; i < 24; i++) if (r[i] < 0) r[i] = r[i - 1];
                for (int i = 22; i >= 0; i--) if (r[i] < 0) r[i] = r[i + 1];
                if (r[0] < 0) pos[j] = null;
            }
        }
        int cuantos() { return tdia.length(); }
        boolean vale(int d) { return d >= 0 && d < pos.length && pos[d] != null; }
        long inicio(int d) {
            if (inicios.length == 0) return 0;
            return inicios[Math.max(0, Math.min(d, inicios.length - 1))];
        }
        /** Día de la lista al que pertenece un instante, o -1 si la previsión no lo cubre. */
        int dia(long ms) {
            for (int d = 0; d < pos.length; d++) if (ms >= inicios[d] && ms < inicios[d + 1]) return pos[d] != null ? d : -1;
            return -1;
        }
        int hora(long ms) { synchronized (cal) { cal.setTimeInMillis(ms); return cal.get(Calendar.HOUR_OF_DAY); } }
        int minuto(long ms) { synchronized (cal) { cal.setTimeInMillis(ms); return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE); } }
        int pos(int d, int h) { return pos[d][h]; }
        long momento(int d, int min) { return th.optLong(pos[d][min / 60]) * 1000 + min % 60 * MINUTO; }
        /** Dato horario, o NaN si no lo hay. */
        double v(String campo, int i) { JSONArray a = horas.optJSONArray(campo); return a == null ? Double.NaN : a.optDouble(i); }
        double dv(String campo, int d) { JSONArray a = dias.optJSONArray(campo); return a == null ? Double.NaN : a.optDouble(d); }
        double aire(String campo, long ms) {
            if (aire == null) return Double.NaN;
            JSONArray t = aire.optJSONArray("time"), a = aire.optJSONArray(campo);
            if (t == null || a == null || t.length() == 0) return Double.NaN;
            long i = Math.floorDiv(ms / 1000 - t.optLong(0), 3600L);
            return i < 0 || i >= a.length() ? Double.NaN : a.optDouble((int) i);
        }
        long sale(int d) { return (long) dv("sunrise", d) * 1000; }
        long pone(int d) { return (long) dv("sunset", d) * 1000; }
        boolean noche(long ms) {
            int d = dia(ms);
            return d >= 0 && pone(d) > sale(d) && (ms < sale(d) || ms > pone(d));
        }
    }

    // Los datos se guardan siempre en Celsius; solo cambia lo que se enseña
    private static volatile boolean fahrenheit;
    /** Lo elegido en los ajustes o, si no se ha tocado, lo habitual en el país del móvil. */
    static boolean enFahrenheit(Context c) {
        Locale l = Locale.getDefault();
        String mu = l.getUnicodeLocaleType("mu");     // preferencia de temperatura de Android 14
        boolean suyo = mu != null ? mu.startsWith("fahr") : "US PR GU VI AS MP UM LR BS BZ KY PW FM MH".contains(l.getCountry()) && !l.getCountry().isEmpty();
        return fahrenheit = c.getSharedPreferences("sitios", Context.MODE_PRIVATE).getBoolean("fahrenheit", suyo);
    }
    static void ponFahrenheit(Context c, boolean si) {
        c.getSharedPreferences("sitios", Context.MODE_PRIVATE).edit().putBoolean("fahrenheit", si).commit();
        fahrenheit = si;
    }
    static long grados(double celsius) { return Math.round(fahrenheit ? celsius * 1.8 + 32 : celsius); }

    // Lo mismo con el viento y las distancias: se guardan en kilómetros
    private static volatile boolean millas;
    static boolean enMillas(Context c) {
        String p = Locale.getDefault().getCountry();
        boolean suyo = !p.isEmpty() && "US PR GU VI AS MP UM GB LR".contains(p);
        return millas = c.getSharedPreferences("sitios", Context.MODE_PRIVATE).getBoolean("millas", suyo);
    }
    static void ponMillas(Context c, boolean si) {
        c.getSharedPreferences("sitios", Context.MODE_PRIVATE).edit().putBoolean("millas", si).commit();
        millas = si;
    }
    private static double enSuUnidad(double km) { return millas ? km / 1.609344 : km; }
    static String viento(double kmh) { return Math.round(enSuUnidad(kmh)) + (millas ? " mph" : " km/h"); }
    static String racha(double kmh) { return String.valueOf(Math.round(enSuUnidad(kmh))); }
    static String distancia(double km) {
        double v = enSuUnidad(km);
        if (!millas) return v < 1 ? Math.round(v * 1000) + " m" : Math.round(v) + " km";
        return (v < 1 ? String.format(Locale.ROOT, "%.1f", v).replace(".", Idioma.t(",", ".")) : String.valueOf(Math.round(v))) + " mi";
    }
    static String lluvia(double mm) {
        if (Double.isNaN(mm)) return "–";
        if (millas) return String.format(Locale.ROOT, "%.2f", mm / 25.4).replace(".", Idioma.t(",", ".")) + " in";
        String s = mm < 10 ? String.format(Locale.ROOT, "%.1f", mm) : String.valueOf(Math.round(mm));
        return s.replace(".", Idioma.t(",", ".")) + " mm";
    }

    // ---------- mapa de lluvia (rejilla 7×7 de Open-Meteo) ----------
    static final class MapaDatos {
        final float[] relieve;
        final float[][] mm;
        final float[][] prob;
        final long[] horas;
        final long bajado;
        final TimeZone zona;
        MapaDatos(float[] r, float[][] m, float[][] p, long[] h, long b, TimeZone z) {
            relieve = r; mm = m; prob = p; horas = h; bajado = b; zona = z;
        }
    }
    static boolean mapaCaducado(Context c, int s) {
        SharedPreferences p = prefs(c, s);
        long edad = System.currentTimeMillis() - p.getLong("mapaEn", 0);
        return !p.contains("mapa") || edad < 0 || edad > 20 * MINUTO;
    }
    /** Baja la rejilla de lluvia (12 h, 7×7 puntos) y el relieve (una vez por sitio). Solo usa Open-Meteo por HTTPS. */
    static boolean bajaMapa(Context c, int s) {
        SharedPreferences p = prefs(c, s);
        String latS = p.getString("lat", "40.42"), lonS = p.getString("lon", "-3.70");
        double la, lo;
        try { la = Double.parseDouble(latS); lo = Double.parseDouble(lonS); } catch (NumberFormatException e) { return false; }
        double dLat = Mapa.RADIO_KM / 111.2 / ((Mapa.N - 1) / 2.0);
        double dLon = dLat / Math.max(.2, Math.cos(Math.toRadians(la)));
        StringBuilder las = new StringBuilder(), los = new StringBuilder();
        int mitad = Mapa.N / 2;
        for (int y = 0; y < Mapa.N; y++) for (int x = 0; x < Mapa.N; x++) {
            double pla = Math.max(-90, Math.min(90, la + (mitad - y) * dLat));
            double plo = lo + (x - mitad) * dLon;
            if (plo > 180) plo -= 360; else if (plo < -180) plo += 360;
            if (las.length() > 0) { las.append(','); los.append(','); }
            las.append(String.format(Locale.ROOT, "%.2f", pla));
            los.append(String.format(Locale.ROOT, "%.2f", plo));
        }
        try {
            String t = baja("https://api.open-meteo.com/v1/forecast?latitude=" + las + "&longitude=" + los
                + "&hourly=precipitation,precipitation_probability&forecast_hours=" + Mapa.HORAS + "&timeformat=unixtime");
            JSONArray arr = new JSONArray(t);
            if (arr.length() != Mapa.PUNTOS) return false;
            String rel = p.getString("relieve", null);
            if (rel == null) {
                try {
                    String r = baja("https://api.open-meteo.com/v1/elevation?latitude=" + las + "&longitude=" + los);
                    if (new JSONObject(r).getJSONArray("elevation").length() == Mapa.PUNTOS) rel = r;
                } catch (IOException | JSONException e) { /* el mapa funciona sin relieve */ }
            }
            if (!latS.equals(p.getString("lat", "40.42")) || !lonS.equals(p.getString("lon", "-3.70"))) return false;
            SharedPreferences.Editor e = p.edit().putString("mapa", t).putLong("mapaEn", System.currentTimeMillis());
            if (rel != null) e.putString("relieve", rel);
            e.commit();
            return true;
        } catch (IOException | JSONException e) {
            return false;
        }
    }
    static MapaDatos mapa(Context c, int s) {
        SharedPreferences p = prefs(c, s);
        String raw = p.getString("mapa", null);
        if (raw == null) return null;
        try {
            JSONArray arr = new JSONArray(raw);
            if (arr.length() != Mapa.PUNTOS) return null;
            float[][] mm = new float[Mapa.HORAS][Mapa.PUNTOS];
            float[][] prob = new float[Mapa.HORAS][Mapa.PUNTOS];
            long[] horas = new long[Mapa.HORAS];
            JSONArray th = arr.getJSONObject(0).getJSONObject("hourly").getJSONArray("time");
            int nh = Math.min(Mapa.HORAS, th.length());
            for (int h = 0; h < nh; h++) horas[h] = th.optLong(h) * 1000L;
            for (int i = 0; i < Mapa.PUNTOS; i++) {
                JSONObject ho = arr.getJSONObject(i).getJSONObject("hourly");
                JSONArray am = ho.optJSONArray("precipitation"), ap = ho.optJSONArray("precipitation_probability");
                for (int h = 0; h < nh; h++) {
                    double vm = am == null ? 0 : am.optDouble(h, 0);
                    double vp = ap == null ? 0 : ap.optDouble(h, 0);
                    mm[h][i] = Double.isNaN(vm) ? 0f : (float) vm;
                    prob[h][i] = Double.isNaN(vp) ? 0f : (float) vp;
                }
            }
            float[] rel = null;
            String rawR = p.getString("relieve", null);
            if (rawR != null) {
                try {
                    JSONArray ea = new JSONObject(rawR).getJSONArray("elevation");
                    if (ea.length() == Mapa.PUNTOS) {
                        rel = new float[Mapa.PUNTOS];
                        for (int i = 0; i < Mapa.PUNTOS; i++) {
                            double a = ea.optDouble(i, 0);
                            rel[i] = Double.isNaN(a) ? 0f : (float) a;
                        }
                    }
                } catch (JSONException e) { /* sin relieve */ }
            }
            TimeZone z = TimeZone.getDefault();
            String rawD = p.getString("datos", null);
            if (rawD != null) {
                try { z = TimeZone.getTimeZone(new JSONObject(rawD).getString("timezone")); } catch (JSONException e) { /* zona local */ }
            }
            return new MapaDatos(rel, mm, prob, horas, p.getLong("mapaEn", 0), z);
        } catch (JSONException | RuntimeException e) {
            return null;
        }
    }

    // Y con las horas: todas las que se enseñan salen de aquí
    private static volatile boolean doce;
    /** Lo elegido en los ajustes o, si no se ha tocado, lo que tenga puesto el móvil. */
    static boolean en24(Context c) {
        boolean si = c.getSharedPreferences("sitios", Context.MODE_PRIVATE).getBoolean("en24", android.text.format.DateFormat.is24HourFormat(c));
        doce = !si;
        return si;
    }
    static boolean horaElegida(Context c) { return c.getSharedPreferences("sitios", Context.MODE_PRIVATE).contains("en24"); }
    static void pon24(Context c, boolean si) {
        c.getSharedPreferences("sitios", Context.MODE_PRIVATE).edit().putBoolean("en24", si).commit();
        doce = !si;
    }
    /** «17:05» o «5:05 pm», con espacio duro para que no se parta. */
    static String hora(int h, int m) {
        return doce ? String.format(Locale.ROOT, "%d:%02d\u00a0%s", (h + 11) % 12 + 1, m, h % 24 < 12 ? "am" : "pm") : String.format(Locale.ROOT, "%d:%02d", h, m);
    }
    /** Hora en punto: «17:00» o «5 pm». */
    static String hora(int h) { return doce ? (h + 11) % 12 + 1 + (h % 24 < 12 ? "\u00a0am" : "\u00a0pm") : h + ":00"; }

    static Datos datos(Context c, int s) {
        en24(c);
        enFahrenheit(c);
        enMillas(c);
        try { return new Datos(prefs(c, s)); } catch (JSONException | RuntimeException e) { return null; }
    }

    /** Lo que se enseña en un momento dado. */
    static final class Foto {
        final Escena.Estado estado = new Escena.Estado();
        String lugar = "", texto = "", reloj = "";
    }

    /** La pantalla para añadir un sitio, con la luz del que se estaba viendo. */
    static Foto fotoMas(Escena.Estado luz) {
        Foto f = new Foto();
        f.texto = Idioma.t("Añadir un sitio", "Add a place");
        f.estado.cielo = luz.cielo; f.estado.momento = luz.momento;
        f.estado.hayDatos = false; f.estado.esqueleto = true;
        return f;
    }

    /** Para el widget: ahora, o la hora que se haya tocado hace menos de un minuto. */
    static Foto foto(Context c, int s, long ahora) {
        Datos d = datos(c, s);
        return foto(c, s, d, d == null ? 0 : d.dia(ahora), elegida(c, s, ahora), ahora);
    }
    /** Minuto del día elegido tocando una barra del widget, o -1. */
    static int elegida(Context c, int s, long ahora) {
        SharedPreferences p = prefs(c, s);
        long hace = ahora - p.getLong("elegidaEn", 0);
        return p.contains("elegida") && hace >= 0 && hace < MINUTO ? p.getInt("elegida", 0) * 60 : -1;
    }

    /** Paisaje de un día y un minuto; minuto -1 es el presente. */
    static Foto foto(Context c, int sitio, Datos o, int dia, int minuto, long ahora) {
        Foto f = new Foto();
        f.lugar = lugar(c, sitio);
        Escena.Estado e = f.estado;
        e.paisaje = paisaje(c, sitio);
        double lat = o != null ? o.lat : 40.42;
        if (o == null) { try { lat = Double.parseDouble(prefs(c, sitio).getString("lat", "40.42")); } catch (NumberFormatException ex) { /* Madrid */ } }
        e.tropical = Math.abs(lat) < 30;
        if (o == null || !o.vale(dia)) {
            // Sin datos: paisaje según el reloj del móvil y aviso
            e.hayDatos = false;
            int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
            e.hora = h;
            e.momento = h < 7 || h > 20 ? Escena.NOCHE : h < 12 ? Escena.MANANA : Escena.DIA;
            f.texto = prefs(c, sitio).getBoolean("fallo", false) ? Idioma.t("Sin conexión. Toca para reintentar", "Offline. Tap to try again") : Idioma.t("Buscando el tiempo…", "Getting the weather…");
            return f;
        }
        boolean hoy = dia == o.dia(ahora), presente = minuto < 0;
        if (presente) minuto = o.minuto(ahora);
        int h = minuto / 60, i = o.pos(dia, h);
        e.temps = new float[24]; e.moja = new boolean[24];
        for (int k = 0; k < 24; k++) {
            e.temps[k] = (float) o.v("temperature_2m", o.pos(dia, k));
            e.moja[k] = o.v("weather_code", o.pos(dia, k)) >= 51;
        }
        e.hora = h;
        e.ahora = hoy ? o.hora(ahora) : -1;
        f.reloj = hora(h, presente ? 0 : minuto % 60);
        long momento = presente ? ahora : o.momento(dia, minuto);
        int codigo = (int) o.v("weather_code", i);
        double grados = o.v("temperature_2m", i), sig = o.v("temperature_2m", i + 1);
        double viento = o.v("wind_speed_10m", i);
        if (!Double.isNaN(sig)) grados += (sig - grados) * (minuto % 60) / 60.0;
        if (presente && o.ya != null && Math.abs(ahora - o.ya.optLong("time") * 1000) < HORA) {
            grados = o.ya.optDouble("temperature_2m", grados); codigo = o.ya.optInt("weather_code", codigo);
            viento = o.ya.optDouble("wind_speed_10m", viento);
        }
        e.grados = (int) grados(grados);
        e.viento = Double.isNaN(viento) ? 0f : (float) viento;
        e.cielo = Escena.cieloDe(codigo);
        e.fase = Astro.fase(momento);
        long s = o.sale(dia), q = o.pone(dia);
        momentoDelDia(e, momento, s, q, dia > 0 ? o.pone(dia - 1) : q - 24 * HORA, dia + 1 < o.cuantos() ? o.sale(dia + 1) : s + 24 * HORA);
        f.texto = nombre(codigo, e.momento == Escena.NOCHE);
        if (e.cielo < Escena.CUBIERTO) {
            if (e.momento == Escena.ALBA) f.texto = Idioma.t("Amanece ", "Sunrise ") + reloj(s, o.zona);
            if (e.momento == Escena.OCASO) f.texto = Idioma.t("Puesta ", "Sunset ") + reloj(q, o.zona);
        }
        if (!hoy) { String d = fecha(momento, o.zona, true); f.texto = d.substring(0, 1).toUpperCase(Locale.ROOT) + d.substring(1) + ". " + f.texto; }
        if (ahora - o.bajado > 3 * HORA) {
            long hace = (ahora - o.bajado) / HORA;
            f.texto += Idioma.t(" · datos de hace ", " · data age: ") + (hace < 48 ? hace + " h" : hace / 24 + Idioma.t(" días", " days"));
        }
        return f;
    }

    static void momentoDelDia(Escena.Estado e, long m, long sale, long pone, long poneAyer, long saleManana) {
        // En latitudes extremas puede no haber alba ni ocaso; Open-Meteo da entonces horas iguales o a cero
        if (pone <= sale) { e.momento = Escena.DIA; e.recorrido = .5f; return; }
        long margen = 40 * MINUTO;
        if (m < sale - margen) { e.momento = Escena.NOCHE; e.recorrido = parte(m, poneAyer, sale); }
        else if (m > pone + margen) { e.momento = Escena.NOCHE; e.recorrido = parte(m, pone, saleManana); }
        else {
            e.recorrido = parte(m, sale, pone);
            if (m < sale + margen) e.momento = Escena.ALBA;
            else if (m > pone - margen) e.momento = Escena.OCASO;
            else e.momento = e.recorrido < .33f ? Escena.MANANA : Escena.DIA;
        }
    }
    static float parte(long m, long a, long b) { return Math.max(0, Math.min(1, (m - a) / (float) Math.max(1, b - a))); }

    static String reloj(long ms, TimeZone z) {
        Calendar c = Calendar.getInstance(z);
        c.setTimeInMillis(ms);
        return hora(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    /** «jueves 24» o «jue 24». */
    static String fecha(long ms, TimeZone z, boolean largo) {
        Calendar c = Calendar.getInstance(z);
        c.setTimeInMillis(ms);
        String n = new String[]{Idioma.t("domingo", "Sunday"), Idioma.t("lunes", "Monday"), Idioma.t("martes", "Tuesday"), Idioma.t("miércoles", "Wednesday"), Idioma.t("jueves", "Thursday"), Idioma.t("viernes", "Friday"), Idioma.t("sábado", "Saturday")}[c.get(Calendar.DAY_OF_WEEK) - 1];
        return (largo ? n : n.substring(0, 3)) + " " + c.get(Calendar.DAY_OF_MONTH);
    }

    static String nombre(int c, boolean noche) {
        switch (c) {
            case 0: return noche ? Idioma.t("Noche despejada", "Clear night") : Idioma.t("Despejado", "Clear");
            case 1: return Idioma.t("Casi despejado", "Mostly clear");
            case 2: return Idioma.t("Nubes y claros", "Partly cloudy");
            case 3: return Idioma.t("Nublado", "Cloudy");
            case 45: return Idioma.t("Niebla", "Fog");
            case 48: return Idioma.t("Niebla helada", "Freezing fog");
            case 51: case 53: case 55: return Idioma.t("Llovizna", "Drizzle");
            case 56: case 57: case 66: case 67: return Idioma.t("Lluvia helada", "Freezing rain");
            case 61: return Idioma.t("Lluvia débil", "Light rain");
            case 63: return Idioma.t("Lluvia", "Rain");
            case 65: return Idioma.t("Lluvia fuerte", "Heavy rain");
            case 71: return Idioma.t("Nieve débil", "Light snow");
            case 73: case 77: return Idioma.t("Nieve", "Snow");
            case 75: return Idioma.t("Nieve fuerte", "Heavy snow");
            case 80: case 81: return Idioma.t("Chubascos", "Showers");
            case 82: return Idioma.t("Chubascos fuertes", "Heavy showers");
            case 85: case 86: return Idioma.t("Chubascos de nieve", "Snow showers");
            case 95: return Idioma.t("Tormenta", "Storm");
            case 96: case 99: return Idioma.t("Tormenta con granizo", "Storm with hail");
            default: return "";
        }
    }
}
