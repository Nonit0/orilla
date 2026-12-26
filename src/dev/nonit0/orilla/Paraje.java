package dev.nonit0.orilla;

/** Los paisajes que no son el lago: costa, ciudad, prado y desierto. Comparten con él cielo y textos; el agua, solo la costa. Java puro. */
final class Paraje {
    static final int LAGO = 0, COSTA = 1, CIUDAD = 2, CAMPO = 3, DESIERTO = 4, CUANTOS = 5;

    /**
     * El que le pega a un sitio. alturas: la del sitio y las de tres círculos de 8 puntos a 3, 7 y 12 km (el mar sale a 0).
     * habitantes y lluvia (mm al año), NaN si no se saben.
     */
    static int de(double[] alturas, double habitantes, double lluvia) {
        int mar = 0;
        double techo = alturas[0];
        for (int i = 0; i < alturas.length; i++) {
            if (i > 0 && i <= 16 && alturas[i] == 0) mar++;
            techo = Math.max(techo, alturas[i]);
        }
        if (habitantes >= 2_000_000) return CIUDAD;
        if (mar >= 3) return COSTA;
        if (habitantes >= 250_000) return CIUDAD;
        if (lluvia < 300) return DESIERTO;
        if (techo >= 1700 && techo - alturas[0] >= 600) return LAGO;
        return CAMPO;
    }

    static String nombre(int p) {
        switch (p) {
            case COSTA: return Idioma.t("Costa", "Coast");
            case CIUDAD: return Idioma.t("Ciudad", "City");
            case CAMPO: return Idioma.t("Prado", "Meadow");
            case DESIERTO: return Idioma.t("Desierto", "Desert");
            default: return Idioma.t("Lago", "Lake");
        }
    }

    static void pinta(Escena s, int n) {
        switch (s.e.paisaje) {
            case COSTA: costa(s, n); break;
            case CIUDAD: ciudad(s, n); break;
            case CAMPO: campo(s, n); break;
            default: desierto(s, n);
        }
    }
    private static float aire(Escena s) { return s.cerrado ? 2.2f : 3.0f; }
    private static boolean nieva(Escena s) { return s.e.cielo == Escena.NIEVE; }
    private static boolean luces(Escena s) { return s.noche || s.cerrado || s.e.momento == Escena.OCASO; }
    private static float suave(float a, float b, float x) { x = Math.max(0, Math.min(1, (x - a) / (b - a))); return x * x * (3 - 2 * x); }

    // ---------- costa ----------
    private static void costa(Escena s, int n) {
        int w = s.w, hor = s.horizonte;
        s.de = Escena.ROCA;
        for (int x = 0; x < w; x++) {      // cabo lejano
            float f = x / (float) w, a = hor * .17f * (1 - suave(.02f, .40f, f)) * (.75f + .5f * Escena.fbm(f * 14, 40));
            for (int y = hor - Math.round(a); y < hor && a >= 1; y++) s.pon(x, y, Escena.mezcla(aire(s), 2.1f, (hor - y) / (hor * .17f)) * s.k);
        }
        // acantilado con hierba encima
        int[] cima = new int[w];
        for (int x = 0; x < w; x++) {
            float f = x / (float) w, a = hor * .17f * suave(.60f, .74f, f) * (.86f + .3f * Escena.fbm(f * 11, 63));
            cima[x] = hor - Math.round(a);
            if (a < 1) continue;
            for (int y = cima[x]; y <= hor; y++) {
                float g = Escena.fbm(x / 3f, y / 6f + x / 11f);
                boolean hierba = y < cima[x] + 3 + g * 4;
                s.de = hierba ? Escena.BOSQUE : Escena.ROCA;
                float v = hierba ? (nieva(s) ? 4.6f : 2.5f + (g - .5f) * 2) : 2.7f + (g - .5f) * 3.4f - (hor - y < 2 ? 1.2f : 0);
                s.pon(x, y, v * s.k);
            }
        }
        // faro
        int fx = Math.round(w * .80f), base = cima[fx] + 1, libre = base - (s.techo + s.margen + s.altoNumero()) - 11, alto = Math.max(9, Math.min(libre, Math.round(hor * .25f))), media = alto > 18 ? 3 : 2;
        s.de = Escena.CASA;
        float blanco = s.noche ? 2.3f : s.cerrado ? 4 : 5, rojo = s.noche ? .8f : 1.3f;
        for (int j = 0; j < alto; j++) {
            int an = media + (j > alto * .55f ? 1 : 0), franja = j * 5 / alto;
            for (int i = -an; i <= an; i++) s.pon(fx + i, base - alto + j, (franja % 2 == 0 ? blanco : rojo) - (i > 0 ? .8f * s.k : 0));
        }
        s.rect(fx - media - 1, base - alto - 1, 2 * media + 3, 1, .3f);
        s.rect(fx - media + 1, base - alto - 5, 2 * media - 1, 4, luces(s) ? 5 : 3.2f);
        for (int j = 0; j < 3; j++) s.rect(fx - media + j, base - alto - 6 - j, 2 * (media - j) + 1, 1, rojo);
        // casita del farero
        s.rect(fx + 6, base - 5, 12, 6, blanco - .5f * s.k);
        for (int j = 0; j < 3; j++) s.rect(fx + 5 + j, base - 6 - j, 14 - 2 * j, 1, nieva(s) ? 5 : rojo);
        s.rect(fx + 11, base - 3, 2, 2, luces(s) ? 5 : .6f);
        if (s.noche || s.cerrado) haz(s, fx, base - alto - 3, n);

        s.de = Escena.AGUA; s.agua(n);
        if (!s.cerrado) s.estela(n);
        s.de = Escena.AGUA; olas(s, n);
        s.de = Escena.CASA; velero(s);
        orilla(s, n);
        if (s.e.tropical) { s.de = Escena.SUELO; palmera(s, Math.round(w * .07f), s.suelo + 1, Math.round((s.suelo - hor) * .9f) + 14, 0, 5); }
        s.de = Escena.SUELO; s.primerPlano(false);
    }
    /** La luz del faro, que gira: a un lado, de frente y al otro. */
    private static void haz(Escena s, int x0, int y0, int n) {
        int lado = n % 4 == 1 ? 1 : n % 4 == 3 ? -1 : 0, largo = Math.round(s.w * .34f);
        for (int d = 4; d < largo && lado != 0; d++) {
            int a = Math.round(1 + d * .13f), x = x0 + lado * d;
            for (int y = y0 - a; y <= y0 + a; y++) if (x >= 0 && x < s.w && y >= 0 && y < s.horizonte && s.m[y * s.w + x] == Escena.CIELO)
                s.t[y * s.w + x] = Math.min(4.6f, s.t[y * s.w + x] + 1.5f * (1 - d / (float) largo));
        }
    }
    private static void olas(Escena s, int n) {
        for (int y = s.horizonte + 3; y < s.suelo; y++) {
            float p = (y - s.horizonte) / (float) (s.suelo - s.horizonte);
            if (y % (p > .5f ? 6 : 4) != 0) continue;
            for (int x = 0; x < s.w; x++)
                if (Escena.ruido(x / (4 + 12 * p) + n * .22f, y * 7) > .70f) s.pon(x, y, (s.cerrado ? 3.8f : 4.4f) * (s.noche ? .75f : 1));
        }
    }
    private static void velero(Escena s) {
        int x = Math.round(s.w * .41f), y = s.horizonte + Math.round((s.suelo - s.horizonte) * .20f), a = Math.max(9, Math.round(s.horizonte * .15f));
        float v = s.noche ? 2.8f : 4.9f;
        for (int j = 0; j < a; j++) {
            s.rect(x + 1, y - a + j, 1 + j * 6 / a, 1, v);
            if (j > 2) s.rect(x - 1 - j * 4 / a, y - a + j, 1 + j * 4 / a, 1, v - .9f);
        }
        s.rect(x, y - a - 1, 1, a + 1, .3f);
        s.rect(x - 6, y + 1, 14, 1, 1.2f); s.rect(x - 5, y + 2, 11, 1, .6f);
    }
    /** Franja de arena con la espuma que va y viene. */
    private static void orilla(Escena s, int n) {
        int sube = n % 4 == 3 ? 1 : n % 4;
        for (int x = 0; x < s.w; x++) {
            float f = x / (float) s.w;
            int y0 = s.suelo - Math.round((s.suelo - s.horizonte) * .17f) - 6 - Math.round((float) Math.pow(Math.abs(f - .52f) * 2, 2) * 13 + 4 * Escena.fbm(f * 7, 88));
            s.de = Escena.ARENA;
            for (int y = y0; y < s.suelo + 1; y++) s.pon(x, y, (y < y0 + 3 ? 2.8f : 3.9f + (Escena.azar(x, y) - .5f)) * (s.noche ? .5f : s.cerrado ? .85f : 1));
            s.de = Escena.AGUA;
            s.rect(x, y0 - 1 + sube, 1, Escena.azar(x / 2, 4) > .4f ? 2 : 1, s.noche ? 3.4f : 5);
        }
    }

    // ---------- ciudad ----------
    /** Perfil de los rascacielos: centro, alto (en partes del horizonte), medio ancho y remate (0 plano, 1 escalonado con antena, 2 en cuña, 3 aguja). */
    private static final float[][] TORRES = {
        {.04f, .40f, 6, 0}, {.13f, .55f, 6, 2}, {.225f, .44f, 7, 0}, {.315f, .74f, 6, 3}, {.41f, .47f, 6, 0}, {.495f, .50f, 7, 1},
        {.59f, .42f, 6, 2}, {.675f, .35f, 7, 0}, {.77f, .43f, 6, 1}, {.86f, .33f, 7, 0}, {.95f, .40f, 6, 2}};
    private static int alto(Escena s) { return s.suelo - s.horizonte; }
    private static int calleArriba(Escena s) { return s.horizonte + Math.max(2, Math.round(alto(s) * .12f)); }
    private static int calleAbajo(Escena s) { return s.suelo - Math.max(6, Math.round(alto(s) * .28f)); }

    private static void ciudad(Escena s, int n) {
        int w = s.w, hor = s.horizonte;
        float ancho = Math.max(.75f, w / 195f);
        s.de = Escena.EDIFICIO;
        for (int x = 0, i = 0; x < w; i++) {     // bloques del fondo, comidos por el aire
            int an = Math.round((8 + Escena.azar(i, 201) * 9) * ancho), a = Math.round(hor * (.30f + .22f * Escena.azar(i, 202)));
            s.rect(x, hor - a, an, a, Escena.mezcla(aire(s), 2.4f, .35f) * s.k);
            x += an + (Escena.azar(i, 203) > .6f ? 3 : 0);
        }
        // Bajo los números las torres se quedan cortas para que se lean
        int tope = hor - (s.techo + s.margen + s.altoNumero()) - 6;
        for (int i = 0; i < TORRES.length; i++) {
            float[] t = TORRES[i];
            int cx = Math.round(t[0] * w), m = Math.round(t[2] * ancho), a = Math.round(t[1] * hor), tipo = (int) t[3];
            if (cx + m > s.inicioNumeros() - 3) a = Math.min(a, tope - (tipo == 1 ? 12 : 4));
            else if (s.conBarras) a = Math.min(a, hor - s.techo - s.margen - 25 - (tipo == 3 ? 2 * m + 9 : tipo == 1 ? 9 : m) + (i % 3) * 2);      // y las otras, por debajo del nombre
            torre(s, cx, m, Math.max(12, a), tipo, 1.3f + .8f * Escena.azar(i, 213), i, n);
        }
        tiendas(s);
        calle(s, n);
        if (!s.vivo) for (Vivo v : trafico(s, n / 4f, false)) estampa(s, v);
        farolas(s);
    }
    private static void torre(Escena s, int cx, int m, int a, int tipo, float v, int i, int n) {
        int hor = s.horizonte, y0 = hor - a;
        if (tipo == 1) {
            bloque(s, cx - m + 3, a, 2 * m - 5, v, i, true);
            bloque(s, cx - m, Math.round(a * .72f), 2 * m + 1, v, i + 40, true);
        } else bloque(s, cx - m, a, 2 * m + 1, v, i, tipo == 0);
        s.de = Escena.EDIFICIO;
        if (tipo == 0) { s.rect(cx - m + 2, y0 - 2, 4, 2, v * s.k); s.rect(cx + 1, y0 - 4, 1, 4, v * s.k); }
        if (tipo == 2) for (int j = 0; j < m; j++) s.rect(cx - m, y0 - j - 1, 2 * m + 1 - j * 2, 1, (v + (j == m - 1 || nieva(s) ? 1.6f : .3f)) * s.k);
        if (tipo == 3) for (int j = 0; j < m * 2; j++) { int q = m - 1 - j / 2; s.rect(cx - q, y0 - j - 1, 2 * q + 1, 1, (v + (j % 4 == 0 ? 1.5f : .5f)) * s.k); }
        if (tipo == 1 || tipo == 3) {
            int pie = y0 - (tipo == 3 ? m * 2 : 0);
            s.rect(cx, pie - 8, 1, 8, 1.1f * s.k);
            if (luces(s) && (n + i) % 4 < 2) s.fija(cx, pie - 9, Escena.ROJO);
        }
    }
    private static void bloque(Escena s, int x, int alto, int an, float v, int i, boolean tejado) {
        int y0 = s.horizonte - alto;
        s.de = Escena.EDIFICIO;
        for (int y = y0; y < s.horizonte; y++) for (int q = 0; q < an; q++) s.pon(x + q, y, (v + (q >= an * 2 / 3 ? -.6f : 0) + (q == 0 ? .7f : 0)) * s.k);
        if (tejado) s.rect(x, y0, an, 1, nieva(s) ? 5 : (v + 1.2f) * s.k);
        boolean enciende = luces(s);
        for (int y = y0 + 3; y < s.horizonte - 3; y += 4) for (int q = 2; q < an - 2; q += 3) {
            float z = Escena.azar(i * 31 + q, y - y0 + 300);
            if (enciende && z > (s.noche ? .5f : .68f)) { s.de = Escena.CASA; s.rect(x + q, y, 1, 2, z > .8f ? 5 : 4); }
            else { s.de = Escena.EDIFICIO; s.rect(x + q, y, 1, 2, s.noche ? .25f : v - 1.1f + (z > .75f ? 2.6f : 0)); }
        }
    }
    /** Los bajos, con toldos y escaparates, y los árboles de la acera de enfrente. */
    private static void tiendas(Escena s) {
        int hor = s.horizonte;
        int[] toldo = s.noche ? new int[]{Escena.ROJO2, Escena.GATO2, 3} : new int[]{Escena.ROJO, Escena.SOL, Escena.HOJA, Escena.LLUEVE};
        for (int x = -3, i = 0; x < s.w; i++) {
            int an = 13 + Math.round(Escena.azar(i, 241) * 7), c = toldo[i % toldo.length];
            s.de = Escena.ARENA; s.rect(x, hor - 9, an, 10, (2.2f + Escena.azar(i, 242) * 1.2f) * s.k);
            s.de = Escena.CASA; s.rect(x + 2, hor - 5, an - 4, 5, luces(s) ? 4.6f : 1.2f);
            s.de = Escena.EDIFICIO; s.rect(x + an / 2, hor - 5, 1, 6, .5f);
            for (int q = 1; q < an - 1; q++) { s.fija(x + q, hor - 7, nieva(s) ? Escena.NUBE : c); s.fija(x + q, hor - 6, q / 2 % 2 == 0 ? c : s.noche ? Escena.NUBE3 : Escena.NUBE); }
            x += an;
        }
    }
    private static void calle(Escena s, int n) {
        int a = calleArriba(s), b = calleAbajo(s), w = s.w;
        float dia = s.noche ? .55f : s.cerrado ? .85f : 1;
        boolean moja = s.e.cielo == Escena.LLUVIA || s.e.cielo == Escena.TORMENTA;
        for (int y = s.horizonte; y < s.h; y++) for (int x = 0; x < w; x++) {
            boolean calzada = y >= a && y < b;
            float v = calzada ? 1.35f + (Escena.azar(x, y) - .5f) * .35f : 3.3f + (Escena.azar(x / 2, y) - .5f) * .3f;
            if (nieva(s)) v += calzada ? .9f : 1.4f;
            if (y == a - 1 || y == b) v = calzada ? v : 4.4f;                        // bordillos
            if (y > b && (x + (y - b)) % 11 == 0) v -= .7f;                            // losas
            if (calzada && y == (a + b) / 2 && b - a >= 14 && x % 12 < 6) v = 4.2f;    // línea de carril
            v *= dia;
            if (calzada && (moja || s.noche)) {        // el asfalto devuelve las luces
                float luz = s.lee(x + Math.round((Escena.ruido(x / 5f, y + n) - .5f) * 4), 2 * s.horizonte - y - 1);
                v = Math.max(v, luz * (moja ? .55f : .32f));
            }
            s.de = y < s.suelo ? Escena.EDIFICIO : Escena.CIELO;
            s.pon(x, y, y < s.suelo ? v : 0);
        }
        // paso de cebra, abierto hacia quien mira
        s.de = Escena.EDIFICIO;
        for (int y = a + 1; y < b - 1; y++) for (int q = 0; q < 5; q++) {
            float p = (y - a) / (float) (b - a);
            int g = p > .5f ? 4 : 3, x = Math.round(w * .70f + (q - 2) * (6 + 3 * p));
            s.rect(x - g / 2, y, g, 1, 4.3f * dia);
        }
    }
    private static void farolas(Escena s) {
        int b = calleAbajo(s), alto = Math.round(alto(s) * .8f) + 8;
        for (float f : new float[]{.10f, .90f}) {
            int x = Math.round(s.w * f), y = b + 3 - alto, lado = f < .5f ? 1 : -1;
            s.de = Escena.SUELO;
            for (int j = 0; j < alto; j++) { s.pon(x, y + j, .2f); s.fijo(x, y + j); }
            for (int j = 0; j < 6; j++) { s.pon(x + lado * j, y, .2f); s.fijo(x + lado * j, y); }
            s.rect(x - 1, b, 3, 3, .2f);
            s.de = Escena.CASA;
            for (int j = 0; j < 4; j++) { s.pon(x + lado * (4 + j), y + 1, luces(s) ? 5 : 3); s.fijo(x + lado * (4 + j), y + 1); }
            if (!s.noche) continue;
            for (int j = 2; j < alto - 2; j++) for (int i = -j / 3 - 2; i <= j / 3 + 2; i++) {       // cono de luz
                int px = x + lado * 6 + i, py = y + j;
                if (px >= 0 && py >= 0 && px < s.w && py < s.suelo) s.t[py * s.w + px] = Math.min(4.4f, s.t[py * s.w + px] + .8f * (1 - j / (float) alto));
            }
        }
    }

    // ---------- prado ----------
    private static void campo(Escena s, int n) {
        int w = s.w, hor = s.horizonte, al = alto(s);
        s.de = Escena.ROCA;
        for (int x = 0; x < w; x++) {      // sierra al fondo
            float f = x / (float) w, a = hor * (.24f + .20f * (float) Math.exp(-Math.pow((f - .16f) / .15f, 2)) + (Escena.fbm(f * 9, 140) - .5f) * .16f);
            for (int y = hor - Math.round(a); y <= hor; y++) s.pon(x, y, Escena.mezcla(aire(s), 2.2f, (hor - y) / a) * s.k);
        }
        colina(s, .27f, .55f, .30f, 151, 3.3f);
        colina(s, .20f, .98f, .34f, 152, 2.9f);
        colina(s, .16f, .06f, .36f, 153, 2.5f);
        s.de = Escena.CASA; s.casa(n);
        // prado
        for (int y = hor; y < s.h; y++) for (int x = 0; x < w; x++) {
            float p = (y - hor) / (float) al;
            float v = 3.25f - .75f * p + (Escena.fbm(x / (16f + 26 * p), y / (3f + 5 * p)) - .5f) * 2.1f;
            if (Escena.azar(x, y / 2) > .90f) v -= .8f;
            if (nieva(s)) v = 4.55f + (v - 3) * .3f;
            s.de = nieva(s) ? Escena.ROCA : Escena.BOSQUE; s.pon(x, y, v * s.k);
        }
        // margaritas y amapolas
        if (!nieva(s)) for (int i = 0; i < w * al / 75; i++) {
            float p = (float) Math.sqrt(Escena.azar(i, 251));
            int x = Math.round(Escena.fbm(i * 1.7f, 252) * 1.6f * w - .3f * w + Escena.azar(i, 253) * 14), y = hor + 3 + Math.round(p * (al - 6));
            int c = i % 5 == 0 ? (s.noche ? Escena.ROJO2 : Escena.ROJO) : i % 5 < 3 ? (s.noche ? Escena.NUBE3 : Escena.NUBE) : (s.noche ? Escena.GATO2 : Escena.SOL);
            s.fija(x, y, c); if (p > .75f) { s.fija(x + 1, y, c); s.fija(x, y - 1, c); }
        }
        valla(s);
        roble(s, Math.round(w * .13f), hor + Math.round(al * .34f), Math.round(Math.min(46, hor * .40f)));
        if (!s.vivo) for (Vivo v : cabras(s, n / 4f, false)) estampa(s, v);
        s.de = Escena.SUELO; s.primerPlano(false);
        // la hierba oscura tapa las flores
        for (int y = s.suelo - 25; y < s.h; y++) for (int x = 0; x < w; x++) if (y >= s.suelo + 4 || s.lee(x, y) == 0) s.fijo(x, y);
    }
    private static void colina(Escena s, float alto, float centro, float ancho, int semilla, float v) {
        s.de = Escena.BOSQUE;
        for (int x = 0; x < s.w; x++) {
            float f = x / (float) s.w, d = (f - centro) / ancho;
            float a = s.horizonte * alto * ((float) Math.exp(-d * d) + (Escena.fbm(f * 4, semilla) - .5f) * .2f);
            for (int y = s.horizonte - Math.round(a); y <= s.horizonte; y++) {
                float b = (s.horizonte - y) / Math.max(1, a), q = v + b * .8f - (d > 0 ? d * .5f : 0) + (Escena.fbm(x / 9f, y / 2.5f + semilla) - .5f) * 1.1f;
                s.de = nieva(s) ? Escena.ROCA : Escena.BOSQUE;
                s.pon(x, y, (nieva(s) ? 4.1f + b * .6f : q) * s.k);
            }
            s.de = Escena.BOSQUE;
            // setos y árboles sueltos en la ladera
            if (Escena.azar(x, semilla) > .93f && a > 6) copa(s, x, s.horizonte - a * (.25f + .6f * Escena.azar(x, semilla + 1)), 1.6f + 1.4f * Escena.azar(x, semilla + 2), 1.1f);
        }
    }
    private static void valla(Escena s) {
        int y = s.horizonte + Math.round(alto(s) * .16f), a = Math.max(5, Math.round(alto(s) * .15f));
        s.de = Escena.CASA;
        float v = s.noche ? 1.2f : s.cerrado ? 3 : 3.8f;
        for (int x = Math.round(s.w * .30f); x < s.w; x++) {
            int cae = Math.round(2 * (float) Math.sin(x / 26f));
            s.pon(x, y - a + 2 + cae, v); s.pon(x, y - a / 2 + 1 + cae, v - .7f);
            if (x % 10 == 0) for (int j = 0; j <= a; j++) { s.pon(x, y - j + cae, v + .4f); s.pon(x + 1, y - j + cae, v - 1.2f); }
        }
    }
    private static void roble(Escena s, int x, int base, int alto) {
        s.de = nieva(s) ? Escena.ROCA : Escena.BOSQUE;
        for (int i = -alto / 2; i <= alto / 2; i++) for (int j = -2; j <= 2; j++)       // sombra
            if (i * i / (float) (alto * alto / 4) + j * j / 5f < 1) s.pon(x + i + 4, base + j, (nieva(s) ? 3 : 1.4f) * s.k);
        s.de = Escena.CASA;
        for (int j = 0; j < alto * .55f; j++) { int g = j < 3 ? 3 : 2; for (int i = -g; i <= g; i++) s.pon(x + i, base - j, i < 0 ? 1 * s.k : .3f); }
        s.de = Escena.BOSQUE;
        float r = alto * .27f;
        copa(s, x - r * 1.0f, base - alto * .56f, r * .85f, 1.3f);
        copa(s, x + r * 1.1f, base - alto * .54f, r * .8f, 1.0f);
        copa(s, x, base - alto * .74f, r, 1.7f);
    }
    private static void copa(Escena s, float cx, float cy, float r, float v) {
        for (int y = Math.round(-r); y <= r; y++) for (int x = Math.round(-r * 1.25f); x <= r * 1.25f; x++) {
            float d = (float) Math.sqrt(x * x / 1.5f + y * y) / r + (Escena.azar(Math.round(cx) + x, y + 400) - .5f) * .35f;
            if (d > 1) continue;
            float luz = v + (x < 0 ? .5f : -.3f) - y / r * .9f;
            boolean blanca = nieva(s) && y < -r * .3f;
            if (blanca) luz = 4.8f;
            s.de = blanca ? Escena.ROCA : Escena.BOSQUE;
            s.pon(Math.round(cx) + x, Math.round(cy) + y, Math.max(.1f, luz * s.k + (Escena.azar(x + 50, Math.round(cx) + y) > .8f ? .8f * s.k : 0)));
        }
    }

    // ---------- desierto ----------
    private static void desierto(Escena s, int n) {
        int w = s.w, hor = s.horizonte, al = alto(s);
        mesa(s, .70f, .98f, .24f, 183, .35f);
        duna(s, .20f, .12f, .30f, 191);
        duna(s, .15f, .86f, .32f, 192);
        pueblo(s);
        // Mar de dunas: cada cresta tapa a la anterior y tiene su cara en sombra
        s.de = Escena.ARENA;
        for (int c = 0; c < 4; c++) for (int x = 0; x < w; x++) {
            float f = x / (float) w, z = c * 2.1f + .6f, onda = (float) Math.sin(f * (7.5f - c) + z);
            int y0 = hor + (c == 0 ? 0 : Math.round(al * (.02f + .25f * c) - onda * al * .11f));
            float sube = (float) Math.cos(f * (7.5f - c) + z);      // de qué lado mira la ladera
            for (int y = y0; y < s.h; y++) {
                float b = (y - y0) / (float) al;
                float v = 3.9f - b * 1.2f;
                if (c > 0 && sube < -.15f && b < .07f - sube * .16f) v = 2.35f;
                else if (y == y0 && c > 0) v = 4.9f;
                if (Escena.ruido(x / 8f + y * .7f, y * 1.4f) > .72f) v -= .45f;
                if (nieva(s)) v = Math.max(v, 3.4f) + .8f;
                s.pon(x, y, v * (s.noche ? .5f : s.cerrado ? .85f : 1));
            }
        }
        s.de = Escena.BOSQUE;
        int libre = hor + Math.round(al * .2f) - (s.techo + s.margen + s.altoNumero()) - 4;
        float e = Math.min(1.25f, hor / 95f), v = s.noche ? .5f : 1.2f;
        float[][] p = {{.055f, .10f, 34}, {.125f, .22f, 46}, {.80f, .06f, 27}, {.875f, .20f, 44}, {.955f, .10f, 35}};
        for (int i = 0; i < p.length; i++) {
            int x = Math.round(w * p[i][0]), base = hor + Math.round(al * p[i][1]), a = Math.min(Math.round(e * p[i][2]), libre + Math.round(al * (p[i][1] - .2f)));
            s.de = Escena.ARENA;
            for (int q = 0; q < a * .7f; q++) s.rect(x + q, base + 1 + q / 6, 2, 1, s.noche ? .9f : 2.2f);       // sombra tumbada
            s.de = Escena.BOSQUE;
            for (int q = -4; q <= 4; q++) s.rect(x + q, base - Math.round(Escena.azar(q + 9, i) * 4), 1, 4, v);
            palmera(s, x, base + 1, Math.max(12, a), v, i);
        }
        if (!s.vivo) for (Vivo c : camellos(s, n / 4f, false)) estampa(s, c);
        // primer plano: una duna lisa en sombra, con dos pitas
        for (int x = 0; x < w; x++) {
            float f = x / (float) w;
            int y0 = s.suelo - Math.round((float) Math.pow(Math.abs(f - .55f) * 2, 2) * 12 + 2 + 2 * (float) Math.sin(f * 9));
            for (int y = y0; y < s.h; y++) { s.de = y < s.suelo + 4 ? Escena.SUELO : Escena.CIELO; s.pon(x, y, 0); }
        }
        s.de = Escena.SUELO;
        pita(s, Math.round(w * .06f), s.suelo - 7, Math.round(al * .26f) + 4);
        pita(s, Math.round(w * .95f), s.suelo - 7, Math.round(al * .20f) + 4);
    }
    /** Casas cuadradas de adobe, unas detrás de otras: centro, alto, ancho y si llevan torre. */
    private static void pueblo(Escena s) {
        float[][] c = {{.27f, .20f, 15}, {.36f, .29f, 13}, {.45f, .22f, 18}, {.54f, .33f, 11}, {.63f, .21f, 16},
                       {.22f, .11f, 17}, {.315f, .15f, 15}, {.41f, .12f, 19}, {.50f, .16f, 14}, {.585f, .12f, 17}, {.675f, .10f, 14}};
        float g = Math.max(.8f, s.w / 195f), luz = s.noche ? 1.7f : s.cerrado ? 3.2f : 4.3f, vent = luces(s) ? 5 : .5f;
        for (int i = 0; i < c.length; i++) {
            int an = Math.round(c[i][2] * g), a = Math.max(6, Math.round(c[i][1] * s.horizonte)), x = Math.round(c[i][0] * s.w) - an / 2, y0 = s.horizonte - a;
            boolean detras = i < 5;
            float v = luz - (detras ? .9f : 0) * s.k - Escena.azar(i, 261) * .5f * s.k;
            s.de = Escena.ARENA;
            s.rect(x, y0, an, a + 1, v);
            s.rect(x + an - Math.max(3, an / 4), y0, Math.max(3, an / 4), a + 1, v - 1.2f * s.k);
            s.rect(x - 1, y0 - 1, an + 2, 2, nieva(s) ? 5 : v + .5f * s.k);      // pretil
            if (i % 3 == 0) s.rect(x + 3, y0 - 4, 5, 3, v - .5f * s.k);          // cuarto de la azotea
            for (int q = 2; q < an - 5; q += 5) for (int y = y0 + 4; y < s.horizonte - (detras ? 8 : 6); y += 7)
                if (Escena.azar(i * 7 + q, y - y0) > .25f) { s.de = Escena.CASA; s.rect(x + q, y, 2, 3, Escena.azar(q, i) > .3f ? vent : .6f); }
            if (detras) continue;
            s.de = Escena.CASA; s.rect(x + an / 2 - 2, s.horizonte - 5, 3, 6, .5f);
            if (i % 2 == 0) for (int q = 0; q < 8; q++) s.fija(x + an / 2 - 5 + q, s.horizonte - 6, q / 2 % 2 == 0 ? (s.noche ? Escena.ROJO2 : Escena.ROJO) : s.noche ? Escena.NUBE3 : Escena.NUBE);
        }
    }

    // ---------- lo que se mueve ----------
    /** Un dibujo suelto encima del paisaje. */
    static final class Vivo {
        final Cuadro c; final int x, y;
        Vivo(Cuadro c, float x, float y) { this.c = c; this.x = Math.round(x); this.y = Math.round(y) - c.h; }
    }
    /** Si ese paisaje tiene coches, gente o animales animados encima. */
    static boolean tieneVivos(int paisaje) {
        return paisaje == CIUDAD || paisaje == CAMPO || paisaje == DESIERTO;
    }
    /** En la app se dibujan aparte, en el segundo en que se esté; en el widget van dentro de sus 4 fotogramas. */
    static java.util.List<Vivo> vivos(Escena s, double segundos) {
        switch (s.e.esqueleto ? LAGO : s.e.paisaje) {
            case CIUDAD: return trafico(s, segundos, true);
            case CAMPO: return cabras(s, segundos, true);
            case DESIERTO: return camellos(s, segundos, true);
            default: return java.util.Collections.emptyList();
        }
    }
    private static void estampa(Escena s, Vivo v) {
        for (int j = 0; j < v.c.h; j++) for (int i = 0; i < v.c.w; i++) {
            int t = v.c.lee(i, j), x = v.x + i, y = v.y + j;
            if (t < 0) continue;
            s.de = Escena.CIELO; s.pon(x, y, t == 0 ? 0 : 1); s.fija(x, y, t);
        }
    }
    /** Filas de letras a dibujo: cada letra de «clave» vale el tono de su posición en «tonos». */
    private static Cuadro dibujo(boolean espejo, String clave, int[] tonos, String... f) {
        Cuadro c = new Cuadro(f[0].length(), f.length);
        for (int j = 0; j < c.h; j++) for (int i = 0; i < c.w; i++) {
            int q = clave.indexOf(f[j].charAt(i));
            if (q >= 0) c.pon(espejo ? c.w - 1 - i : i, j, tonos[q]);
        }
        return c;
    }
    private static float vuelta(double x, float p) { return (float) (x - Math.floor(x / p) * p); }

    private static final String[] COCHE = {
        ".....CCCCCCC......",
        "....CvvvCvvvC.....",
        "...CvvvvCvvvvC....",
        "rCCCCCCCCCCCCCCCCl",
        "CCCCCCCCCCCCCCCCCC",
        "DDkkkDDDDDDDkkkDDD",
        "..kgk.......kgk...",
        "...k.........k...."};
    private static final String[] TAXI = {
        ".......ll.........",
        ".....CCCCCCC......",
        "....CvvvCvvvC.....",
        "...CvvvvCvvvvC....",
        "rCCCCCCCCCCCCCCCCl",
        "CkCkCkCkCkCkCkCkCC",
        "DDkkkDDDDDDDkkkDDD",
        "..kgk.......kgk...",
        "...k.........k...."};
    private static final String[] AUTOBUS = {
        ".CCCCCCCCCCCCCCCCCCCCCCCCCCC.",
        "CCCCCCCCCCCCCCCCCCCCCCCCCCCCC",
        "CvvvvCvvvvCvvvvCvvvvCvvvvCvvv",
        "CvvvvCvvvvCvvvvCvvvvCvvvvCvvv",
        "CvvvvCvvvvCvvvvCvvvvCvvvvCvvv",
        "CCCCCCCCCCCCCCCCCCCCCCCCCCCCC",
        "rCCCCCCCCCCCCCCCCCCCCCCCCCCCl",
        "DDDDDDDDDDDDDDDDDDDDDDDDDDDDD",
        "DDDkkkDDDDDDDDDDDDDDDDkkkDDDD",
        "...kgk................kgk....",
        "....k..................k....."};
    private static Cuadro coche(Escena s, int i, boolean izquierda) {
        int[][] c = s.noche ? new int[][]{{Escena.GATO, Escena.GATO2}, {Escena.ROJO2, 1}, {3, 2}, {Escena.NUBE3, 2}} :
            new int[][]{{Escena.SOL, Escena.GATO}, {Escena.ROJO, Escena.ROJO2}, {Escena.LLUEVE, 2}, {Escena.NUBE, Escena.NUBE2}};
        int[] q = c[i % 4];
        String[] f = i % 4 == 0 ? TAXI : i % 7 == 5 ? AUTOBUS : COCHE;
        return dibujo(izquierda, "CDvkglr", new int[]{q[0], q[1], luces(s) ? 5 : 1, 0, Escena.NUBE3, luces(s) ? 5 : Escena.NUBE, Escena.ROJO}, f);
    }
    private static Cuadro persona(Escena s, int i, boolean paso, boolean izquierda) {
        int[] ropa = s.noche ? new int[]{Escena.ROJO2, 3, Escena.GATO2, Escena.NUBE3} : new int[]{Escena.ROJO, Escena.LLUEVE, Escena.SOL, Escena.HOJA, Escena.NUBE};
        int[] pelo = {0, Escena.GATO2, 1, Escena.ROJO2}, piel = {4, Escena.GATO, 4};
        int[] t = {pelo[i % 4], piel[i % 3], ropa[i * 3 % ropa.length], 0, Escena.ROJO, Escena.ROJO2};
        boolean llueve = s.e.cielo == Escena.LLUVIA || s.e.cielo == Escena.TORMENTA;
        java.util.List<String> f = new java.util.ArrayList<>();
        if (llueve) java.util.Collections.addAll(f, "..RRRR..", ".RRRRRR.", "RRMRRMRR", "....m...");
        java.util.Collections.addAll(f, "...oo...", "...ss...", "..tttt..", "..tttt..", "..tttt..", "...tt...", "...pp...");
        if (paso) java.util.Collections.addAll(f, "..p.p...", "..p..p.."); else java.util.Collections.addAll(f, "...pp...", "...pp...");
        for (int j = 0; j < f.size(); j++) f.set(j, f.get(j).replace('m', 'p'));
        return dibujo(izquierda, "ostpRM", t, f.toArray(new String[0]));
    }
    private static java.util.List<Vivo> trafico(Escena s, double t, boolean app) {
        java.util.List<Vivo> r = new java.util.ArrayList<>();
        int a = calleArriba(s), b = calleAbajo(s), w = s.w;
        boolean dos = b - a >= 14;
        // En el widget todos los de un carril son iguales: así el cuarto fotograma enlaza con el primero
        for (int c = dos ? 0 : 1; c < 2; c++) {
            boolean izq = c == 0;
            int y = izq ? a + Math.round((b - a) * .46f) : b - 1;
            if (app) {
                float p = w + 70 + c * 40; int m = Math.max(2, Math.round(p / 62));
                for (int i = 0; i < m; i++) {
                    float x = vuelta(p / m * (i + .3f * Escena.azar(i, 271 + c)) + (izq ? -1 : 1) * t * (izq ? 17 : 23), p) - 35;
                    r.add(new Vivo(coche(s, i * 3 + c * 5 + (izq ? 1 : 0), izq), x, y));
                }
            } else for (float x = vuelta((izq ? -t : t) * 60 + c * 21, 60) - 60; x < w; x += 60) r.add(new Vivo(coche(s, izq ? 1 : 0, izq), x, y));
        }
        // la gente de esta acera
        int alto = s.suelo - b, m = Math.max(3, w / 24);
        for (int i = 0; i < m; i++) {
            boolean izq = i % 2 == 0;
            float vel = 4 + 3 * Escena.azar(i, 281), p = w + 20, x0 = p / m * (i + .6f * Escena.azar(i, 282));
            int y = b + 3 + Math.round((alto - 4) * Escena.azar(i, 283));
            float x = app ? vuelta(x0 + (izq ? -1 : 1) * t * vel, p) - 10 : x0 - 6 + (int) Math.round(t * 4) % 2;
            r.add(new Vivo(persona(s, i, (int) Math.floor(t * (app ? 2.6 : 4) + i) % 2 == 0, izq), x, y));
        }
        r.sort((p, q) -> Integer.compare(p.y + p.c.h, q.y + q.c.h));
        return r;
    }

    private static final String[] PASTA = {
        "........................",
        "........................",
        "......................W.",
        ".....................WW.",
        "......ccWWWWWWWWWWWWWW..",
        ".....cccWWWWWWWWWWWWWWg.",
        "....ccccWWWWWWWWWWWWWWg.",
        ".h.ccccgWWWWWWWWWWWWWWg.",
        "hh.cccggWWWWWWWWWWWWWWg.",
        "h.hccc..gWWWWWWWWWWWgg..",
        "hhcccee.gWWggggggggWWg..",
        ".ccccc..WW.gg.....WWgg..",
        "cdccc...WW.gg.....W..gg.",
        "cccc....WW.gg.....WW.gg.",
        ".Wb.....WW.gg.....WW.gg.",
        "..b.....kk.kk.....kk.kk."};
    private static final String[] MIRA = {
        ".....hh.................",
        "....h.hh................",
        "...hh..h................",
        "...hhcc.................",
        "..ccccee................",
        ".cdcccce.............W..",
        "ccccccc..............WW.",
        ".ccccccWWWWWWWWWWWWWWW..",
        "..bcccccWWWWWWWWWWWWWWg.",
        "..b.ccccWWWWWWWWWWWWWWg.",
        ".....cccWWWWWWWWWWWWWWg.",
        "......cgWWWWWWWWWWWWWWg.",
        ".......ggWWWWWWWWWWWgg..",
        "........gWWggggggggWWg..",
        "........WW.gg.....WWgg..",
        "........WW.gg.....W..gg.",
        "........WW.gg.....WW.gg.",
        "........WW.gg.....WW.gg.",
        "........kk.kk.....kk.kk."};
    private static final String[] ANDA = {
        ".....hh.................",
        "....h.hh................",
        "...hh..h................",
        "...hhcc.................",
        "..ccccee................",
        ".cdcccce.............W..",
        "ccccccc..............WW.",
        ".ccccccWWWWWWWWWWWWWWW..",
        "..bcccccWWWWWWWWWWWWWWg.",
        "..b.ccccWWWWWWWWWWWWWWg.",
        ".....cccWWWWWWWWWWWWWWg.",
        "......cgWWWWWWWWWWWWWWg.",
        ".......ggWWWWWWWWWWWgg..",
        "........gWWggggggggWWg..",
        ".......WW...gg...WW.gg..",
        ".......WW...gg...WW..gg.",
        "......WW.....gg.WW...gg.",
        "......WW.....gg.WW....gg",
        "......kk.....kk.kk....kk"};
    private static final String[] CABRITO = {
        "hh........",
        "ccc.....W.",
        ".cccWWWWW.",
        "...cWWWWW.",
        "...WWWWWg.",
        "...W.g.W.g",
        "...k.k.k.k"};
    private static Cuadro cabra(Escena s, String[] f, boolean espejo) {
        return dibujo(espejo, "Wgchkdbe", s.noche ? new int[]{Escena.NUBE2, Escena.NUBE3, Escena.ROJO2, Escena.NUBE3, 0, 0, Escena.NUBE2, 1} : new int[]{Escena.NUBE, Escena.NUBE2, Escena.GATO2, Escena.NUBE3, 0, 0, Escena.NUBE, Escena.ROJO2}, f);
    }
    private static java.util.List<Vivo> cabras(Escena s, double t, boolean app) {
        java.util.List<Vivo> r = new java.util.ArrayList<>();
        int w = s.w, y = s.horizonte + Math.round(alto(s) * .80f);
        float izq = w * .40f, der = w * .64f;
        r.add(new Vivo(cabra(s, CABRITO, false), w * .82f, s.horizonte + alto(s) * .42f));
        if (w > 150) r.add(new Vivo(cabra(s, CABRITO, true), w * .33f + (app ? (int) (t / 7) % 2 : 0), s.horizonte + alto(s) * .50f));
        if (!app) {
            int n = Math.round((float) t * 4);
            r.add(new Vivo(cabra(s, n == 3 ? MIRA : PASTA, false), w * .50f - (n == 1 ? 1 : 0), y));
            return r;
        }
        // Pasta, levanta la cabeza, cruza y vuelve
        double q = t % 44; boolean vuelve = q >= 22; if (vuelve) q -= 22;
        float x = vuelve ? izq : der; String[] f;
        if (q < 9) { f = PASTA; x += q % 1.2 < .5 ? 1 : 0; }
        else if (q < 12) f = MIRA;
        else if (q < 14) f = PASTA;
        else { x += (vuelve ? der - izq : izq - der) * (float) (q - 14) / 8; f = q % .8 < .4 ? ANDA : MIRA; }
        r.add(new Vivo(cabra(s, f, vuelve), x, y));
        return r;
    }

    private static final String[] CAMELLO = {
        ".cc..................",
        "cccc.......rr........",
        "ccdcc.....rrrr.......",
        "...cc....rrrrrr......",
        "...cc...crrrrrrc.....",
        "...ccc.ccrrrrrrccc...",
        "....cccccccrrccccccc.",
        ".....ccccccccccccccdc",
        "......cccccccccccccdd",
        ".......ccccccccccccd.",
        ".......cc.dd...cc.dd.",
        ".......cc.dd...cc.dd."};
    private static java.util.List<Vivo> camellos(Escena s, double t, boolean app) {
        java.util.List<Vivo> r = new java.util.ArrayList<>();
        int y = s.horizonte + Math.round(alto(s) * .56f), m = s.w > 150 ? 3 : 2;
        int[] manta = {Escena.ROJO, Escena.LLUEVE, Escena.SOL}, noche = {Escena.ROJO2, 3, Escena.GATO2};
        float p = s.w + 30;
        for (int i = 0; i < m; i++) {
            float x = app ? vuelta(s.w * .42f + i * 27 - t * 5, p) - 24 : s.w * .30f + i * 27;
            boolean paso = (int) Math.floor(app ? t * 2 + i : t * 4 + i) % 2 == 0;
            String[] f = java.util.Arrays.copyOf(CAMELLO, CAMELLO.length + 4);
            for (int j = 0; j < 4; j++) f[CAMELLO.length + j] = paso ? (j < 2 ? "......cc..dd..cc...dd" : ".....cc....d.cc.....d").substring(0, 21) : ".......c..d....c..d..";
            r.add(new Vivo(dibujo(false, "crd", s.noche ? new int[]{Escena.GATO2, noche[i], 1} : new int[]{Escena.GATO2, manta[i], Escena.ROJO2}, f), x, y + (paso ? 0 : 0)));
        }
        return r;
    }
    private static void mesa(Escena s, float a, float b, float alto, int semilla, float cerca) {
        s.de = Escena.ARENA;
        for (int x = 0; x < s.w; x++) {
            float f = x / (float) s.w, c = (a + b) / 2, m = (b - a) / 2, d = Math.abs(f - c) / m;
            float borde = d + (Escena.ruido(f * 60, semilla) - .5f) * .14f;
            // pared casi recta y, al pie, el talud
            float h = borde < .72f ? 1 - .05f * Escena.ruido(f * 40, semilla + 1) : borde < .84f ? 1 - (borde - .72f) / .12f * .5f : .5f * Math.max(0, 1 - (borde - .84f) / .75f);
            float t = h * alto * s.horizonte;
            for (int y = s.horizonte - Math.round(t); y <= s.horizonte && t >= 1; y++) {
                float q = (s.horizonte - y) / (alto * s.horizonte);
                boolean sol = (f < c) == (s.solX < c * s.w);
                float v = (sol ? 3.1f : 1.9f) + (Escena.fbm(x / 2.5f, y / 9f + semilla) - .5f) * 1.7f - ((y + semilla) % 7 == 0 && q > .4f ? .7f : 0);
                if (nieva(s) && y - s.horizonte + Math.round(t) < 3) v = 5;
                s.pon(x, y, Escena.mezcla(aire(s), v, .25f + q * 1.5f * cerca) * s.k);
            }
        }
    }
    private static void duna(Escena s, float alto, float centro, float ancho, int semilla) {
        s.de = Escena.ARENA;
        for (int x = 0; x < s.w; x++) {
            float f = x / (float) s.w, d = (f - centro) / ancho;
            float a = s.horizonte * alto * (float) Math.exp(-d * d * (d > 0 ? 2.2f : 1)) + s.horizonte * .035f * (1 + (float) Math.sin(f * 17 + semilla));
            for (int y = s.horizonte - Math.round(a); y <= s.horizonte; y++) {
                float b = (s.horizonte - y) / Math.max(1, a);
                boolean sombra = d > (1 - b) * .55f - .02f && d < 1.4f;
                float onda = Escena.ruido(x / 7f + y * .8f, y * 1.3f) > .66f ? -.4f : 0;
                s.pon(x, y, (nieva(s) ? 4.7f : sombra ? 2.5f + onda : 3.9f + onda + b * .3f) * s.k);
            }
        }
    }
    static void palmera(Escena s, int x, int base, int alto, float v, int i) {
        float curva = (Escena.azar(i, 231) - .35f) * alto * .28f;
        int cx = x, cy = base - alto;
        for (int j = 0; j <= alto; j++) {
            float f = j / (float) alto;
            cx = x + Math.round(curva * f * f);
            s.rect(cx, base - j, alto > 28 ? 2 : 1, 1, v * .5f + (j % 3 == 0 ? .5f * v : 0));
        }
        float r = alto * .36f + 2;
        for (int q = 0; q < 9; q++) {
            double z = -Math.PI * (q + .0) / 8;
            float dx = (float) Math.cos(z), dy = (float) Math.sin(z) * .75f;
            for (int j = 0; j <= r * 2; j++) {
                float f = j / (r * 2), px = cx + dx * r * f, py = cy + dy * r * f + r * (q % 2 == 0 ? .62f : .38f) * f * f;
                s.pon(Math.round(px), Math.round(py), v + (dy < -.3f ? .7f * v : 0));
                if (f > .2f && f < .95f) s.pon(Math.round(px), Math.round(py) + 1, v * .7f);
                if (f > .35f && f < .85f && j % 2 == 0) s.pon(Math.round(px), Math.round(py) + 2, v * .6f);
            }
        }
    }
    /** Pita: hojas en punta que salen del mismo sitio. */
    private static void pita(Escena s, int x, int base, int r) {
        for (int q = 0; q < 9; q++) {
            double z = -Math.PI * (q + .5) / 9;
            for (int j = 0; j <= r; j++) {
                float f = j / (float) r;
                int g = f < .55f ? 1 : 0;
                s.rect(Math.round(x + (float) Math.cos(z) * j) - g, Math.round(base + (float) Math.sin(z) * j), 1 + 2 * g, 1, 0);
            }
        }
    }
}
