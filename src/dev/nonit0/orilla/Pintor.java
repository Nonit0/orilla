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
    }

    static Hoja pinta(Context c, Tiempo.Foto f, int anchoPx, int altoPx, int fotogramas, boolean corriendo) {
        anchoPx = Math.max(200, anchoPx); altoPx = Math.max(120, altoPx);
        // Tope de memoria que Android deja a un widget: con esto los 4 fotogramas caben de sobra
        double exceso = Math.sqrt(anchoPx * (double) altoPx / 1_300_000);
        if (exceso > 1) { anchoPx /= exceso; altoPx /= exceso; }
        int s = Math.max(1, Math.round(anchoPx / 195f));
        Escena esc = new Escena(Math.round(anchoPx / (float) s), Math.round(altoPx / (float) s), f.estado);
        int W = esc.w * s, H = esc.h * s;
        boolean redondear = Build.VERSION.SDK_INT < 31;
        Bitmap[] r = new Bitmap[fotogramas];
        int[] fila = new int[W * s];
        for (int n = 0; n < fotogramas; n++) {
            int[] px = esc.pinta(n);
            Bitmap b = Bitmap.createBitmap(W, H, redondear ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565);
            for (int y = 0; y < esc.h; y++) {
                for (int x = 0; x < W; x++) fila[x] = px[y * esc.w + x / s];
                for (int j = 1; j < s; j++) System.arraycopy(fila, 0, fila, j * W, W);
                b.setPixels(fila, 0, W, 0, y * s, W, s);
            }
            Canvas cv = new Canvas(b);
            textos(c, cv, esc, f, s, H);
            if (esc.conBarras && f.estado.temps != null)
                pega(cv, corriendo ? Dibujo.pausa(4) : Dibujo.play(4), esc.pal, esc.w - esc.margen - 7, esc.suelo - 8, s);
            if (redondear) recorta(cv, W, H, 24 * c.getResources().getDisplayMetrics().density);
            r[n] = b;
        }
        Hoja h = new Hoja();
        h.fotos = r; h.conBarras = esc.conBarras; h.zonaBarras = 47f / esc.h;
        return h;
    }

    static void pega(Canvas cv, Cuadro q, int[] pal, int x, int y, int s) {
        Paint p = new Paint();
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
        float y = (esc.techo + esc.margen + 8) * s;
        boolean app = esc.techo > 0;     // en la app el nombre se puede tocar: lleva chincheta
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
        for (int h = 0; h < 24; h += 6) cv.drawText(Tiempo.horaCorta(h, c), Math.max(esc.centroBarra(h), esc.margen + 8) * s, H - 5 * s, p);
        p.setColor(claro);
        p.setTextSize(11 * s);
        float x = Math.max(esc.margen + 8, Math.min(esc.w - esc.margen - 8, esc.centroBarra(f.estado.hora))) * s;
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
