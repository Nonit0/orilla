package dev.nonit0.orilla;

/**
 * Mapa de lluvia regional en pixel art, a partir de una rejilla de 7×7 puntos de Open-Meteo
 * (con relieve, viento, anillos de distancia, cardinales N/S/E/O, escala etiquetada y punto
 * de inspección) o de un cuadro real de radar Doppler (RainViewer -2 h).
 * Java puro (sin Android) para poder probarlo en el PC.
 */
public final class Mapa {
    public static final int N = 7, PUNTOS = N * N, HORAS = 12;
    /** Mitad del lado de la rejilla regional en kilómetros (~110 × 110 km, paso ~18 km). */
    public static final double RADIO_KM = 55.0;
    /** Tamaño de la rejilla pixel art por tesela cartográfica (64×64 = bloques 4×4 de Esri). */
    public static final int TILE_PX = 64;

    /** Sobrecarga compatible con las pruebas de PC existentes. */
    public static int[] pinta(int w, int h, float[] relieve, float[] mm, float[] prob,
                              boolean enProb, int[] pal, int[][] rampas, boolean noche, int paso) {
        return pinta(w, h, relieve, mm, prob, enProb, pal, rampas, noche, paso, null, null, RADIO_KM, null, -1, -1);
    }

    /**
     * Dibuja el mapa regional en un array ARGB de tamaño w×h (1:1).
     * - Si {@code radarIntensidad} no es null (longitud w*h, valores 0..5), pinta el radar real
     *   Doppler de RainViewer sobre el relieve pixel art.
     * - Si {@code focoX, focoY} >= 0, dibuja la mira del punto inspeccionado por el usuario.
     */
    public static int[] pinta(int w, int h, float[] relieve, float[] mm, float[] prob,
                              boolean enProb, int[] pal, int[][] rampas, boolean noche, int paso,
                              float[] vientoDir, float[] vientoVel, double radioKm,
                              byte[] radarIntensidad, int focoX, int focoY) {
        int[] px = new int[w * h];
        float base = noche ? .36f : .50f;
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
        boolean hayRadar = radarIntensidad != null && radarIntensidad.length == w * h;

        int aguaBase = rampas[Escena.AGUA][noche ? 1 : 2];
        int aguaOnda = rampas[Escena.AGUA][noche ? 2 : 3];
        int aguaCosta = rampas[Escena.AGUA][noche ? 3 : 4];
        int tierra0 = rampas[Escena.BOSQUE][noche ? 0 : 1];
        int tierra1 = rampas[Escena.BOSQUE][noche ? 1 : 2];
        int tierra2 = rampas[Escena.ROCA][noche ? 1 : 2];
        int tierra3 = rampas[Escena.ROCA][noche ? 2 : 3];

        int cx = w / 2, cy = h / 2;
        float rMedio = Math.min(w, h) * 0.25f; // 50 % del radio (ej. 50 km)
        float rExt = Math.min(w, h) * 0.46f;   // ~92 % del radio (ej. ~92 km)

        for (int y = 0; y < h; y++) {
            float gy = y / (float) Math.max(1, h - 1) * (N - 1);
            for (int x = 0; x < w; x++) {
                float gx = x / (float) Math.max(1, w - 1) * (N - 1);
                float dither = Escena.BAYER[(y & 3) * 4 + (x & 3)] / 16f;
                int c;
                if (hayRelieve) {
                    float alt = muestrea(relieve, gx, gy);
                    if (Float.isNaN(alt)) {
                        c = mezcla(pal[0], pal[1], base * .58f + dither * .14f);
                    } else if (alt <= 1.2f) {
                        float r = Escena.ruido(x / 6f + paso * .35f, y / 2.2f);
                        c = r > .74f ? aguaOnda : aguaBase;
                    } else if (alt <= 18f) {
                        c = dither > .55f ? tierra0 : aguaCosta;
                    } else {
                        float rel = (alt - minAlt) / rangoAlt;
                        float lvl = rel * 2.4f + (dither - .5f) * .42f;
                        if (lvl < .7f) c = tierra0;
                        else if (lvl < 1.35f) c = tierra1;
                        else if (lvl < 2.0f) c = tierra2;
                        else c = tierra3;
                        int banda = (int) Math.floor(alt / 300f);
                        float altIzq = x > 0 ? muestrea(relieve, (x - 1) / (float) Math.max(1, w - 1) * (N - 1), gy) : Float.NaN;
                        if (x > 0 && y > 0 && !Float.isNaN(altIzq) && banda != (int) Math.floor(altIzq / 300f))
                            c = mezcla(c, pal[0], .30f);
                    }
                } else {
                    c = mezcla(pal[0], pal[1], base * .58f + dither * .14f);
                }

                // Anillos concéntricos de distancia (50 % y ~92 % del radio) en punteado muy sutil
                float distC = (float) Math.hypot(x - cx, y - cy);
                if ((Math.abs(distC - rMedio) < 0.65f || Math.abs(distC - rExt) < 0.65f) && ((x + y) & 1) == 0) {
                    c = mezcla(c, pal[4], .26f);
                } else if ((x == cx || y == cy) && ((x + y) & 3) == 0) {
                    c = mezcla(c, pal[4], .14f);
                }

                // Capa de lluvia: Radar Doppler real (RainViewer) o previsión suavizada orgánica (Open-Meteo)
                if (hayRadar) {
                    int lvl = radarIntensidad[y * w + x] & 0xff;
                    if (lvl > 0) {
                        int rCol = lvl <= 2 ? pal[Escena.LLUEVE]
                                 : lvl == 3 ? pal[Escena.SOL]
                                 : lvl == 4 ? pal[Escena.GATO]
                                 : pal[Escena.ROJO];
                        float alfa = lvl == 1 ? .52f : lvl == 2 ? .76f : lvl == 3 ? .86f : .94f;
                        if (dither < alfa) c = rCol;
                    }
                } else if (enProb && hayProb) {
                    float p = muestreaSuave(prob, gx, gy);
                    if (Float.isNaN(p)) {
                        if (((x + y) & 3) == 0) c = mezcla(c, pal[3], .35f);
                    } else {
                        // Perturbación orgánica sutil en los bordes para evitar manchas circulares rígidas
                        float org = (Escena.fbm(x / 10f + paso * 0.08f, y / 10f) - .5f) * 8f;
                        float pe = p + org;
                        if (pe >= 14f) {
                            float q = Math.min(1f, (pe - 14f) / 86f);
                            int rCol = q < .35f ? pal[Escena.LLUEVE]
                                     : q < .65f ? pal[Escena.SOL]
                                     : q < .84f ? pal[Escena.GATO]
                                     : pal[Escena.ROJO];
                            float alfa = q < .25f ? .45f : q < .55f ? .72f : .88f;
                            if (dither < alfa) c = rCol;
                        }
                    }
                } else if (hayLluvia) {
                    float v = muestreaSuave(mm, gx, gy);
                    if (Float.isNaN(v)) {
                        if (((x + y) & 3) == 0) c = mezcla(c, pal[3], .35f);
                    } else {
                        float org = (Escena.fbm(x / 9f + paso * 0.1f, y / 9f) - .5f) * 0.16f;
                        float ve = v + (v > 0.04f ? org : 0f);
                        if (ve >= 0.08f) {
                            int rCol;
                            float alfa;
                            if (ve < .4f) {
                                rCol = pal[Escena.LLUEVE];
                                alfa = .44f + (ve - .08f) / .32f * .28f;
                            } else if (ve < 1.5f) {
                                rCol = pal[Escena.LLUEVE];
                                alfa = .82f;
                            } else if (ve < 4f) {
                                rCol = pal[Escena.SOL];
                                alfa = .88f;
                            } else if (ve < 8f) {
                                rCol = pal[Escena.GATO];
                                alfa = .92f;
                            } else {
                                rCol = pal[Escena.ROJO];
                                alfa = .96f;
                            }
                            if (dither < alfa) c = rCol;
                        }
                    }
                }
                px[y * w + x] = 0xff000000 | c;
            }
        }

        // Flechas sutiles de dirección de viento (malla 3×3) para ver hacia dónde viaja el frente
        if (vientoDir != null && vientoDir.length == PUNTOS && vientoVel != null && vientoVel.length == PUNTOS) {
            int colV = 0xff000000 | mezcla(pal[5], pal[4], .35f);
            int colS = 0xff000000 | pal[0];
            for (int ry = 0; ry < 3; ry++) for (int rx = 0; rx < 3; rx++) {
                if (rx == 1 && ry == 1) continue; // despeja el centro (chincheta)
                int ax = Math.round(w * (0.20f + rx * 0.30f));
                int ay = Math.round(h * (0.20f + ry * 0.30f));
                float gx = ax / (float) Math.max(1, w - 1) * (N - 1);
                float gy = ay / (float) Math.max(1, h - 1) * (N - 1);
                float vel = muestrea(vientoVel, gx, gy);
                float dir = muestrea(vientoDir, gx, gy);
                if (Float.isNaN(vel) || Float.isNaN(dir) || vel < 5f) continue;
                // Rumbo HACIA el que sopla (+180°)
                double rad = Math.toRadians(dir + 180.0);
                float dx = (float) Math.sin(rad), dy = -(float) Math.cos(rad);
                float drift = ((paso + rx + ry) % 4 - 1.5f) * 0.55f;
                int x0 = Math.round(ax + dx * (-3f + drift)), y0 = Math.round(ay + dy * (-3f + drift));
                int x1 = Math.round(ax + dx * (3.5f + drift)), y1 = Math.round(ay + dy * (3.5f + drift));
                lineaPx(px, w, h, x0, y0 + 1, x1, y1 + 1, colS);
                lineaPx(px, w, h, x0, y0, x1, y1, colV);
                // Punta de la flecha
                int px1 = Math.round(x1 - dx * 2f - dy * 1.6f), py1 = Math.round(y1 - dy * 2f + dx * 1.6f);
                int px2 = Math.round(x1 - dx * 2f + dy * 1.6f), py2 = Math.round(y1 - dy * 2f - dx * 1.6f);
                pon(px, w, h, px1, py1, colV);
                pon(px, w, h, px2, py2, colV);
            }
        }

        // Onda de radar suave desde el centro
        int radio = 6 + (paso * 5) % Math.max(12, Math.min(w, h) / 2 - 4);
        int colOnda = pal[5];
        for (int i = 0; i < 36; i++) {
            double a = i * Math.PI / 18;
            int ox = cx + (int) Math.round(Math.cos(a) * radio);
            int oy = cy + (int) Math.round(Math.sin(a) * radio);
            if ((i & 1) == 0 && ox > 1 && oy > 1 && ox < w - 2 && oy < h - 2) {
                px[oy * w + ox] = 0xff000000 | mezcla(px[oy * w + ox] & 0xffffff, colOnda & 0xffffff, .24f);
            }
        }

        // Punto inspeccionado por el usuario (mira + línea punteada hacia el centro)
        if (focoX >= 0 && focoY >= 0 && focoX < w && focoY < h) {
            int pasosL = Math.max(1, (int) Math.hypot(focoX - cx, focoY - cy));
            for (int k = 4; k < pasosL - 3; k += 3) {
                int lx = cx + (focoX - cx) * k / pasosL;
                int ly = cy + (focoY - cy) * k / pasosL;
                pon(px, w, h, lx, ly, 0xff000000 | pal[5]);
            }
            for (int d = -4; d <= 4; d++) if (Math.abs(d) >= 2) {
                pon(px, w, h, focoX + d, focoY + 1, 0xff000000 | pal[0]);
                pon(px, w, h, focoX + 1, focoY + d, 0xff000000 | pal[0]);
                pon(px, w, h, focoX + d, focoY, 0xff000000 | pal[Escena.SOL]);
                pon(px, w, h, focoX, focoY + d, 0xff000000 | pal[Escena.SOL]);
            }
            pon(px, w, h, focoX, focoY, 0xff000000 | pal[5]);
        }

        // Cruz de mira suave + chincheta en la ciudad del usuario
        for (int d = -5; d <= 5; d++) if (Math.abs(d) >= 2) {
            pon(px, w, h, cx + d, cy, 0xff000000 | pal[0]);
            pon(px, w, h, cx, cy + d, 0xff000000 | pal[0]);
        }
        Cuadro pin = Dibujo.chincheta(5);
        pega(px, w, h, pin, cx - pin.w / 2, cy - pin.h + 1, pal, true);

        // Barra de escala abajo a la izquierda CON etiqueta numérica real (25KM / 50KM / 100KM)
        double rKm = radioKm > 10 ? radioKm : RADIO_KM;
        int escKm = rKm <= 60 ? 25 : rKm <= 130 ? 50 : 100;
        int escAn = Math.max(14, Math.round(w * escKm / (float) (rKm * 2.0)));
        int ex = 4, ey = h - 4;
        for (int x = ex - 1; x <= ex + escAn + 1; x++) pon(px, w, h, x, ey + 1, 0xff000000 | pal[0]);
        for (int x = ex; x <= ex + escAn; x++) pon(px, w, h, x, ey, 0xff000000 | pal[5]);
        pon(px, w, h, ex, ey - 1, 0xff000000 | pal[5]);
        pon(px, w, h, ex + escAn, ey - 1, 0xff000000 | pal[5]);
        textoMini(px, w, h, escKm + "KM", ex, ey - 7, 0xff000000 | pal[5], 0xff000000 | pal[0]);

        // Los 4 puntos cardinales en pixel art (N en claro, S/E/O discretos)
        int cCl = 0xff000000 | pal[5], cSu = 0xff000000 | pal[4], cSh = 0xff000000 | pal[0];
        textoMini(px, w, h, "N", cx - 1, 3, cCl, cSh);
        textoMini(px, w, h, "S", cx - 1, h - 8, cSu, cSh);
        textoMini(px, w, h, "E", w - 6, cy - 2, cSu, cSh);
        textoMini(px, w, h, Idioma.t("O", "W"), 3, cy - 2, cSu, cSh);

        return px;
    }

    /**
     * Genera solo la capa transparente de precipitación (ARGB) en rampa estilo Yahoo Weather:
     * - tipo 0 (Lluvia): verde -> amarillo -> naranja -> rojo
     * - tipo 1 (Nieve): celeste -> azul vivo
     * - tipo 2 (Hielo / granizo): rosa -> fucsia -> magenta
     * - tipo 3 (Mixto / aguanieve): lila -> morado
     */
    public static int[] pintaCapaLluvia(int w, int h, float[] mm, float[] prob,
                                        byte[] tipos, boolean enProb, int paso, boolean pixelado) {
        int[] px = new int[w * h];
        boolean hayLluvia = mm != null && mm.length == PUNTOS;
        boolean hayProb = prob != null && prob.length == PUNTOS;
        boolean hayTipos = tipos != null && tipos.length == PUNTOS;
        if ((enProb && !hayProb) || (!enProb && !hayLluvia)) return px;

        for (int y = 0; y < h; y++) {
            float gy = y / (float) Math.max(1, h - 1) * (N - 1);
            int ty0 = Math.max(0, Math.min(N - 1, Math.round(gy)));
            float edgeY = Math.min(1f, Math.min(y, h - 1 - y) / (h * 0.10f));
            for (int x = 0; x < w; x++) {
                float gx = x / (float) Math.max(1, w - 1) * (N - 1);
                int tx0 = Math.max(0, Math.min(N - 1, Math.round(gx)));
                float edgeX = Math.min(1f, Math.min(x, w - 1 - x) / (w * 0.10f));
                float edge = Math.min(edgeX, edgeY);
                float dither = Escena.BAYER[(y & 3) * 4 + (x & 3)] / 16f;

                float norm = 0f;
                if (enProb) {
                    float p = muestreaSuave(prob, gx, gy);
                    if (Float.isNaN(p)) continue;
                    float org = (Escena.fbm(x / 10f + paso * 0.06f, y / 10f) - .5f) * 9f;
                    float pe = p + org;
                    if (pe < 15f) continue;
                    norm = Math.min(1f, (pe - 15f) / 85f);
                } else {
                    float v = muestreaSuave(mm, gx, gy);
                    if (Float.isNaN(v)) continue;
                    float org = (Escena.fbm(x / 9f + paso * 0.07f, y / 9f) - .5f) * 0.14f;
                    float ve = v + (v > 0.04f ? org : 0f);
                    if (ve < 0.08f) continue;
                    norm = ve < 0.5f ? (0.12f + (ve - 0.08f) / 0.42f * 0.22f)
                         : ve < 2.0f ? (0.34f + (ve - 0.5f) / 1.5f * 0.24f)
                         : ve < 5.0f ? (0.58f + (ve - 2.0f) / 3.0f * 0.24f)
                         : Math.min(1f, 0.82f + (ve - 5.0f) / 6.0f * 0.18f);
                }

                int tipo = hayTipos ? tipos[ty0 * N + tx0] : 0;
                int rgb;
                if (tipo == 1) { // Nieve
                    rgb = norm < 0.35f ? mezcla(0x7DD3FC, 0x38BDF8, norm / 0.35f)
                        : norm < 0.72f ? mezcla(0x38BDF8, 0x0EA5E9, (norm - 0.35f) / 0.37f)
                        : mezcla(0x0EA5E9, 0x93C5FD, (norm - 0.72f) / 0.28f);
                } else if (tipo == 2) { // Hielo / lluvia helada / granizo
                    rgb = norm < 0.45f ? mezcla(0xF9A8D4, 0xF472B6, norm / 0.45f)
                        : mezcla(0xF472B6, 0xC026D3, (norm - 0.45f) / 0.55f);
                } else if (tipo == 3) { // Mixto / aguanieve
                    rgb = norm < 0.45f ? mezcla(0xC4B5FD, 0x8B5CF6, norm / 0.45f)
                        : mezcla(0x8B5CF6, 0x6D28D9, (norm - 0.45f) / 0.55f);
                } else { // Lluvia (verde -> amarillo -> naranja -> rojo)
                    rgb = norm < 0.32f ? mezcla(0x4ADE80, 0x22C55E, norm / 0.32f)
                        : norm < 0.58f ? mezcla(0x22C55E, 0xFACC15, (norm - 0.32f) / 0.26f)
                        : norm < 0.80f ? mezcla(0xFACC15, 0xFB923C, (norm - 0.58f) / 0.22f)
                        : mezcla(0xFB923C, 0xEF4444, (norm - 0.80f) / 0.20f);
                }

                float alfa = (0.36f + norm * 0.54f) * edge;
                if (pixelado) {
                    if (dither < alfa) {
                        int aPx = norm < 0.28f ? 0xB8 : norm < 0.62f ? 0xD4 : 0xE6;
                        px[y * w + x] = (aPx << 24) | rgb;
                    }
                } else {
                    int a = Math.max(0, Math.min(235, Math.round(alfa * 255f)));
                    px[y * w + x] = (a << 24) | rgb;
                }
            }
        }
        return px;
    }

    /**
     * Convierte una tesela cartográfica clasificada (64×64 tonos 0..5) en píxeles ARGB
     * teñidos con la paleta viva actual de Orilla (agua, costa, tierra, urbano, fronteras y vías).
     * Java puro para poder reusarse o probarse sin Android.
     */
    public static void pintaTilePixelArt(byte[] celdas, int[] dst, int[] pal, int[][] rampas, boolean noche) {
        if (celdas == null || dst == null || celdas.length < TILE_PX * TILE_PX || dst.length < TILE_PX * TILE_PX) return;
        int agua0 = mezcla(rampas[Escena.AGUA][noche ? 0 : 1], pal[0], noche ? .38f : .26f);
        int aguaOnda = mezcla(agua0, rampas[Escena.AGUA][noche ? 2 : 3], .42f);
        int costa = mezcla(rampas[Escena.AGUA][noche ? 2 : 3], pal[4], .22f);
        int tierra0 = mezcla(pal[0], rampas[Escena.BOSQUE][noche ? 1 : 2], noche ? .58f : .48f);
        int tierraTex = mezcla(tierra0, rampas[Escena.BOSQUE][noche ? 2 : 3], .26f);
        int urbano = mezcla(tierra0, rampas[Escena.ROCA][noche ? 2 : 3], .44f);
        int borde = mezcla(tierra0, pal[0], .52f);
        int via = mezcla(tierra0, pal[4], .34f);

        for (int y = 0; y < TILE_PX; y++) {
            for (int x = 0; x < TILE_PX; x++) {
                int i = y * TILE_PX + x;
                int t = celdas[i];
                int c;
                if (t == 0) {
                    // Agua profunda con destellos pixel art sutiles
                    float r = Escena.ruido(x / 5.5f, y / 2.0f);
                    c = (r > .80f && ((x + y) & 1) == 0) ? aguaOnda : agua0;
                } else if (t == 1) {
                    // Línea de costa / río pixel art de 1 celda
                    c = costa;
                } else if (t == 3) {
                    // Zona urbana o relieve sutil con tramado Bayer
                    float bayer = Escena.BAYER[(y & 3) * 4 + (x & 3)] / 16f;
                    c = bayer < .72f ? urbano : tierra0;
                } else if (t == 4) {
                    // Fronteras administrativas / divisorias
                    c = borde;
                } else if (t == 5) {
                    // Carreteras y vías principales
                    c = via;
                } else {
                    // Tierra base con textura sutil tipo mapa RPG/Orilla
                    float n = Escena.ruido(x / 7f, y / 7f);
                    c = (n > .72f && (((x ^ y) & 1) == 0)) ? tierraTex : tierra0;
                }
                dst[i] = 0xff000000 | c;
            }
        }
    }

    /** Mini fuente pixel 3×5 embebida (0-9, K, M, N, S, E, O, W) para etiquetas nítidas en el mapa. */
    private static void textoMini(int[] px, int w, int h, String txt, int ox, int oy, int col, int som) {
        int x = ox;
        for (int i = 0; i < txt.length(); i++) {
            String[] g = glifo3x5(txt.charAt(i));
            if (g != null) {
                for (int r = 0; r < g.length; r++) for (int c = 0; c < g[r].length(); c++) {
                    if (g[r].charAt(c) == '1') {
                        pon(px, w, h, x + c + 1, oy + r + 1, som);
                        pon(px, w, h, x + c, oy + r, col);
                    }
                }
                x += g[0].length() + 1;
            } else {
                x += 3;
            }
        }
    }

    private static String[] glifo3x5(char ch) {
        switch (ch) {
            case '0': return new String[]{"111", "1.1", "1.1", "1.1", "111"};
            case '1': return new String[]{".1.", "11.", ".1.", ".1.", "111"};
            case '2': return new String[]{"111", "..1", "111", "1..", "111"};
            case '5': return new String[]{"111", "1..", "111", "..1", "111"};
            case 'K': return new String[]{"1.1", "1.1", "11.", "1.1", "1.1"};
            case 'M': return new String[]{"1...1", "11.11", "1.1.1", "1...1", "1...1"};
            case 'N': return new String[]{"1..1", "11.1", "1.11", "1..1", "1..1"};
            case 'S': return new String[]{"111", "1..", "111", "..1", "111"};
            case 'E': return new String[]{"111", "1..", "11.", "1..", "111"};
            case 'O': return new String[]{"111", "1.1", "1.1", "1.1", "111"};
            case 'W': return new String[]{"1...1", "1...1", "1.1.1", "11.11", "1...1"};
            default: return null;
        }
    }

    private static void lineaPx(int[] px, int w, int h, int x0, int y0, int x1, int y1, int col) {
        int n = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= n; i++) {
            pon(px, w, h, Math.round(x0 + (x1 - x0) * i / (float) n), Math.round(y0 + (y1 - y0) * i / (float) n), col);
        }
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

    /** Interpolación bilineal con suavizado C1 (smoothstep) para eliminar picos artificiales. */
    public static float muestreaSuave(float[] g, float gx, float gy) {
        gx = Math.max(0f, Math.min(N - 1.001f, gx));
        gy = Math.max(0f, Math.min(N - 1.001f, gy));
        int x0 = (int) gx, y0 = (int) gy;
        float fx = gx - x0, fy = gy - y0;
        fx = fx * fx * (3f - 2f * fx);
        fy = fy * fy * (3f - 2f * fy);
        float a = g[y0 * N + x0], b = g[y0 * N + x0 + 1];
        float c = g[(y0 + 1) * N + x0], d = g[(y0 + 1) * N + x0 + 1];
        if (!Float.isNaN(a) && !Float.isNaN(b) && !Float.isNaN(c) && !Float.isNaN(d)) {
            float top = a + (b - a) * fx, bot = c + (d - c) * fx;
            return top + (bot - top) * fy;
        }
        return muestrea(g, gx, gy);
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
