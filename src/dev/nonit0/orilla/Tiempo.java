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
    static final int ESQUEMA = 3;
    private static final int MAX_BYTES = 2 << 20; // 2 MB límite anti-OOM
    private static final int MAX_SALTOS = 5;
    private static final String USER_AGENT = "Orilla/1.8";

    static boolean caducado(Context c, int s, long caduca) {
        long edad = System.currentTimeMillis() - prefs(c, s).getLong("bajado", 0);
        return edad > caduca || edad < 0 || prefs(c, s).getInt("esquema", 0) != ESQUEMA;
    }

    static SharedPreferences prefs(Context c, int s) { return c.getSharedPreferences(s == 0 ? "orilla" : "sitio" + s, Context.MODE_PRIVATE); }
    static String lugar(Context c, int s) { return prefs(c, s).getString("lugar", "Madrid"); }

    static void guardaLugar(Context c, int s, String nombre, double lat, double lon) {
        String limpio = nombre == null ? "" : nombre.replaceAll("[\\p{Cntrl}]", " ").trim();
        if (limpio.length() > 40) limpio = limpio.substring(0, 40).trim();
        if (limpio.isEmpty()) limpio = "Madrid";
        prefs(c, s).edit().putString("lugar", limpio)
            .putString("lat", dosCifras(lat))
            .putString("lon", dosCifras(lon))
            .remove("datos").remove("aire").remove("bajado").remove("elegida").remove("elegidaEn").remove("fallo").commit();
    }

    private static String dosCifras(double g) { return String.format(Locale.ROOT, "%.2f", g); }
    static boolean esAqui(Context c, int s, double lat, double lon) {
        SharedPreferences p = prefs(c, s);
        return dosCifras(lat).equals(p.getString("lat", "")) && dosCifras(lon).equals(p.getString("lon", ""));
    }

    static String baja(String url) throws IOException {
        URL actual = new URL(url);
        for (int salto = 0; salto <= MAX_SALTOS; salto++) {
            if (!"https".equalsIgnoreCase(actual.getProtocol())) throw new IOException("solo https");
            HttpURLConnection h = (HttpURLConnection) actual.openConnection();
            h.setInstanceFollowRedirects(false);
            h.setRequestProperty("User-Agent", USER_AGENT);
            h.setConnectTimeout(5000); h.setReadTimeout(6000);
            try {
                int code = h.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = h.getHeaderField("Location");
                    if (loc == null || loc.isEmpty()) throw new IOException("redireccion vacia");
                    actual = new URL(actual, loc);
                    continue;
                }
                if (code != 200) throw new IOException("http " + code);
                try (InputStream in = h.getInputStream()) {
                    ByteArrayOutputStream o = new ByteArrayOutputStream();
                    byte[] b = new byte[8192];
                    int total = 0;
                    for (int n; (n = in.read(b)) > 0; ) {
                        total += n;
                        if (total > MAX_BYTES) throw new IOException("respuesta demasiado grande");
                        o.write(b, 0, n);
                    }
                    return o.toString("UTF-8");
                }
            } finally { h.disconnect(); }
        }
        throw new IOException("demasiadas redirecciones");
    }

    /** Baja la previsión y la guarda. Devuelve false si no se ha podido. */
    static boolean actualiza(Context c, int s) {
        SharedPreferences p = prefs(c, s);
        String lat = p.getString("lat", "40.42"), lon = p.getString("lon", "-3.70"), donde = "latitude=" + lat + "&longitude=" + lon;
        try {
            String t = baja("https://api.open-meteo.com/v1/forecast?" + donde
                + "&current=temperature_2m,weather_code,wind_speed_10m,cloud_cover&hourly=temperature_2m,weather_code,apparent_temperature,relative_humidity_2m,"
                + "dew_point_2m,precipitation_probability,precipitation,cloud_cover,wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl,visibility,uv_index"
                + "&daily=sunrise,sunset,temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max,precipitation_sum,wind_speed_10m_max,uv_index_max"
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
            return true;
        } catch (IOException | JSONException e) {
            return false;
        }
    }

    /** Previsión guardada, ya leída. */
    static final class Datos {
        final JSONObject horas, dias, ya, aire;
        final TimeZone zona;
        final JSONArray th, tdia;
        final double lat, lon;
        final long bajado;
        private final int[][] pos;

        private Datos(SharedPreferences p) throws JSONException {
            JSONObject o = new JSONObject(p.getString("datos", ""));
            zona = TimeZone.getTimeZone(o.getString("timezone"));
            horas = o.getJSONObject("hourly"); dias = o.getJSONObject("daily"); ya = o.optJSONObject("current");
            th = horas.getJSONArray("time"); tdia = dias.getJSONArray("time");
            lat = Double.parseDouble(p.getString("lat", "40.42")); lon = Double.parseDouble(p.getString("lon", "-3.70"));
            bajado = p.getLong("bajado", 0);
            JSONObject a = null;
            try { a = new JSONObject(p.getString("aire", "")).getJSONObject("hourly"); } catch (JSONException e) { /* sin aire */ }
            aire = a;
            pos = new int[tdia.length()][];
            for (int d = 0; d < pos.length; d++) {
                // Las horas se buscan por su hora de reloj, así el cambio de hora no descoloca las barras
                int[] r = new int[24];
                java.util.Arrays.fill(r, -1);
                Calendar cal = Calendar.getInstance(zona);
                for (int i = 0; i < th.length(); i++) {
                    long ms = th.getLong(i) * 1000;
                    if (ms < inicio(d) || ms >= inicio(d + 1) || Double.isNaN(v("temperature_2m", i)) || Double.isNaN(v("weather_code", i))) continue;
                    cal.setTimeInMillis(ms);
                    r[cal.get(Calendar.HOUR_OF_DAY)] = i;
                }
                for (int i = 1; i < 24; i++) if (r[i] < 0) r[i] = r[i - 1];
                for (int i = 22; i >= 0; i--) if (r[i] < 0) r[i] = r[i + 1];
                pos[d] = r[0] < 0 ? null : r;
            }
        }
        int cuantos() { return tdia.length(); }
        boolean vale(int d) { return d >= 0 && d < pos.length && pos[d] != null; }
        long inicio(int d) {
            Calendar c = Calendar.getInstance(zona);
            c.setTimeInMillis(tdia.optLong(Math.min(d, tdia.length() - 1)) * 1000);
            if (d >= tdia.length()) c.add(Calendar.DAY_OF_MONTH, 1);
            return c.getTimeInMillis();
        }
        /** Día de la lista al que pertenece un instante, o -1 si la previsión no lo cubre. */
        int dia(long ms) {
            for (int d = 0; d < cuantos(); d++) if (ms >= inicio(d) && ms < inicio(d + 1)) return vale(d) ? d : -1;
            return -1;
        }
        int hora(long ms) { Calendar c = Calendar.getInstance(zona); c.setTimeInMillis(ms); return c.get(Calendar.HOUR_OF_DAY); }
        int minuto(long ms) { Calendar c = Calendar.getInstance(zona); c.setTimeInMillis(ms); return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE); }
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

    static Datos datos(Context c, int s) {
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
        f.reloj = reloj(h, presente ? 0 : minuto % 60, c);
        long momento = presente ? ahora : o.momento(dia, minuto);
        int codigo = (int) o.v("weather_code", i);
        double grados = o.v("temperature_2m", i), sig = o.v("temperature_2m", i + 1);
        double viento = o.v("wind_speed_10m", i);
        if (!Double.isNaN(sig)) grados += (sig - grados) * (minuto % 60) / 60.0;
        if (presente && o.ya != null && Math.abs(ahora - o.ya.optLong("time") * 1000) < HORA) {
            grados = o.ya.optDouble("temperature_2m", grados); codigo = o.ya.optInt("weather_code", codigo);
            viento = o.ya.optDouble("wind_speed_10m", viento);
        }
        e.grados = (int) Math.round(Opciones.temp(c, grados));
        e.viento = Double.isNaN(viento) ? 0f : (float) viento;
        e.cielo = Escena.cieloDe(codigo);
        e.fase = Astro.fase(momento);
        long s = o.sale(dia), q = o.pone(dia);
        momentoDelDia(e, momento, s, q, dia > 0 ? o.pone(dia - 1) : q - 24 * HORA, dia + 1 < o.cuantos() ? o.sale(dia + 1) : s + 24 * HORA);
        f.texto = nombre(codigo, e.momento == Escena.NOCHE);
        if (e.cielo < Escena.CUBIERTO) {
            if (e.momento == Escena.ALBA) f.texto = Idioma.t("Amanece ", "Sunrise ") + reloj(s, o.zona, c);
            if (e.momento == Escena.OCASO) f.texto = Idioma.t("Puesta ", "Sunset ") + reloj(q, o.zona, c);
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
        return String.format(Locale.ROOT, "%d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }
    static String reloj(long ms, TimeZone z, Context ctx) {
        Calendar c = Calendar.getInstance(z);
        c.setTimeInMillis(ms);
        return reloj(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), ctx);
    }
    static String reloj(int h, int m, Context ctx) {
        if (Opciones.es24h(ctx)) return String.format(Locale.ROOT, "%d:%02d", h, m);
        int h12 = h % 12; if (h12 == 0) h12 = 12;
        return String.format(Locale.ROOT, "%d:%02d %s", h12, m, h < 12 ? "AM" : "PM");
    }
    static String horaCorta(int h, Context ctx) {
        if (Opciones.es24h(ctx)) return h + ":00";
        int h12 = h % 12; if (h12 == 0) h12 = 12;
        return h12 + (h < 12 ? "a" : "p");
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
