import dev.nonit0.orilla.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Prueba visual del mapa de lluvia en pixel art (sin emulador). */
public class PruebaMapa {
    public static void main(String[] a) throws Exception {
        int W = 96, H = 96, S = 4;
        Escena.Estado e = new Escena.Estado();
        e.cielo = Escena.LLUVIA; e.momento = Escena.DIA;
        int[] pal = Escena.pal(e);
        int[][] rampas = Escena.rampas(e);
        float[] rel = new float[Mapa.PUNTOS];
        float[] mm = new float[Mapa.PUNTOS];
        float[] prob = new float[Mapa.PUNTOS];
        for (int y = 0; y < Mapa.N; y++) for (int x = 0; x < Mapa.N; x++) {
            int i = y * Mapa.N + x;
            // Costa a la izquierda (mar = 0) y sierras a la derecha
            rel[i] = x < 2 ? 0f : (x - 1.5f) * 260f + (float) Math.sin(y * .9) * 140f;
            float d = (float) Math.hypot(x - 2.6f, y - 3.1f);
            mm[i] = Math.max(0f, 9f - d * 3.1f);
            prob[i] = Math.max(0f, Math.min(100f, 100f - d * 24f));
            // Esquina inferior derecha sin datos (debe verse rayada, no como 0)
            if (x >= 5 && y >= 5) { mm[i] = Float.NaN; prob[i] = Float.NaN; }
        }
        BufferedImage img = new BufferedImage(W * S * 2 + 12, H * S, BufferedImage.TYPE_INT_RGB);
        int[] p1 = Mapa.pinta(W, H, rel, mm, prob, false, pal, rampas, false, 1);
        int[] p2 = Mapa.pinta(W, H, rel, mm, prob, true, pal, rampas, false, 3);
        for (int y = 0; y < H * S; y++) for (int x = 0; x < W * S; x++) {
            img.setRGB(x, y, p1[y / S * W + x / S]);
            img.setRGB(W * S + 12 + x, y, p2[y / S * W + x / S]);
        }
        ImageIO.write(img, "png", new File(a[0]));
    }
}
