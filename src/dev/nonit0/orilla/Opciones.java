package dev.nonit0.orilla;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.format.DateFormat;
import java.util.Locale;

/** Preferencias de unidades, reloj y privacidad. */
final class Opciones {
    static final int RELOJ_AUTO = 0, RELOJ_24 = 1, RELOJ_12 = 2;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("opciones", Context.MODE_PRIVATE); }

    static boolean fahrenheit(Context c) { return prefs(c).getBoolean("fahrenheit", false); }
    static void ponFahrenheit(Context c, boolean si) { prefs(c).edit().putBoolean("fahrenheit", si).commit(); }

    static boolean mph(Context c) { return prefs(c).getBoolean("mph", false); }
    static void ponMph(Context c, boolean si) { prefs(c).edit().putBoolean("mph", si).commit(); }

    static int modoReloj(Context c) { return prefs(c).getInt("reloj", RELOJ_AUTO); }
    static void ponModoReloj(Context c, int modo) { prefs(c).edit().putInt("reloj", modo).commit(); }
    static boolean es24h(Context c) {
        int m = modoReloj(c);
        return m == RELOJ_24 || (m == RELOJ_AUTO && DateFormat.is24HourFormat(c));
    }

    static boolean buscaVersion(Context c) { return prefs(c).getBoolean("buscaVersion", true); }
    static void ponBuscaVersion(Context c, boolean si) { prefs(c).edit().putBoolean("buscaVersion", si).commit(); }

    static double temp(Context c, double celsius) { return Double.isNaN(celsius) ? Double.NaN : (fahrenheit(c) ? celsius * 9.0 / 5.0 + 32.0 : celsius); }
    static String grados(Context c, double celsius) { return Double.isNaN(celsius) ? "–" : Math.round(temp(c, celsius)) + "°"; }
    static String unidadTemp(Context c) { return fahrenheit(c) ? "°F" : "°C"; }

    static double viento(Context c, double kmh) { return Double.isNaN(kmh) ? Double.NaN : (mph(c) ? kmh * 0.621371 : kmh); }
    static String textoViento(Context c, double kmh) {
        if (Double.isNaN(kmh)) return "–";
        return Math.round(viento(c, kmh)) + (mph(c) ? " mph" : " km/h");
    }

    static String textoLluvia(Context c, double mm) {
        if (Double.isNaN(mm)) return "–";
        if (fahrenheit(c)) {
            String s = String.format(Locale.ROOT, "%.2f", mm / 25.4);
            if (Idioma.es()) s = s.replace('.', ',');
            return s + " in";
        }
        String s = mm < 10 ? String.format(Locale.ROOT, "%.1f", mm) : String.valueOf(Math.round(mm));
        if (Idioma.es()) s = s.replace('.', ',');
        return s + " mm";
    }
    static String textoDistancia(Context c, double km) {
        if (Double.isNaN(km)) return "–";
        if (mph(c)) {
            double mi = km * 0.621371;
            return mi < 1 ? Math.round(mi * 5280) + " ft" : Math.round(mi) + " mi";
        }
        return km < 1 ? Math.round(km * 1000) + " m" : Math.round(km) + " km";
    }
}
