package dev.nonit0.orilla;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Datos de cada sitio: lugar, descarga segura (solo HTTPS con lista blanca de hosts),
 * proveedor elegible (Open-Meteo por defecto o MET Norway con caché HTTP 304),
 * caché independiente de calidad del aire (2 h), lluvia cada 15 min, datos marinos en costa (3 h)
 * y mapa de lluvia regional (Open-Meteo con viento + radar real RainViewer opcional bajo demanda).
 */
final class Tiempo {
    static final long MINUTO = 60_000L, HORA = 60 * MINUTO;
    /** Sube cuando la descarga trae campos nuevos, para no usar datos viejos incompletos. */
    static final int ESQUEMA = 5;

    /** Proveedor principal elegido en Ajustes (solo uno activo a la vez). */
    static final int PROV_OPEN_METEO = 0, PROV_MET_NO = 1;

    private static final String USER_AGENT = "Orilla/2.3 (+https://github.com/Nonit0/orilla)";
    private static final String[] HOSTS_OK = {
        "api.open-meteo.com",
        "air-quality-api.open-meteo.com",
        "geocoding-api.open-meteo.com",
        "archive-api.open-meteo.com",
        "marine-api.open-meteo.com",
        "api.met.no",
        "api.rainviewer.com",
        "tilecache.rainviewer.com",
        "server.arcgisonline.com"
    };

    private static final LruCache<String, TileBase> CACHE_BASE = new LruCache<String, TileBase>(84) {
        @Override protected int sizeOf(String k, TileBase v) { return 1; }
    };
    private static final LruCache<String, Bitmap> CACHE_TILES = new LruCache<String, Bitmap>(128) {
        @Override protected int sizeOf(String k, Bitmap v) { return 1; }
    };
    private static final Object RADAR_LOCK = new Object();
    private static long radarMetaEn = 0;
    private static String radarHost = "https://tilecache.rainviewer.com";
    private static final List<String> RADAR_PATHS = new ArrayList<>();
    private static final List<Long> RADAR_TIMES = new ArrayList<>();

    static boolean caducado(Context c, int s, long caduca) {
        SharedPreferences p = prefs(c, s);
        long edad = System.currentTimeMillis() - p.getLong("bajado", 0);
        return edad > caduca || edad < 0 || p.getInt("esquema", 0) != ESQUEMA
            || p.getInt("provUsado", PROV_OPEN_METEO) != proveedor(c)
            || !p.contains("paraje");
    }

    static SharedPreferences prefs(Context c, int s) { return c.getSharedPreferences(s == 0 ? "orilla" : "sitio" + s, Context.MODE_PRIVATE); }
    static SharedPreferences global(Context c) { return c.getSharedPreferences("sitios", Context.MODE_PRIVATE); }

    // ---------- preferencias de APIs (nunca dos proveedores a la vez) ----------
    static int proveedor(Context c) { return global(c).getInt("proveedor", PROV_OPEN_METEO); }
    static void ponProveedor(Context c, int p) {
        global(c).edit().putInt("proveedor", p == PROV_MET_NO ? PROV_MET_NO : PROV_OPEN_METEO).commit();
        for (int s : Sitio.todos(c)) prefs(c, s).edit().remove("bajado").remove("metMod").apply();
    }
    static boolean usarRadarReal(Context c) { return global(c).getBoolean("radarReal", true); }
    static void ponUsarRadarReal(Context c, boolean si) { global(c).edit().putBoolean("radarReal", si).commit(); }
    static boolean usarMar(Context c) { return global(c).getBoolean("usarMar", true); }
    static void ponUsarMar(Context c, boolean si) { global(c).edit().putBoolean("usarMar", si).commit(); }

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
            .remove("apodo").remove("datos").remove("paraje").remove("aire").remove("aireEn")
            .remove("mar").remove("marEn").remove("metMod").remove("tz")
            .remove("mapa").remove("mapaEn").remove("mapaRadio").remove("relieve").remove("relieve_50").remove("relieve_55").remove("relieve_100").remove("relieve_200").remove("bajado")
            .remove("elegida").remove("elegidaEn").commit();
    }

    private static String dosCifras(double g) { return String.format(Locale.ROOT, "%.2f", g); }
    static boolean esAqui(Context c, int s, double lat, double lon) {
        SharedPreferences p = prefs(c, s);
        return dosCifras(lat).equals(p.getString("lat", "")) && dosCifras(lon).equals(p.getString("lon", ""));
    }

    // ---------- red endurecida (solo HTTPS + lista blanca estricta) ----------
    private static final int TOPE = 2 << 20;

    private static boolean esHostPermitido(URL u) {
        if (!"https".equals(u.getProtocol())) return false;
        String host = u.getHost().toLowerCase(Locale.ROOT);
        for (String ok : HOSTS_OK) if (ok.equals(host)) return true;
        return false;
    }

    private static final class Respuesta {
        final int codigo;
        final String texto;
        final String lastMod;
        Respuesta(int c, String t, String lm) { codigo = c; texto = t; lastMod = lm; }
    }

    private static Respuesta bajaHttp(String url, String ifModSince) throws IOException {
        URL u = new URL(url);
        if (!esHostPermitido(u)) throw new IOException("host no permitido");
        HttpURLConnection h = (HttpURLConnection) u.openConnection();
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(4500); h.setReadTimeout(5500);
        h.setRequestProperty("User-Agent", USER_AGENT);
        if (ifModSince != null && !ifModSince.isEmpty()) h.setRequestProperty("If-Modified-Since", ifModSince);
        try {
            int code = h.getResponseCode();
            if (code == 304) return new Respuesta(304, null, h.getHeaderField("Last-Modified"));
            if (code != 200 && code != 203) throw new IOException("http " + code);
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) {
                    if (o.size() + n > TOPE) throw new IOException("demasiado grande");
                    o.write(b, 0, n);
                }
                return new Respuesta(200, o.toString("UTF-8"), h.getHeaderField("Last-Modified"));
            }
        } finally { h.disconnect(); }
    }

    private static byte[] bajaBytes(String url) throws IOException {
        URL u = new URL(url);
        if (!esHostPermitido(u)) throw new IOException("host no permitido");
        HttpURLConnection h = (HttpURLConnection) u.openConnection();
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(6000); h.setReadTimeout(8000);
        h.setRequestProperty("User-Agent", USER_AGENT);
        try {
            if (h.getResponseCode() != 200) throw new IOException("http " + h.getResponseCode());
            try (InputStream in = h.getInputStream()) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) {
                    if (o.size() + n > TOPE) throw new IOException("demasiado grande");
                    o.write(b, 0, n);
                }
                return o.toByteArray();
            }
        } finally { h.disconnect(); }
    }

    static String baja(String url) throws IOException {
        return bajaHttp(url, null).texto;
    }

    /** Baja la previsión del proveedor elegido y la guarda. Caché de aire cada 2 h para ahorrar batería. */
    static boolean actualiza(Context c, int s) {
        SharedPreferences p = prefs(c, s);
        String lat = p.getString("lat", "40.42"), lon = p.getString("lon", "-3.70");
        int prov = proveedor(c);
        try {
            String t;
            String metModNuevo = null;
            if (prov == PROV_MET_NO) {
                String mod = p.contains("datos") && p.getInt("provUsado", -1) == PROV_MET_NO && p.getInt("esquema", 0) == ESQUEMA
                    ? p.getString("metMod", null) : null;
                Respuesta r = bajaHttp("https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=" + lat + "&lon=" + lon, mod);
                if (r.codigo == 304 && p.contains("datos")) {
                    // Sin cambios en MET Norway: ahorra 100 % de descarga y parseo
                    p.edit().putLong("bajado", System.currentTimeMillis()).putInt("esquema", ESQUEMA).putInt("provUsado", PROV_MET_NO).commit();
                    return true;
                }
                t = convierteMetNo(r.texto, Double.parseDouble(lat), Double.parseDouble(lon), p.getString("tz", null));
                metModNuevo = r.lastMod;
            } else {
                String donde = "latitude=" + lat + "&longitude=" + lon;
                t = baja("https://api.open-meteo.com/v1/forecast?" + donde
                    + "&current=temperature_2m,weather_code,wind_speed_10m"
                    + "&hourly=temperature_2m,weather_code,apparent_temperature,relative_humidity_2m,"
                    + "dew_point_2m,precipitation_probability,precipitation,cloud_cover,wind_speed_10m,wind_direction_10m,wind_gusts_10m,pressure_msl,visibility,uv_index"
                    + "&minutely_15=precipitation&forecast_minutely_15=8"
                    + "&daily=sunrise,sunset,temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max,precipitation_sum,wind_speed_10m_max,uv_index_max"
                    + "&timezone=auto&timeformat=unixtime&past_days=1&forecast_days=8");
            }
            JSONObject root = new JSONObject(t);
            root.getJSONObject("hourly").getJSONArray("temperature_2m").getDouble(0);
            String tz = root.optString("timezone", "");

            // Calidad del aire cacheada cada 2 horas (ahorra ~50 % de peticiones HTTPS recurrentes)
            String aire = null;
            long ahora = System.currentTimeMillis();
            long edadAire = ahora - p.getLong("aireEn", 0);
            if (!p.contains("aire") || edadAire < 0 || edadAire > 2 * HORA) {
                try {
                    aire = baja("https://air-quality-api.open-meteo.com/v1/air-quality?latitude=" + lat + "&longitude=" + lon
                        + "&hourly=european_aqi,pm10,pm2_5&timezone=auto&timeformat=unixtime&past_days=1&forecast_days=5");
                    new JSONObject(aire).getJSONObject("hourly");
                } catch (IOException | JSONException e) { aire = null; }
            }
            // Si han cambiado de ciudad mientras bajaba, estos datos ya no valen
            if (!lat.equals(p.getString("lat", "40.42")) || !lon.equals(p.getString("lon", "-3.70"))) return false;
            SharedPreferences.Editor e = p.edit()
                .putString("datos", t)
                .putLong("bajado", ahora)
                .putInt("esquema", ESQUEMA)
                .putInt("provUsado", prov);
            if (!tz.isEmpty()) e.putString("tz", tz);
            if (metModNuevo != null) e.putString("metMod", metModNuevo);
            if (aire != null) e.putString("aire", aire).putLong("aireEn", ahora);
            e.commit();
            if (!p.contains("paraje")) averigua(p, lat, lon);
            return true;
        } catch (IOException | JSONException | RuntimeException e) {
            return false;
        }
    }

    /** Convierte la respuesta de MET Norway Locationforecast 2.0 al esquema JSON interno de Orilla. */
    private static String convierteMetNo(String raw, double lat, double lon, String tzGuardada) throws JSONException {
        JSONObject src = new JSONObject(raw);
        JSONArray ts = src.getJSONObject("properties").getJSONArray("timeseries");
        if (ts.length() == 0) throw new JSONException("timeseries vacio");

        String tzId = tzGuardada;
        if (tzId == null || tzId.isEmpty()) {
            int offH = (int) Math.round(lon / 15.0);
            tzId = "GMT" + (offH >= 0 ? "+" : "") + offH;
        }
        TimeZone tz = TimeZone.getTimeZone(tzId);
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));

        long[] tMs = new long[ts.length()];
        double[] temp = new double[ts.length()], hum = new double[ts.length()], wind = new double[ts.length()],
            wdir = new double[ts.length()], gust = new double[ts.length()], pres = new double[ts.length()],
            cloud = new double[ts.length()], mm = new double[ts.length()], uv = new double[ts.length()];
        int[] wmo = new int[ts.length()];

        for (int i = 0; i < ts.length(); i++) {
            JSONObject item = ts.getJSONObject(i);
            try { tMs[i] = iso.parse(item.getString("time")).getTime(); }
            catch (Exception ex) { tMs[i] = i == 0 ? System.currentTimeMillis() : tMs[i - 1] + HORA; }
            JSONObject data = item.getJSONObject("data");
            JSONObject det = data.getJSONObject("instant").getJSONObject("details");
            temp[i] = det.optDouble("air_temperature", Double.NaN);
            hum[i] = det.optDouble("relative_humidity", Double.NaN);
            double ws = det.optDouble("wind_speed", Double.NaN);
            wind[i] = Double.isNaN(ws) ? Double.NaN : ws * 3.6;
            double wg = det.optDouble("wind_speed_of_gust", Double.NaN);
            gust[i] = Double.isNaN(wg) ? (Double.isNaN(wind[i]) ? Double.NaN : wind[i] * 1.45) : wg * 3.6;
            wdir[i] = det.optDouble("wind_from_direction", 0.0);
            pres[i] = det.optDouble("air_pressure_at_sea_level", Double.NaN);
            cloud[i] = det.optDouble("cloud_area_fraction", 0.0);
            uv[i] = det.optDouble("ultraviolet_index_clear_sky", 0.0);

            JSONObject nxt = data.optJSONObject("next_1_hours");
            double factorMm = 1.0;
            if (nxt == null) { nxt = data.optJSONObject("next_6_hours"); factorMm = 1.0 / 6.0; }
            if (nxt == null) { nxt = data.optJSONObject("next_12_hours"); factorMm = 1.0 / 12.0; }
            String sym = nxt != null && nxt.has("summary") ? nxt.getJSONObject("summary").optString("symbol_code", "clearsky_day") : "clearsky_day";
            double pAmt = nxt != null && nxt.has("details") ? nxt.getJSONObject("details").optDouble("precipitation_amount", 0.0) : 0.0;
            mm[i] = Double.isNaN(pAmt) ? 0.0 : pAmt * factorMm;
            wmo[i] = wmoDeMetNo(sym);
        }

        // Expandir a serie horaria regular (hasta 8 días desde inicio del día actual)
        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(tMs[0]);
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
        long inicioDia0 = cal.getTimeInMillis();
        long fin = Math.min(tMs[ts.length() - 1], inicioDia0 + 8 * 24 * HORA);
        int totalH = Math.max(24, (int) ((fin - inicioDia0) / HORA) + 1);

        JSONArray hTime = new JSONArray(), hTemp = new JSONArray(), hCode = new JSONArray(), hApp = new JSONArray(),
            hHum = new JSONArray(), hDew = new JSONArray(), hProb = new JSONArray(), hMm = new JSONArray(),
            hCloud = new JSONArray(), hWind = new JSONArray(), hWdir = new JSONArray(), hGust = new JSONArray(),
            hPres = new JSONArray(), hVis = new JSONArray(), hUv = new JSONArray();

        int ptr = 0;
        for (int k = 0; k < totalH; k++) {
            long ms = inicioDia0 + k * HORA;
            while (ptr + 1 < ts.length() && tMs[ptr + 1] <= ms) ptr++;
            int nxt = Math.min(ts.length() - 1, ptr + 1);
            double frac = (nxt > ptr && tMs[nxt] > tMs[ptr]) ? Math.max(0, Math.min(1, (ms - tMs[ptr]) / (double) (tMs[nxt] - tMs[ptr]))) : 0.0;

            double tc = interp(temp[ptr], temp[nxt], frac);
            double rh = interp(hum[ptr], hum[nxt], frac);
            double wd = interp(wind[ptr], wind[nxt], frac);
            double gu = interp(gust[ptr], gust[nxt], frac);
            double pr = interp(pres[ptr], pres[nxt], frac);
            double cl = interp(cloud[ptr], cloud[nxt], frac);
            double prMm = mm[ptr];
            int cd = wmo[ptr];
            double dew = Double.isNaN(tc) || Double.isNaN(rh) ? Double.NaN : tc - (100.0 - rh) * 0.2;
            double app = Double.isNaN(tc) ? Double.NaN : tc - (Double.isNaN(wd) ? 0 : wd * 0.07);
            double prob = prMm >= 1.5 ? 85 : prMm >= 0.3 ? 65 : prMm >= 0.05 ? 40 : (cd >= 51 ? 55 : 0);
            double vis = cd == 45 || cd == 48 ? 1500 : cd >= 63 ? 7000 : cd >= 51 ? 10000 : 25000;
            double uvv = Double.isNaN(uv[ptr]) ? 0 : Math.max(0, uv[ptr] * (1.0 - cl / 140.0));

            hTime.put(ms / 1000L);
            putD(hTemp, tc); hCode.put(cd); putD(hApp, app); putD(hHum, rh); putD(hDew, dew);
            hProb.put(prob); putD(hMm, prMm); putD(hCloud, cl); putD(hWind, wd);
            putD(hWdir, wdir[ptr]); putD(hGust, gu); putD(hPres, pr); hVis.put(vis); putD(hUv, uvv);
        }

        // Construir daily (hasta 8 días) con amanecer/atardecer astronómico real
        int nDias = Math.min(8, Math.max(1, totalH / 24));
        JSONArray dTime = new JSONArray(), dSr = new JSONArray(), dSs = new JSONArray(),
            dMax = new JSONArray(), dMin = new JSONArray(), dCode = new JSONArray(),
            dProb = new JSONArray(), dSum = new JSONArray(), dWindMax = new JSONArray(), dUvMax = new JSONArray();

        for (int d = 0; d < nDias; d++) {
            long d0 = inicioDia0 + d * 24 * HORA;
            long[] sol = Astro.sol(d0, d0 + 24 * HORA, lat, lon);
            double mn = 999, mx = -999, pSum = 0, pMax = 0, wMax = 0, uMax = 0;
            int worstCode = 0;
            for (int h = 0; h < 24 && d * 24 + h < totalH; h++) {
                int idx = d * 24 + h;
                double tv = hTemp.optDouble(idx, Double.NaN);
                if (!Double.isNaN(tv)) { if (tv < mn) mn = tv; if (tv > mx) mx = tv; }
                double pm = hMm.optDouble(idx, 0); if (!Double.isNaN(pm)) pSum += pm;
                double pp = hProb.optDouble(idx, 0); if (pp > pMax) pMax = pp;
                double wv = hWind.optDouble(idx, 0); if (!Double.isNaN(wv) && wv > wMax) wMax = wv;
                double uvV = hUv.optDouble(idx, 0); if (!Double.isNaN(uvV) && uvV > uMax) uMax = uvV;
                int cd = hCode.optInt(idx, 0);
                if (cd > worstCode) worstCode = cd;
            }
            if (mn > mx) { mn = 10; mx = 16; }
            dTime.put(d0 / 1000L);
            dSr.put(sol[0] / 1000L);
            dSs.put(sol[1] / 1000L);
            dMax.put(mx); dMin.put(mn); dCode.put(worstCode);
            dProb.put(pMax); dSum.put(pSum); dWindMax.put(wMax); dUvMax.put(uMax);
        }

        JSONObject hourly = new JSONObject();
        hourly.put("time", hTime).put("temperature_2m", hTemp).put("weather_code", hCode)
            .put("apparent_temperature", hApp).put("relative_humidity_2m", hHum).put("dew_point_2m", hDew)
            .put("precipitation_probability", hProb).put("precipitation", hMm).put("cloud_cover", hCloud)
            .put("wind_speed_10m", hWind).put("wind_direction_10m", hWdir).put("wind_gusts_10m", hGust)
            .put("pressure_msl", hPres).put("visibility", hVis).put("uv_index", hUv);

        JSONObject daily = new JSONObject();
        daily.put("time", dTime).put("sunrise", dSr).put("sunset", dSs)
            .put("temperature_2m_max", dMax).put("temperature_2m_min", dMin).put("weather_code", dCode)
            .put("precipitation_probability_max", dProb).put("precipitation_sum", dSum)
            .put("wind_speed_10m_max", dWindMax).put("uv_index_max", dUvMax);

        JSONObject cur = new JSONObject();
        cur.put("time", tMs[0] / 1000L);
        if (!Double.isNaN(temp[0])) cur.put("temperature_2m", temp[0]);
        cur.put("weather_code", wmo[0]);
        if (!Double.isNaN(wind[0])) cur.put("wind_speed_10m", wind[0]);

        return new JSONObject().put("timezone", tzId).put("current", cur).put("hourly", hourly).put("daily", daily).toString();
    }

    private static double interp(double a, double b, double f) {
        if (Double.isNaN(a)) return b;
        if (Double.isNaN(b)) return a;
        return a + (b - a) * f;
    }

    private static void putD(JSONArray a, double v) throws JSONException {
        if (Double.isNaN(v) || Double.isInfinite(v)) a.put(JSONObject.NULL); else a.put(v);
    }

    private static int wmoDeMetNo(String s) {
        if (s == null) return 0;
        String b = s.toLowerCase(Locale.ROOT);
        if (b.contains("thunder")) return 95;
        if (b.contains("heavysnow")) return 75;
        if (b.contains("snow") || b.contains("sleet")) return 71;
        if (b.contains("heavyrain")) return 65;
        if (b.contains("rainshowers")) return 80;
        if (b.contains("lightrain")) return 61;
        if (b.contains("rain")) return 63;
        if (b.contains("fog")) return 45;
        if (b.contains("cloudy") && !b.contains("partly")) return 3;
        if (b.contains("partlycloudy")) return 2;
        if (b.contains("fair")) return 1;
        return 0;
    }

    // ---------- datos marinos bajo demanda (solo Paraje.COSTA, caché 3 h, nunca en segundo plano) ----------
    static final class MarDatos {
        final double olaM, periodoS, aguaC;
        final long bajado;
        MarDatos(double o, double p, double a, long b) { olaM = o; periodoS = p; aguaC = a; bajado = b; }
    }

    static boolean marCaducado(Context c, int s) {
        SharedPreferences p = prefs(c, s);
        long edad = System.currentTimeMillis() - p.getLong("marEn", 0);
        return !p.contains("mar") || edad < 0 || edad > 3 * HORA;
    }

    static boolean bajaMar(Context c, int s) {
        if (!usarMar(c) || paisaje(c, s) != Paraje.COSTA) return false;
        SharedPreferences p = prefs(c, s);
        String lat = p.getString("lat", "40.42"), lon = p.getString("lon", "-3.70");
        try {
            String raw = baja("https://marine-api.open-meteo.com/v1/marine?latitude=" + lat + "&longitude=" + lon
                + "&current=wave_height,wave_period,sea_surface_temperature&timezone=auto");
            JSONObject cur = new JSONObject(raw).optJSONObject("current");
            if (cur == null) return false;
            if (!lat.equals(p.getString("lat", "40.42")) || !lon.equals(p.getString("lon", "-3.70"))) return false;
            p.edit().putString("mar", cur.toString()).putLong("marEn", System.currentTimeMillis()).apply();
            return true;
        } catch (IOException | JSONException e) { return false; }
    }

    static MarDatos mar(Context c, int s) {
        SharedPreferences p = prefs(c, s);
        String raw = p.getString("mar", null);
        if (raw == null) return null;
        try {
            JSONObject o = new JSONObject(raw);
            double h = o.optDouble("wave_height", Double.NaN);
            double per = o.optDouble("wave_period", Double.NaN);
            double t = o.optDouble("sea_surface_temperature", Double.NaN);
            if (Double.isNaN(h) && Double.isNaN(t)) return null;
            return new MarDatos(h, per, t, p.getLong("marEn", 0));
        } catch (JSONException e) { return null; }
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
        final JSONObject horas, dias, ya, aire, min15;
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
            min15 = o.optJSONObject("minutely_15");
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
        int dia(long ms) {
            for (int d = 0; d < pos.length; d++) if (ms >= inicios[d] && ms < inicios[d + 1]) return pos[d] != null ? d : -1;
            return -1;
        }
        int hora(long ms) { synchronized (cal) { cal.setTimeInMillis(ms); return cal.get(Calendar.HOUR_OF_DAY); } }
        int minuto(long ms) { synchronized (cal) { cal.setTimeInMillis(ms); return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE); } }
        int pos(int d, int h) { return pos[d][h]; }
        long momento(int d, int min) { return th.optLong(pos[d][min / 60]) * 1000 + min % 60 * MINUTO; }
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
        /**
         * Devuelve hasta 8 bloques de 15 min de precipitación (mm por 15 min -> convertidos a mm/h)
         * a partir de «ahora», o null si no hay lluvia prevista (>= 0,05 mm/15m) en las próximas 2 h.
         */
        float[] lluviaProxima15(long ahora) {
            if (min15 == null) return null;
            JSONArray tm = min15.optJSONArray("time"), pm = min15.optJSONArray("precipitation");
            if (tm == null || pm == null || tm.length() == 0) return null;
            int start = -1;
            long sec = ahora / 1000L;
            for (int i = 0; i < tm.length(); i++) {
                if (tm.optLong(i) + 900L >= sec) { start = i; break; }
            }
            if (start < 0) return null;
            float[] r = new float[8];
            boolean hay = false;
            for (int k = 0; k < 8; k++) {
                int idx = start + k;
                double v = idx < pm.length() ? pm.optDouble(idx, 0) : 0;
                float mmH = Double.isNaN(v) ? 0f : (float) (v * 4.0); // mm/15min -> mm/h
                r[k] = mmH;
                if (mmH >= 0.15f) hay = true;
            }
            return hay ? r : null;
        }
    }

    // Los datos se guardan siempre en Celsius; solo cambia lo que se enseña
    private static volatile boolean fahrenheit;
    static boolean enFahrenheit(Context c) {
        Locale l = Locale.getDefault();
        String mu = l.getUnicodeLocaleType("mu");
        boolean suyo = mu != null ? mu.startsWith("fahr") : "US PR GU VI AS MP UM LR BS BZ KY PW FM MH".contains(l.getCountry()) && !l.getCountry().isEmpty();
        return fahrenheit = global(c).getBoolean("fahrenheit", suyo);
    }
    static void ponFahrenheit(Context c, boolean si) {
        global(c).edit().putBoolean("fahrenheit", si).commit();
        fahrenheit = si;
    }
    static long grados(double celsius) { return Math.round(fahrenheit ? celsius * 1.8 + 32 : celsius); }

    private static volatile boolean millas;
    static boolean enMillas(Context c) {
        String p = Locale.getDefault().getCountry();
        boolean suyo = !p.isEmpty() && "US PR GU VI AS MP UM GB LR".contains(p);
        return millas = global(c).getBoolean("millas", suyo);
    }
    static void ponMillas(Context c, boolean si) {
        global(c).edit().putBoolean("millas", si).commit();
        millas = si;
    }
    private static double enSuUnidad(double km) { return millas ? km / 1.609344 : km; }
    static String viento(double kmh) { return Math.round(enSuUnidad(kmh)) + (millas ? " mph" : " km/h"); }
    static String racha(double kmh) { return Math.round(enSuUnidad(kmh)) + (millas ? " mph" : " km/h"); }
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

    /** Tipos de precipitación para el Radar (estilo Yahoo Weather): lluvia, nieve, hielo y mixto. */
    static final byte TIPO_LLUVIA = 0, TIPO_NIEVE = 1, TIPO_HIELO = 2, TIPO_MIXTO = 3;

    static byte tipoPrecipDe(int wmo, double tempC) {
        if (wmo == 56 || wmo == 57 || wmo == 66 || wmo == 67 || wmo == 96 || wmo == 99) return TIPO_HIELO;
        if ((wmo >= 71 && wmo <= 77) || wmo == 85 || wmo == 86) return TIPO_NIEVE;
        if (!Double.isNaN(tempC)) {
            if (tempC <= 0.3) return TIPO_NIEVE;
            if (tempC <= 2.6) return TIPO_MIXTO;
        }
        return TIPO_LLUVIA;
    }

    // ---------- mapa de lluvia / radar (rejilla 7×7 Open-Meteo con viento, temp y tipo + radio configurable) ----------
    static final class MapaDatos {
        final float[] relieve;
        final float[][] mm;
        final float[][] prob;
        final float[][] vientoDir;
        final float[][] vientoVel;
        final byte[][] tipo;
        final long[] horas;
        final long bajado;
        final TimeZone zona;
        final double radioKm;
        final double latCentro, lonCentro;
        MapaDatos(float[] r, float[][] m, float[][] p, float[][] vd, float[][] vv, byte[][] tp, long[] h, long b, TimeZone z, double rad, double la, double lo) {
            relieve = r; mm = m; prob = p; vientoDir = vd; vientoVel = vv; tipo = tp; horas = h; bajado = b; zona = z; radioKm = rad; latCentro = la; lonCentro = lo;
        }
        int horaActual(long ahora) {
            int ultimo = -1;
            for (int h = 0; h < horas.length; h++) if (horas[h] > 0) ultimo = h;
            if (ultimo < 0 || ahora >= horas[ultimo] + HORA) return -1;
            int mejor = 0;
            for (int h = 0; h <= ultimo; h++) if (horas[h] > 0 && horas[h] <= ahora) mejor = h;
            return mejor;
        }
        int indiceHora(long targetMs) {
            int mejor = -1;
            long dist = Long.MAX_VALUE;
            for (int h = 0; h < horas.length; h++) {
                if (horas[h] <= 0) continue;
                long d = Math.abs(horas[h] - targetMs);
                if (d < dist && d <= 50 * MINUTO) { dist = d; mejor = h; }
            }
            return mejor;
        }
        boolean caducado(long ahora) { return horaActual(ahora) < 0; }
    }

    static boolean mapaCaducado(Context c, int s) {
        SharedPreferences p = prefs(c, s);
        long edad = System.currentTimeMillis() - p.getLong("mapaEn", 0);
        boolean otroRadio = Math.abs(p.getFloat("mapaRadio", 0f) - (float) Mapa.RADIO_KM) > 10f;
        return !p.contains("mapa") || otroRadio || edad < 0 || edad > 20 * MINUTO;
    }

    static boolean bajaMapa(Context c, int s) { return bajaMapa(c, s, Mapa.RADIO_KM); }

    /** Baja la rejilla de lluvia + viento (12 h, 7×7 puntos) y relieve para el radio indicado (50/100/200 km). */
    static boolean bajaMapa(Context c, int s, double radioKm) {
        SharedPreferences p = prefs(c, s);
        String latS = p.getString("lat", "40.42"), lonS = p.getString("lon", "-3.70");
        double la, lo;
        try { la = Double.parseDouble(latS); lo = Double.parseDouble(lonS); } catch (NumberFormatException e) { return false; }
        double rad = Math.max(40.0, Math.min(250.0, radioKm));
        double dLat = rad / 111.2 / ((Mapa.N - 1) / 2.0);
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
                + "&hourly=precipitation,precipitation_probability,wind_speed_10m,wind_direction_10m,weather_code,temperature_2m&forecast_hours=" + Mapa.HORAS + "&timeformat=unixtime");
            JSONArray arr = new JSONArray(t);
            if (arr.length() != Mapa.PUNTOS) return false;
            String relKey = "relieve_" + Math.round(rad);
            String rel = p.getString(relKey, Math.round(rad) == 100 ? p.getString("relieve", null) : null);
            if (rel == null) {
                try {
                    String r = baja("https://api.open-meteo.com/v1/elevation?latitude=" + las + "&longitude=" + los);
                    if (new JSONObject(r).getJSONArray("elevation").length() == Mapa.PUNTOS) rel = r;
                } catch (IOException | JSONException e) { /* el mapa funciona sin relieve */ }
            }
            if (!latS.equals(p.getString("lat", "40.42")) || !lonS.equals(p.getString("lon", "-3.70"))) return false;
            SharedPreferences.Editor e = p.edit()
                .putString("mapa", t)
                .putLong("mapaEn", System.currentTimeMillis())
                .putFloat("mapaRadio", (float) rad);
            if (rel != null) {
                e.putString(relKey, rel);
                if (Math.round(rad) == 100) e.putString("relieve", rel);
            }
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
            double rad = p.getFloat("mapaRadio", (float) Mapa.RADIO_KM);
            float[][] mm = new float[Mapa.HORAS][Mapa.PUNTOS];
            float[][] prob = new float[Mapa.HORAS][Mapa.PUNTOS];
            float[][] vDir = new float[Mapa.HORAS][Mapa.PUNTOS];
            float[][] vVel = new float[Mapa.HORAS][Mapa.PUNTOS];
            byte[][] tipo = new byte[Mapa.HORAS][Mapa.PUNTOS];
            long[] horas = new long[Mapa.HORAS];
            JSONArray th = arr.getJSONObject(0).getJSONObject("hourly").getJSONArray("time");
            int nh = Math.min(Mapa.HORAS, th.length());
            for (int h = 0; h < nh; h++) horas[h] = th.optLong(h) * 1000L;
            for (int i = 0; i < Mapa.PUNTOS; i++) {
                JSONObject ho = arr.getJSONObject(i).getJSONObject("hourly");
                JSONArray am = ho.optJSONArray("precipitation"), ap = ho.optJSONArray("precipitation_probability");
                JSONArray av = ho.optJSONArray("wind_speed_10m"), ad = ho.optJSONArray("wind_direction_10m");
                JSONArray aw = ho.optJSONArray("weather_code"), at = ho.optJSONArray("temperature_2m");
                for (int h = 0; h < Mapa.HORAS; h++) {
                    if (h >= nh) { mm[h][i] = prob[h][i] = vDir[h][i] = vVel[h][i] = Float.NaN; tipo[h][i] = TIPO_LLUVIA; continue; }
                    double vm = am == null || am.isNull(h) ? Double.NaN : am.optDouble(h, Double.NaN);
                    double vp = ap == null || ap.isNull(h) ? Double.NaN : ap.optDouble(h, Double.NaN);
                    double vv = av == null || av.isNull(h) ? Double.NaN : av.optDouble(h, Double.NaN);
                    double vd = ad == null || ad.isNull(h) ? Double.NaN : ad.optDouble(h, Double.NaN);
                    int wmo = aw == null || aw.isNull(h) ? 0 : aw.optInt(h, 0);
                    double tc = at == null || at.isNull(h) ? Double.NaN : at.optDouble(h, Double.NaN);
                    mm[h][i] = Double.isNaN(vm) ? Float.NaN : (float) vm;
                    prob[h][i] = Double.isNaN(vp) ? Float.NaN : (float) vp;
                    vVel[h][i] = Double.isNaN(vv) ? Float.NaN : (float) vv;
                    vDir[h][i] = Double.isNaN(vd) ? Float.NaN : (float) vd;
                    tipo[h][i] = tipoPrecipDe(wmo, tc);
                }
            }
            float[] rel = null;
            String rawR = p.getString("relieve_" + Math.round(rad), p.getString("relieve", null));
            if (rawR != null) {
                try {
                    JSONArray ea = new JSONObject(rawR).getJSONArray("elevation");
                    if (ea.length() == Mapa.PUNTOS) {
                        rel = new float[Mapa.PUNTOS];
                        for (int i = 0; i < Mapa.PUNTOS; i++) {
                            double a = ea.isNull(i) ? Double.NaN : ea.optDouble(i, Double.NaN);
                            rel[i] = Double.isNaN(a) ? Float.NaN : (float) a;
                        }
                    }
                } catch (JSONException e) { /* sin relieve */ }
            }
            TimeZone z = TimeZone.getDefault();
            String rawD = p.getString("datos", null);
            if (rawD != null) {
                try { z = TimeZone.getTimeZone(new JSONObject(rawD).getString("timezone")); } catch (JSONException e) { /* zona local */ }
            }
            double la = 40.42, lo = -3.70;
            try { la = Double.parseDouble(p.getString("lat", "40.42")); lo = Double.parseDouble(p.getString("lon", "-3.70")); } catch (NumberFormatException ignored) {}
            return new MapaDatos(rel, mm, prob, vDir, vVel, tipo, horas, p.getLong("mapaEn", 0), z, rad, la, lo);
        } catch (JSONException | RuntimeException e) {
            return null;
        }
    }

    // ---------- Mapa cartográfico real estilizado a Pixel Art (Esri sin API key) + Radar RainViewer 64×64 Pixel Art ----------
    static final class TileBase {
        final byte[] celdas;
        final Bitmap etiquetas;
        private Bitmap terrenoBmp;
        private int palHash;

        TileBase(byte[] celdas, Bitmap etiquetas) {
            this.celdas = celdas;
            this.etiquetas = etiquetas;
        }

        /** Devuelve el bitmap 64×64 teñido con la paleta viva actual de Orilla (se recalcula solo al cambiar de cielo). */
        Bitmap terreno(int[] pal, int[][] rampas, boolean noche) {
            int h = pal[0] * 31 + pal[4] + (noche ? 1 : 0);
            if (terrenoBmp == null || terrenoBmp.isRecycled()) {
                terrenoBmp = Bitmap.createBitmap(Mapa.TILE_PX, Mapa.TILE_PX, Bitmap.Config.ARGB_8888);
                palHash = ~h;
            }
            if (palHash != h) {
                int[] px = new int[Mapa.TILE_PX * Mapa.TILE_PX];
                Mapa.pintaTilePixelArt(celdas, px, pal, rampas, noche);
                terrenoBmp.setPixels(px, 0, Mapa.TILE_PX, 0, 0, Mapa.TILE_PX, Mapa.TILE_PX);
                palHash = h;
            }
            return terrenoBmp;
        }
    }

    static TileBase tileMapaBaseCache(int z, int x, int y) {
        int n = 1 << z;
        int tx = Math.floorMod(x, n);
        if (y < 0 || y >= n) return null;
        return CACHE_BASE.get(z + "/" + tx + "/" + y);
    }

    /** Descarga base + etiquetas de Esri y las convierte a terreno 64×64 pixel art + etiquetas nítidas con sombra pixel. */
    static TileBase bajaTileMapaBase(int z, int x, int y) {
        if (z < 2 || z > 12) return null;
        int n = 1 << z;
        int tx = Math.floorMod(x, n);
        if (y < 0 || y >= n) return null;
        String key = z + "/" + tx + "/" + y;
        TileBase cached = CACHE_BASE.get(key);
        if (cached != null) return cached;
        try {
            byte[] bPng = bajaBytes("https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/" + z + "/" + y + "/" + tx);
            Bitmap base = BitmapFactory.decodeByteArray(bPng, 0, bPng.length);
            if (base == null) return null;
            byte[] celdas = clasificaBasePixel(base);
            base.recycle();
            Bitmap etiq = null;
            try {
                byte[] rPng = bajaBytes("https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/" + z + "/" + y + "/" + tx);
                Bitmap ref = BitmapFactory.decodeByteArray(rPng, 0, rPng.length);
                if (ref != null) {
                    etiq = estilizaEtiquetas(ref);
                    ref.recycle();
                }
            } catch (IOException ignored) { /* funciona sin capa de nombres (p. ej. mar abierto) */ }
            TileBase tb = new TileBase(celdas, etiq);
            CACHE_BASE.put(key, tb);
            return tb;
        } catch (IOException e) { return null; }
    }

    /**
     * Reduce una tesela Esri Dark Gray (256×256) a una rejilla pixel art 64×64 de 6 tonos:
     * 0=agua, 1=costa/río, 2=tierra, 3=urbano/relieve, 4=frontera/vía oscura, 5=autopista/vía clara.
     */
    private static byte[] clasificaBasePixel(Bitmap base) {
        int bw = base.getWidth(), bh = base.getHeight();
        int[] src = new int[bw * bh];
        base.getPixels(src, 0, bw, 0, 0, bw, bh);
        int N = Mapa.TILE_PX;
        byte[] out = new byte[N * N];
        int stepX = Math.max(1, bw / N), stepY = Math.max(1, bh / N);

        for (int cy = 0; cy < N; cy++) {
            int y0 = cy * bh / N, y1 = Math.min(bh, y0 + stepY);
            for (int cx = 0; cx < N; cx++) {
                int x0 = cx * bw / N, x1 = Math.min(bw, x0 + stepX);
                int sum = 0, cnt = 0, mn = 255, mx = 0, waterPx = 0;
                for (int sy = y0; sy < y1; sy++) {
                    int row = sy * bw;
                    for (int sx = x0; sx < x1; sx++) {
                        int c = src[row + sx];
                        int lum = (((c >> 16) & 255) * 77 + ((c >> 8) & 255) * 150 + (c & 255) * 29) >> 8;
                        sum += lum; cnt++;
                        if (lum < mn) mn = lum;
                        if (lum > mx) mx = lum;
                        if (lum <= 41) waterPx++;
                    }
                }
                int avg = cnt > 0 ? sum / cnt : 32;
                byte tono;
                if (avg <= 41 && waterPx * 2 >= cnt) tono = 0;                         // agua (mar, lago: #1e1e1e-#262626)
                else if (avg >= 58 || (mx >= 59 && mx - avg >= 6)) tono = 5;           // autopistas / vías principales (#3c4146-#4b4b4b)
                else if (avg > 41 && (avg - mn) >= 6 && waterPx * 2 < cnt) tono = 4;   // fronteras / ríos estrechos
                else if (avg >= 52) tono = 3;                                          // zonas urbanas / relieve sutil
                else tono = 2;                                                         // tierra base (#2d2d2d-#373737)
                out[cy * N + cx] = tono;
            }
        }
        // Segundo paso: perfila líneas de costa y ríos (agua tocando tierra -> tono 1)
        for (int cy = 0; cy < N; cy++) {
            for (int cx = 0; cx < N; cx++) {
                int i = cy * N + cx;
                if (out[i] != 0) continue;
                boolean tocaTierra = (cx > 0 && out[i - 1] >= 2)
                    || (cx + 1 < N && out[i + 1] >= 2)
                    || (cy > 0 && out[i - N] >= 2)
                    || (cy + 1 < N && out[i + N] >= 2);
                if (tocaTierra) out[i] = 1;
            }
        }
        return out;
    }

    /** Estiliza las etiquetas transparentes de Esri en tinta crema/lavanda nítida con sombra pixel dura de 1 px. */
    private static Bitmap estilizaEtiquetas(Bitmap ref) {
        int w = ref.getWidth(), h = ref.getHeight();
        int[] src = new int[w * h];
        ref.getPixels(src, 0, w, 0, 0, w, h);
        int[] out = new int[w * h];
        boolean hayAlgo = false;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int c = src[row + x];
                int a = (c >>> 24) & 255;
                if (a < 80) continue;
                int lum = (((c >> 16) & 255) * 77 + ((c >> 8) & 255) * 150 + (c & 255) * 29) >> 8;
                // Filtra el halo oscuro original de Esri (#1a-#40) para quedarnos solo con el trazo limpio de las letras
                if (lum < 82) continue;
                hayAlgo = true;
                // Sombra pixel dura abajo-derecha (el trazo de primer plano siempre prevalece al avanzar el bucle)
                if (x + 1 < w && y + 1 < h && out[(y + 1) * w + x + 1] == 0) out[(y + 1) * w + x + 1] = 0xD8070B1C;
                if (y + 1 < h && out[(y + 1) * w + x] == 0) out[(y + 1) * w + x] = 0xC8070B1C;
                if (x + 1 < w && out[row + x + 1] == 0) out[row + x + 1] = 0xB0070B1C;
                // Ciudades principales (#9a-#ad) en crema Orilla; regiones secundarias (#7a-#90) en lavanda suave
                out[row + x] = lum >= 132 ? 0xFFF6F0D8 : 0xFFB8C4E0;
            }
        }
        if (!hayAlgo) return null;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bmp.setPixels(out, 0, w, 0, 0, w, h);
        return bmp;
    }

    static int radarCuantos() { synchronized (RADAR_LOCK) { return RADAR_PATHS.size(); } }

    static long radarHora(int idx) {
        synchronized (RADAR_LOCK) {
            if (RADAR_TIMES.isEmpty()) return 0;
            return RADAR_TIMES.get(Math.max(0, Math.min(RADAR_TIMES.size() - 1, idx)));
        }
    }

    static Bitmap tileRadarCache(int z, int x, int y, int frameIdx, byte tipo) {
        long tMs;
        synchronized (RADAR_LOCK) {
            if (RADAR_TIMES.isEmpty()) return null;
            tMs = RADAR_TIMES.get(Math.max(0, Math.min(RADAR_TIMES.size() - 1, frameIdx)));
        }
        int n = 1 << z;
        int tx = Math.floorMod(x, n);
        if (y < 0 || y >= n) return null;
        return CACHE_TILES.get("P" + tipo + "_" + tMs + "_" + z + "/" + tx + "/" + y);
    }

    /** Descarga una tesela real de RainViewer (-2 h) y la convierte a pixel art 64×64 (Lluvia/Nieve/Hielo/Mixto). */
    static Bitmap bajaTileRadarYahoo(int z, int x, int y, int frameIdx, byte tipo) {
        if (z < 1 || z > 7) return null;
        int n = 1 << z;
        int tx = Math.floorMod(x, n);
        if (y < 0 || y >= n) return null;
        if (!aseguraMetaRadar()) return null;
        String host, path;
        long tMs;
        synchronized (RADAR_LOCK) {
            if (RADAR_PATHS.isEmpty()) return null;
            int fi = Math.max(0, Math.min(RADAR_PATHS.size() - 1, frameIdx));
            host = radarHost; path = RADAR_PATHS.get(fi); tMs = RADAR_TIMES.get(fi);
        }
        String key = "P" + tipo + "_" + tMs + "_" + z + "/" + tx + "/" + y;
        Bitmap cached = CACHE_TILES.get(key);
        if (cached != null && !cached.isRecycled()) return cached;
        try {
            byte[] png = bajaBytes(host + path + "/256/" + z + "/" + tx + "/" + y + "/2/1_1.png");
            Bitmap raw = BitmapFactory.decodeByteArray(png, 0, png.length);
            if (raw == null) return null;
            Bitmap out = recoloreaRadarYahoo(raw, tipo);
            raw.recycle();
            CACHE_TILES.put(key, out);
            return out;
        } catch (IOException e) { return null; }
    }

    /** Cuantiza RainViewer a la misma rejilla pixel art 64×64 con tramado Bayer en los 4 tipos de precipitación. */
    private static Bitmap recoloreaRadarYahoo(Bitmap src, byte tipo) {
        int sw = src.getWidth(), sh = src.getHeight();
        int[] in = new int[sw * sh];
        src.getPixels(in, 0, sw, 0, 0, sw, sh);
        int N = Mapa.TILE_PX;
        int[] px = new int[N * N];
        int stepX = Math.max(1, sw / N), stepY = Math.max(1, sh / N);

        for (int cy = 0; cy < N; cy++) {
            int y0 = cy * sh / N, y1 = Math.min(sh, y0 + stepY);
            for (int cx = 0; cx < N; cx++) {
                int x0 = cx * sw / N, x1 = Math.min(sw, x0 + stepX);
                int maxLvl = 0, hits = 0, cnt = 0;
                for (int sy = y0; sy < y1; sy++) {
                    int row = sy * sw;
                    for (int sx = x0; sx < x1; sx++) {
                        cnt++;
                        int lv = nivelRadarDeColor(in[row + sx]);
                        if (lv > 0) {
                            hits++;
                            if (lv > maxLvl) maxLvl = lv;
                        }
                    }
                }
                if (maxLvl <= 0 || hits == 0) continue;
                float cob = hits / (float) Math.max(1, cnt);
                float dither = Escena.BAYER[(cy & 3) * 4 + (cx & 3)] / 16f;
                // Bordes y llovizna ligera usan tramado pixel art Bayer; núcleos moderados/fuertes van sólidos
                float umbral = maxLvl == 1 ? (.42f + cob * .38f) : maxLvl == 2 ? (.68f + cob * .32f) : 1.0f;
                if (dither >= umbral) continue;
                int rgb;
                if (tipo == TIPO_NIEVE) {
                    rgb = maxLvl == 1 ? 0x93C5FD : maxLvl == 2 ? 0x38BDF8 : maxLvl == 3 ? 0x0EA5E9 : 0xBAE6FD;
                } else if (tipo == TIPO_HIELO) {
                    rgb = maxLvl == 1 ? 0xF9A8D4 : maxLvl == 2 ? 0xF472B6 : maxLvl == 3 ? 0xE879F9 : 0xC026D3;
                } else if (tipo == TIPO_MIXTO) {
                    rgb = maxLvl == 1 ? 0xC4B5FD : maxLvl == 2 ? 0xA78BFA : maxLvl == 3 ? 0x8B5CF6 : 0x6D28D9;
                } else {
                    rgb = maxLvl == 1 ? 0x4ADE80 : maxLvl == 2 ? 0x22C55E : maxLvl == 3 ? 0xFACC15 : maxLvl == 4 ? 0xFB923C : 0xEF4444;
                }
                int alfa = maxLvl == 1 ? 0xB8 : maxLvl == 2 ? 0xCC : maxLvl == 3 ? 0xDC : 0xEB;
                px[cy * N + cx] = (alfa << 24) | rgb;
            }
        }
        Bitmap out = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, N, 0, 0, N, N);
        return out;
    }

    static boolean aseguraMetaRadar() {
        long ahora = System.currentTimeMillis();
        synchronized (RADAR_LOCK) {
            if (!RADAR_PATHS.isEmpty() && ahora - radarMetaEn < 5 * MINUTO) return true;
        }
        try {
            JSONObject root = new JSONObject(baja("https://api.rainviewer.com/public/weather-maps.json"));
            String host = root.optString("host", "https://tilecache.rainviewer.com");
            JSONArray past = root.getJSONObject("radar").getJSONArray("past");
            List<String> ps = new ArrayList<>();
            List<Long> ts = new ArrayList<>();
            int start = Math.max(0, past.length() - 7);
            for (int i = start; i < past.length(); i++) {
                JSONObject it = past.getJSONObject(i);
                String path = it.optString("path", "");
                long sec = it.optLong("time", 0);
                if (path.startsWith("/") && sec > 0) { ps.add(path); ts.add(sec * 1000L); }
            }
            if (ps.isEmpty()) return false;
            synchronized (RADAR_LOCK) {
                RADAR_PATHS.clear(); RADAR_TIMES.clear();
                RADAR_PATHS.addAll(ps); RADAR_TIMES.addAll(ts);
                radarHost = host; radarMetaEn = ahora;
            }
            return true;
        } catch (IOException | JSONException e) { return false; }
    }

    /** Clasifica un píxel ARGB del esquema Universal Blue (2) de RainViewer en nivel 0..5. */
    private static byte nivelRadarDeColor(int argb) {
        int a = (argb >>> 24) & 255;
        if (a < 28) return 0;
        int r = (argb >>> 16) & 255, g = (argb >>> 8) & 255, b = argb & 255;
        if (r > 180 && g < 110) return 5;      // rojo / magenta: extremo
        if (r > 200 && g >= 110) return 4;     // naranja / amarillo fuerte
        if (r > 140 && g > 150) return 3;      // amarillo / moderada
        if (b > 170 && g > 130) return 2;      // azul medio / ligera
        return 1;                              // azul claro / llovizna
    }

    // ---------- reloj ----------
    private static volatile boolean doce;
    static boolean en24(Context c) {
        boolean si = global(c).getBoolean("en24", android.text.format.DateFormat.is24HourFormat(c));
        doce = !si;
        return si;
    }
    static boolean horaElegida(Context c) { return global(c).contains("en24"); }
    static void pon24(Context c, boolean si) {
        global(c).edit().putBoolean("en24", si).commit();
        doce = !si;
    }
    static String hora(int h, int m) {
        return doce ? String.format(Locale.ROOT, "%d:%02d\u00a0%s", (h + 11) % 12 + 1, m, h % 24 < 12 ? "am" : "pm") : String.format(Locale.ROOT, "%d:%02d", h, m);
    }
    static String hora(int h) { return doce ? (h + 11) % 12 + 1 + (h % 24 < 12 ? "\u00a0am" : "\u00a0pm") : h + ":00"; }

    static Datos datos(Context c, int s) {
        en24(c);
        enFahrenheit(c);
        enMillas(c);
        try { return new Datos(prefs(c, s)); } catch (JSONException | RuntimeException e) { return null; }
    }

    static final class Foto {
        final Escena.Estado estado = new Escena.Estado();
        String lugar = "", texto = "", reloj = "";
    }

    static Foto fotoMas(Escena.Estado luz) {
        Foto f = new Foto();
        f.texto = Idioma.t("Añadir un sitio", "Add a place");
        f.estado.cielo = luz.cielo; f.estado.momento = luz.momento;
        f.estado.hayDatos = false; f.estado.esqueleto = true;
        return f;
    }

    static Foto foto(Context c, int s, long ahora) {
        Datos d = datos(c, s);
        return foto(c, s, d, d == null ? 0 : d.dia(ahora), elegida(c, s, ahora), ahora);
    }
    static int elegida(Context c, int s, long ahora) {
        SharedPreferences p = prefs(c, s);
        long hace = ahora - p.getLong("elegidaEn", 0);
        return p.contains("elegida") && hace >= 0 && hace < MINUTO ? p.getInt("elegida", 0) * 60 : -1;
    }

    static Foto foto(Context c, int sitio, Datos o, int dia, int minuto, long ahora) {
        Foto f = new Foto();
        f.lugar = lugar(c, sitio);
        Escena.Estado e = f.estado;
        e.paisaje = paisaje(c, sitio);
        double lat = o != null ? o.lat : 40.42;
        if (o == null) { try { lat = Double.parseDouble(prefs(c, sitio).getString("lat", "40.42")); } catch (NumberFormatException ex) { /* Madrid */ } }
        e.tropical = Math.abs(lat) < 30;
        if (o == null || !o.vale(dia)) {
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
