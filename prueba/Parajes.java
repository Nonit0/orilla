import dev.nonit0.orilla.Escena;
import java.awt.image.BufferedImage; import java.io.File; import javax.imageio.ImageIO;
/** Hoja con los paisajes (filas) en varios cielos (columnas) y en los tres tamaños, más el 2×2 de móviles con la rejilla baja. */
public class Parajes { public static void main(String[] a) throws Exception {
 int[][] c={{0,2,10},{0,4,18},{0,0,22},{4,3,15},{5,3,11}}; float[] r={.3f,.96f,.35f,.6f,.4f}; int s=2, T=5;
 int[][] t={{195,205},{195,205},{195,205},{195,205},{195,205},{184,90},{115,125},{97,97},{89,89},{80,72}}; int W=0; for(int[] q:t)W+=q[0]*s+8;
 BufferedImage o=new BufferedImage(W,(205*s+8)*T,1);
 for(int f=0;f<T;f++){int X=0; for(int i=0;i<t.length;i++){int k=i<5?i:i-5; Escena.Estado e=new Escena.Estado(); e.paisaje=f; e.tropical=i==3||i==6; e.cielo=c[k][0];e.momento=c[k][1];e.hora=c[k][2];e.recorrido=r[k];e.grados=new int[]{15,14,8,10,-1}[k];
  e.temps=new float[24];e.moja=new boolean[24];for(int q=0;q<24;q++)e.temps[q]=10-6*(float)Math.cos((q-3)*Math.PI/12);
  int w=t[i][0],h=t[i][1]; int[] p=new Escena(w,h,e).pinta(1); for(int y=0;y<h*s;y++)for(int x=0;x<w*s;x++)o.setRGB(X+x,f*(205*s+8)+y,p[y/s*w+x/s]); X+=w*s+8;}}
 ImageIO.write(o,"png",new File(a[0])); }}
