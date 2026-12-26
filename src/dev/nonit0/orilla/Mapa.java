package dev.nonit0.orilla;

/**
 * Mapa de lluvia regional en pixel art, a partir de una rejilla de 7×7 puntos de Open-Meteo.
 * Java puro (sin Android) para poder probarlo en el PC.
 */
public final class Mapa {
    public static final int N = 7, PUNTOS = N * N, HORAS = 12;
    /** Mitad del lado del mapa en kilómetros (aprox. 200 × 200 km). */
    public static final double RADIO_KM = 100.0;

    /** Dibuja el mapa de lluvia en un array ARGB de tamaño w×h (idealmente cuadrado 1:1). */
    public static int[] pinta(int w, int h, float[] relieve, float[] mm, float[] prob,
                              boolean enProb, int[] pal, int[][] rampas, boolean noche, int paso) {
        int[] px = new int[w * h];
        float base = noche ? .38f : .52f;
        // Rango de alturas de la tierra para marcar colinas y sierras
        float minAlt = 99999, maxAlt = -99999;
        boolean hayRelieve = relieve != null && relieve.length == PUNTOS;
        if (hayRelieve) for (float a : relieve) if (!Float.isNaN(a) && a > .5f) {
            if (a < minAlt) minAlt = a;
            if (a > maxAlt) maxAlt = a;
        }
        if (minAlt > maxAlt) hayRelieve = false;
        float rangoAlt = Math.max(80f, maxAlt - minAlt);
        boolean hayLluvia = mm != null && mm.length == PUNTOS;
        boolean hayProb = prob != null && prob.length == PUNTOS;

        int aguaBase = rampas[Escena.AGUA][noche ? 1 : 2];
        int aguaOnda = rampas[Escena.AGUA][noche ? 2 : 3];
        int aguaCosta = rampas[Escena.AGUA][noche ? 3 : 4];
        int tierra0 = rampas[Escena.BOSQUE][noche ? 0 : 1];
        int tierra1 = rampas[Escena.BOSQUE][noche ? 1 : 2];
        int tierra2 = rampas[Escena.ROCA][noche ? 1 : 2];
        int tierra3 = rampas[Escena.ROCA][noche ? 2 : 3];

        for (int y = 0; y < h; y++) {
            float gy = y / (float) Math.max(1, h - 1) * (N - 1);
            for (int x = 0; x < w; x++) {
                float gx = x / (float) Math.max(1, w - 1) * (N - 1);
                float dither = Escena.BAYER[(y & 3) * 4 + (x & 3)] / 16f;
                int c;
                if (hayRelieve) {
                    float alt = muestrea(relieve, gx, gy);
                    if (Float.isNaN(alt)) {
                        c = mezcla(pal[0], pal[1], base * .6f + dither * .15f);
                    } else if (alt <= 1.2f) {
                        // Mar: azul oscuro con reflejos suaves animados
                        float r = Escena.ruido(x / 6f + paso * .35f, y / 2.2f);
                        c = r > .72f ? aguaOnda : aguaBase;
                    } else if (alt <= 18f) {
                        // Borde de costa claro
                        c = dither > .55f ? tierra0 : aguaCosta;
                    } else {
                        float rel = (alt - minAlt) / rangoAlt;
                        float lvl = rel * 2.4f + (dither - .5f) * .45f;
                        if (lvl < .7f) c = tierra0;
                        else if (lvl < 1.35f) c = tierra1;
                        else if (lvl < 2.0f) c = tierra2;
                        else c = tierra3;
                        // Sutil línea de cota topográfica
                        int banda = (int) Math.floor(alt / 300f);
                        float altIzq = x > 0 ? muestrea(relieve, (x - 1) / (float) Math.max(1, w - 1) * (N - 1), gy) : Float.NaN;
                        if (x > 0 && y > 0 && !Float.isNaN(altIzq) && banda != (int) Math.floor(altIzq / 300f))
                            c = mezcla(c, pal[0], .35f);
                    }
                } else {
                    c = mezcla(pal[0], pal[1], base * .6f + dither * .15f);
                }

                // Retícula discreta de 3×3
                if ((x == w / 3 || x == w * 2 / 3 || y == h / 3 || y == h * 2 / 3) && ((x + y) & 1) == 0)
                    c = mezcla(c, pal[4], .18f);

                // Capa de precipitación (mm/h) o probabilidad (%)
                if (enProb && hayProb) {
                    float p = muestrea(prob, gx, gy);
                    if (Float.isNaN(p)) {
                        // Sin datos: rayado diagonal sutil para no confundirlo con 0 %
                        if (((x + y) & 3) == 0) c = mezcla(c, pal[3], .38f);
                    } else if (p >= 12f) {
                        float q = Math.min(1f, (p - 12f) / 88f);
                        int rCol = q < .35f ? pal[Escena.LLUEVE]
                                 : q < .68f ? mezcla(pal[Escena.LLUEVE], pal[5], .28f)
                                 : q < .85f ? pal[Escena.GATO]
                                 : pal[Escena.ROJO];
                        float alfa = q < .25f ? .45f : q < .55f ? .70f : .88f;
                        if (dither < alfa) c = rCol;
                    }
                } else if (hayLluvia) {
                    float v = muestrea(mm, gx, gy);
                    if (Float.isNaN(v)) {
                        // Sin datos: rayado diagonal sutil para no confundirlo con 0 mm
                        if (((x + y) & 3) == 0) c = mezcla(c, pal[3], .38f);
                    } else if (v >= 0.08f) {
                        int rCol;
                        float alfa;
                        if (v < .4f) {
                            rCol = pal[Escena.LLUEVE];
                            alfa = .42f + (v - .08f) / .32f * .28f;
                        } else if (v < 1.5f) {
                            rCol = pal[Escena.LLUEVE];
                            alfa = .82f;
                        } else if (v < 4f) {
                            rCol = pal[Escena.SOL];
                            alfa = .88f;
                        } else if (v < 8f) {
                            rCol = pal[Escena.GATO];
                            alfa = .92f;
                        } else {
                            rCol = pal[Escena.ROJO];
                            alfa = .95f;
                        }
                        if (dither < alfa) c = rCol;
                    }
                }
                px[y * w + x] = 0xff000000 | c;
            }
        }

        // Onda circular desde el centro (radar retro, misma escala en horizontal y vertical)
        int cx = w / 2, cy = h / 2;
        int radio = 6 + (paso * 5) % Math.max(12, Math.min(w, h) / 2 - 4);
        int colOnda = 0xff000000 | pal[5];
        for (int i = 0; i < 36; i++) {
            double a = i * Math.PI / 18;
            int ox = cx + (int) Math.round(Math.cos(a) * radio);
            int oy = cy + (int) Math.round(Math.sin(a) * radio);
            if ((i & 1) == 0 && ox > 1 && oy > 1 && ox < w - 2 && oy < h - 2) {
                px[oy * w + ox] = 0xff000000 | mezcla(px[oy * w + ox] & 0xffffff, colOnda & 0xffffff, .28f);
            }
        }

        // Cruz de mira suave en el punto del usuario
        for (int d = -5; d <= 5; d++) if (Math.abs(d) >= 2) {
            pon(px, w, h, cx + d, cy, 0xff000000 | pal[0]);
            pon(px, w, h, cx, cy + d, 0xff000000 | pal[0]);
        }
        // Chincheta en el centro
        Cuadro pin = Dibujo.chincheta(5);
        pega(px, w, h, pin, cx - pin.w / 2, cy - pin.h + 1, pal, true);

        // Barra de escala abajo a la izquierda (~50 km, válida en horizontal y vertical al ser 1:1)
        int escAn = Math.max(14, Math.round(w * 50f / (float) (RADIO_KM * 2)));
        int ex = 4, ey = h - 5;
        for (int x = ex - 1; x <= ex + escAn + 1; x++) pon(px, w, h, x, ey + 1, 0xff000000 | pal[0]);
        for (int x = ex; x <= ex + escAn; x++) pon(px, w, h, x, ey, 0xff000000 | pal[5]);
        pon(px, w, h, ex, ey - 1, 0xff000000 | pal[5]);
        pon(px, w, h, ex + escAn, ey - 1, 0xff000000 | pal[5]);

        // Indicador "N" (norte) arriba a la derecha
        int nx = w - 9, ny = 4;
        String[] nPix = {"1...1", "11..1", "1.1.1", "1..11", "1...1"};
        for (int j = 0; j < nPix.length; j++) for (int i = 0; i < 5; i++) {
            if (nPix[j].charAt(i) == '1') {
                pon(px, w, h, nx + i + 1, ny + j + 1, 0xff000000 | pal[0]);
                pon(px, w, h, nx + i, ny + j, 0xff000000 | pal[5]);
            }
        }

        return px;
    }

    /** Cuadro compacto con el mapa para usarlo también desde PC o pruebas. */
    public static void pega(int[] px, int w, int h, Cuadro q, int ox, int oy, int[] pal, boolean sombra) {
        for (int j = 0; j < q.h; j++) for (int i = 0; i < q.w; i++) {
            int v = q.t[j * q.w + i];
            if (v < 0) continue;
            if (sombra) pon(px, w, h, ox + i, oy + j + 1, 0xff000000 | pal[0]);
            pon(px, w, h, ox + i, oy + j, 0xff000000 | pal[v]);
        }
    }

    private static void pon(int[] px, int w, int h, int x, int y, int c) {
        if (x >= 0 && y >= 0 && x < w && y < h) px[y * w + x] = c;
    }

    /** Interpolación bilineal sobre una rejilla de N×N puntos (fila 0 = norte). Ignora NaN. */
    public static float muestrea(float[] g, float gx, float gy) {
        gx = Math.max(0f, Math.min(N - 1.001f, gx));
        gy = Math.max(0f, Math.min(N - 1.001f, gy));
        int x0 = (int) gx, y0 = (int) gy;
        float fx = gx - x0, fy = gy - y0;
        float a = g[y0 * N + x0], b = g[y0 * N + x0 + 1];
        float c = g[(y0 + 1) * N + x0], d = g[(y0 + 1) * N + x0 + 1];
        if (!Float.isNaN(a) && !Float.isNaN(b) && !Float.isNaN(c) && !Float.isNaN(d)) {
            float top = a + (b - a) * fx, bot = c + (d - c) * fx;
            return top + (bot - top) * fy;
        }
        float wa = (1 - fx) * (1 - fy), wb = fx * (1 - fy), wc = (1 - fx) * fy, wd = fx * fy;
        float sum = 0f, wsum = 0f;
        if (!Float.isNaN(a)) { sum += a * wa; wsum += wa; }
        if (!Float.isNaN(b)) { sum += b * wb; wsum += wb; }
        if (!Float.isNaN(c)) { sum += c * wc; wsum += wc; }
        if (!Float.isNaN(d)) { sum += d * wd; wsum += wd; }
        return wsum > 0f ? sum / wsum : Float.NaN;
    }

    /** Máximo valor válido en la rejilla de N×N puntos, o NaN si faltan todos los datos. */
    public static float max(float[] g) {
        if (g == null) return Float.NaN;
        float m = Float.NaN;
        for (float v : g) if (!Float.isNaN(v) && (Float.isNaN(m) || v > m)) m = v;
        return m;
    }

    private static int mezcla(int a, int b, float f) {
        f = Math.max(0f, Math.min(1f, f));
        int r = 0;
        for (int d = 0; d < 24; d += 8) {
            int ca = a >> d & 255, cb = b >> d & 255;
            r |= Math.round(ca + (cb - ca) * f) << d;
        }
        return r;
    }
}
