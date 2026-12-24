package dev.nonit0.orilla;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** El lago a toda pantalla. Las barras recorren el día; deslizar el paisaje pasa a la pantalla de al lado, que ya viene pintada. */
final class Paisaje extends View {
    interface Oyente { void elige(int minuto); void otro(int paso); void agrega(); void reintenta(); }
    /** En vez de un sitio, la pantalla para añadirlo. */
    static final int MAS = -1;
    private static final class Hoja { Escena esc; Tiempo.Foto foto; Bitmap foto0; }

    private final Oyente oyente;
    /** Las pantallas de los lados: qué son, con qué se pintaron y su dibujo. */
    private final int[] lado = {MAS, MAS};
    private final String[] clave = {"", ""};
    private final Hoja[] hojas = new Hoja[2];
    /** Cuánto se ha movido todo con el dedo. */
    private float corre;
    private android.animation.ValueAnimator viaje;
    private boolean pasando;
    private android.view.VelocityTracker ritmo;
    private final ExecutorService taller = Executors.newSingleThreadExecutor();
    private volatile int pedido = 0;
    private Tiempo.Foto foto;
    private int techo;
    // Lo que se ve ahora mismo
    private Escena esc;
    private Tiempo.Foto fotoLista;
    private Bitmap[] cuadros;
    private int paso = 0;
    private final Paint sinFiltro = new Paint();
    private final Rect destino = new Rect();
    private float x0, y0;
    private boolean arrastra, enBarras;
    private final Runnable late = new Runnable() {
        @Override public void run() {
            // Con gente, coches o animales se repinta más a menudo; el resto sigue a su ritmo
            int va = (int) (android.os.SystemClock.uptimeMillis() / 420);
            boolean mueve = esc != null && !esc.e.esqueleto && Paraje.tieneVivos(esc.e.paisaje);
            if (mueve || va != paso) { paso = va; invalidate(); }
            postDelayed(this, mueve ? 90 : 420);
        }
    };

    Paisaje(Context c, Oyente o) { super(c); oyente = o; setFocusable(true); sinFiltro.setFilterBitmap(false); }

    void anima(boolean si) { removeCallbacks(late); if (si) postDelayed(late, 420); }
    void vecinos(int antes, int despues) { lado[0] = antes; lado[1] = despues; pintaLados(); }
    private void pintaLados() {
        if (foto == null || getWidth() == 0 || taller.isShutdown()) return;
        int w = getWidth() / Pixel.s + 1, h = getHeight() / Pixel.s, t = techo;
        Escena.Estado luz = foto.estado;
        for (int k = 0; k < 2; k++) {
            int cual = k, s = lado[k];
            String c = s + " " + (s == MAS ? 0 : Tiempo.paisaje(getContext(), s)) + " " + w + " " + h + " " + t + " " + (s == MAS ? Escena.paleta(luz) : System.currentTimeMillis() / (10 * Tiempo.MINUTO));
            if (c.equals(clave[k])) continue;
            clave[k] = c; hojas[k] = null;
            taller.execute(() -> {
                Hoja n = new Hoja();
                n.foto = s == MAS ? Tiempo.fotoMas(luz) : ahora(s);
                n.esc = new Escena(w, h, n.foto.estado, t);
                n.esc.vivo = true;
                n.foto0 = Bitmap.createBitmap(n.esc.pinta(0), w, h, Bitmap.Config.ARGB_8888);
                post(() -> { if (c.equals(clave[cual])) { hojas[cual] = n; if (corre != 0) invalidate(); } });
            });
        }
    }
    private Tiempo.Foto ahora(int s) {
        long m = System.currentTimeMillis();
        Tiempo.Datos o = Tiempo.datos(getContext(), s);
        return Tiempo.foto(getContext(), s, o, o == null ? -1 : o.dia(m), -1, m);
    }
    private void lleva(float a, int ms, Runnable fin) {
        viaje = android.animation.ValueAnimator.ofFloat(corre, a).setDuration(ms);
        viaje.setInterpolator(new android.view.animation.DecelerateInterpolator());
        viaje.addUpdateListener(v -> { corre = (Float) v.getAnimatedValue(); invalidate(); });
        if (fin != null) viaje.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator x) { fin.run(); } });
        viaje.start();
    }
    private void suelta(float dx, float v) {
        int paso = dx < 0 ? 1 : -1;
        float d = getResources().getDisplayMetrics().density;
        if (dx == 0 || Math.abs(dx) <= getWidth() / 3f && !(Math.abs(v) > 400 * d && v < 0 == dx < 0)) { lleva(0, 150, null); return; }
        pasando = true;
        lleva(-paso * getWidth(), 200, () -> {
            // La de al lado pasa a ser la de en medio, sin hueco mientras se pintan sus otros fotogramas
            Hoja n = hojas[paso > 0 ? 1 : 0];
            pedido++;
            cuadros = n == null ? null : new Bitmap[]{n.foto0};
            if (n != null) { esc = n.esc; fotoLista = n.foto; }
            corre = 0; pasando = false;
            invalidate();
            oyente.otro(paso);
        });
    }
    void cierra() {
        removeCallbacks(late);
        if (viaje != null) { viaje.cancel(); viaje = null; }
        if (ritmo != null) { ritmo.recycle(); ritmo = null; }
        taller.shutdownNow();
    }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(late);
        if (viaje != null) { viaje.cancel(); viaje = null; }
        if (ritmo != null) { ritmo.recycle(); ritmo = null; }
        super.onDetachedFromWindow();
    }
    void pon(Tiempo.Foto f, int techoPx) {
        foto = f; techo = (techoPx + Pixel.s - 1) / Pixel.s;
        setContentDescription((f.estado.hayDatos ? f.reloj + ", " + f.estado.grados + Idioma.t(" grados, ", " degrees, ") : "") + f.texto);
        encarga();
    }
    @Override protected void onSizeChanged(int a, int b, int c, int d) { encarga(); pintaLados(); }

    private void encarga() {
        if (foto == null || getWidth() == 0 || taller.isShutdown()) return;
        int mio = ++pedido, w = getWidth() / Pixel.s + 1, h = getHeight() / Pixel.s;
        Tiempo.Foto f = foto;
        int t = techo;
        taller.execute(() -> {
            if (mio != pedido) return;     // ya hay otro más nuevo esperando
            Escena e = new Escena(w, h, f.estado, t);
            e.vivo = true;
            Bitmap[] b = new Bitmap[Escena.FOTOGRAMAS];
            for (int n = 0; n < b.length; n++) {
                if (n > 0 && mio != pedido) return;
                b[n] = Bitmap.createBitmap(e.pinta(n), w, h, Bitmap.Config.ARGB_8888);
                if (n == 0) post(() -> { if (pasando || taller.isShutdown() || f != foto && f.estado.esqueleto != foto.estado.esqueleto) return; esc = e; fotoLista = f; cuadros = b; invalidate(); });
            }
        });
    }

    @Override protected void onDraw(Canvas c) {
        c.drawColor(Pixel.color(0));
        if (cuadros != null) {
            Bitmap b = cuadros[paso % cuadros.length];
            hoja(c, esc, fotoLista, b == null ? cuadros[0] : b, corre);
        }
        if (corre == 0) return;
        Hoja n = hojas[corre < 0 ? 1 : 0];
        if (n != null) hoja(c, n.esc, n.foto, n.foto0, corre < 0 ? corre + getWidth() : corre - getWidth());
    }
    private void hoja(Canvas c, Escena e, Tiempo.Foto f, Bitmap b, float x) {
        int s = Pixel.s, i = c.save();
        c.translate(Math.round(x), 0);
        c.clipRect(0, 0, getWidth(), getHeight());
        c.drawColor(0xff000000 | e.pal[0]);
        destino.set(0, 0, e.w * s, e.h * s);
        c.drawBitmap(b, null, destino, sinFiltro);
        for (Paraje.Vivo v : Paraje.vivos(e, android.os.SystemClock.uptimeMillis() / 1000.0)) Pintor.pega(c, v.c, e.pal, v.x, v.y, s);
        Pintor.textos(getContext(), c, e, f, s, e.h * s);
        c.restoreToCount(i);
    }

    private int minutoEn(float x) {
        float q = (x / Pixel.s - esc.margen) / (esc.w - 2 * esc.margen);
        return Math.max(0, Math.min(1430, Math.round(q * 144) * 10));
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (esc == null || foto == null) return super.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (pasando) return false;
                if (viaje != null) viaje.cancel();
                x0 = e.getRawX() - corre; y0 = e.getY(); arrastra = false;
                if (ritmo != null) ritmo.recycle();
                ritmo = android.view.VelocityTracker.obtain();
                mide(e);
                enBarras = foto.estado.temps != null && y0 > (esc.suelo + 2) * Pixel.s;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getRawX() - x0;
                mide(e);
                if (!arrastra && Math.abs(dx) > ViewConfiguration.get(getContext()).getScaledTouchSlop() && Math.abs(dx) > Math.abs(e.getY() - y0)) {
                    arrastra = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (arrastra && enBarras) oyente.elige(minutoEn(e.getX()));
                else if (arrastra) { corre = Math.max(-getWidth(), Math.min(getWidth(), dx)); invalidate(); }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (ritmo != null) { ritmo.recycle(); ritmo = null; }
                if (corre != 0) suelta(0, 0);
                return true;
            case MotionEvent.ACTION_UP:
                if (arrastra && !enBarras) {
                    mide(e);
                    float vx = 0;
                    if (ritmo != null) { ritmo.computeCurrentVelocity(1000); vx = ritmo.getXVelocity(); ritmo.recycle(); ritmo = null; }
                    suelta(corre, vx);
                } else {
                    if (ritmo != null) { ritmo.recycle(); ritmo = null; }
                    if (corre != 0) suelta(0, 0);
                    else if (!arrastra && enBarras) { oyente.elige(minutoEn(e.getX()) / 60 * 60); performClick(); }
                    else if (!arrastra && (foto.estado.esqueleto || !foto.estado.hayDatos)) performClick();
                }
                return true;
            default: return true;
        }
    }
    /** La velocidad se mide en coordenadas de pantalla, como el arrastre. */
    private void mide(MotionEvent e) {
        if (ritmo == null) return;
        MotionEvent x = MotionEvent.obtain(e);
        x.setLocation(e.getRawX(), e.getRawY());
        ritmo.addMovement(x);
        x.recycle();
    }
    @Override public boolean performClick() {
        if (foto != null && foto.estado.esqueleto) oyente.agrega();
        else if (foto != null && !foto.estado.hayDatos) oyente.reintenta();
        return super.performClick();
    }

    // Con lector de pantalla o teclado se avanza de hora en hora
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo i) {
        super.onInitializeAccessibilityNodeInfo(i);
        if (foto != null && foto.estado.esqueleto) { i.setClassName("android.widget.Button"); i.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK); return; }
        i.setClassName("android.widget.SeekBar");
        i.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        i.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }
    @Override public boolean performAccessibilityAction(int a, Bundle b) {
        if (a == AccessibilityNodeInfo.ACTION_CLICK && foto != null && foto.estado.esqueleto) return performClick();
        if (a == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) return hora(1);
        if (a == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) return hora(-1);
        return super.performAccessibilityAction(a, b);
    }
    @Override public boolean onKeyDown(int k, android.view.KeyEvent e) {
        if (foto != null && foto.estado.esqueleto && (k == android.view.KeyEvent.KEYCODE_ENTER || k == android.view.KeyEvent.KEYCODE_DPAD_CENTER)) return performClick();
        if (k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) return hora(1);
        if (k == android.view.KeyEvent.KEYCODE_DPAD_LEFT) return hora(-1);
        return super.onKeyDown(k, e);
    }
    private boolean hora(int d) {
        if (foto == null || foto.estado.temps == null) return false;
        oyente.elige(Math.max(0, Math.min(23, foto.estado.hora + d)) * 60);
        return true;
    }
}
