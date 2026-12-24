package dev.nonit0.orilla;

import android.content.Context;

/** Lo que dice el gato: qué ponerse a esa hora, cuál es el mejor rato para salir y avisos próximos. */
final class Consejo {
    int cosa = Dibujo.NADA;
    boolean duerme;
    String titulo = "", detalle = "";

    static Consejo para(Context ctx, Tiempo.Datos o, int dia, int h, boolean noche, long ahora) {
        Consejo c = new Consejo();
        int i = o.pos(dia, h), cielo = Escena.cieloDe((int) o.v("weather_code", i));
        double siente = o.v("apparent_temperature", i), llueve = o.v("precipitation_probability", i),
            racha = o.v("wind_gusts_10m", i), uv = o.v("uv_index", i);
        if (Double.isNaN(siente)) siente = o.v("temperature_2m", i);
        if (cielo == Escena.TORMENTA) { c.titulo = Idioma.t("Mejor a cubierto", "Better stay in"); c.cosa = Dibujo.PARAGUAS; }
        else if (cielo == Escena.NIEVE) { c.titulo = Idioma.t("Botas y guantes", "Boots and gloves"); c.cosa = Dibujo.GORRO; }
        else if (cielo == Escena.LLUVIA || llueve >= 50) { c.titulo = Idioma.t("Coge el paraguas", "Take an umbrella"); c.cosa = Dibujo.PARAGUAS; }
        else if (racha >= 60) { c.titulo = Idioma.t("Sujeta bien el gorro", "Hold on to your hat"); c.cosa = Dibujo.GORRO; }
        else if (siente < 4) { c.titulo = Idioma.t("Abrigo, gorro y bufanda", "Coat, hat and scarf"); c.cosa = Dibujo.GORRO; }
        else if (siente < 11) { c.titulo = Idioma.t("Abrigo y bufanda", "Coat and scarf"); c.cosa = Dibujo.BUFANDA; }
        else if (siente < 17) c.titulo = Idioma.t("Con chaqueta vas bien", "A jacket will do");
        else if (siente < 23) c.titulo = Idioma.t("Manga larga y poco más", "Long sleeves are enough");
        else if (siente < 31) { c.titulo = Idioma.t("Manga corta", "Short sleeves"); if (!noche) c.cosa = Dibujo.GAFAS; }
        else { c.titulo = Idioma.t("Agua y sombra", "Water and shade"); if (!noche) c.cosa = Dibujo.GAFAS; }
        if (uv >= 6 && c.cosa != Dibujo.PARAGUAS) { c.titulo += Idioma.t(", y crema solar", ", and sunscreen"); c.cosa = Dibujo.GAFAS; }
        c.duerme = noche && (h < 7 || h >= 23);
        c.detalle = Idioma.t("Sensación de ", "Feels like ") + Opciones.grados(ctx, siente) + ". " + salir(ctx, o, dia, ahora);
        return c;
    }

    /** Aviso corto si viene lluvia, nieve, tormenta, viento fuerte o mal aire en las próximas 12 h. */
    static String aviso(Context ctx, Tiempo.Datos o, int dia, int h, long ahora) {
        if (o == null || dia != o.dia(ahora)) return "";
        int hActual = o.hora(ahora);
        for (int paso = 1; paso <= 12; paso++) {
            int k = hActual + paso, d = dia;
            if (k >= 24) { k -= 24; d = dia + 1; }
            if (!o.vale(d)) break;
            int idx = o.pos(d, k), cod = (int) o.v("weather_code", idx), cielo = Escena.cieloDe(cod);
            double prob = o.v("precipitation_probability", idx), mm = o.v("precipitation", idx), racha = o.v("wind_gusts_10m", idx);
            String hora = Tiempo.horaCorta(k, ctx);
            if (cielo == Escena.TORMENTA)
                return Idioma.t("Aviso: tormenta prevista hacia las ", "Alert: storm expected around ") + hora + ".";
            if (cielo == Escena.NIEVE)
                return Idioma.t("Aviso: nieve prevista hacia las ", "Alert: snow expected around ") + hora + ".";
            if ((cielo == Escena.LLUVIA || prob >= 60 || (!Double.isNaN(mm) && mm >= 0.5)) && Escena.cieloDe((int) o.v("weather_code", o.pos(dia, hActual))) < Escena.LLUVIA) {
                String cant = !Double.isNaN(mm) && mm >= 0.1 ? " (" + Opciones.textoLluvia(ctx, mm) + ")" : "";
                return Idioma.t("Próxima lluvia hacia las ", "Rain expected around ") + hora + cant + ".";
            }
            if (!Double.isNaN(racha) && racha >= 60 && o.v("wind_gusts_10m", o.pos(dia, hActual)) < 50)
                return Idioma.t("Rachas fuertes (", "Strong gusts (") + Opciones.textoViento(ctx, racha) + Idioma.t(") hacia las ", ") around ") + hora + ".";
        }
        double aqi = o.aire("european_aqi", ahora);
        if (!Double.isNaN(aqi) && aqi > 60)
            return Idioma.t("Aviso: calidad del aire mala en este momento.", "Alert: poor air quality right now.");
        double uv = o.v("uv_index", o.pos(dia, h));
        if (!Double.isNaN(uv) && uv >= 8)
            return Idioma.t("UV muy alto a esta hora. Busca sombra y protección.", "Very high UV at this hour. Seek shade and protection.");
        return "";
    }

    /** Las tres horas seguidas de luz con mejor temperatura, menos lluvia y menos viento. */
    private static String salir(Context ctx, Tiempo.Datos o, int dia, long ahora) {
        int hoy = o.dia(ahora);
        if (dia < hoy) return "";
        int desde = o.hora(o.sale(dia)) + 1, hasta = o.hora(o.pone(dia) + 30 * Tiempo.MINUTO) - 1, mejor = -1;
        if (o.pone(dia) <= o.sale(dia)) { desde = 9; hasta = 20; }
        if (dia == hoy) desde = Math.max(desde, o.hora(ahora));
        double nota = -1e9;
        boolean seco = false;
        for (int h = desde; h + 3 <= hasta + 1; h++) {
            double n = 0;
            boolean s = true;
            for (int k = h; k < h + 3; k++) {
                int i = o.pos(dia, k);
                double t = o.v("apparent_temperature", i), p = o.v("precipitation_probability", i), r = o.v("wind_gusts_10m", i);
                if (Double.isNaN(t)) return "";
                boolean moja = o.v("weather_code", i) >= 51;
                n -= Math.abs(t - 21) + (moja ? 25 : 0) + (p > 0 ? p * .3 : 0) + (r > 30 ? (r - 30) * .4 : 0);
                if (moja || p >= 50) s = false;
            }
            if (n > nota) { nota = n; mejor = h; seco = s; }
        }
        if (mejor < 0) return dia == hoy ? Idioma.t("Por hoy ya queda poca luz.", "Not much daylight left today.") : "";
        String rato = Idioma.t("de\u00a0", "from\u00a0") + Tiempo.horaCorta(mejor, ctx) + Idioma.t(" a\u00a0", " to\u00a0") + Tiempo.horaCorta(mejor + 3, ctx);
        return seco ? Idioma.t("Para salir, mejor ", "Best time to go out: ") + rato + "." : Idioma.t("No se ve un rato seco; lo menos malo, ", "No dry spell in sight; least bad, ") + rato + ".";
    }
}
