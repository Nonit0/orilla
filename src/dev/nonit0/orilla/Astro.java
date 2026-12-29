package dev.nonit0.orilla;

/** Posición aproximada de la luna (unos minutos de error): fase, salida y puesta. */
public final class Astro {
    private static double dias(long ms) { return ms / 86400000.0 - 10957.5; }
    private static double sen(double g) { return Math.sin(Math.toRadians(g)); }
    private static double cos(double g) { return Math.cos(Math.toRadians(g)); }
    private static double lonLuna(double d) { return 218.316 + 13.176396 * d + 6.289 * sen(134.963 + 13.064993 * d)
        + 1.274 * sen(2 * (218.316 + 13.176396 * d - lonSol(d)) - 134.963 - 13.064993 * d) + .658 * sen(2 * (218.316 + 13.176396 * d - lonSol(d))); }
    private static double lonSol(double d) {
        double m = 357.5291 + .98560028 * d;
        return m + 1.9148 * sen(m) + .02 * sen(2 * m) + 282.9372;
    }
    /** 0 nueva, 0.25 cuarto creciente, 0.5 llena, 0.75 cuarto menguante. */
    public static float fase(long ms) {
        double d = dias(ms), f = (lonLuna(d) - lonSol(d)) / 360;
        return (float) (f - Math.floor(f));
    }
    static double alturaLuna(long ms, double lat, double lon) {
        double d = dias(ms), l = lonLuna(d), b = 5.128 * sen(93.272 + 13.22935 * d), e = 23.4397;
        double ra = Math.toDegrees(Math.atan2(sen(l) * cos(e) - Math.tan(Math.toRadians(b)) * sen(e), cos(l)));
        double dec = Math.toDegrees(Math.asin(sen(b) * cos(e) + cos(b) * sen(e) * sen(l)));
        double h = 280.16 + 360.9856235 * d + lon - ra;
        return Math.toDegrees(Math.asin(sen(lat) * sen(dec) + cos(lat) * cos(dec) * cos(h)));
    }
    /** {salida, puesta} entre dos instantes; 0 si ese día no la hay. */
    public static long[] luna(long desde, long hasta, double lat, double lon) {
        long[] r = new long[2];
        long paso = 300_000;
        double antes = alturaLuna(desde, lat, lon) - .13;
        for (long t = desde + paso; t <= hasta; t += paso) {
            double a = alturaLuna(t, lat, lon) - .13;
            int i = antes < 0 && a >= 0 ? 0 : antes >= 0 && a < 0 ? 1 : -1;
            if (i >= 0 && r[i] == 0) r[i] = t - paso + (long) (paso * antes / (antes - a));
            antes = a;
        }
        return r;
    }
    /** Altura aproximada del sol sobre el horizonte en grados. */
    static double alturaSol(long ms, double lat, double lon) {
        double d = dias(ms), l = lonSol(d), e = 23.4397;
        double ra = Math.toDegrees(Math.atan2(sen(l) * cos(e), cos(l)));
        double dec = Math.toDegrees(Math.asin(sen(e) * sen(l)));
        double h = 280.16 + 360.9856235 * d + lon - ra;
        return Math.toDegrees(Math.asin(sen(lat) * sen(dec) + cos(lat) * cos(dec) * cos(h)));
    }
    /** {amanecer, atardecer} entre dos instantes; 0 si ese día no lo hay. */
    public static long[] sol(long desde, long hasta, double lat, double lon) {
        long[] r = new long[2];
        long paso = 300_000;
        double antes = alturaSol(desde, lat, lon) + .833;
        for (long t = desde + paso; t <= hasta; t += paso) {
            double a = alturaSol(t, lat, lon) + .833;
            int i = antes < 0 && a >= 0 ? 0 : antes >= 0 && a < 0 ? 1 : -1;
            if (i >= 0 && r[i] == 0) r[i] = t - paso + (long) (paso * antes / (antes - a));
            antes = a;
        }
        return r;
    }
    public static String nombre(float f) {
        String[] n = {Idioma.t("Luna nueva", "New moon"), Idioma.t("Luna creciente", "Waxing crescent"), Idioma.t("Cuarto creciente", "First quarter"), Idioma.t("Gibosa creciente", "Waxing gibbous"), Idioma.t("Luna llena", "Full moon"), Idioma.t("Gibosa menguante", "Waning gibbous"), Idioma.t("Cuarto menguante", "Last quarter"), Idioma.t("Luna menguante", "Waning crescent")};
        // Las cuatro fases principales duran día y medio a cada lado
        for (int i = 0; i <= 4; i++) if (Math.abs(f - i / 4f) < .034f) return n[i % 4 * 2];
        return n[(int) (f * 4) % 4 * 2 + 1];
    }
}
