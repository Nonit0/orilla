package dev.nonit0.orilla;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.graphics.Path;
import android.text.TextPaint;
import android.text.TextUtils;

/** Convierte la escena en bitmaps del tamaño real del widget y escribe los textos encima. */
final class Pintor {
    private static Typeface letra;
    static Typeface letra(Context c) {
        if (letra == null) letra = c.getResources().getFont(R.font.pixel);
        return letra;
    }

    static final class Hoja {
        Bitmap[] fotos; boolean conBarras;
        /** Parte del alto, desde abajo, que ocupan las barras y su hora. */
        float zonaBarras;
        /** Reloj del widget, en partes del alto: letra y línea base. Y en partes del ancho, el margen. */
        float letraReloj, baseReloj, margenReloj;
        int colorReloj;
    }

    private static final ThreadLocal<Paint> PINCEL = new ThreadLocal<Paint>() {
        @Override protected Paint initialValue() { return new Paint(); }
    };
    private static final ThreadLocal<Paint> SIN_FILTRO = new ThreadLocal<Paint>() {
        @Override protected Paint initialValue() { Paint p = new Paint(); p.setFilterBitmap(false); return p; }
    };

    static Hoja pinta(Context c, Tiempo.Foto f, int anchoPx, int altoPx, int fotogramas, boolean corriendo) {
        anchoPx = Math.max(200, anchoPx); altoPx = Math.max(120, altoPx);
        // Tope de memoria que Android deja a un widget: con esto los 4 fotogramas caben de sobra
        double exceso = Math.sqrt(anchoPx * (double) altoPx / 1_300_000);
        if (exceso > 1) { anchoPx /= exceso; altoPx /= exceso; }
        // En los widgets estrechos el píxel no baja de 1,4 dp, para que se lea
        float dp = c.getResources().getDisplayMetrics().density;
        int s = Math.max(1, Math.round(anchoPx / dp < 185 ? Math.max(anchoPx / 195f, 1.4f * dp) : anchoPx / 195f));
        Escena esc = new Escena(Math.round(anchoPx / (float) s), Math.round(altoPx / (float) s), f.estado);
        int W = esc.w * s, H = esc.h * s;
        boolean redondear = Build.VERSION.SDK_INT < 31;
        Bitmap[] r = new Bitmap[fotogramas];
        android.graphics.Rect dst = new android.graphics.Rect(0, 0, W, H);
        Paint sf = SIN_FILTRO.get();
        Bitmap pequeno = Bitmap.createBitmap(esc.w, esc.h, Bitmap.Config.ARGB_8888);
        try {
            for (int n = 0; n < fotogramas; n++) {
                int[] px = esc.pinta(n);
                pequeno.setPixels(px, 0, esc.w, 0, 0, esc.w, esc.h);
                Bitmap b = Bitmap.createBitmap(W, H, redondear ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565);
                Canvas cv = new Canvas(b);
                cv.drawBitmap(pequeno, null, dst, sf);
                textos(c, cv, esc, f, s, H);
                int tono = f.estado.paisaje == Paraje.CIUDAD && !esc.noche ? 0 : 4;     // sobre la acera clara, en oscuro
                if (esc.conBarras && f.estado.temps != null)
                    pega(cv, corriendo ? Dibujo.pausa(tono) : Dibujo.play(tono), esc.pal, esc.w - esc.margen - 7, esc.suelo - 8, s);
                if (redondear) recorta(cv, W, H, 24 * dp);
                r[n] = b;
            }
        } finally {
            pequeno.recycle();
        }
        Hoja h = new Hoja();
        h.fotos = r; h.conBarras = esc.conBarras; h.zonaBarras = 47f / esc.h;
        h.letraReloj = (esc.bajo ? 16 : LETRA_RELOJ) / (float) esc.h;
        h.baseReloj = (esc.estrecho ? esc.h - (esc.bajo ? 20 : 34) : esc.margen + 13) / (float) esc.h;
        h.margenReloj = esc.margen / (float) esc.w;
        h.colorReloj = 0xff000000 | esc.pal[5];
        return h;
    }
    /** Alto de la letra del reloj, en píxeles del dibujo. */
    private static final int LETRA_RELOJ = 20;

    static void pega(Canvas cv, Cuadro q, int[] pal, int x, int y, int s) {
        Paint p = PINCEL.get();
        for (int j = 0; j < q.h; j++) for (int i = 0; i < q.w; i++) {
            int v = q.t[j * q.w + i], n = 1;
            if (v < 0) continue;
            while (i + n < q.w && q.t[j * q.w + i + n] == v) n++;
            p.setColor(0xff000000 | pal[v]);
            cv.drawRect((x + i) * s, (y + j) * s, (x + i + n) * s, (y + j + 1) * s, p);
            i += n - 1;
        }
    }

    static void textos(Context c, Canvas cv, Escena esc, Tiempo.Foto f, int s, int H) {
        if (f.estado.esqueleto) {
            TextPaint q = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            q.setTypeface(letra(c));
            q.setTextAlign(Paint.Align.CENTER);
            q.setColor(0xff000000 | esc.pal[5]);
            q.setShadowLayer(.01f, s * .6f, s * .6f, 0xff000000 | esc.pal[0]);
            q.setTextSize(14 * s);
            cv.drawText(f.texto, esc.w * s / 2f, (esc.cajaMas() + Escena.LADO_MAS + 16) * s, q);
            return;
        }
        int claro = 0xff000000 | esc.pal[5], medio = 0xff000000 | esc.pal[4];
        float m = esc.margen * s, sitio = esc.inicioNumeros() * s - m - 6 * s;
        TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(letra(c));
        p.setColor(claro);
        p.setShadowLayer(.01f, s * .6f, s * .6f, 0xff000000 | esc.pal[0]);
        p.setTextSize(14 * s);
        if (esc.estrecho && esc.techo == 0) {
            float todo = (esc.w - 2 * esc.margen) * s;
            cv.drawText(TextUtils.ellipsize(f.lugar, p, todo, TextUtils.TruncateAt.END).toString(), m, H - (esc.bajo ? 7 : 20) * s, p);
            if (esc.bajo) return;
            p.setTextSize(10.5f * s);
            cv.drawText(TextUtils.ellipsize(f.texto, p, todo, TextUtils.TruncateAt.END).toString(), m, H - 8 * s, p);
            return;
        }
        boolean app = esc.techo > 0;     // en la app el nombre se puede tocar: lleva chincheta
        float y = (esc.techo + esc.margen + (app ? 8 : 27)) * s;     // en el widget, encima va el reloj
        String lugar = TextUtils.ellipsize(f.lugar, p, sitio - (app ? 11 * s : 0), TextUtils.TruncateAt.END).toString();
        cv.drawText(lugar, m, y, p);
        if (app) pega(cv, Dibujo.chincheta(5), esc.pal, esc.margen + Math.round(p.measureText(lugar) / s) + 4, Math.round(y / s) - 8, s);
        p.setTextSize(10.5f * s);
        // La segunda línea se parte por palabras si no cabe
        String linea = "";
        y += 12 * s;
        for (String palabra : f.texto.split(" ")) {
            String prueba = linea.isEmpty() ? palabra : linea + " " + palabra;
            if (p.measureText(prueba) > sitio && !linea.isEmpty()) {
                cv.drawText(linea, m, y, p); y += 10 * s; linea = palabra;
            } else linea = prueba;
        }
        cv.drawText(linea, m, y, p);
        p.clearShadowLayer();
        if (!esc.conBarras || f.estado.temps == null) return;
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(9 * s);
        p.setColor(medio);
        for (int h = 0; h < 24; h += 6) {
            String t = Tiempo.hora(h);
            cv.drawText(t, Math.max(esc.centroBarra(h) * s, esc.margen * s + p.measureText(t) / 2), H - 5 * s, p);
        }
        p.setColor(claro);
        p.setTextSize(11 * s);
        float medioReloj = p.measureText(f.reloj) / 2, x = Math.max(esc.margen * s + medioReloj, Math.min((esc.w - esc.margen) * s - medioReloj, esc.centroBarra(f.estado.hora) * s));
        cv.drawText(f.reloj, x, (esc.baseBarras() - 21) * s, p);
    }

    private static void recorta(Canvas cv, int w, int h, float r) {
        Path fuera = new Path();
        fuera.setFillType(Path.FillType.INVERSE_WINDING);
        fuera.addRoundRect(0, 0, w, h, r, r, Path.Direction.CW);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        q.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        cv.drawPath(fuera, q);
    }
}
