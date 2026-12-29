package dev.nonit0.orilla;

/** Todos los dibujos pequeños de la app. Java puro, como Escena, para verlos en el PC. */
public final class Dibujo {
    // ---------- iconos del tiempo, 17x14 ----------
    public static Cuadro tiempo(int codigo, boolean noche) {
        Cuadro c = new Cuadro(17, 14);
        switch (Escena.cieloDe(codigo)) {
            case Escena.DESPEJADO: if (noche) luna(c, 8, 6.5f, 5.2f); else sol(c, 8, 7, 3.3f); break;
            case Escena.NUBES: if (noche) luna(c, 11, 4.5f, 4.4f); else sol(c, 11, 5, 2.6f); nube(c, 0, 6, Escena.NUBE, Escena.NUBE2); break;
            case Escena.CUBIERTO: nube(c, 4, 1, Escena.NUBE2, Escena.NUBE3); nube(c, 1, 5, Escena.NUBE, Escena.NUBE2); break;
            case Escena.NIEBLA:
                for (int i = 0; i < 4; i++) c.rect(i % 2 == 0 ? 2 : 4, 2 + i * 3, 11 - (i == 3 ? 3 : 0), 1, i % 2 == 0 ? 5 : 4);
                break;
            case Escena.LLUVIA:
                nube(c, 1, 0, Escena.NUBE, Escena.NUBE2);
                for (int i = 0; i < 4; i++) c.linea(4 + i * 3, 10 + i % 2, 3 + i * 3, 12 + i % 2, Escena.LLUEVE);
                break;
            case Escena.NIEVE:
                nube(c, 1, 0, Escena.NUBE, Escena.NUBE2);
                for (int i = 0; i < 4; i++) c.pon(3 + i * 3, 11 + i % 2 * 2, 5);
                c.pon(5, 13, 4).pon(11, 13, 4).pon(8, 11, 4);
                break;
            default:
                nube(c, 1, 0, Escena.NUBE2, Escena.NUBE3);
                c.filas(6, 7, false, "..66.", ".66..", "6666.", "..66.", ".66..", ".6...");
        }
        return c;
    }
    static void sol(Cuadro c, int x, int y, float r) {
        c.disco(x, y, r, Escena.SOL);
        int d = Math.round(r) + 2;
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
            if (i == 0 && j == 0) continue;
            float q = i != 0 && j != 0 ? .72f : 1;
            c.linea(x + i * d * q, y + j * d * q, x + i * (d + 1) * q, y + j * (d + 1) * q, Escena.GATO);
        }
    }
    static void luna(Cuadro c, float x, float y, float r) {
        for (int j = 0; j < c.h; j++) for (int i = 0; i < c.w; i++) {
            float a = i - x, b = j - y, m = a - r * .5f, n = b + r * .35f;
            if (a * a + b * b <= r * r && m * m + n * n > r * r * .72f) c.pon(i, j, 5);
        }
    }
    static void nube(Cuadro c, int x, int y, int luz, int sombra) {
        c.filas(x, y, false,
            ".....LLL.....".replace('L', (char) ('0' + luz)),
            "...LLLLLL....".replace('L', (char) ('0' + luz)),
            "..LLLLLLLLL..".replace('L', (char) ('0' + luz)),
            ".LLLLLLLLLLL.".replace('L', (char) ('0' + luz)),
            "LLLLLLLLLLLLL".replace('L', (char) ('0' + luz)),
            "LSLLSSLLLLSSL".replace('L', (char) ('0' + luz)).replace('S', (char) ('0' + sombra)),
            "SSSSSSSSSSSSS".replace('S', (char) ('0' + sombra)),
            ".SSSSSSSSSSS.".replace('S', (char) ('0' + sombra)));
    }

    // ---------- botones y señales ----------
    public static Cuadro play(int v) { return new Cuadro(7, 9).filas(0, 0, false, vv(v, "1......", "111....", "11111..", "1111111", "1111111", "11111..", "111....", "1......")); }
    public static Cuadro pausa(int v) { return new Cuadro(7, 9).rect(0, 0, 2, 8, v).rect(5, 0, 2, 8, v); }
    public static Cuadro chincheta(int v) { return new Cuadro(7, 9).filas(0, 0, false, vv(v, ".11111.", "1111111", "11...11", "11...11", "1111111", ".11111.", "..111..", "...1...")); }
    public static Cuadro gota(int v) { return new Cuadro(5, 7).filas(0, 0, false, vv(v, "..1..", "..1..", ".111.", "11111", "11111", ".111.")); }
    public static Cuadro chevron(int v, boolean abierto) {
        return abierto
            ? new Cuadro(7, 5).filas(0, 0, false, vv(v, "...1...", "..111..", ".11.11.", "11...11", "......."))
            : new Cuadro(7, 5).filas(0, 0, false, vv(v, ".......", "11...11", ".11.11.", "..111..", "...1..."));
    }
    public static Cuadro ampliar(int v) {
        return new Cuadro(9, 9).filas(0, 0, false, vv(v,
            "111...111", "1.......1", "1.......1", ".........", ".........", ".........", "1.......1", "1.......1", "111...111"));
    }
    public static Cuadro refrescar(int v) {
        return new Cuadro(9, 9).filas(0, 0, false, vv(v,
            "..11111..", ".1.....1.", "1......11", "1........", "1........", "1.......1", ".1.....1.", "..11111..", "........."));
    }
    /** Mini flecha direccional (17×14, mismo tamaño que los iconos del tiempo) para el modo Viento de la tira 24 h. */
    public static Cuadro flechaViento(float hacia) {
        Cuadro c = new Cuadro(17, 14);
        float cx = 8f, cy = 7f;
        for (int i = 0; i < 36; i++) {
            double z = i * Math.PI / 18;
            c.pon((int) Math.round(cx + Math.cos(z) * 6), (int) Math.round(cy + Math.sin(z) * 6), 3);
        }
        double z = Math.toRadians(hacia);
        float dx = (float) Math.sin(z), dy = -(float) Math.cos(z);
        for (int y = 0; y < 14; y++) for (int x = 0; x < 17; x++) {
            float a = (x - cx) * dx + (y - cy) * dy, b = Math.abs((x - cx) * dy - (y - cy) * dx);
            if (a >= 0.5f && a <= 4.8f && b <= (5.0f - a) * .65f) c.pon(x, y, Escena.ROJO);
            else if (a >= -4.2f && a < 0.5f && b <= 0.85f) c.pon(x, y, 5);
        }
        return c;
    }
    private static String[] vv(int v, String... f) {
        for (int i = 0; i < f.length; i++) f[i] = f[i].replace('1', (char) ('0' + v));
        return f;
    }

    // ---------- el gato de la orilla, 34x34 ----------
    public static final int NADA = 0, BUFANDA = 1, PARAGUAS = 2, GAFAS = 3, GORRO = 4;
    private static final String[] GATO = {
        "..0.......", ".080......", ".0880.....", ".089800000", ".088888899", "0888888889", "0888808888", "0888808888",
        "088888888;", "0888885555", ".088885555", "..00888888", "...0888888", "..08888855", "..08888555", "..08888555",
        ".088888555", ".088888555", ".085580555", "..00000000"};
    public static Cuadro gato(int cosa, boolean durmiendo, int n) {
        Cuadro c = new Cuadro(34, 34);
        int x = 5, y = 13;
        // cola, que se mueve despacio
        int q = n % 4 < 2 ? 0 : 1;
        c.filas(x + 18, y + 7 + q, false, "...00.", "..0880", "..0890", "..0880", ".0890.", "0880..", "880...", "90....");
        c.rect(x + 18, y + 15 + q, 2, 3 - q, Escena.GATO);
        c.filas(x, y, false, GATO).filas(x + 10, y, true, GATO);
        if (durmiendo || n == 3) {   // ojos cerrados
            c.pon(x + 5, y + 6, Escena.GATO).pon(x + 14, y + 6, Escena.GATO).rect(x + 4, y + 7, 3, 1, 0).rect(x + 13, y + 7, 3, 1, 0);
        }
        if (cosa == BUFANDA || cosa == GORRO) {
            c.rect(x + 3, y + 11, 14, 3, Escena.ROJO).rect(x + 12, y + 13, 3, 6, Escena.ROJO);
            for (int i = 0; i < 5; i++) c.rect(x + 4 + i * 3, y + 11, 1, 3, Escena.ROJO2);
            c.rect(x + 12, y + 15, 3, 1, Escena.ROJO2).rect(x + 12, y + 17, 3, 1, Escena.ROJO2);
        }
        if (cosa == GORRO) {
            c.disco(x + 9.5f, y - 3, 1.8f, 5);
            for (int j = 0; j < 5; j++) c.rect(x + 6 - Math.min(3, j), y - 2 + j, 8 + 2 * Math.min(3, j), 1, Escena.ROJO);
            c.rect(x + 2, y + 3, 16, 2, Escena.ROJO2);
            for (int i = 0; i < 8; i++) c.pon(x + 2 + i * 2, y + 4, 4);
        }
        if (cosa == GAFAS) {
            c.rect(x + 2, y + 6, 16, 1, 0).rect(x + 3, y + 6, 5, 3, 0).rect(x + 12, y + 6, 5, 3, 0).pon(x + 4, y + 7, 5).pon(x + 13, y + 7, 5);
        }
        if (cosa == PARAGUAS) {
            for (int i = -14; i <= 14; i++) {
                int alto = Math.round((float) Math.sqrt(196 - i * i) * .72f);
                for (int j = 0; j < alto; j++) c.pon(x + 11 + i, 11 - j, (i + 14) / 6 % 2 == 0 ? Escena.ROJO : Escena.ROJO2);
                if ((i + 14) % 6 == 0) c.pon(x + 11 + i, 11, -1);
            }
            c.rect(x + 11, 0, 1, 2, 5);
            c.rect(x + 20, 12, 1, 18, 5).pon(x + 19, 30, 5).pon(x + 18, 29, 5);
            return c;
        }
        // Sin paraguas sobra el hueco de arriba
        int quita = cosa == GORRO ? 8 : 12;
        return new Cuadro(34, 34 - quita).pega(c, 0, -quita);
    }

    // ---------- sol y luna ----------
    /** Recorrido del sol: sale y se pone en las fracciones a y b del día; f es el momento elegido. */
    public static Cuadro recorridoSol(int w, float a, float b, float f) {
        int h = 40, hor = 29;
        Cuadro c = new Cuadro(w, h);
        for (int x = 0; x < w; x++) {     // colinas y agua
            float q = x / (float) w;
            int m = Math.round(3 + 6 * Escena.fbm(q * 7, 5));
            c.rect(x, hor - m, 1, m, 1);
            if (Escena.azar(x, 7) > .5f) c.pon(x, hor - m - 1, 1);
        }
        c.rect(0, hor, w, 1, 2);
        for (int x = 0; x < w; x += 2) c.pon(x, solY(x / (float) w, a, b, hor), x / (float) w <= f ? Escena.SOL : 3);
        for (int y = hor + 2; y < h; y += 2) for (int x = 0; x < w; x++)
            if (Escena.ruido(x / 6f, y * 3) > .55f) c.pon(x, y, 1);
        int sx = Math.round(f * w), sy = solY(f, a, b, hor);
        boolean dia = f >= a && f <= b;
        c.disco(sx, sy, 5.4f, 0).disco(sx, sy, 4.3f, dia ? Escena.SOL : 3);
        if (dia) for (int y = hor + 1; y < h; y++) {
            int m = 2 + Math.round(Escena.azar(y, 3) * 4);
            if (y % 3 != 0) c.rect(sx - m, y, 2 * m, 1, Escena.GATO);
        }
        return c;
    }
    private static int solY(float q, float a, float b, int hor) {
        if (b <= a) return hor - 12;
        float medio = (a + b) / 2, semi = (float) Math.cos(Math.PI * (b - a));
        // coseno del ángulo horario menos el del horizonte: positivo de día
        float v = (float) Math.cos((q - medio) * 2 * Math.PI) - semi;
        return Math.round(hor - (v > 0 ? v / (1 - semi) * 23 : v / (1 + semi) * 7));
    }

    public static Cuadro luna(float fase) {
        return luna(new Cuadro(27, 27), 13, 13, 13, fase);
    }
    private static Cuadro luna(Cuadro c, int cx, int cy, int r, float fase) {
        float a = r / 11f;
        for (int y = -r; y <= r; y++) for (int x = -r; x <= r; x++) {
            if (x * x + y * y > r * r + r * .5f) continue;
            double borde = Math.sqrt(Math.max(0, r * r - y * y)) * Math.cos(fase * 2 * Math.PI);
            boolean nueva = fase < .034f || fase > .966f, ilum = !nueva && (Math.abs(fase - .5f) < .034f || (fase < .5f ? x >= borde : x <= -borde));
            boolean cr = Escena.crater(x, y, -3 * a, -4 * a, 3.4f * a) || Escena.crater(x, y, 4 * a, 2 * a, 2.6f * a)
                || Escena.crater(x, y, -4 * a, 5 * a, 1.8f * a) || Escena.crater(x, y, 3 * a, -6 * a, 1.5f * a);
            c.pon(x + cx, y + cy, ilum ? cr ? 4 : 5 : cr ? 1 : 2);
        }
        return c;
    }

    // ---------- medidores, 26 de alto ----------
    static final int MW = 46, MH = 26;
    /** Escalera de n peldaños con los primeros «lleno» encendidos (colores semánticos verde->rojo). */
    public static Cuadro escalera(int n, int lleno) {
        Cuadro c = new Cuadro(MW, MH);
        int an = (MW + 1) / n;
        for (int i = 0; i < n; i++) {
            int al = 5 + i * 18 / Math.max(1, n - 1);
            int tono = i < lleno ? nivel(i / (float) Math.max(1, n - 1)) : 2;
            c.rect(i * an, MH - 1 - al, an - 1, al, tono);
            // Si el valor es 0 (p. ej. UV 0 bajo), marca una base verde sutil en el primer peldaño
            if (lleno <= 0 && i == 0) c.rect(0, MH - 3, an - 1, 2, Escena.HOJA);
        }
        return c;
    }
    /** De verde a rojo según lo alto que esté el peldaño. */
    private static int nivel(float f) { return f < .30f ? Escena.HOJA : f < .55f ? Escena.SOL : f < .78f ? Escena.GATO : Escena.ROJO; }
    public static Cuadro tarro(float lleno, int n) {
        Cuadro c = new Cuadro(MW, MH);
        int x = 0, an = 24, sup = Math.round(MH - 3 - 17 * Math.max(0, Math.min(1, lleno)));
        c.rect(x + 3, 0, an - 6, 3, 3);
        c.rect(x + 1, 4, an - 2, MH - 5, 4).rect(x, 6, an, MH - 9, 4).rect(x + 1, 5, an - 2, MH - 7, 0);
        for (int i = x + 1; i < x + an - 1; i++) {
            int o = sup + (((i + n) / 3) % 2);
            for (int y = o; y < MH - 2; y++) c.pon(i, y, y == o ? 5 : Escena.LLUEVE);
        }
        c.rect(x + 3, 8, 1, 6, 5);
        return c;
    }
    /** Rosa de los vientos con marca «N» clara arriba; «hacia» es el rumbo al que sopla, en grados. */
    public static Cuadro brujula(float hacia) {
        Cuadro c = new Cuadro(MW, MH);
        float cx = 13.5f, cy = 14.5f;
        for (int i = 0; i < 80; i++) {
            double z = i * Math.PI / 40;
            int px = (int) Math.round(cx + Math.cos(z) * 10.5f);
            int py = (int) Math.round(cy + Math.sin(z) * 10.5f);
            if (py >= 5) c.pon(px, py, 3);
        }
        // Ticks en E, S y O
        c.pon(Math.round(cx + 8.5f), Math.round(cy), 4);
        c.pon(Math.round(cx - 8.5f), Math.round(cy), 4);
        c.pon(Math.round(cx), Math.round(cy + 8.5f), 4);
        // Letra "N" nítida de 4×5 arriba del aro
        c.filas(12, 0, false, vv(Escena.ROJO, "1..1", "11.1", "1.11", "1..1"));
        double z = Math.toRadians(hacia);
        float dx = (float) Math.sin(z), dy = -(float) Math.cos(z);
        for (int y = 4; y < 26; y++) for (int x = 2; x < 26; x++) {
            float a = (x - cx) * dx + (y - cy) * dy, b = Math.abs((x - cx) * dy - (y - cy) * dx);
            if (a >= 1 && a <= 8 && b <= (8.2f - a) * .62f) c.pon(x, y, Escena.ROJO);
            else if (a >= -7 && a < 1 && b <= 1.0f) c.pon(x, y, 4);
        }
        return c;
    }
    /** Barómetro de aguja, f de 0 a 1. */
    public static Cuadro barometro(float f) {
        Cuadro c = new Cuadro(MW, MH);
        float cx = 21, cy = 23;
        f = Math.max(0, Math.min(1, f));
        for (int i = 0; i <= 90; i++) {
            double z = Math.PI + i * Math.PI / 90;
            for (int r = 18; r <= 20; r++) c.pon((int) Math.round(cx + Math.cos(z) * r), (int) Math.round(cy + Math.sin(z) * r), i / 90f <= f ? 5 : 2);
        }
        double z = Math.PI + f * Math.PI;
        c.linea(cx, cy, cx + (float) Math.cos(z) * 14, cy + (float) Math.sin(z) * 14, 4).disco(cx, cy, 2.3f, 4);
        return c;
    }
    /** Tres sierras: se apagan las que quedan más lejos de lo que se ve. */
    public static Cuadro sierras(double km) {
        Cuadro c = new Cuadro(MW, MH);
        double[] lejos = {20, 8, 2};
        int[] tono = {3, 4, Escena.HOJA};
        for (int k = 0; k < 3; k++) for (int x = 0; x < MW; x++) {
            int a = Math.round(4 + (2 - k) * 6 + 9 * Escena.fbm(x / (9f + k * 3), 11 + k * 9));
            for (int y = MH - 1 - a; y < MH; y++) c.pon(x, y, km >= lejos[k] ? tono[k] : (x + y) % 3 == 0 ? 2 : -1);
        }
        return c;
    }
    /** Pluviómetro con gotas animadas cuando hay lluvia prevista. */
    public static Cuadro pluviometro(double mm, double prob, int n) {
        Cuadro c = new Cuadro(MW, MH);
        int x = 6, an = 16;
        float lleno = (float) Math.max(0, Math.min(1, mm > 0 ? Math.min(1, mm / 10.0) : prob / 160.0));
        int sup = Math.round(MH - 3 - 15 * lleno);
        c.rect(x - 1, 5, an + 2, 1, 4).rect(x, 6, an, MH - 7, 4).rect(x + 1, 6, an - 2, MH - 8, 0);
        for (int i = 1; i < 4; i++) c.rect(x + an - 4, MH - 3 - i * 4, 3, 1, 3);
        if (lleno > 0.02f) {
            for (int i = x + 1; i < x + an - 1; i++) {
                int o = sup + (((i + n) / 3) % 2);
                for (int y = o; y < MH - 2; y++) c.pon(i, y, y == o ? 5 : Escena.LLUEVE);
            }
        }
        if (prob >= 20 || mm > 0) {
            for (int k = 0; k < 3; k++) {
                int gx = 28 + k * 5, gy = 3 + ((n * 4 + k * 7) % 18);
                c.rect(gx, gy, 1, 3, k == 1 ? 5 : Escena.LLUEVE);
            }
        }
        return c;
    }
    /** Cobertura de nubes: hasta 33 %, sol; hasta 66 %, medio nublado; desde 67 %, nublado y sin sol. De noche, la luna con su fase; de día, fase negativa. */
    public static Cuadro nubosidad(double pct, float fase) {
        Cuadro c = new Cuadro(MW, MH);
        long f = Math.round(pct);
        if (f <= 33) { if (fase >= 0) luna(c, MW / 2, MH / 2, 9, fase); else sol(c, MW / 2, MH / 2, 5f); }
        else if (f <= 66) {
            if (fase >= 0) luna(c, 15, 9, 8, fase); else sol(c, 16, 9, 4f);
            nube(c, 18, 11, Escena.NUBE, Escena.NUBE2);
        } else {
            nube(c, 6, 5, Escena.NUBE2, Escena.NUBE3);
            nube(c, 24, 4, Escena.NUBE2, Escena.NUBE3);
            nube(c, 15, 11, Escena.NUBE, Escena.NUBE2);
        }
        return c;
    }
    /** Gráfica compacta de 8 bloques de 15 min de precipitación (próximas 2 h). */
    public static Cuadro barraLluvia15(int w, float[] mm15) {
        int cw = Math.max(32, w), ch = 22;
        Cuadro c = new Cuadro(cw, ch);
        c.rect(0, ch - 1, cw, 1, 2);
        if (mm15 == null || mm15.length == 0) return c;
        int n = mm15.length;
        float mx = 2f;
        for (float v : mm15) if (v > mx) mx = v;
        int paso = cw / n;
        int an = Math.max(2, paso - 3);
        for (int i = 0; i < n; i++) {
            int x = i * paso + 1;
            float v = Math.max(0f, mm15[i]);
            if (v < 0.08f) {
                c.rect(x, ch - 3, an, 1, 2);
            } else {
                int al = Math.max(3, Math.min(ch - 3, Math.round(v / mx * (ch - 4)) + 2));
                int col = v < 1.5f ? Escena.LLUEVE : v < 4f ? Escena.SOL : v < 8f ? Escena.GATO : Escena.ROJO;
                c.rect(x, ch - 1 - al, an, al, col);
                c.rect(x, ch - 1 - al, an, 1, 5);
            }
        }
        return c;
    }

    /** Olas pixel art animadas para sitios de costa (amplitud según altura en metros). */
    public static Cuadro oleaje(double metros, int paso) {
        Cuadro c = new Cuadro(MW, MH);
        float amp = (float) Math.max(1.2, Math.min(5.0, Double.isNaN(metros) ? 1.5 : metros * 1.8 + 0.8));
        for (int fila = 0; fila < 3; fila++) {
            int baseY = 9 + fila * 6;
            int col = fila == 0 ? 3 : fila == 1 ? Escena.LLUEVE : 4;
            for (int x = 0; x < MW; x++) {
                int y = baseY + Math.round((float) Math.sin((x + paso * (2 + fila)) * 0.28 + fila * 1.7) * (amp * (0.65f + fila * 0.2f)));
                c.pon(x, y, col);
                if (fila == 1 && y > 0 && (x + paso) % 7 == 0) c.pon(x, y - 1, 5);
                for (int fy = y + 1; fy < MH && fila == 2; fy++) c.pon(x, fy, 1);
            }
        }
        return c;
    }

    /** Tramo de temperaturas de un día dentro del rango de la semana. */
    public static Cuadro tramo(int w, float a, float b, float punto) {
        Cuadro c = new Cuadro(w, 4);
        c.rect(0, 1, w, 2, 2);
        int x0 = Math.round(a * (w - 3)), x1 = Math.round(b * (w - 3)) + 3;
        for (int x = x0; x < x1; x++) c.rect(x, 0, 1, 4, x < w * .34f ? Escena.LLUEVE : x < w * .67f ? Escena.SOL : Escena.GATO);
        if (punto >= 0) c.rect(Math.round(punto * (w - 3)), 0, 3, 4, 5);
        return c;
    }

    /** Un punto por sitio, con el que se está viendo en claro y más grande. Con «mas», al final va un «+». */
    static Cuadro puntos(int n, int cual, boolean mas) {
        Cuadro c = new Cuadro(n * 7 + (mas ? 8 : 0), 7);
        for (int i = 0; i < n; i++) {
            int x = i * 7 + 1;
            if (i == cual) c.rect(x, 1, 5, 5, 0).rect(x + 1, 0, 3, 7, 0).rect(x - 1, 2, 7, 3, 0).rect(x, 2, 5, 3, 5).rect(x + 1, 1, 3, 5, 5);
            else c.rect(x, 1, 5, 5, 0).rect(x + 1, 2, 3, 3, 4);
        }
        if (mas) {
            int x = n * 7 + 1, v = cual == n ? 5 : 4;
            c.rect(x + 1, 0, 5, 7, 0).rect(x, 1, 7, 5, 0).rect(x + 3, 1, 1, 5, v).rect(x + 1, 3, 5, 1, v);
            if (cual == n) c.rect(x + 2, 1, 3, 5, v).rect(x + 1, 2, 5, 3, v).pon(x + 2, 1, 0).pon(x + 4, 1, 0).pon(x + 2, 5, 0).pon(x + 4, 5, 0);
        }
        return c;
    }
    /** Huecos de las horas y de los días, para la pantalla de añadir. */
    static Cuadro huecos(int w) {
        Cuadro c = new Cuadro(w, 92);
        int v = Escena.PANEL, an = 21, n = Math.max(1, (w + 3) / (an + 3)), x = 0;
        for (int i = 0; i < n; i++) {
            int fin = Math.round((i + 1) * (w + 3) / (float) n) - 3;
            tabla(c, x, 0, fin - x, 36, v);
            x = fin + 3;
        }
        for (int i = 0; i < 3; i++) tabla(c, 0, 44 + i * 16, w, 14, v);
        return c;
    }
    private static void tabla(Cuadro c, int x, int y, int an, int al, int v) { c.rect(x + 1, y, an - 2, al, v).rect(x, y + 1, an, al - 2, v); }
}
